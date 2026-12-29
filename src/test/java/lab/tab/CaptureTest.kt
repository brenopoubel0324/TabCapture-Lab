package lab.tab

import org.junit.Test
import org.junit.Assert.*
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.io.*
import java.util.concurrent.CountDownLatch
import kotlin.concurrent.thread
import kotlin.random.Random

class CaptureTest {
    @get:Rule val temp=TemporaryFolder()
    private val dir get()=temp.root
    private val required=listOf(1,0)
    private fun raw(ch:Int)=File(dir,"$ch.raw")
    private fun write(ch:Int,seconds:Int,on:(Int)->Boolean):Track {
        val random=Random(ch+15)
        DataOutputStream(raw(ch).outputStream().buffered()).use { stream->
            val buf=ByteArray(1920)
            repeat(seconds*50){frame->
                if(on(frame))random.nextBytes(buf) else buf.fill(0)
                stream.writeLong(frame*20000000L)
                stream.writeInt(buf.size)
                stream.write(buf)
            }
        }
        return readTrack(raw(ch),0,seconds*1000)
    }
    private fun checkPair(a:Track,b:Track,full:Boolean)=verdict(mapOf(0 to a,1 to b),required,full,true,false,true,echo(a.x,b.x).suspect)

    @Test fun overflowBoundary(){
        val f=temp.newFile()
        for(ms in listOf(15000,44739,44740,59999,60000))
            assertEquals(ms*48,readTrack(f,0,ms).x.size)
        for(ms in listOf(-1,0,60001,Int.MAX_VALUE))
            assertThrows(IllegalArgumentException::class.java){readTrack(f,0,ms)}
    }
    @Test fun sixtySecondsTwoSources(){
        val a=write(0,60){it in 500..999 || it in 1500..1999}
        val b=write(1,60){it in 1000..1999}
        assertEquals(2880000,a.x.size)
        assertEquals(10000,simultaneousMs(a.frames,b.frames,true))
        assertEquals("Conferir gravação",checkPair(a,b,true))
        listOf(a,b).forEachIndexed{ch,tr->
            val f=File(dir,"$ch.wav")
            wav(f,tr.x)
            assertEquals(5760044L,f.length())
        }
        cleanupAudio(dir,required,true)
        assertFalse(raw(0).exists() || raw(1).exists())
    }
    @Test fun alternatingHalfSeconds(){
        val a=write(0,60){it in 500..999 || it in 1500..1999 && it%50<25}
        val b=write(1,60){it in 1000..1499 || it in 1500..1999 && it%50>=25}
        assertEquals(0,simultaneousMs(a.frames,b.frames,true))
        assertTrue(checkPair(a,b,true).contains("sobreposição"))
    }
    @Test fun a07Separated(){
        val a=write(0,15){it<250}
        val b=write(1,15){it>=250}
        assertTrue(checkPair(a,b,false).contains("sobreposição"))
    }
    @Test fun a07Simultaneous(){
        val a=write(0,15){it<250 || it>=500}
        val b=write(1,15){it>=250}
        assertEquals("Conferir gravação",checkPair(a,b,false))
    }
    @Test fun a07Silence(){
        assertTrue(checkPair(write(0,15){true},write(1,15){false},false).startsWith("Silenciado"))
    }
    @Test fun a07MissingSolo(){
        assertTrue(checkPair(write(0,15){it>=500},write(1,15){it>=250},false).contains("individuais"))
    }
    @Test fun a07Interrupted(){
        val a=write(0,15){it<250 || it>=500}
        val b=write(1,15){it>=250}
        assertTrue(checkPair(a.copy(lostMs=10000),b,false).contains("lacunas"))
    }
    @Test fun shiftedCopies(){
        val rand=Random(432)
        val x=ShortArray(2*RATE){rand.nextInt(-15000,15000).toShort()}
        for(offset in listOf(0,960,961,2412,9599)){
            val y=ShortArray(x.size){if(it>=offset)(-x[it-offset]/2).toShort() else 0}
            val result=echo(x,y)
            assertTrue("lag $offset: $result",result.suspect)
            assertEquals(offset,result.lagSamples)
            assertEquals(-offset,echo(y,x).lagSamples)
        }
    }
    @Test fun echoOnlyDuringRemoteSpeech(){
        val a=write(0,15){true}
        val b=write(1,15){true}
        b.x.copyInto(a.x,6*RATE+960,6*RATE,8*RATE)
        assertTrue(checkPair(a,b,false).contains("duplicação"))
    }
    @Test fun gateRequiresBoth(){
        val g=SourceGate(required)
        g.report(0,"READY:1")
        g.report(0,"READY:1")
        assertFalse(g.ready())
        assertEquals(listOf(1),g.missing())
        g.report(1,"READY:2")
        assertTrue(g.ready())
        g.report(0,"READ:-3")
        assertFalse(g.ready())
    }
    @Test fun silenceEvidence(){
        val g=SourceGate(required)
        g.report(1,"SILENCED:unknown")
        assertTrue(g.blockedChannels().isEmpty())
        g.report(0,"SILENCED:true")
        g.report(0,"SILENCED:false")
        assertEquals(listOf(0),g.blockedChannels())
    }
    @Test fun pendingWrites(){
        val latch=CountDownLatch(1)
        val job=thread{latch.await()}
        try{assertFalse(awaitWriters(listOf(job),20))}finally{latch.countDown()}
        assertTrue(awaitWriters(listOf(job),1000))
    }
    @Test fun slowWriter(){
        val job=thread{Thread.sleep(450);raw(0).writeText("done")}
        assertTrue(awaitWriters(listOf(job),2000))
        assertEquals("done",raw(0).readText())
    }
    @Test fun preserveAfterFailure(){
        write(0,2){true};write(1,2){true}
        cleanupAudio(dir,required,true)
        assertTrue(raw(0).exists())
        assertEquals(listOf(0,1),recoverWavs(dir,0,2000))
        cleanupAudio(dir,required,false)
        assertTrue(raw(0).exists() && raw(1).exists())
    }
    @Test fun truncatedBlock(){
        write(0,2){true}
        RandomAccessFile(raw(0),"rw").use{it.setLength(it.length()-100)}
        assertThrows(EOFException::class.java){readTrack(raw(0),0,2000)}
        assertEquals(listOf(0),recoverWavs(dir,0,2000))
        assertTrue(raw(0).exists())
        assertEquals(192044L,File(dir,"0.wav").length())
    }
    @Test fun oneSecondBoundary(){
        val a=BooleanArray(750){true}
        val b=BooleanArray(750){it in 500..548}
        assertEquals(980,simultaneousMs(a,b,false))
        b[549]=true
        assertEquals(1000,simultaneousMs(a,b,false))
        assertEquals(0,simultaneousMs(a,b,true))
    }
    @Test fun intactTrackSurvivesBadSibling(){
        write(0,2){true}
        DataOutputStream(raw(1).outputStream()).use{it.writeLong(0);it.writeInt(-1);it.writeShort(1)}
        assertEquals(listOf(0),recoverWavs(dir,0,2000))
        assertTrue(raw(0).exists() && raw(1).exists())
    }
    @Test fun a07AlternatingHalfSeconds(){
        val a=write(0,15){it%50<25}
        val b=write(1,15){it%50>=25}
        assertTrue(checkPair(a,b,false).contains("sobreposição"))
    }
    @Test fun soloOverlapDoesNotProveJointSpeech(){
        val a=write(0,60){it in 500..1499}
        val b=write(1,60){it in 500..1999}
        assertTrue(checkPair(a,b,true).contains("sobreposição"))
    }
}
