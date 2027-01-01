package com.mitora.airstrings

import android.app.Activity
import android.app.Application
import android.app.Dialog
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.Window
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.util.ArrayDeque
import kotlin.math.max
import kotlin.math.roundToInt

internal object LabPalette {
    val bg=0xff11112b.toInt();val panel=0xff22234a.toInt();val dark=0xff090a1e.toInt()
    val lime=0xffcbf75b.toInt();val violet=0xffad94ff.toInt();val pink=0xffff72b5.toInt()
    val cyan=0xff65edf5.toInt();val ink=0xfff8faff.toInt();val muted=0xffc0c9e8.toInt();val line=0xff383b69.toInt()
    fun tint(accent:Int,amount:Float):Int{
        val base=bg
        fun mix(shift:Int)=(((base ushr shift) and 255)*(1-amount)+((accent ushr shift) and 255)*amount).roundToInt().coerceIn(0,255)
        return 0xff000000.toInt() or (mix(16) shl 16) or (mix(8) shl 8) or mix(0)
    }
}
internal class LabUi(val a:ComponentActivity){
    fun dp(n:Number)=(n.toFloat()*a.resources.displayMetrics.density).roundToInt()
    fun col()=LinearLayout(a).apply{orientation=LinearLayout.VERTICAL}
    fun row()=LinearLayout(a).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL}
    fun shape(color:Int,r:Int=14,stroke:Int=0)=GradientDrawable().apply{setColor(color);cornerRadius=dp(r).toFloat();if(stroke!=0)setStroke(dp(1),stroke)}
    fun text(s:String,n:Int=14,c:Int=LabPalette.ink,bold:Boolean=false)=TextView(a).apply{
        text=s;textSize=n.toFloat();setTextColor(c);setIncludeFontPadding(true)
        typeface=Typeface.create(if(bold)"sans-serif-medium" else "sans-serif",Typeface.NORMAL)
    }
    fun style(v:TextView,fill:Int,ink:Int,stroke:Int=0,r:Int=14){v.background=RippleDrawable(ColorStateList.valueOf(0x26000000),shape(fill,r,stroke),null);v.setTextColor(ink)}
    fun button(s:String,n:Int=14,fill:Int=LabPalette.panel,ink:Int=LabPalette.ink,action:()->Unit)=text(s,n,ink,true).apply{
        gravity=Gravity.CENTER;minHeight=dp(48);setPadding(dp(4),dp(4),dp(4),dp(4));isFocusable=true;isClickable=true
        style(this,fill,ink,if(fill==LabPalette.panel||fill==LabPalette.bg)LabPalette.line else 0);setOnClickListener{action()}
    }
    fun add(parent:LinearLayout,child:View,top:Int=0,height:Int=-2){
        parent.addView(child,LinearLayout.LayoutParams(-1,if(height<0)height else dp(height)).apply{topMargin=dp(top)})
    }
    fun weight(parent:LinearLayout,child:View,left:Int=0,height:Int=-2){
        parent.addView(child,LinearLayout.LayoutParams(0,if(height<0)height else dp(height),1f).apply{leftMargin=dp(left)})
    }
    fun fixed(parent:LinearLayout,child:View,w:Int,h:Int,left:Int=0){parent.addView(child,LinearLayout.LayoutParams(dp(w),dp(h)).apply{leftMargin=dp(left)})}
    fun card(pad:Int=14)=col().apply{setPadding(dp(pad),dp(pad),dp(pad),dp(pad));background=shape(LabPalette.panel,20,LabPalette.line)}
    fun header(parent:LinearLayout,title:String,subtitle:String,back:()->Unit,right:View?=null){
        val h=row().apply{setPadding(dp(16),dp(9),dp(16),dp(9))}
        val b=button("‹",26,action=back).apply{contentDescription="Back"}
        fixed(h,b,48,48)
        val words=col().apply{setPadding(dp(12),0,dp(6),0);addView(text(title,24,LabPalette.ink,true));addView(text(subtitle,12,LabPalette.muted))}
        h.addView(words,LinearLayout.LayoutParams(0,-2,1f))
        if(right!=null)h.addView(right)
        add(parent,h)
    }
    fun screen()=col().apply{
        setBackgroundColor(LabPalette.bg)
        setOnApplyWindowInsetsListener { v,i ->
            if(Build.VERSION.SDK_INT>=30){val b=i.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout());v.setPadding(b.left,b.top,b.right,b.bottom)}
            else @Suppress("DEPRECATION") v.setPadding(0,i.systemWindowInsetTop,0,i.systemWindowInsetBottom)
            i
        }
    }
    fun scroller(parent:LinearLayout,padding:Int=16):LinearLayout{
        val scroll=ScrollView(a).apply{isFillViewport=false;isVerticalScrollBarEnabled=false;clipToPadding=false}
        val content=col().apply{setPadding(dp(padding),dp(6),dp(padding),dp(12))}
        scroll.addView(content,android.widget.FrameLayout.LayoutParams(-1,-2));parent.addView(scroll,LinearLayout.LayoutParams(-1,0,1f));return content
    }
    fun dialog()=Dialog(a,android.R.style.Theme_Material_NoActionBar).apply{requestWindowFeature(Window.FEATURE_NO_TITLE);setCanceledOnTouchOutside(false)}
    @Suppress("DEPRECATION")
    fun showFull(dialog:Dialog,root:View){
        dialog.setContentView(root);dialog.show()
        dialog.window?.apply{setBackgroundDrawable(ColorDrawable(LabPalette.bg));setLayout(WindowManager.LayoutParams.MATCH_PARENT,WindowManager.LayoutParams.MATCH_PARENT);statusBarColor=LabPalette.bg;navigationBarColor=LabPalette.bg;setVolumeControlStream(AudioManager.STREAM_MUSIC)}
        root.requestApplyInsets()
    }
    fun bottomDialog(dialog:Dialog,root:View){
        dialog.setContentView(root);dialog.show()
        dialog.window?.apply{setBackgroundDrawable(ColorDrawable(android.graphics.Color.TRANSPARENT));setLayout(WindowManager.LayoutParams.MATCH_PARENT,WindowManager.LayoutParams.WRAP_CONTENT);setGravity(Gravity.BOTTOM)}
    }
}

/** Four-lane, sixteen-step user-programmed rhythm tool. No stock rhythm, mic, or Internet. */
class BeatLabView(private val activity:ComponentActivity,private val data:StudioData){
    private val u=LabUi(activity)
    private val grid=BeatGrid()
    private val clock=BeatGrid.Clock()
    private val handler=Handler(Looper.getMainLooper())
    private val colors=intArrayOf(LabPalette.violet,LabPalette.pink,LabPalette.cyan,LabPalette.lime)
    private val levels=floatArrayOf(.75f,.58f,.44f,.52f)
    private val names=arrayOf("Kick","Snare","Hi-hat","Clap")
    private val cells=Array(4){arrayOfNulls<TextView>(4)}
    private val labels=arrayOfNulls<TextView>(4)
    private val previews=arrayOfNulls<TextView>(4)
    private val steps=arrayOfNulls<TextView>(4)
    private val groups=arrayOfNulls<TextView>(4)
    private val sounds=IntArray(4);private val loaded=BooleanArray(4);private val streams=IntArray(32)
    private val taps=ArrayDeque<Long>()
    private var dialog:Dialog?=null
    private var pool:SoundPool?=null
    @Volatile private var closed=false
    @Volatile private var temp:File?=null
    private var cursor=0;private var page=0;private var playhead=-1;private var loadedCount=0
    private var follow=true;private var ready=false;private var failed=false;private var loading=false
    private var lastTap=0L
    private lateinit var tempo:TextView
    private lateinit var seek:SeekBar
    private lateinit var play:TextView
    private lateinit var status:TextView
    private lateinit var summary:TextView
    private lateinit var followBtn:TextView
    private val ticker=Runnable{tick()}
    private val timeout=Runnable{if(loading&&!closed)audioError()}
    private fun t(vi:String,en:String)=data.t(vi,en)
    private fun save(){data.prefs().edit().putString("beat_lab_pattern_v1",grid.encode()).apply()}
    fun show(){
        if(activity.isFinishing||activity.isDestroyed||dialog!=null)return
        try{grid.restore(data.prefs().getString("beat_lab_pattern_v1",""))}catch(_:ClassCastException){}
        val d=u.dialog();dialog=d
        d.setOnDismissListener{close()}
        activity.application.registerActivityLifecycleCallbacks(lifecycle)
        u.showFull(d,build())
        render();prepareAudio()
    }
    private fun build():View{
        val root=u.screen()
        val saved=u.text(t("● Đã lưu","● Saved"),11,LabPalette.cyan,true).apply{
            gravity=Gravity.CENTER;setPadding(u.dp(9),u.dp(6),u.dp(9),u.dp(6));background=u.shape(LabPalette.tint(LabPalette.cyan,.12f),14,LabPalette.tint(LabPalette.cyan,.42f))
        }
        u.header(root,"Beat Lab",t("Bộ tạo nhịp 16 bước","16-step rhythm studio"),{dialog?.dismiss()},saved)
        val c=u.scroller(root)
        val transport=u.card()
        val tempoRow=u.row()
        val title=u.col()
        title.addView(u.text(t("Nhịp độ","Tempo"),12,LabPalette.muted,true))
        tempo=u.text("${grid.bpm()} BPM",29,LabPalette.ink,true);title.addView(tempo)
        tempoRow.addView(title,LinearLayout.LayoutParams(0,-2,1f))
        u.fixed(tempoRow,u.button("−",20,LabPalette.bg,action={setTempo(grid.bpm()-1,true)}).apply{contentDescription=t("Giảm BPM","Lower tempo")},48,48)
        u.fixed(tempoRow,u.button("+",20,LabPalette.bg,action={setTempo(grid.bpm()+1,true)}).apply{contentDescription=t("Tăng BPM","Raise tempo")},48,48,5)
        u.fixed(tempoRow,u.button(t("Gõ\nnhịp","Tap\ntempo"),11,LabPalette.tint(LabPalette.violet,.18f),LabPalette.violet,::tapTempo),48,48,5)
        transport.addView(tempoRow)
        seek=SeekBar(activity).apply{
            max=BeatGrid.MAX_BPM-BeatGrid.MIN_BPM;progress=grid.bpm()-BeatGrid.MIN_BPM;minimumHeight=u.dp(48)
            progressTintList=ColorStateList.valueOf(LabPalette.cyan);thumbTintList=ColorStateList.valueOf(LabPalette.cyan);contentDescription=t("Nhịp độ BPM","Tempo BPM")
            setOnSeekBarChangeListener(object:SeekBar.OnSeekBarChangeListener{
                override fun onProgressChanged(bar:SeekBar,p:Int,fromUser:Boolean){if(fromUser)setTempo(p+BeatGrid.MIN_BPM,false)}
                override fun onStartTrackingTouch(bar:SeekBar){}
                override fun onStopTrackingTouch(bar:SeekBar){save()}
            })
        };u.add(transport,seek,0)
        val bounds=u.row();bounds.addView(u.text("50",11,LabPalette.muted),LinearLayout.LayoutParams(0,-2,1f));bounds.addView(u.text("180",11,LabPalette.muted));transport.addView(bounds)
        u.add(c,transport)
        val board=u.card(10);val titleRow=u.row();val info=u.col()
        info.addView(u.text(t("Bảng nhịp","Beat grid"),18,LabPalette.ink,true));summary=u.text("",11,LabPalette.muted);info.addView(summary)
        titleRow.addView(info,LinearLayout.LayoutParams(0,-2,1f))
        followBtn=u.button("",12,LabPalette.bg,action={follow=!follow;if(follow&&playhead>=0)page=playhead/4;render()})
        titleRow.addView(followBtn);board.addView(titleRow)
        val beatRow=u.row()
        for(g in 0..3){groups[g]=u.button("",11,LabPalette.bg,action={page=g;follow=false;render()});u.weight(beatRow,groups[g]!!,if(g==0)0 else 5,48)}
        u.add(board,beatRow,8)
        val scroll=HorizontalScrollView(activity).apply{isHorizontalScrollBarEnabled=false;isFillViewport=true}
        val content=u.col()
        val numberRow=u.row();u.fixed(numberRow,u.text("",11),100,24)
        for(s in 0..3){steps[s]=u.text("",11,LabPalette.muted,true).apply{gravity=Gravity.CENTER};u.fixed(numberRow,steps[s]!!,48,24,4)}
        content.addView(numberRow)
        for(lane in 0..3){
            val row=u.row()
            labels[lane]=u.button("",10,LabPalette.bg,colors[lane],action={grid.toggleMute(lane);save();render()})
            u.fixed(row,labels[lane]!!,50,48)
            previews[lane]=u.button("▶",17,LabPalette.bg,colors[lane],action={if(ready)trigger(lane)else Toast.makeText(activity,t("Âm thanh chưa sẵn sàng","Audio not ready"),Toast.LENGTH_SHORT).show()}).apply{contentDescription=t("Nghe thử ","Preview ")+names[lane]}
            u.fixed(row,previews[lane]!!,48,48,2)
            for(step in 0..3){
                cells[lane][step]=u.button("",18,LabPalette.bg,action={grid.toggle(lane,page*4+step);save();render()})
                u.fixed(row,cells[lane][step]!!,48,48,4)
            }
            u.add(content,row,4)
        }
        scroll.addView(content,android.widget.FrameLayout.LayoutParams(-2,-2));u.add(board,scroll,1)
        u.add(board,u.text(t("Chạm ô để bật/tắt · Chạm tên âm để tắt tiếng","Tap a cell to toggle · tap a lane to mute"),11,LabPalette.muted),7)
        u.add(c,board,10)
        val edit=u.row()
        u.weight(edit,u.button(t("Xóa nhịp","Clear beat"),action={confirmReset(false)}),0)
        u.weight(edit,u.button(t("Đặt lại","Reset"),action={confirmReset(true)}),8)
        u.add(c,edit,10)
        status=u.text("",12,LabPalette.muted).apply{minHeight=u.dp(26);setOnClickListener{if(failed)prepareAudio()}}
        u.add(c,status,5)
        val footer=u.row().apply{setBackgroundColor(LabPalette.dark);setPadding(u.dp(16),u.dp(9),u.dp(16),u.dp(9))}
        play=u.button("",16,LabPalette.lime,LabPalette.bg,::togglePlayback)
        footer.addView(play,LinearLayout.LayoutParams(0,u.dp(56),1f))
        u.fixed(footer,u.button(t("↶\nVề đầu","↶\nRestart"),12,action=::rewind),82,56,8)
        u.add(root,footer)
        return root
    }
    private fun render(){
        tempo.text="${grid.bpm()} BPM";if(seek.progress!=grid.bpm()-BeatGrid.MIN_BPM)seek.progress=grid.bpm()-BeatGrid.MIN_BPM
        summary.text="${grid.count()} "+t("ô bật · 4 âm trống","active · 4 sounds")
        followBtn.text=if(follow)t("Theo dõi ✓","Follow ✓") else t("Theo dõi","Follow")
        u.style(followBtn,if(follow)LabPalette.tint(LabPalette.lime,.13f) else LabPalette.bg,if(follow)LabPalette.lime else LabPalette.muted,LabPalette.line)
        for(g in 0..3){
            val marker=(0..3).joinToString(" "){step->if((0..3).any{grid.active(it,g*4+step)})"●" else "·"}
            val b=groups[g]!!;val isPage=g==page
            b.text=t("PHÁCH","BEAT")+" ${g+1}\n"+marker;b.contentDescription=t("Phách ","Beat ")+(g+1)
            u.style(b,if(isPage)LabPalette.tint(LabPalette.cyan,.22f) else LabPalette.bg,if(isPage)LabPalette.cyan else LabPalette.muted,if(isPage)LabPalette.cyan else LabPalette.line)
        }
        for(step in 0..3)renderStep(step)
        for(lane in 0..3){
            val mute=grid.muted(lane);val accent=if(mute)LabPalette.muted else colors[lane]
            labels[lane]!!.apply{text=names[lane]+if(mute)"\n×" else "\n♪";contentDescription=names[lane]+if(mute)t(", đã tắt tiếng, chạm để bật",", muted, tap to unmute")else t(", chạm để tắt tiếng",", tap to mute");u.style(this,LabPalette.tint(accent,.15f),accent,LabPalette.tint(accent,.36f),11)}
            previews[lane]!!.setTextColor(colors[lane])
        }
        play.text=if(clock.running())t("Ⅱ Tạm dừng","Ⅱ Pause")else t("▶ Phát nhịp","▶ Play beat")
        play.isEnabled=ready;play.alpha=if(ready)1f else .5f
        status.text=when{failed->t("Không tải được âm thanh · chạm để thử lại","Sound unavailable · tap to retry");!ready->t("Đang chuẩn bị âm thanh…","Preparing sounds…");clock.running()->t("Đang phát · chỉnh nhịp trực tiếp","Playing · edit live");else->t("Đã sẵn sàng · tự lưu trên máy","Ready · autosaved on device")}
        status.setTextColor(if(failed)LabPalette.pink else if(ready)LabPalette.cyan else LabPalette.muted)
        status.isClickable=failed
    }
    private fun renderStep(step:Int){
        if(step !in 0..3)return
            val absolute=page*4+step;val current=absolute==playhead
            steps[step]!!.apply{text=(absolute+1).toString().padStart(2,'0');setTextColor(if(current)LabPalette.cyan else LabPalette.muted)}
            for(lane in 0..3){
                val on=grid.active(lane,absolute);val mute=grid.muted(lane);val accent=colors[lane]
                val fill=if(on){if(mute)LabPalette.line else accent}else LabPalette.bg
                val caption=if(on)"●" else if(current)"·" else ""
                val b=cells[lane][step]!!
                b.text=caption;b.isSelected=on
                u.style(b,fill,if(on&&!mute)LabPalette.bg else LabPalette.muted,if(current)LabPalette.ink else if(on)0 else LabPalette.line,10)
                b.contentDescription=names[lane]+", "+t("bước ","step ")+(absolute+1)+", "+(if(on)t("bật","on") else t("tắt","off"))+(if(mute)t(", im tiếng",", muted")else "")
            }
    }
    private fun setTempo(value:Int,persist:Boolean){
        val next=BeatGrid.clampTempo(value)
        if(next!=grid.bpm()){
            grid.tempo(next);clock.tempo(SystemClock.uptimeMillis(),next);tempo.text="$next BPM";if(seek.progress!=next-BeatGrid.MIN_BPM)seek.progress=next-BeatGrid.MIN_BPM
            if(clock.running()){handler.removeCallbacks(ticker);handler.postAtTime(ticker,max(SystemClock.uptimeMillis()+1,clock.nextDeadline()))}
        }
        if(persist)save()
    }
    private fun tapTempo(){
        val now=SystemClock.uptimeMillis();val gap=now-lastTap;lastTap=now
        if(gap !in 300L..1500L){taps.clear();if(ready)status.text=t("Gõ thêm để đặt BPM","Tap again to set BPM");return}
        taps.addLast(gap);while(taps.size>4)taps.removeFirst();setTempo((60000.0*taps.size/taps.sum()).roundToInt(),true)
    }
    private fun togglePlayback(){if(clock.running())pause()else if(ready){clock.play(SystemClock.uptimeMillis(),grid.bpm());render();tick()}}
    private fun pause(){clock.pause();handler.removeCallbacks(ticker);stopStreams();playhead=-1;if(::play.isInitialized)render()}
    private fun rewind(){val running=clock.running();pause();clock.restart();if(follow)page=0;render();if(running&&ready){clock.play(SystemClock.uptimeMillis(),grid.bpm());tick()}}
    private fun tick(){
        if(closed||!clock.running()||!ready)return
        val now=SystemClock.uptimeMillis()
        clock.tick(now)?.let{frame->
            val previous=playhead;val oldPage=page
            playhead=frame.step
            if(frame.audible)for(lane in 0..3)if(grid.audible(lane,playhead))trigger(lane)
            if(follow)page=playhead/4
            if(page!=oldPage)render()else{
                if(previous>=0&&previous/4==page)renderStep(previous%4)
                if(playhead/4==page)renderStep(playhead%4)
            }
        }
        handler.postAtTime(ticker,max(now+1,clock.nextDeadline()))
    }
    private fun confirmReset(reset:Boolean){
        if(!reset&&!grid.hasHits())return
        val d=Dialog(activity).apply{requestWindowFeature(Window.FEATURE_NO_TITLE)}
        val c=u.col().apply{setPadding(u.dp(20),u.dp(20),u.dp(20),u.dp(20));background=u.shape(LabPalette.panel,24)}
        u.add(c,u.text(if(reset)t("Đặt lại Beat Lab?","Reset Beat Lab?")else t("Xóa toàn bộ nhịp?","Clear entire beat?"),20,LabPalette.ink,true))
        u.add(c,u.text(if(reset)t("Xóa các ô nhịp, mở tiếng các âm và đưa BPM về 100.","Clear steps, unmute lanes and restore 100 BPM.")else t("Xóa các ô đã bật. Giữ nhịp độ và tùy chọn âm.","Clear active steps. Tempo and mute are kept."),13,LabPalette.muted),8)
        val warning=u.text(t("Không thể hoàn tác thao tác này.","This action cannot be undone."),12,LabPalette.pink,true).apply{setPadding(u.dp(12),u.dp(12),u.dp(12),u.dp(12));background=u.shape(LabPalette.tint(LabPalette.pink,.12f),14,LabPalette.tint(LabPalette.pink,.43f))}
        u.add(c,warning,12)
        val actions=u.row();u.weight(actions,u.button(t("Hủy","Cancel"),action={d.dismiss()}),0,56)
        u.weight(actions,u.button(if(reset)t("Đặt lại","Reset")else t("Xóa","Clear"),14,LabPalette.pink,LabPalette.bg,action={pause();clock.restart();if(reset)grid.reset()else grid.clear();page=0;save();render();d.dismiss()}),8,56)
        u.add(c,actions,14);u.bottomDialog(d,c)
    }
    private fun prepareAudio(){
        if(closed||loading)return
        loading=true;ready=false;failed=false;loadedCount=0;loaded.fill(false);sounds.fill(0);render()
        pool?.release();pool=null;cleanTemp()
        Thread({
            var dir:File?=null
            try{val directory=Files.createTempDirectory(activity.cacheDir.toPath(),"beatlab-").toFile();dir=directory;temp=directory
                for(i in 0..3){if(closed)throw IOException("closed");Files.write(File(directory,"hit-$i.wav").toPath(),BeatGrid.hitWav(i))}
                handler.post{if(closed)delete(directory)else loadAudio(directory)}
            }catch(_:Exception){delete(dir);handler.post{if(!closed)audioError()}}
        },"AirStrings-BeatLab-PCM").start()
    }
    private fun loadAudio(directory:File){
        if(closed){delete(directory);return}
        try{
            val p=SoundPool.Builder().setMaxStreams(16).setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()).build()
            pool=p;p.setOnLoadCompleteListener { source,id,result ->
                if(!closed&&source===pool&&!failed){
                    if(result!=0)audioError()else{
                        for(i in 0..3)if(sounds[i]==id&&!loaded[i]){loaded[i]=true;loadedCount++}
                        if(loadedCount==4){handler.removeCallbacks(timeout);loading=false;ready=true;render()}
                    }
                }
            }
            for(i in 0..3){sounds[i]=p.load(File(directory,"hit-$i.wav").absolutePath,1);if(sounds[i]==0){audioError();return}}
            handler.postDelayed(timeout,8000)
        }catch(_:RuntimeException){audioError()}
    }
    private fun audioError(){handler.removeCallbacks(timeout);loading=false;ready=false;failed=true;pause();pool?.release();pool=null;cleanTemp();render()}
    private fun trigger(lane:Int){if(!ready||closed)return;val stream=pool?.play(sounds[lane],levels[lane],levels[lane],1,0,1f)?:0;if(stream!=0){streams[cursor]=stream;cursor=(cursor+1)%streams.size}}
    private fun stopStreams(){val p=pool;for(i in streams.indices){if(streams[i]!=0)p?.stop(streams[i]);streams[i]=0}}
    private fun delete(dir:File?){dir?.listFiles()?.forEach{it.delete()};dir?.delete()}
    private fun cleanTemp(){val f=temp;temp=null;delete(f)}
    private fun close(){if(closed)return;closed=true;clock.pause();handler.removeCallbacks(ticker);handler.removeCallbacks(timeout);save();stopStreams();pool?.release();pool=null;cleanTemp();activity.application.unregisterActivityLifecycleCallbacks(lifecycle)}
    private val lifecycle=object:Application.ActivityLifecycleCallbacks{
        override fun onActivityCreated(a:Activity,b:Bundle?){}
        override fun onActivityStarted(a:Activity){}
        override fun onActivityResumed(a:Activity){}
        override fun onActivityPaused(a:Activity){if(a===activity&&!closed){pause();save()}}
        override fun onActivityStopped(a:Activity){if(a===activity&&!closed)pause()}
        override fun onActivitySaveInstanceState(a:Activity,b:Bundle){}
        override fun onActivityDestroyed(a:Activity){if(a===activity&&!closed){if(dialog?.isShowing==true)dialog?.dismiss()else close()}}
    }
}
