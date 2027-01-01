package com.mitora.airstrings

import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.ln
import kotlin.math.hypot

/** Independent string-slot to pitch map; untimed note vocabulary. */
class Tuning @JvmOverloads constructor(key: Int = 0, scale: Int = 0, octave: Int = 0) {
    @JvmField val key = key.coerceIn(0, 11)
    @JvmField val scale = scale.coerceIn(0, STEPS.lastIndex)
    @JvmField val octave = octave.coerceIn(-1, 0)
    fun pitchCount():Int=if(scale==CHROMATIC)MAX_PITCH_SLOTS else StringEngine.MAX_STRINGS
    fun midi(slot: Int): Int {
        val n=slot.coerceIn(0,pitchCount()-1)
        val intervals=STEPS[scale]
        return 60+key+12*octave+12*(n/intervals.size)+intervals[n%intervals.size]
    }
    /** Logarithmic inverse-length mapping fitted to this gam's playable range.
     * Length is Euclidean in screen-width units (corrects for rectangular viewport).
     * A small semitone hysteresis keeps a measured draft stable near pitch boundaries. */
    @JvmOverloads fun lengthSlot(length:Float,aspect:Float,previous:Int=-1):Int {
        val maximum=hypot(1.0,aspect.coerceIn(.4f,3.5f).toDouble())
        val l=if(length.isFinite())length.toDouble().coerceIn(.09,maximum)else maximum
        val fraction=(ln(maximum/l)/ln(maximum/.09)).coerceIn(0.0,1.0)
        val target=midi(0)+(midi(pitchCount()-1)-midi(0))*fraction
        var best=0
        for(i in 1 until pitchCount())if(abs(midi(i)-target)<abs(midi(best)-target))best=i
        if(previous in 0 until pitchCount()&&best!=previous&&abs(midi(previous)-target)<=abs(midi(best)-target)+.28)return previous
        return best
    }
    fun pitches(): IntArray=IntArray(pitchCount()){midi(it)}
    /** Closest available pitch relative to the selected root and octave; keeps old pitches when switching to chromatic. */
    fun nearestSlot(pitch:Int):Int {var best=0;for(i in 1 until pitchCount())if(abs(midi(i)-pitch)<abs(midi(best)-pitch))best=i;return best}
    fun remapSlot(slot:Int,previous:Tuning):Int=nearestSlot(previous.midi(slot)-previous.midi(0)+midi(0))
    fun rangeLabel():String=label(midi(0))+" – "+label(midi(pitchCount()-1))
    fun name(english:Boolean):String=KEYS[key]+" · "+(if(english) EN else VI)[scale]
    companion object {
        const val CHROMATIC=4
        const val MAX_PITCH_SLOTS=27
        @JvmStatic fun studioDefault()=Tuning(0,CHROMATIC,0)
        @JvmField val KEYS=arrayOf("C","C♯","D","D♯","E","F","F♯","G","G♯","A","A♯","B")
        @JvmField val VI=arrayOf("Ngũ cung trưởng","Ngũ cung thứ","Trưởng","Thứ tự nhiên","Đầy đủ (Chromatic)","Blues")
        @JvmField val EN=arrayOf("Major pentatonic","Minor pentatonic","Major","Natural minor","Full chromatic","Blues")
        private val STEPS=arrayOf(intArrayOf(0,2,4,7,9),intArrayOf(0,3,5,7,10),intArrayOf(0,2,4,5,7,9,11),intArrayOf(0,2,3,5,7,8,10),intArrayOf(0,1,2,3,4,5,6,7,8,9,10,11),intArrayOf(0,3,5,6,7,10))
        @JvmStatic fun label(midi:Int):String=KEYS[Math.floorMod(midi,12)]+(midi/12-1)
        @JvmStatic fun frequencyHz(midi:Int):Double=440.0*2.0.pow((midi-69)/12.0)
        @JvmStatic fun nearestSample(pitch:Int):Int {
            var best=0
            for(i in 1 until StringEngine.MIDI.size) if(abs(StringEngine.MIDI[i]-pitch)<abs(StringEngine.MIDI[best]-pitch))best=i
            return best
        }
        @JvmStatic fun rate(pitch:Int,sample:Int):Float=2.0.pow((pitch-StringEngine.MIDI[sample])/12.0).toFloat()
    }
}
