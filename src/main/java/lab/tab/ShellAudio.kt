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
    @Volatile private var windowStart=Long.MAX_VALUE
    @Volatile private var windowEnd=Long.MAX_VALUE
    private val jobs = mutableListOf<Thread>()
    private val context by lazy {
        check(Process.myUid()==2000)
        val pkg="com.android.shell"
        check(base.packageManager.getPackageUid(pkg,0)==Process.myUid())
        val shell=base.createPackageContext(pkg,0)
        // createPackageContext can inherit the host process op package. Attribute
        // only to the actual, verified shell identity of this UserService.
        object:ContextWrapper(shell){
            private val source=AttributionSource.Builder(Process.myUid()).setPackageName(pkg).build()
            override fun getOpPackageName()=pkg
            override fun getAttributionSource()=source
        }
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
            val trace=Stage{}
            val loop=Loop(context,trace)
            o.put("api",runCatching {
                loop.checkApi()
                trace.step("PROBE_SINK")
                o.put("sink",if(loop.builderSink()!=null)"context-builder" else "legacy")
                "OK"
            }.getOrElse {trace.failure(it)})
            o.put("atribuiçãoShell",context.attributionSource.uid==Process.myUid() &&
                context.attributionSource.packageName==context.opPackageName)
            return o.toString()
        } finally { Binder.restoreCallingIdentity(identity) }
    }
    @Synchronized override fun begin(output: ParcelFileDescriptor, channel:Int, deadlineNs:Long, client:IMeter) {
        authorize()
        require(channel in 0..2 && running.get() && jobs.size<2)
        val remaining=deadlineNs-System.nanoTime()
        require(remaining in 1L..69_000_000_000L)
        if(jobs.isEmpty()){
            client.asBinder().linkToDeath({exitProcess(0)},0)
            thread(isDaemon=true) {
                Thread.sleep(remaining/1_000_000+4000)
                exitProcess(0)
            }
        }
        jobs += thread(name="source-$channel") {
            var loop:Loop?=null
            var rec:AudioRecord?=null
            val trace=Stage{client.report(channel,-99,it)}
            try {
                trace.step("OPEN_DESCRIPTOR")
                BufferedOutputStream(ParcelFileDescriptor.AutoCloseOutputStream(output)).use { file ->
                    trace.step("AUDIO_PERMISSION")
                    if(context.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)!=android.content.pm.PackageManager.PERMISSION_GRANTED)
                        throw SecurityException("RECORD_AUDIO")
                    val r=if(channel==0) microphone(context,trace)
                        else Loop(context,trace).also{loop=it}.open(channel==1)
                    rec=r
                    trace.step("RECORD_STATE")
                    val count=r.channelCount
                    client.report(channel,-99,"FORMAT:${r.sampleRate}:$count:${r.audioFormat}:state=${r.state}")
                    check(r.state==AudioRecord.STATE_INITIALIZED && count in 1..2 &&
                        r.audioFormat==AudioFormat.ENCODING_PCM_16BIT && r.sampleRate==RATE)
                    trace.step("RECORD_START")
                    r.startRecording()
                    trace.step("RECORD_STARTED")
                    check(r.recordingState==AudioRecord.RECORDSTATE_RECORDING)
                    val b=ByteArray(1920*count)
                    trace.step("FIRST_READ")
                    var next=0L
                    var samples=0L
                    var lastRoute=-1
                    val stamp=AudioTimestamp()
                    var silence="unset"
                    var lastRead=System.nanoTime()
                    val data=DataOutputStream(file)
                    while(running.get() && System.nanoTime()<minOf(deadlineNs,windowEnd)){
                        val bytes=r.read(b,0,b.size,AudioRecord.READ_NON_BLOCKING)
                        if(bytes==0){
                            if(System.nanoTime()-lastRead>2_000_000_000L){
                                client.report(channel,-99,"ERROR:NoSamples");break
                            }
                            Thread.sleep(5)
                            continue
                        }
                        if(bytes<0){client.report(channel,-99,"READ:$bytes:${trace.name}");break}
                        val n=monoInPlace(b,bytes,count)
                        if(samples==0L)trace.step("STREAM")
                        val now=System.nanoTime()
                        lastRead=now
                        val hasTime=runCatching {
                            r.getTimestamp(stamp,AudioTimestamp.TIMEBASE_MONOTONIC)==0 &&
                                stamp.framePosition>0 && stamp.nanoTime>0
                        }.getOrDefault(false)
                        val start=if(hasTime) stamp.nanoTime+(samples-stamp.framePosition)*1000000000L/RATE
                            else now-n*500000000L/RATE
                        samples+=n/2
                        // Discard warm-up samples while the other source starts.
                        if(start>=windowStart && start<windowEnd){
                            data.writeLong(start)
                            data.writeInt(n)
                            data.write(b,0,n)
                        }
                        if(now>next){
                            val route=runCatching{r.routedDevice?.type}.getOrNull()?:0
                            val state=runCatching{r.activeRecordingConfiguration?.isClientSilenced}.getOrNull()?.toString()?:"unknown"
                            if(now>=windowStart && state!=silence){
                                silence=state
                                client.report(channel,level(b,n),"SILENCED:$state")
                            }
                            client.report(channel,level(b,n),if(route!=lastRoute)"READY:$route:${if(hasTime)"ts" else "approx"}" else "")
                            lastRoute=route
                            next=now+150000000
                        }
                    }
                }
            } catch(t:Throwable) {
                runCatching {client.report(channel,-99,"ERROR:"+trace.failure(t))}
            } finally {
                runCatching { rec?.release() }
                loop?.close()
                runCatching { output.close() }
            }
        }
    }
    @Synchronized override fun commitWindow(startNs:Long,endNs:Long){
        authorize()
        check(running.get() && windowStart==Long.MAX_VALUE && jobs.all{it.isAlive})
        require(endNs-startNs in 1L..60_000_000_000L)
        windowEnd=endNs
        windowStart=startNs
    }
    @Synchronized override fun stop():Boolean{
        authorize()
        running.set(false)
        return awaitWriters(jobs,3000)
    }
    override fun destroy(){ running.set(false); exitProcess(0) }
}
private fun format(mask:Int)=AudioFormat.Builder().setSampleRate(RATE).setChannelMask(mask)
    .setEncoding(AudioFormat.ENCODING_PCM_16BIT).build()

private fun recordBuilder(ctx:Context,mask:Int,trace:Stage):AudioRecord.Builder {
    val min=AudioRecord.getMinBufferSize(RATE,mask,AudioFormat.ENCODING_PCM_16BIT)
    val buffer=maxOf(if(mask==AudioFormat.CHANNEL_IN_MONO)19200 else 38400,min*2)
    trace.step("BUFFER_${min}_$buffer")
    return AudioRecord.Builder().setContext(ctx).setBufferSizeInBytes(buffer)
}

@android.annotation.SuppressLint("MissingPermission") // ShellAudio checks RECORD_AUDIO before this call.
private fun microphone(ctx:Context,trace:Stage):AudioRecord {
    fun build(mask:Int):AudioRecord {
        val builder=recordBuilder(ctx,mask,trace).setAudioSource(MediaRecorder.AudioSource.MIC)
            .setAudioFormat(format(mask))
        trace.step(if(mask==AudioFormat.CHANNEL_IN_MONO)"MIC_BUILD_MONO" else "MIC_BUILD_STEREO")
        return builder.build()
    }
    trace.step("MIC_CONFIG")
    return negotiateMic(trace){stereo->
        build(if(stereo)AudioFormat.CHANNEL_IN_STEREO else AudioFormat.CHANNEL_IN_MONO)
    }
}

// Android audio-policy path also used by scrcpy. Restrict each mix to ONE usage.
private class Loop(val ctx:Context,val trace:Stage) {
    private fun type(s:String)=Class.forName("android.media.audiopolicy.$s")
    private val rule by lazy {type("AudioMixingRule")}
    private val mix by lazy {type("AudioMix")}
    private val policy by lazy {type("AudioPolicy")}
    private val rb by lazy {type("AudioMixingRule\$Builder")}
    private var active:Any?=null
    private fun registration(name:String)=AudioManager::class.java.getDeclaredMethod(name,policy).apply{ isAccessible=true }
    fun builderSink()=try {
        policy.getMethod("createAudioRecordSink",mix,AudioRecord.Builder::class.java)
    }catch(_:NoSuchMethodException){null}
    fun checkApi(){
        trace.step("PROBE_RULE")
        rb.getMethod("addMixRule",Int::class.javaPrimitiveType,Any::class.java)
        rb.getMethod("voiceCommunicationCaptureAllowed",Boolean::class.javaPrimitiveType)
        trace.step("PROBE_MIX")
        type("AudioMix\$Builder").getConstructor(rule)
        mix.getField("ROUTE_FLAG_LOOP_BACK_RENDER")
        trace.step("PROBE_POLICY")
        type("AudioPolicy\$Builder").getConstructor(Context::class.java)
        policy.getMethod("createAudioRecordSink",mix)
        registration("registerAudioPolicyStatic")
        registration("unregisterAudioPolicyAsyncStatic")
    }
    fun open(voice:Boolean):AudioRecord {
        trace.step("RULE_CONFIG")
        val builder=rb.getConstructor().newInstance()
        if(voice) rb.getMethod("voiceCommunicationCaptureAllowed",Boolean::class.javaPrimitiveType).invoke(builder,true)
        val attrs=AudioAttributes.Builder().setUsage(if(voice) AudioAttributes.USAGE_VOICE_COMMUNICATION else AudioAttributes.USAGE_MEDIA).build()
        rb.getMethod("addMixRule",Int::class.javaPrimitiveType,Any::class.java)
            .invoke(builder,rule.getField("RULE_MATCH_ATTRIBUTE_USAGE").getInt(null),attrs)
        trace.step("RULE_BUILD")
        val built=rb.getMethod("build").invoke(builder)
        trace.step("MIX_CONFIG")
        val mb=type("AudioMix\$Builder")
        val maker=mb.getConstructor(rule).newInstance(built)
        mb.getMethod("setFormat",AudioFormat::class.java).invoke(maker,format(AudioFormat.CHANNEL_OUT_STEREO))
        mb.getMethod("setRouteFlags",Int::class.javaPrimitiveType).invoke(maker,mix.getField("ROUTE_FLAG_LOOP_BACK_RENDER").getInt(null))
        trace.step("MIX_BUILD")
        val m=mb.getMethod("build").invoke(maker)
        trace.step("POLICY_CONFIG")
        val pb=type("AudioPolicy\$Builder")
        val p=pb.getConstructor(Context::class.java).newInstance(ctx)
        pb.getMethod("addMix",mix).invoke(p,m)
        trace.step("POLICY_BUILD")
        val ap=pb.getMethod("build").invoke(p)
        trace.step("POLICY_REGISTER")
        val rc=registration("registerAudioPolicyStatic").invoke(null,ap) as Int
        trace.step("POLICY_RESULT_$rc")
        check(rc==0)
        active=ap
        trace.step("SINK_LOOKUP")
        val method=builderSink()
        val sink=if(method!=null){
            trace.step("SINK_CONFIG")
            val recorder=recordBuilder(ctx,AudioFormat.CHANNEL_IN_STEREO,trace)
            trace.step("SINK_BUILD_CONTEXT")
            method.invoke(ap,m,recorder)
        }else{
            trace.step("SINK_BUILD_LEGACY")
            policy.getMethod("createAudioRecordSink",mix).invoke(ap,m)
        }
        return checkNotNull(sink as? AudioRecord)
    }
    fun close(){active?.let{runCatching{registration("unregisterAudioPolicyAsyncStatic").invoke(null,it)}}}
}
