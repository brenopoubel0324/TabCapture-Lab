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
        val gate=SourceGate(channels)
        val bridge=Bridge(this,{events.add(it)}){if(!finishing)reason="Shizuku desconectado"}
        val meter=object:IMeter.Stub(){
            override fun report(channel:Int,db:Int,message:String){
                gate.report(channel,message)
                if(!finishing)Lab.meters.updateMeter(channel,db)
                if(message.isNotEmpty())events.add("$channel:$message")
            }
        }
        var projection:MediaProjection?=null
        val screen=Screen(dir)
        var tone:AudioTrack?=null
        var start=0L
        var duration=0
        val routes=Routes(if(test !in listOf(6,7,9) || !i.hasExtra("bt"))null else if(i.getBooleanExtra("bt",true))"Bluetooth" else "alto-falante")
        info.put("rotaSolicitada",routes.requested?:JSONObject.NULL)
        var issue=""
        var lastRoute=""
        var bound=false
        var drained=true
        var requestedWriter=false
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
                bridge.open(info)
            }
            if(reason.isNotEmpty()){save("Inconclusivo • interrompido");return}
            val preparing=System.nanoTime()
            val prepareUntil=preparing+8_000_000_000L
            if(test==5){
                Lab.status.value="Preparando tom de 440 Hz…"
                tone=reference(events)
            }
            for(ch in channels){
                if(reason.isNotEmpty())break
                ParcelFileDescriptor.open(File(dir,"$ch.raw"),ParcelFileDescriptor.MODE_CREATE or ParcelFileDescriptor.MODE_WRITE_ONLY).use{
                    requestedWriter=true
                    remote!!.begin(it,ch,prepareUntil+secs*1000000000L,meter)
                }
            }
            while(!gate.ready() && gate.error.isEmpty() && reason.isEmpty() && System.nanoTime()<prepareUntil){
                Lab.status.value="Aguardando amostras de "+gate.missing().joinToString{Lab.names[it]}
                if(!Lab.granted())reason="acesso perdido"
                Thread.sleep(25)
            }
            info.put("preparoMs",(System.nanoTime()-preparing)/1000000L)
            if(!gate.ready() || reason.isNotEmpty()){
                events.add("sem confirmação: "+gate.missing().joinToString())
                throw CaptureNotReady()
            }
            if(projection!=null) {
                val bounds=getSystemService(WindowManager::class.java).maximumWindowMetrics.bounds
                screen.start(projection,bounds.width(),bounds.height(),resources.displayMetrics.densityDpi)
            }
            if(!gate.ready() || reason.isNotEmpty() || System.nanoTime()>=prepareUntil)throw CaptureNotReady()
            start=System.nanoTime()
            val deadline=start+secs*1000000000L
            remote?.commitWindow(start,deadline)
            info.put("origemNs",start).put("ms",secs*1000)
            save("Inconclusivo • sessão em andamento ou interrompida")
            var last=-1
            while(reason.isEmpty() && System.nanoTime()<deadline){
                if(gate.error.isNotEmpty())break
                val abort=abortReason(reason,!bound || Lab.available(),!bound || Lab.granted(),screen.failure)
                if(abort.isNotEmpty()){
                    reason=abort
                    if(screen.failure.isNotEmpty())issue="Erro interno • vídeo"
                    break
                }
                val s=((System.nanoTime()-start)/1000000000L).toInt().coerceAtMost(secs-1)
                if(s!=last){
                    if(routes.requested!=null){
                        val mode=runCatching{sound.mode}.getOrDefault(-1)
                        val type=runCatching{sound.communicationDevice?.type}.getOrNull()?:0
                        if(lastRoute!="$mode/$type"){
                            events.add("rota $s s: $type modo $mode")
                            lastRoute="$mode/$type"
                        }
                        if(!full || s>=10)routes.sample(mode,type)
                    }
                    val msg=when{
                        full->Lab.steps[s/10]
                        test==7->listOf("Fale só você","Só a outra pessoa fala","Falem juntos")[s/5]
                        else->title.substringAfter("• ")
                    }
                    Lab.status.value="$msg  ·  $s / $secs s"
                    notifications.notify(44,notice(Lab.status.value))
                    if((full && s%10==0) || (test==7 && s%5==0))runCatching {
                        getSystemService(VibratorManager::class.java).defaultVibrator.vibrate(VibrationEffect.createOneShot(120,100))
                    }
                    last=s
                }
                Thread.sleep(100)
            }
        }catch(e:ReferenceFailure){
            events.add("TONE:FAILED:"+e.step)
            issue="Inconclusivo • falha na reprodução do tom"
        }catch(_:CaptureNotReady){
            if(gate.error.isEmpty() && reason.isEmpty())issue="Inconclusivo • tempo de preparo esgotado"
        }catch(t:Throwable){
            events.add(diagnostic("SESSION",t))
            issue=if(t is SecurityException)"Bloqueado" else "Erro interno • "+t.javaClass.simpleName
        }finally{
            finishing=true
            duration=if(start==0L)0 else min(secs*1000,((System.nanoTime()-start)/1000000L).toInt())
            runCatching{tone?.release()}
            if(bound)drained=bridge.close() || !requestedWriter
            runCatching{screen.finish()}
            runCatching{projection?.stop()}
            Lab.meters.value=listOf(-100,-100,-100)
        }
        Lab.status.value="Analisando arquivos…"
        notifications.notify(44,notice("Gravação encerrada • analisando"))
        info.put("escritaFinalizada",drained).put("silenciadasPeloSistema",JSONArray(gate.blockedChannels()))
        info.transport(channels,events,routes)
        val rawFiles=channels.filter{File(dir,"$it.raw").length()>0}
        if(!drained){
            save("Inconclusivo • fim da escrita não confirmado")
            return
        }
        try{
            info.put("erroVídeo",screen.failure).put("ms",duration).put("quadros",screen.frames).put("fpsAlvo",screen.fps)
            val tracks=mutableMapOf<Int,Track>()
            for(ch in channels){
                val raw=File(dir,"$ch.raw")
                if(raw.length()>12 && duration>0){
                    val tr=readTrack(raw,start,duration)
                    tracks[ch]=tr
                    wav(File(dir,"$ch.wav"),tr.x)
                }
            }
            val pattern=if(test==5)tracks[2]?.let{measureReference(it.x)} else null
            if(pattern!=null)info.put("referência440",JSONObject().put("tomPct",pattern.tonePercent)
                .put("pausasPct",pattern.quietPercent).put("blocos100ms",pattern.blocks).put("confere",pattern.matches))
            info.signalDetails(tracks,channels.size==2,full)
            val echo=if(tracks.size==2){
                val a=tracks.getValue(0)
                val b=tracks.getValue(1)
                info.put("sobreposiçãoMs",simultaneousMs(a.frames,b.frames,full))
                echo(a.x,b.x)
            }else Echo()
            info.put("atrasoMs",echo.lagSamples/48.0).put("trechosSimilaresMs",echo.matchedMs)
            val delay=screen.firstUs-start/1000
            val validTime=delay in -200000..3000000
            info.put("correlação",echo.peak).put("tempoVídeoUs",if(validTime)delay else JSONObject.NULL)
                .put("sincronia","Pendente de verificação audiovisual")
            val videoOk=test<8 || screen.frames>=2 && screen.failure.isEmpty()
            if(full && videoOk && tracks.isNotEmpty() && reason.isEmpty() && issue.isEmpty() && gate.error.isEmpty()){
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
                events.any{it.contains(":ERROR:") && it.contains("SecurityException")}->"Bloqueado"
                events.any{it.contains(":ERROR:") && (it.contains("NoSuch")||it.contains("ClassNotFound"))}->"Incompatível"
                events.any{it.contains("ERROR:NoSamples")}->"Inconclusivo • fonte sem amostras"
                events.any{it.contains("READ:")}->"Inconclusivo • erro de leitura da fonte"
                events.any{it.contains("ERROR:")}->"Erro interno • fonte"
                gate.blockedChannels().isNotEmpty()->"Silenciado pelo Android • "+gate.blockedChannels().joinToString{Lab.names[it]}
                else->controlResult(verdict(tracks,channels,full,videoOk,false,routes.compatible(),echo.suspect),test==5,pattern)
            }
            save(result)
            cleanupAudio(dir,channels,result=="Conferir gravação" && rawFiles.size==channels.size)
        }catch(t:Throwable){save("Erro interno • "+t.javaClass.simpleName)}
        finally{File(dir,"mix.tmp").delete()}
    }
    private fun reference(events:MutableList<String>):AudioTrack {
        val x=referencePcm()
        var track:AudioTrack?=null
        try{
            val t=AudioTrack.Builder().setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build())
                .setAudioFormat(AudioFormat.Builder().setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
                .setBufferSizeInBytes(x.size*2).setTransferMode(AudioTrack.MODE_STATIC).build()
            track=t
            verifyPlayback({t.write(x,0,x.size)},{t.state==AudioTrack.STATE_INITIALIZED},
                {t.setLoopPoints(0,x.size,11)},{t.play();t.playState==AudioTrack.PLAYSTATE_PLAYING},{
                    val until=System.nanoTime()+1500000000L
                    while(reason.isEmpty() && t.playbackHeadPosition==0 && System.nanoTime()<until)Thread.sleep(20)
                    reason.isEmpty() && t.playbackHeadPosition>0
                }){events.add("TONE:$it")}
            return t
        }catch(e:Throwable){
            runCatching{track?.release()}
            events.add(diagnostic("TONE",e))
            throw (e as? ReferenceFailure ?: ReferenceFailure("SETUP"))
        }
    }
}
private fun kotlinx.coroutines.flow.MutableStateFlow<List<Int>>.updateMeter(ch:Int,db:Int){
    synchronized(this){value=value.toMutableList().apply{set(ch,db)}}
}

private class CaptureNotReady:Exception()
