package com.mitora.airstrings
import kotlin.math.roundToInt
object HeroSizing {
    @JvmStatic fun copyWidth(available:Int)=(available.coerceAtLeast(0)*.56f).roundToInt().coerceAtLeast(0)
    @JvmStatic fun height(minimum:Int,measuredCopy:Int)=maxOf(0,minimum,measuredCopy)
}
