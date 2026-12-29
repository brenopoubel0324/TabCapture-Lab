package lab.tab

import android.content.*
import android.media.*
import android.os.*
import android.os.Process
import kotlin.concurrent.thread
import kotlin.system.exitProcess
import org.json.JSONObject
import java.io.*
import java.util.concurrent.atomic.AtomicBoolean

// Runs only inside a Shizuku UserService. No app files are opened by the shell.
class ShellAudio(private val base: Context) : ILab.Stub() {
    private val owner = base.packageManager.getPackageUid(BuildConfig.APPLICATION_ID,0)
    private val running = AtomicBoolean(true)
    private val jobs = mutableListOf<Thread>()
    private val context by lazy {
        check(Process.myUid()==2000)
        base.createPackageContext("com.android.shell",0)
    }
    private fun authorize() {
        check(Binder.getCallingUid()==owner && Process.myUid()==2000)
    }
    override fun probe(): String {
        authorize()
        val identity=Binder.clearCallingIdentity()
        try {
            val o=JSONObject().put("uid",Process.myUid())
            for(p in listOf("RECORD_AUDIO","CAPTURE_AUDIO_OUTPUT","CAPTURE_VOICE_COMMUNICATION_OUTPUT","MODIFY_AUDIO_ROUTING")) {
                o.put(p,context.checkPermission("android.permission.$p",Process.myPid(),Process.myUid())==android.content.pm.PackageManager.PERMISSION_GRANTED)
            }
            o.put("api",runCatching { Loop(context).checkApi(); "OK" }.getOrElse { it.javaClass.simpleName })
            return o.toString()
        } finally { Binder.restoreCallingIdentity(identity) }
    }
    @Synchronized override fun begin(output: ParcelFileDescriptor, channel:Int, deadlineNs:Long, client:IMeter) {
        authorize()
        require(channel in 0..2 && running.get() && jobs.size<2)
        val remaining=deadlineNs-System.nanoTime()
        require(remaining in 1L..61_000_000_000L)
        if(jobs.isEmpty()){
            client.asBinder().linkToDeath({exitProcess(0)},0)
            thread(isDaemon=true) {
                Thread.sleep(remaining/1_000_000+1000)
                exitProcess(0)
            }
        }
        jobs += thread(name="source-$channel") {
            val loop=Loop(context)
            var rec:AudioRecord?=null
            try {
                BufferedOutputStream(ParcelFileDescriptor.AutoCloseOutputStream(output)).use { file ->
                    if(context.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)!=android.content.pm.PackageManager.PERMISSION_GRANTED)
                        throw SecurityException("RECORD_AUDIO")
                    val r=if(channel==0) AudioRecord.Builder().setContext(context)
                        .setAudioSource(MediaRecorder.AudioSource.MIC).setAudioFormat(format())
                        .setBufferSizeInBytes(maxOf(19200,2*AudioRecord.getMinBufferSize(RATE,16,2))).build()
                        else loop.open(channel==1)
                    rec=r
                    r.startRecording()
                    check(r.recordingState==AudioRecord.RECORDSTATE_RECORDING)
                    val b=ByteArray(1920)
                    var next=0L
                    var samples=0L
                    var lastRoute=-1
                    val stamp=AudioTimestamp()
                    val data=DataOutputStream(file)
                    while(running.get() && System.nanoTime()<deadlineNs){
                        val n=r.read(b,0,b.size,AudioRecord.READ_BLOCKING)
                        if(n<=0){client.report(channel,-99,"READ:$n");break}
                        val now=System.nanoTime()
                        val hasTime=r.getTimestamp(stamp, AudioTimestamp.TIMEBASE_MONOTONIC)==0 && stamp.framePosition>0
                        val start=if(hasTime) stamp.nanoTime+(samples-stamp.framePosition)*1000000000L/RATE
                            else now-n*500000000L/RATE
                        samples+=n/2
                        data.writeLong(start)
                        data.writeInt(n)
                        data.write(b,0,n)
                        if(now>next){
                            val route=r.routedDevice?.type?:0
                            client.report(channel,level(b,n),if(route!=lastRoute)"READY:$route:${if(hasTime)"ts" else "approx"}" else "")
                            lastRoute=route
                            next=now+150000000
                        }
                    }
                }
            } catch(e:SecurityException) {
                runCatching {client.report(channel,-99,"ERROR:SecurityException")}
            } catch(t:Throwable) {
                val e=t.cause?:t
                runCatching {client.report(channel,-99,"ERROR:${e.javaClass.simpleName}")}
            } finally {
                runCatching { rec?.release() }
                loop.close()
                runCatching { output.close() }
            }
        }
    }
    @Synchronized override fun stop(){
        authorize()
        running.set(false)
        jobs.forEach {it.join(350)}
    }
    override fun destroy(){ running.set(false); exitProcess(0) }
}
private fun format()=AudioFormat.Builder().setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_IN_MONO)
    .setEncoding(AudioFormat.ENCODING_PCM_16BIT).build()

// Android audio-policy path also used by scrcpy. Restrict each mix to ONE usage.
private class Loop(val ctx:Context) {
    private fun type(s:String)=Class.forName("android.media.audiopolicy.$s")
    private val rule by lazy {type("AudioMixingRule")}
    private val mix by lazy {type("AudioMix")}
    private val policy by lazy {type("AudioPolicy")}
    private val rb by lazy {type("AudioMixingRule\$Builder")}
    private var active:Any?=null
    private fun registration(name:String)=AudioManager::class.java.getDeclaredMethod(name,policy).apply{ isAccessible=true }
    fun checkApi(){
        rb.getMethod("voiceCommunicationCaptureAllowed",Boolean::class.javaPrimitiveType)
        mix.getField("ROUTE_FLAG_LOOP_BACK_RENDER")
        policy.getMethod("createAudioRecordSink",mix)
        registration("registerAudioPolicyStatic")
        registration("unregisterAudioPolicyAsyncStatic")
    }
    fun open(voice:Boolean):AudioRecord {
        val builder=rb.getConstructor().newInstance()
        if(voice) rb.getMethod("voiceCommunicationCaptureAllowed",Boolean::class.javaPrimitiveType).invoke(builder,true)
        val attrs=AudioAttributes.Builder().setUsage(if(voice) AudioAttributes.USAGE_VOICE_COMMUNICATION else AudioAttributes.USAGE_MEDIA).build()
        rb.getMethod("addMixRule",Int::class.javaPrimitiveType,Any::class.java)
            .invoke(builder,rule.getField("RULE_MATCH_ATTRIBUTE_USAGE").getInt(null),attrs)
        val mb=type("AudioMix\$Builder")
        val maker=mb.getConstructor(rule).newInstance(rb.getMethod("build").invoke(builder))
        mb.getMethod("setFormat",AudioFormat::class.java).invoke(maker,format())
        mb.getMethod("setRouteFlags",Int::class.javaPrimitiveType).invoke(maker,mix.getField("ROUTE_FLAG_LOOP_BACK_RENDER").getInt(null))
        val m=mb.getMethod("build").invoke(maker)
        val pb=type("AudioPolicy\$Builder")
        val p=pb.getConstructor(Context::class.java).newInstance(ctx)
        pb.getMethod("addMix",mix).invoke(p,m)
        val ap=pb.getMethod("build").invoke(p)
        check(registration("registerAudioPolicyStatic").invoke(null,ap)==0)
        active=ap
        return policy.getMethod("createAudioRecordSink",mix).invoke(ap,m) as AudioRecord
    }
    fun close(){active?.let{runCatching{registration("unregisterAudioPolicyAsyncStatic").invoke(null,it)}}}
}
