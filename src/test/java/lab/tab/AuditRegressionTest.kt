package lab.tab

import java.io.DataOutputStream
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AuditRegressionTest {
    @get:Rule val temp=TemporaryFolder()

    private fun read(vararg blocks:Pair<Int,Int>):Track {
        val file=temp.newFile()
        DataOutputStream(file.outputStream().buffered()).use{out->
            for((ms,value) in blocks){
                out.writeLong(ms*1000000L)
                out.writeInt(STEP*2)
                repeat(STEP){
                    out.writeByte(value)
                    out.writeByte(value shr 8)
                }
            }
        }
        return readTrack(file,0,200)
    }
    @Test fun repeatedTimestampDoesNotCreateExtraCoverage(){
        val t=read(0 to 32767,0 to 1024)
        assertEquals(20,t.levels().measuredMs)
        assertEquals(180,t.lostMs)
        assertEquals(db(1024.0),t.peak)
        assertEquals(t.peak,t.levels().rms)
        assertEquals(0,t.x[STEP].toInt())
    }
    @Test fun backwardOverlapMatchesFinalPcm(){
        val t=read(0 to 9000,100 to 3000,10 to 6000)
        assertEquals(50,t.levels().measuredMs)
        assertEquals(150,t.lostMs)
        assertEquals(6000,t.x[480].toInt())
        assertArrayEquals(intArrayOf(960,480,0,0,0,960,0,0,0,0),t.coverage)
        assertEquals(db(kotlin.math.sqrt((9000.0*9000+2*6000.0*6000+2*3000.0*3000)/5)),t.levels().rms)
    }
    @Test fun reorderedBlocksFillGapsOnlyOnce(){
        val t=read(120 to 8000,20 to 0,40 to 0,120 to 0)
        assertEquals(20,t.offsetMs)
        assertEquals(60,t.levels().measuredMs)
        assertEquals(140,t.lostMs)
        assertEquals("silêncio digital",t.levels().status)
        assertEquals(-100,t.peak)
    }
    @Test fun minorRewindHonorsTimestamp(){
        val t=read(15 to 1000,10 to 2000)
        assertEquals(25,t.levels().measuredMs)
        assertEquals(175,t.lostMs)
        assertEquals(10,t.offsetMs)
    }
    @Test fun timelineClipsOutsideSession(){
        val t=read(-10 to 100,190 to 100,190 to 100)
        assertEquals(20,t.levels().measuredMs)
        assertEquals(180,t.lostMs)
    }
    private val speech=Track(ShortArray(15*RATE){2000},List(15){-24},-24,0,0)
    private fun result(channels:List<Int>,route:Boolean?)=verdict(
        channels.associateWith{speech},channels,false,true,false,route,false)
    @Test fun a06RequiresRoute(){
        assertTrue(result(listOf(1),false).contains("divergente"))
        assertTrue(result(listOf(1),null).contains("não confirmada"))
        assertEquals("Conferir gravação",result(listOf(1),true))
    }
    @Test fun a07RequiresRoute(){
        for(value in listOf(null,false))assertTrue(result(listOf(1,0),value).startsWith("Inconclusivo"))
        assertEquals("Conferir gravação",result(listOf(1,0),true))
    }
    @Test fun controlsDoNotRequireCallRoute(){
        for(ch in listOf(0,2))assertEquals("Conferir gravação",result(listOf(ch),null))
    }
    @Test fun storedRouteRequiresConsistentEvidence(){
        for(r in listOf("Bluetooth","alto-falante")){
            assertTrue(routeConfirmed(r,listOf(r),true))
            assertFalse(routeConfirmed(r,listOf(r),null))
            assertFalse(routeConfirmed(r,listOf(r),false))
            assertFalse(routeConfirmed(r,listOf(r,UNKNOWN,r),true))
            assertFalse(routeConfirmed(r,emptyList(),true))
        }
        assertFalse(routeConfirmed("Bluetooth",listOf("alto-falante"),true))
        assertFalse(routeConfirmed(null,emptyList(),true))
        assertFalse(routeConfirmed(UNKNOWN,listOf(UNKNOWN),true))
    }
    @Test fun blockedAppOpsAreSpecific(){
        for(mode in listOf("deny","ignore","errored"))assertTrue(micOpBlocked(mode))
        for(mode in listOf("allow","default","foreground",null,"desconhecido"))assertFalse(micOpBlocked(mode))
    }
}
