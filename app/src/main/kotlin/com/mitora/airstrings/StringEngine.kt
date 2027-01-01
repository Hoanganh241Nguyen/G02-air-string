package com.mitora.airstrings

import kotlin.math.*

/** Native Kotlin gesture engine. Display observations are raw, never predicted; gameplay is independent. */
class StringEngine(private val listener: Listener) {
    enum class Mode { DRAW, PLAY, STUDIO }
    enum class Sensitivity(@JvmField val deadband: Float, @JvmField val cooldown: Long) { SMOOTH(.013f,85), BALANCED(.009f,60), FAST(.0065f,35) }
    data class Point(val x: Float,val y: Float) {
        fun x()=x; fun y()=y
        fun mix(p:Point,a:Float)=Point(x+(p.x-x)*a,y+(p.y-y)*a)
        fun plus(p:Point,a:Float)=Point(x+p.x*a,y+p.y*a)
        fun minus(p:Point)=Point(x-p.x,y-p.y)
        fun finite()=x.isFinite()&&y.isFinite()
    }
    data class Hand @JvmOverloads constructor(val wrist:Point,val thumb:Point,val index:Point,val middleMcp:Point,val landmarks:Array<out Point?>?,val label:String="",val worldPinch:Float=Float.NaN) {
        fun wrist()=wrist;fun thumb()=thumb;fun index()=index;fun middleMcp()=middleMcp;fun landmarks()=landmarks;fun label()=label;fun worldPinch()=worldPinch
    }
    data class TrackedHand(val points:Array<out Point?>?,val index:Point,val thumb:Point,val wrist:Point,val pinched:Boolean,val label:String,val pinchRatio:Float,val time:Long) {
        fun points()=points;fun index()=index;fun thumb()=thumb;fun wrist()=wrist;fun pinched()=pinched;fun label()=label;fun pinchRatio()=pinchRatio;fun time()=time
    }
    data class ObservedHand(val slot:Int,val revision:Int,val hand:TrackedHand) {fun slot()=slot;fun revision()=revision;fun hand()=hand}
    fun interface Listener {fun onPluck(note:Int,strength:Float)}
    companion object {
        @JvmField val NOTES=arrayOf("C4","D4","E4","G4","A4","C5","D5","E5","G5","A5","C6","D6")
        @JvmField val MIDI=intArrayOf(60,62,64,67,69,72,74,76,79,81,84,86)
        const val MAX_STRINGS=12
        private const val LOST_MS=220L
        private const val PINCH_DOWN_MS=44L
        private const val PINCH_UP_MS=36L
        private const val PINCH_DOWN=.31f
        private const val PINCH_UP=.52f
    }
    class StringLine(@JvmField val a:Point,@JvmField val b:Point,@JvmField val note:Int) {
        @JvmField var lastStrike=-10000L; @JvmField var strength=.6f; @JvmField var strikePosition=.5f
    }
    /** Preview carries the length-derived pitch selected before release; legacy authored layouts retain assigned pitches. */
    data class DraftPreview(val a:Point,val b:Point,val note:Int,val valid:Boolean) {
        fun a()=a;fun b()=b;fun note()=note;fun valid()=valid
    }
    private data class PairDraft(val a:Point,val b:Point,val revisionA:Int,val revisionB:Int,val note:Int)
    private var pairDraft:PairDraft?=null
    private var pairAwaitOpen=false
    private class Side {var sign=0;var pendingAt=Float.NaN;var pendingTime=0.0;fun clear(){sign=0;pendingAt=Float.NaN;pendingTime=0.0}}
    private class Tip {
        var last:Point?=null;var lastTime=0L
        val sides=Array(MAX_STRINGS){Side()}
        fun clear(){last=null;lastTime=0;clearSides()}
        fun clearSides(){sides.forEach{it.clear()}}
    }
    private class Track {
        var wrist:Point?=null;var rawWrist:Point?=null;var wristVelocity=Point(0f,0f)
        var index:Point?=null;var thumb:Point?=null;var middleMcp:Point?=null
        var points:Array<Point?>?=null;var raw:Hand?=null
        var drawFrom:Point?=null;var drawTo:Point?=null;var candidateFrom:Point?=null;var draftNote=-1
        var pinch=false;var visible=false;var missed=false
        var candidateSince=-1L;var lastSeen=0L;var candidate=0;var revision=0
        var ratio=1f;var rawRatio=1f;var label=""
        val indexTip=Tip();val middleTip=Tip()
        fun reset(){
            revision++; wrist=null;rawWrist=null;index=null;thumb=null;middleMcp=null;drawFrom=null;drawTo=null;candidateFrom=null;draftNote=-1
            wristVelocity=Point(0f,0f);points=null;raw=null;pinch=false;visible=false;missed=false;candidate=0;candidateSince=-1;lastSeen=0;label="";ratio=1f;rawRatio=1f;indexTip.clear();middleTip.clear()
        }
    }
    private val lines=ArrayList<StringLine>()
    private val tracks=Array(2){Track()};private val touch=Track()
    private var currentMode=Mode.DRAW;private var currentSensitivity=Sensitivity.BALANCED
    private var aspect=1f;private var bothFingers=false;private var playable=true
    private var pitchTuning=Tuning()
    private var studioTouchDrawing=false;private var studioTouchStart:Point?=null;private var studioTouchMoved=false;private var legacyPlayTouchActive=false
    private var lastUpdate=-1L
    fun strings():List<StringLine> = lines
    fun mode()=currentMode
    fun sensitivity()=currentSensitivity
    fun twoFingers()=bothFingers
    fun setAspect(heightOverWidth:Float){if(heightOverWidth.isFinite())aspect=heightOverWidth.coerceIn(.4f,3.5f)}
    fun setTuning(tuning:Tuning){pitchTuning=tuning;cancelPair();if(studioTouchDrawing)cancelTouch()}
    /** Mapping of existing pitch indices across scales; current geometry and actual pitch retained wherever possible. */
    fun remapTuning(previous:Tuning,next:Tuning){resetTracking();for(i in lines.indices){val s=lines[i];lines[i]=StringLine(s.a,s.b,next.remapSlot(s.note,previous))};setTuning(next)}
    @JvmOverloads fun lengthNote(a:Point,b:Point,previous:Int=-1)=pitchTuning.lengthSlot(metric(clampPoint(a),clampPoint(b)),aspect,previous)
    /** Explicit action for old/preset layouts, reversible through geometry history. */
    fun retuneByLength(){resetTracking();for(i in lines.indices){val s=lines[i];lines[i]=StringLine(s.a,s.b,lengthNote(s.a,s.b))};clearSides()}
    fun setSensitivity(v:Sensitivity){if(currentSensitivity!=v){currentSensitivity=v;resetTracking()}}
    fun setTwoFingers(v:Boolean){if(bothFingers!=v){bothFingers=v;resetTracking()}}
    fun setMode(v:Mode){if(currentMode!=v){currentMode=v;resetTracking()}}
    fun resetTracking(){pairDraft=null;pairAwaitOpen=false;tracks.forEach{it.reset()};touch.reset();studioTouchDrawing=false;studioTouchStart=null;studioTouchMoved=false;legacyPlayTouchActive=false;lastUpdate=-1}
    fun resetHands(){cancelPair();tracks.forEach{it.reset()};lastUpdate=-1}
    fun playEnabled()=playable
    fun setPlayEnabled(enabled:Boolean){if(playable==enabled)return;playable=enabled;tracks.forEach{it.indexTip.clear();it.middleTip.clear()};touch.indexTip.clear();studioTouchStart=null;studioTouchMoved=false;legacyPlayTouchActive=false}
    fun expireHands(now:Long):Boolean {var changed=false;for(t in tracks)if(t.wrist!=null&&now-t.lastSeen>trackingTimeout()){t.reset();changed=true};if(changed)cancelPair();return changed}
    private fun clearSides(){tracks.forEach{it.indexTip.clearSides();it.middleTip.clearSides()};touch.indexTip.clearSides()}
    fun clear(){lines.clear();resetTracking()}
    fun undo(){cancelPair();if(lines.isNotEmpty()){lines.removeAt(lines.lastIndex);clearSides()}}
    fun preset(){clear();repeat(6){add(Point(.105f,.20f+it*.12f),Point(.895f,.20f+it*.12f))};setMode(Mode.PLAY)}
    private fun metric(a:Point,b:Point)=hypot(a.x-b.x,(a.y-b.y)*aspect)
    private fun clampPoint(p:Point)=Point(p.x.coerceIn(0f,1f),p.y.coerceIn(0f,1f))
    private fun inside(p:Point?,margin:Float)=p!=null&&p.finite()&&p.x>=-margin&&p.x<=1+margin&&p.y>=-margin&&p.y<=1+margin
    /** Sequential add() is retained for deliberately tuned presets/practice and legacy DRAW fixtures. */
    fun add(a:Point?,b:Point?):Boolean=append(a,b,lines.size)
    private fun append(a:Point?,b:Point?,note:Int):Boolean{
        if(a==null||b==null||!a.finite()||!b.finite()||lines.size>=MAX_STRINGS||note !in 0 until Tuning.MAX_PITCH_SLOTS)return false
        val aa=clampPoint(a);val bb=clampPoint(b);if(metric(aa,bb)<.09f)return false
        lines.add(StringLine(aa,bb,note));clearSides();return true
    }
    @JvmOverloads fun addByLength(a:Point?,b:Point?,previous:Int=-1):Boolean {
        if(a==null||b==null||!a.finite()||!b.finite())return false
        return append(a,b,lengthNote(a,b,previous))
    }
    // New geometry persists exact chosen slot, including repeated notes. Four-field legacy layouts remain readable.
    fun encode():String=lines.joinToString(";"){"${it.a.x},${it.a.y},${it.b.x},${it.b.y},${it.note}"}
    fun decode(value:String?){clear();if(value.isNullOrEmpty())return;for(row in value.split(";"))try{
        val v=row.split(",");if(v.size in 4..5&&lines.size<MAX_STRINGS){
            val a=Point(v[0].toFloat(),v[1].toFloat());val b=Point(v[2].toFloat(),v[3].toFloat())
            val note=if(v.size==5)v[4].toIntOrNull()?:-1 else lines.size
            if(a.finite()&&b.finite()&&note in 0 until Tuning.MAX_PITCH_SLOTS){val aa=clampPoint(a);val bb=clampPoint(b);if(hypot(aa.x-bb.x,aa.y-bb.y)>.02f)lines.add(StringLine(aa,bb,note))}
        }
    }catch(_:RuntimeException){}}
    fun drafts():List<Array<Point>> = buildList {
        pairDraft?.let{add(arrayOf(it.a,it.b))}
        for(t in tracks+touch){val a=t.drawFrom;val b=t.drawTo;if(a!=null&&b!=null)add(arrayOf(a,b))}
    }
    fun draftPreviews():List<DraftPreview> = buildList {
        fun preview(a:Point,b:Point,n:Int)=DraftPreview(a,b,n.coerceIn(0,pitchTuning.pitchCount()-1),lines.size<MAX_STRINGS&&metric(a,b)>=.09f)
        pairDraft?.let{add(preview(it.a,it.b,it.note))}
        for(t in tracks+touch){val a=t.drawFrom;val b=t.drawTo;if(a!=null&&b!=null)add(preview(a,b,if(currentMode==Mode.STUDIO&&t.draftNote>=0)t.draftNote else lines.size))}
    }
    /** Count only real, confirmed visible pinches, never a faded display skeleton. */
    fun heldEndpoints():Int=if(currentMode==Mode.STUDIO)tracks.count{it.visible&&it.pinch&&it.rawRatio<=PINCH_UP}else 0
    fun waitingForRelease():Boolean=pairAwaitOpen
    private fun trackingTimeout()=if(currentMode==Mode.STUDIO)320L else LOST_MS
    private fun clearHandTips(){for(t in tracks){t.indexTip.clear();t.middleTip.clear()}}
    private fun cancelPair(){if(pairDraft!=null){pairDraft=null;pairAwaitOpen=true;clearHandTips()}}
    private fun rawCursor(t:Track):Point?=t.raw?.let{it.index.mix(it.thumb,.5f)}
    private fun studioPlay(t:Track,now:Long){
        val index=t.raw?.index
        // Match the raw render cursor. A merely near thumb is not a confirmed pinch.
        if(!t.visible||!playable||t.pinch||t.candidate!=0||t.rawRatio<PINCH_DOWN||index==null||!inside(index,.035f)){
            t.indexTip.clear();t.middleTip.clear();return
        }
        playMotion(t.indexTip,index,now)
        val mid=t.raw?.landmarks?.getOrNull(12)
        if(bothFingers&&mid!=null&&inside(mid,.1f))playMotion(t.middleTip,mid,now)else t.middleTip.clear()
    }
    /** One pair of hands owns one draft. Update geometry only from simultaneous measured pinches.
     * On opening, freeze the last valid endpoints until the release is confirmed; never commit on loss. */
    private fun updateStudio(now:Long){
        val a=tracks[0];val b=tracks[1]
        if(studioTouchDrawing){cancelPair();if(tracks.any{it.visible&&it.pinch})pairAwaitOpen=true;clearHandTips();return}
        val pa=rawCursor(a);val pb=rawCursor(b)
        val distinct=a.rawWrist!=null&&b.rawWrist!=null&&metric(a.rawWrist!!,b.rawWrist!!)>.07f
        val bothVisible=a.visible&&b.visible&&distinct&&inside(pa,.035f)&&inside(pb,.035f)
        val bothClosed=bothVisible&&a.pinch&&b.pinch&&a.rawRatio<=PINCH_UP&&b.rawRatio<=PINCH_UP
        val draft=pairDraft
        if(draft!=null){
            clearHandTips()
            if(!bothVisible||a.revision!=draft.revisionA||b.revision!=draft.revisionB){cancelPair();return}
            if(bothClosed){val aa=clampPoint(pa!!);val bb=clampPoint(pb!!);pairDraft=PairDraft(aa,bb,a.revision,b.revision,lengthNote(aa,bb,draft.note));return}
            val released=(a.rawRatio>PINCH_UP&&!a.pinch&&a.candidate==0)||(b.rawRatio>PINCH_UP&&!b.pinch&&b.candidate==0)
            if(released){append(draft.a,draft.b,draft.note);pairDraft=null;pairAwaitOpen=true}
            return
        }
        if(pairAwaitOpen){
            // At least one measured open hand and no visible closed hand: rearm. A missing hand alone is not release.
            val visible=tracks.filter{it.visible}
            if(visible.isNotEmpty()&&visible.all{!it.pinch&&it.candidate==0&&it.rawRatio>PINCH_UP})pairAwaitOpen=false
            // Open fingers may play after the draft's release frame; the held hand never plucks.
            tracks.forEach{studioPlay(it,now)}
            return
        }
        if(bothClosed&&lines.size<MAX_STRINGS){
            clearHandTips();val aa=clampPoint(pa!!);val bb=clampPoint(pb!!);pairDraft=PairDraft(aa,bb,a.revision,b.revision,lengthNote(aa,bb));return
        }
        tracks.forEach{studioPlay(it,now)}
    }
    fun renderHands(now:Long):List<TrackedHand> = tracks.mapNotNull{t->val w=t.wrist;val i=t.index;val th=t.thumb;if(w!=null&&i!=null&&th!=null&&now-t.lastSeen<150)TrackedHand(t.points,i,th,w,t.pinch,t.label,t.ratio,t.lastSeen)else null}
    /** Raw observations, exactly one per actual AI result; stable slot identity. */
    fun observedHands(captured:Long):List<ObservedHand> = tracks.mapIndexedNotNull{slot,t->val h=t.raw;if(t.visible&&h!=null&&t.lastSeen==captured)ObservedHand(slot,t.revision,TrackedHand(h.landmarks,h.index,h.thumb,h.wrist,t.pinch,t.label,t.ratio,t.lastSeen))else null}
    private fun smooth(old:Point?,raw:Point,seconds:Float):Point {
        if(old==null||seconds<=0)return raw
        val speed=metric(old,raw)/max(.012f,seconds)
        val base=when(currentSensitivity){Sensitivity.SMOOTH->3.4f;Sensitivity.FAST->6.8f;else->4.8f}
        val cutoff=base+min(22f,speed*8.5f)
        val alpha=(1f-exp((-2*PI*cutoff*seconds).toFloat())).coerceIn(.28f,.994f)
        return old.mix(raw,alpha)
    }
    private fun cost(t:Track,h:Hand,now:Long):Float{
        val raw=t.rawWrist?:return .39f;if(t.wrist==null||now-t.lastSeen>trackingTimeout())return .39f
        val dt=((now-t.lastSeen)/1000f).coerceIn(0f,.12f)
        val predicted=raw.plus(t.wristVelocity,dt)
        return min(metric(predicted,h.wrist),metric(raw,h.wrist)*1.08f)+if(t.label.isNotEmpty()&&h.label.isNotEmpty()&&t.label!=h.label).13f else 0f
    }
    private fun valid(h:Hand)=h.wrist.finite()&&h.thumb.finite()&&h.index.finite()&&h.middleMcp.finite()&&inside(h.index,.24f)
    fun update(input:List<Hand>,now:Long){
        if(lastUpdate>=0&&now<=lastUpdate)return;lastUpdate=now;expireHands(now);tracks.forEach{it.visible=false}
        val hands=input.asSequence().filter{valid(it)}.take(2).toList()
        if(hands.size==1){
            val h=hands[0]
            // Preserve a recent confidently labelled track through a fast sweep, not an empty slot.
            val matching=tracks.filter{it.rawWrist!=null&&now-it.lastSeen<=trackingTimeout()&&it.label.isNotEmpty()&&it.label==h.label}
            val t=if(matching.size==1)matching[0] else tracks[if(cost(tracks[0],h,now)<=cost(tracks[1],h,now))0 else 1]
            updateTrack(t,h,now)
        }
        else if(hands.size==2){val h0=hands[0];val h1=hands[1];val swap=cost(tracks[0],h0,now)+cost(tracks[1],h1,now)>cost(tracks[0],h1,now)+cost(tracks[1],h0,now);updateTrack(tracks[0],if(swap)h1 else h0,now);updateTrack(tracks[1],if(swap)h0 else h1,now)}
        for(t in tracks)if(!t.visible){t.missed=true;t.indexTip.clear();t.middleTip.clear();if(t.candidate!=0){t.candidate=0;t.candidateSince=-1}}
        if(currentMode==Mode.STUDIO)updateStudio(now)
    }
    private fun updateTrack(t:Track,h:Hand,now:Long){
        val raw=t.rawWrist
        val elapsed=now-t.lastSeen
        val sameLabel=h.label.isNotEmpty()&&h.label==t.label
        val jumpLimit=if(sameLabel&&elapsed in 1..320)min(hypot(1f,aspect)*.82f,.54f+elapsed*.0035f)else .54f
        if(t.wrist!=null&&(elapsed>trackingTimeout()||(raw!=null&&metric(raw,h.wrist)>jumpLimit)))t.reset()
        val discontinuity=t.missed
        if(discontinuity){t.indexTip.clear();t.middleTip.clear();t.points=null;t.candidate=0;t.candidateSince=-1;t.candidateFrom=null;t.wristVelocity=Point(0f,0f)}
        t.missed=false
        val dt=if(t.wrist==null||discontinuity)0f else ((now-t.lastSeen)/1000f).coerceIn(.012f,.18f)
        t.rawWrist?.let{if(dt>0){val delta=h.wrist.minus(it);t.wristVelocity=t.wristVelocity.mix(Point(delta.x/dt,delta.y/dt),.55f)}}
        t.rawWrist=h.wrist;t.raw=h
        val wrist=smooth(t.wrist,h.wrist,dt);val index=smooth(t.index,h.index,dt);val thumb=smooth(t.thumb,h.thumb,dt);val middle=smooth(t.middleMcp,h.middleMcp,dt)
        t.wrist=wrist;t.index=index;t.thumb=thumb;t.middleMcp=middle
        val landmarks=h.landmarks
        if(landmarks!=null&&landmarks.size==21){val old=t.points;t.points=Array(21){k->landmarks[k]?.takeIf{it.finite()}?.let{smooth(old?.get(k),it,dt)}};t.points?.let{it[0]=wrist;it[4]=thumb;it[8]=index;it[9]=middle}}else t.points=null
        t.lastSeen=now;t.visible=true;if(h.label.isNotBlank())t.label=h.label
        val palm=max(.045f,metric(h.wrist,h.middleMcp));val ratio2D=metric(h.thumb,h.index)/palm
        val ratio=if(h.worldPinch.isFinite()&&h.worldPinch>=0&&h.worldPinch<4)h.worldPinch*.74f+ratio2D*.26f else ratio2D
        t.rawRatio=ratio;t.ratio=if(dt==0f)ratio else .2f*t.ratio+.8f*ratio
        val cursor=index.mix(thumb,.5f)
        if(currentMode==Mode.STUDIO){
            // Debounce each hand's pinch independently, but defer creation/play until BOTH tracks are updated.
            if(discontinuity){t.pinch=false;t.candidate=0;t.candidateSince=-1}
            val rawCursor=h.index.mix(h.thumb,.5f)
            if(!t.pinch){
                if(t.ratio<PINCH_DOWN&&inside(rawCursor,.03f)){
                    if(t.candidate!=1){t.candidate=1;t.candidateSince=now}
                    if(now-t.candidateSince>=PINCH_DOWN_MS){t.pinch=true;t.candidate=0;t.candidateSince=-1}
                }else{t.candidate=0;t.candidateSince=-1}
            }else{
                if(t.ratio>PINCH_UP){
                    if(t.candidate!=-1){t.candidate=-1;t.candidateSince=now}
                    if(now-t.candidateSince>=PINCH_UP_MS){t.pinch=false;t.candidate=0;t.candidateSince=-1}
                }else{t.candidate=0;t.candidateSince=-1}
            }
            return
        }
        if(currentMode==Mode.DRAW){
            if(discontinuity&&t.pinch&&ratio>=PINCH_DOWN){t.pinch=false;t.drawFrom=null;t.drawTo=null;t.candidateFrom=null;t.candidate=0;t.candidateSince=-1}
            if(!t.pinch){
                if(t.ratio<PINCH_DOWN&&inside(cursor,.03f)){
                    if(t.candidate!=1){t.candidate=1;t.candidateSince=now;t.candidateFrom=cursor}
                    if(now-t.candidateSince>=PINCH_DOWN_MS){t.pinch=true;t.candidate=0;t.drawFrom=t.candidateFrom;t.drawTo=cursor}
                }else{t.candidate=0;t.candidateSince=-1;t.candidateFrom=null}
            }else{
                if(t.ratio>PINCH_UP){if(t.candidate != -1){t.candidate=-1;t.candidateSince=now};if(now-t.candidateSince>=PINCH_UP_MS){add(t.drawFrom,t.drawTo);t.pinch=false;t.candidate=0;t.drawFrom=null;t.drawTo=null;t.candidateFrom=null}}
                else{t.candidate=0;t.drawTo=clampPoint(cursor)}
            }
            t.indexTip.clear();t.middleTip.clear()
        }else{
            t.pinch=t.ratio<PINCH_DOWN
            if(!playable||t.pinch||!inside(h.index,.035f)){t.indexTip.clear();t.middleTip.clear()}
            else{playMotion(t.indexTip,h.index,now);val mid=h.landmarks?.getOrNull(12);if(bothFingers&&inside(mid,.1f)&&mid!=null)playMotion(t.middleTip,mid,now)else t.middleTip.clear()}
        }
    }
    private fun cancelTouch(){touch.reset();studioTouchDrawing=false;studioTouchStart=null;studioTouchMoved=false;legacyPlayTouchActive=false}
    fun tickTouch(p:Point?,action:Int,now:Long){
        if(action==3||p==null||!p.finite()){cancelTouch();return}
        val q=clampPoint(p)
        if(currentMode==Mode.STUDIO){
            if(studioTouchDrawing)return
            if(!playable){touch.reset();studioTouchStart=null;return}
            val start=studioTouchStart
            when {
                action==0->{touch.reset();studioTouchStart=q;studioTouchMoved=false;playMotion(touch.indexTip,q,now)}
                action==1&&start!=null->{if(metric(start,q)>.018f)studioTouchMoved=true;if(studioTouchMoved)playMotion(touch.indexTip,q,now)}
                action==2&&start!=null->{if(metric(start,q)>.018f)studioTouchMoved=true;if(studioTouchMoved)playMotion(touch.indexTip,q,now)else tapString(q,now);touch.reset();studioTouchStart=null;studioTouchMoved=false}
                else->{touch.reset();studioTouchStart=null;studioTouchMoved=false}
            };return
        }
        if(currentMode==Mode.PLAY&&!playable){touch.reset();legacyPlayTouchActive=false;return}
        when(action){
            0->{touch.reset();if(currentMode==Mode.DRAW){touch.drawFrom=q;touch.drawTo=q}else{legacyPlayTouchActive=true;playMotion(touch.indexTip,q,now);tapString(q,now)}}
            1->{if(currentMode==Mode.DRAW&&touch.drawFrom!=null)touch.drawTo=q else if(currentMode==Mode.PLAY&&legacyPlayTouchActive)playMotion(touch.indexTip,q,now)}
            2->{if(currentMode==Mode.DRAW&&touch.drawFrom!=null)add(touch.drawFrom,q)else if(currentMode==Mode.PLAY&&legacyPlayTouchActive)playMotion(touch.indexTip,q,now);touch.reset();legacyPlayTouchActive=false}
            else->{touch.reset();legacyPlayTouchActive=false}
        }
    }
    fun tickStudioTouchDraw(p:Point?,action:Int){
        if(currentMode!=Mode.STUDIO)return;if(action==3||p==null||!p.finite()){cancelTouch();return};val q=clampPoint(p)
        if(action==0){cancelPair();clearHandTips();touch.reset();studioTouchStart=null;studioTouchMoved=false;studioTouchDrawing=true;touch.drawFrom=q;touch.drawTo=q;touch.draftNote=lengthNote(q,q)}
        else if(studioTouchDrawing&&action==1){touch.drawTo=q;touch.drawFrom?.let{touch.draftNote=lengthNote(it,q,touch.draftNote)}}
        else if(studioTouchDrawing&&action==2){val a=touch.drawFrom; if(a!=null)addByLength(a,q,touch.draftNote);cancelTouch()}
    }
    /** Android two-pointer input mirrors the air gesture: each pointer controls its own end. */
    fun tickStudioTouchEndpoints(a:Point?,b:Point?,action:Int){
        if(currentMode!=Mode.STUDIO)return
        if(action==3||a==null||b==null||!a.finite()||!b.finite()){cancelTouch();return}
        val aa=clampPoint(a);val bb=clampPoint(b)
        when {
            action==0->{cancelPair();clearHandTips();touch.reset();studioTouchStart=null;studioTouchMoved=false;studioTouchDrawing=true;touch.drawFrom=aa;touch.drawTo=bb;touch.draftNote=lengthNote(aa,bb)}
            studioTouchDrawing&&action==1->{touch.drawFrom=aa;touch.drawTo=bb;touch.draftNote=lengthNote(aa,bb,touch.draftNote)}
            // Keep the last displayed geometry AND pitch rather than the finger movement on lift.
            studioTouchDrawing&&action==2->{append(touch.drawFrom,touch.drawTo,touch.draftNote);cancelTouch()}
        }
    }
    fun drawing()=pairDraft!=null||touch.drawFrom!=null||tracks.any{it.drawFrom!=null}
    private fun tapString(p:Point,now:Long){
        var nearest:StringLine?=null;var best=.027f;var at=.5f
        for(s in lines){val dist=abs(signedDistance(s,p));val u=projection(s,p);if(dist<=best&&u>=0&&u<=1){best=dist;nearest=s;at=u}}
        nearest?.let{if(now-it.lastStrike>=currentSensitivity.cooldown){it.lastStrike=now;it.strength=.66f;it.strikePosition=at.coerceIn(.05f,.95f);listener.onPluck(it.note,it.strength)}}
    }
    private fun signedDistance(s:StringLine,p:Point):Float {val dx=s.b.x-s.a.x;val dy=(s.b.y-s.a.y)*aspect;return (dx*(p.y-s.a.y)*aspect-dy*(p.x-s.a.x))/max(.0001f,hypot(dx,dy))}
    private fun projection(s:StringLine,p:Point):Float {val dx=s.b.x-s.a.x;val dy=(s.b.y-s.a.y)*aspect;return ((p.x-s.a.x)*dx+(p.y-s.a.y)*aspect*dy)/max(.0001f,dx*dx+dy*dy)}
    private data class Crossing(val line:StringLine,val at:Float,val whenMs:Double)
    /** Measured consecutive fingertip segments. Arm away from the string; trigger on the first
     * real crossing + a small penetration. Explicit loss/identity reset still clears all sides. */
    private fun playMotion(tip:Tip,p:Point,now:Long){
        if(!p.finite())return
        val dt=now-tip.lastTime;val old=tip.last;val movement=old?.let{metric(it,p)}?:0f
        val maxMove=hypot(1f,aspect)*.82f
        if(old!=null&&(dt<=0||(tip!==touch.indexTip&&(dt>trackingTimeout()||movement>maxMove))))tip.clear()
        val last=tip.last
        val speed=if(last==null)0f else movement/max(.012f,dt/1000f)
        tip.last=p;tip.lastTime=now
        val arm=currentSensitivity.deadband*.88f
        val penetration=max(.0014f,currentSensitivity.deadband*.23f)
        val hits=ArrayList<Crossing>(4)
        for(i in lines.indices){
            val s=lines[i];val side=tip.sides[i];val d=signedDistance(s,p)
            val stable=if(d>=arm)1 else if(d<=-arm)-1 else 0
            if(last==null||side.sign==0){if(stable!=0)side.sign=stable;continue}
            val d0=signedDistance(s,last);val from=side.sign
            if(d*from>=0f){side.pendingAt=Float.NaN;continue}
            // Intersect the actual adjacent samples, never an extrapolated or stale anchor.
            if(d0*from>=0f){
                val a=(d0/(d0-d)).coerceIn(0f,1f)
                val cross=last.mix(p,a);val at=projection(s,cross)
                val pad=min(.075f,.016f/max(.09f,metric(s.a,s.b)))
                if(at in -pad..(1f+pad)){side.pendingAt=at;side.pendingTime=(now-dt).toDouble()+dt*a}
                else side.pendingAt=Float.NaN
            }
            if(side.pendingAt.isFinite()&&d*from<=-penetration){
                if(now-s.lastStrike>=currentSensitivity.cooldown)hits.add(Crossing(s,side.pendingAt,side.pendingTime))
                // Need to leave the narrow band before rearming, even after a cooldown-suppressed hit.
                side.clear();if(stable!=0)side.sign=stable
            }else if(stable!=0&&stable!=from){side.clear();side.sign=stable}
        }
        hits.sortBy{it.whenMs}
        for(h in hits){val s=h.line;s.lastStrike=now;s.strikePosition=h.at.coerceIn(.05f,.95f);s.strength=(.23f+speed*.27f).coerceIn(.23f,1f);listener.onPluck(s.note,s.strength)}
    }
}
