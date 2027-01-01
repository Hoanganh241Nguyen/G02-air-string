package com.mitora.airstrings

/** Separate model/delivery freshness from camera capture age. Old visuals may never play notes. */
object TrackingFramePolicy {
    @JvmStatic fun render(now:Long,completed:Long)=now>=completed&&now-completed<=250L
    @JvmStatic fun gesture(now:Long,analyzerAt:Long,captured:Long,calibrated:Boolean)=
        now>=analyzerAt&&now-analyzerAt<=350L&&(!calibrated||(captured<=now&&now-captured<=400L))
}
