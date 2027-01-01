package com.mitora.airstrings

/** Untimed harmonic vocabulary, independent of song data. */
object ChordTheory {
    enum class Quality(@JvmField val suffix:String,@JvmField val vi:String,@JvmField val en:String,vararg offsets:Int){
        MAJOR("","Trưởng","Major",0,4,7),MINOR("m","Thứ","Minor",0,3,7),SUS2("sus2","Treo 2","Suspended 2",0,2,7),SUS4("sus4","Treo 4","Suspended 4",0,5,7),
        DOM7("7","Bảy át","Dominant 7",0,4,7,10),MAJ7("maj7","Trưởng 7","Major 7",0,4,7,11),MIN7("m7","Thứ 7","Minor 7",0,3,7,10),SIX("6","Trưởng 6","Major 6",0,4,7,9),
        MIN6("m6","Thứ 6","Minor 6",0,3,7,9),DIM("dim","Giảm","Diminished",0,3,6),AUG("aug","Tăng","Augmented",0,4,8),HALF_DIM("m7♭5","Bán giảm 7","Half-diminished 7",0,3,6,10);
        private val tones=offsets.copyOf()
        fun size():Int=tones.size
        fun intervals():IntArray=tones.copyOf()
        fun label(english:Boolean)=if(english)en else vi
    }
    data class Guide(val key:Int,val quality:Quality,val degree:String){
        fun key()=key;fun quality()=quality;fun degree()=degree
    }
    private val INTERVAL=arrayOf("R","♭2","2","♭3","3","4","♭5","5","♯5","6","♭7","7")
    private val MAJOR_STEPS=intArrayOf(0,2,4,5,7,9,11)
    private val MAJOR_QUALITIES=arrayOf(Quality.MAJOR,Quality.MINOR,Quality.MINOR,Quality.MAJOR,Quality.MAJOR,Quality.MINOR,Quality.DIM)
    private val MAJOR_DEGREES=arrayOf("I","ii","iii","IV","V","vi","vii°")
    private val MINOR_STEPS=intArrayOf(0,2,3,5,7,8,10)
    private val MINOR_QUALITIES=arrayOf(Quality.MINOR,Quality.DIM,Quality.MAJOR,Quality.MINOR,Quality.MINOR,Quality.MAJOR,Quality.MAJOR)
    private val MINOR_DEGREES=arrayOf("i","ii°","III","iv","v","VI","VII")
    @JvmStatic fun voice(root:Int,quality:Quality?,inversion:Int,lower:Boolean):IntArray{
        val q=quality?:Quality.MAJOR
        val base=(if(lower)48 else 60)+Math.floorMod(root,12)
        val inv=Math.floorMod(inversion,q.size())
        val offsets=q.intervals()
        return IntArray(offsets.size){i->base+offsets[i]+if(i<inv)12 else 0}.apply{sort()}
    }
    @JvmStatic fun name(root:Int,quality:Quality?)=Tuning.KEYS[Math.floorMod(root,12)]+(quality?.suffix?:"")
    @JvmStatic fun interval(root:Int,note:Int)=INTERVAL[Math.floorMod(note-root,12)]
    @JvmStatic fun diatonic(root:Int,minor:Boolean):Array<Guide>{
        val steps=if(minor)MINOR_STEPS else MAJOR_STEPS
        val qualities=if(minor)MINOR_QUALITIES else MAJOR_QUALITIES
        val degrees=if(minor)MINOR_DEGREES else MAJOR_DEGREES
        return Array(7){i->Guide(Math.floorMod(root+steps[i],12),qualities[i],degrees[i])}
    }
}
