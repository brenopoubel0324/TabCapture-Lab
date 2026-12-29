package lab.tab

import org.junit.Assert.*
import org.junit.Test
import java.lang.reflect.InvocationTargetException
import java.nio.ByteBuffer
import java.nio.ByteOrder

class DiagnosticsTest {
    @Test fun nestedFailureIncludesOriginButNoText(){
        val inner=UnsupportedOperationException("room secret: user@example.com 123456789")
        inner.stackTrace=arrayOf(StackTraceElement("android.media.AudioRecord\$Builder","build","/private/caller",1067))
        val e=InvocationTargetException(IllegalArgumentException("Failed to build AudioRecord.",inner))
        val result=diagnostic("SINK_BUILD_CONTEXT",e)
        assertTrue(result.startsWith("SINK_BUILD_CONTEXT:InvocationTargetException"))
        assertTrue(result.contains("IllegalArgumentException:SINK_BUILD"))
        assertTrue(result.contains("UnsupportedOperationException@android.media.AudioRecord\$Builder.build:1067"))
        for(secret in listOf("secret","example.com","123456789","private","caller"))assertFalse(result.contains(secret))
    }
    @Test fun redactUntrustedFramesAndBoundDepth(){
        val e=IllegalStateException("hello")
        e.stackTrace=arrayOf(StackTraceElement("other.sensitive.Name","hidden","test",1))
        assertEquals("PROBE:IllegalStateException@unknown",diagnostic("PROBE",e))
        var t:Throwable=e
        repeat(22){t=RuntimeException(t)}
        assertEquals(6,diagnostic("PROBE",t).split(" <- ").size)
    }
    @Test fun classifiedNativeFailure(){
        assertTrue(diagnostic("MIC_BUILD_MONO",UnsupportedOperationException("Cannot create AudioRecord")).contains(":UNINITIALIZED"))
    }
    @Test fun stageDoesNotPretendReady(){
        val g=SourceGate(listOf(0))
        val trace=Stage{g.report(0,it)}
        trace.step("MIC_BUILD_MONO")
        trace.recovered(UnsupportedOperationException())
        assertFalse(g.ready())
        assertEquals("",g.error)
        g.report(0,"READY:1:ts")
        assertTrue(g.ready())
        trace.step("STREAM")
        g.report(0,"ERROR:"+trace.failure(IllegalStateException()))
        assertFalse(g.ready())
    }
    @Test fun isolatedRetry(){
        val ids=mutableSetOf<String>()
        var waits=0
        val value=probeWithRetry({id->
            ids.add(id)
            if(ids.size==1)throw IllegalStateException()
            2000
        },{i,_->assertEquals(1,i)},{waits++})
        assertEquals(2000,value)
        assertEquals(2,ids.size)
        assertEquals(1,waits)
    }
    @Test fun retryLimit(){
        for(e in listOf(BindTimeout(),BinderUnavailable(),IllegalStateException())){
            var attempts=0
            assertThrows(e.javaClass){probeWithRetry({attempts++;throw e},{_,_->},{})}
            assertEquals(2,attempts)
        }
    }
    @Test fun noRetryOnDenialOrUnexpectedFailure(){
        for(e in listOf(PermissionMissing(),WrongProviderUid(),IllegalStateException(SecurityException()),IllegalArgumentException())){
            var attempts=0
            assertThrows(e.javaClass){probeWithRetry({attempts++;throw e},{_,_->},{fail()})}
            assertEquals(1,attempts)
        }
    }
    @Test fun combineStereoWithoutOverflow(){
        val b=ByteBuffer.allocate(16).order(ByteOrder.LITTLE_ENDIAN)
        for(s in listOf(32767,32767,-32768,-32768,-12000,12000,2000,4000))b.putShort(s.toShort())
        assertEquals(8,monoInPlace(b.array(),16,2))
        assertEquals(listOf(32767,-32768,0,3000),(0..3).map{b.getShort(2*it).toInt()})
    }
    @Test fun preserveMonoAndRejectBrokenFrames(){
        val b=ByteArray(1920){it.toByte()}
        val copy=b.clone()
        assertEquals(1920,monoInPlace(b,b.size,1))
        assertArrayEquals(copy,b)
        assertThrows(IllegalArgumentException::class.java){monoInPlace(b,6,2)}
        assertThrows(IllegalArgumentException::class.java){monoInPlace(b,1924,1)}
    }
    @Test fun micMonoIsPreferred(){
        val calls=mutableListOf<MicFormat>()
        negotiateMic(Stage{}){calls.add(it)}
        assertEquals(listOf(MicFormat(RATE,1)),calls)
    }
    @Test fun micNegotiationKeepsOriginalFailure(){
        val entries=mutableListOf<String>()
        val trace=Stage{entries.add(it)}
        trace.step("MIC_BUILD_MONO")
        val mode=negotiateMic(trace){stereo->
            trace.step("MIC_BUILD_MONO");if(stereo.channels==1)throw UnsupportedOperationException("Cannot create AudioRecord")
            "stereo"
        }
        assertEquals("stereo",mode)
        assertTrue(entries.any{it.startsWith("RETRY:MIC_BUILD_MONO:UnsupportedOperationException:UNINITIALIZED")})
    }
    @Test fun micDoesNotRetryDeniedAccess(){
        var count=0
        assertThrows(UnsupportedOperationException::class.java){
            negotiateMic(Stage{}){count++;throw UnsupportedOperationException(SecurityException())}
        }
        assertEquals(1,count)
    }
    @Test fun micExhaustsBoundedFormats(){
        var count=0
        assertThrows(UnsupportedOperationException::class.java){
            negotiateMic(Stage{}){count++;throw UnsupportedOperationException()}
        }
        assertEquals(5,count)
    }
}
