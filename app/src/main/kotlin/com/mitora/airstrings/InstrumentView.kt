package com.mitora.airstrings

import android.content.Context
import android.graphics.*
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import kotlin.math.*

/** Real-time overlay on CameraX PreviewView. Display interpolation never enters StringEngine. */
internal class InstrumentView(context: Context, private val engine: StringEngine): View(context) {
    private companion object {
        val COLORS = arrayOf(
            intArrayOf(0xffCBF75B.toInt(),0xff65EDF5.toInt(),0xffAD94FF.toInt(),0xffFF72B5.toInt(),0xffFFC876.toInt(),0xff65EDF5.toInt()),
            intArrayOf(0xffC1ACFF.toInt(),0xffF29BDA.toInt(),0xff8EA5FF.toInt(),0xffD0E4FF.toInt(),0xffD2A2F7.toInt(),0xff81D6D7.toInt()),
            intArrayOf(0xffFFB178.toInt(),0xffFFCF91.toInt(),0xffFF8FA7.toInt(),0xffF6A8F2.toInt(),0xffC2AEFF.toInt(),0xffF5E47A.toInt()))
        val BACKS = arrayOf(intArrayOf(0xff22234A.toInt(),0xff11112B.toInt(),0xff1B2245.toInt()),intArrayOf(0xff26203B.toInt(),0xff141120.toInt(),0xff39244D.toInt()),intArrayOf(0xff362039.toInt(),0xff171222.toInt(),0xff40292F.toInt()))
        val HAND_COLORS = intArrayOf(0xff65EDF5.toInt(),0xffAD94FF.toInt())
        val BONES = arrayOf(intArrayOf(0,1),intArrayOf(1,2),intArrayOf(2,3),intArrayOf(3,4),intArrayOf(0,5),intArrayOf(5,6),intArrayOf(6,7),intArrayOf(7,8),intArrayOf(5,9),intArrayOf(9,10),intArrayOf(10,11),intArrayOf(11,12),intArrayOf(9,13),intArrayOf(13,14),intArrayOf(14,15),intArrayOf(15,16),intArrayOf(13,17),intArrayOf(0,17),intArrayOf(17,18),intArrayOf(18,19),intArrayOf(19,20))
        const val WAVE_STEPS = 32
        val WAVE1 = FloatArray(WAVE_STEPS+1) { sin(Math.PI*it/WAVE_STEPS).toFloat() }
        val WAVE2 = FloatArray(WAVE_STEPS+1) { sin(2*Math.PI*it/WAVE_STEPS).toFloat() }
        const val INVALID = MotionEvent.INVALID_POINTER_ID
        val WHITE = 0xffF8FAFF.toInt()
        val LIME = 0xffCBF75B.toInt()
        val PINK = 0xffFF72B5.toInt()
        val CYAN = 0xff65EDF5.toInt()
        val PALE = 0xffC0C9E8.toInt()
    }
    private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val area=RectF(); private val rect=RectF(); private val path=Path()
    private val visuals=HandVisualFilter()
    private val renderWake=Runnable{invalidate()}
    private val density=resources.displayMetrics.density
    private var cameraVisible=false;private var skeleton=true;private var english=false
    private var showLabels=true;private var showMetrics=false;private var performanceLock=false;private var look=0
    private var activePointer=INVALID;private var drawPointerA=INVALID;private var drawPointerB=INVALID
    private var blockUntilAllUp=false
    private var offlineGradient: Shader?=null;private var liveGradient:Shader?=null
    private val regular=Typeface.create("sans-serif",Typeface.NORMAL);private val medium=Typeface.create("sans-serif-medium",Typeface.NORMAL)
    private var targetNote=-1
    private var noteDetails=Array(Tuning.MAX_PITCH_SLOTS){i->pitchText(Tuning.studioDefault().midi(i))}
    private var guide="Đưa cả bàn tay vào khung"
    private var gestureHits=0;private var audioMisses=0
    fun setAudioStats(hits:Int,misses:Int){gestureHits=hits;audioMisses=misses}
    private var measure="";private var jamState="";private var jamBeat=0
    private var changed:()->Unit={}
    init { isFocusable=true;isClickable=true;contentDescription=t("Khung đàn không khí. Hai ngón chạm để vẽ, một ngón để gảy.","Air instrument canvas. Two fingers draw; one finger plays.") }
    private fun dp(v:Float)=v*density
    private fun t(vi:String,en:String)=if(english)en else vi
    fun setOnChanged(callback:()->Unit){ changed=callback }
    fun setEnglish(v:Boolean){english=v;contentDescription=t("Khung đàn. Chụm ngón cái và trỏ ở cả hai tay, kéo hai đầu dây, mở một tay để chốt. Lướt để gảy.","Instrument canvas. Pinch both hands, pull the two ends, release one hand to create a string. Swipe to play.") }
    fun setLook(theme:Int,labels:Boolean,metrics:Boolean){look=theme.coerceIn(0,BACKS.lastIndex);showLabels=labels;showMetrics=metrics;makeGradients(width,height);invalidate()}
    fun setPerformanceLock(v:Boolean){performanceLock=v;invalidate()}
    fun setJam(value:String,beat:Int){if(value!=jamState||beat!=jamBeat){jamState=value;jamBeat=beat;postInvalidateOnAnimation()}}
    private fun pitchText(midi:Int)=Tuning.label(midi)+" · "+Tuning.frequencyHz(midi).roundToInt()+" Hz"
    fun setTuning(tuning:Tuning){engine.setTuning(tuning);noteDetails=Array(tuning.pitchCount()){i->pitchText(tuning.midi(i))};invalidate()}
    fun setTargetNote(n:Int){targetNote=n;invalidate()}
    fun setCameraVisible(v:Boolean){if(!v)visuals.clear();if(cameraVisible!=v||!v){cameraVisible=v;invalidate()}}
    fun resetHandVisuals(){visuals.clear();postInvalidateOnAnimation()}
    fun setSkeleton(v:Boolean){skeleton=v;invalidate()}
    fun setTrackingProfile(){visuals.setSensitivity(engine.sensitivity());visuals.clear();invalidate()}
    fun update(hands:List<StringEngine.Hand>,delivered:Long,g:String,m:String,allowGesture:Boolean){
        // Visual time is result delivery, not a possibly stale sensor clock. Never play notes on stale images.
        if(allowGesture)engine.update(hands,delivered) else engine.resetHands()
        if(cameraVisible){visuals.setSensitivity(engine.sensitivity());if(allowGesture)visuals.accept(engine.observedHands(delivered),delivered,delivered) else visuals.acceptVisualOnly(hands,delivered)}
        guide=g;measure=m;postInvalidateOnAnimation();changed()
    }
    fun setGuide(s:String){guide=s;invalidate()}
    fun refresh(){invalidate();changed()}
    fun cancelInteraction(){
        engine.tickStudioTouchDraw(null,3);engine.tickTouch(StringEngine.Point(0f,0f),3,SystemClock.uptimeMillis())
        activePointer=INVALID;drawPointerA=INVALID;drawPointerB=INVALID;blockUntilAllUp=false
    }
    override fun onSizeChanged(w:Int,h:Int,oldw:Int,oldh:Int){
        super.onSizeChanged(w,h,oldw,oldh);area.set(0f,0f,w.toFloat(),h.toFloat())
        if(oldw>0&&oldh>0&&(oldw!=w||oldh!=h)){visuals.clear();engine.resetHands();cancelInteraction()}
        if(w>0&&h>0){engine.setAspect(h.toFloat()/w);makeGradients(w,h)}
    }
    private fun makeGradients(w:Int,h:Int){if(w<=0||h<=0)return
        offlineGradient=LinearGradient(0f,0f,w.toFloat(),h.toFloat(),BACKS[look],null,Shader.TileMode.CLAMP)
        liveGradient=LinearGradient(0f,0f,0f,h.toFloat(),intArrayOf(0x6C101021,0x07101021,0x11101021,0x69101021),floatArrayOf(0f,.20f,.78f,1f),Shader.TileMode.CLAMP)
    }
    private fun x(v:StringEngine.Point)=v.x*area.width()
    private fun y(v:StringEngine.Point)=v.y*area.height()
    private fun faded(c:Int,max:Int,a:Float)=(c and 0xffffff) or ((max*a).roundToInt().coerceIn(0,255) shl 24)
    private fun color(c:Int){p.shader=null;p.color=c;p.style=Paint.Style.FILL;p.strokeWidth=dp(1f);p.strokeCap=Paint.Cap.ROUND}
    private fun line(c:Canvas,ax:Float,ay:Float,bx:Float,by:Float,col:Int,w:Float){color(col);p.strokeWidth=dp(w);c.drawLine(ax,ay,bx,by,p)}
    private fun circle(c:Canvas,x:Float,y:Float,r:Float,col:Int){color(col);c.drawCircle(x,y,dp(r),p)}
    private fun ring(c:Canvas,x:Float,y:Float,r:Float,col:Int,w:Float){color(col);p.style=Paint.Style.STROKE;p.strokeWidth=dp(w);c.drawCircle(x,y,dp(r),p)}
    private fun text(c:Canvas,s:String,x:Float,y:Float,col:Int,size:Float=11f,bold:Boolean=true){color(col);p.textSize=dp(size);p.typeface=if(bold)medium else regular;c.drawText(s,x,y,p)}
    private fun pill(c:Canvas,s:String,left:Float,top:Float,col:Int,size:Float=11f){
        p.textSize=dp(size);p.typeface=medium
        val maxWidth=(width-dp(14f)).coerceAtLeast(dp(25f));val fit=android.text.TextUtils.ellipsize(s,android.text.TextPaint(p),maxWidth-dp(16f),android.text.TextUtils.TruncateAt.END).toString()
        val w=p.measureText(fit)+dp(16f);val x=left.coerceIn(dp(7f),(width-w-dp(7f)).coerceAtLeast(dp(7f)))
        val y=top.coerceIn(dp(5f),(height-dp(30f)).coerceAtLeast(dp(5f)))
        rect.set(x,y,x+w,y+dp(25f));color(0xe5090A1E.toInt());c.drawRoundRect(rect,dp(12f),dp(12f),p)
        text(c,fit,x+dp(8f),y+dp(16f),col,size,true)
    }
    private fun pitchBadge(c:Canvas,label:String,cx:Float,top:Float,col:Int,draft:Boolean){
        val size=if(draft)13f else 10f
        val padding=dp(if(draft)16f else 10f)
        p.textSize=dp(size);p.typeface=medium
        val bw=(p.measureText(label)+padding).coerceAtMost((width-dp(12f)).coerceAtLeast(dp(24f)))
        val bh=dp(if(draft)30f else 20f)
        val left=(cx-bw*.5f).coerceIn(dp(6f),(width-bw-dp(6f)).coerceAtLeast(dp(6f)))
        val y=top.coerceIn(dp(5f),(height-bh-dp(5f)).coerceAtLeast(dp(5f)))
        rect.set(left,y,left+bw,y+bh);color(if(draft)0xf21B1640.toInt() else 0xec090A1E.toInt())
        c.drawRoundRect(rect,dp(9f),dp(9f),p)
        color(col);p.style=Paint.Style.STROKE;p.strokeWidth=dp(if(draft)1.6f else .8f)
        c.drawRoundRect(rect,dp(9f),dp(9f),p)
        val fit=android.text.TextUtils.ellipsize(label,android.text.TextPaint().apply{textSize=dp(size);typeface=medium},(bw-padding*.65f).coerceAtLeast(1f),android.text.TextUtils.TruncateAt.END).toString()
        p.textSize=dp(size);p.typeface=medium
        val tw=p.measureText(fit)
        text(c,fit,left+(bw-tw)/2,y+bh*.68f,col,size,true)
    }
    private fun bracket(c:Canvas,x:Float,y:Float,sx:Float,sy:Float,col:Int){
        line(c,x,y,x+sx*dp(15f),y,col,1.7f);line(c,x,y,x,y+sy*dp(15f),col,1.7f)
    }
    override fun onDraw(c:Canvas){
        super.onDraw(c);removeCallbacks(renderWake);if(width<=0||height<=0)return
        val now=SystemClock.uptimeMillis();engine.expireHands(now)
        if(cameraVisible)visuals.advance(now)
        var visibleHands=0;var freshHands=0
        if(cameraVisible)for(i in 0 until HandVisualFilter.SLOTS){
            val h=visuals.pose(i);if(h.present()&&h.opacity>.002f){visibleHands++;if(h.fresh(now))freshHands++}
        }
        if(!cameraVisible){p.shader=offlineGradient;p.style=Paint.Style.FILL;c.drawRect(area,p);p.shader=null}
        if(!cameraVisible){
            var xx=dp(20f);while(xx<width){line(c,xx,0f,xx,height.toFloat(),0x16C9C1FF,.6f);xx+=dp(30f)}
            var yy=dp(20f);while(yy<height){line(c,0f,yy,width.toFloat(),yy,0x16C9C1FF,.6f);yy+=dp(30f)}
        }
        val active=visibleHands>0;val bracketColor=if(freshHands>0) LIME else 0x668BB4CB
        val m=dp(12f)
        bracket(c,m,m,1f,1f,bracketColor);bracket(c,width-m,m,-1f,1f,bracketColor)
        bracket(c,m,height-m,1f,-1f,bracketColor);bracket(c,width-m,height-m,-1f,-1f,bracketColor)
        var animation=false
        val strings=engine.strings()
        for(i in strings.indices){
            val s=strings[i];val col=if(s.note==targetNote)0xffFFCB68.toInt() else COLORS[look][i%COLORS[look].size]
            val ax=x(s.a);val ay=y(s.a);val bx=x(s.b);val by=y(s.b);val dx=bx-ax;val dy=by-ay
            val len=hypot(dx,dy);if(len<1f)continue
            val age=now-s.lastStrike;val vibrating=age in 0..619
            val amp=if(vibrating)dp(18f)*s.strength*exp(-age/163.0).toFloat() else 0f
            val nx=-dy/len;val ny=dx/len
            path.reset();path.moveTo(ax,ay)
            if(!vibrating)path.lineTo(bx,by) else{
                animation=true
                val mode1=amp*(sin(Math.PI*s.strikePosition)*sin(age*.081)).toFloat()
                val mode2=amp*.27f*(sin(2*Math.PI*s.strikePosition)*sin(age*.14)).toFloat()
                for(j in 1..WAVE_STEPS){
                    val at=j.toFloat()/WAVE_STEPS;val v=mode1*WAVE1[j]+mode2*WAVE2[j]
                    path.lineTo(ax+at*dx+nx*v,ay+at*dy+ny*v)
                }
            }
            color((col and 0xffffff) or 0x17000000);p.style=Paint.Style.STROKE;p.strokeWidth=dp(if(vibrating)16f else 9f);c.drawPath(path,p)
            color((col and 0xffffff) or 0x44000000);p.style=Paint.Style.STROKE;p.strokeWidth=dp(if(s.note==targetNote)12f else if(vibrating)7f else 4f);c.drawPath(path,p)
            color(if(vibrating&&age<140)WHITE else col);p.style=Paint.Style.STROKE;p.strokeWidth=dp(if(s.note==targetNote)3.6f else if(vibrating)2.9f else 2.2f);c.drawPath(path,p)
            ring(c,ax,ay,4.4f,col,1.6f);circle(c,ax,ay,2.2f,WHITE);ring(c,bx,by,4.4f,col,1.6f);circle(c,bx,by,2.2f,WHITE)
            if(vibrating&&age<240){val fx=ax+dx*s.strikePosition;val fy=ay+dy*s.strikePosition;val a=(155*(1-age/240f)).toInt().coerceAtLeast(0);ring(c,fx,fy,6+age*.06f,(col and 0xffffff) or (a shl 24),1.6f)}
            if(showLabels||s.note==targetNote){
                val name=noteDetails.getOrElse(s.note){""}
                pitchBadge(c,name,bx,by-dp(27f),col,false)
            }
        }
        val drafts=engine.draftPreviews()
        for(d in drafts){
            val ax=x(d.a);val ay=y(d.a);val bx=x(d.b);val by=y(d.b)
            val draftColor=if(d.valid)PINK else PALE
            line(c,ax,ay,bx,by,0x55FF72B5,12f);line(c,ax,ay,bx,by,draftColor,3.4f)
            circle(c,ax,ay,4f,WHITE);ring(c,ax,ay,11f,CYAN,2.2f)
            circle(c,bx,by,4f,WHITE);ring(c,bx,by,11f,0xffAD94FF.toInt(),2.2f)
        }
        if(cameraVisible)for(slot in 0 until HandVisualFilter.SLOTS){
            val h=visuals.pose(slot);if(!h.present()||h.opacity<=.002f)continue
            val col=HAND_COLORS[slot]
            if(skeleton){
                for(b in BONES){val a=b[0];val z=b[1];val f=min(h.alpha(a),h.alpha(z));if(f>.002f)line(c,h.x[a]*area.width(),h.y[a]*area.height(),h.x[z]*area.width(),h.y[z]*area.height(),faded(col,170,f),1.5f)}
                for(j in 0 until HandVisualFilter.LANDMARKS){val f=h.alpha(j);if(f>.002f)circle(c,h.x[j]*area.width(),h.y[j]*area.height(),if(j==8||j==4)3f else 2.1f,faded(col,235,f))}
            }
            val xx=h.x[8]*area.width();val yy=h.y[8]*area.height();val tip=h.alpha(8)
            if(tip>.002f){circle(c,xx,yy,16f,faded(LIME,32,tip));ring(c,xx,yy,9f,faded(LIME,255,tip),2f);circle(c,xx,yy,3.2f,faded(WHITE,255,tip))}
            if(engine.mode()!=StringEngine.Mode.PLAY){
                val tx=h.x[4]*area.width();val ty=h.y[4]*area.height();val thumb=h.alpha(4);val pinch=h.pinched&&h.fresh(now)
                if(thumb>.002f)ring(c,tx,ty,7f,faded(if(pinch)PINK else WHITE,if(pinch)255 else 175,thumb),1.5f)
                if(pinch&&min(thumb,tip)>.002f){val f=min(thumb,tip);line(c,xx,yy,tx,ty,faded(PINK,255,f),2.2f);circle(c,(xx+tx)/2,(yy+ty)/2,4f,faded(PINK,255,f))}
            }
            if(!h.pinched&&engine.mode()!=StringEngine.Mode.DRAW&&engine.twoFingers()&&h.alpha(12)>.002f)ring(c,h.x[12]*area.width(),h.y[12]*area.height(),7f,faded(col,255,h.alpha(12)),1.6f)
        }
        // Pitch stays legible above the skeleton and never depends on the label preference.
        for(d in drafts){
            val label=noteDetails.getOrElse(d.note){""}+(if(d.valid)"" else " · "+t("Kéo rộng hơn","Pull apart"))
            pitchBadge(c,label,(x(d.a)+x(d.b))*.5f,(y(d.a)+y(d.b))*.5f-dp(38f),if(d.valid)LIME else PALE,true)
        }
        val live=when{
            active&&freshHands==visibleHands->"$visibleHands "+t("tay · Theo dõi","hand(s) · Tracking")
            active->t("Đang bắt lại tay…","Reacquiring hand…")
            cameraVisible->t("Đưa tay vào khung","Show your hand")
            else->t("Chơi cảm ứng","Touch studio")
        }
        pill(c,live,dp(19f),dp(13f),if(freshHands>0)CYAN else PALE)
        if(cameraVisible&&showMetrics&&measure.isNotEmpty())pill(c,measure,dp(19f),dp(42f),PALE,10f)
        if(showMetrics&&gestureHits>0)pill(c,t("Gảy: ","Hits: ")+gestureHits+t(" · Âm lỗi: "," · Audio errors: ")+audioMisses,dp(19f),dp(68f),if(audioMisses>0)PINK else PALE,10f)
        val bottom=(height-dp(37f)).coerceAtLeast(dp(75f))
        when{
            performanceLock->pill(c,t("Khóa vẽ · biểu diễn","Draw locked · perform"),dp(15f),bottom,CYAN)
            engine.drawing()&&engine.mode()==StringEngine.Mode.STUDIO->pill(c,t("Ngắn = cao · dài = trầm","Short = high · long = low"),dp(15f),bottom,PINK)
            cameraVisible&&engine.waitingForRelease()->pill(c,t("Mở cả hai tay để tạo dây mới","Open both hands to draw again"),dp(15f),bottom,CYAN)
            cameraVisible&&engine.heldEndpoints()==1->pill(c,t("Đã giữ 1 đầu · chụm tay còn lại","1 end held · pinch the other hand"),dp(15f),bottom,CYAN)
            !engine.playEnabled()&&engine.mode()!=StringEngine.Mode.DRAW->pill(c,t("Đang chuẩn bị âm thanh…","Preparing sound…"),dp(15f),bottom,PALE)
            targetNote>=0->pill(c,t("Gảy dây màu vàng","Pluck the golden string"),dp(15f),bottom,LIME)
            else->pill(c,if(cameraVisible)t("Chụm cả hai tay · kéo hai đầu","Pinch both hands · pull both ends") else t("Hai ngón giữ hai đầu · thả để chốt","Two fingers hold ends · lift to finish"),dp(15f),bottom,LIME)
        }
        if(jamState.isNotEmpty()){
            pill(c,jamState,dp(15f),height-dp(75f),PINK)
            for(i in 0..3)circle(c,dp(22f+i*17),height-dp(84f),if(i+1==jamBeat)4f else 2.6f,if(i+1==jamBeat)LIME else PALE)
        }
        if(!active&&strings.isEmpty()&&drafts.isEmpty())pill(c,if(cameraVisible)guide else t("Tạo nhạc cụ của bạn","Create your instrument"),dp(15f),height*.50f,WHITE,13f)
        // New results cause their own redraw; otherwise wake only for string vibration or visibility expiry.
        if(animation)postDelayed(renderWake,16L) else if(cameraVisible){val wake=visuals.nextWakeup(now);if(wake>=0)postDelayed(renderWake,wake)}
    }
    override fun onTouchEvent(e:MotionEvent):Boolean{
        if(width<=0||height<=0)return false
        val a=e.actionMasked;if(engine.mode()==StringEngine.Mode.STUDIO)return studioTouch(e,a)
        if(a==MotionEvent.ACTION_DOWN)activePointer=e.getPointerId(0)
        if(a==MotionEvent.ACTION_POINTER_DOWN)return true
        if(a==MotionEvent.ACTION_CANCEL){cancelInteraction();refresh();return true}
        val idx=e.findPointerIndex(activePointer);if(idx<0)return true
        if(a==MotionEvent.ACTION_POINTER_UP&&e.getPointerId(e.actionIndex)!=activePointer)return true
        val end=a==MotionEvent.ACTION_UP||a==MotionEvent.ACTION_POINTER_UP
        val code=when {a==MotionEvent.ACTION_DOWN->0;a==MotionEvent.ACTION_MOVE->1;end->2;else->3}
        engine.tickTouch(point(e,idx),code,e.eventTime)
        if(end){activePointer=INVALID;performClick()};refresh();return true
    }
    private fun point(e:MotionEvent,i:Int)=StringEngine.Point((e.getX(i)/width).coerceIn(0f,1f),(e.getY(i)/height).coerceIn(0f,1f))
        private fun studioTouch(e:MotionEvent,a:Int):Boolean{
        val now=e.eventTime
        if(a==MotionEvent.ACTION_CANCEL){cancelInteraction();refresh();return true}
        if(a==MotionEvent.ACTION_DOWN){
            blockUntilAllUp=false;drawPointerA=INVALID;drawPointerB=INVALID;activePointer=e.getPointerId(0)
            engine.tickTouch(point(e,0),0,now);refresh();return true
        }
        if(blockUntilAllUp){if(a==MotionEvent.ACTION_UP){blockUntilAllUp=false;activePointer=INVALID};return true}
        if(a==MotionEvent.ACTION_POINTER_DOWN&&drawPointerA==INVALID&&e.pointerCount==2){
            val i=e.findPointerIndex(activePointer);val j=e.actionIndex
            if(i>=0&&i!=j){drawPointerA=activePointer;drawPointerB=e.getPointerId(j);engine.tickStudioTouchEndpoints(point(e,i),point(e,j),0);refresh()}
            return true
        }
        if(drawPointerA!=INVALID){
            val i=e.findPointerIndex(drawPointerA);val j=e.findPointerIndex(drawPointerB)
            if(i<0||j<0){engine.tickStudioTouchDraw(null,3);drawPointerA=INVALID;drawPointerB=INVALID;blockUntilAllUp=true;refresh();return true}
            if(a==MotionEvent.ACTION_MOVE)engine.tickStudioTouchEndpoints(point(e,i),point(e,j),1)
            if(a==MotionEvent.ACTION_POINTER_UP||a==MotionEvent.ACTION_UP){
                val id=e.getPointerId(e.actionIndex)
                if(id==drawPointerA||id==drawPointerB||a==MotionEvent.ACTION_UP){
                    engine.tickStudioTouchEndpoints(point(e,i),point(e,j),2);activePointer=INVALID;drawPointerA=INVALID;drawPointerB=INVALID;blockUntilAllUp=a!=MotionEvent.ACTION_UP
                }
            }
            refresh();return true
        }
        val i=e.findPointerIndex(activePointer);if(i<0)return true
        if(a==MotionEvent.ACTION_MOVE)engine.tickTouch(point(e,i),1,now)
        else if(a==MotionEvent.ACTION_UP){engine.tickTouch(point(e,i),2,now);activePointer=INVALID;performClick()}
        refresh();return true
    }
    override fun onDetachedFromWindow(){removeCallbacks(renderWake);super.onDetachedFromWindow()}
    override fun performClick():Boolean{super.performClick();return true}
}
