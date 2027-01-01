package com.mitora.airstrings

import kotlin.math.*

/** Latest measured hand pose, with no vsync position chasing or extrapolation.
 * Fade/hold are display-only; the gesture engine consumes independently measured results. */
class HandVisualFilter {
    companion object {const val LANDMARKS=21;const val SLOTS=2;private const val FADE_MS=160L}
    class Pose(@JvmField val slot:Int) {
        @JvmField val x=FloatArray(LANDMARKS);@JvmField val y=FloatArray(LANDMARKS)
        @JvmField val tx=FloatArray(LANDMARKS);@JvmField val ty=FloatArray(LANDMARKS)
        @JvmField val jointAlpha=FloatArray(LANDMARKS);@JvmField val jointAt=LongArray(LANDMARKS){-1L}
        @JvmField var seen=-1L;@JvmField var lastAdvance=-1L;@JvmField var revision=0
        @JvmField var cadence=33f;@JvmField var opacity=0f;@JvmField var pinched=false;@JvmField var label=""
        fun clear(){seen=-1;lastAdvance=-1;opacity=0f;pinched=false;label="";cadence=33f;jointAt.fill(-1);jointAlpha.fill(0f)}
        fun present()=seen>=0
        fun holdMs()=max(150f,min(600f,2f*cadence+35f)).roundToInt()
        private fun freshMs()=max(105f,min(500f,1.65f*cadence+30f)).roundToInt()
        fun fresh(now:Long)=present()&&now-seen<=freshMs()
        fun alpha(joint:Int)=min(opacity,jointAlpha[joint])
        fun observe(h:StringEngine.TrackedHand,arrived:Long,profile:StringEngine.Sensitivity){
            for(i in 0 until LANDMARKS){
                val v=when(i){0->h.wrist;4->h.thumb;8->h.index;else->h.points?.getOrNull(i)}
                if(v==null||!v.finite()||abs(v.x)>=4||abs(v.y)>=4)continue
                val d=hypot(v.x-x[i],v.y-y[i])
                // Fast means exact latest result. Other modes only smooth tiny jitter once per AI result.
                val a=if(jointAt[i]<0||arrived-jointAt[i]>180||d>.018f||profile==StringEngine.Sensitivity.FAST)1f
                    else if(profile==StringEngine.Sensitivity.SMOOTH).65f else .85f
                x[i]+=(v.x-x[i])*a;y[i]+=(v.y-y[i])*a
                tx[i]=v.x;ty[i]=v.y;jointAt[i]=arrived;jointAlpha[i]=1f
            }
            opacity=1f;lastAdvance=arrived
        }
        fun drawAt(now:Long):Boolean{
            if(!present()||now<lastAdvance)return false
            val age=max(0L,now-seen);val hold=holdMs()
            if(age>=hold+FADE_MS){clear();return false}
            lastAdvance=now;opacity=envelope(age,hold)
            for(i in 0 until LANDMARKS){
                if(jointAt[i]<0)continue
                val jointAge=max(0L,now-jointAt[i]);if(jointAge>=hold+FADE_MS){jointAt[i]=-1;jointAlpha[i]=0f}
                else jointAlpha[i]=envelope(jointAge,hold)
            }
            return true
        }
        private fun envelope(age:Long,hold:Int):Float{if(age<=hold)return 1f;val z=((age-hold)/FADE_MS.toFloat()).coerceIn(0f,1f);return 1-z*z*(3-2*z)}
        fun nextWakeup(now:Long):Long {
            if(!present())return -1
            val hold=holdMs()
            var delay=if(fresh(now))(seen+freshMs()+1-now).coerceAtLeast(1)else Long.MAX_VALUE
            fun check(at:Long){
                if(at<0)return
                val age=now-at
                if(age<hold)delay=min(delay,hold-age+1)
                else if(age<hold+FADE_MS)delay=min(delay,32L)
            }
            check(seen);jointAt.forEach{check(it)}
            return if(delay==Long.MAX_VALUE)-1 else delay
        }
    }
    private val poses=Array(SLOTS){Pose(it)}
    private var capture=-1L;private var arrival=-1L;private var profile=StringEngine.Sensitivity.FAST
    fun setSensitivity(s:StringEngine.Sensitivity){profile=s}
    fun pose(slot:Int)=poses[slot]
    fun clear(){poses.forEach{it.clear()};capture=-1;arrival=-1}
    fun accept(observations:List<StringEngine.ObservedHand>,captured:Long,arrived:Long){
        if(captured<0||arrived<0||captured<=capture||(arrival>=0&&arrived<arrival))return
        capture=captured;arrival=arrived;advance(arrived)
        for(o in observations){
            if(o.slot !in 0 until SLOTS)continue
            val p=poses[o.slot];val h=o.hand
            if(!h.wrist.finite()||!h.index.finite()||!h.thumb.finite())continue
            val jump=if(p.present())hypot(p.tx[0]-h.wrist.x,p.ty[0]-h.wrist.y)else 1f
            val otherLabel=p.present()&&h.label.isNotEmpty()&&p.label.isNotEmpty()&&h.label!=p.label
            val replace=!p.present()||jump>.325f||(p.revision!=o.revision&&(jump>.15f||otherLabel))
            if(replace){p.clear();p.revision=o.revision}
            else{val interval=arrived-p.seen;if(interval in 8..600)p.cadence=if(interval>p.cadence*1.6f)interval.toFloat() else .80f*p.cadence+.20f*interval}
            p.seen=arrived;p.revision=o.revision;p.pinched=h.pinched;if(h.label.isNotEmpty())p.label=h.label
            p.observe(h,arrived,profile)
        }
    }
    /** Slow frames are visual only, mapped to existing wrist slots without passing through gestures. */
    fun acceptVisualOnly(hands:List<StringEngine.Hand>,arrived:Long){
        val used=BooleanArray(SLOTS)
        val observations=ArrayList<StringEngine.ObservedHand>(SLOTS)
        for(h in hands.take(SLOTS)){
            val slot=(0 until SLOTS).filter{!used[it]}.minByOrNull{i->val p=poses[i];if(!p.present()).45f else hypot(p.tx[0]-h.wrist.x,p.ty[0]-h.wrist.y)+(if(p.label.isNotEmpty()&&h.label.isNotEmpty()&&p.label!=h.label).2f else 0f)}?:continue
            used[slot]=true
            observations.add(StringEngine.ObservedHand(slot,poses[slot].revision,StringEngine.TrackedHand(h.landmarks,h.index,h.thumb,h.wrist,false,h.label,h.worldPinch,arrived)))
        }
        accept(observations,arrived,arrived)
    }
    fun advance(now:Long):Boolean{var active=false;poses.forEach{if(it.drawAt(now))active=true};return active}
    fun nextWakeup(now:Long):Long {var wait=Long.MAX_VALUE;for(p in poses){val d=p.nextWakeup(now);if(d>=0)wait=min(wait,d)};return if(wait==Long.MAX_VALUE)-1 else wait}
}
