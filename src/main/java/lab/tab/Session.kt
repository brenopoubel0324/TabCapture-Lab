package lab.tab

import android.app.*
import android.content.*
import android.content.pm.ServiceInfo.*
import android.media.*
import android.media.projection.*
import android.os.*
import android.view.WindowManager
import org.json.*
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread
import kotlin.math.*

class Session:Service(){
    @Volatile private var reason=""
    @Volatile private var finishing=false
    private var started=false
    private val main=Handler(Looper.getMainLooper())
    private val notifications by lazy {getSystemService(NotificationManager::class.java)}
    private val sound by lazy {getSystemService(AudioManager::class.java)}
    override fun onBind(intent:Intent)=null
    private fun notice(body:String):Notification {
        val stop=PendingIntent.getService(this,1,Intent(this,Session::class.java).setAction("stop"),PendingIntent.FLAG_IMMUTABLE)
        val show=PendingIntent.getActivity(this,2,Intent(this,Main::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this,"session").setSmallIcon(R.drawable.wave)
            .setContentTitle("TabCapture Lab").setContentText(body).setContentIntent(show)
            .setOnlyAlertOnce(true).setOngoing(true).addAction(Notification.Action.Builder(null,"Parar",stop).build()).build()
    }
    override fun onStartCommand(i:Intent?,flags:Int,startId:Int):Int {
        if(i==null || i.action=="stop"){
            reason="cancelado"
            if(!started)stopSelf()
            return START_NOT_STICKY
        }
        if(started)return START_NOT_STICKY
        started=true
        val test=i.getIntExtra("test",9)
        var kind=if(test>=8)FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION else 0
        if(0 in Lab.channels(test))kind=kind or FOREGROUND_SERVICE_TYPE_MICROPHONE
        if(kind==0)kind=FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        try{
            notifications.createNotificationChannel(NotificationChannel("session","Teste em andamento",NotificationManager.IMPORTANCE_LOW))
            startForeground(44,notice("Preparando teste"),kind)
        }catch(e:Exception){Lab.status.value="Serviço recusado: "+e.javaClass.simpleName;stopSelf();return START_NOT_STICKY}
        thread {
            try { record(i,test) }
            catch(e:Throwable){Lab.status.value="Erro interno: "+e.javaClass.simpleName}
            finally{main.post {stopForeground(STOP_FOREGROUND_REMOVE);stopSelf()}}
        }
        return START_NOT_STICKY
    }
    override fun onDestroy(){
        reason="serviço encerrado"
        Lab.meters.value=listOf(-100,-100,-100)
        Lab.busy.value=false
        super.onDestroy()
    }
    private fun record(i:Intent,test:Int){
        val id=System.currentTimeMillis()
        val dir=File(filesDir,id.toString()).apply{mkdirs()}
        val title=i.getStringExtra("title")!!
        val full=test==9
        val secs=if(full)60 else 15
        val channels=Lab.channels(test)
        val info=Lab.meta().put("sessão",id).put("formato","PCM 48 kHz mono 16 bits")
        val events=CopyOnWriteArrayList<String>()
        val bridge=Bridge(this){if(!finishing)reason="Shizuku desconectado"}
        val meter=object:IMeter.Stub(){
            override fun report(channel:Int,db:Int,message:String){
                if(finishing)return
                Lab.meters.updateMeter(channel,db)
                if(message.isNotEmpty())events.add("$channel:$message")
            }
        }
        var projection:MediaProjection?=null
        val screen=Screen(dir)
        var tone:AudioTrack?=null
        var start=0L
        var duration=0
        var routeOk=true
        var issue=""
        var lastRoute=-1
        var bound=false
        val dao=Lab.dao(this)
        fun save(result:String){
            info.put("eventos",JSONArray(events)).put("interrupção",reason)
            dao.put(Run(id,title,result,info.toString()))
            Lab.status.value="$title · $result"
        }
        save("Inconclusivo • sessão não finalizada")
        try{
            Lab.status.value="Preparando captura…"
            if(test>=8){
                val token=i.getParcelableExtra("projection",Intent::class.java)!!
                projection=getSystemService(MediaProjectionManager::class.java).getMediaProjection(Activity.RESULT_OK,token)!!
                projection.registerCallback(object:MediaProjection.Callback(){
                    override fun onStop(){if(!finishing)reason="projeção encerrada"}
                },main)
            }
            val remote=if(channels.isEmpty())null else {
                bound=true
                bridge.open().also{
                    info.put("shell",JSONObject(it.probe())).put("Shizuku",rikka.shizuku.Shizuku.getVersion())
                }
            }
            if(reason.isNotEmpty()){save("Inconclusivo • interrompido");return}
            start=System.nanoTime()
            val deadline=start+secs*1000000000L
            if(projection!=null) {
                val bounds=getSystemService(WindowManager::class.java).maximumWindowMetrics.bounds
                screen.start(projection,bounds.width(),bounds.height(),resources.displayMetrics.densityDpi)
            }
            for(ch in channels){
                if(reason.isNotEmpty())break
                ParcelFileDescriptor.open(File(dir,"$ch.raw"),ParcelFileDescriptor.MODE_CREATE or ParcelFileDescriptor.MODE_WRITE_ONLY).use{
                    remote!!.begin(it,ch,deadline,meter)
                }
            }
            if(test==5 && reason.isEmpty())tone=reference()
            var last=-1
            while(reason.isEmpty() && System.nanoTime()<deadline){
                val abort=abortReason(reason,!bound || Lab.available(),!bound || Lab.granted(),screen.failure)
                if(abort.isNotEmpty()){
                    reason=abort
                    if(screen.failure.isNotEmpty())issue="Erro interno • vídeo"
                    break
                }
                val s=((System.nanoTime()-start)/1000000000L).toInt().coerceAtMost(secs-1)
                if(s!=last){
                    val route=sound.communicationDevice?.type?:0
                    if(route!=lastRoute){events.add("rota $s s: $route");lastRoute=route}
                    if(full && s>=10 && (if(i.getBooleanExtra("bt",true)) route !in listOf(7,8,26,27) else route!=2))routeOk=false
                    val msg=if(full)Lab.steps[s/10] else title.substringAfter("• ")
                    Lab.status.value="$msg  ·  $s / $secs s"
                    notifications.notify(44,notice(Lab.status.value))
                    if(full && s%10==0)runCatching {
                        getSystemService(VibratorManager::class.java).defaultVibrator.vibrate(VibrationEffect.createOneShot(120,100))
                    }
                    last=s
                }
                Thread.sleep(100)
            }
        }catch(t:Throwable){
            events.add("falha:"+t.javaClass.simpleName)
            issue=if(t is SecurityException)"Bloqueado" else "Erro interno • "+t.javaClass.simpleName
        }finally{
            finishing=true
            duration=if(start==0L)0 else min(secs*1000,((System.nanoTime()-start)/1000000L).toInt())
            runCatching{tone?.release()}
            if(bound)bridge.close()
            runCatching{screen.finish()}
            runCatching{projection?.stop()}
            Lab.meters.value=listOf(-100,-100,-100)
        }
        Lab.status.value="Analisando arquivos…"
        notifications.notify(44,notice("Gravação encerrada • analisando"))
        try{
            info.put("erroVídeo",screen.failure).put("ms",duration).put("quadros",screen.frames).put("fpsAlvo",screen.fps).put("rotaCompatível",routeOk)
            val tracks=mutableMapOf<Int,Track>()
            for(ch in channels){
                val raw=File(dir,"$ch.raw")
                if(raw.length()>12 && duration>0){
                    val tr=readTrack(raw,start,duration)
                    tracks[ch]=tr
                    wav(File(dir,"$ch.wav"),tr.x)
                    info.put(Lab.names[ch],JSONObject().put("picoDb",tr.peak).put("rmsDbPorSegundo",JSONArray(tr.seconds))
                        .put("lacunasMs",tr.lostMs).put("inícioMs",tr.offsetMs))
                }
            }
            val corr=if(tracks.size==2)correlation(tracks[0]!!.x,tracks[1]!!.x) else 0.0
            val delay=screen.firstUs-start/1000
            val validTime=delay in -200000..3000000
            info.put("correlação",corr).put("tempoVídeoUs",if(validTime)delay else JSONObject.NULL)
                .put("sincronia","Pendente de verificação audiovisual")
            val videoOk=test<8 || screen.frames>=2 && screen.failure.isEmpty()
            if(full && videoOk && tracks.isNotEmpty()){
                combine(dir,tracks.values,if(validTime)max(0,delay) else 0)
                val extractor=MediaExtractor()
                try {
                    extractor.setDataSource(File(dir,"final.mp4").path)
                    val streams=(0 until extractor.trackCount).map{extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)}
                    check("video/avc" in streams && "audio/mp4a-latm" in streams)
                    info.put("faixasMP4",JSONArray(streams))
                } finally {extractor.release()}
            }
            val result=when{
                issue.isNotEmpty()->issue
                reason.isNotEmpty()->"Inconclusivo • interrompido"
                events.any{it.contains("SecurityException")}->"Bloqueado"
                events.any{it.contains("NoSuch")||it.contains("ClassNotFound")}->"Incompatível"
                events.any{it.contains("ERROR")||it.contains("READ:")}->"Erro interno • fonte"
                else->verdict(tracks,channels,full,videoOk,false,routeOk,corr>0.96)
            }
            save(result)
        }catch(t:Throwable){save("Erro interno • "+t.javaClass.simpleName)}
        finally{dir.listFiles()?.filter{it.extension in listOf("raw","tmp")}?.forEach{it.delete()}}
    }
    private fun reference():AudioTrack {
        val x=ShortArray(RATE*3){(4000*sin(2*PI*440*it/RATE)).toInt().toShort()}
        return AudioTrack.Builder().setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build())
            .setAudioFormat(AudioFormat.Builder().setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
            .setBufferSizeInBytes(x.size*2).setTransferMode(AudioTrack.MODE_STATIC).build()
            .apply{write(x,0,x.size);setLoopPoints(0,x.size,2);play()}
    }
}
private fun kotlinx.coroutines.flow.MutableStateFlow<List<Int>>.updateMeter(ch:Int,db:Int){
    synchronized(this){value=value.toMutableList().apply{set(ch,db)}}
}
