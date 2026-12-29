package lab.tab

import org.junit.Assert.*
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.*

class AudioControlTest {
    @Test fun minimumBufferRejectsPlatformErrors(){
        for(m in listOf(-1,-2,0,Int.MAX_VALUE))
            assertThrows(IllegalArgumentException::class.java){bufferBytes(m,RATE,2)}
        assertEquals(38400,bufferBytes(2048,RATE,2))
        assertEquals(40004,bufferBytes(20001,RATE,2))
    }
    @Test fun invalidFormatNegotiatesThroughDeviceDefault(){
        val calls=mutableListOf<MicFormat>()
        val chosen=negotiateMic(Stage{}){f->
            calls.add(f)
            if(f.rate!=0)throw IllegalArgumentException()
            f
        }
        assertEquals(MicFormat(0,1),chosen)
        assertEquals(listOf(48000,48000,44100,16000,0),calls.map{it.rate})
        assertEquals(listOf(1,2,1,1,1),calls.map{it.channels})
    }
    @Test fun noFallbackOnUnexpectedOrDenied(){
        for(e in listOf(IllegalArgumentException(SecurityException()),SecurityException(),IllegalStateException())){
            var calls=0
            assertThrows(e.javaClass){negotiateMic(Stage{}){calls++;throw e}}
            assertEquals(1,calls)
        }
    }
    @Test fun cancellationKeepsStrongerChannel(){
        for((l,r) in listOf(11000 to -11000,10000 to -12000)){
            val pcm=PcmNormalizer(RATE,2)
            val input=ByteBuffer.wrap(pcm.input).order(ByteOrder.LITTLE_ENDIAN)
            repeat(STEP){input.putShort(l.toShort()).putShort(r.toShort())}
            assertEquals(1920,pcm.convert(3840))
            assertTrue(level(pcm.output,1920)>-12)
            assertEquals(if(l>=-r)1 else 0,pcm.stats.left)
            assertEquals(1,pcm.stats.left+pcm.stats.right)
            assertTrue(pcm.stats.peakRight>-12)
        }
    }
    @Test fun minuteWithoutClockDrift(){
        for(rate in listOf(8000,16000,44100,48000,96000)){
            val pcm=PcmNormalizer(rate,1)
            repeat(3000){assertEquals(1920,pcm.convert(pcm.input.size))}
            assertEquals(60L*RATE,pcm.frames)
            assertEquals(12345L,pcm.timestamp(12345L,60L*rate))
            assertEquals(20012345L,pcm.timestamp(12345L,60L*rate-rate/50))
        }
    }
    @Test fun chunkBoundariesPreserveWaveform(){
        for(rate in listOf(11025,16000,44100,48000,88200)){
            val source=ByteArray(rate*2){(it*31).toByte()}
            fun render(chunk:Int):ByteArray {
                val pcm=PcmNormalizer(rate,1)
                val stream=java.io.ByteArrayOutputStream()
                for(i in source.indices step chunk){
                    val n=min(chunk,source.size-i)
                    source.copyInto(pcm.input,0,i,i+n)
                    val bytes=pcm.convert(n)
                    assertTrue(bytes in 0..1920)
                    stream.write(pcm.output,0,bytes)
                }
                return stream.toByteArray()
            }
            val large=render(rate/50*2)
            assertEquals(2*RATE,large.size)
            assertArrayEquals(large,render(38))
            if(rate==RATE)assertArrayEquals(source,large)
        }
    }
    @Test fun invalidNativeRatesFailBeforeAllocation(){
        for(rate in listOf(0,7999,96001,Int.MAX_VALUE))
            assertThrows(IllegalArgumentException::class.java){PcmNormalizer(rate,1)}
    }
    private val cycle=referencePcm()
    private fun sample(offset:Int=0)=ShortArray(15*RATE){cycle[(it+offset)%cycle.size]}
    @Test fun arbitraryWarmupPhase(){
        for(offset in listOf(0,771,24000,47899,80001,95999))
            assertTrue(measureReference(sample(offset)).matches)
    }
    @Test fun rejectContinuousToneAndSilence(){
        assertFalse(measureReference(ShortArray(15*RATE){cycle[it%RATE]}).matches)
        assertFalse(measureReference(ShortArray(15*RATE)).matches)
    }
    @Test fun rejectUnrelatedAudio(){
        val noise=kotlin.random.Random(78)
        assertFalse(measureReference(ShortArray(15*RATE){noise.nextInt().toShort()}).matches)
        assertFalse(measureReference(ShortArray(15*RATE){
            if(it/RATE%2==0)(4000*sin(2*PI*880*it/RATE)).toInt().toShort() else 0
        }).matches)
    }
    @Test fun rejectShortOrBrokenPattern(){
        assertFalse(measureReference(cycle).matches)
        assertFalse(measureReference(sample().apply{fill(0,5*RATE)}).matches)
        assertFalse(measureReference(ShortArray(15*RATE){cycle[(it/24000%2)*RATE+it%24000]}).matches)
    }
    @Test fun explicitManualGate(){
        val ok="Conferir gravação"
        assertNotEquals(ok,controlResult(ok,true,null))
        assertNotEquals(ok,controlResult(ok,true,Pattern(100,79,150)))
        assertEquals(ok,controlResult(ok,true,measureReference(sample())))
        assertEquals(ok,controlResult(ok,false,null))
        assertEquals("Bloqueado",controlResult("Bloqueado",true,null))
    }
    @Test fun playbackRequiresAllStages(){
        val failures=listOf("WRITE","STATE","LOOP","PLAY","HEAD")
        for(f in failures+"OK"){
            val events=mutableListOf<String>()
            fun runCheck()=verifyPlayback({if(f=="WRITE")RATE else 2*RATE},{f!="STATE"},
                {if(f=="LOOP")-1 else 0},{f!="PLAY"},{f!="HEAD"}){events.add(it)}
            if(f=="OK")runCheck()
            else assertEquals(f,assertThrows(ReferenceFailure::class.java){runCheck()}.step)
            assertEquals(f=="OK","ADVANCING" in events)
        }
    }
    @Test fun syntheticStereoThroughRawAndWav(){
        val dir=java.nio.file.Files.createTempDirectory("control").toFile()
        try{
            val raw=java.io.File(dir,"2.raw")
            val file=java.io.File(dir,"2.wav")
            val pcm=PcmNormalizer(RATE,2)
            val input=ByteBuffer.wrap(pcm.input).order(ByteOrder.LITTLE_ENDIAN)
            val source=sample(27811)
            val start=5000000000L
            java.io.DataOutputStream(raw.outputStream().buffered()).use{out->
                for(i in source.indices step STEP){
                    input.clear()
                    for(k in i until i+STEP)input.putShort(source[k]).putShort((-source[k]).toShort())
                    out.writeLong(pcm.timestamp(start,0))
                    val n=pcm.convert(pcm.input.size)
                    out.writeInt(n)
                    out.write(pcm.output,0,n)
                }
            }
            val track=readTrack(raw,start,15000)
            assertEquals(0,track.lostMs)
            assertArrayEquals(source,track.x)
            wav(file,track.x)
            val data=ByteBuffer.wrap(file.readBytes()).order(ByteOrder.LITTLE_ENDIAN)
            assertEquals(RATE,data.getInt(24))
            assertEquals(source.size*2,data.getInt(40))
            data.position(44)
            val rendered=ShortArray(source.size)
            data.asShortBuffer().get(rendered)
            assertArrayEquals(source,rendered)
            assertTrue(measureReference(rendered).matches)
        }finally{dir.deleteRecursively()}
    }
}
