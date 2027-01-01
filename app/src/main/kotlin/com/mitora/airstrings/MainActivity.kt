package com.mitora.airstrings

import android.Manifest
import android.app.AlertDialog
import android.app.Dialog
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.hardware.camera2.CameraCharacteristics
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.text.InputFilter
import android.text.TextUtils
import android.util.Log
import android.util.Size
import android.util.Range
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import com.google.mediapipe.framework.image.ByteBufferImageBuilder
import android.view.*
import android.widget.*
import androidx.activity.ComponentActivity
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.UseCaseGroup
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.camera.view.transform.CoordinateTransform
import androidx.camera.view.transform.ImageProxyTransformFactory
import androidx.camera.view.transform.OutputTransform
import androidx.core.content.ContextCompat
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.framework.image.MPImage
import com.google.mediapipe.tasks.components.containers.Landmark
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.core.ImageProcessingOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarker
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.ArrayDeque
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.*

/** Kotlin Studio: camera pipeline on a single worker, latest-frame UI delivery, native Canvas stage. */
class MainActivity: ComponentActivity() {
    companion object {
        private val BG=0xff11112B.toInt();private val PANEL=0xff22234A.toInt()
        private val INK=0xffF8FAFF.toInt();private val MUTED=0xffC0C9E8.toInt()
        private val LIME=0xffCBF75B.toInt();private val CYAN=0xff65EDF5.toInt()
        private val PINK=0xffFF72B5.toInt();private val LINE=0xff383B69.toInt();private val VIOLET=0xffAD94FF.toInt()
        private const val PERMISSION=9
    }
    private val ui=Handler(Looper.getMainLooper())
    private val cameraWorker=Executors.newSingleThreadExecutor { r->Thread({android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_DEFAULT);r.run()},"AirStrings-GPU") }
    private data class RawHand(val xy:FloatArray,val label:String,val worldPinch:Float)
    private data class Frame(val hands:List<RawHand>,val source:OutputTransform,val generation:Int,val captured:Long,val inferenceMs:Long,val sensorClock:Boolean,val analyzerAt:Long,val completedAt:Long,val width:Int,val height:Int)
    private val pending=AtomicReference<Frame?>(null)
    private val transformFactory=ImageProxyTransformFactory().apply{setUsingCropRect(false);setUsingRotationDegrees(false)}
    @Volatile private var destroyed=false
    @Volatile private var visibleSession=false
    @Volatile private var windowFocused=false
    @Volatile private var generation=0
    @Volatile private var ready=false
    @Volatile private var gpu=false
    @Volatile private var activeCamera=false
    @Volatile private var modelHands=0
    @Volatile private var timestampRealtime=false
    @Volatile private var handLimit=2
    private var modelStarting=false
    private var landmarker:HandLandmarker?=null // Only cameraWorker reads/writes.
    private var provider:ProcessCameraProvider?=null
    private val rotationOptions=arrayOfNulls<ImageProcessingOptions>(4)
    private var stamp=0L
    private val rgba=RgbaPlanePacker()
    private var bufferInput=true
    @Volatile private var forceCpu=false
    @Volatile private var modelCpuPreference=false
    private var detailedInput=false
    private var compatiblePreview=false
    private var consecutiveErrors=0
    private var lastDisplayed=0L
    private var lastCapture=0L
    private var avgInterval=0f
    private var avgInference=0f
    private var lastMetricUpdate=0L
    private var measureText=""
    private var stalled=false
    private var front=true
    private var skeleton=true
    private var touchOnly=false
    private var waitingForPermissionSettings=false
    private var permissionRequestedNow=false
    private var cameraMessage="Studio"
    private lateinit var state:SharedPreferences
    private lateinit var data:StudioData
    private lateinit var sound:SoundEngine
    private lateinit var engine:StringEngine
    private lateinit var instrumentView:InstrumentView
    private lateinit var previewView:PreviewView
    private lateinit var videoStage:FrameLayout
    private var videoBtn:TextView?=null
    private var video:StageVideoRecorder?=null
    private var videoWaiting=false
    private var videoForcedTexture=false
    private var videoWaitSince=0L
    private lateinit var status:TextView
    private lateinit var cameraBtn:TextView
    private lateinit var countView:TextView
    private lateinit var guidance:TextView
    private var undoBtn:TextView?=null
    private var redoBtn:TextView?=null
    private var lockBtn:TextView?=null
    private var recordBtn:TextView?=null
    private var jamBtn:TextView?=null
    private var practiceStatus:TextView?=null
    private var lastCount=-1
    private var lastGuidance=""
    private var lastStatus=""
    private var lastDrawing=false
    private var lastSource=""
    private var lastLock=false
    private var lastGeometry=""
    private var tone=0
    private var tuning=Tuning.studioDefault()
    private var performanceLock=false
    private var look=0
    private var showLabels=true
    private var showMetrics=true
    private var haptics=false
    private var response=0
    private var monitorGain=90
    private var pan=0
    private val history=LayoutHistory(24)
    private var historyApplying=false
    private var practice:PracticeEngine?=null
    private var drillId=-1
    private var practiceFinished=false
    private var sessionPlucks=0
    private var gestureHits=0;private var soundMisses=0
    private var recording=false
    private var recordStart=0L
    private val recorded=ArrayList<StudioData.NoteEvent>()
    private lateinit var jam:JamEngine
    private var click:ToneGenerator?=null
    private var jamBpm=100
    private var jamBars=2
    private var jamAudible=true
    private var tapLast=0L
    private val tapIntervals=ArrayDeque<Long>()
    private var sheet:Dialog?=null
    private var lastHaptic=0L

    private val watchdog=object:Runnable{
        override fun run(){
            if(destroyed||!visibleSession)return
            if(activeCamera&&windowFocused&&lastDisplayed>0&&SystemClock.uptimeMillis()-lastDisplayed>1500&&!stalled){
                stalled=true;engine.resetHands();instrumentView.resetHandVisuals()
                cameraMessage=t("Mất luồng AI · nhấn Camera để thử lại","AI stream paused · tap Camera to retry");updateUi(true)
            }
            ui.postDelayed(this,300)
        }
    }
    override fun onCreate(savedInstanceState:Bundle?){
        super.onCreate(savedInstanceState)
        data=StudioData(this);state=getSharedPreferences("airstrings-studio",MODE_PRIVATE)
        // Direct tracking baseline. R16 uses two hands to create, one hand optionally for performance.
        if(!state.getBoolean("r15RecoveryDefault",false)){
            state.edit().putBoolean("r15RecoveryDefault",true).putString("sensitivity","FAST").putInt("maxHands",2).apply()
            data.prefs().edit().putBoolean("showMetrics",true).apply()
        }
        if(data.prefs().getBoolean("keepScreenOn",true))window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        volumeControlStream=AudioManager.STREAM_MUSIC
        haptics=data.prefs().getBoolean("haptics",false)
        sound=SoundEngine(this);engine=StringEngine { note,strength->onPluck(note,strength) }
        restore()
        jam=JamEngine(object:JamEngine.Output{
            override fun click(beat:Int){try{click?.startTone(if(beat==0)ToneGenerator.TONE_PROP_BEEP2 else ToneGenerator.TONE_PROP_BEEP,45)}catch(_:RuntimeException){}}
            override fun note(e:JamEngine.Event){if(sound.playPitch(e.midi,e.instrument,e.velocity))captureNote(e.note,e.midi,e.velocity,e.instrument)}
        })
        touchOnly=intent.getBooleanExtra("touch",false)
        drillId=intent.getIntExtra("drill",-1)
        if(drillId in PracticeEngine.DRILLS.indices){
            practice=PracticeEngine(PracticeEngine.DRILLS[drillId].targets);handLimit=1;tuning=Tuning();Layouts.apply(engine,0)
        }else{
            drillId=-1;val custom=intent.getStringExtra("geometry");val layout=intent.getIntExtra("layout",-1)
            when{
                custom!=null->{engine.decode(custom);tone=intent.getIntExtra("tone",tone).coerceIn(0,2);sound.setInstrument(tone);tuning=Tuning(intent.getIntExtra("key",0),intent.getIntExtra("scale",0),intent.getIntExtra("octave",0))}
                layout>=0->Layouts.apply(engine,layout)
                engine.strings().isEmpty()&&!state.contains("strings")->{Layouts.apply(engine,0);engine.remapTuning(Tuning(),tuning)}
            };engine.setMode(StringEngine.Mode.STUDIO)
        }
        val recovered=practice==null&&jam.restoreUnsavedTake(data.prefs().getString(StudioData.JAM_DRAFT,"").orEmpty())
        history.reset(engine.encode());lastGeometry=engine.encode()
        buildUi()
        sound.onChanged(Runnable { if(Looper.myLooper()==Looper.getMainLooper())updateSoundReadiness() else ui.post{updateSoundReadiness()} })
        if(recovered)toast(t("Đã khôi phục loop chưa lưu. Mở Jam để lưu hoặc bỏ.","Recovered unsaved loop. Open Jam to save or discard."),true)
        if(touchOnly){cameraMessage=t("Chế độ cảm ứng","Touch mode");updateUi(true)}
        else requestCameraFirst()
    }
    private fun restore(){
        engine.decode(state.getString("strings",""));engine.setMode(StringEngine.Mode.STUDIO)
        try{engine.setSensitivity(StringEngine.Sensitivity.valueOf(state.getString("sensitivity","BALANCED")?:"BALANCED"))}catch(_:Exception){}
        engine.setTwoFingers(state.getBoolean("twoFingers",false));tone=state.getInt("tone",0).coerceIn(0,2);sound.setInstrument(tone)
        tuning=Tuning(state.getInt("key",0),state.getInt("scale",Tuning.CHROMATIC),state.getInt("octave",0))
        // One-time upgrade of the old default pentatonic studio. Preserve every existing pitch.
        // Intentionally chosen other scales and saved instruments remain unchanged.
        if(!state.getBoolean("r18ChromaticDefault",false)&&tuning.scale==0){
            val previous=tuning;tuning=Tuning(previous.key,Tuning.CHROMATIC,previous.octave);engine.remapTuning(previous,tuning)
            state.edit().putString("strings",engine.encode()).putInt("scale",tuning.scale).putBoolean("r18ChromaticDefault",true).apply()
        }else if(!state.getBoolean("r18ChromaticDefault",false))state.edit().putBoolean("r18ChromaticDefault",true).apply()
        front=state.getBoolean("front",true);skeleton=state.getBoolean("skeleton",true)
        look=state.getInt("look",0).coerceIn(0,2);showLabels=state.getBoolean("showLabels",true)
        showMetrics=data.prefs().getBoolean("showMetrics",true)
        forceCpu=state.getBoolean("forceCpu",false);detailedInput=state.getBoolean("detailedInput",false);compatiblePreview=state.getBoolean("compatiblePreview",false)
        response=state.getInt("response",0).coerceIn(0,2);monitorGain=state.getInt("monitorGain",90).coerceIn(0,100);pan=state.getInt("pan",0).coerceIn(-100,100)
        handLimit=2 // Drawing always starts in two-hand mode; one-hand performance is opt-in.
        sound.setMonitor(monitorGain/100f,pan/100f)
        jamBpm=state.getInt("jamBpm",100).coerceIn(50,180);jamBars=state.getInt("jamBars",2).let{if(it in intArrayOf(1,2,4))it else 2}
        jamAudible=state.getBoolean("jamAudible",true)
    }
    private fun save(){
        if(!::state.isInitialized||!::engine.isInitialized||practice!=null)return
        state.edit().putString("strings",engine.encode()).putString("mode",engine.mode().name)
            .putString("sensitivity",engine.sensitivity().name).putBoolean("twoFingers",engine.twoFingers())
            .putInt("tone",tone).putInt("key",tuning.key).putInt("scale",tuning.scale).putInt("octave",tuning.octave)
            .putInt("jamBpm",jamBpm).putInt("jamBars",jamBars).putBoolean("jamAudible",jamAudible)
            .putBoolean("front",front).putBoolean("skeleton",skeleton).putInt("look",look)
            .putBoolean("showLabels",showLabels).putBoolean("showMetrics",showMetrics).putInt("maxHands",handLimit)
            .putBoolean("forceCpu",forceCpu).putBoolean("detailedInput",detailedInput).putBoolean("compatiblePreview",compatiblePreview)
            .putInt("response",response).putInt("monitorGain",monitorGain).putInt("pan",pan).apply()
    }
    private fun t(vi:String,en:String)=data.t(vi,en)
    private fun toast(s:String,long:Boolean=false){if(!destroyed)Toast.makeText(this,s,if(long)Toast.LENGTH_LONG else Toast.LENGTH_SHORT).show()}
    private fun dp(v:Int)=(v*resources.displayMetrics.density).roundToInt()
    private fun shape(fill:Int,radius:Int=14,stroke:Int=0)=GradientDrawable().apply{setColor(fill);cornerRadius=dp(radius).toFloat();if(stroke!=0)setStroke(dp(1),stroke)}
    private fun buttonBg(fill:Int,stroke:Int=0)=RippleDrawable(ColorStateList.valueOf(0x35ffffff),shape(fill,14,stroke),null)
    private fun text(s:String,size:Int=14,color:Int=INK,bold:Boolean=false)=TextView(this).apply{text=s;textSize=size.toFloat();setTextColor(color);setIncludeFontPadding(true);if(bold)typeface=Typeface.create("sans-serif-medium",Typeface.NORMAL)}
    private fun button(s:String,fill:Int=PANEL,color:Int=INK,action:()->Unit):TextView=text(s,13,color,true).apply{
        gravity=Gravity.CENTER;setPadding(dp(6),dp(6),dp(6),dp(6));minHeight=dp(48);maxLines=2
        background=buttonBg(fill,if(fill==PANEL)LINE else 0);isFocusable=true;isClickable=true;setOnClickListener{action()}
    }
    private fun row()=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL}
    private fun column()=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL}
    private fun weight(r:LinearLayout,v:View,left:Int=0,height:Int=48){r.addView(v,LinearLayout.LayoutParams(0,dp(height),1f).apply{leftMargin=dp(left)})}
    private fun add(c:LinearLayout,v:View,top:Int=0,height:Int=-2){c.addView(v,LinearLayout.LayoutParams(-1,if(height>0)dp(height) else height).apply{topMargin=dp(top)})}
    private fun buildUi(){
        val root=column().apply{setBackgroundColor(BG)}
        root.setOnApplyWindowInsetsListener { v,i->
            if(Build.VERSION.SDK_INT>=30){val bars=i.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout());v.setPadding(bars.left,bars.top,bars.right,bars.bottom)}
            else {@Suppress("DEPRECATION")v.setPadding(0,i.systemWindowInsetTop,0,i.systemWindowInsetBottom)};i
        }
        val header=row().apply{setPadding(dp(14),dp(5),dp(14),dp(8))}
        val back=button("‹",PANEL,INK){finish()}.apply{textSize=25f;contentDescription=t("Quay lại","Back")}
        header.addView(back,LinearLayout.LayoutParams(dp(44),dp(48)))
        val title=column().apply{setPadding(dp(11),0,dp(6),0)}
        title.addView(text(if(practice==null)"Studio" else t("Luyện tập","Practice"),24,INK,true))
        status=text("",11,MUTED).apply{maxLines=2;ellipsize=TextUtils.TruncateAt.END};title.addView(status)
        header.addView(title,LinearLayout.LayoutParams(0,-2,1f))
        cameraBtn=button(t("Camera","Camera"),PANEL,CYAN){cameraMenu()};header.addView(cameraBtn,LinearLayout.LayoutParams(dp(84),dp(48)))
        add(root,header)
        val stage=FrameLayout(this).apply{background=shape(PANEL,20,LINE);clipToOutline=true};videoStage=stage
        previewView=PreviewView(this).apply{implementationMode=if(compatiblePreview)PreviewView.ImplementationMode.COMPATIBLE else PreviewView.ImplementationMode.PERFORMANCE;scaleType=PreviewView.ScaleType.FILL_CENTER}
        stage.addView(previewView,FrameLayout.LayoutParams(-1,-1))
        instrumentView=InstrumentView(this,engine).apply{setEnglish(data.english());setTuning(tuning);setSkeleton(skeleton);setLook(look,showLabels,showMetrics);setOnChanged{updateUi(false)}}
        practice?.let{instrumentView.setTargetNote(it.current())}
        stage.addView(instrumentView,FrameLayout.LayoutParams(-1,-1))
        root.addView(stage,LinearLayout.LayoutParams(-1,0,1f).apply{leftMargin=dp(12);rightMargin=dp(12);bottomMargin=dp(2)})
        previewView.previewStreamState.observe(this){stream->instrumentView.setCameraVisible(stream==PreviewView.StreamState.STREAMING&&activeCamera&&visibleSession)}
        val controls=column().apply{setPadding(dp(14),dp(4),dp(14),dp(6))}
        guidance=text("",11,MUTED).apply{maxLines=2;gravity=Gravity.CENTER_VERTICAL;ellipsize=TextUtils.TruncateAt.END}
        add(controls,guidance,0)
        val tools=row()
        countView=text("",13,LIME,true).apply{gravity=Gravity.CENTER;background=shape(PANEL,14,LINE)}
        weight(tools,countView,0,50)
        if(practice==null){
            undoBtn=button(t("Hoàn tác","Undo")){historyStep(false)}.also{weight(tools,it,6,50)}
            weight(tools,button(t("Bố cục","Layouts"),PANEL,VIOLET){showLayouts()},6,50)
            lockBtn=button(t("Khóa dây","Lock draw"),PANEL,CYAN){toggleLock()}.also{weight(tools,it,6,50)}
        }else{
            practiceStatus=text("",14,CYAN,true);weight(tools,practiceStatus!!,6,50)
        };add(controls,tools,4)
        val actions=row()
        if(practice==null){
            videoBtn=button(t("● Quay video","● Record video"),PINK,BG){toggleVideo()}.also{weight(actions,it,0,52)}
            jamBtn=button("Jam / Loop",LIME,BG){showJam()}.also{weight(actions,it,6,52)}
            weight(actions,button(t("Điều khiển","Controls"),PANEL,INK){showStudioTools()},6,52)
        }else{
            jamBtn=button(t("Đếm nhịp","Metronome"),LIME,BG){showJam()}.also{weight(actions,it,0,52)}
            weight(actions,button(t("Điều khiển","Controls")){showStudioTools()},6,52)
        }
        add(controls,actions,7);add(root,controls)
        setContentView(root);root.requestApplyInsets();updateUi(true);updateHistoryButtons();updatePractice()
    }
    private fun updateSoundReadiness(){
        if(destroyed)return;engine.setPlayEnabled(sound.ready());instrumentView.refresh();updateUi(true)
    }
    private fun updateUi(force:Boolean){
        if(destroyed||!::countView.isInitialized)return
        val count=engine.strings().size;val drawing=engine.drawing()
        if(count!=lastCount||force){
            countView.text="$count / 12\n"+t("Dây","Strings")
            countView.setTextColor(if(drawing)PINK else LIME);lastDrawing=drawing
            if(lastCount>=0&&count!=lastCount){markGeometry();save()};lastCount=count
        }else if(lastDrawing!=drawing){countView.setTextColor(if(drawing)PINK else LIME);lastDrawing=drawing}
        var help=when{
            performanceLock->t("Chỉ gảy đàn. Mở khóa để tạo thêm dây.","Play only. Unlock to create strings.")
            practice!=null->t("Gảy dây màu vàng. Không giới hạn thời gian.","Pluck the golden string. Take your time.")
            touchOnly||!activeCamera->if(drawing)t("Hai ngón giữ hai đầu, nhấc một ngón để chốt dây.","Two fingers hold both ends; lift one to finish.")else t("Chạm hai ngón để kéo hai đầu dây · một ngón để gảy.","Two fingers pull both ends · one finger strums.")
            drawing->t("Dây ngắn cao, dây dài trầm. Mở một tay để chốt.","Short strings are high, long are low. Release one hand to finish.")
            count==12->t("Đã đủ 12 dây. Hoàn tác để tạo dây khác.","12 strings reached. Undo to create a new one.")
            engine.waitingForRelease()->t("Mở cả hai tay để tạo dây tiếp theo. Ngón trỏ vẫn gảy được.","Open both hands to create again. Your open index can still play.")
            engine.heldEndpoints()==1->t("Đã giữ một đầu. Chụm ngón cái + trỏ ở tay còn lại.","One end held. Pinch thumb and index on the other hand.")
            else->t("Chụm cả hai tay, kéo hai đầu dây. Lướt ngón trỏ để chơi.","Pinch both hands and pull the ends. Swipe your index to play.")
        }
        if(!sound.ready())help=if(sound.failed())t("Lỗi tải âm thanh · mở lại Studio.","Sound unavailable · reopen Studio.")else t("Đang chuẩn bị âm thanh…","Preparing sound…")
        if(force||help!=lastGuidance){guidance.text=help;lastGuidance=help}
        val st=when{
            touchOnly->t("Cảm ứng · offline","Touch · offline")
            activeCamera&&ready&&!stalled->(if(front)t("Camera trước","Front camera") else t("Camera sau","Back camera"))+" · "+if(gpu)"GPU" else "CPU"
            else->cameraMessage
        }
        if(force||st!=lastStatus){status.text=st;lastStatus=st}
        val source=when{touchOnly->t("Cảm ứng","Touch");activeCamera&&gpu&&!stalled->"GPU";activeCamera&&!stalled->"CPU";else->t("Camera","Camera")}
        if(force||lastSource!=source){cameraBtn.text=source;cameraBtn.contentDescription=t("Đổi camera hoặc chế độ điều khiển","Switch camera or input mode");lastSource=source}
        if(force||lastLock!=performanceLock){lockBtn?.apply{text=if(performanceLock)t("Đã khóa","Locked")else t("Khóa dây","Lock draw");setTextColor(if(performanceLock)LIME else CYAN)};lastLock=performanceLock}
    }
    private fun toggleLock(){
        if(practice!=null)return
        performanceLock=!performanceLock;setLayoutMode();instrumentView.setPerformanceLock(performanceLock);instrumentView.cancelInteraction();instrumentView.refresh()
        if(!performanceLock&&handLimit!=2){handLimit=2;save();if(!touchOnly)startModel()}
        updateUi(true)
    }
    private fun setLayoutMode(){engine.setMode(if(performanceLock)StringEngine.Mode.PLAY else StringEngine.Mode.STUDIO)}
    private fun updateHistoryButtons(){undoBtn?.apply{isEnabled=history.canUndo();alpha=if(isEnabled)1f else .42f};redoBtn?.apply{isEnabled=history.canRedo();alpha=if(isEnabled)1f else .42f}}
    private fun markGeometry(){
        if(practice!=null||historyApplying)return
        val now=engine.encode();if(now!=lastGeometry){history.record(now);lastGeometry=now};updateHistoryButtons()
    }
    private fun historyStep(redo:Boolean){
        if(practice!=null)return
        val next=(if(redo)history.redo() else history.undo())?:return
        historyApplying=true;try{engine.decode(next);lastGeometry=next;setLayoutMode();instrumentView.refresh();save()}finally{historyApplying=false};updateHistoryButtons()
    }
    private fun applyLayout(id:Int){Layouts.apply(engine,id);setLayoutMode();markGeometry();instrumentView.refresh();save()}
    // One worker owns MediaPipe; latest-frame UI delivery.
    private fun cameraMenu(){
        if(activeCamera&&stalled){bindCamera();return}
        showPanel(t("Nguồn điều khiển","Input source"),t("Chọn camera hoặc chơi bằng chạm.","Choose camera or play by touch.")){ c,d->
            val choices=arrayOf(t("Camera trước · AI local","Front camera · local AI"),t("Camera sau · AI local","Back camera · local AI"),t("Cảm ứng · tắt camera","Touch only · camera off"))
            val selected=if(touchOnly)2 else if(front)0 else 1
            for(i in choices.indices)add(c,button((if(i==selected)"✓  " else "")+choices[i],if(i==selected)LIME else PANEL,if(i==selected)BG else INK){
                d.dismiss();if(i==2)switchToTouch()else{touchOnly=false;front=i==0;save();requestCameraFirst()}
            },6,52)
        }
    }
    private fun switchToTouch(){
        touchOnly=true;generation++;activeCamera=false;pending.set(null);provider?.unbindAll()
        engine.resetTracking();instrumentView.cancelInteraction();instrumentView.setCameraVisible(false)
        cameraMessage=t("Chế độ cảm ứng","Touch mode");instrumentView.refresh();updateUi(true)
    }
    private fun requestCameraFirst(){
        if(destroyed)return
        if(checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED){ensurePermission();return}
        startModel()
    }
    private fun ensurePermission(){
        if(touchOnly||destroyed)return
        if(checkSelfPermission(Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED){if(ready&&modelHands==handLimit&&modelCpuPreference==forceCpu)bindCamera()else startModel();return}
        activeCamera=false;cameraMessage=t("Cấp quyền Camera để chơi bằng tay","Allow camera to play by gesture");updateUi(true)
        if(state.getBoolean("camera_permission_requested",false)&&!shouldShowRequestPermissionRationale(Manifest.permission.CAMERA)){
            showPanel(t("Cho phép Camera","Allow camera"),t("Xử lý tay ngay trên máy. Không lưu hình ảnh.","Hands are processed on-device. No images are saved.")){ c,d->
                add(c,button(t("Mở Cài đặt Android","Open Android settings"),LIME,BG){
                    d.dismiss();waitingForPermissionSettings=true
                    try{startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:$packageName")))}
                    catch(_:Exception){waitingForPermissionSettings=false;toast(t("Mở quyền camera trong Cài đặt Android.","Allow camera in Android settings."),true)}
                },4,52)
                add(c,button(t("Chơi bằng chạm","Play by touch")){d.dismiss();switchToTouch()},8,52)
            };return
        }
        if(!permissionRequestedNow){permissionRequestedNow=true;state.edit().putBoolean("camera_permission_requested",true).apply();requestPermissions(arrayOf(Manifest.permission.CAMERA),PERMISSION)}
    }
    override fun onRequestPermissionsResult(req:Int,permissions:Array<String>,results:IntArray){
        super.onRequestPermissionsResult(req,permissions,results);if(req!=PERMISSION)return
        permissionRequestedNow=false
        if(touchOnly)return
        if(results.firstOrNull()==PackageManager.PERMISSION_GRANTED)startModel() else {switchToTouch();toast(t("Không có quyền camera. Vẫn chơi được bằng chạm.","Camera permission denied. Touch mode remains available."))}
    }
    private fun createLandmarker(delegate:Delegate,limit:Int):HandLandmarker{
        val base=BaseOptions.builder().setModelAssetPath("hand_landmarker.task").setDelegate(delegate).build()
        val opts=HandLandmarker.HandLandmarkerOptions.builder().setBaseOptions(base).setRunningMode(RunningMode.VIDEO)
            .setNumHands(limit).setMinHandDetectionConfidence(.55f).setMinHandPresenceConfidence(.52f).setMinTrackingConfidence(.58f).build()
        return HandLandmarker.createFromOptions(this,opts)
    }
    private fun startModel(){
        if(touchOnly||destroyed)return
        if(ready&&modelHands==handLimit&&modelCpuPreference==forceCpu){ensurePermission();return}
        if(modelStarting)return
        modelStarting=true;activeCamera=false;generation++;pending.set(null);provider?.unbindAll();ready=false
        instrumentView.setCameraVisible(false);engine.resetHands()
        cameraMessage=t("Đang tải AI local…","Loading on-device AI…");updateUi(true)
        val limit=handLimit;val cpu=forceCpu
        cameraWorker.execute {
            try{
                landmarker?.close();landmarker=null;stamp=0L;consecutiveErrors=0;bufferInput=true
                try{landmarker=createLandmarker(if(cpu)Delegate.CPU else Delegate.GPU,limit);gpu=!cpu}
                catch(e:RuntimeException){Log.w("AirStrings","GPU init unavailable; CPU fallback",e);landmarker=createLandmarker(Delegate.CPU,limit);gpu=false}
                modelHands=limit;modelCpuPreference=cpu;ready=true
                ui.post{modelStarting=false;if(!destroyed&&!touchOnly){if(modelHands!=handLimit||modelCpuPreference!=forceCpu)startModel()else if(visibleSession)ensurePermission()}}
            }catch(e:Exception){Log.e("AirStrings","Model init failed",e);ready=false;ui.post{modelStarting=false;if(!destroyed){cameraMessage=t("AI chưa sẵn sàng · dùng chạm","AI unavailable · play by touch");updateUi(true)}}}
        }
    }
    private fun selectHandLimit(limit:Int){
        val changed=handLimit!=limit
        handLimit=limit
        if(practice==null){
            performanceLock=limit==1
            setLayoutMode();instrumentView.setPerformanceLock(performanceLock);instrumentView.cancelInteraction();instrumentView.refresh()
        }
        save();updateUi(true)
        if(changed&&!touchOnly)startModel()
    }
    private fun bindCamera(){
        if(destroyed||!ready||touchOnly||!visibleSession)return
        val gen=++generation;activeCamera=false;stalled=false;lastDisplayed=0L
        engine.resetTracking();instrumentView.cancelInteraction();instrumentView.setCameraVisible(false)
        instrumentView.setGuide(t("Đang mở camera","Opening camera"))
        pending.set(null);avgInterval=0f;avgInference=0f;lastCapture=0L;lastMetricUpdate=0L;measureText=""
        timestampRealtime=false;cameraMessage=t("Đang mở camera…","Opening camera…");updateUi(true)
        val future=ProcessCameraProvider.getInstance(this)
        future.addListener({
            if(destroyed||gen!=generation||!visibleSession)return@addListener
            try{provider=future.get();provider?.unbindAll();bindWhenLaidOut(gen,0)}catch(e:Exception){cameraFailed(e)}
        },ContextCompat.getMainExecutor(this))
    }
    @OptIn(ExperimentalCamera2Interop::class)
    private fun bindWhenLaidOut(gen:Int,attempt:Int,fallback:Boolean=false){
        if(destroyed||gen!=generation||!visibleSession)return
        val vp=previewView.viewPort
        if(vp==null){if(attempt<30)previewView.postDelayed({bindWhenLaidOut(gen,attempt+1,fallback)},50)else cameraFailed(IllegalStateException("No ViewPort"));return}
        try{
            val prov=provider?:return
            var selector=if(front)CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
            if(!prov.hasCamera(selector)){front=!front;selector=if(front)CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA}
            val rotation=previewView.display?.rotation?:Surface.ROTATION_0
            val previewBuilder=Preview.Builder().setTargetRotation(rotation)
            if(!fallback)previewBuilder.setTargetFrameRate(Range(30,30))
            val preview=previewBuilder.build().also{it.setSurfaceProvider(previewView.surfaceProvider)}
            val size=if(detailedInput||fallback)Size(640,480)else Size(320,240)
            val resolution=ResolutionSelector.Builder().setResolutionStrategy(ResolutionStrategy(size,ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER)).build()
            val analysis=ImageAnalysis.Builder().setResolutionSelector(resolution).setTargetRotation(rotation)
                .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
            analysis.setAnalyzer(cameraWorker){proxy->analyze(proxy,gen)}
            val group=UseCaseGroup.Builder().addUseCase(preview).addUseCase(analysis).setViewPort(vp).build()
            val camera=prov.bindToLifecycle(this,selector,group)
            // REALTIME camera timestamps correspond to elapsedRealtimeNanos; translate to uptime.
            timestampRealtime=try{Camera2CameraInfo.from(camera.cameraInfo).getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_TIMESTAMP_SOURCE)==CameraCharacteristics.SENSOR_INFO_TIMESTAMP_SOURCE_REALTIME}catch(_:Exception){false}
            activeCamera=true;lastDisplayed=SystemClock.uptimeMillis();instrumentView.setGuide(t("Đưa hai bàn tay vào khung","Show both hands"));save();updateUi(true)
        }catch(e:Exception){
            if(!fallback){Log.w("AirStrings","Fast camera binding unavailable; retry compatible",e);provider?.unbindAll();previewView.implementationMode=PreviewView.ImplementationMode.COMPATIBLE;previewView.post{bindWhenLaidOut(gen,0,true)}}else cameraFailed(e)
        }
    }
    private fun cameraFailed(e:Exception){
        Log.e("AirStrings","Camera unavailable",e);generation++;activeCamera=false;pending.set(null)
        try{provider?.unbindAll()}catch(_:Exception){}
        engine.resetHands();instrumentView.setCameraVisible(false);cameraMessage=t("Không mở được camera · thử lại","Camera unavailable · retry");updateUi(true)
    }
    private fun dist3(a:Landmark,b:Landmark):Float{
        val x=a.x()-b.x();val y=a.y()-b.y();val z=a.z()-b.z();return sqrt(x*x+y*y+z*z)
    }
    private fun analyze(proxy:ImageProxy,gen:Int){
        var bitmap:Bitmap?=null;var mp:MPImage?=null;var closed=false;var inferenceStarted=false;var usedBuffer=false
        try{
            val model=landmarker
            if(destroyed||!visibleSession||!windowFocused||gen!=generation||model==null||!ready)return
            val arrival=SystemClock.uptimeMillis()
            val sensorAgeNs=SystemClock.elapsedRealtimeNanos()-proxy.imageInfo.timestamp
            val calibrated=timestampRealtime&&proxy.imageInfo.timestamp>0L&&sensorAgeNs in 0L..10_000_000_000L
            val captured=if(calibrated)arrival-sensorAgeNs/1_000_000L else arrival
            // The camera clock is diagnostic; never starve the model or overlay because a frame took >180 ms.
            val source=transformFactory.getOutputTransform(proxy)
            val turn=Math.floorMod(proxy.imageInfo.rotationDegrees,360)/90
            val opts=rotationOptions[turn]?:ImageProcessingOptions.builder().setRotationDegrees(turn*90).build().also{rotationOptions[turn]=it}
            val w=proxy.width;val h=proxy.height
            val plane=proxy.planes.firstOrNull()
            val packed=if(bufferInput&&plane!=null)rgba.pack(plane.buffer,w,h,plane.rowStride,plane.pixelStride)else null
            val input=if(packed!=null){usedBuffer=true;ByteBufferImageBuilder(packed,w,h,MPImage.IMAGE_FORMAT_RGBA).build()}else{val copied=proxy.toBitmap();bitmap=copied;BitmapImageBuilder(copied).build().also{bitmap=null}}
            mp=input;proxy.close();closed=true
            val ts=max(stamp+1,arrival);stamp=ts
            val start=SystemClock.elapsedRealtimeNanos();inferenceStarted=true
            val result=model.detectForVideo(input,opts,ts)
            val infer=((SystemClock.elapsedRealtimeNanos()-start)/1_000_000L).coerceAtLeast(0)
            val hands=ArrayList<RawHand>(2);val world=result.worldLandmarks();val classifications=result.handedness()
            for(j in result.landmarks().indices){
                val points=result.landmarks()[j];if(points.size<21)continue
                val xy=FloatArray(42);for(i in 0..20){xy[2*i]=points[i].x()*w;xy[2*i+1]=points[i].y()*h}
                val wp=world.getOrNull(j);val ratio=if(wp!=null&&wp.size>=21)dist3(wp[4],wp[8])/max(.006f,dist3(wp[0],wp[9]))else Float.NaN
                val cat=classifications.getOrNull(j)?.firstOrNull()
                val label=if(cat!=null&&cat.score()>=.68f)cat.categoryName() else ""
                hands.add(RawHand(xy,label,ratio))
            }
            consecutiveErrors=0
            if(destroyed||!visibleSession||!windowFocused||gen!=generation)return
            val next=Frame(hands,source,gen,captured,infer,calibrated,arrival,SystemClock.uptimeMillis(),w,h)
            if(pending.getAndSet(next)==null)ui.post(::displayLatest)
        }catch(e:Exception){
            Log.e("AirStrings","Frame inference failed",e)
            if(usedBuffer){bufferInput=false;Log.w("AirStrings","Direct RGBA input failed; use Bitmap on subsequent frames");return}
            if(inferenceStarted){
                consecutiveErrors++
                if((gpu||consecutiveErrors>=8)&&!destroyed&&gen==generation){
                    pending.set(null)
                    try{landmarker?.close();landmarker=null;landmarker=createLandmarker(Delegate.CPU,modelHands.coerceIn(1,2));gpu=false;consecutiveErrors=0
                        ui.post{if(!destroyed&&gen==generation){engine.resetHands();instrumentView.resetHandVisuals();updateUi(true)}}
                    }catch(failure:Exception){Log.e("AirStrings","CPU fallback failed",failure);gpu=false;ready=false;ui.post{
                        if(!destroyed&&gen==generation){generation++;activeCamera=false;provider?.unbindAll();engine.resetHands();instrumentView.setCameraVisible(false);cameraMessage=t("AI lỗi · nhấn Camera để thử lại","AI unavailable · tap Camera to retry");updateUi(true)}
                    }}
                }
            }
        }finally{
            try{mp?.close()}catch(_:Exception){}
            bitmap?.let{if(!it.isRecycled)it.recycle()}
            if(!closed)try{proxy.close()}catch(_:Exception){}
        }
    }
    private fun displayLatest(){
        val frame=pending.getAndSet(null)?:return
        if(destroyed||!visibleSession||!windowFocused||frame.generation!=generation||!activeCamera)return
        val now=SystemClock.uptimeMillis()
        if(!TrackingFramePolicy.render(now,frame.completedAt))return
        val allowGesture=TrackingFramePolicy.gesture(now,frame.analyzerAt,frame.captured,frame.sensorClock)
        val target=previewView.outputTransform?:run{
            if(now-lastDisplayed>900&&previewView.implementationMode==PreviewView.ImplementationMode.PERFORMANCE){
                compatiblePreview=true;previewView.implementationMode=PreviewView.ImplementationMode.COMPATIBLE;save();bindCamera()
            };return
        }
        if(instrumentView.width<=0||instrumentView.height<=0){engine.resetHands();return}
        try{
            val transform=CoordinateTransform(frame.source,target)
            val w=instrumentView.width.toFloat();val h=instrumentView.height.toFloat()
            val hands=ArrayList<StringEngine.Hand>(2)
            for(raw in frame.hands)HandFrame.decode(raw.xy,w,h,raw.label,raw.worldPinch){xy->transform.mapPoints(xy)}?.let{hands.add(it)}
            avgInference=if(avgInference==0f)frame.inferenceMs.toFloat()else .83f*avgInference+.17f*frame.inferenceMs
            if(lastDisplayed>0&&now>lastDisplayed){val dt=(now-lastDisplayed).toFloat();avgInterval=if(avgInterval==0f)dt else .76f*avgInterval+.24f*dt};lastCapture=frame.captured
            if(lastMetricUpdate==0L||now-lastMetricUpdate>=500){
                val fps=if(avgInterval>0)(1000f/avgInterval).roundToInt().toString()+" fps · " else ""
                val age=if(frame.sensorClock)" · "+(now-frame.captured).coerceAtLeast(0)+"ms age" else " · "+(now-frame.analyzerAt)+"ms proc"
                measureText=(if(gpu)"GPU" else "CPU")+" · "+fps+frame.width+"×"+frame.height+" · "+avgInference.roundToInt()+"ms AI"+age
                lastMetricUpdate=now
            }
            lastDisplayed=now;if(stalled){stalled=false;updateUi(true)}
            instrumentView.setCameraVisible(true)
            instrumentView.update(hands,now,if(engine.mode()==StringEngine.Mode.STUDIO)t("Đưa hai bàn tay vào khung","Show both hands") else t("Đưa bàn tay vào khung","Show your hand"),measureText,allowGesture)
        }catch(e:RuntimeException){Log.w("AirStrings","Preview transform unavailable",e);engine.resetHands();instrumentView.resetHandVisuals()}
    }

    // Presentation controls: native bottom sheets, with a bounded scroll area on small phones.
    private fun showPanel(title:String,subtitle:String,body:(LinearLayout,Dialog)->Unit){
        if(destroyed||isFinishing)return
        sheet?.dismiss()
        val d=Dialog(this);d.requestWindowFeature(Window.FEATURE_NO_TITLE);d.setTitle(title)
        val content=column().apply{background=shape(PANEL,24);setPadding(dp(18),dp(10),dp(18),dp(18))}
        val grab=View(this).apply{background=shape(MUTED,3)}
        content.addView(grab,LinearLayout.LayoutParams(dp(44),dp(4)).apply{gravity=Gravity.CENTER_HORIZONTAL;bottomMargin=dp(10)})
        val header=row();val name=column();name.addView(text(title,21,INK,true));if(subtitle.isNotBlank())name.addView(text(subtitle,12,MUTED))
        header.addView(name,LinearLayout.LayoutParams(0,-2,1f));header.addView(button("×",BG,CYAN){d.dismiss()}.apply{contentDescription=t("Đóng","Close");textSize=22f},LinearLayout.LayoutParams(dp(45),dp(45)));add(content,header,3)
        val scroll=object:ScrollView(this){
            override fun onMeasure(w:Int,h:Int){
                val maxH=dp((resources.configuration.screenHeightDp*.72f).toInt().coerceAtLeast(190))
                super.onMeasure(w,MeasureSpec.makeMeasureSpec(minOf(maxH,if(MeasureSpec.getMode(h)==MeasureSpec.UNSPECIFIED)maxH else MeasureSpec.getSize(h)),MeasureSpec.AT_MOST))
            }
        }
        val c=column().apply{setPadding(0,dp(10),0,dp(6))}
        scroll.addView(c,FrameLayout.LayoutParams(-1,-2));add(content,scroll)
        body(c,d);d.setContentView(content)
        d.setOnDismissListener{if(sheet===d)sheet=null}
        d.show();d.window?.apply{
            setBackgroundDrawable(ColorDrawable(android.graphics.Color.TRANSPARENT));setLayout(-1,-2)
            setGravity(Gravity.BOTTOM);addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            setDimAmount(.62f);setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
            navigationBarColor=BG
        };sheet=d
    }
    private fun section(c:LinearLayout,label:String){add(c,text(label,13,INK,true),10)}
    private fun selectGrid(c:LinearLayout,items:Array<String>,selected:Int,cols:Int,onSelect:(Int)->Unit){
        val chips=ArrayList<TextView>()
        fun style(sel:Int){for(i in chips.indices){chips[i].background=buttonBg(if(i==sel)LIME else BG,if(i==sel)0 else LINE);chips[i].setTextColor(if(i==sel)BG else INK);chips[i].isSelected=i==sel}}
        for(i in items.indices step cols){
            val r=row()
            for(j in 0 until cols){val n=i+j;if(n>=items.size){weight(r,View(this),if(j==0)0 else 5,48);continue}
                val b=button(items[n],BG,INK){style(n);onSelect(n)}.apply{textSize=if(cols>=6)12f else 13f}
                chips.add(b);weight(r,b,if(j==0)0 else 5,48)}
            add(c,r,5)
        };style(selected)
    }
    private fun switch(c:LinearLayout,label:String,checked:Boolean,action:(Boolean)->Unit){
        val s=Switch(this).apply{text=label;textSize=14f;setTextColor(INK);isChecked=checked;minHeight=dp(48);thumbTintList=ColorStateList.valueOf(LIME);setOnCheckedChangeListener{_,v->action(v)}}
        add(c,s,1)
    }
    private fun slider(c:LinearLayout,label:String,max:Int,current:Int,format:(Int)->String,changed:(Int)->Unit){
        val title=text(label+" · "+format(current),13,CYAN,true);add(c,title,12)
        val s=SeekBar(this).apply{this.max=max;progress=current;progressTintList=ColorStateList.valueOf(VIOLET);thumbTintList=ColorStateList.valueOf(LIME);minimumHeight=dp(44);contentDescription=label}
        s.setOnSeekBarChangeListener(object:SeekBar.OnSeekBarChangeListener{
            override fun onProgressChanged(bar:SeekBar,value:Int,fromUser:Boolean){title.text=label+" · "+format(value);changed(value)}
            override fun onStartTrackingTouch(bar:SeekBar){}
            override fun onStopTrackingTouch(bar:SeekBar){}
        });add(c,s)
    }
    private fun showLayouts(){
        if(practice!=null)return
        showPanel(t("Bố cục dây đàn","String layouts"),t("Chọn mẫu hoặc bắt đầu với khung trống.","Choose a layout or start with a blank stage.")){c,d->
            var selection=0
            val names=Array(Layouts.TEMPLATES.size){i->val a=Layouts.TEMPLATES[i];t(a.vi,a.en)+"\n"+a.count+t(" dây"," strings")}
            selectGrid(c,names,selection,2){selection=it}
            add(c,button(t("Áp dụng bố cục","Apply layout"),LIME,BG){applyLayout(selection);d.dismiss()},12,52)
        }
    }
    private fun showTuning(){
        showPanel(t("Gam & cao độ","Scale & pitch"),t("Gam đầy đủ có cả F5 và các nốt thăng. Gam hiện tại: ","Full chromatic includes F5 and sharps. Current scale: ")+tuning.rangeLabel()){c,d->
            var key=tuning.key;var scale=tuning.scale;var octave=tuning.octave
            section(c,t("Nốt gốc","Root note"));selectGrid(c,Tuning.KEYS,key,6){key=it}
            section(c,t("Gam","Scale"));selectGrid(c,if(data.english())Tuning.EN else Tuning.VI,scale,2){scale=it}
            section(c,t("Quãng âm","Register"));selectGrid(c,arrayOf(t("Trầm · C3","Low · C3"),t("Tiêu chuẩn · C4","Standard · C4")),octave+1,2){octave=it-1}
            add(c,button(t("Áp dụng gam","Apply tuning"),LIME,BG){val previous=tuning;val next=Tuning(key,scale,octave);if(previous.scale!=next.scale){engine.remapTuning(previous,next);history.reset(engine.encode());lastGeometry=engine.encode();updateHistoryButtons()};tuning=next;instrumentView.setTuning(tuning);save();instrumentView.refresh();d.dismiss()},12,52)
        }
    }
    private fun showMixer(){
        showPanel(t("Bàn trộn âm thanh","Sound mixer"),t("Tinh chỉnh màu âm và lực gảy.","Adjust timbre, monitor gain and velocity.")){c,d->
            var inst=tone;var gain=monitorGain;var balance=pan;var curve=response
            section(c,t("Nhạc cụ","Instrument"));selectGrid(c,arrayOf(t("Dây mộc","Pluck"),t("Chuông","Chime"),"Bass"),inst,3){inst=it}
            slider(c,t("Mức nghe","Monitor level"),100,gain,{"$it%"}){gain=it}
            slider(c,t("Cân bằng stereo","Stereo balance"),200,balance+100,{when{it==100->t("Giữa","Center");it<100->"L "+(100-it);else->"R "+(it-100)}}){balance=it-100}
            section(c,t("Độ nhạy lực gảy","Velocity response"));selectGrid(c,arrayOf(t("Tự nhiên","Natural"),t("Nhẹ tay","Gentle"),t("Mạnh tay","Punchy")),curve,3){curve=it}
            add(c,button(t("Nghe thử nốt","Preview a note")){sound.setMonitor(gain/100f,balance/100f);val ok=sound.playPitch(tuning.midi(0),inst,PerformanceSettings.velocity(.65f,curve));sound.setMonitor(monitorGain/100f,pan/100f);if(!ok)toast(t("Chờ tải âm sắc","Wait for sample loading"))},6)
            add(c,text(t("Mức nghe và stereo chỉ áp dụng khi phát trực tiếp.","Monitor gain and stereo affect live playback only."),12,MUTED),7)
            add(c,button(t("Áp dụng âm thanh","Apply sound"),LIME,BG){tone=inst;response=curve;monitorGain=gain;pan=balance;sound.setMonitor(gain/100f,balance/100f);sound.setInstrument(tone);save();d.dismiss()},10,52)
        }
    }
    private fun showChordLab(){
        if(practice!=null)return
        ChordLabView(this,data,tuning){midi,strength->
            if(!sound.ready())false else{
                val v=PerformanceSettings.velocity(strength,response)
                if(!sound.playPitch(midi,tone,v))false else{val note=Math.floorMod(midi,12);sessionPlucks++;jam.record(SystemClock.uptimeMillis(),note,midi,tone,v);captureNote(note,midi,v,tone);true}
            }
        }.show()
    }
    private fun showStudioTools(){
        showPanel(t("Điều khiển Studio","Studio controls"),t("Tuỳ chỉnh cảm giác chơi và hiển thị.","Customize play and display.")){c,d->
            val r=row();weight(r,button(t("Gam & nốt  ›","Scale & pitch  ›")){d.dismiss();showTuning()});weight(r,button(t("Bàn trộn âm  ›","Sound mixer  ›")){d.dismiss();showMixer()},6);add(c,r)
            val r2=row();weight(r2,button(t("Camera / Chạm","Camera / Touch")){d.dismiss();cameraMenu()})
            if(practice==null)weight(r2,button("Chord Lab  ›"){d.dismiss();showChordLab()},6);add(c,r2,6)
            switch(c,t("Khung xương bàn tay","Hand skeleton"),skeleton){skeleton=it;instrumentView.setSkeleton(it);save()}
            switch(c,t("Nhãn nốt trên dây","Note labels"),showLabels){showLabels=it;instrumentView.setLook(look,showLabels,showMetrics);save()}
            switch(c,t("Chỉ số AI · FPS / suy luận","AI stats · FPS / inference"),showMetrics){showMetrics=it;data.prefs().edit().putBoolean("showMetrics",it).apply();instrumentView.setLook(look,showLabels,showMetrics);save()}
            section(c,t("Tốc độ camera & AI","Camera & AI speed"))
            selectGrid(c,arrayOf(t("GPU tự động","GPU auto"),t("CPU thử nghiệm","CPU test")),if(forceCpu)1 else 0,2){forceCpu=it==1;save();d.dismiss();startModel()}
            selectGrid(c,arrayOf(t("Nhanh 320p","Fast 320p"),t("Chi tiết 640p","Detail 640p")),if(detailedInput)1 else 0,2){detailedInput=it==1;save();d.dismiss();if(activeCamera)bindCamera()}
            switch(c,t("Camera tương thích (TextureView)","Compatible camera (TextureView)"),compatiblePreview){if(video!=null||videoWaiting){d.dismiss();toast(t("Dừng quay trước khi đổi kiểu camera.","Stop recording before changing camera preview."))}else{compatiblePreview=it;save();d.dismiss();previewView.implementationMode=if(it)PreviewView.ImplementationMode.COMPATIBLE else PreviewView.ImplementationMode.PERFORMANCE;if(activeCamera)bindCamera()}}
            section(c,t("Chế độ nhận diện","Tracking mode"))
            selectGrid(c,arrayOf(t("1 tay · chỉ chơi","1 hand · play only"),t("2 tay · vẽ + chơi","2 hands · draw + play")),handLimit-1,2){selectHandLimit(it+1)}
            section(c,t("Độ mượt nhận diện","Tracking response"))
            selectGrid(c,arrayOf(t("Mượt","Smooth"),t("Cân bằng","Balanced"),t("Nhanh","Fast")),engine.sensitivity().ordinal,3){
                engine.setSensitivity(StringEngine.Sensitivity.values()[it]);instrumentView.setTrackingProfile();instrumentView.cancelInteraction();save()
            }
            switch(c,t("Gảy bằng 2 ngón trỏ + giữa","Play with index & middle fingers"),engine.twoFingers()){engine.setTwoFingers(it);save()}
            section(c,t("Màu dây","String palette"));selectGrid(c,arrayOf("Electric",t("Tử đằng","Amethyst"),t("Hoàng hôn","Sunset")),look,3){look=it;instrumentView.setLook(look,showLabels,showMetrics);save()}
            if(practice==null){
                recordBtn=button(if(recording)t("Dừng thu âm","Stop audio take")else t("Thu âm riêng","Audio-only take"),PANEL,CYAN){d.dismiss();toggleRecord()};add(c,recordBtn!!,8)
                add(c,button(t("Chỉnh nốt dây cũ theo chiều dài","Retune existing strings by length"),PANEL,CYAN){d.dismiss();engine.retuneByLength();setLayoutMode();markGeometry();instrumentView.refresh();save()},8)
                val rr=row()
                redoBtn=button(t("Làm lại","Redo")){historyStep(true)}.also{weight(rr,it)}
                weight(rr,button(t("Lưu bộ đàn","Save instrument")){d.dismiss();savePreset()},6)
                add(c,rr,8);updateHistoryButtons()
                add(c,button(t("Xóa tất cả dây","Clear all strings"),PINK,BG){d.dismiss();clearStrings()},8)
            }
            add(c,button(t("Xong","Done"),LIME,BG){save();d.dismiss()},12,52)
        }
    }
    private fun clearStrings(){
        showPanel(t("Xóa tất cả dây?","Clear all strings?"),t("Bạn có thể hoàn tác thay đổi này.","You can undo this change.")){c,d->
            add(c,button(t("Xóa dây","Clear strings"),PINK,BG){engine.clear();setLayoutMode();markGeometry();instrumentView.refresh();save();d.dismiss()},6,52)
            add(c,button(t("Giữ lại","Keep strings")){d.dismiss()},8,52)
        }
    }
    private fun onPluck(note:Int,strength:Float){
        val midi=tuning.midi(note);val v=PerformanceSettings.velocity(strength,response)
        gestureHits++
        if(!sound.ready()||!sound.playPitch(midi,tone,v)){soundMisses++;if(::instrumentView.isInitialized)instrumentView.setAudioStats(gestureHits,soundMisses);return}
        if(::instrumentView.isInitialized)instrumentView.setAudioStats(gestureHits,soundMisses)
        sessionPlucks++
        if(haptics&&!activeCamera){val now=SystemClock.uptimeMillis();if(now-lastHaptic>=45L){instrumentView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);lastHaptic=now}}
        if(::jam.isInitialized)jam.record(SystemClock.uptimeMillis(),note,midi,tone,v)
        captureNote(note,midi,v,tone)
        val p=practice?:return
        if(!p.done()){
            p.accept(note);updatePractice()
            if(p.done()&&!practiceFinished){
                stopJam();practiceFinished=true;data.complete(drillId,p.accuracy())
                ui.post{if(!destroyed&&!isFinishing)showPanel(t("Hoàn thành!","Practice complete!"),t("Đúng "+p.hits()+"/"+p.total()+" nốt · "+p.accuracy()+"% chính xác","Played "+p.hits()+"/"+p.total()+" notes · "+p.accuracy()+"% accuracy")){c,d->
                    add(c,button(t("Về luyện tập","Back to practice"),LIME,BG){d.dismiss();finish()},6,52)
                    add(c,button(t("Chơi lại","Try again")){d.dismiss();practice=PracticeEngine(PracticeEngine.DRILLS[drillId].targets);practiceFinished=false;Layouts.apply(engine,0);updatePractice();instrumentView.refresh()},6,52)
                }}
            }
        }
    }
    private fun updatePractice(){
        val p=practice?:return
        val n=p.current()
        practiceStatus?.text=if(p.done())t("Hoàn thành!","Complete!")else t("Nốt tiếp: ","Next: ")+StringEngine.NOTES[n]+"  ·  "+p.hits()+"/"+p.total()
        instrumentView.setTargetNote(n)
    }

    private fun showJam(){
        if(jam.phase()!=JamEngine.Phase.IDLE){
            showPanel(t("Jam đang chạy","Jam running"),t("Bạn vẫn có thể gảy trực tiếp cùng vòng lặp.","You can still play along with your loop.")){c,d->
                add(c,button(t("Dừng Jam","Stop Jam"),PINK,BG){stopJam();d.dismiss()},6,52)
                if(jam.hasUnsavedTake())add(c,button(t("Lưu vòng loop","Save loop"),LIME,BG){saveLoop();d.dismiss()},6,52)
                add(c,button(t("Tiếp tục chơi","Keep playing")){d.dismiss()},6,52)
            };return
        }
        showPanel(t("Jam & nhịp","Jam & tempo"),t("Chơi theo nhịp hoặc thu vòng lặp riêng.","Play a metronome or capture your own loop.")){c,d->
            var bpm=jamBpm;var bars=jamBars;var audible=jamAudible
            val tempo=row();val value=text("$bpm BPM",26,LIME,true).apply{gravity=Gravity.CENTER}
            val minus=button("−",BG,INK){};val plus=button("+",BG,INK){}
            tempo.addView(minus,LinearLayout.LayoutParams(dp(48),dp(48)));tempo.addView(value,LinearLayout.LayoutParams(0,dp(56),1f));tempo.addView(plus,LinearLayout.LayoutParams(dp(48),dp(48)));add(c,tempo)
            val speed=SeekBar(this).apply{max=130;progress=bpm-50;progressTintList=ColorStateList.valueOf(CYAN);thumbTintList=ColorStateList.valueOf(LIME);contentDescription=t("Tốc độ BPM","Tempo BPM");minimumHeight=dp(44)}
            speed.setOnSeekBarChangeListener(object:SeekBar.OnSeekBarChangeListener{override fun onProgressChanged(b:SeekBar,n:Int,u:Boolean){bpm=50+n;value.text="$bpm BPM"};override fun onStartTrackingTouch(b:SeekBar){};override fun onStopTrackingTouch(b:SeekBar){}})
            minus.setOnClickListener{speed.progress=(speed.progress-1).coerceAtLeast(0)};plus.setOnClickListener{speed.progress=(speed.progress+1).coerceAtMost(130)};add(c,speed)
            tapLast=0;tapIntervals.clear()
            add(c,button(t("Chạm theo nhịp","Tap tempo")){
                val now=SystemClock.uptimeMillis();val dt=now-tapLast
                if(tapLast>0&&dt in 333L..1200L){tapIntervals.addLast(dt);while(tapIntervals.size>4)tapIntervals.removeFirst();speed.progress=((60000.0*tapIntervals.size/tapIntervals.sum()).roundToInt()-50).coerceIn(0,130)}else tapIntervals.clear()
                tapLast=now
            },5)
            if(practice==null){section(c,t("Số ô nhịp","Loop bars"));selectGrid(c,arrayOf(t("1 ô","1 bar"),t("2 ô","2 bars"),t("4 ô","4 bars")),if(bars==1)0 else if(bars==4)2 else 1,3){bars=intArrayOf(1,2,4)[it]}}
            switch(c,t("Âm click metronome","Audible metronome"),audible){audible=it}
            if(jam.hasUnsavedTake()){
                add(c,text(t("Có loop chưa lưu. Lưu hoặc bỏ trước khi bắt đầu mới.","Unsaved loop. Save or discard before starting a new one."),13,PINK,true),8)
                val r=row();weight(r,button(t("Lưu loop","Save loop"),LIME,BG){saveLoop();d.dismiss()})
                weight(r,button(t("Bỏ loop","Discard loop"),PINK,BG){d.dismiss();showPanel(t("Bỏ loop chưa lưu?","Discard unsaved loop?"),t("Thao tác này không thể hoàn tác.","This cannot be undone.")){cc,dd->
                    add(cc,button(t("Bỏ loop","Discard loop"),PINK,BG){if(jam.discardTake())data.prefs().edit().remove(StudioData.JAM_DRAFT).apply();dd.dismiss()},8)
                    add(cc,button(t("Giữ lại","Keep loop")){dd.dismiss()},8)
                }},6);add(c,r,8)
            }
            val launch:(Boolean)->Unit={loop->jamBpm=bpm;jamBars=bars;jamAudible=audible;if(startJam(loop))d.dismiss()}
            val buttons=row();weight(buttons,button(t("Đếm nhịp","Metronome"),if(practice==null)BG else LIME,if(practice==null)INK else BG){launch(false)},0,52)
            if(practice==null)weight(buttons,button(t("Thu loop","Record loop"),LIME,BG){launch(true)},6,52)
            add(c,buttons,12)
        }
    }
    private fun startJam(loop:Boolean):Boolean{
        if(jam.hasUnsavedTake()){toast(t("Hãy lưu hoặc bỏ loop trước.","Save or discard the previous loop first."));return false}
        if(loop&&(engine.strings().isEmpty()||!sound.ready())){toast(t("Cần ít nhất một dây và âm thanh sẵn sàng.","Create a string and wait for sound."));return false}
        if(jamAudible&&click==null)try{click=ToneGenerator(AudioManager.STREAM_MUSIC,40)}catch(_:RuntimeException){jamAudible=false;toast(t("Chỉ hiển thị nhịp.","Visual metronome only."))}
        if(!jam.start(SystemClock.uptimeMillis(),jamBpm,jamBars,loop,jamAudible))return false
        save();ui.removeCallbacks(jamTicker);jamTicker.run();return true
    }
    private val jamTicker=object:Runnable{
        override fun run(){
            if(destroyed||!visibleSession||!::jam.isInitialized)return
            val now=SystemClock.uptimeMillis();val before=jam.phase();jam.advance(now)
            if(before!=JamEngine.Phase.LOOP&&jam.phase()==JamEngine.Phase.LOOP)persistJamDraft()
            if(jam.phase()==JamEngine.Phase.IDLE){if(before!=JamEngine.Phase.IDLE){stopJam();toast(t("Loop trống · hãy thu lại.","Empty loop · try recording again."))};return}
            val beat=jam.beat(now)+1
            val phase=when(jam.phase()){JamEngine.Phase.COUNT_IN->t("Đếm","Count");JamEngine.Phase.RECORD->t("Thu","Record");JamEngine.Phase.LOOP->"Loop";else->"BPM"}
            val bars=if(jam.phase()==JamEngine.Phase.LOOP||jam.phase()==JamEngine.Phase.RECORD)" · "+jam.bar(now)+"/$jamBars" else ""
            instrumentView.setJam("$phase $beat/4$bars · ${jam.bpm()} BPM",beat)
            jamBtn?.let{val label="$phase $beat / 4";if(it.text.toString()!=label)it.text=label}
            ui.postDelayed(this,16)
        }
    }
    private fun persistJamDraft(){
        if(practice!=null||!::jam.isInitialized||!jam.hasUnsavedTake())return
        val payload=jam.encodeUnsavedTake();if(payload!=data.prefs().getString(StudioData.JAM_DRAFT,""))data.prefs().edit().putString(StudioData.JAM_DRAFT,payload).apply()
    }
    private fun stopJam(){
        ui.removeCallbacks(jamTicker);if(!::jam.isInitialized)return
        jam.stop(SystemClock.uptimeMillis());persistJamDraft();try{click?.stopTone()}catch(_:RuntimeException){}
        instrumentView.setJam("",0);jamBtn?.text=if(practice==null)"Jam / Loop" else t("Đếm nhịp","Metronome")
    }
    private fun saveLoop(){
        if(!jam.hasUnsavedTake())return
        val notes=jam.events().map{StudioData.NoteEvent(it.offset,it.note,it.velocity,it.instrument,it.midi)}
        val saved=data.addRecording("Loop · ${jam.bpm()} BPM · "+SimpleDateFormat("HH:mm",Locale.getDefault()).format(Date()),jam.duration(),notes,true)
        if(saved)jam.markSaved();toast(if(saved)t("Đã lưu loop vào thư viện.","Loop saved to library.")else t("Thư viện đã đầy.","Library is full."))
    }
    private fun toggleVideo(){
        if(videoWaiting){cancelVideoWait();return}
        video?.let{it.stop();return}
        if(VideoPolicy.clips(java.io.File(filesDir,"videos")).size>=VideoPolicy.MAX_CLIPS){toast(t("Thư viện video đã đầy.","Video library is full."));return}
        if(!touchOnly&&(!activeCamera||previewView.previewStreamState.value!=PreviewView.StreamState.STREAMING)){toast(t("Chờ camera sẵn sàng trước khi quay.","Wait for the camera to be ready."));return}
        if(!touchOnly&&previewView.implementationMode!=PreviewView.ImplementationMode.COMPATIBLE){
            videoWaiting=true;videoForcedTexture=true;videoWaitSince=SystemClock.uptimeMillis()
            videoBtn?.text=t("Đang mở…","Preparing…");previewView.implementationMode=PreviewView.ImplementationMode.COMPATIBLE
            bindCamera();videoWait.run()
        }else launchVideo()
    }
    private val videoWait=object:Runnable{
        override fun run(){
            if(!videoWaiting||destroyed||!visibleSession)return
            val dt=SystemClock.uptimeMillis()-videoWaitSince
            if(dt>6500){cancelVideoWait();toast(t("Camera chưa sẵn sàng để quay.","Camera not ready for recording."));return}
            if(dt>300&&activeCamera&&previewView.previewStreamState.value==PreviewView.StreamState.STREAMING){
                videoWaiting=false;launchVideo();return
            }
            ui.postDelayed(this,100)
        }
    }
    private fun restoreVideoPreview(){
        if(videoForcedTexture){
            videoForcedTexture=false
            previewView.implementationMode=if(compatiblePreview)PreviewView.ImplementationMode.COMPATIBLE else PreviewView.ImplementationMode.PERFORMANCE
            if(visibleSession&&!touchOnly&&!destroyed)bindCamera()
        }
    }
    private fun cancelVideoWait(){
        videoWaiting=false;ui.removeCallbacks(videoWait);videoBtn?.text=t("● Quay video","● Record video");restoreVideoPreview()
    }
    private fun launchVideo(){
        if(!visibleSession||destroyed)return
        val r=StageVideoRecorder(window,videoStage,java.io.File(filesDir,"videos"),java.io.File(cacheDir,"video_work")){state,file->
            when(state){
                StageVideoRecorder.State.PREPARING->{videoBtn?.text=t("Đang mở…","Preparing…")}
                StageVideoRecorder.State.RECORDING->{videoUiTimer.run()}
                StageVideoRecorder.State.FINALIZING->{ui.removeCallbacks(videoUiTimer);videoBtn?.text=t("Đang lưu…","Saving…");videoBtn?.isEnabled=false}
                else->{
                    video=null;ui.removeCallbacks(videoUiTimer);videoBtn?.isEnabled=true;videoBtn?.text=t("● Quay video","● Record video")
                    if(!destroyed){
                        restoreVideoPreview()
                        if(state==StageVideoRecorder.State.SAVED){toast(t("Đã lưu video MP4 trong Thư viện › Video.","MP4 saved in Library › Videos."),true)}
                        else if(state==StageVideoRecorder.State.FAILED)toast(t("Không thể lưu video trên thiết bị này. Thử lại.","Video could not be saved on this device. Try again."),true)
                        else toast(t("Video quá ngắn.","Video was too short."))
                    }
                }
            }
        }
        video=r;r.start()
    }
    private val videoUiTimer=object:Runnable{
        override fun run(){
            val r=video?:return;if(!r.recording())return
            val sec=r.elapsed()/1000;videoBtn?.text=String.format(Locale.US,"■ %02d:%02d",sec/60,sec%60)
            ui.postDelayed(this,250)
        }
    }
    private data class PendingTake(val notes:List<StudioData.NoteEvent>,val duration:Long,val defaultName:String)
    private var pendingTake:PendingTake?=null
    private fun captureNote(note:Int,midi:Int,strength:Float,instrument:Int){
        video?.note(note,midi,strength,instrument,monitorGain/100f)
        if(!recording)return
        val elapsed=SystemClock.uptimeMillis()-recordStart
        if(elapsed in 0..90000&&recorded.size<800)recorded.add(StudioData.NoteEvent(elapsed,note,strength,instrument,midi))
        if(elapsed>=90000||recorded.size>=800)stopRecording(true,false)
    }
    private val recordTimer=object:Runnable{
        override fun run(){
            if(!recording||destroyed)return
            val sec=(SystemClock.uptimeMillis()-recordStart)/1000
            if(sec>=90){stopRecording(true,false);return}
            recordBtn?.text=String.format(Locale.US,"Dừng %02d:%02d",sec/60,sec%60)
            ui.postDelayed(this,250)
        }
    }
    private fun toggleRecord(){
        if(recording){stopRecording(true,true);return}
        if(pendingTake!=null&&!savePendingTake(null)){toast(t("Lưu hoặc bỏ bản thu trước.","Save or discard the pending take first."));return}
        if(data.recordings().size>=30){toast(t("Hãy xóa một bản thu cũ trước.","Delete an old recording first."));return}
        recording=true;recorded.clear();recordStart=SystemClock.uptimeMillis();recordTimer.run()
    }
    private fun stopRecording(announce:Boolean,naming:Boolean){
        if(!recording)return
        recording=false;ui.removeCallbacks(recordTimer);recordBtn?.text=t("Ghi âm","Record")
        val duration=(SystemClock.uptimeMillis()-recordStart).coerceIn(1L,90000L)
        if(recorded.isEmpty()){if(announce)toast(t("Chưa có nốt để lưu.","No notes to save."));return}
        val name=t("Bản chơi ","Take ")+SimpleDateFormat("HH:mm · dd/MM",Locale.getDefault()).format(Date())
        val take=PendingTake(recorded.toList(),duration,name);recorded.clear();pendingTake=take
        if(naming&&visibleSession&&!isFinishing){
            showPanel(t("Lưu bản thu","Save recording"),t("Giữ lại đoạn đàn bạn vừa chơi.","Keep your last performance.")){c,d->
                add(c,text("${duration/1000}s · ${take.notes.size} "+t("nốt","notes"),18,CYAN,true),4)
                val input=EditText(this).apply{setText(name);setSingleLine();setTextColor(INK);setHintTextColor(MUTED);hint=t("Tên bản thu","Recording name");filters=arrayOf(InputFilter.LengthFilter(60));setSelectAllOnFocus(true)}
                section(c,t("Tên bản thu","Recording name"));add(c,input,4,52)
                val actions=row();weight(actions,button(t("Bỏ bản thu","Discard"),PANEL,PINK){pendingTake=null;d.dismiss()},0,52)
                weight(actions,button(t("Lưu thư viện","Save to library"),LIME,BG){if(savePendingTake(input.text.toString())){toast(t("Đã lưu bản chơi.","Recording saved."));d.dismiss()}else toast(t("Thư viện đã đầy.","Library is full."))},6,52);add(c,actions,12)
                d.setOnCancelListener{if(pendingTake!=null)savePendingTake(null)}
            }
        }else {
            val saved=savePendingTake(name);if(announce)toast(if(saved)t("Đã lưu bản chơi.","Recording saved.")else t("Thư viện đã đầy.","Library is full."))
        }
    }
    private fun savePendingTake(label:String?):Boolean{
        val take=pendingTake?:return true
        val name=label?.trim()?.takeIf{it.isNotEmpty()}?:take.defaultName
        val ok=data.addRecording(name,take.duration,take.notes)
        if(ok)pendingTake=null
        return ok
    }
    private fun savePreset(){
        if(engine.strings().isEmpty()){toast(t("Hãy tạo ít nhất một dây.","Create at least one string."));return}
        showPanel(t("Lưu bộ đàn","Save instrument"),t("Lưu bố cục dây và âm sắc vào thư viện.","Keep your string layout and timbre in the library.")){c,d->
            val input=EditText(this).apply{setSingleLine();setTextColor(INK);setText(t("Bộ đàn ","Instrument ")+(data.presets().size+1));setSelectAllOnFocus(true);filters=arrayOf(InputFilter.LengthFilter(32))}
            add(c,input,5,54);add(c,text("${engine.strings().size} "+t("dây","strings")+" · "+tuning.name(data.english()),12,MUTED),6)
            add(c,button(t("Lưu bộ đàn","Save instrument"),LIME,BG){
                val label=input.text.toString().trim().ifEmpty{t("Bộ đàn của tôi","My instrument")}
                if(data.addPreset(label,engine.encode(),tone,tuning)){toast(t("Đã lưu bộ đàn.","Instrument saved."));d.dismiss()}else toast(t("Thư viện đã đầy.","Library is full."))
            },12,52)
        }
    }

    override fun onWindowFocusChanged(hasFocus:Boolean){
        super.onWindowFocusChanged(hasFocus);windowFocused=hasFocus
        if(::engine.isInitialized&&::instrumentView.isInitialized){
            pending.set(null);engine.resetTracking();instrumentView.cancelInteraction();instrumentView.resetHandVisuals()
            if(hasFocus)lastDisplayed=SystemClock.uptimeMillis()
            instrumentView.invalidate()
        }
    }
    override fun onStart(){
        super.onStart();visibleSession=true;lastDisplayed=if(activeCamera)SystemClock.uptimeMillis()else 0
        ui.removeCallbacks(watchdog);ui.postDelayed(watchdog,300)
        if(waitingForPermissionSettings){waitingForPermissionSettings=false
            if(!touchOnly){if(checkSelfPermission(Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED)startModel()else switchToTouch()}
        }else if(!touchOnly&&!activeCamera&&!permissionRequestedNow&&checkSelfPermission(Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED)startModel()
    }
    override fun onStop(){
        visibleSession=false;windowFocused=false;generation++;activeCamera=false;pending.set(null);ui.removeCallbacks(watchdog)
        if(videoWaiting)cancelVideoWait();video?.stop()
        try{provider?.unbindAll()}catch(_:Exception){}
        if(::jam.isInitialized)stopJam()
        if(::sound.isInitialized)sound.pause()
        if(recording)stopRecording(false,false);if(pendingTake!=null)savePendingTake(null)
        if(sessionPlucks>0){data.addPlucks(sessionPlucks);sessionPlucks=0}
        save();engine.resetTracking();instrumentView.cancelInteraction();instrumentView.setCameraVisible(false)
        super.onStop()
    }
    override fun onDestroy(){
        destroyed=true;generation++;activeCamera=false;pending.set(null);video?.stop();sheet?.dismiss();ui.removeCallbacksAndMessages(null)
        save();try{provider?.unbindAll()}catch(_:Exception){}
        cameraWorker.execute{try{landmarker?.close()}catch(_:Exception){};landmarker=null};cameraWorker.shutdown()
        if(::sound.isInitialized)sound.release();click?.release();click=null;super.onDestroy()
    }
}
