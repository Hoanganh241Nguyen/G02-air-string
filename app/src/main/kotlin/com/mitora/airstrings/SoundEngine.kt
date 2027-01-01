package com.mitora.airstrings
import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.util.Log

/** Preloaded isolated notes; no audio emitted until the chosen sample is ready. */
class SoundEngine(context:Context) {
    private val pool=SoundPool.Builder().setMaxStreams(24).setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()).build()
    private val ids=Array(3){IntArray(StringEngine.MIDI.size)}
    private val loaded=HashSet<Int>()
    private val failed=HashSet<Int>()
    private var released=false
    private val streams=IntArray(32)
    private var streamCursor=0
    private var instrument=0
    private var gain=1f
    private var pan=0f
    private var changed=Runnable {}
    init{
        pool.setOnLoadCompleteListener { _,id,status ->
            if(!released){if(status==0)loaded.add(id) else failed.add(id);changed.run()}
        }
        for(inst in ids.indices)for(n in ids[inst].indices){
            try{context.assets.openFd("notes/${inst}_${n}.wav").use { ids[inst][n]=pool.load(it,1) }}
            catch(e:Exception){Log.e("AirStrings","Note sample could not load",e)}
        }
    }
    fun onChanged(callback:Runnable){changed=callback;callback.run()}
    fun setMonitor(volume:Float,balance:Float){gain=PerformanceSettings.clamp(volume,0f,1f);pan=PerformanceSettings.clamp(balance,-1f,1f)}
    fun setInstrument(i:Int){instrument=i.coerceIn(0,2);changed.run()}
    fun ready():Boolean=!released&&ids[instrument].all{it!=0&&it in loaded}
    fun failed():Boolean=released||ids[instrument].any{it==0||it in failed}
    fun play(n:Int,strength:Float):Boolean=ready()&&n in ids[instrument].indices&&playPitch(StringEngine.MIDI[n],instrument,strength)
    fun playPitch(midi:Int,timbre:Int,strength:Float):Boolean{
        if(released||timbre !in ids.indices||midi !in 0..127)return false
        val n=Tuning.nearestSample(midi);val id=ids[timbre][n]
        if(id==0||id !in loaded)return false
        val rate=Tuning.rate(midi,n)
        if(rate !in .5f..2f)return false
        val left=PerformanceSettings.channel(strength,gain,pan,true);val right=PerformanceSettings.channel(strength,gain,pan,false)
        val stream=pool.play(id,left,right,1,0,rate)
        if(stream!=0){streams[streamCursor]=stream;streamCursor=(streamCursor+1)%streams.size}
        return stream!=0
    }
    fun pause(){if(!released)for(i in streams.indices){if(streams[i]!=0)pool.stop(streams[i]);streams[i]=0}}
    fun release(){if(!released){released=true;changed=Runnable{};pool.release()}}
}
