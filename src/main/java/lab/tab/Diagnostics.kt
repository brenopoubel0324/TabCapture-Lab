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

data class MicFormat(val rate:Int,val channels:Int)
private val formats=listOf(MicFormat(RATE,1),MicFormat(RATE,2),MicFormat(44100,1),
    MicFormat(16000,1),MicFormat(0,1)) // 0 leaves the sample rate to Android.

// Only negotiate construction. Never retry a denied request or startRecording().
fun <T> negotiateMic(trace:Stage, build:(MicFormat)->T):T {
    for((index,format) in formats.withIndex()){
        trace.step("MIC_REQUEST_${format.rate}_${format.channels}")
        try{return build(format)}
        catch(e:Exception){
            if(index==formats.lastIndex || (e !is UnsupportedOperationException && e !is IllegalArgumentException) ||
                generateSequence<Throwable>(e){it.cause}.take(12).any{it is SecurityException || it is PermissionMissing})throw e
            trace.recovered(e)
        }
    }
    error("unreachable")
}

fun bufferBytes(min:Int,rate:Int,channels:Int):Int {
    require(min in 1..1048576 && rate in 8000..96000 && channels in 1..2)
    val frame=2*channels
    return maxOf(rate/5*frame,((min*2+frame-1)/frame)*frame)
}
