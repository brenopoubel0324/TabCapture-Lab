// Run the exact pure functions embedded in the standalone offline HTML.
const fs=require('node:fs'),path=require('node:path'),vm=require('node:vm');
const assert=require('node:assert/strict');
const html=fs.readFileSync(path.join(__dirname,'../windows/TabCapture-Diagnostico-0.1.4.html'),'utf8');
const analyze=vm.runInNewContext(html.split('<script>')[1].split('function add(')[0]+'\nanalyze');
const audio=(d,n=15)=>({lacunasMs:0,picoDb:d,rmsDbPorSegundo:Array(n).fill(d)});
const base={versão:'0.1.3',teste:'A06 • Comunicação',resultado:'Conferir gravação',
 amostras1:true,políticaRegistrada:true,eventos:['1:SILENCED:false'],Comunicação:audio(-24)};
let tests=0;
function check(mod,warn,text){
 const out=analyze({...base,...mod});
 assert.equal(out.warn,warn,out.lines.join('\n'));
 assert.ok(out.lines.join('\n').includes(text),text);
 tests++;
}
check({},false,'sinal útil');
check({Comunicação:audio(-120)},true,'silêncio digital');
check({Comunicação:audio(-100)},true,'silêncio digital');
check({Comunicação:audio(-68)},true,'nível baixo');
check({Comunicação:{}},true,'sem medição');
check({Comunicação:null},true,'sem medição');
check({Comunicação:audio(-20,1)},true,'incompleta');
check({eventos:['1:ERROR:SecurityException']},true,'recusa de acesso');
check({eventos:['1:READ:-6:STREAM']},true,'falha de leitura');
check({amostras1:false},true,'amostras sem confirmação');
check({políticaRegistrada:false},true,'política sem confirmação');
check({políticaRegistrada:undefined},true,'política sem confirmação');
check({eventos:['1:SILENCED:true','1:SILENCED:false']},true,'Android indicou silenciamento');
check({eventos:null},false,'silenciamento desconhecido');
check({versão:'0.1.4',entrada1:{fonte:'mix virtual',tiposAndroid:[25]},iniciou1:true},false,'Mix virtual · tipo Android 25');
check({versão:'0.1.4',confirmações:{comunicaçãoPreservada:false}},true,'Comunicação interrompida');
check({versão:'0.1.4',Comunicação:{medidosMs:0,sinal:'sinal útil'}},true,'sem medição');
const dual={teste:'A07',amostras0:true,sobreposiçãoMs:1000,
 Microfone:{rmsDbPorSegundo:[...audio(-20,5).rmsDbPorSegundo,...audio(-100,5).rmsDbPorSegundo,...audio(-20,5).rmsDbPorSegundo]},
 Comunicação:{rmsDbPorSegundo:[...audio(-100,5).rmsDbPorSegundo,...audio(-20,10).rmsDbPorSegundo]}};
check(dual,false,'conjunta (10–15 s)');
check({...dual,Microfone:audio(-20)},true,'atividade na outra faixa');
check({...dual,trechosSimilaresMs:500},true,'Possível eco');
check({...dual,Microfone:audio(-20,4)},true,'sem medição');
check({...dual,teste:'T01',quadros:2},true,'conjunta (30–40 s)');
check({...dual,versão:'0.1.4',janelas:[{fase:'local',deS:0,atéS:5,possívelEcoOuDuplicação:true}]},true,'possível eco');
check({...dual,versão:'0.1.4',rotaCompatível:false},true,'Rota de áudio');
check({teste:'A02',shell:{uid:2000,RECORD_AUDIO:true,CAPTURE_AUDIO_OUTPUT:true,
 CAPTURE_VOICE_COMMUNICATION_OUTPUT:true,MODIFY_AUDIO_ROUTING:true,BYPASS_CONCURRENT_RECORD_AUDIO_RESTRICTION:false}},false,'BYPASS isolado');
check({versão:undefined,resultado:undefined,Comunicação:audio(-120)},true,"silêncio digital");
check({versão:"0.1.4",confirmações:{escutaRemota:false}},true,"Falha na escuta");
console.log(tests+' cenários OK');
