package com.mitora.airstrings
import kotlin.math.*
/** Pure velocity curves and bounded channel gain. */
object PerformanceSettings {
    @JvmStatic fun clamp(value:Float,min:Float,max:Float):Float=if(value.isFinite())value.coerceIn(min,max) else min
    @JvmStatic fun velocity(strength:Float,response:Int):Float {
        val x=clamp(strength,.1f,1f)
        return when(response){1->sqrt(x);2->max(.1f,x*x);else->x}
    }
    @JvmStatic fun channel(velocity:Float,gain:Float,balance:Float,left:Boolean):Float {
        val v=clamp(velocity,0f,1f)*clamp(gain,0f,1f)
        val pan=clamp(balance,-1f,1f)
        return v*(if(left)1-max(0f,pan) else 1+min(0f,pan))
    }
}
