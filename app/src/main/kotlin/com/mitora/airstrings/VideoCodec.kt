package com.mitora.airstrings

import android.graphics.Bitmap
import android.media.*
import android.opengl.*
import android.view.Surface
import java.io.*
import java.nio.*
import kotlin.math.min

/** Worker-owned H.264 surface encoder. One uploaded bitmap per captured frame, no camera work. */
internal class StageAvcEncoder(private val destination:File,private val width:Int,private val height:Int):Closeable {
    private var codec:MediaCodec?=null;private var surface:Surface?=null;private var muxer:MediaMuxer?=null
    private var codecStarted=false;private var muxStarted=false;private var track=-1
    private var display=EGL14.EGL_NO_DISPLAY;private var context=EGL14.EGL_NO_CONTEXT;private var window=EGL14.EGL_NO_SURFACE
    private var program=0;private var texture=0;private var pos=0;private var uv=0;private var first=true
    private val vertices=ByteBuffer.allocateDirect(16*4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply{
        put(floatArrayOf(-1f,-1f,0f,1f, 1f,-1f,1f,1f, -1f,1f,0f,0f, 1f,1f,1f,0f));position(0)
    }
    init{try{
        val format=MediaFormat.createVideoFormat("video/avc",width,height).apply{
            setInteger(MediaFormat.KEY_COLOR_FORMAT,MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE,1_800_000);setInteger(MediaFormat.KEY_FRAME_RATE,VideoPolicy.FPS);setInteger(MediaFormat.KEY_I_FRAME_INTERVAL,1)
        }
        val c=MediaCodec.createEncoderByType("video/avc");codec=c;c.configure(format,null,null,MediaCodec.CONFIGURE_FLAG_ENCODE)
        surface=c.createInputSurface();c.start();codecStarted=true
        muxer=MediaMuxer(destination.absolutePath,MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        initGl()
    }catch(e:Throwable){close();throw e}}
    private fun initGl(){
        display=EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY);check(display!=EGL14.EGL_NO_DISPLAY)
        val version=IntArray(2);check(EGL14.eglInitialize(display,version,0,version,1))
        val attrs=intArrayOf(EGL14.EGL_RED_SIZE,8,EGL14.EGL_GREEN_SIZE,8,EGL14.EGL_BLUE_SIZE,8,EGL14.EGL_RENDERABLE_TYPE,EGL14.EGL_OPENGL_ES2_BIT,EGL14.EGL_SURFACE_TYPE,EGL14.EGL_WINDOW_BIT,0x3142,1,EGL14.EGL_NONE)
        val configs=arrayOfNulls<EGLConfig>(1);val n=IntArray(1)
        check(EGL14.eglChooseConfig(display,attrs,0,configs,0,1,n,0)&&n[0]>0)
        val config=configs[0]!!
        context=EGL14.eglCreateContext(display,config,EGL14.EGL_NO_CONTEXT,intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION,2,EGL14.EGL_NONE),0)
        check(context!=EGL14.EGL_NO_CONTEXT)
        window=EGL14.eglCreateWindowSurface(display,config,surface!!,intArrayOf(EGL14.EGL_NONE),0)
        check(window!=EGL14.EGL_NO_SURFACE&&EGL14.eglMakeCurrent(display,window,window,context))
        fun shader(type:Int,source:String):Int{
            val sh=GLES20.glCreateShader(type);GLES20.glShaderSource(sh,source);GLES20.glCompileShader(sh)
            val ok=IntArray(1);GLES20.glGetShaderiv(sh,GLES20.GL_COMPILE_STATUS,ok,0)
            if(ok[0]==0){val err=GLES20.glGetShaderInfoLog(sh);GLES20.glDeleteShader(sh);error(err)}
            return sh
        }
        val vs=shader(GLES20.GL_VERTEX_SHADER,"attribute vec2 aPos; attribute vec2 aUv; varying vec2 vUv; void main(){gl_Position=vec4(aPos,0.0,1.0);vUv=aUv;}")
        val fs=shader(GLES20.GL_FRAGMENT_SHADER,"precision mediump float; varying vec2 vUv; uniform sampler2D uTex; void main(){gl_FragColor=vec4(texture2D(uTex,vUv).rgb,1.0);}")
        program=GLES20.glCreateProgram();GLES20.glAttachShader(program,vs);GLES20.glAttachShader(program,fs);GLES20.glLinkProgram(program)
        val linked=IntArray(1);GLES20.glGetProgramiv(program,GLES20.GL_LINK_STATUS,linked,0);GLES20.glDeleteShader(vs);GLES20.glDeleteShader(fs);check(linked[0]!=0)
        pos=GLES20.glGetAttribLocation(program,"aPos");uv=GLES20.glGetAttribLocation(program,"aUv")
        val ids=IntArray(1);GLES20.glGenTextures(1,ids,0);texture=ids[0]
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D,texture)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D,GLES20.GL_TEXTURE_MIN_FILTER,GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D,GLES20.GL_TEXTURE_MAG_FILTER,GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D,GLES20.GL_TEXTURE_WRAP_S,GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D,GLES20.GL_TEXTURE_WRAP_T,GLES20.GL_CLAMP_TO_EDGE)
    }
    fun frame(bitmap:Bitmap,pts:Long){
        drain(false)
        GLES20.glViewport(0,0,width,height);GLES20.glUseProgram(program)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);GLES20.glBindTexture(GLES20.GL_TEXTURE_2D,texture)
        if(first){GLUtils.texImage2D(GLES20.GL_TEXTURE_2D,0,bitmap,0);first=false}
        else GLUtils.texSubImage2D(GLES20.GL_TEXTURE_2D,0,0,0,bitmap)
        GLES20.glUniform1i(GLES20.glGetUniformLocation(program,"uTex"),0)
        vertices.position(0);GLES20.glVertexAttribPointer(pos,2,GLES20.GL_FLOAT,false,16,vertices);GLES20.glEnableVertexAttribArray(pos)
        vertices.position(2);GLES20.glVertexAttribPointer(uv,2,GLES20.GL_FLOAT,false,16,vertices);GLES20.glEnableVertexAttribArray(uv)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP,0,4)
        check(GLES20.glGetError()==GLES20.GL_NO_ERROR)
        check(EGLExt.eglPresentationTimeANDROID(display,window,pts*1000L))
        check(EGL14.eglSwapBuffers(display,window));drain(false)
    }
    private fun drain(eos:Boolean){
        val c=codec?:error("Encoder closed");val info=MediaCodec.BufferInfo();val deadline=System.nanoTime()+8_000_000_000L
        while(true){
            val index=c.dequeueOutputBuffer(info,if(eos)10000L else 0L)
            when{
                index==MediaCodec.INFO_TRY_AGAIN_LATER->{if(!eos)return;if(System.nanoTime()>deadline)error("Video encoder timeout")}
                index==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED->{check(!muxStarted);track=muxer!!.addTrack(c.outputFormat);muxer!!.start();muxStarted=true}
                index>=0->{
                    val flags=info.flags;val out=c.getOutputBuffer(index)?:error("Missing video buffer")
                    if(info.size>0&&flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG==0){check(muxStarted);out.position(info.offset);out.limit(info.offset+info.size);muxer!!.writeSampleData(track,out,info)}
                    c.releaseOutputBuffer(index,false)
                    if(flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM!=0)return
                }
            }
            if(eos&&System.nanoTime()>deadline)error("Video EOS timeout")
        }
    }
    fun finish(){codec!!.signalEndOfInputStream();drain(true);check(muxStarted);muxer!!.stop();muxStarted=false}
    override fun close(){
        try{if(display!=EGL14.EGL_NO_DISPLAY){
            if(context!=EGL14.EGL_NO_CONTEXT&&window!=EGL14.EGL_NO_SURFACE){
                if(program!=0)GLES20.glDeleteProgram(program)
                if(texture!=0)GLES20.glDeleteTextures(1,intArrayOf(texture),0)
            }
            EGL14.eglMakeCurrent(display,EGL14.EGL_NO_SURFACE,EGL14.EGL_NO_SURFACE,EGL14.EGL_NO_CONTEXT)
            if(window!=EGL14.EGL_NO_SURFACE)EGL14.eglDestroySurface(display,window)
            if(context!=EGL14.EGL_NO_CONTEXT)EGL14.eglDestroyContext(display,context)
            EGL14.eglReleaseThread();EGL14.eglTerminate(display);display=EGL14.EGL_NO_DISPLAY
        }}catch(_:Throwable){}
        try{if(codecStarted)codec?.stop()}catch(_:Throwable){};try{codec?.release()}catch(_:Throwable){};codec=null
        try{surface?.release()}catch(_:Throwable){};surface=null
        try{if(muxStarted)muxer?.stop()}catch(_:Throwable){};try{muxer?.release()}catch(_:Throwable){};muxer=null;muxStarted=false;codecStarted=false
    }
}

/** Reconstructs only app-owned isolated instrument notes, never records microphone or other apps. */
internal object StageVideoComposer {
    fun audio(dir:File,notes:List<StudioData.NoteEvent>,duration:Long,output:File){
        val wav=AudioExport.render(dir,StudioData.Recording("clip-audio","",0,duration,notes))
        val rate=WaveSynth.RATE;val total=VideoPolicy.pcmSamples(duration)
        val format=MediaFormat.createAudioFormat("audio/mp4a-latm",rate,1).apply{
            setInteger(MediaFormat.KEY_AAC_PROFILE,MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE,96000);setInteger(MediaFormat.KEY_MAX_INPUT_SIZE,8192)
        }
        val c=MediaCodec.createEncoderByType("audio/mp4a-latm");var mux:MediaMuxer?=null;var started=false;var muxStarted=false
        try{
            c.configure(format,null,null,MediaCodec.CONFIGURE_FLAG_ENCODE);c.start();started=true
            val m=MediaMuxer(output.absolutePath,MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);mux=m
            RandomAccessFile(wav,"r").use{ pcm->
                pcm.seek(44);val temp=ByteArray(8192);var fed=0L;var inputDone=false;var outputDone=false;var track=-1
                val info=MediaCodec.BufferInfo();var deadline=System.nanoTime()+10_000_000_000L
                while(!outputDone){
                    var progress=false
                    if(!inputDone){
                        val i=c.dequeueInputBuffer(2000)
                        if(i>=0){
                            val buf=c.getInputBuffer(i)?:error("Missing AAC input");buf.clear()
                            val count=min(min(temp.size,buf.remaining())/2L,total-fed).toInt()
                            if(count==0){c.queueInputBuffer(i,0,0,fed*1000000L/rate,MediaCodec.BUFFER_FLAG_END_OF_STREAM);inputDone=true}
                            else{
                                val bytes=count*2;temp.fill(0,0,bytes)
                                val available=min(bytes.toLong(),(pcm.length()-pcm.filePointer).coerceAtLeast(0L)).toInt()
                                if(available>0)pcm.readFully(temp,0,available)
                                buf.put(temp,0,bytes);c.queueInputBuffer(i,0,bytes,fed*1000000L/rate,0);fed+=count
                            };progress=true
                        }
                    }
                    val i=c.dequeueOutputBuffer(info,2000)
                    if(i==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED){check(!muxStarted);track=m.addTrack(c.outputFormat);m.start();muxStarted=true;progress=true}
                    else if(i>=0){
                        val b=c.getOutputBuffer(i)?:error("Missing AAC output")
                        if(info.size>0&&info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG==0){check(muxStarted);b.position(info.offset);b.limit(info.offset+info.size);m.writeSampleData(track,b,info)}
                        outputDone=info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM!=0;c.releaseOutputBuffer(i,false);progress=true
                    }
                    if(progress)deadline=System.nanoTime()+10_000_000_000L
                    if(System.nanoTime()>deadline)error("AAC encoder timeout")
                }
            }
            check(muxStarted);m.stop();muxStarted=false
        }finally{
            try{if(started)c.stop()}catch(_:Throwable){};try{c.release()}catch(_:Throwable){}
            try{if(muxStarted)mux?.stop()}catch(_:Throwable){};try{mux?.release()}catch(_:Throwable){}
        }
    }
    fun mux(video:File,audio:File,output:File){
        val v=MediaExtractor();val a=MediaExtractor();var mux:MediaMuxer?=null;var started=false
        try{
            v.setDataSource(video.absolutePath);a.setDataSource(audio.absolutePath)
            fun track(e:MediaExtractor,prefix:String):Int=(0 until e.trackCount).first{e.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith(prefix)==true}
            val vi=track(v,"video/");val ai=track(a,"audio/");val m=MediaMuxer(output.absolutePath,MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);mux=m
            val vt=m.addTrack(v.getTrackFormat(vi));val at=m.addTrack(a.getTrackFormat(ai));v.selectTrack(vi);a.selectTrack(ai);m.start();started=true
            val buf=ByteBuffer.allocateDirect(4*1024*1024);val info=MediaCodec.BufferInfo()
            while(v.sampleTime>=0||a.sampleTime>=0){
                val useVideo=v.sampleTime>=0&&(a.sampleTime<0||v.sampleTime<=a.sampleTime);val e=if(useVideo)v else a;val dest=if(useVideo)vt else at
                buf.clear();val n=e.readSampleData(buf,0);check(n>=0&&n<=buf.capacity());info.set(0,n,e.sampleTime,if(e.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC!=0)MediaCodec.BUFFER_FLAG_KEY_FRAME else 0)
                m.writeSampleData(dest,buf,info);e.advance()
            }
            m.stop();started=false
        }finally{v.release();a.release();try{if(started)mux?.stop()}catch(_:Throwable){};try{mux?.release()}catch(_:Throwable){}}
        val verify=MediaExtractor();try{verify.setDataSource(output.absolutePath);check(verify.trackCount>=2);val types=(0 until verify.trackCount).map{verify.getTrackFormat(it).getString(MediaFormat.KEY_MIME).orEmpty()};check(types.any{it.startsWith("video/")}&&types.any{it.startsWith("audio/")})}finally{verify.release()}
    }
}
