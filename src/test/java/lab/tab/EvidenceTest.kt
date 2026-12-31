package lab.tab

import org.junit.Assert.*
import org.junit.Test

class EvidenceTest {
    private fun track(x:ShortArray,coverage:IntArray?=null)=Track(x,emptyList(),0,0,0,coverage)

    @Test fun distinguishUnmeasuredFromDigitalZero(){
        val blank=ShortArray(5*RATE)
        assertEquals("sem medição",track(blank,IntArray(250)).levels().status)
        assertEquals("silêncio digital",track(blank).levels().status)
        assertEquals("sem medição",track(blank).levels(5*RATE,10*RATE).status)
    }
    @Test fun separateLowShortAndUseful(){
        assertEquals("nível baixo",track(ShortArray(RATE){10}).levels().status)
        assertEquals("atividade breve",track(ShortArray(RATE){if(it<STEP)3000 else 0}).levels().status)
        assertEquals("sinal útil",track(ShortArray(RATE){-32768}).levels().status)
    }
    @Test fun bothChannelsAllWindows(){
        for(full in listOf(false,true)){
            val ranges=windows(full)
            assertEquals(if(full)listOf(10,20,30) else listOf(0,5,10),ranges.map{it.from})
            assertEquals(if(full)listOf(20,30,40) else listOf(5,10,15),ranges.map{it.to})
            for(ch in 0..1){
                val x=ShortArray(RATE*if(full)60 else 15)
                for(i in listOf(ch,2))x.fill(4000,ranges[i].from*RATE,ranges[i].to*RATE)
                val t=track(x)
                for((i,w) in ranges.withIndex()){
                    val l=t.levels(w.from*RATE,w.to*RATE)
                    assertEquals(if(i==ch||i==2)"sinal útil" else "silêncio digital",l.status)
                    assertEquals((w.to-w.from)*1000,l.measuredMs)
                }
            }
        }
    }
    @Test fun permissionChecksDoNotShortCircuit(){
        val states=probePermissions{
            when(it){
                "RECORD_AUDIO"->throw SecurityException()
                "BYPASS_CONCURRENT_RECORD_AUDIO_RESTRICTION"->false
                else->true
            }
        }
        assertEquals(5,states.size)
        assertNull(states["RECORD_AUDIO"])
        assertEquals(true,states["CAPTURE_AUDIO_OUTPUT"])
        assertEquals(false,states["BYPASS_CONCURRENT_RECORD_AUDIO_RESTRICTION"])
    }
    @Test fun bufferFallbackIsExplicitAndBounded(){
        for(code in listOf(-2,-1,0,Int.MAX_VALUE)){
            val log=mutableListOf<String>()
            val trace=Stage{log.add(it)}
            var builds=0
            negotiateMic(trace){
                builds++
                assertNull(chooseBuffer(code,it.rate,it.channels,trace))
            }
            assertEquals(1,builds)
            assertTrue(log.contains("STEP:BUFFER_DEFAULT_48000_$code"))
        }
        assertEquals(19200,chooseBuffer(512,RATE,1,Stage{}))
    }
    @Test fun noPermissionRetryAfterDefault(){
        var count=0
        val trace=Stage{}
        assertThrows(SecurityException::class.java){
            negotiateMic(trace){
                count++
                chooseBuffer(-1,it.rate,it.channels,trace)
                throw SecurityException()
            }
        }
        assertEquals(1,count)
    }
    @Test fun unknownAndVirtualDoNotConfirmBluetooth(){
        for(type in listOf(0,8,25,999))assertEquals(UNKNOWN,callOutput(3,type))
        assertEquals(UNKNOWN,callOutput(0,7))
        assertEquals("Bluetooth",callOutput(3,26))
        assertEquals("alto-falante",callOutput(3,2))
    }
    @Test fun routeMismatchIsSticky(){
        val r=Routes("Bluetooth")
        assertNull(r.compatible())
        r.sample(3,7)
        assertEquals(true,r.compatible())
        r.sample(3,0)
        assertNull(r.compatible())
        r.sample(3,2)
        r.sample(3,7)
        assertEquals(false,r.compatible())
        assertNull(Routes(null).apply{sample(3,2)}.compatible())
    }
}
