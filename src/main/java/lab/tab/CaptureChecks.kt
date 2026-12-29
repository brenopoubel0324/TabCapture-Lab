package lab.tab

import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.*

class SourceGate(private val required:List<Int>) {
    private val ready=ConcurrentHashMap.newKeySet<Int>()
    private val silenced=ConcurrentHashMap.newKeySet<Int>()
    @Volatile var error=""
        private set
    fun report(ch:Int,msg:String){
        if(ch !in required)return
        when {
            msg.startsWith("READY:")->ready.add(ch)
            msg=="SILENCED:true"->silenced.add(ch)
            msg.startsWith("ERROR:") || msg.startsWith("READ:")->error="$ch:$msg"
        }
    }
    fun missing()=required.filterNot{it in ready}
    fun blockedChannels()=silenced.sorted()
    fun ready()=error.isEmpty() && missing().isEmpty()
}

fun awaitWriters(jobs:List<Thread>,timeoutMs:Long):Boolean {
    val until=System.nanoTime()+timeoutMs*1000000L
    for(job in jobs){
        val left=until-System.nanoTime()
        if(left>0)job.join(max(1L,left/1000000L))
    }
    return jobs.none{it.isAlive}
}

// Only discard recoverable originals after outputs and the database result are committed.
fun cleanupAudio(dir:File,channels:List<Int>,success:Boolean){
    if(!success || channels.any{File(dir,"$it.wav").length()<=44})return
    channels.forEach{ File(dir,"$it.raw").delete() }
}

const val STEP=960 // 20 ms at 48 kHz
fun activity(x:ShortArray):BooleanArray {
    val frames=BooleanArray(x.size/STEP)
    for(i in frames.indices){
        var power=0.0
        for(j in i*STEP until (i+1)*STEP)power+=x[j]*x[j]
        frames[i]=db(sqrt(power/STEP)) > -58
    }
    return frames
}
fun simultaneousMs(a:BooleanArray,b:BooleanArray,full:Boolean):Int {
    val from=if(full)1500 else 500
    val until=minOf(a.size,b.size,if(full)2000 else 750)
    var frames=0
    for(i in from until until)if(a[i] && b[i])frames++
    return frames*20
}

data class Echo(val peak:Double=0.0,val lagSamples:Int=0,val matchedMs:Int=0) {
    val suspect get()=matchedMs>=500
}

// Search both lag directions up to 200 ms. Locate peaks on box-filtered 2 kHz
// samples, then verify at 48 kHz to avoid aliasing and rounding a fractional ms.
private fun coarse(x:ShortArray)=IntArray(x.size/24){i->
    var sum=0
    for(j in i*24 until i*24+24)sum+=x[j]
    sum/24
}
private inline fun normalized(n:Int,a:(Int)->Int,b:(Int)->Int):Double {
    var xx=0.0;var yy=0.0;var xy=0.0
    for(i in 0 until n){
        val x=a(i);val y=b(i)
        xx+=x*x;yy+=y*y;xy+=x*y
    }
    return if(xx>0 && yy>0)abs(xy)/sqrt(xx*yy) else 0.0
}
fun echo(a:ShortArray,b:ShortArray):Echo {
    val x=coarse(a);val y=coarse(b)
    val n=min(x.size,y.size)
    var peak=0.0;var delay=0;var matched=0
    for(start in 0 until n-999 step 1000){
        var best=0.0;var offset=0
        for(lag in -400..400){
            val first=max(start,-lag)
            val count=min(start+1000,n-lag)-first
            val c=normalized(count,{x[first+it]},{y[first+lag+it]})
            if(c>best){best=c;offset=lag}
        }
        if(best<0.32)continue
        var score=0.0
        for(lag in max(-9600,offset*24-24)..min(9600,offset*24+24)){
            val first=max(start*24,-lag)
            val count=min((start+1000)*24,n*24-lag)-first
            val c=normalized(count,{a[first+it].toInt()},{b[first+lag+it].toInt()})
            if(c>peak){peak=c;delay=lag}
            score=max(score,c)
        }
        if(score>=0.85)matched+=500
    }
    return Echo(peak,delay,matched)
}
