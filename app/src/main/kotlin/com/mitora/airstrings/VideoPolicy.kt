package com.mitora.airstrings

import kotlin.math.*
import java.io.File

/** Bounded capture geometry and timestamps; video frames never enter the inference queue. */
object VideoPolicy {
    const val FPS=24
    const val MAX_MS=90000L
    const val FRAME_MS=1000L/FPS
    const val MAX_CLIPS=30
    const val MAX_EVENTS=12000
    const val MIN_FREE_BYTES=100L*1024*1024
    data class Size(val width:Int,val height:Int)
    @JvmStatic fun size(w:Int,h:Int):Size{
        require(w>0&&h>0)
        val factor=min(1.0,min(540.0/w,960.0/h))
        fun even(x:Int)=max(2,(floor(x*factor).toInt()/2)*2)
        return Size(even(w),even(h))
    }
    @JvmStatic fun timestampUs(origin:Long,now:Long,previous:Long):Long =
        max(previous+1,(now-origin).coerceIn(0L,MAX_MS)*1000L)
    @JvmStatic fun durationMs(lastPts:Long):Long=(lastPts/1000+FRAME_MS).coerceIn(1,MAX_MS)
    @JvmStatic fun pcmSamples(ms:Long):Long=ms.coerceIn(1,MAX_MS)*44100L/1000L
    @JvmStatic fun clipName(date:Long,duration:Long,id:String)="airstrings-video-$date-$duration-$id.mp4"
    private val pattern=Regex("airstrings-video-([0-9]+)-([0-9]+)-([a-zA-Z0-9-]+)\\.mp4")
    data class Clip(val file:File,val date:Long,val duration:Long)
    @JvmStatic fun clips(dir:File):List<Clip> = dir.listFiles().orEmpty().mapNotNull{ f->
        val m=pattern.matchEntire(f.name)?:return@mapNotNull null
        val date=m.groupValues[1].toLongOrNull()?:return@mapNotNull null
        val duration=m.groupValues[2].toLongOrNull()?:return@mapNotNull null
        if(f.isFile&&f.length()>0&&duration in 1..MAX_MS)Clip(f,date,duration)else null
    }.sortedByDescending{it.date}
}
