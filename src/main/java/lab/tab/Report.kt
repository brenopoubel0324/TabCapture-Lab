package lab.tab

import org.json.JSONArray
import org.json.JSONObject

private fun Levels.json()=JSONObject().put("sinal",status).put("ativosMs",activeMs)
    .put("medidosMs",measuredMs).put("picoDb",peak?:JSONObject.NULL).put("rmsDb",rms?:JSONObject.NULL)

fun JSONObject.transport(channels:List<Int>,events:List<String>,routes:Routes) {
    put("rotaSolicitada",routes.requested?:JSONObject.NULL)
    put("saídasComunicação",JSONArray(routes.observed))
    put("rotaCompatível",routes.compatible()?:JSONObject.NULL)
    for(ch in channels){
        val messages=events.filter{it.startsWith("$ch:")}.map{it.substringAfter(':')}
        val inputs=messages.filter{it.startsWith("INPUT:")}.map{it.substringAfter(':').toIntOrNull()?:0}
        put("iniciou$ch","STEP:RECORD_STARTED" in messages)
        put("amostras$ch",messages.any{it.startsWith("READY:")})
        put("entrada$ch",JSONObject().put("fonte",if(ch==0)"MIC" else "mix virtual")
            .put("tiposAndroid",JSONArray(inputs)).put("silenciamento",when{
                "SILENCED:true" in messages->true
                "SILENCED:false" in messages && "SILENCED:unknown" !in messages->false
                else->JSONObject.NULL
            }))
        if(ch!=0)put("políticaRegistrada","STEP:POLICY_RESULT_0" in messages)
    }
}

fun JSONObject.signalDetails(tracks:Map<Int,Track>,dual:Boolean,full:Boolean){
    for((ch,t) in tracks)put(Lab.names[ch],t.levels().json().put("rmsDbPorSegundo",JSONArray(t.seconds))
        .put("lacunasMs",t.lostMs).put("inícioMs",t.offsetMs))
    if(!dual)return
    val report=JSONArray()
    for(w in windows(full)){
        val start=w.from*RATE
        val end=w.to*RATE
        val o=JSONObject().put("fase",w.label).put("deS",w.from).put("atéS",w.to)
        for(ch in 0..1){
            val level=tracks[ch]?.levels(start,end)
            o.put(Lab.names[ch],level?.json()?:JSONObject.NULL)
            if(ch==0 && w.label=="remota" || ch==1 && w.label=="local")
                o.put("atividadeNaOutraFaixa",level?.let{if(it.measuredMs==0)null else it.activeMs>=1000}?:JSONObject.NULL)
        }
        val a=tracks[0]?.x
        val b=tracks[1]?.x
        if(a!=null && b!=null && minOf(a.size,b.size)>=end){
            val e=echo(a.copyOfRange(start,end),b.copyOfRange(start,end))
            o.put("trechosSimilaresMs",e.matchedMs).put("possívelEcoOuDuplicação",e.suspect)
        }
        report.put(o)
    }
    put("janelas",report)
}
