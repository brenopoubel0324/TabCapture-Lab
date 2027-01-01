// Run the exact pure functions embedded in the standalone offline HTML.
const fs=require('node:fs'),path=require('node:path'),vm=require('node:vm');
const assert=require('node:assert/strict');
const html=fs.readFileSync(path.join(__dirname,'../windows/TabCapture-Diagnostico-0.1.4.html'),'utf8');
const analyze=vm.runInNewContext(html.split('<script>')[1].split('function add(')[0]+'\nanalyze');
const audio=(d,n=15)=>({lacunasMs:0,picoDb:d,rmsDbPorSegundo:Array(n).fill(d)});
const route={rotaSolicitada:'Bluetooth',saídasComunicação:['Bluetooth'],rotaCompatível:true};
const base={...route,versão:'0.1.3',teste:'A06 • Comunicação',resultado:'Conferir gravação',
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
check({...dual,teste:'T01',quadros:2,rotaCompatível:null},true,'conjunta (30–40 s)');
check({...dual,versão:'0.1.4',janelas:[{fase:'local',deS:0,atéS:5,possívelEcoOuDuplicação:true}]},true,'possível eco');
check({...dual,versão:'0.1.4',rotaCompatível:false},true,'Rota de áudio');
check({teste:'A02',shell:{uid:2000,RECORD_AUDIO:true,CAPTURE_AUDIO_OUTPUT:true,
 CAPTURE_VOICE_COMMUNICATION_OUTPUT:true,MODIFY_AUDIO_ROUTING:true,BYPASS_CONCURRENT_RECORD_AUDIO_RESTRICTION:false}},false,'BYPASS isolado');
check({versão:undefined,resultado:undefined,Comunicação:audio(-120)},true,"silêncio digital");
check({versão:"0.1.4",confirmações:{escutaRemota:false}},true,"Falha na escuta");
const missingRoute={rotaSolicitada:undefined,saídasComunicação:undefined,rotaCompatível:undefined};
check(missingRoute,true,'Rota de áudio');
for(const scenario of [{},dual]){
 const a={...scenario,versão:'0.1.4'};
 check({...a,rotaCompatível:null},true,'Rota de áudio');
 check({...a,rotaCompatível:false},true,'Rota de áudio');
 check({...a,saídasComunicação:['desconhecida']},true,'Rota de áudio');
 check({...a,saídasComunicação:['Bluetooth','alto-falante','Bluetooth']},true,'Rota de áudio');
 check({...a,saídasComunicação:[]},true,'Rota de áudio');
}
check({versão:'0.1.4',rotaSolicitada:'alto-falante',saídasComunicação:['alto-falante']},false,'sinal útil');
const permissions={uid:2000,RECORD_AUDIO:true,CAPTURE_AUDIO_OUTPUT:true,
 CAPTURE_VOICE_COMMUNICATION_OUTPUT:true,MODIFY_AUDIO_ROUTING:true,BYPASS_CONCURRENT_RECORD_AUDIO_RESTRICTION:false};
for(const mode of ['deny','ignore','errored','allow','default','foreground','desconhecido']){
 const blocked=['deny','ignore','errored'].includes(mode);
 check({teste:'A02',shell:{...permissions,appOpMicrofone:mode}},blocked,blocked?'AppOps restringe':'AppOps RECORD_AUDIO');
}
const low={...dual,versão:'0.1.4',Microfone:{...audio(-20),sinal:'sinal útil',medidosMs:15000,
 rmsDbPorSegundo:[...audio(-80,5).rmsDbPorSegundo,...audio(-100,5).rmsDbPorSegundo,...audio(-20,5).rmsDbPorSegundo]}};
check(low,true,'local (0–5 s) · Microfone nível baixo (estimativa RMS)');
check({...low,Microfone:{sinal:'sinal útil',medidosMs:15000}},true,'local (0–5 s) · Microfone sem medição');
check({...low,Microfone:{...low.Microfone,rmsDbPorSegundo:[null,...Array(14).fill(-20)]}},true,'local (0–5 s) · Microfone sem medição');
check({...low,teste:'T01',quadros:3,Microfone:{sinal:'sinal útil',rmsDbPorSegundo:Array(60).fill(-70)}},true,'local (10–20 s) · Microfone nível baixo');
const windows=['local','remota','conjunta'].map((fase,i)=>{
 const level=active=>({medidosMs:5000,sinal:active?'sinal útil':'silêncio digital',ativosMs:active?2000:0});
 return {fase,deS:5*i,atéS:5*i+5,Microfone:level(i!==1),Comunicação:level(i!==0)};
});
check({...low,janelas:windows},false,'local (0–5 s) · Microfone sinal útil');
check({...low,janelas:[{...windows[0],Microfone:{sinal:'sinal útil'}}]},true,'Microfone nível baixo');
check({...low,janelas:[{...windows[0],Microfone:{medidosMs:0,sinal:'sinal útil'}}]},true,'Microfone sem medição');
console.log(tests+' cenários OK');
