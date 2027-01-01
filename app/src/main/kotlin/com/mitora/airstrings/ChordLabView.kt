package com.mitora.airstrings

import android.app.Dialog
import android.content.res.ColorStateList
import android.view.Gravity
import android.view.Window
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import kotlin.math.sqrt

/** Educational touch lab; the caller owns sample playback and capture routing. */
class ChordLabView(private val activity:ComponentActivity,private val data:StudioData,tuning:Tuning?,private val player:PitchPlayer?){
    fun interface PitchPlayer{fun play(midi:Int,velocity:Float):Boolean}
    private val u=LabUi(activity)
    private val tuning=tuning?:Tuning()
    private var root=this.tuning.key
    private var quality=ChordTheory.Quality.MAJOR
    private var inversion=0
    private var lower=this.tuning.octave<0
    private var velocity=.8f
    private var guideMinor=this.tuning.scale in intArrayOf(1,3,5)
    private val noteColors=intArrayOf(LabPalette.cyan,LabPalette.violet,LabPalette.pink,LabPalette.lime)
    private val roots=arrayOfNulls<TextView>(12)
    private val qualities=arrayOfNulls<TextView>(ChordTheory.Quality.values().size)
    private lateinit var title:TextView
    private lateinit var description:TextView
    private lateinit var pads:LinearLayout
    private lateinit var rootSelection:TextView
    private lateinit var feedback:TextView
    private fun t(vi:String,en:String)=data.t(vi,en)
    private fun invName(i:Int)=if(i==0)t("Thế gốc","Root")else t("Đảo ","Inversion ")+i
    private fun notes(r:Int=root,q:ChordTheory.Quality=quality,inv:Int=inversion,low:Boolean=lower)=ChordTheory.voice(r,q,inv,low)
    private fun chordName(r:Int=root,q:ChordTheory.Quality=quality,inv:Int=inversion,low:Boolean=lower):String{
        val chord=ChordTheory.name(r,q)
        return if(inv==0)chord else chord+"/"+Tuning.KEYS[Math.floorMod(notes(r,q,inv,low)[0],12)]
    }
    fun show():Dialog{
        val d=u.dialog();val screen=u.screen()
        u.header(screen,t("Phòng hợp âm","Chord Lab"),t("Nghe và khám phá từng nốt","Listen and explore each note"),{d.dismiss()})
        val c=u.scroller(screen)
        val hero=u.card(14).apply{background=u.shape(LabPalette.tint(LabPalette.violet,.20f),20,LabPalette.tint(LabPalette.violet,.45f))}
        val head=u.row();val words=u.col()
        title=u.text("",34,LabPalette.ink,true);words.addView(title)
        description=u.text("",12,LabPalette.violet,true);words.addView(description)
        head.addView(words,LinearLayout.LayoutParams(0,-2,1f))
        u.fixed(head,u.button(t("Thế bấm ›","Voicing ›"),13,LabPalette.bg,action=::showVoicing),104,48,4)
        hero.addView(head)
        pads=u.row();u.add(hero,pads,9)
        feedback=u.text(t("Chạm từng nốt để nghe âm thanh","Tap each note to hear it"),11,LabPalette.muted).apply{minLines=1;accessibilityLiveRegion=android.view.View.ACCESSIBILITY_LIVE_REGION_POLITE}
        u.add(hero,feedback,7);u.add(c,hero)
        val rootHead=u.row()
        rootHead.addView(u.text(t("Nốt gốc","Root note"),16,LabPalette.ink,true),LinearLayout.LayoutParams(0,-2,1f))
        rootSelection=u.text("",13,LabPalette.cyan,true);rootHead.addView(rootSelection);u.add(c,rootHead,9)
        for(line in 0..1){
            val r=u.row()
            for(column in 0..5){
                val i=line*6+column
                val b=u.button(Tuning.KEYS[i],14,action={root=i;update()}).apply{contentDescription=t("Nốt gốc ","Root note ")+Tuning.KEYS[i]}
                roots[i]=b;u.weight(r,b,if(column==0)0 else 4,48)
            }
            u.add(c,r,4)
        }
        u.add(c,u.text(t("Loại hợp âm","Chord quality"),16,LabPalette.ink,true),9)
        val all=ChordTheory.Quality.values()
        for(start in all.indices step 3){
            val r=u.row()
            for(column in 0..2){
                val i=start+column;if(i>=all.size)continue
                val q=all[i];qualities[i]=u.button(q.label(data.english()),12,action={quality=q;inversion=0;update()})
                u.weight(r,qualities[i]!!,if(column==0)0 else 5,48)
            }
            u.add(c,r,4)
        }
        val footer=u.row().apply{setBackgroundColor(LabPalette.dark);setPadding(u.dp(16),u.dp(9),u.dp(16),u.dp(9))}
        val play=u.button(t("▶ Nghe hợp âm","▶ Play chord"),15,LabPalette.lime,LabPalette.bg,action={audition(notes(),velocity,feedback)})
        footer.addView(play,LinearLayout.LayoutParams(0,u.dp(56),1f))
        u.fixed(footer,u.button(t("Hòa âm ›","Harmony ›"),13,action=::showGuide),100,56,8)
        u.add(screen,footer)
        u.showFull(d,screen);update();return d
    }
    private fun update(){
        title.text=chordName();description.text=quality.label(data.english())+" · "+invName(inversion)
        rootSelection.text=Tuning.KEYS[root]
        for(i in roots.indices)roots[i]?.let{select(it,i==root,LabPalette.cyan)}
        for(i in qualities.indices)qualities[i]?.let{select(it,i==quality.ordinal,LabPalette.violet)}
        notePads(pads,notes(),root,velocity,feedback)
        feedback.text=t("Chạm từng nốt để nghe âm thanh","Tap each note to hear it");feedback.setTextColor(LabPalette.muted)
    }
    private fun select(b:TextView,selected:Boolean,accent:Int){
        b.isSelected=selected;u.style(b,if(selected)accent else LabPalette.panel,if(selected)LabPalette.bg else LabPalette.ink,if(selected)0 else LabPalette.line,12)
    }
    private fun notePads(row:LinearLayout,notes:IntArray,r:Int,strength:Float,out:TextView?){
        row.removeAllViews()
        for(i in notes.indices){
            val midi=notes[i];val interval=ChordTheory.interval(r,midi);val accent=noteColors[i%noteColors.size]
            val col=u.col().apply{
                gravity=Gravity.CENTER;isFocusable=true;isClickable=true
                background=u.shape(LabPalette.tint(accent,.22f),13,LabPalette.tint(accent,.64f))
                setPadding(u.dp(3),u.dp(4),u.dp(3),u.dp(4));contentDescription=t("Nghe nốt ","Play note ")+Tuning.label(midi)
                val bar=android.view.View(activity).apply{background=u.shape(accent,2)}
                addView(bar,LinearLayout.LayoutParams(-1,u.dp(4)).apply{leftMargin=u.dp(5);rightMargin=u.dp(5)})
                addView(u.text(Tuning.label(midi),19,LabPalette.ink,true).apply{gravity=Gravity.CENTER},LinearLayout.LayoutParams(-1,0,1f))
                addView(u.text(if(interval=="R")t("Gốc","Root") else interval,11,accent,true).apply{gravity=Gravity.CENTER})
                setOnClickListener{val ok=send(midi,strength);report(out,if(ok)t("Đã phát ","Played ")+Tuning.label(midi)else unavailable(),ok)}
            }
            u.weight(row,col,if(i==0)0 else 6,72)
        }
    }
    private fun showVoicing(){
        if(activity.isFinishing||activity.isDestroyed)return
        val d=Dialog(activity).apply{requestWindowFeature(Window.FEATURE_NO_TITLE)}
        val panel=u.col().apply{background=u.shape(LabPalette.panel,24)}
        val outer=android.widget.ScrollView(activity).apply{isFillViewport=false;isVerticalScrollBarEnabled=false}
        panel.addView(outer)
        val c=u.col().apply{setPadding(u.dp(20),u.dp(16),u.dp(20),u.dp(20))}
        outer.addView(c,android.widget.FrameLayout.LayoutParams(-1,-2))
        var inv=inversion;var low=lower;var strength=velocity
        u.add(c,u.text(t("Thế hợp âm","Chord voicing"),21,LabPalette.ink,true))
        val sub=u.text("",13,LabPalette.muted);u.add(c,sub,4)
        u.add(c,u.text(t("Thế bấm","Inversion"),14,LabPalette.ink,true),10)
        val invRow=u.row();val invButtons=ArrayList<TextView>()
        val register=u.row();val registerButtons=ArrayList<TextView>()
        val voice=u.row();val level=u.text("",14,LabPalette.cyan,true)
        val message=u.text("",11,LabPalette.muted)
        fun refresh(){
            sub.text=chordName(root,quality,inv,low)+" · "+quality.label(data.english())
            invButtons.forEachIndexed{i,b->select(b,i==inv,LabPalette.violet)}
            registerButtons.forEachIndexed{i,b->select(b,(i==0)==low,LabPalette.cyan)}
            level.text="${(strength*100).toInt()}%"
            notePads(voice,notes(root,quality,inv,low),root,strength,message)
        }
        for(i in 0 until quality.size()){
            val b=u.button(invName(i),12,action={inv=i;refresh()});invButtons.add(b);u.weight(invRow,b,if(i==0)0 else 4,48)
        }
        u.add(c,invRow,4)
        u.add(c,u.text(t("Quãng","Register"),14,LabPalette.ink,true),10)
        for(i in 0..1){val b=u.button(if(i==0)t("Quãng thấp","Low")else t("Quãng cao","High"),14,action={low=i==0;refresh()});registerButtons.add(b);u.weight(register,b,if(i==0)0 else 7,48)}
        u.add(c,register,4)
        val dynamics=u.row();dynamics.addView(u.text(t("Lực đánh","Velocity"),14,LabPalette.ink,true),LinearLayout.LayoutParams(0,-2,1f));dynamics.addView(level);u.add(c,dynamics,10)
        val bar=SeekBar(activity).apply{
            max=75;progress=(strength*100).toInt()-25;minimumHeight=u.dp(48);progressTintList=ColorStateList.valueOf(LabPalette.cyan);thumbTintList=ColorStateList.valueOf(LabPalette.cyan)
            contentDescription=t("Lực đánh hợp âm","Chord velocity")
            setOnSeekBarChangeListener(object:SeekBar.OnSeekBarChangeListener{
                override fun onProgressChanged(b:SeekBar,p:Int,fromUser:Boolean){if(fromUser){strength=(p+25)/100f;refresh()}}
                override fun onStartTrackingTouch(b:SeekBar){}
                override fun onStopTrackingTouch(b:SeekBar){}
            })
        }
        u.add(c,bar,0);u.add(c,voice,4);u.add(c,message,4)
        val actions=u.row()
        u.weight(actions,u.button(t("Nghe thử","Preview"),14,action={audition(notes(root,quality,inv,low),strength,message)}),0,56)
        u.weight(actions,u.button(t("Xong","Done"),15,LabPalette.lime,LabPalette.bg,action={inversion=inv;lower=low;velocity=strength;update();d.dismiss()}),8,56)
        u.add(c,actions,10);refresh();u.bottomDialog(d,panel)
    }
    private fun showGuide(){
        if(activity.isFinishing||activity.isDestroyed)return
        val d=u.dialog();val screen=u.screen()
        u.header(screen,t("Hòa âm theo giọng","Key harmony"),t("Bảy hợp âm trong cùng một giọng","Seven chords in one key"),{d.dismiss()})
        val c=u.scroller(screen)
        var minor=guideMinor;var selected=0
        var chords=ChordTheory.diatonic(tuning.key,minor)
        val hero=u.card(14).apply{background=u.shape(LabPalette.tint(LabPalette.cyan,.15f),20,LabPalette.tint(LabPalette.cyan,.38f))}
        val title=u.text("",28,LabPalette.ink,true);u.add(hero,title)
        u.add(hero,u.text(t("Chọn hệ hòa âm","Choose a harmony mode"),12,LabPalette.muted),2)
        val toggles=u.row()
        lateinit var majorBtn:TextView;lateinit var minorBtn:TextView
        val rows=u.col()
        val listen=u.button("",14,action={val chord=chords[selected];audition(notes(chord.key,chord.quality,0,lower),velocity,null)})
        val choose=u.button("",14,LabPalette.lime,LabPalette.bg,action={val chord=chords[selected];root=chord.key;quality=chord.quality;inversion=0;guideMinor=minor;update();d.dismiss()})
        val section=u.text("",14,LabPalette.ink,true)
        fun render(){
            title.text=t("Giọng ","Key ")+Tuning.KEYS[tuning.key]
            select(majorBtn,!minor,LabPalette.cyan);select(minorBtn,minor,LabPalette.cyan)
            section.text=t("Hợp âm trong giọng ","Chords in ")+Tuning.KEYS[tuning.key]+" "+if(minor)t("thứ","minor")else t("trưởng","major")
            rows.removeAllViews()
            for(i in chords.indices){
                val chord=chords[i];val active=i==selected
                val row=u.row().apply{
                    setPadding(u.dp(8),u.dp(4),u.dp(8),u.dp(4))
                    background=u.shape(if(active)LabPalette.tint(LabPalette.cyan,.16f)else LabPalette.panel,13,if(active)LabPalette.cyan else LabPalette.line)
                    isClickable=true;isFocusable=true;setOnClickListener{selected=i;render()};contentDescription=t("Chọn hợp âm ","Select chord ")+ChordTheory.name(chord.key,chord.quality)
                }
                val degree=u.text(chord.degree,15,if(active)LabPalette.bg else LabPalette.violet,true).apply{gravity=Gravity.CENTER;background=u.shape(if(active)LabPalette.cyan else LabPalette.tint(LabPalette.violet,.2f),10)}
                u.fixed(row,degree,44,44)
                val name=u.text(ChordTheory.name(chord.key,chord.quality),15,LabPalette.ink,true).apply{setPadding(u.dp(12),0,0,0)}
                row.addView(name,LinearLayout.LayoutParams(0,-2,1f))
                val n=notes(chord.key,chord.quality,0,lower).joinToString(" · "){Tuning.KEYS[Math.floorMod(it,12)]}
                row.addView(u.text(n,12,if(active)LabPalette.cyan else LabPalette.muted))
                val icon=u.text(if(active)"✓" else "›",18,if(active)LabPalette.cyan else LabPalette.muted,true).apply{gravity=Gravity.CENTER}
                u.fixed(row,icon,26,40,6)
                u.add(rows,row,4,54)
            }
            val name=ChordTheory.name(chords[selected].key,chords[selected].quality)
            listen.text=t("Nghe ","Play ")+name;choose.text=t("Chọn ","Choose ")+name
        }
        majorBtn=u.button(t("Trưởng","Major"),14,action={minor=false;selected=0;chords=ChordTheory.diatonic(tuning.key,minor);render()})
        minorBtn=u.button(t("Thứ tự nhiên","Natural minor"),14,action={minor=true;selected=0;chords=ChordTheory.diatonic(tuning.key,minor);render()})
        u.weight(toggles,majorBtn);u.weight(toggles,minorBtn,6);u.add(hero,toggles,9)
        u.add(c,hero);u.add(c,section,12);u.add(c,rows,5)
        val footer=u.row().apply{setBackgroundColor(LabPalette.dark);setPadding(u.dp(16),u.dp(10),u.dp(16),u.dp(10))}
        u.weight(footer,listen,0,56);u.weight(footer,choose,8,56);u.add(screen,footer)
        render();u.showFull(d,screen)
    }
    private fun unavailable()=t("Âm thanh chưa sẵn sàng. Hãy thử lại.","Sound is not ready. Please retry.")
    private fun send(midi:Int,strength:Float):Boolean{
        if(activity.isFinishing||activity.isDestroyed)return false
        return try{player?.play(midi,strength)==true}catch(_:RuntimeException){false}
    }
    private fun report(out:TextView?,message:String,ok:Boolean){
        if(out!=null){out.text=message;out.setTextColor(if(ok)LabPalette.cyan else LabPalette.pink)}
        else Toast.makeText(activity,message,Toast.LENGTH_SHORT).show()
    }
    private fun audition(notes:IntArray,strength:Float,out:TextView?){
        val velocity=strength/sqrt(notes.size.toFloat())
        val count=notes.count{send(it,velocity)}
        report(out,when{count==notes.size->t("Đã phát ","Played ")+count+t(" nốt hợp âm."," chord tones.");count>0->t("Chỉ phát ","Only played ")+"$count/${notes.size}"+t(" nốt."," tones.");else->unavailable()},count==notes.size)
    }
}
