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
class Bridge(c:Context,val lost:()->Unit):ServiceConnection {
    val args=Shizuku.UserServiceArgs(ComponentName(c,ShellAudio::class.java))
        .daemon(false).processNameSuffix("capture").version(BuildConfig.VERSION_CODE)
    private val latch=CountDownLatch(1)
    @Volatile private var connected:ILab?=null
    @Volatile private var closed=false
    override fun onServiceConnected(n:ComponentName,b:IBinder) {
        if(closed)return
        connected=ILab.Stub.asInterface(b)
        runCatching{b.linkToDeath({if(!closed)lost()},0)}
        latch.countDown()
    }
    override fun onServiceDisconnected(n:ComponentName){if(!closed)lost()}
    fun open():ILab {
        check(Shizuku.getUid()==2000){"UID"}
        Shizuku.bindUserService(args,this)
        check(latch.await(8,TimeUnit.SECONDS)){"Shizuku timeout"}
        return checkNotNull(connected)
    }
    fun close():Boolean{
        closed=true
        val done=runCatching{connected?.stop()==true}.getOrDefault(false)
        runCatching{Shizuku.unbindUserService(args,this,true)}
        return done
    }
}
