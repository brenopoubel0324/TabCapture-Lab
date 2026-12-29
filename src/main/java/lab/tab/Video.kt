package lab.tab

import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.*
import android.media.projection.MediaProjection
import android.view.Surface
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.concurrent.thread
import kotlin.math.*

class Screen(private val dir:File) {
    private var display:VirtualDisplay?=null
    private var surface:Surface?=null
    private var worker:Thread?=null
    @Volatile var failure=""
    @Volatile var frames=0
    @Volatile var firstUs=0L
    @Volatile var fps=30
    @Volatile private var ending=false
    fun start(p:MediaProjection,w:Int,h:Int,dpi:Int) {
        val scale=min(1.0,1920.0/max(w,h))
        val width=(w*scale/16).toInt()*16
        val height=(h*scale/16).toInt()*16
        fun setup(rate:Int):MediaCodec {
            val c=MediaCodec.createEncoderByType("video/avc")
            try {
                val f=MediaFormat.createVideoFormat("video/avc",width,height).apply {
                    setInteger(MediaFormat.KEY_COLOR_FORMAT,MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                    setInteger(MediaFormat.KEY_FRAME_RATE,rate)
                    setFloat(MediaFormat.KEY_MAX_FPS_TO_ENCODER,rate.toFloat())
                    setLong(MediaFormat.KEY_REPEAT_PREVIOUS_FRAME_AFTER,200000L)
                    setInteger(MediaFormat.KEY_I_FRAME_INTERVAL,2)
                    setInteger(MediaFormat.KEY_BIT_RATE,6000000)
                }
                c.configure(f,null,null,MediaCodec.CONFIGURE_FLAG_ENCODE)
                surface=c.createInputSurface()
                c.start()
                return c
            }catch(e:Exception){surface?.release();c.release();throw e}
        }
        val codec=runCatching {setup(30)}.getOrElse {fps=24;setup(24)}
        worker=thread {
            var mux:MediaMuxer?=null
            try{
                val m=MediaMuxer(File(dir,"tela.mp4").path,MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
                mux=m
                var idx=-1
                val info=MediaCodec.BufferInfo()
                var stopAt=Long.MAX_VALUE
                var prev=-1L
                while(System.nanoTime()<stopAt){
                    if(ending && stopAt==Long.MAX_VALUE){
                        codec.signalEndOfInputStream()
                        stopAt=System.nanoTime()+1500000000
                    }
                    val i=codec.dequeueOutputBuffer(info,20000)
                    if(i==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED){
                        idx=m.addTrack(codec.outputFormat)
                        m.start()
                    }
                    if(i<0)continue
                    if(info.size>0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG==0){
                        if(frames==0)firstUs=info.presentationTimeUs
                        info.presentationTimeUs=max(prev+1,info.presentationTimeUs-firstUs)
                        prev=info.presentationTimeUs
                        m.writeSampleData(idx,codec.getOutputBuffer(i)!!,info)
                        frames++
                    }
                    codec.releaseOutputBuffer(i,false)
                    if(info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM!=0)break
                }
                m.stop()
            }catch(e:Throwable){failure=e.javaClass.simpleName}
            finally{runCatching{mux?.release()};runCatching{codec.release()}}
        }
        display=p.createVirtualDisplay("TabCapture",width,height,dpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,surface,null,null)
    }
    fun finish(){
        display?.release()
        ending=true
        worker?.join(2400)
        if(worker?.isAlive==true)failure="timeout"
        surface?.release()
    }
}

// AAC is generated after capture. Keep the video samples intact and align on CLOCK_MONOTONIC.
fun combine(dir:File,tracks:Collection<Track>,videoDelay:Long) {
    val video=MediaExtractor()
    val audio=MediaCodec.createEncoderByType("audio/mp4a-latm")
    val tmp=File(dir,"mix.tmp")
    val mux=MediaMuxer(tmp.path,MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
    try {
        video.setDataSource(File(dir,"tela.mp4").path)
        video.selectTrack(0)
        val vi=mux.addTrack(video.getTrackFormat(0))
        val vf=ByteBuffer.allocateDirect(8*1024*1024)
        val vb=MediaCodec.BufferInfo()
        fun drainVideo(until:Long){
            while(video.sampleTime>=0 && video.sampleTime+videoDelay<=until){
                val n=video.readSampleData(vf,0)
                vb.set(0,n,video.sampleTime+videoDelay,if(video.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC!=0) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0)
                mux.writeSampleData(vi,vf,vb)
                video.advance()
            }
        }
        val format=MediaFormat.createAudioFormat("audio/mp4a-latm",RATE,1)
        format.setInteger(MediaFormat.KEY_AAC_PROFILE,MediaCodecInfo.CodecProfileLevel.AACObjectLC)
        format.setInteger(MediaFormat.KEY_BIT_RATE,128000)
        audio.configure(format,null,null,MediaCodec.CONFIGURE_FLAG_ENCODE)
        audio.start()
        val info=MediaCodec.BufferInfo()
        var pos=0
        var sent=false
        var ai=-1
        val inputs=tracks.map{it.x}
        val limit=System.nanoTime()+45000000000L
        while(true){
            check(System.nanoTime()<limit)
            if(!sent){
                val i=audio.dequeueInputBuffer(3000)
                if(i>=0){
                    val buf=audio.getInputBuffer(i)!!.order(ByteOrder.LITTLE_ENDIAN)
                    val count=minOf(buf.capacity()/2,1024,inputs.first().size-pos)
                    for(j in pos until pos+count){
                        val x=inputs[0][j].toInt()
                        buf.putShort((if(inputs.size>1)(x+inputs[1][j])/2 else x).toShort())
                    }
                    sent=count==0
                    audio.queueInputBuffer(i,0,count*2,pos*1000000L/RATE,if(sent)MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0)
                    pos+=count
                }
            }
            val i=audio.dequeueOutputBuffer(info,2000)
            if(i==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED){
                ai=mux.addTrack(audio.outputFormat)
                mux.start()
            }
            if(i<0)continue
            if(info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG==0 && info.size>0 && info.presentationTimeUs>=0){
                drainVideo(info.presentationTimeUs)
                mux.writeSampleData(ai,audio.getOutputBuffer(i)!!,info)
            }
            audio.releaseOutputBuffer(i,false)
            if(info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM!=0) break
        }
        drainVideo(Long.MAX_VALUE)
        mux.stop()
    }finally{
        video.release()
        audio.release()
        mux.release()
    }
    check(tmp.renameTo(File(dir,"final.mp4")))
}
