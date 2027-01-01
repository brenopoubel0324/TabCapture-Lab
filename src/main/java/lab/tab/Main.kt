package lab.tab

import android.Manifest
import android.content.*
import android.media.*
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import android.widget.*
import androidx.activity.*
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay
import org.json.JSONObject
import rikka.shizuku.Shizuku
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale

val mint=Color(0xff64e9c0)
val muted=Color(0xffb0c2cc)
val navy=Color(0xff0a141d)
val slate=Color(0xff132430)
val peach=Color(0xffffba87)
class Main:ComponentActivity(){
    private var test=9
    private var titleText=""
    private var bt=true
    private var doc:File?=null
    private var report:String?=null
    private val auth=Shizuku.OnRequestPermissionResultListener{_,r->
        if(r==0) permissions() else Lab.status.value="Shizuku recusado. Autorize no gerenciador."
    }
    private val grant=registerForActivityResult(RequestMultiplePermissions()){
        if(it.values.all{v->v}) ready() else Lab.status.value="Autorize microfone e notificações para continuar."
    }
    private val projection=registerForActivityResult(StartActivityForResult()){
        if(it.resultCode==RESULT_OK && it.data!=null)start(it.data)
        else Lab.status.value="Projeção cancelada"
    }
    private val export=registerForActivityResult(StartActivityForResult()){
        val uri=it.data?.data?:return@registerForActivityResult
        val file=doc
        val json=report
        if(file==null && json==null)return@registerForActivityResult
        Lab.io.execute{
            val msg=runCatching{
                contentResolver.openOutputStream(uri)!!.use{out->
                    if(file!=null) file.inputStream().use{input->input.copyTo(out)} else out.write(json!!.toByteArray())
                }
                "Arquivo salvo"
            }.getOrDefault("Falha ao exportar")
            runOnUiThread{toast(msg)}
        }
    }
    private fun toast(s:String)=Toast.makeText(this,s,Toast.LENGTH_LONG).show()
    private fun write(file:File?,r:Run){
        doc=file
        report=if(file==null)r.report() else null
        export.launch(Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            .setType(when(file?.extension){"mp4"->"video/mp4";"wav"->"audio/wav";else->"application/json"})
            .putExtra(Intent.EXTRA_TITLE,"TabCapture-${r.id}-"+(file?.name?:"diagnostico.json")))
    }
    private fun request(t:Int,title:String,bluetooth:Boolean){
        test=t;titleText=title;bt=bluetooth
        when{
            t==1 || t==8 -> permissions()
            !Lab.available()->Lab.status.value="Inicie o Shizuku via depuração sem fio e tente novamente."
            !Lab.granted()->runCatching{Shizuku.requestPermission(10)}.onFailure{Lab.status.value="Shizuku indisponível"}
            else->permissions()
        }
    }
    private fun permissions(){
        if(test<=3){ready();return}
        if(filesDir.usableSpace < (if(test==9) 200L else 60L)*1024*1024){
            Lab.status.value="Libere espaço para a gravação antes do teste."
            return
        }
        val needed=mutableListOf(Manifest.permission.POST_NOTIFICATIONS)
        if(0 in Lab.channels(test))needed.add(Manifest.permission.RECORD_AUDIO)
        if(needed.all{checkSelfPermission(it)==android.content.pm.PackageManager.PERMISSION_GRANTED})ready() else grant.launch(needed.toTypedArray())
    }
    private fun ready(){
        if(test<=3){
            val t=test;val name=titleText
            Lab.busy.value=true
            Lab.io.execute{
                val trace=java.util.concurrent.CopyOnWriteArrayList<String>()
                val bridge=Bridge(this,{trace.add(it)}){}
                val info=Lab.meta()
                val result=try{
                    if(t==1) { if(Lab.available())"Conectado" else "Bloqueado • Shizuku inativo" }
                    else {
                        bridge.open(info)
                        val o=info.getJSONObject("shell")
                        if(t==3)if(o.getString("api")=="OK")"Métodos localizados • política ainda não testada" else "Incompatível"
                        else if(micOpBlocked(o.optString("appOpMicrofone")))"AppOps restringe o microfone • UID "+o.getInt("uid")
                        else "UID "+o.getInt("uid")+" • permissões individuais no histórico"
                    }
                }catch(_:WrongProviderUid){"Incompatível • use o provedor via ADB"}
                catch(_:PermissionMissing){"Autorização do provedor ausente"}
                catch(e:Exception){"Conexão inconclusiva • "+e.javaClass.simpleName}
                finally{if(t!=1)bridge.close()}
                info.put("conexão",org.json.JSONArray(trace))
                Lab.dao(this).put(Run(System.currentTimeMillis(),name,result,info.toString()))
                Lab.status.value=result;Lab.busy.value=false
            }
        }else if(test>=8)projection.launch(getSystemService(MediaProjectionManager::class.java).createScreenCaptureIntent())
        else start(null)
    }
    private fun start(token:Intent?){
        if(!Lab.busy.compareAndSet(false,true))return
        runCatching{startForegroundService(Intent(this,Session::class.java).putExtra("test",test)
            .putExtra("projection",token).putExtra("title",titleText).putExtra("bt",bt))}
            .onFailure{Lab.busy.value=false;Lab.status.value="Falha ao iniciar serviço"}
    }
    override fun onCreate(savedInstanceState:Bundle?){
        super.onCreate(savedInstanceState)
        test=savedInstanceState?.getInt("test")?:9
        titleText=savedInstanceState?.getString("title")?:""
        bt=savedInstanceState?.getBoolean("bt")?:true
        Shizuku.addRequestPermissionResultListener(auth)
        enableEdgeToEdge()
        setContent{
            MaterialTheme(colorScheme=darkColorScheme(primary=mint,onPrimary=navy,background=navy,surface=slate,
                onSurface=Color.White,onBackground=Color.White,secondaryContainer=Color(0xff224d4d),onSecondaryContainer=mint)){
                Surface(color=navy,modifier=Modifier.fillMaxSize()){Home()}
            }
        }
    }
    override fun onSaveInstanceState(outState:Bundle){super.onSaveInstanceState(outState);outState.putInt("test",test);outState.putString("title",titleText);outState.putBoolean("bt",bt)}
    override fun onDestroy(){Shizuku.removeRequestPermissionResultListener(auth);super.onDestroy()}

    @Composable private fun Home(){
        val busy by Lab.busy.collectAsState()
        val status by Lab.status.collectAsState()
        val meters by Lab.meters.collectAsState()
        val all by remember{Lab.dao(this).all()}.collectAsState(initial=emptyList())
        var pick by rememberSaveable{mutableLongStateOf(0)}
        var page by rememberSaveable{mutableIntStateOf(0)}
        var teams by rememberSaveable{mutableStateOf(true)}
        var bluetooth by rememberSaveable{mutableStateOf(true)}
        var confirm by remember{mutableIntStateOf(0)}
        var sh by remember{mutableStateOf("Verificando")}
        var route by remember{mutableStateOf("")}
        val selected=all.find{it.id==pick}
        LaunchedEffect(Unit){
            while(true){
                sh=when{Lab.granted()->"Autorizado";Lab.available()->"Aguardando autorização";else->if(runCatching{packageManager.getPackageInfo("moe.shizuku.privileged.api",0)}.isSuccess)"Inativo" else "Não detectado"}
                val audio=getSystemService(AudioManager::class.java)
                route=runCatching{callOutput(audio.mode,audio.communicationDevice?.type?:0)}.getOrDefault(UNKNOWN)
                delay(1100)
            }
        }
        BackHandler(enabled=pick!=0L || page!=0){if(pick!=0L)pick=0 else page=0}
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal=20.dp)){
            val wide=maxWidth>=760.dp
            if(selected!=null){
                Detail(selected){pick=0}
                return@BoxWithConstraints
            }
            val head:@Composable ()->Unit={
                Column(verticalArrangement=Arrangement.spacedBy(14.dp)){
                    Text("TabCapture Lab",fontSize=29.sp,fontWeight=FontWeight.Bold)
                    Text("${android.os.Build.MODEL}   /   Android ${android.os.Build.VERSION.RELEASE}   /   v${BuildConfig.VERSION_NAME}",color=muted)
                    Panel{
                        Text("Shizuku   ·   $sh",color=mint,fontWeight=FontWeight.SemiBold)
                        Text("Rota de comunicação   ·   $route",color=muted)
                        meters.forEachIndexed{ch,v->
                            Row{Text(Lab.names[ch],Modifier.weight(1f));Text(if(v<=-100)"—" else "$v dB",color=muted)}
                            LinearProgressIndicator(progress={((v+75)/75f).coerceIn(0f,1f)},modifier=Modifier.fillMaxWidth().height(7.dp),color=if(ch==0)peach else mint)
                        }
                    }
                    Text(status,color=if(busy)peach else mint,fontWeight=FontWeight.Medium)
                    if(busy)Button({startService(Intent(this@Main,Session::class.java).setAction("stop"))},Modifier.fillMaxWidth(),colors=ButtonDefaults.buttonColors(containerColor=peach)){Text("Parar captura")}
                }
            }
            val body:@Composable ()->Unit={
                Column(verticalArrangement=Arrangement.spacedBy(12.dp)){
                    Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                        listOf("Integrado","Individual","Histórico (${all.size})").forEachIndexed{k,label->FilterChip(page==k,{page=k},{Text(label)})}
                    }
                    when(page){
                        0->Panel{
                            Text("Teste de 60 segundos",fontSize=21.sp,fontWeight=FontWeight.Bold)
                            Text("Entre na chamada, selecione a saída no Teams ou Meet e volte aqui. O teste não troca a rota.",color=muted)
                            Choice("Teams","Meet",teams){teams=it}
                            Choice("Bluetooth","Alto-falante",bluetooth){bluetooth=it}
                            Lab.steps.forEachIndexed{j,s->Row{Text("%02d s".format(j*10),Modifier.width(66.dp),color=mint);Text(s)}}
                            Button({confirm=9},Modifier.fillMaxWidth(),enabled=!busy){Text("Iniciar teste integrado")}
                        }
                        1->Panel{
                            Text("Diagnóstico individual",fontSize=21.sp,fontWeight=FontWeight.Bold)
                            Text("A01–A03 verificam o ambiente. A04–A08 duram até 15 s. Use A05 fora da chamada e A06–A07 durante a chamada.",color=muted)
                            Text("Saída esperada em A06 e A07. Selecione a rota no app da chamada.",color=muted)
                            Choice("Bluetooth","Alto-falante",bluetooth){bluetooth=it}
                            Lab.tests.forEachIndexed{j,label->OutlinedButton({if(j<3)request(j+1,label,bluetooth)else confirm=j+1},Modifier.fillMaxWidth(),enabled=!busy){Text(label)}}
                        }
                        else->if(all.isEmpty())Text("Os resultados ficarão aqui.")else all.forEach{r->
                            Panel{
                                Text(r.title,fontWeight=FontWeight.Bold)
                                Text(SimpleDateFormat("dd/MM HH:mm:ss",Locale.getDefault()).format(java.util.Date(r.id))+"  ·  "+r.state,color=muted)
                                TextButton({pick=r.id},enabled=!busy){Text("Abrir resultado")}
                            }
                        }
                    }
                    if(page!=2 && all.isNotEmpty())TextButton({pick=all.first().id},enabled=!busy){Text("Ver último resultado")}
                }
            }
            if(wide)Row(Modifier.fillMaxSize(),horizontalArrangement=Arrangement.spacedBy(24.dp)){
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical=24.dp)){head()}
                Column(Modifier.weight(1.2f).verticalScroll(rememberScrollState()).padding(vertical=24.dp)){body()}
            }else Column(Modifier.verticalScroll(rememberScrollState()).padding(vertical=16.dp)){head();body()}
        }
        if(confirm!=0){
            val t=confirm
            val label=if(t==9)"T0${1+(if(teams)0 else 2)+(if(bluetooth)0 else 1)} • ${if(teams)"Teams" else "Meet"} / ${if(bluetooth)"Bluetooth" else "Alto-falante"}" else Lab.tests[t-1]
            AlertDialog(onDismissRequest={confirm=0},title={Text(label)},text={Text(when(t){
                4->"Fora de chamadas, fale por pelo menos cinco segundos após o início da contagem. Depois ouça Minha voz."
                5->"Fora de chamadas, reduza o volume e pause outras mídias. O tom de 440 Hz alterna com pausas de 1 s desde o preparo, por até 24 s. A gravação dura 15 s."
                8->"A tela será gravada localmente. Oculte informações privadas."
                7->"Com todos de acordo, fale sozinho nos primeiros 5 s. Dos 5 aos 10 s, só a outra pessoa fala. Dos 10 aos 15 s, falem juntos. A notificação indica as etapas."
                9->"A tela, o microfone e o áudio de comunicação serão gravados no Tab. Avise todos e confirme o consentimento. Escolha a tela inteira no Android e volte à chamada. Acompanhe as etapas na notificação."
                else->"O teste grava áudio localmente. Confirme a concordância de todos os participantes."
            })},confirmButton={TextButton({confirm=0;request(t,label,bluetooth)}){Text("Concordo e autorizo")}},dismissButton={TextButton({confirm=0}){Text("Cancelar")}})
        }
    }
    @Composable private fun Detail(r:Run,back:()->Unit){
        var play by remember{mutableStateOf<File?>(null)}
        var remove by remember{mutableStateOf(false)}
        var revision by remember(r.id){mutableIntStateOf(0)}
        var recovering by remember(r.id){mutableStateOf(false)}
        val meta=remember(r.json){JSONObject(r.json)}
        val raw=remember(r.id){r.dir(this).listFiles()?.any{it.extension=="raw" && it.length()>0}==true}
        val old=meta.optString("versão")=="0.1.0"
        val files=remember(r.id,revision){r.dir(this).listFiles()?.filter{it.extension in listOf("wav","mp4")}?.sortedBy{it.name}.orEmpty()}
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical=18.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
            TextButton(back){Text("‹ Voltar")}
            Text(r.title,fontSize=23.sp,fontWeight=FontWeight.Bold)
            Text(r.state,color=mint)
            if(r.title.startsWith("A02"))meta.optJSONObject("shell")?.let{shell->
                for(p in audioPermissions)Text(p+" · "+when(shell.opt(p)){true->"concedida";false->"ausente";else->"desconhecida"})
                Text("AppOps de microfone · "+shell.optString("appOpMicrofone","desconhecido"))
                if(micOpBlocked(shell.optString("appOpMicrofone")))
                    Text("O AppOps restringe o microfone mesmo com a permissão concedida.",color=peach)
                Text("A ausência isolada de BYPASS não impede o teste. A concorrência depende da chamada.",color=muted)
            }
            if(meta.has("saídasComunicação") && !meta.isNull("rotaSolicitada")){
                Text("Esperada · "+meta.optString("rotaSolicitada")+"  /  Comunicação · "+
                    (meta.optJSONArray("saídasComunicação")?.join(" → ")?.ifBlank{UNKNOWN}?:UNKNOWN))
            }
            for(ch in 0..2)if(meta.has("iniciou$ch")){
                val input=meta.optJSONObject("entrada$ch")
                val codes=input?.optJSONArray("tiposAndroid")
                val types=if(codes==null)UNKNOWN else (0 until codes.length()).joinToString(" → "){
                    inputLabel(codes.optInt(it))
                }.ifBlank{UNKNOWN}
                Text(Lab.names[ch]+" · "+input?.optString("fonte")+" · entrada Android "+types+
                    " · início "+(if(meta.optBoolean("iniciou$ch"))"sim" else "não confirmado")+
                    " · amostras "+(if(meta.optBoolean("amostras$ch"))"sim" else "não confirmadas")+
                    " · "+(meta.optJSONObject(Lab.names[ch])?.optString("sinal")?:"sem medição"))
            }
            meta.optJSONArray("janelas")?.let{rows->
                repeat(rows.length()){index->
                    val row=rows.optJSONObject(index)?:return@repeat
                    Text(row.optString("fase","fase desconhecida")+" · "+Lab.names.take(2).joinToString(" / "){key->
                        key+" "+(row.optJSONObject(key)?.optString("sinal")?:"sem medição")
                    })
                    if(row.optBoolean("possívelEcoOuDuplicação"))Text("Possível eco ou duplicação",color=peach)
                    else if(row.optBoolean("atividadeNaOutraFaixa"))Text("Atividade na outra faixa. Confira vazamento por escuta.",color=peach)
                }
            }
            if(old)Text("Sessão da versão 0.1.0. Repita o teste para validar a simultaneidade.",color=peach)
            if(meta.has("sobreposiçãoMs")) Text("Atividade simultânea na etapa conjunta: "+meta.getInt("sobreposiçãoMs")+" ms")
            if(raw){
                Text("Áudio bruto preservado no Tab. Recuperar usa os blocos completos disponíveis. Excluir sessão também remove os originais.",color=muted)
                if(meta.has("origemNs")) OutlinedButton({
                    play=null
                    recovering=true
                    Lab.io.execute {
                        val ok=recoverWavs(r.dir(this@Main),meta.optLong("origemNs"),meta.optInt("ms"))
                        runOnUiThread{
                            revision++
                            recovering=false
                            toast(if(ok.isEmpty())"Sem blocos recuperáveis ou espaço insuficiente" else "WAV recuperado: "+ok.joinToString{Lab.names[it]})
                        }
                    }
                },enabled=!recovering){Text(if(recovering)"Recuperando…" else "Recuperar áudio em WAV")}
            }
            play?.let{file->key(file.path){
                if(file.extension=="mp4")AndroidView(factory={c->VideoView(c).apply{
                    setMediaController(MediaController(c))
                    setVideoPath(file.path);setOnErrorListener{_,_,_->toast("Vídeo indisponível");true};start()
                }},modifier=Modifier.fillMaxWidth().height(260.dp),onRelease={it.stopPlayback()})
                else DisposableEffect(file){
                    val p=MediaPlayer()
                    runCatching{p.setDataSource(file.path);p.prepare();p.start();p.setOnCompletionListener{play=null}}.onFailure{toast("Áudio indisponível")}
                    onDispose{p.release()}
                }
                TextButton({play=null}){Text("Parar reprodução")}
            }}
            files.forEach{f->
                val label=when(f.name){"0.wav"->"Minha voz";"1.wav"->"Comunicação";"2.wav"->"Mídia";"tela.mp4"->"Tela sem som";else->"Vídeo combinado"}
                Row(verticalAlignment=Alignment.CenterVertically){
                    OutlinedButton({play=f},Modifier.weight(1f)){Text("▶  $label")}
                    TextButton({write(f,r)}){Text("Exportar")}
                }
            }
            val media=r.title.startsWith("A05")
            val pattern=meta.optJSONObject("referência440")
            if(media && pattern!=null)Text("440 Hz: "+pattern.optInt("tomPct")+"% dos blocos de tom e "+pattern.optInt("pausasPct")+"% das pausas conferem.")
            if(media && pattern==null)Text("Sem análise do padrão de referência. Repita A05 na versão atual.",color=peach)
            val call=r.title.startsWith("A06") || r.title.startsWith("A07") || r.title.startsWith("T")
            val outputs=meta.optJSONArray("saídasComunicação")
            val routeVerified=!call || routeConfirmed(meta.optString("rotaSolicitada"),
                List(outputs?.length()?:0){outputs?.optString(it).orEmpty()},meta.opt("rotaCompatível") as? Boolean)
            val eligible=r.state=="Conferir gravação"
            if(call && !routeVerified && (eligible || !meta.has("conferência")))
                Text("Rota divergente ou sem confirmação. Repita o teste na saída escolhida para aprovar.",color=peach)
            val reviewFailure=meta.optString("versão")=="0.1.4" && meta.has("rotaSolicitada") &&
                !meta.isNull("rotaSolicitada") && !meta.has("conferência")
            if(!old && (!media || pattern?.optBoolean("confere")==true) && (eligible || reviewFailure)){
                val full=r.title.startsWith("T")
                val dual=full || r.title.startsWith("A07")
                val items=buildMap<String,String>{
                    if(full || r.title.startsWith("A08"))put("vídeo","A tela está visível e o vídeo reproduz")
                    if(dual || r.title.startsWith("A04"))put("escutaLocal","Ouvi minha frase na faixa Minha voz")
                    if(dual || r.title.startsWith("A06")){
                        put("escutaRemota","Ouvi a frase da outra pessoa na faixa Comunicação")
                        if(dual)put("escutaConjunta","Ouvi falas distintas nas duas faixas durante a etapa conjunta")
                        put("comunicaçãoPreservada","A outra pessoa confirmou que continuou me ouvindo")
                    }
                    if(media)put("tom","Ouvi o tom alternando com pausas na faixa Mídia")
                    if(full)put("sincroniaERota","A sincronia parece correta e a rota foi mantida")
                }
                val checked=remember(r.id){
                    val saved=meta.optJSONObject("confirmações")
                    mutableStateListOf<Boolean?>().apply{items.keys.forEach{add(saved?.opt(it) as? Boolean)}}
                }
                items.values.forEachIndexed{j,s->
                    Text(s)
                    Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                        for((answer,label) in listOf(true to "Sim",false to "Não",null to "Pendente")){
                            FilterChip(checked[j]==answer,{checked[j]=answer},{Text(label)})
                        }
                    }
                }
                fun mark(state:String?){
                    val updated=JSONObject(r.json)
                    if(state!=null)updated.put("conferência",state).put("sincroniaMedida","pendente")
                    val checks=JSONObject()
                    items.keys.forEachIndexed{index,key->checks.put(key,checked[index]?:JSONObject.NULL)}
                    updated.put("confirmações",checks)
                    Lab.io.execute{
                        Lab.dao(this@Main).put(r.copy(state=state?:r.state,json=updated.toString()))
                        runOnUiThread{toast("Conferência salva")}
                    }
                }
                if(eligible){
                    Button({mark("Aprovado manualmente")},enabled=routeVerified && checked.isNotEmpty() && checked.all{it==true}){Text("Confirmar resultado")}
                    TextButton({mark("Parcial • falha na conferência")},enabled=checked.any{it==false}){Text("Registrar falha")}
                }
                OutlinedButton({mark(null)}){Text("Salvar respostas sem alterar o resultado")}
            }
            Button({getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("TabCapture",r.report()));toast("Diagnóstico copiado")}){Text("Copiar diagnóstico")}
            OutlinedButton({write(null,r)}){Text("Exportar JSON")}
            TextButton({remove=true},enabled=!recovering){Text("Excluir sessão",color=peach)}
            Text(r.report(),fontSize=13.sp,color=muted)
        }
        if(remove)AlertDialog(onDismissRequest={remove=false},title={Text("Excluir toda a sessão?")},text={Text("Os arquivos locais e o relatório serão apagados.")},confirmButton={TextButton({play=null;back();Lab.io.execute{val d=r.dir(this);if(!d.exists()||d.deleteRecursively())Lab.dao(this).remove(r)}}){Text("Excluir")}},dismissButton={TextButton({remove=false}){Text("Cancelar")}})
    }
}
@Composable fun Panel(content:@Composable ColumnScope.()->Unit){
    Column(Modifier.fillMaxWidth().background(slate,RoundedCornerShape(22.dp)).padding(18.dp),verticalArrangement=Arrangement.spacedBy(11.dp),content=content)
}
@Composable fun Choice(a:String,b:String,left:Boolean,select:(Boolean)->Unit){
    Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){
        FilterChip(left,{select(true)},{Text(a)})
        FilterChip(!left,{select(false)},{Text(b)})
    }
}
