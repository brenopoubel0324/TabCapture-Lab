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
data class Track(val x:ShortArray,val seconds:List<Int>,val peak:Int,val lostMs:Int,val offsetMs:Int) {
    fun active(from:Int=0,to:Int=seconds.size)=seconds.drop(from).take(max(0,to-from)).count{it> -58}>=2
}
fun readTrack(file:File,start:Long,duration:Int):Track {
    val out=ShortArray(duration*RATE/1000)
    var pos=0; var peak=0;var missing=0;var offset=-1
    val buf=ByteArray(1920)
    DataInputStream(file.inputStream().buffered()).use { input ->
        while(true){
            try {
                val timestamp=input.readLong()
                val n=input.readInt()
                require(n in 2..buf.size && n%2==0)
                input.readFully(buf,0,n)
                val sample=((timestamp-start)*RATE/1000000000L).toInt()
                if(offset<0)offset=max(0,sample/48)
                if(pos==0 || abs(sample-pos)>RATE/20){
                    missing+=max(0,sample-pos)
                    pos=sample
                }
                for(i in 0 until n step 2){
                    val s=(buf[i].toInt() and 255)+(buf[i+1].toInt() shl 8)
                    if(pos in out.indices){out[pos]=s.toShort();peak=max(peak,abs(s))}
                    pos++
                }
            }catch(_:EOFException){break}
        }
    }
    val levels=(out.indices step RATE).map { first ->
        val end=min(out.size,first+RATE)
        var sum=0.0
        for(i in first until end)sum+=out[i]*out[i]
        db(sqrt(sum/(end-first)))
    }
    return Track(out,levels,db(peak.toDouble()),(missing+max(0,out.size-pos))/48,offset)
}
fun wav(f:File,x:ShortArray){
    f.outputStream().buffered().use { out ->
        val h=ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        h.put("RIFF".toByteArray()).putInt(36+x.size*2).put("WAVEfmt ".toByteArray())
            .putInt(16).putShort(1).putShort(1).putInt(RATE).putInt(RATE*2)
            .putShort(2).putShort(16).put("data".toByteArray()).putInt(x.size*2)
        out.write(h.array())
        for(s in x){out.write(s.toInt());out.write(s.toInt() shr 8)}
    }
}
fun verdict(tracks:Map<Int,Track>,required:List<Int>,full:Boolean,videoOk:Boolean,cut:Boolean,routeOk:Boolean,duplicate:Boolean):String {
    if(cut)return "Inconclusivo • interrompido"
    if(!videoOk)return "Parcial • vídeo ausente"
    if(!tracks.keys.containsAll(required))return "Parcial • falta fonte"
    if(tracks.values.any{!it.active()})return "Silenciado"
    if(duplicate)return "Inconclusivo • possível duplicação"
    if(full && (!routeOk || tracks.values.any { it.lostMs>1500 } ||
            tracks[0]?.active(10,20)!=true || tracks[1]?.active(20,30)!=true ||
            (30..39).count{ (tracks[0]?.seconds?.getOrNull(it)?:-100)>-58 && (tracks[1]?.seconds?.getOrNull(it)?:-100)>-58 }<2))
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
