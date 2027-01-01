package lab.tab

import kotlin.math.*

val audioPermissions=listOf("RECORD_AUDIO","CAPTURE_AUDIO_OUTPUT",
    "CAPTURE_VOICE_COMMUNICATION_OUTPUT","MODIFY_AUDIO_ROUTING","BYPASS_CONCURRENT_RECORD_AUDIO_RESTRICTION")

fun probePermissions(query:(String)->Boolean)=audioPermissions.associateWith{
    try{query(it)}catch(_:Exception){null}
}

fun chooseBuffer(min:Int,rate:Int,channels:Int,trace:Stage):Int? {
    trace.step("BUFFER_MIN_${rate}_$min")
    if(min !in 1..1048576){
        trace.step("BUFFER_DEFAULT_${rate}_$min")
        return null
    }
    return bufferBytes(min,rate,channels)
}

const val UNKNOWN="desconhecida"
fun callOutput(mode:Int,type:Int):String {
    // MODE_IN_COMMUNICATION only. A selected media output alone is not call evidence.
    if(mode!=3)return UNKNOWN
    return when(type){
        2->"alto-falante"
        7,26,27->"Bluetooth"
        1,3,4,11,12,22->"outra"
        else->UNKNOWN
    }
}
fun routeConfirmed(requested:String?,observed:List<String>,compatible:Boolean?)=
    compatible==true && (requested=="Bluetooth" || requested=="alto-falante") &&
        observed.isNotEmpty() && observed.all{it==requested}

fun micOpBlocked(mode:String?)=mode in listOf("deny","ignore","errored")

class Routes(val requested:String?){
    val observed=mutableListOf<String>()
    fun sample(mode:Int,type:Int){
        val output=callOutput(mode,type)
        if(observed.lastOrNull()!=output)observed.add(output)
    }
    fun compatible():Boolean?=when{
        requested==null || observed.isEmpty()->null
        observed.any{it!=UNKNOWN && it!=requested}->false
        UNKNOWN in observed->null
        else->true
    }
}

data class SpeechWindow(val label:String,val from:Int,val to:Int)
fun windows(full:Boolean):List<SpeechWindow>{
    val width=if(full)10 else 5
    val offset=if(full)10 else 0
    return listOf("local","remota","conjunta").mapIndexed{i,label->
        SpeechWindow(label,offset+i*width,offset+(i+1)*width)
    }
}
data class Levels(val status:String,val activeMs:Int,val measuredMs:Int,val peak:Int?,val rms:Int?)
fun Track.levels(from:Int=0,to:Int=x.size):Levels {
    val end=min(x.size,to)
    if(end<=from)return Levels("sem medição",0,0,null,null)
    var power=0.0
    var peak=0
    var samples=0
    var active=0
    for(i in from until end step STEP){
        val last=min(i+STEP,end)
        val count=coverage?.get(i/STEP)?: (last-i)
        samples+=count
        if(i/STEP<frames.size && frames[i/STEP])active+=20
        for(j in i until last){
            val v=abs(x[j].toInt())
            peak=max(peak,v)
            power+=v.toDouble()*v
        }
    }
    if(samples==0)return Levels("sem medição",0,0,null,null)
    val status=when{
        peak==0->"silêncio digital"
        active>=1000->"sinal útil"
        active==0->"nível baixo"
        else->"atividade breve"
    }
    return Levels(status,active,samples/48,db(peak.toDouble()),db(sqrt(power/samples)))
}

fun inputLabel(type:Int)=when(type){
    0->UNKNOWN
    15->"microfone interno"
    7->"Bluetooth SCO"
    26->"Bluetooth LE"
    3->"fone com fio"
    11,22->"USB"
    25->"submix virtual"
    else->"tipo Android $type"
}
