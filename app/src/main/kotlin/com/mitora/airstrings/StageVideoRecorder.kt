package com.mitora.airstrings

import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.PixelCopy
import android.view.View
import android.view.Window
import java.io.File
import java.util.UUID
import java.util.concurrent.Executors

/** Main-thread bounded stage capture + a single independent encoder worker. No screen/mic permission.
 * PixelCopy samples the composed window (TextureView preview + Canvas). The recorder owns
 * exactly one frame at a time and skips frames rather than queueing and delaying hand tracking. */
internal class StageVideoRecorder(
    private val window:Window,private val stage:View,private val library:File,private val workRoot:File,
    private val callback:(State,File?)->Unit
){
    enum class State{PREPARING,RECORDING,FINALIZING,SAVED,FAILED,DISCARDED}
    private val ui=Handler(Looper.getMainLooper())
    private val worker=Executors.newSingleThreadExecutor{r->Thread({android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);r.run()},"AirStrings-video")}
    private val id=UUID.randomUUID().toString()
    private val work=File(workRoot,"clip-$id")
    private var encoder:StageAvcEncoder?=null // Worker only.
    private var bitmap:Bitmap?=null // Main owns except via the busy handoff.
    private val events=ArrayList<StudioData.NoteEvent>()
    private var state=State.PREPARING
    private var busy=false;private var initialized=false;private var finishing=false
    private var origin=0L;private var lastPts=-1L;private var frames=0;private var failures=0
    fun recording()=state==State.RECORDING
    fun elapsed()=if(origin==0L)0L else (SystemClock.uptimeMillis()-origin).coerceIn(0L,VideoPolicy.MAX_MS)
    private fun notify(s:State,file:File?=null){state=s;callback(s,file)}
    fun start(){
        if(stage.width<=0||stage.height<=0){complete(State.FAILED);return}
        val size=VideoPolicy.size(stage.width,stage.height)
        if(size.width<16||size.height<16){complete(State.FAILED);return}
        try{
            library.mkdirs();work.mkdirs()
            check(library.usableSpace>=VideoPolicy.MIN_FREE_BYTES&&VideoPolicy.clips(library).size<VideoPolicy.MAX_CLIPS)
            bitmap=Bitmap.createBitmap(size.width,size.height,Bitmap.Config.ARGB_8888)
        }catch(e:Throwable){Log.e("AirStrings","Video setup failed",e);complete(State.FAILED);return}
        callback(State.PREPARING,null)
        worker.execute{
            try{encoder=StageAvcEncoder(File(work,"video.mp4"),size.width,size.height)
                ui.post{initialized=true;if(state==State.FINALIZING)finishIfIdle()else{origin=SystemClock.uptimeMillis();notify(State.RECORDING);tick.run()}}
            }catch(e:Throwable){Log.e("AirStrings","Video encoder setup",e);ui.post{complete(State.FAILED)}}
        }
    }
    fun note(note:Int,midi:Int,velocity:Float,instrument:Int,gain:Float){
        if(!recording())return
        if(events.size>=VideoPolicy.MAX_EVENTS){stop();return}
        val at=elapsed()
        if(at<VideoPolicy.MAX_MS&&gain>0f)events.add(StudioData.NoteEvent(at,note,(velocity*gain).coerceIn(0f,1f),instrument,midi))
    }
    private val tick=object:Runnable{
        override fun run(){
            if(!recording())return
            if(elapsed()>=VideoPolicy.MAX_MS){stop();return}
            if(!busy)capture()
            if(recording())ui.postDelayed(this,VideoPolicy.FRAME_MS)
        }
    }
    private fun capture(){
        val b=bitmap?:return
        if(!stage.isShown||stage.width<=0||stage.height<=0)return
        val xy=IntArray(2);stage.getLocationInWindow(xy)
        val region=Rect(xy[0],xy[1],xy[0]+stage.width,xy[1]+stage.height)
        val ts=if(frames==0)0L else VideoPolicy.timestampUs(origin,SystemClock.uptimeMillis(),lastPts)
        busy=true
        try{PixelCopy.request(window,region,b,{result->
            if(result!=PixelCopy.SUCCESS){busy=false;failures++;if(failures>=12&&recording()){Log.w("AirStrings","Video capture error $result");stop()};finishIfIdle();return@request}
            if(!recording()){busy=false;finishIfIdle();return@request}
            failures=0
            worker.execute{
                try{encoder!!.frame(b,ts);ui.post{lastPts=ts;frames++;busy=false;finishIfIdle()}}
                catch(e:Throwable){Log.e("AirStrings","Video encode frame",e);ui.post{busy=false;failNow()}}
            }
        },ui)}catch(e:Throwable){Log.e("AirStrings","PixelCopy",e);busy=false;failNow()}
    }
    fun stop(){
        if(state!=State.PREPARING&&state!=State.RECORDING)return
        ui.removeCallbacks(tick);notify(State.FINALIZING);finishIfIdle()
    }
    private fun failNow(){
        if(finishing)return
        ui.removeCallbacks(tick);state=State.FINALIZING;finishing=true
        worker.execute{try{encoder?.close()}catch(_:Throwable){};encoder=null;ui.post{complete(State.FAILED)}}
    }
    private fun finishIfIdle(){
        if(state!=State.FINALIZING||busy||!initialized||finishing)return
        finishing=true
        val count=frames;val duration=VideoPolicy.durationMs(lastPts);val notes=events.filter{it.time<duration}
        worker.execute{
            var output:File?=null;var result=State.DISCARDED
            try{
                if(count>=2){
                    encoder!!.finish();encoder!!.close();encoder=null
                    val a=File(work,"audio.m4a");StageVideoComposer.audio(work,notes,duration,a)
                    val partial=File(work,"combined.mp4");StageVideoComposer.mux(File(work,"video.mp4"),a,partial)
                    library.mkdirs();val target=File(library,VideoPolicy.clipName(System.currentTimeMillis(),duration,id))
                    // Cache and private files can be on different volumes; copy into a hidden staging file.
                    val staging=File(library,".$id.part");try{partial.copyTo(staging,overwrite=false);check(staging.renameTo(target))}finally{staging.delete()}
                    output=target;result=State.SAVED
                }
            }catch(e:Throwable){Log.e("AirStrings","Video finalize",e);result=State.FAILED}
            finally{try{encoder?.close()}catch(_:Throwable){};encoder=null}
            ui.post{complete(result,output)}
        }
    }
    private fun complete(result:State,file:File?=null){
        ui.removeCallbacks(tick);bitmap?.recycle();bitmap=null;events.clear()
        worker.shutdown();work.deleteRecursively();notify(result,file)
    }
}
