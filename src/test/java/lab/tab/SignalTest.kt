package lab.tab

import org.junit.Test
import org.junit.Assert.*
import java.io.*
import java.nio.*
import kotlin.math.*

class SignalTest {
    private val required=listOf(0,1)
    private fun track(vararg times:IntRange)=Track(ShortArray(60*RATE){i->if(times.any{i/RATE in it})3000 else 0},List(60){i->if(times.any{i in it})-24 else -100},-18,0,0)
    private val local=track(10..19,30..39)
    private val remote=track(20..29,30..39)
    private fun result(a:Track=local,b:Track=remote,route:Boolean=true,cut:Boolean=false,dup:Boolean=false)=
        verdict(mapOf(0 to a,1 to b),required,true,true,cut,route,dup)
    @Test fun requiresReview(){assertEquals("Conferir gravação",result())}
    @Test fun silence(){assertEquals(-100,level(ByteArray(256),256));assertTrue(result(track()).startsWith("Silenciado"))}
    @Test fun missing(){assertTrue(verdict(mapOf(1 to remote),required,true,true,false,true,false).startsWith("Parcial"))}
    @Test fun cancelled(){assertTrue(result(cut=true).startsWith("Inconclusivo"))}
    @Test fun disconnected(){assertTrue(result(route=false).startsWith("Inconclusivo"))}
    @Test fun noOverlap(){assertTrue(result(b=track(20..29)).startsWith("Inconclusivo"))}
    @Test fun shortCapture(){assertTrue(result(a=local.copy(lostMs=1700)).startsWith("Inconclusivo"))}
    @Test fun duplicate(){
        val a=ShortArray(RATE){(20000*sin(it*PI/24)).toInt().toShort()}
        val b=ShortArray(RATE){(20000*sin(it*PI/48)).toInt().toShort()}
        assertTrue(correlation(a,b)<.01)
        assertTrue(result(dup=correlation(a,a)>.96).startsWith("Inconclusivo"))
    }
    @Test fun videoMissing(){assertTrue(verdict(emptyMap(),emptyList(),false,false,false,true,false).startsWith("Parcial"))}
    @Test fun alignAndExport(){
        val input=File.createTempFile("pcm",".raw")
        val output=File.createTempFile("audio",".wav")
        try{
            DataOutputStream(input.outputStream()).use{out->
                for(i in 0..99){
                    out.writeLong(1000000000L+250000000L+i*20000000L)
                    out.writeInt(1920)
                    out.write(ByteArray(1920){if(it%2==0)0 else 32})
                }
            }
            val t=readTrack(input,1000000000L,2500)
            assertEquals(250,t.offsetMs)
            assertEquals(500,t.lostMs)
            assertEquals(0,t.x[11999].toInt())
            assertEquals(8192,t.x[12000].toInt())
            wav(output,t.x)
            val h=ByteBuffer.wrap(output.readBytes()).order(ByteOrder.LITTLE_ENDIAN)
            assertEquals(RATE,h.getInt(24));assertEquals(240000,h.getInt(40))
            assertEquals(8192,h.getShort(44+24000).toInt())
        }finally{input.delete();output.delete()}
    }
    @Test fun permissionLost(){assertEquals("acesso perdido",abortReason("",true,false,""))}
    @Test fun binderLost(){assertEquals("Shizuku desconectado",abortReason("",false,false,""))}
    @Test fun projectionEnded(){assertEquals("projeção encerrada",abortReason("projeção encerrada",true,true,""))}
    @Test fun codecFailure(){assertTrue(abortReason("",true,true,"IllegalStateException").isNotEmpty())}
    @Test fun keepRecording(){assertEquals("",abortReason("",true,true,""))}
}
