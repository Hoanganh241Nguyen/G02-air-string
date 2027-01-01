package com.mitora.airstrings

import android.app.AlertDialog
import android.app.Dialog
import android.content.ClipData
import android.content.Intent
import android.content.SharedPreferences
import android.content.res.ColorStateList
import android.graphics.*
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Build
import android.os.Bundle
import android.text.Editable
import android.text.InputFilter
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.Window
import android.view.WindowInsets
import android.view.accessibility.AccessibilityNodeInfo
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.*
import androidx.activity.ComponentActivity
import androidx.core.content.FileProvider
import java.io.File
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.math.roundToInt

/** Electric Festival UI; home and library do not activate the camera. */
class HomeActivity:ComponentActivity(){
    companion object {
        private val BG=0xff11112b.toInt();private val SURFACE=0xff22234a.toInt();private val LINE=0xff383b69.toInt()
        private val INK=0xfff8faff.toInt();private val MUTED=0xffc0c9e8.toInt();private val PRIMARY=0xffcbf75b.toInt()
        private val CYAN=0xff65edf5.toInt();private val VIOLET=0xffad94ff.toInt();private val PINK=0xffff72b5.toInt();private val DARK=0xff090a1e.toInt()
    }
    private lateinit var data:StudioData
    private lateinit var prefs:SharedPreferences
    private lateinit var root:LinearLayout
    private lateinit var scroll:ScrollView
    private var page=0
    private var subpage=""
    private var lessonFilter=0
    private var libraryFilter=0
    private var searchText=""
    private var favoritesOnly=false
    private var sortName=false
    private var onboarding=false
    private var onboardingStep=0
    private var resumed=false
    private var destroyed=false
    private var busy=false
    private var player:MediaPlayer?=null
    private var playing=""
    private var videoDialog:Dialog?=null
    private var pendingVideoExport:File?=null
    private val worker=Executors.newSingleThreadExecutor()
    private var playbackGeneration=0L
    private fun t(vi:String,en:String)=data.t(vi,en)
    private fun d(v:Int)=(v*resources.displayMetrics.density).roundToInt()
    private fun wide()=resources.configuration.screenWidthDp>=340&&resources.configuration.fontScale<=1.25f
    override fun onCreate(saved:Bundle?){
        super.onCreate(saved);data=StudioData(this);prefs=getSharedPreferences("airstrings-studio",MODE_PRIVATE)
        window.statusBarColor=BG;window.navigationBarColor=DARK
        if(saved!=null){page=saved.getInt("page").coerceIn(0,4);subpage=saved.getString("subpage","")?:"";lessonFilter=saved.getInt("lessonFilter").coerceIn(0,2);libraryFilter=saved.getInt("libraryFilter").coerceIn(0,2);searchText=saved.getString("search","")?:"";favoritesOnly=saved.getBoolean("favoritesOnly");sortName=saved.getBoolean("sortName");onboardingStep=saved.getInt("onboardingStep").coerceIn(0,2)}
        onboarding=saved?.getBoolean("onboarding",!data.onboarded())?:!data.onboarded();render()
    }
    override fun onSaveInstanceState(out:Bundle){super.onSaveInstanceState(out);out.putInt("page",page);out.putString("subpage",subpage);out.putInt("lessonFilter",lessonFilter);out.putInt("libraryFilter",libraryFilter);out.putString("search",searchText);out.putBoolean("favoritesOnly",favoritesOnly);out.putBoolean("sortName",sortName);out.putBoolean("onboarding",onboarding);out.putInt("onboardingStep",onboardingStep)}
    override fun onResume(){super.onResume();resumed=true;if(!onboarding)refresh()}
    override fun onStop(){resumed=false;videoDialog?.dismiss();stopPlayer();super.onStop()}
    override fun onDestroy(){destroyed=true;videoDialog?.dismiss();worker.shutdownNow();stopPlayer();super.onDestroy()}
    @Deprecated("Back navigation")
    override fun onBackPressed(){
        when{
            onboarding&&onboardingStep>0->{onboardingStep--;render()}
            onboarding&&data.onboarded()->{finishOnboarding();page=3;render()}
            page==3&&subpage.isNotEmpty()->{subpage="";render()}
            page==4->{page=0;render()}
            page!=0->{stopPlayer();page=0;subpage="";render()}
            else->super.onBackPressed()
        }
    }
    private fun shape(color:Int,radius:Int=15,border:Boolean=false)=GradientDrawable().apply{setColor(color);cornerRadius=d(radius).toFloat();if(border)setStroke(d(1),LINE)}
    private fun gradient(a:Int,b:Int,r:Int=22)=GradientDrawable(GradientDrawable.Orientation.TL_BR,intArrayOf(a,b)).apply{cornerRadius=d(r).toFloat()}
    private fun ripple(color:Int,r:Int=15,border:Boolean=false)=RippleDrawable(ColorStateList.valueOf(0x22ffffff),shape(color,r,border),null)
    private fun label(s:String,sp:Int,color:Int=INK,strong:Boolean=false)=TextView(this).apply{
        text=s;textSize=sp.toFloat();setTextColor(color);includeFontPadding=true;if(strong)typeface=Typeface.create("sans-serif-medium",Typeface.NORMAL)
    }
    private fun column()=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL}
    private fun row()=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL}
    private fun add(c:LinearLayout,v:View,top:Int=0){c.addView(v,LinearLayout.LayoutParams(-1,-2).apply{topMargin=d(top)})}
    private fun weight(r:LinearLayout,v:View,left:Int=0){r.addView(v,LinearLayout.LayoutParams(0,-2,1f).apply{leftMargin=d(left)})}
    private fun gap(c:LinearLayout,h:Int){c.addView(View(this),LinearLayout.LayoutParams(1,d(h)))}
    private fun actionable(v:View,run:()->Unit){v.isClickable=true;v.isFocusable=true;v.setOnClickListener{run()};v.accessibilityDelegate=object:View.AccessibilityDelegate(){override fun onInitializeAccessibilityNodeInfo(host:View,info:AccessibilityNodeInfo){super.onInitializeAccessibilityNodeInfo(host,info);info.className="android.widget.Button"}}}
    private fun button(name:String,primary:Boolean=false,run:()->Unit):TextView{
        val v=label(name,14,if(primary)BG else INK,true);v.gravity=Gravity.CENTER;v.setPadding(d(10),d(10),d(10),d(10));v.minimumHeight=d(48)
        v.background=ripple(if(primary)PRIMARY else SURFACE,15,!primary);actionable(v,run);return v
    }
    private fun pair(c:LinearLayout,a:View,b:View,top:Int=0){if(wide()){val r=row();r.gravity=Gravity.TOP;weight(r,a);weight(r,b,8);add(c,r,top)}else{add(c,a,top);add(c,b,8)}}
    private fun card()=column().apply{setPadding(d(15),d(14),d(15),d(15));background=shape(SURFACE,19,true)}
    private fun heading(c:LinearLayout,title:String,sub:String?=null){add(c,label(title,20,INK,true),20);if(!sub.isNullOrBlank())add(c,label(sub,13,MUTED),3)}
    private fun header(c:LinearLayout,title:String,sub:String?=null,back:Boolean=false){
        val r=row()
        if(back){val go=button("‹",false){onBackPressed()};go.textSize=25f;go.contentDescription=t("Quay lại","Back");r.addView(go,LinearLayout.LayoutParams(d(48),-2).apply{rightMargin=d(11)})}
        val copy=column();copy.addView(label(title,27,INK,true));if(!sub.isNullOrBlank())add(copy,label(sub,12,MUTED),0);r.addView(copy,LinearLayout.LayoutParams(0,-2,1f));add(c,r)
    }
    private fun brand(c:LinearLayout,sub:String?=null){
        val r=row();val logo=FestivalIcon(0,BG,true);logo.background=shape(PRIMARY,12);r.addView(logo,LinearLayout.LayoutParams(d(39),d(39)).apply{rightMargin=d(10)})
        val copy=column();copy.addView(label("AirStrings",27,INK,true));if(!sub.isNullOrBlank())add(copy,label(sub,12,MUTED),0);r.addView(copy,LinearLayout.LayoutParams(0,-2,1f))
        val ai=label(t("● AI trên máy","● Local AI"),10,CYAN,true);ai.setPadding(d(9),d(7),d(9),d(7));ai.background=shape(0xff163648.toInt(),15);r.addView(ai);add(c,r)
    }
    private fun refresh(){val old=if(::scroll.isInitialized)scroll.scrollY else 0;render();val next=scroll;next.post{next.scrollTo(0,old)}}
    private fun render(){
        if(destroyed)return
        root=column();root.setBackgroundColor(BG);root.isFocusableInTouchMode=true
        root.setOnApplyWindowInsetsListener{v,i->
            if(Build.VERSION.SDK_INT>=30){val p=i.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout());v.setPadding(p.left,p.top,p.right,p.bottom)}
            else{ @Suppress("DEPRECATION") val top=i.systemWindowInsetTop;@Suppress("DEPRECATION") val bottom=i.systemWindowInsetBottom;v.setPadding(0,top,0,bottom) };i
        }
        scroll=ScrollView(this).apply{isFillViewport=true;clipToPadding=false;isVerticalScrollBarEnabled=false}
        val content=column();content.setPadding(d(20),d(14),d(20),d(20));scroll.addView(content,FrameLayout.LayoutParams(-1,-2));root.addView(scroll,LinearLayout.LayoutParams(-1,0,1f))
        if(onboarding){
            onboard(content);val footer=onboardFooter()
            // Short viewports and large font use one scrollable page, avoiding an inaccessible CTA.
            if(resources.configuration.screenHeightDp<430||resources.configuration.fontScale>1.55f)add(content,footer,16)else root.addView(footer,LinearLayout.LayoutParams(-1,-2))
        }else{
            when(page){0->home(content);1->learn(content);2->collection(content);3->settings(content);4->presets(content)}
            if(page!=3||subpage.isEmpty())root.addView(nav(),LinearLayout.LayoutParams(-1,-2))
        }
        setContentView(root);root.requestFocus();root.requestApplyInsets()
    }
    private fun nav():LinearLayout{
        val r=row();r.setBackgroundColor(DARK);r.setPadding(d(8),d(6),d(8),d(6))
        val tabs=arrayOf(t("Studio","Studio"),t("Luyện tập","Practice"),t("Thư viện","Library"),t("Cài đặt","Settings"))
        for(i in tabs.indices){val active=i==page||(i==0&&page==4);val tile=column();tile.gravity=Gravity.CENTER;tile.setPadding(d(2),d(5),d(2),d(4));tile.minimumHeight=d(54)
            tile.background=ripple(if(active)0xff30383a.toInt() else DARK,15)
            tile.addView(FestivalIcon(i,if(active)PRIMARY else MUTED),LinearLayout.LayoutParams(d(24),d(24)))
            val name=label(tabs[i],10,if(active)PRIMARY else MUTED,true);name.gravity=Gravity.CENTER;add(tile,name,2);tile.isSelected=active;tile.contentDescription=tabs[i]
            actionable(tile){if(page!=i){stopPlayer();subpage="";page=i;render()}};weight(r,tile,if(i==0)0 else 4)
        };return r
    }
    private inner class FestivalIcon(val kind:Int,val color:Int,val logo:Boolean=false):View(this@HomeActivity){
        private val p=Paint(Paint.ANTI_ALIAS_FLAG)
        init{importantForAccessibility=IMPORTANT_FOR_ACCESSIBILITY_NO}
        override fun onDraw(c:Canvas){
            super.onDraw(c);c.save();c.scale(width/24f,height/24f);p.color=color;p.strokeWidth=1.8f;p.style=Paint.Style.STROKE;p.strokeCap=Paint.Cap.ROUND;p.strokeJoin=Paint.Join.ROUND
            when(kind){
                0->if(logo){for(j in 0..3){val x=5f+j*4.5f;c.drawLine(x,5f,x,19f,p)}}else{c.drawLine(3f,10f,12f,3f,p);c.drawLine(12f,3f,21f,10f,p);c.drawLine(6f,9f,6f,20f,p);c.drawLine(18f,9f,18f,20f,p);c.drawLine(6f,20f,18f,20f,p)}
                1->{c.drawCircle(12f,12f,9f,p);c.drawCircle(12f,12f,5.5f,p);p.style=Paint.Style.FILL;c.drawCircle(12f,12f,2f,p)}
                2->{p.style=Paint.Style.FILL;for(j in 0..2)c.drawRoundRect(4f+j*6f,4f,8f+j*6f,20f,1f,1f,p)}
                3->{c.drawCircle(12f,12f,5.7f,p);c.drawCircle(12f,12f,2f,p);for(j in 0..7){val a=j*Math.PI/4;c.drawLine((12+6*kotlin.math.cos(a)).toFloat(),(12+6*kotlin.math.sin(a)).toFloat(),(12+9*kotlin.math.cos(a)).toFloat(),(12+9*kotlin.math.sin(a)).toFloat(),p)}}
                4->{c.drawRoundRect(3f,5f,21f,19f,4f,4f,p);c.drawCircle(12f,12f,4f,p)}
                5->{c.drawLine(4f,12f,10f,18f,p);c.drawLine(10f,18f,20f,6f,p)}
                else->{c.drawCircle(12f,12f,9f,p);c.drawLine(7f,12f,17f,12f,p)}
            };c.restore()
        }
    }
    private inner class BoundedHero(val copy:LinearLayout,val minimum:Int):FrameLayout(this@HomeActivity){
        init{background=shape(SURFACE,22,true);clipToOutline=true;addView(HeroArt(this@HomeActivity,-1),LayoutParams(-1,-1));addView(copy,LayoutParams(0,-2,Gravity.START or Gravity.CENTER_VERTICAL))}
        override fun onMeasure(widthMeasureSpec:Int,heightMeasureSpec:Int){
            val w=MeasureSpec.getSize(widthMeasureSpec);val cw=HeroSizing.copyWidth(w);(copy.layoutParams as LayoutParams).width=cw
            copy.measure(MeasureSpec.makeMeasureSpec(cw,MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(0,MeasureSpec.UNSPECIFIED))
            val desired=HeroSizing.height(d(minimum),copy.measuredHeight);super.onMeasure(widthMeasureSpec,MeasureSpec.makeMeasureSpec(resolveSize(desired,heightMeasureSpec),MeasureSpec.EXACTLY))
        }
    }
    private fun hero(title:String,sub:String,h:Int):View{
        val copy=column();copy.gravity=Gravity.CENTER_VERTICAL;copy.setPadding(d(17),d(13),d(6),d(12));val txt=label(title,if(wide())27 else 25,INK,true);txt.letterSpacing=-.03f;copy.addView(txt);add(copy,label(sub,13,MUTED),7)
        if(wide())return BoundedHero(copy,h)
        return column().apply{background=shape(SURFACE,22,true);clipToOutline=true;addView(copy);addView(HeroArt(this@HomeActivity,-1),LinearLayout.LayoutParams(-1,d(106)))}
    }
    private fun home(c:LinearLayout){
        brand(c);val launchCard=card();launchCard.setPadding(d(0),d(0),d(0),d(11));launchCard.clipToOutline=true
        add(launchCard,hero(t("Không chạm.\nVẫn chơi.","No touch.\nJust play."),t("Vẽ dây đàn bằng tay.","Draw strings with your hands."),146))
        val actions=column();actions.setPadding(d(11),0,d(11),0);pair(actions,button(t("Mở camera","Play with camera"),true){launch(-1,-1,false,null)},button(t("Chơi bằng chạm","Play by touch")){launch(-1,-1,true,null)},0);add(launchCard,actions,2);add(c,launchCard,14)
        heading(c,t("Không gian sáng tạo","Creative tools"))
        val beat=row();beat.setPadding(d(10),d(10),d(10),d(10));beat.background=ripple(SURFACE,18,true);beat.addView(HeroArt(this,-2),LinearLayout.LayoutParams(d(50),d(50)).apply{rightMargin=d(12)})
        val info=column();info.addView(label("Beat Lab",18,INK,true));add(info,label(t("Tạo nhịp 16 bước","Build a 16-step beat"),12,MUTED),2);beat.addView(info,LinearLayout.LayoutParams(0,-2,1f));beat.addView(label("›",26,PRIMARY,true));actionable(beat){stopPlayer();BeatLabView(this,data).show()};add(c,beat,8)
        val title=row();title.addView(label(t("Bộ đàn","Instruments"),20,INK,true),LinearLayout.LayoutParams(0,-2,1f));val all=label(t("Xem tất cả","See all"),13,PRIMARY,true);all.gravity=Gravity.CENTER;all.minimumHeight=d(48);actionable(all){page=4;render()};title.addView(all);add(c,title,13)
        grid(c,listOf(0,1))
        val stats=card();val head=row();head.addView(label(t("Hôm nay","Today"),16,INK,true),LinearLayout.LayoutParams(0,-2,1f));val notes=data.todayNotes();val missions=(if(notes>=30)1 else 0)+(if(data.todayComplete())1 else 0)+(if(data.todayRecording())1 else 0);head.addView(label("$missions/3 "+t("mục tiêu","goals"),13,CYAN,true));stats.addView(head)
        val sr=row();metric(sr,notes.toString(),t("Nốt hôm nay","Notes today"),PRIMARY);metric(sr,data.streak().toString(),t("Liên tiếp","Streak"),VIOLET);metric(sr,"${data.completed()}/${PracticeEngine.DRILLS.size}",t("Bài luyện","Drills"),CYAN);add(stats,sr,8)
        add(stats,progress(missions,3,CYAN),8)
        add(stats,mission(notes>=30,t("Gảy 30 nốt","Play 30 notes")+" · "+minOf(30,notes)+"/30"),8)
        add(stats,mission(data.todayComplete(),t("Hoàn thành một bài luyện","Complete a drill")),3)
        add(stats,mission(data.todayRecording(),t("Lưu một bản chơi","Save a take")),3)
        add(stats,button(t("Luyện tập hôm nay","Practice today")){page=1;render()},10);add(c,stats,12)
    }
    private fun presets(c:LinearLayout){
        header(c,t("Bộ đàn","Instruments"),"${Layouts.TEMPLATES.size} "+t("bố cục · chọn để bắt đầu","layouts · choose one to play"),true)
        pair(c,button(t("Tất cả","All"),!favoritesOnly){favoritesOnly=false;refresh()},button(t("Yêu thích","Favorites"),favoritesOnly){favoritesOnly=true;refresh()},15)
        val available=Layouts.TEMPLATES.indices.filter{!favoritesOnly||favorite(it)}
        if(available.isEmpty()){val v=card();v.addView(label(t("Chưa có bộ đàn yêu thích","No favorites yet"),17,INK,true));add(v,label(t("Chạm trái tim trên bộ đàn để lưu nhanh.","Tap a heart to save your favorite layout."),13,MUTED),5);add(v,button(t("Khám phá bộ đàn","Explore instruments"),true){favoritesOnly=false;refresh()},10);add(c,v,12)}else grid(c,available)
    }
    private fun favorite(i:Int)=data.prefs().getBoolean("favorite_layout_$i",false)
    private fun grid(c:LinearLayout,ids:List<Int>){if(wide()){for(group in ids.chunked(2)){val r=row();r.gravity=Gravity.TOP;weight(r,layoutTile(group[0]));weight(r,if(group.size>1)layoutTile(group[1])else View(this),10);add(c,r,9)}}else for(i in ids)add(c,layoutTile(i),9)}
    private fun layoutTile(i:Int):LinearLayout{
        val model=Layouts.TEMPLATES[i];val tile=column();tile.setPadding(d(7),d(7),d(7),d(9));tile.background=ripple(SURFACE,17,true)
        val art=FrameLayout(this);art.background=shape(SURFACE,13);art.clipToOutline=true;art.addView(HeroArt(this,i),FrameLayout.LayoutParams(-1,-1))
        val heart=label("",22,INK,true);heart.gravity=Gravity.CENTER;heart.background=ripple(DARK,11)
        fun update(){val on=favorite(i);heart.text=if(on)"♥" else "♡";heart.setTextColor(if(on)PINK else INK);heart.contentDescription=(if(on)t("Bỏ yêu thích ","Remove favorite ")else t("Yêu thích ","Favorite "))+t(model.vi,model.en)}
        update();actionable(heart){data.prefs().edit().putBoolean("favorite_layout_$i",!favorite(i)).apply();if(page==4&&favoritesOnly)refresh()else update()};art.addView(heart,FrameLayout.LayoutParams(d(48),d(48),Gravity.TOP or Gravity.END).apply{setMargins(0,d(3),d(3),0)})
        tile.addView(art,LinearLayout.LayoutParams(-1,d(if(wide())82 else 130)));val info=column();info.setPadding(d(5),d(6),d(5),0);info.addView(label(t(model.vi,model.en),14,INK,true));add(info,label(if(model.count==0)t("Khung trống","Empty canvas") else "${model.count} "+t("dây","strings"),12,MUTED),1);add(tile,info);actionable(tile){choose(i,-1,null)};return tile
    }
    private fun progress(value:Int,max:Int,color:Int)=ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal).apply{this.max=max.coerceAtLeast(1);progress=value.coerceIn(0,this.max);progressTintList=ColorStateList.valueOf(color);progressBackgroundTintList=ColorStateList.valueOf(LINE)}
    private fun metric(r:LinearLayout,value:String,name:String,color:Int){val c=column();c.gravity=Gravity.CENTER;c.addView(label(value,20,color,true));val l=label(name,10,MUTED);l.gravity=Gravity.CENTER;add(c,l,1);weight(r,c)}
    private fun mission(done:Boolean,name:String)=label((if(done)"✓  " else "○  ")+name,12,if(done)CYAN else MUTED,done)
    private fun learn(c:LinearLayout){
        header(c,t("Luyện tập","Practice"),t("Luyện vài phút mỗi ngày","Practice a few minutes every day"))
        val daily=card();daily.background=gradient(0xff353167.toInt(),SURFACE);daily.addView(label(t("BÀI LUYỆN HÔM NAY","TODAY'S DRILL"),11,PRIMARY,true));val i=data.dailyDrill();val drill=PracticeEngine.DRILLS[i]
        val entry=row();val cpy=column();add(cpy,label(t(drill.vi,drill.en),23,INK,true),5);add(cpy,label(t(drill.descriptionVi,drill.descriptionEn),13,MUTED),5);if(data.todayComplete())add(cpy,label(t("✓ Đã luyện hôm nay","✓ Practiced today"),12,CYAN,true),3);entry.addView(cpy,LinearLayout.LayoutParams(0,-2,1f));if(wide())entry.addView(HeroArt(this,0),LinearLayout.LayoutParams(d(83),d(85)).apply{leftMargin=d(8)});daily.addView(entry);add(daily,button(t("Bắt đầu bài luyện","Start practice"),true){choose(-1,i,null)},12);add(c,daily,14)
        val summary=card();val sr=row();sr.addView(label(t("Hành trình kỹ năng","Skill journey"),16,INK,true),LinearLayout.LayoutParams(0,-2,1f));sr.addView(label("${data.completed()}/${PracticeEngine.DRILLS.size}",16,CYAN,true));summary.addView(sr);add(summary,progress(data.completed(),PracticeEngine.DRILLS.size,CYAN),8);add(summary,label("${data.completed()} "+t("bài hoàn thành","drills completed"),12,MUTED),1);add(c,summary,11)
        heading(c,t("Tất cả bài luyện","All drills"))
        val tabs=row();for((n,s)in arrayOf(t("Tất cả","All"),t("Chưa xong","To do"),t("Đã xong","Done")).withIndex())weight(tabs,button(s,lessonFilter==n){lessonFilter=n;refresh()},if(n==0)0 else 6);add(c,tabs,8)
        var count=0
        for((index,p) in PracticeEngine.DRILLS.withIndex()){val best=data.best(index);if(lessonFilter==1&&best>=0||lessonFilter==2&&best<0)continue;count++
            val r=row();r.setPadding(d(10),d(11),d(10),d(11));r.background=ripple(SURFACE,15,true);val no=label(if(best>=0)"✓" else "%02d".format(Locale.ROOT,index+1),17,if(best>=0)CYAN else VIOLET,true);no.gravity=Gravity.CENTER;no.background=shape(0xff383456.toInt(),12);r.addView(no,LinearLayout.LayoutParams(d(43),d(43)).apply{rightMargin=d(11)})
            val detail=column();detail.addView(label(t(p.vi,p.en),15,INK,true));add(detail,label(t(p.descriptionVi,p.descriptionEn),12,MUTED),3);if(best>=0)add(detail,label(t("Tốt nhất: ","Best: ")+best+"%",12,CYAN,true),2);r.addView(detail,LinearLayout.LayoutParams(0,-2,1f));r.addView(label("›",22,PRIMARY,true));actionable(r){choose(-1,index,null)};add(c,r,8)
        }
        if(count==0){val empty=card();empty.addView(label(t("Không có bài trong nhóm này","No drills in this filter"),16,INK,true));add(empty,button(t("Xem tất cả","Show all"),true){lessonFilter=0;refresh()},8);add(c,empty,8)}
    }
    private fun normalized(s:String)=Normalizer.normalize(s,Normalizer.Form.NFD).replace(Regex("\\p{M}"),"").lowercase(Locale.ROOT).replace('đ','d')
    private fun matches(s:String)=normalized(s).contains(normalized(searchText.trim()))
    private fun date(ms:Long)=SimpleDateFormat("dd/MM/yyyy",Locale.getDefault()).format(Date(ms))
    private fun collection(c:LinearLayout){
        header(c,t("Thư viện","Library"),t("Những sáng tạo của bạn · Cục bộ","Your creations · Local"))
        val banks=data.presets();val takes=data.recordings();val clips=VideoPolicy.clips(File(filesDir,"videos"))
        val tabs=row()
        weight(tabs,button(t("Bộ đàn","Instruments")+" ("+banks.size+")",libraryFilter==0){libraryFilter=0;render()})
        weight(tabs,button(t("Bản thu","Takes")+" ("+takes.size+")",libraryFilter==1){libraryFilter=1;render()},6)
        weight(tabs,button("Video ("+clips.size+")",libraryFilter==2){libraryFilter=2;render()},6)
        add(c,tabs,15)
        val sr=row();val query=EditText(this).apply{setSingleLine(true);imeOptions=EditorInfo.IME_ACTION_SEARCH;textSize=14f;setTextColor(INK);setHintTextColor(MUTED);hint=t("Tìm kiếm…","Search…");setText(searchText);setPadding(d(12),d(10),d(12),d(10));minimumHeight=d(48);background=shape(SURFACE,15,true);contentDescription=t("Tìm theo tên","Search by name")}
        query.setOnEditorActionListener{v,action,_->if(action==EditorInfo.IME_ACTION_SEARCH){(getSystemService(INPUT_METHOD_SERVICE)as?InputMethodManager)?.hideSoftInputFromWindow(v.windowToken,0);v.clearFocus();true}else false}
        sr.addView(query,LinearLayout.LayoutParams(0,-2,1f));sr.addView(button(if(sortName)"A–Z" else t("Mới nhất","Recent")){sortName=!sortName;refresh()},LinearLayout.LayoutParams(-2,-2).apply{leftMargin=d(7)});add(c,sr,10)
        val results=column();add(c,results,12);fillCollection(results,banks,takes,clips)
        query.addTextChangedListener(object:TextWatcher{override fun beforeTextChanged(s:CharSequence?,start:Int,count:Int,after:Int){};override fun onTextChanged(s:CharSequence?,start:Int,before:Int,count:Int){searchText=s?.toString().orEmpty();fillCollection(results,banks,takes,clips)};override fun afterTextChanged(s:Editable?) {}})
    }
    private fun fillCollection(c:LinearLayout,banks:List<StudioData.Preset>,takes:List<StudioData.Recording>,clips:List<VideoPolicy.Clip>){
        c.removeAllViews();var count=0
        if(libraryFilter==0){
            val rows=if(sortName)banks.sortedBy{normalized(it.title)}else banks.sortedByDescending{it.date}
            for(p in rows){if(!matches(p.title))continue;count++
                val r=card();val head=row();head.addView(HeroArt(this,count%8),LinearLayout.LayoutParams(d(62),d(62)).apply{rightMargin=d(11)})
                val detail=column();detail.addView(label(p.title,17,INK,true));add(detail,label("${p.geometry.split(';').size} "+t("dây · ","strings · ")+Tuning(p.key,p.scale,p.octave).name(data.english()),12,MUTED),3);add(detail,label(date(p.date),11,MUTED),1)
                head.addView(detail,LinearLayout.LayoutParams(0,-2,1f));head.addView(button("⋯"){presetActions(p)}.apply{contentDescription=t("Tùy chọn bộ đàn","Instrument options")},LinearLayout.LayoutParams(d(48),-2));r.addView(head)
                add(r,button(t("Mở bộ đàn","Play instrument"),true){choose(-1,-1,p)},10);add(c,r,9)
            }
        }else if(libraryFilter==2){
            val rows=if(sortName)clips.sortedBy{videoTitle(it)}else clips
            for(p in rows){if(!matches(videoTitle(p)))continue;count++
                val r=card();val top=row()
                val icon=label("▶",24,CYAN,true).apply{gravity=Gravity.CENTER;background=ripple(0xff343456.toInt(),13);contentDescription=t("Xem video","Play video")}
                actionable(icon){playVideo(p)};top.addView(icon,LinearLayout.LayoutParams(d(58),d(58)).apply{rightMargin=d(12)})
                val detail=column();detail.addView(label(videoTitle(p),17,INK,true))
                add(detail,label("MP4 · "+formatDuration(p.duration)+" · "+String.format(Locale.US,"%.1f MB",p.file.length()/1048576.0),12,MUTED),3)
                top.addView(detail,LinearLayout.LayoutParams(0,-2,1f));top.addView(button("⋯"){videoActions(p)}.apply{contentDescription=t("Tùy chọn video","Video options")},LinearLayout.LayoutParams(d(48),-2));r.addView(top)
                pair(r,button(t("Xem lại","Watch"),true){playVideo(p)},button(t("Chia sẻ","Share")){shareVideo(p)},10);add(c,r,9)
            }
        }else{
            val rows=if(sortName)takes.sortedBy{normalized(it.title)}else takes.sortedByDescending{it.date}
            for(p in rows){if(!matches(p.title))continue;count++
                val r=card();val top=row();val color=intArrayOf(PRIMARY,PINK,CYAN,VIOLET)[(count-1)%4]
                val play=label(if(playing==p.id)"■" else "▶",19,color,true);play.gravity=Gravity.CENTER;play.background=ripple(0xff343456.toInt(),13);play.contentDescription=if(playing==p.id)t("Dừng","Stop")else t("Nghe","Listen");actionable(play){if(playing==p.id){stopPlayer();refresh()}else export(p,false)}
                top.addView(play,LinearLayout.LayoutParams(d(48),d(48)).apply{rightMargin=d(10)})
                val detail=column();detail.addView(label(p.title,17,INK,true));add(detail,label("${p.notes.size} "+t("nốt · ","notes · ")+formatDuration(p.duration)+" · "+date(p.date),12,MUTED),3);top.addView(detail,LinearLayout.LayoutParams(0,-2,1f));top.addView(button("⋯"){takeActions(p)}.apply{contentDescription=t("Tùy chọn bản thu","Recording options")},LinearLayout.LayoutParams(d(48),-2));r.addView(top)
                r.addView(NoteActivityView(p,color),LinearLayout.LayoutParams(-1,d(34)).apply{topMargin=d(7)})
                pair(r,button(if(playing==p.id)t("Dừng","Stop")else t("Nghe","Listen"),true){if(playing==p.id){stopPlayer();refresh()}else export(p,false)},button(t("Chia sẻ","Share")){exportChoice(p)},10);add(c,r,9)
            }
        }
        if(count==0){
            val searching=searchText.isNotBlank();c.addView(HeroArt(this,0),LinearLayout.LayoutParams(-1,d(128)).apply{topMargin=d(20)})
            add(c,label(if(searching)t("Không có kết quả","No results")else if(libraryFilter==0)t("Chưa có bộ đàn","No saved instruments")else if(libraryFilter==2)t("Chưa có video","No videos yet")else t("Chưa có bản thu nào","No takes yet"),21,INK,true).apply{gravity=Gravity.CENTER},17)
            add(c,label(if(searching)t("Thử tên khác hoặc xóa bộ lọc.","Try another name or clear search.")else if(libraryFilter==0)t("Tạo và lưu bộ đàn trong Studio.","Draw and save an instrument in Studio.")else if(libraryFilter==2)t("Nhấn Quay video trong Studio để lưu cả camera và dây đàn.","Tap Record video in Studio to capture your performance.")else t("Thu lại màn trình diễn trong Studio để nghe và chia sẻ.","Record a take in Studio to listen and share."),13,MUTED).apply{gravity=Gravity.CENTER},6)
            add(c,button(if(searching)t("Xóa tìm kiếm","Clear search")else t("Mở Studio","Open studio"),true){if(searching){searchText="";render()}else choose(if(libraryFilter==0)4 else -1,-1,null)},20)
        }else add(c,label("$count "+t("kết quả","items"),12,MUTED),10)
    }
    private fun videoTitle(p:VideoPolicy.Clip)=t("Màn trình diễn ","Performance ")+SimpleDateFormat("HH:mm · dd/MM",Locale.getDefault()).format(Date(p.date))
    private fun playVideo(p:VideoPolicy.Clip){
        if(!p.file.isFile){toast(t("Video không còn tồn tại.","Video no longer exists."));refresh();return}
        stopPlayer();videoDialog?.dismiss()
        val dialog=Dialog(this);dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val box=column();box.setPadding(d(12),d(12),d(12),d(12));box.background=shape(SURFACE,22,true)
        add(box,label(videoTitle(p),19,INK,true),4)
        val video=VideoView(this);val controller=MediaController(this);controller.setAnchorView(video);video.setMediaController(controller)
        box.addView(video,LinearLayout.LayoutParams(-1,(resources.displayMetrics.heightPixels*.62f).roundToInt()).apply{topMargin=d(10)})
        pair(box,button(t("Chia sẻ","Share")){dialog.dismiss();shareVideo(p)},button(t("Đóng","Close"),true){dialog.dismiss()},10)
        dialog.setContentView(box);dialog.setOnDismissListener{controller.hide();video.stopPlayback();if(videoDialog===dialog)videoDialog=null}
        videoDialog=dialog;dialog.show();dialog.window?.setBackgroundDrawable(ColorDrawable(android.graphics.Color.TRANSPARENT));dialog.window?.setLayout((resources.displayMetrics.widthPixels*.94f).roundToInt(),-2)
        video.setOnPreparedListener{video.start()};video.setOnErrorListener{_,_,_->toast(t("Không thể phát video.","Video playback failed."));dialog.dismiss();true}
        video.setVideoPath(p.file.absolutePath)
    }
    private fun videoActions(p:VideoPolicy.Clip)=sheet(videoTitle(p),t("Video MP4 · lưu cục bộ","Local MP4 video")){c,d->
        add(c,button(t("Xem lại","Watch"),true){d.dismiss();playVideo(p)},12)
        add(c,button(t("Chia sẻ MP4","Share MP4")){d.dismiss();shareVideo(p)},8)
        add(c,button(t("Lưu MP4 vào thiết bị","Save MP4 to device")){d.dismiss();saveVideoFile(p)},8)
        add(c,button(t("Xóa video","Delete video")){d.dismiss();confirmDelete(t("Xóa video?","Delete video?")){p.file.delete();File(cacheDir,"exports/"+p.file.name).delete();refresh()}},8)
    }
    private fun shareVideo(p:VideoPolicy.Clip){
        if(busy){toast(t("Đang xử lý…","Preparing…"));return}
        busy=true;toast(t("Đang chuẩn bị MP4…","Preparing MP4…"))
        worker.execute{
            try{val dir=File(cacheDir,"exports");dir.mkdirs();val f=File(dir,p.file.name);p.file.copyTo(f,overwrite=true)
                runOnUiThread{busy=false;if(!destroyed&&resumed)share(f,"video/mp4","AirStrings video")}
            }catch(_:Exception){runOnUiThread{busy=false;if(!destroyed)toast(t("Không thể chia sẻ video.","Unable to share video."))}}
        }
    }
    private fun saveVideoFile(p:VideoPolicy.Clip){
        pendingVideoExport=p.file
        try{startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("video/mp4").putExtra(Intent.EXTRA_TITLE,p.file.name),741)}
        catch(_:Exception){pendingVideoExport=null;toast(t("Không thể mở trình lưu tệp.","Unable to open file picker."))}
    }
    @Deprecated("Document result")
    override fun onActivityResult(requestCode:Int,resultCode:Int,result:Intent?){
        super.onActivityResult(requestCode,resultCode,result);if(requestCode!=741)return
        val source=pendingVideoExport;pendingVideoExport=null;val uri=result?.data
        if(resultCode!=RESULT_OK||source==null||uri==null)return
        worker.execute{try{contentResolver.openOutputStream(uri,"w")!!.use{out->source.inputStream().use{it.copyTo(out)}};runOnUiThread{if(!destroyed)toast(t("Đã lưu MP4.","MP4 saved."))}}
            catch(_:Exception){runOnUiThread{if(!destroyed)toast(t("Không thể lưu MP4.","Unable to save MP4."))}}}
    }
    private fun formatDuration(ms:Long)=String.format(Locale.ROOT,"%02d:%02d",ms.coerceAtLeast(0)/60000,ms.coerceAtLeast(0)/1000%60)
    private inner class NoteActivityView(take:StudioData.Recording,val tint:Int):View(this@HomeActivity){
        private val bins=FloatArray(48);private val p=Paint(Paint.ANTI_ALIAS_FLAG)
        init{for(n in take.notes){val i=((n.time.toDouble()/take.duration.coerceAtLeast(1L))*bins.size).toInt().coerceIn(0,bins.lastIndex);bins[i]=maxOf(bins[i],n.strength.coerceIn(0f,1f))};contentDescription=t("Mật độ nốt theo thời gian","Note activity over time")}
        override fun onDraw(c:Canvas){val w=width.toFloat();val h=height.toFloat();if(w<1||h<1)return;p.strokeCap=Paint.Cap.ROUND;p.strokeWidth=maxOf(1f,w/bins.size*.42f);for(i in bins.indices){val x=w*(i+.5f)/bins.size;val a=bins[i];p.color=if(a>0)tint else LINE;val mh=maxOf(h*.08f,a*h*.43f);c.drawLine(x,h/2-mh,x,h/2+mh,p)}}
    }
    private fun sheet(title:String,subtitle:String?=null,build:(LinearLayout,Dialog)->Unit){
        val dialog=Dialog(this);dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);val box=column();box.setPadding(d(20),d(12),d(20),d(18));box.background=shape(SURFACE,24,true)
        val grip=View(this);grip.background=shape(MUTED,4);box.addView(grip,LinearLayout.LayoutParams(d(44),d(4)).apply{gravity=Gravity.CENTER_HORIZONTAL;bottomMargin=d(15)})
        add(box,label(title,22,INK,true));if(!subtitle.isNullOrBlank())add(box,label(subtitle,13,MUTED),4);build(box,dialog)
        val sc=ScrollView(this).apply{isFillViewport=false;addView(box,FrameLayout.LayoutParams(-1,-2))}
        dialog.setContentView(sc);dialog.setCanceledOnTouchOutside(true);dialog.show();dialog.window?.apply{setBackgroundDrawable(ColorDrawable(android.graphics.Color.TRANSPARENT));setGravity(Gravity.BOTTOM);setLayout(-1,-2)}
        sc.post{val cap=(resources.displayMetrics.heightPixels*.78f).roundToInt();if(sc.height>cap)dialog.window?.setLayout(-1,cap)}
    }
    private fun presetActions(p:StudioData.Preset)=sheet(p.title){c,dialog->
        add(c,button(t("Mở bộ đàn","Play instrument"),true){dialog.dismiss();choose(-1,-1,p)},14)
        add(c,button(t("Xóa bộ đàn","Delete instrument")){dialog.dismiss();confirmDelete(t("Xóa bộ đàn?","Delete instrument?")){data.deletePreset(p.id);refresh()}},8)
        add(c,button(t("Hủy","Cancel")){dialog.dismiss()},9)
    }
    private fun takeActions(p:StudioData.Recording)=sheet(p.title){c,dialog->
        add(c,button(t("Nghe bản thu","Listen"),true){dialog.dismiss();export(p,false)},12)
        add(c,button(t("Chia sẻ","Share")){dialog.dismiss();exportChoice(p)},8)
        add(c,button(t("Đổi tên","Rename")){dialog.dismiss();renameTake(p)},8)
        add(c,button(t("Xóa bản thu","Delete recording")){dialog.dismiss();confirmDelete(t("Xóa bản thu?","Delete recording?")){stopPlayer();data.deleteRecording(p.id);File(cacheDir,"exports/airstrings-${p.id}.wav").delete();File(cacheDir,"exports/airstrings-${p.id}.mid").delete();refresh()}},8)
        add(c,button(t("Hủy","Cancel")){dialog.dismiss()},10)
    }
    private fun exportChoice(p:StudioData.Recording)=sheet(t("Xuất bản chơi","Export take"),p.title){c,dialog->
        add(c,button("WAV · "+t("Âm thanh","Audio"),true){dialog.dismiss();export(p,true)},14);add(c,button("MIDI · "+t("Nốt nhạc","Notes")){dialog.dismiss();exportMidi(p)},8);add(c,button(t("Hủy","Cancel")){dialog.dismiss()},10)
    }
    private fun confirmDelete(title:String,action:()->Unit)=sheet(title,t("Thao tác này không thể hoàn tác.","This cannot be undone.")){c,dialog->
        val remove=button(t("Xóa","Delete"),true){dialog.dismiss();action()};remove.background=ripple(PINK,15);remove.setTextColor(BG);add(c,remove,16);add(c,button(t("Hủy","Cancel")){dialog.dismiss()},8)
    }
    private fun renameTake(p:StudioData.Recording)=sheet(t("Đổi tên bản thu","Rename take"),t("Tên tối đa 60 ký tự.","Up to 60 characters.")){c,dialog->
        val edit=EditText(this);edit.setSingleLine();edit.setText(p.title);edit.setTextColor(INK);edit.filters=arrayOf(InputFilter.LengthFilter(60));edit.selectAll();edit.setPadding(d(12),d(12),d(12),d(12));edit.background=shape(BG,12,true);add(c,edit,16)
        add(c,button(t("Lưu","Save"),true){if(data.renameRecording(p.id,edit.text.toString())){dialog.dismiss();refresh()}else toast(t("Tên không hợp lệ.","Invalid name."))},12);add(c,button(t("Hủy","Cancel")){dialog.dismiss()},8)
    }
    private fun rowAction(c:LinearLayout,title:String,sub:String,ico:Int,color:Int,action:()->Unit){
        val r=row();r.background=ripple(SURFACE,17,true);r.setPadding(d(11),d(13),d(11),d(13));val icon=FestivalIcon(ico,color);icon.background=shape(0xff353757.toInt(),12);r.addView(icon,LinearLayout.LayoutParams(d(43),d(43)).apply{rightMargin=d(12)})
        val copy=column();copy.addView(label(title,16,INK,true));add(copy,label(sub,12,MUTED),2);r.addView(copy,LinearLayout.LayoutParams(0,-2,1f));r.addView(label("›",23,color,true));actionable(r,action);add(c,r,9)
    }
    private fun go(name:String){subpage=name;render()}
    private fun settings(c:LinearLayout){
        when(subpage){
            "detect"->detection(c);"language"->language(c);"audio"->audioSettings(c);"privacy"->privacy(c);"about"->about(c);"latency"->latency(c)
            else->{
                header(c,t("Cài đặt","Settings"),t("Cá nhân hóa AirStrings","Personalize AirStrings"))
                val theme=card();val r=row();val icon=FestivalIcon(0,BG,true);icon.background=shape(PRIMARY,13);r.addView(icon,LinearLayout.LayoutParams(d(52),d(52)).apply{rightMargin=d(12)});val detail=column();detail.addView(label("Electric Festival",18,INK,true));add(detail,label(t("Chủ đề đang áp dụng","Active theme"),12,PRIMARY,true),3);r.addView(detail,LinearLayout.LayoutParams(0,-2,1f));theme.addView(r);add(c,theme,15)
                rowAction(c,t("Nhận diện và hiệu năng","Tracking & performance"),t("GPU ưu tiên · AI trên máy","GPU first · On-device AI"),1,CYAN){go("detect")}
                rowAction(c,t("Ngôn ngữ","Language"),if(data.english())"English" else "Tiếng Việt",3,VIOLET){go("language")}
                rowAction(c,t("Hướng dẫn cử chỉ","Gesture guide"),t("Xem lại cách vẽ và gảy dây","Replay drawing and plucking"),5,PRIMARY){onboarding=true;onboardingStep=1;render()}
                rowAction(c,t("Âm thanh và rung","Sound & haptics"),t("Phản hồi khi chơi","Playing feedback"),6,PINK){go("audio")}
                rowAction(c,t("Quyền riêng tư","Privacy"),t("Camera và dữ liệu cục bộ","Camera and local data"),2,CYAN){go("privacy")}
                rowAction(c,t("Về AirStrings","About AirStrings"),t("MITORA · Thông tin ứng dụng","MITORA · App information"),0,VIOLET){go("about")}
            }
        }
    }
    private fun toggle(c:LinearLayout,title:String,sub:String,key:String,default:Boolean){
        val r=row();r.background=shape(SURFACE,17,true);r.setPadding(d(14),d(11),d(12),d(11));val copy=column();copy.addView(label(title,15,INK,true));add(copy,label(sub,12,MUTED),3);r.addView(copy,LinearLayout.LayoutParams(0,-2,1f))
        val target=if(key=="showMetrics"||key=="keepScreenOn"||key=="haptics")data.prefs() else prefs;val sw=Switch(this);sw.isChecked=target.getBoolean(key,if(key=="showMetrics")prefs.getBoolean(key,default)else default);sw.contentDescription=title;sw.thumbTintList=ColorStateList(arrayOf(intArrayOf(android.R.attr.state_checked),intArrayOf()),intArrayOf(PRIMARY,MUTED));sw.setOnCheckedChangeListener{_,on->target.edit().putBoolean(key,on).apply();if(key=="showMetrics")prefs.edit().putBoolean(key,on).apply()};r.addView(sw);add(c,r,10)
    }
    private fun sensitivity(c:LinearLayout){
        val box=card();box.addView(label(t("Độ nhạy nhận diện","Tracking sensitivity"),15,INK,true));val names=arrayOf(t("Nhanh","Fast"),t("Cân bằng","Balanced"),t("Ổn định","Smooth"));val opts=arrayOf("FAST","BALANCED","SMOOTH");val selected=prefs.getString("sensitivity","BALANCED");for(i in opts.indices)add(box,button(names[i],selected==opts[i]){prefs.edit().putString("sensitivity",opts[i]).apply();refresh()},7);add(c,box,12)
    }
    private fun detection(c:LinearLayout){
        header(c,t("Nhận diện","Tracking"),t("Hiệu năng camera và phản hồi","Camera performance & response"),true)
        val b=card();b.background=gradient(0xff23415f.toInt(),SURFACE);b.addView(label(t("GPU ưu tiên","GPU first"),20,INK,true));add(b,label(t("Tự chuyển CPU nếu GPU không hỗ trợ.","Uses CPU fallback if GPU is unavailable."),13,MUTED),5);add(b,button(t("Độ trễ nhận diện","Tracking latency")){go("latency")},12);add(c,b,13)
        toggle(c,t("Hiển thị khung xương","Hand skeleton"),t("Đường nối các điểm trên bàn tay","Connect hand landmarks"),"skeleton",true)
        toggle(c,t("Chỉ số hiệu năng","Performance stats"),t("Hiện FPS và thời gian suy luận","Show inference time and FPS"),"showMetrics",false)
        toggle(c,t("Tên nốt trên dây","String note labels"),t("Hiện tên nốt nhạc","Label each string"),"showLabels",true)
        toggle(c,t("Giữ màn hình sáng","Keep screen awake"),t("Khi đang chơi trong Studio","While playing in Studio"),"keepScreenOn",true)
        toggle(c,t("Nhận diện hai ngón","Two-finger playing"),t("Dùng thêm ngón tay khi gảy","Use the additional finger when playing"),"twoFingers",false)
        sensitivity(c);add(c,button(t("Khôi phục đề xuất","Restore defaults")){prefs.edit().putBoolean("skeleton",true).putBoolean("showMetrics",false).putBoolean("showLabels",true).putBoolean("twoFingers",false).putString("sensitivity","BALANCED").apply();data.prefs().edit().putBoolean("keepScreenOn",true).putBoolean("showMetrics",false).apply();refresh()},12)
    }
    private fun latency(c:LinearLayout){
        header(c,t("Độ trễ nhận diện","Tracking latency"),t("Chế độ phản hồi tay","Hand response profile"),true)
        val info=card();info.addView(label(t("Ưu tiên phản hồi","Responsive tracking"),20,INK,true));add(info,label(t("Chọn chế độ phù hợp với tốc độ tay và thiết bị.","Choose the profile for your hand speed and device."),13,MUTED),6);add(c,info,14)
        sensitivity(c);val m=card();m.addView(label(t("Đo hiệu năng thực tế","Live performance metrics"),17,INK,true));add(m,label(t("Studio hiển thị FPS và thời gian suy luận khi camera hoạt động. Chưa có kết quả cho thiết bị này.","Studio shows FPS and inference time while camera is active. No measurement is available yet."),13,MUTED),6);add(m,button(t("Mở Studio để kiểm tra","Open Studio to inspect"),true){prefs.edit().putBoolean("showMetrics",true).apply();data.prefs().edit().putBoolean("showMetrics",true).apply();launch(-1,-1,false,null)},12);add(c,m,12)
    }
    private fun language(c:LinearLayout){
        header(c,t("Ngôn ngữ","Language"),t("Chọn ngôn ngữ hiển thị","Choose display language"),true)
        var chosen=data.english();val options=column()
        fun draw(){options.removeAllViews();add(options,button("Tiếng Việt",!chosen){chosen=false;draw()},8);add(options,button("English",chosen){chosen=true;draw()},8)}
        draw();add(c,options,18);add(c,button(t("Áp dụng","Apply"),true){data.setEnglish(chosen);subpage="";render()},20)
    }
    private fun audioSettings(c:LinearLayout){
        header(c,t("Âm thanh và rung","Sound & haptics"),t("Tùy chỉnh cảm giác khi chơi","Customize how playing feels"),true)
        toggle(c,t("Rung khi gảy dây","Haptic feedback"),t("Phản hồi khi chơi bằng chạm","Feedback in touch mode"),"haptics",false)
        val b=card();val value=prefs.getInt("monitorGain",90).coerceIn(0,100);val text=label(t("Âm lượng mặc định","Default monitor volume")+" · $value%",16,PRIMARY,true);b.addView(text)
        val bar=SeekBar(this);bar.max=100;bar.progress=value;bar.progressTintList=ColorStateList.valueOf(PRIMARY);bar.thumbTintList=ColorStateList.valueOf(PRIMARY);bar.contentDescription=t("Âm lượng mặc định","Default monitor volume");bar.setOnSeekBarChangeListener(object:SeekBar.OnSeekBarChangeListener{override fun onStartTrackingTouch(s:SeekBar){};override fun onStopTrackingTouch(s:SeekBar){};override fun onProgressChanged(s:SeekBar,v:Int,user:Boolean){text.text=t("Âm lượng mặc định","Default monitor volume")+" · $v%";if(user)prefs.edit().putInt("monitorGain",v).apply()}});add(b,bar,11);add(c,b,13)
        val response=card();response.addView(label(t("Độ nhạy lực gảy","Velocity response"),16,INK,true));val current=prefs.getInt("response",0);for((i,name)in arrayOf(t("Tự nhiên","Natural"),t("Nhẹ tay","Gentle"),t("Mạnh tay","Punchy")).withIndex())add(response,button(name,current==i){prefs.edit().putInt("response",i).apply();refresh()},7);add(c,response,11)
    }
    private fun privacy(c:LinearLayout){
        header(c,t("Quyền riêng tư","Privacy"),t("Dữ liệu của bạn, trên máy của bạn","Your data, on your device"),true)
        val b=card();b.background=gradient(0xff23415f.toInt(),SURFACE);b.addView(label(t("AI xử lý tại chỗ","On-device AI"),20,INK,true));add(b,label(t("Hình ảnh camera dùng để nhận diện tay trên điện thoại. Không dùng Internet hay micro. Video chỉ lưu khi bạn chủ động quay trong Studio.","Camera frames are processed locally for hand tracking. No Internet or microphone permission. Videos are saved only when you choose to record in Studio."),14,MUTED),7);add(c,b,16)
        rowAction(c,t("Quyền camera","Camera permission"),t("Quản lý trong cài đặt Android","Manage in Android settings"),4,CYAN){try{startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,android.net.Uri.parse("package:$packageName")))}catch(_:Exception){toast(t("Mở Cài đặt Android.","Open Android settings."))}}
        rowAction(c,t("Dữ liệu và bản thu","Local data & takes"),t("Bộ đàn, tiến trình, bản ghi nốt","Instruments, progress, note takes"),2,VIOLET){page=2;libraryFilter=1;render()}
        rowAction(c,t("Xóa dữ liệu cục bộ","Erase local data"),t("Xóa dữ liệu ứng dụng đã lưu","Delete saved app data"),3,PINK){confirmDelete(t("Xóa bộ đàn, bản thu, video và tiến trình?","Erase instruments, takes, videos and progress?")){data.clearAll();prefs.edit().clear().apply();File(cacheDir,"exports").listFiles()?.forEach{it.delete()};File(filesDir,"videos").listFiles()?.forEach{it.delete()};favoritesOnly=false;searchText="";render()}}
        add(c,label(t("Bạn vẫn có thể dùng chế độ chạm khi không cấp quyền camera.","Touch mode works without camera permission."),13,MUTED),16)
    }
    private fun about(c:LinearLayout){
        header(c,t("Về AirStrings","About AirStrings"),"MITORA",true)
        val logo=FestivalIcon(0,BG,true).apply{background=shape(PRIMARY,27)};c.addView(logo,LinearLayout.LayoutParams(d(108),d(108)).apply{gravity=Gravity.CENTER_HORIZONTAL;topMargin=d(36)})
        add(c,label("AirStrings",28,INK,true).apply{gravity=Gravity.CENTER},14);add(c,label(t("Sáng tạo âm nhạc bằng đôi tay","Make music with your hands"),13,MUTED).apply{gravity=Gravity.CENTER},4)
        rowAction(c,t("Hướng dẫn sử dụng","How to play"),t("Các cử chỉ và chế độ chơi","Gestures and play modes"),5,PRIMARY){onboarding=true;onboardingStep=1;render()}
        val version=try{packageManager.getPackageInfo(packageName,0).versionName?:""}catch(_:Exception){""}
        val b=card();b.addView(label(t("Thông tin phần mềm","Software information"),16,INK,true));add(b,label("AirStrings Studio $version · MITORA",13,MUTED),6);add(b,label("CameraX · MediaPipe Hand Landmarker · Kotlin",12,MUTED),5);add(c,b,12)
    }
    private fun onboard(c:LinearLayout){
        when(onboardingStep){
            0->{brand(c);val art=HeroArt(this,-1);art.background=shape(SURFACE,24,true);art.clipToOutline=true;c.addView(art,LinearLayout.LayoutParams(-1,d(if(wide())245 else 180)).apply{topMargin=d(16)})
                add(c,label(t("Bàn tay là","Your hands."),32,INK,true),19);add(c,label(t("nhạc cụ.","Your music."),32,PRIMARY,true));add(c,label(t("Vẽ dây, gảy đàn và tạo nhịp theo cách riêng của bạn.","Draw strings, play notes and create your own rhythm."),15,MUTED),10)
                val note=card();note.addView(label(t("✓ Xử lý trên máy · không cần mạng","✓ On-device AI · No network needed"),13,CYAN,true));add(c,note,17)}
            1->{header(c,t("Cách chơi","How to play"),t("Ba thao tác trên cùng một màn hình","Three gestures on one screen"),true)
                val a=arrayOf(t("Chụm cả hai tay","Pinch both hands"),t("Kéo hai đầu dây","Pull both ends"),t("Lướt qua dây","Swipe across strings"))
                val b=arrayOf(t("Chụm ngón cái và trỏ ở mỗi tay để giữ hai đầu dây.","Pinch thumb and index on each hand to hold both ends."),t("Kéo độc lập hai đầu, xem nốt và Hz; mở một tay để chốt.","Pull the ends independently, see note and Hz; release one hand to finish."),t("Đưa ngón trỏ cắt ngang dây để phát âm.","Cross a string with your index finger to play."))
                for(i in a.indices){val r=row();r.setPadding(d(12),d(14),d(12),d(14));r.background=shape(SURFACE,18,true);r.addView(HeroArt(this,if(i==1)2 else 0),LinearLayout.LayoutParams(d(81),d(84)).apply{rightMargin=d(12)});val copy=column();copy.addView(label("${i+1}. "+a[i],16,INK,true));add(copy,label(b[i],13,MUTED),6);r.addView(copy,LinearLayout.LayoutParams(0,-2,1f));add(c,r,14)}}
            else->{header(c,t("Cho phép camera","Allow camera"),t("Để AI nhận diện chuyển động tay","Let AI recognize hand movement"),true);c.addView(HeroArt(this,-1),LinearLayout.LayoutParams(-1,d(210)).apply{topMargin=d(15)})
                add(c,label(t("Camera để nhận diện tay và quay màn chơi.","Camera tracks hands and captures your performance."),28,PRIMARY,true),17);add(c,label(t("AirStrings xử lý ảnh trên điện thoại, không gửi video ra ngoài.","AirStrings processes frames on device and does not upload video."),15,MUTED),8)
                add(c,label(t("✓ Chỉ lưu video khi bạn chọn Quay video","✓ Videos saved only when you tap Record"),13,CYAN,true),16);add(c,label(t("✓ Vẫn chơi được bằng cảm ứng","✓ Touch mode is always available"),13,CYAN,true),8)}
        }
    }
    private fun onboardFooter():LinearLayout{
        val foot=column();foot.setBackgroundColor(DARK);foot.setPadding(d(20),d(8),d(20),d(9));val dots=row();dots.gravity=Gravity.CENTER
        for(i in 0..2){val v=View(this);v.background=shape(if(i==onboardingStep)PRIMARY else LINE,3);dots.addView(v,LinearLayout.LayoutParams(d(if(i==onboardingStep)16 else 8),d(5)).apply{leftMargin=d(4);rightMargin=d(4)})};add(foot,dots)
        when(onboardingStep){
            0->{add(foot,button(t("Bắt đầu","Start"),true){onboardingStep=1;render()},12);add(foot,button(t("Khám phá trước","Explore first")){finishOnboarding();page=0;render()},8)}
            1->{add(foot,button(t("Tiếp tục","Continue"),true){onboardingStep=2;render()},12);add(foot,button(t("Bỏ qua hướng dẫn","Skip tutorial")){finishOnboarding();page=0;render()},8)}
            else->{add(foot,button(t("Cho phép camera","Allow camera"),true){launch(0,-1,false,null)},12);add(foot,button(t("Chơi bằng cảm ứng","Play by touch")){launch(0,-1,true,null)},8)}
        };return foot
    }
    private fun finishOnboarding(){onboarding=false;onboardingStep=0;data.markOnboarded()}
    private fun choose(layout:Int,drill:Int,custom:StudioData.Preset?){
        val detail=when{custom!=null->custom.title;drill in PracticeEngine.DRILLS.indices->PracticeEngine.DRILLS[drill].let{t(it.vi,it.en)};layout in Layouts.TEMPLATES.indices->Layouts.TEMPLATES[layout].let{t(it.vi,it.en)};else->null}
        sheet(t("Chọn cách chơi","Choose play mode"),detail){c,dialog->
            rowAction(c,t("Camera","Camera"),t("Dùng bàn tay · AI local","Hand gestures · On-device AI"),4,PRIMARY){dialog.dismiss();launch(layout,drill,false,custom)}
            rowAction(c,t("Cảm ứng","Touch"),t("Dùng ngón tay · không bật camera","Touchscreen · Camera off"),1,CYAN){dialog.dismiss();launch(layout,drill,true,custom)}
            add(c,button(t("Hủy","Cancel")){dialog.dismiss()},14)
        }
    }
    private fun launch(layout:Int,drill:Int,touch:Boolean,preset:StudioData.Preset?){
        stopPlayer();finishOnboarding();val intent=Intent(this,MainActivity::class.java).putExtra("layout",layout).putExtra("drill",drill).putExtra("touch",touch)
        if(preset!=null)intent.putExtra("geometry",preset.geometry).putExtra("tone",preset.tone).putExtra("key",preset.key).putExtra("scale",preset.scale).putExtra("octave",preset.octave)
        startActivity(intent)
    }
    private fun toast(s:String){Toast.makeText(this,s,Toast.LENGTH_SHORT).show()}
    private fun stopPlayer(){
        playbackGeneration++;val current=player;player=null;playing=""
        if(current!=null){try{current.stop()}catch(_:Exception){};try{current.release()}catch(_:Exception){}}
    }
    private fun share(file:File,mime:String,description:String){
        try{val uri=FileProvider.getUriForFile(this,"$packageName.files",file);val intent=Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM,uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);intent.clipData=ClipData.newRawUri(description,uri);startActivity(Intent.createChooser(intent,t("Chia sẻ bản chơi","Share take")))}
        catch(_:Exception){toast(t("Không thể chia sẻ.","Unable to share."))}
    }
    private fun exportMidi(take:StudioData.Recording){
        if(busy){toast(t("Đang xử lý…","Preparing…"));return};stopPlayer();busy=true;val generation=playbackGeneration
        worker.execute{
            try{val f=MidiExport.render(File(cacheDir,"exports"),take);runOnUiThread{busy=false;if(!destroyed&&resumed&&!isFinishing&&generation==playbackGeneration)share(f,"audio/midi","AirStrings MIDI")}}
            catch(_:Exception){runOnUiThread{busy=false;if(!destroyed)toast(t("Không tạo được MIDI.","Unable to create MIDI."))}}
        }
    }
    private fun export(take:StudioData.Recording,shareFile:Boolean){
        if(busy){toast(t("Đang xử lý âm thanh…","Preparing audio…"));return};stopPlayer();busy=true;val generation=playbackGeneration;toast(t("Đang chuẩn bị WAV…","Preparing WAV…"))
        worker.execute{
            try{val f=AudioExport.render(File(cacheDir,"exports"),take)
                runOnUiThread{
                    busy=false
                    if(!destroyed&&resumed&&!isFinishing&&generation==playbackGeneration){
                        if(shareFile)share(f,"audio/wav","AirStrings WAV")
                        else try{
                            val m=MediaPlayer();player=m;m.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build());m.setDataSource(f.absolutePath)
                            m.setOnPreparedListener{mp->if(!resumed||destroyed||player!==mp||generation!=playbackGeneration){if(player===mp)stopPlayer()}else{playing=take.id;mp.start();refresh()}}
                            m.setOnCompletionListener{mp->if(player===mp){stopPlayer();if(resumed&&!destroyed)refresh()}}
                            m.setOnErrorListener{mp,_,_->if(player===mp){stopPlayer();toast(t("Không phát được bản chơi.","Playback failed."));if(resumed&&!destroyed)refresh()};true}
                            m.prepareAsync()
                        }catch(_:Exception){stopPlayer();toast(t("Không phát được bản chơi.","Playback failed."))}
                    }
                }
            }catch(_:Exception){runOnUiThread{busy=false;if(!destroyed)toast(t("Không tạo được WAV.","Unable to create WAV."))}}
        }
    }
}
