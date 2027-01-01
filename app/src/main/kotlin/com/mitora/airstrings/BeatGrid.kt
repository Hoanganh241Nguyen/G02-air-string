package com.mitora.airstrings
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Random
import kotlin.math.*

/** Blank local step pattern and absolute, monotonic sixteenth-note clock. */
class BeatGrid {
    private val hits=IntArray(LANES)
    private var bpm=DEFAULT_BPM
    private var muted=0
    fun bpm()=bpm
    fun tempo(value:Int){bpm=clampTempo(value)}
    fun active(lane:Int,step:Int)=valid(lane,step)&&hits[lane] and (1 shl step)!=0
    fun toggle(lane:Int,step:Int):Boolean{if(!valid(lane,step))return false;hits[lane]=hits[lane] xor (1 shl step);return active(lane,step)}
    fun muted(lane:Int)=lane in 0 until LANES&&muted and (1 shl lane)!=0
    fun toggleMute(lane:Int):Boolean{if(lane !in 0 until LANES)return false;muted=muted xor (1 shl lane);return muted(lane)}
    fun audible(lane:Int,step:Int)=active(lane,step)&&!muted(lane)
    fun hasHits()=hits.any{it!=0}
    fun count()=hits.sumOf{Integer.bitCount(it)}
    fun clear(){hits.fill(0)}
    fun reset(){clear();bpm=DEFAULT_BPM;muted=0}
    fun encode()="BG1,$bpm,${muted.toString(16)},"+hits.joinToString(","){it.toString(16)}
    fun restore(value:String?):Boolean{
        if(value==null||value.length>64)return false
        val p=value.split(',')
        if(p.size!=7||p[0]!="BG1"||!p[1].matches(Regex("[0-9]{2,3}"))||!p[2].matches(Regex("[0-9a-fA-F]")))return false
        val tempo=p[1].toIntOrNull()?:return false
        val m=p[2].toIntOrNull(16)?:return false
        if(tempo !in MIN_BPM..MAX_BPM||m>=(1 shl LANES))return false
        val decoded=IntArray(LANES)
        for(lane in decoded.indices){val token=p[lane+3];if(!token.matches(Regex("[0-9a-fA-F]{1,4}")))return false;decoded[lane]=token.toIntOrNull(16)?:return false}
        bpm=tempo;muted=m;decoded.copyInto(hits);return true
    }
    data class Tick(val step:Int,val audible:Boolean){fun step()=step;fun audible()=audible}
    class Clock {
        private var anchorTime=0L
        private var anchorStep=0L
        private var lastStep=-1L
        private var nextStep=0
        private var bpm=DEFAULT_BPM
        private var running=false
        fun running()=running
        fun play(now:Long,tempo:Int){if(running)return;bpm=clampTempo(tempo);anchorTime=now;anchorStep=nextStep.toLong();lastStep=anchorStep-1;running=true}
        fun pause(){if(running)nextStep=Math.floorMod(lastStep+1,STEPS.toLong()).toInt();running=false}
        fun restart(){pause();nextStep=0}
        private fun deadline(step:Long)=anchorTime+((step-anchorStep)*15000L+bpm-1)/bpm
        fun tempo(now:Long,tempo:Int){val next=clampTempo(tempo);if(next==bpm)return;if(running){val step=max(anchorStep,lastStep+1);anchorTime=max(now,deadline(step));anchorStep=step};bpm=next}
        fun tick(now:Long):Tick?{if(!running||now<anchorTime)return null;val step=anchorStep+(now-anchorTime)*bpm/15000L;if(step<=lastStep)return null;lastStep=step;return Tick(Math.floorMod(step,STEPS.toLong()).toInt(),now-deadline(step)<=45)}
        fun nextDeadline()=deadline(max(anchorStep,lastStep+1))
    }
    companion object{
        const val LANES=4;const val STEPS=16;const val MIN_BPM=50;const val MAX_BPM=180;const val DEFAULT_BPM=100;const val SAMPLE_RATE=22050
        @JvmStatic fun clampTempo(tempo:Int)=tempo.coerceIn(MIN_BPM,MAX_BPM)
        private fun valid(lane:Int,step:Int)=lane in 0 until LANES&&step in 0 until STEPS
        @JvmStatic fun hitWav(lane:Int):ByteArray{
            require(lane in 0 until LANES)
            val duration=doubleArrayOf(.23,.19,.085,.16)
            val n=(duration[lane]*SAMPLE_RATE).toInt()
            val out=ByteBuffer.allocate(44+2*n).order(ByteOrder.LITTLE_ENDIAN)
            out.put("RIFF".toByteArray(Charsets.US_ASCII)).putInt(36+2*n)
            out.put("WAVEfmt ".toByteArray(Charsets.US_ASCII)).putInt(16).putShort(1).putShort(1)
            out.putInt(SAMPLE_RATE).putInt(SAMPLE_RATE*2).putShort(2).putShort(16)
            out.put("data".toByteArray(Charsets.US_ASCII)).putInt(2*n)
            val noise=Random(1439L+39*lane)
            var phase=0.0;var previous=0.0
            for(i in 0 until n){
                val t=i.toDouble()/SAMPLE_RATE
                val raw=noise.nextDouble()*2-1
                val high=raw-previous
                previous=raw
                val v=when(lane){
                    0->{phase+=2*PI*(48+105*exp(-t*29))/SAMPLE_RATE;.84*sin(phase)*exp(-t*18)+.11*raw*exp(-t*140)}
                    1->.51*high*exp(-t*28)+.26*sin(2*PI*176*t)*exp(-t*37)
                    2->.43*high*exp(-t*68)
                    else->{val burst=exp(-t*115)+(if(t>=.012).65*exp(-(t-.012)*115) else 0.0)+(if(t>=.025).65*exp(-(t-.025)*30) else 0.0);.40*high*burst}
                }
                val ramp=min(1.0,i/(SAMPLE_RATE*.0015))*min(1.0,(n-1-i)/(SAMPLE_RATE*.008))
                out.putShort(Math.round(32767*(v*ramp).coerceIn(-.96,.96)).toShort())
            }
            return out.array()
        }
    }
}
