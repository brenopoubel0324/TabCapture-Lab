package lab.tab

import kotlin.math.*

private fun ByteArray.pcm(i:Int)=(this[i].toInt() and 255)+(this[i+1].toInt() shl 8)
class StereoStats {
    var left=0
    var right=0
    var peakLeft=-100
    var peakRight=-100
}

fun monoInPlace(bytes:ByteArray,size:Int,channels:Int,stats:StereoStats?=null):Int {
    require(channels in 1..2 && size in 0..bytes.size && size%(2*channels)==0)
    if(channels==1 || size==0)return size
    var l=0L;var r=0L;var m=0L
    for(i in 0 until size step 4){
        val a=bytes.pcm(i)
        val b=bytes.pcm(i+2)
        val mean=(a+b)/2
        l+=a*a;r+=b*b;m+=mean*mean
    }
    // A drop of more than 12 dB relative to the stronger side suggests cancellation.
    val cancel=m*16<max(l,r)
    stats?.apply{
        peakLeft=max(peakLeft,db(sqrt(l*4.0/size)))
        peakRight=max(peakRight,db(sqrt(r*4.0/size)))
        if(cancel)if(l>=r)left++ else right++
    }
    var j=0
    for(i in 0 until size step 4){
        val sample=if(cancel)bytes.pcm(if(l>=r)i else i+2) else (bytes.pcm(i)+bytes.pcm(i+2))/2
        bytes[j++]=sample.toByte()
        bytes[j++]=(sample shr 8).toByte()
    }
    return j
}

// Carry phase across short reads. Linear interpolation has one input frame of latency.
class PcmNormalizer(val rate:Int,val channels:Int){
    init {require(rate in 8000..96000 && channels in 1..2)}
    val input=ByteArray(rate/50*channels*2)
    val output=ByteArray(STEP*2)
    val stats=StereoStats()
    var frames=0L
        private set
    private var previous=0
    private var phase=0
    fun timestamp(ns:Long,position:Long)=ns+frames*1000000000L/RATE-position*1000000000L/rate
    fun convert(bytes:Int):Int {
        val n=monoInPlace(input,bytes,channels,stats)
        if(rate==RATE){
            input.copyInto(output,0,0,n)
            frames+=n/2
            return n
        }
        var j=0
        for(i in 0 until n step 2){
            val sample=input.pcm(i)
            if(frames==0L)previous=sample
            while(phase<RATE){
                val value=previous+((sample-previous).toLong()*phase/RATE).toInt()
                output[j++]=value.toByte()
                output[j++]=(value shr 8).toByte()
                frames++
                phase+=rate
            }
            previous=sample
            phase-=RATE
        }
        return j
    }
}

fun referencePcm()=ShortArray(RATE*2){
    if(it<RATE)(4000*sin(2*PI*440*it/RATE)).toInt().toShort() else 0
}

data class Pattern(val tonePercent:Int,val quietPercent:Int,val blocks:Int){
    val matches get()=blocks>=140 && min(tonePercent,quietPercent)>=80
}

fun measureReference(x:ShortArray):Pattern {
    val size=RATE/10
    val coeff=2*cos(2*PI*440/RATE)
    val blocks=IntArray(x.size/size){k->
        var a=0.0;var b=0.0;var energy=0.0
        for(i in k*size until (k+1)*size){
            val v=x[i].toDouble()
            val next=v+coeff*a-b
            b=a;a=next;energy+=v*v
        }
        when{
            db(sqrt(energy/size))<=-58->0
            2*(a*a+b*b-coeff*a*b)>=0.65*size*energy->1
            else->-1
        }
    }
    // The recording window opens after playback starts. Ignore boundary bins.
    return (0..19).map{phase->
        var tone=0;var quiet=0;var on=0;var off=0
        for(i in blocks.indices)when((i+phase)%20){
            in 1..8->{on++;if(blocks[i]==1)tone++}
            in 11..18->{off++;if(blocks[i]==0)quiet++}
        }
        Pattern(100*tone/max(1,on),100*quiet/max(1,off),blocks.size)
    }.maxBy{min(it.tonePercent,it.quietPercent)*201+it.tonePercent+it.quietPercent}
}

class ReferenceFailure(val step:String):Exception()
fun verifyPlayback(write:()->Int,initialized:()->Boolean,loop:()->Int,play:()->Boolean,
                   advanced:()->Boolean,report:(String)->Unit){
    val count=write()
    report("WRITE_$count")
    if(count!=RATE*2)throw ReferenceFailure("WRITE")
    if(!initialized())throw ReferenceFailure("STATE")
    val code=loop()
    report("LOOP_$code")
    if(code!=0)throw ReferenceFailure("LOOP")
    if(!play())throw ReferenceFailure("PLAY")
    if(!advanced())throw ReferenceFailure("HEAD")
    report("ADVANCING")
}

fun controlResult(base:String,mediaTest:Boolean,pattern:Pattern?):String =
    if(mediaTest && base=="Conferir gravação" && pattern?.matches!=true)
        "Inconclusivo • padrão de 440 Hz ausente ou incompleto"
    else base
