const {chromium}=require('playwright'),assert=require('assert');
(async()=>{
const b=await chromium.launch({executablePath:'/usr/bin/chromium',args:['--no-sandbox']});
try{
let p=await b.newPage({viewport:{width:390,height:840}}), requests=0;
p.on('request',()=>requests++);
await p.setContent(require('fs').readFileSync(require('node:path').join(__dirname,'../windows/TabCapture-Diagnostico-0.1.4.html'),'utf8'));
await p.click('#demo');assert.equal(await p.locator('article').count(),2);assert.equal(await p.locator('.warn').count(),1);
const obj={versão:'0.1.3',teste:'A07 • Duas fontes',resultado:'Inconclusivo',eventos:['0:READY:2:ts','0:SILENCED:true','1:STEP:SINK_BUILD_CONTEXT','1:ERROR:NoSamples'],sobreposiçãoMs:500,trechosSimilaresMs:550};
await p.setInputFiles('#files',[obj,{...obj,teste:'T01 • Teams / Bluetooth',rotaCompatível:false},{...obj,versão:'0.1.2'},null,{...obj,teste:'A04 <img src=x>',eventos:['0:ERROR:SecurityException']}].map((v,i)=>({name:i+'.json',mimeType:'application/json',buffer:Buffer.from(v?JSON.stringify(v):'{')})));
await p.waitForSelector('article:nth-child(5)');
let t=await p.innerText('#results');for(let s of ['silenciamento','SINK_BUILD_CONTEXT','tempo esgotado','Possível eco','Rota de áudio','Use um JSON','recusa de acesso','inferior a 1 s'])assert(t.includes(s),s);
assert.equal(await p.locator('img').count(),0);
const denied={versão:'0.1.4',teste:'A02',resultado:'UID 2000',shell:{uid:2000,appOpMicrofone:'deny',RECORD_AUDIO:true}};
await p.setInputFiles('#files',[{name:'op.json',mimeType:'application/json',buffer:Buffer.from(JSON.stringify(denied))}]);
await p.waitForSelector('article.warn:has-text("AppOps restringe")');
assert.equal(await p.locator('article').count(),1);
assert.equal(requests,0);assert(await p.evaluate(()=>document.documentElement.scrollWidth<=390));await p.click('#clear');assert.equal(await p.locator('article').count(),0);console.log('OK')
}finally{await b.close()}})()
