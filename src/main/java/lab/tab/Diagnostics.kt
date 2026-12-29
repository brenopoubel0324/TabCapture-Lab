package lab.tab

import java.util.UUID

// No free-form exception messages, filenames, binder dumps or device identifiers.
private val allowedOrigin=Regex("""(?:android|java|dalvik|kotlin|com\.android|lab\.tab|rikka\.shizuku)\.[a-zA-Z0-9_.$]+""")
private val symbol=Regex("""[A-Za-z0-9_$<>]+""")
private fun String.token()=if(length in 1..80 && matches(symbol))this else "unknown"
fun diagnostic(stage:String, failure:Throwable):String {
    val entries=generateSequence(failure){it.cause}.take(6).map { cause ->
        val frame=cause.stackTrace.firstOrNull{allowedOrigin.matches(it.className)}
        val where=if(frame==null)"unknown" else
            "${frame.className.take(112)}.${frame.methodName.token()}:${frame.lineNumber.coerceAtLeast(0)}"
        val hint=when(cause.message){
            "Cannot create AudioRecord"->":UNINITIALIZED"
            "Failed to build AudioRecord."->":SINK_BUILD"
            "Invalid mix: not part of this policy"->":MIX_NOT_OWNED"
            else->""
        }
        "${cause.javaClass.simpleName.token()}$hint@$where"
    }
    return stage.token()+":"+entries.joinToString(" <- ")
}
class Stage(private val emit:(String)->Unit){
    var name="INIT"
        private set
    fun step(tag:String){
        name=tag
        emit("STEP:$tag")
    }
    fun failure(t:Throwable)=diagnostic(name,t)
    fun recovered(t:Throwable)=emit("RETRY:"+failure(t))
}

class BindTimeout:Exception()
class BinderUnavailable:Exception()
class WrongProviderUid:Exception()
class PermissionMissing:Exception()

// Only retry during connection/probe. Never retry a recording or a denial.
fun <T> probeWithRetry(attempt:(String)->T, report:(Int,Exception)->Unit, pause:()->Unit):T {
    for(i in 1..2){
        try{return attempt("tabcapture-"+UUID.randomUUID())}
        catch(e:Exception){
            report(i,e)
            val causes=generateSequence<Throwable>(e){it.cause}.take(6).toList()
            if(i==2 || causes.any{it is SecurityException || it is PermissionMissing || it is WrongProviderUid} ||
                causes.none{it is BindTimeout || it is BinderUnavailable || it is IllegalStateException ||
                    it.javaClass.name=="android.os.DeadObjectException"}) throw e
            pause()
        }
    }
    error("unreachable")
}

fun monoInPlace(bytes:ByteArray,size:Int,channels:Int):Int {
    require(channels in 1..2 && size in 0..bytes.size && size%(2*channels)==0)
    if(channels==1)return size
    var j=0
    for(i in 0 until size step 4){
        val left=(bytes[i].toInt() and 255)+(bytes[i+1].toInt() shl 8)
        val right=(bytes[i+2].toInt() and 255)+(bytes[i+3].toInt() shl 8)
        val sample=(left+right)/2
        bytes[j++]=sample.toByte()
        bytes[j++]=(sample shr 8).toByte()
    }
    return j
}

// Only the construction step may negotiate a second format. No duplicate
// startRecording(), no retry for permission errors or after streaming starts.
fun <T> negotiateMic(trace:Stage, build:(stereo:Boolean)->T):T {
    return try {build(false)}
    catch(e:UnsupportedOperationException){
        if(generateSequence<Throwable>(e){it.cause}.take(6).any{it is SecurityException})throw e
        trace.recovered(e)
        trace.step("MIC_RETRY_STEREO")
        build(true)
    }
}
