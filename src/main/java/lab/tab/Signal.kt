package lab.tab

import java.io.*
import kotlin.math.*
import java.nio.*

const val RATE=48000
fun db(v:Double)=if(v<=0) -100 else (20*log10(v/32768)).roundToInt().coerceIn(-100,0)
fun level(b:ByteArray,n:Int):Int {
    var sum=0.0
    for(i in 0 until n-1 step 2){
        val x=(b[i].toInt() and 255)+(b[i+1].toInt() shl 8)
        sum+=x.toDouble()*x
    }
    return db(sqrt(sum/max(1,n/2)))
}
fun correlation(a:ShortArray,b:ShortArray):Double {
    var x=0.0;var y=0.0;var z=0.0
    for(i in 0 until min(a.size,b.size)){
        x+=a[i]*a[i];y+=b[i]*b[i];z+=a[i]*b[i]
    }
    return if(x*y>0) abs(z)/sqrt(x*y) else 0.0
}
data class Track(val x:ShortArray,val seconds:List<Int>,val peak:Int,val lostMs:Int,val offsetMs:Int,val coverage:IntArray?=null) {
    val frames by lazy {activity(x)}
    fun active(from:Int=0,to:Int=seconds.size):Boolean {
        var count=0
        for(i in from*50 until min(to*50,frames.size))if(frames[i])count++
        return count>=50
    }
}
fun readTrack(file:File,start:Long,duration:Int,recover:Boolean=false):Track {
    require(duration in 1..60000)
    val out=ShortArray((duration.toLong()*RATE/1000L).toInt())
    val coverage=IntArray((out.size+STEP-1)/STEP)
    // Later blocks overwrite PCM. Count only positions present in the final timeline.
    val written=java.util.BitSet(out.size)
    var pos=0
    var lastTimestamp=Long.MIN_VALUE
    var peak=0
    val buf=ByteArray(1920)
    DataInputStream(file.inputStream().buffered()).use { input ->
        while(input.available()>0){
            if(recover && input.available()<12)break
            val timestamp=input.readLong()
            val n=input.readInt()
            require(n in 2..buf.size && n%2==0)
            if(recover && input.available()<n)break
            input.readFully(buf,0,n)
            val delta=Math.subtractExact(timestamp,start)
            require(delta in -1000000000L..61000000000L)
            val sample=(delta*RATE/1000000000L).toInt()
            // Keep the original jitter tolerance for advancing timestamps only.
            if(pos==0 || timestamp<=lastTimestamp || abs(sample-pos)>RATE/20)pos=sample
            lastTimestamp=timestamp
            val lo=max(0,pos)
            val hi=min(out.size,pos+n/2)
            if(lo<hi)written.set(lo,hi)
            for(i in 0 until n step 2){
                val s=(buf[i].toInt() and 255)+(buf[i+1].toInt() shl 8)
                if(pos in out.indices)out[pos]=s.toShort()
                pos++
            }
        }
    }
    val levels=(out.indices step RATE).map { first ->
        val end=min(out.size,first+RATE)
        var sum=0.0
        for(i in first until end){
            if(written[i])coverage[i/STEP]++
            peak=max(peak,abs(out[i].toInt()))
            sum+=out[i]*out[i]
        }
        db(sqrt(sum/(end-first)))
    }
    val first=written.nextSetBit(0)
    return Track(out,levels,db(peak.toDouble()),(out.size-written.cardinality())/48,
        if(first<0)-1 else first/48,coverage)
}
fun wav(f:File,x:ShortArray){
    val tmp=File(f.parentFile,f.name+".part")
    tmp.outputStream().buffered().use { out ->
        val h=ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        h.put("RIFF".toByteArray()).putInt(36+x.size*2).put("WAVEfmt ".toByteArray())
            .putInt(16).putShort(1).putShort(1).putInt(RATE).putInt(RATE*2)
            .putShort(2).putShort(16).put("data".toByteArray()).putInt(x.size*2)
        out.write(h.array())
        val bytes=ByteBuffer.allocate(16384).order(ByteOrder.LITTLE_ENDIAN)
        for(s in x){
            bytes.putShort(s)
            if(!bytes.hasRemaining()){
                out.write(bytes.array())
                bytes.clear()
            }
        }
        out.write(bytes.array(),0,bytes.position())
    }
    check(tmp.length()==44L+2L*x.size && tmp.renameTo(f))
}
fun verdict(tracks:Map<Int,Track>,required:List<Int>,full:Boolean,videoOk:Boolean,cut:Boolean,routeOk:Boolean?,duplicate:Boolean):String {
    if(cut)return "Inconclusivo • interrompido"
    if(!videoOk)return "Parcial • vídeo ausente"
    if(!tracks.keys.containsAll(required))return "Parcial • falta fonte"
    if(tracks.values.any{!it.active()})return "Silenciado ou sem sinal útil • causa não confirmada"
    if(duplicate)return "Inconclusivo • possível duplicação"
    if(tracks.values.any { it.lostMs>1500 })return "Inconclusivo • lacunas de áudio"
    if(required.containsAll(listOf(0,1)) &&
        simultaneousMs(tracks.getValue(0).frames,tracks.getValue(1).frames,full)<1000)
        return "Inconclusivo • sem sobreposição suficiente"
    if(!full && required.containsAll(listOf(0,1)) &&
        (!tracks.getValue(0).active(0,5) || !tracks.getValue(1).active(5,10)))
        return "Inconclusivo • repita as falas individuais"
    if(1 in required && routeOk!=true)return if(routeOk==false)
        "Inconclusivo • rota divergente" else "Inconclusivo • rota não confirmada"
    if(full && (
            tracks[0]?.active(10,20)!=true || tracks[1]?.active(20,30)!=true))
        return "Inconclusivo • confira rota, falas e lacunas"
    return "Conferir gravação"
}

fun abortReason(stopped:String, connected:Boolean, authorized:Boolean, videoError:String):String = when{
    stopped.isNotEmpty()->stopped
    !connected->"Shizuku desconectado"
    !authorized->"acesso perdido"
    videoError.isNotEmpty()->"codificador indisponível"
    else->""
}

// Recovery never upgrades the verdict. Keep the original for a second attempt.
fun recoverWavs(dir:File,start:Long,duration:Int):List<Int> {
    val recovered=mutableListOf<Int>()
    for(ch in 0..2){
        val raw=File(dir,"$ch.raw")
        if(raw.length()<=12)continue
        runCatching {
            val t=readTrack(raw,start,duration,true)
            check(t.offsetMs>=0 && t.offsetMs<duration)
            wav(File(dir,"$ch.wav"),t.x)
            recovered.add(ch)
        }
    }
    return recovered
}
