package lab.tab

import android.content.Context
import android.content.ServiceConnection
import android.content.ComponentName
import android.os.*
import androidx.room.*
import kotlinx.coroutines.flow.*
import rikka.shizuku.Shizuku
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@Entity data class Run(@PrimaryKey val id:Long,val title:String,val state:String,val json:String) {
    fun dir(c:Context)=File(c.filesDir,id.toString())
    fun report()=JSONObject(json).put("resultado",state).put("teste",title).toString(2)
}
@Dao interface Runs {
    @Query("SELECT * FROM Run ORDER BY id DESC") fun all():Flow<List<Run>>
    @Insert(onConflict=OnConflictStrategy.REPLACE) fun put(r:Run)
    @Delete fun remove(r:Run)
}
@Database(entities=[Run::class],version=1,exportSchema=false)
abstract class History:RoomDatabase(){abstract fun runs():Runs}
object Lab {
    private var db:History?=null
    @Synchronized fun dao(c:Context):Runs {
        if(db==null)db=Room.databaseBuilder(c.applicationContext,History::class.java,"lab.db").build()
        return db!!.runs()
    }
    val io=Executors.newSingleThreadExecutor()
    val status=MutableStateFlow("Pronto para testar")
    val busy=MutableStateFlow(false)
    val meters=MutableStateFlow(listOf(-100,-100,-100))
    val names=listOf("Microfone","Comunicação","Mídia")
    val steps=listOf("Volte à chamada","Fale só você","Só a outra pessoa fala","Falem juntos","Silêncio dos dois","Conversem e movam a tela")
    val tests=listOf("A01 • Conexão Shizuku","A02 • Permissões do Shell","A03 • APIs de captura","A04 • Microfone","A05 • Mídia de referência","A06 • Comunicação","A07 • Duas fontes","A08 • Tela")
    fun channels(test:Int)=when(test){4->listOf(0);5->listOf(2);6->listOf(1);7,9->listOf(1,0);else->emptyList()}
    fun meta()=JSONObject().put("versão",BuildConfig.VERSION_NAME).put("modelo",Build.MODEL)
        .put("Android",Build.VERSION.RELEASE).put("API",Build.VERSION.SDK_INT).put("firmware",Build.DISPLAY)
    fun available()=runCatching{Shizuku.pingBinder()}.getOrDefault(false)
    fun granted()=runCatching{available() && Shizuku.checkSelfPermission()==0}.getOrDefault(false)
}

class Bridge(private val c:Context,private val note:(String)->Unit,private val lost:()->Unit) {
    private var binding:Binding?=null
    private val stage=Stage(note)
    private inner class Binding(tag:String):ServiceConnection {
        val args=Shizuku.UserServiceArgs(ComponentName(c,ShellAudio::class.java))
            .daemon(false).processNameSuffix("capture").version(BuildConfig.VERSION_CODE).tag(tag)
        val latch=CountDownLatch(1)
        @Volatile var remote:ILab?=null
        @Volatile var closed=false
        @Volatile var dead=false
        @Volatile var accepted=false
        private val death=IBinder.DeathRecipient { disconnected() }
        private fun disconnected(){
            dead=true
            latch.countDown()
            if(accepted && !closed)lost()
        }
        override fun onServiceConnected(n:ComponentName,b:IBinder){
            if(closed || dead)return
            try{
                b.linkToDeath(death,0)
                if(!b.pingBinder())disconnected() else remote=ILab.Stub.asInterface(b)
            }catch(_:RemoteException){disconnected()}
            finally{latch.countDown()}
        }
        override fun onServiceDisconnected(n:ComponentName)=disconnected()
        fun finish():Boolean {
            closed=true
            val done=runCatching{remote?.stop()==true}.onFailure{note(diagnostic("STOP",it))}.getOrDefault(false)
            runCatching{remote?.asBinder()?.unlinkToDeath(death,0)}
            runCatching{Shizuku.unbindUserService(args,this,true)}.onFailure{note(diagnostic("UNBIND",it))}
            if(remote==null)runCatching{Shizuku.unbindUserService(args,this,false)}
            return done
        }
    }

    fun open(info:JSONObject):ILab=probeWithRetry(attempt={tag->
        stage.step("PROVIDER")
        if(!Shizuku.pingBinder())throw BinderUnavailable()
        stage.step("AUTHORIZATION")
        if(Shizuku.checkSelfPermission()!=android.content.pm.PackageManager.PERMISSION_GRANTED)throw PermissionMissing()
        stage.step("PROVIDER_UID")
        val uid=Shizuku.getUid()
        if(uid<0)throw BinderUnavailable()
        if(uid!=2000)throw WrongProviderUid()
        info.put("Shizuku",Shizuku.getVersion())
        stage.step("BIND")
        val next=Binding(tag)
        binding=next
        Shizuku.bindUserService(next.args,next)
        stage.step("WAIT_BINDER")
        if(!next.latch.await(8,TimeUnit.SECONDS))throw BindTimeout()
        val service=next.remote?:throw BinderUnavailable()
        if(next.dead || !service.asBinder().pingBinder())throw BinderUnavailable()
        stage.step("PROBE")
        val o=JSONObject(service.probe())
        if(o.getInt("uid")!=2000)throw WrongProviderUid()
        info.put("shell",o)
        next.accepted=true
        if(next.dead){next.accepted=false;throw BinderUnavailable()}
        service
    },report={i,e->
        note("CONNECT:$i:"+stage.failure(e))
        close()
    },pause={Thread.sleep(400)})
    fun close():Boolean {
        val current=binding?:return true
        binding=null
        return current.finish()
    }
}
