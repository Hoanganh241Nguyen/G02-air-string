package com.mitora.airstrings

import kotlin.math.*

class JamEngine(private val output:Output) {
    enum class Phase{IDLE,COUNT_IN,RECORD,LOOP,CLICK}
    data class Event(val offset:Long,val note:Int,val midi:Int,val instrument:Int,val velocity:Float){fun offset()=offset;fun note()=note;fun midi()=midi;fun instrument()=instrument;fun velocity()=velocity}
    interface Output{fun click(beat:Int);fun note(event:Event)}
    private val notes=ArrayList<Event>();private var state=Phase.IDLE
    private var origin=0L;private var recordStart=0L;private var loopStart=0L;private var beatIndex=0L;private var cycle=0L
    private var cursor=0;private var tempo=100;private var barCount=2;private var audible=true;private var complete=false;private var saved=false
    fun phase()=state;fun bpm()=tempo;fun beatMs()=(60000.0/tempo).roundToLong()
    private fun deadline(beat:Long)=origin+(beat*60000L+tempo-1)/tempo
    private fun beatAt(now:Long)=max(0L,now-origin)*tempo/60000L
    fun duration()=deadline(4+4L*barCount)-deadline(4)
    fun canSave()=complete&&notes.isNotEmpty()
    fun events():List<Event> = notes.toList()
    fun hasUnsavedTake()=canSave()&&!saved
    fun markSaved(){if(canSave())saved=true}
    fun discardTake():Boolean{if(state!=Phase.IDLE)return false;clear();return true}
    fun encodeUnsavedTake():String{if(!hasUnsavedTake())return "";return buildString{append("J1,").append(tempo).append(',').append(barCount);notes.forEach{append(';').append(it.offset).append(',').append(it.note).append(',').append(it.midi).append(',').append(it.instrument).append(',').append(it.velocity)}}}
    fun restoreUnsavedTake(raw:String?):Boolean{
        if(state!=Phase.IDLE||notes.isNotEmpty()||raw.isNullOrEmpty()||raw.length>32768)return false
        try{
            val rows=raw.split(';');val header=rows[0].split(',')
            if(header.size!=3||header[0]!="J1"||rows.size !in 2..257)return false
            val bpm=header[1].toInt();val length=header[2].toInt()
            if(bpm !in 50..180||length !in listOf(1,2,4))return false
            val span=((4+4L*length)*60000+bpm-1)/bpm-(4*60000L+bpm-1)/bpm
            val restored=ArrayList<Event>();var last=-1L
            for(i in 1 until rows.size){
                val v=rows[i].split(',');if(v.size!=5)return false
                val offset=v[0].toLong();val note=v[1].toInt();val midi=v[2].toInt();val instrument=v[3].toInt();val velocity=v[4].toFloat()
                if(offset<0||offset<last||offset>=span||note !in 0 until Tuning.MAX_PITCH_SLOTS||midi !in 0..127||instrument !in 0..2||!velocity.isFinite()||velocity !in .1f..1f)return false
                restored.add(Event(offset,note,midi,instrument,velocity));last=offset
            }
            clear();tempo=bpm;barCount=length;origin=0;notes.addAll(restored);complete=true;return true
        }catch(_:NumberFormatException){return false}
    }
    fun start(time:Long,bpm:Int,bars:Int,loop:Boolean,audible:Boolean):Boolean{
        if(hasUnsavedTake())return false;clear();tempo=bpm.coerceIn(50,180);barCount=if(bars==1||bars==4)bars else 2;this.audible=audible
        origin=time;beatIndex=-1
        if(loop){notes.clear();complete=false;recordStart=deadline(4);loopStart=deadline(4+4L*barCount);state=Phase.COUNT_IN}else state=Phase.CLICK
        return true
    }
    fun stop(){state=Phase.IDLE;cursor=0;cycle=0}
    fun stop(now:Long){if((state==Phase.COUNT_IN||state==Phase.RECORD)&&now>=loopStart&&notes.isNotEmpty())complete=true;stop()}
    fun clear(){stop();notes.clear();complete=false;saved=false}
    fun beat(now:Long)=(beatAt(now)%4).toInt()
    fun bar(now:Long)=when(state){Phase.COUNT_IN->0;Phase.CLICK->1;else->(max(0L,beatAt(now)-4)/4%barCount).toInt()+1}
    fun record(now:Long,note:Int,midi:Int,instrument:Int,velocity:Float):Boolean{
        if((state!=Phase.COUNT_IN&&state!=Phase.RECORD)||now<recordStart||now>=loopStart||notes.size>=256)return false
        if(note !in 0 until Tuning.MAX_PITCH_SLOTS||midi !in 0..127||instrument !in 0..2||!velocity.isFinite())return false
        val off=now-recordStart;if(notes.isNotEmpty()&&off<notes.last().offset)return false
        notes.add(Event(off,note,midi,instrument,velocity.coerceIn(.1f,1f)));return true
    }
    fun advance(now:Long){
        if(state==Phase.IDLE||now<origin)return
        val b=beatAt(now)
        if(b>beatIndex){beatIndex=b;if(audible&&now-deadline(b)<=85)output.click((b%4).toInt())}
        if(state==Phase.COUNT_IN&&now>=recordStart)state=Phase.RECORD
        if(state==Phase.RECORD&&now>=loopStart){if(notes.isEmpty()){stop();return};state=Phase.LOOP;complete=true;cycle=0;cursor=0}
        if(state!=Phase.LOOP)return
        val beats=4L*barCount;val current=(b-4-beats)/beats
        if(current>cycle){cycle=current;cursor=0}
        val first=4+beats*(cycle+1);val cycleStart=deadline(first);val cycleLength=deadline(first+beats)-cycleStart;val relative=now-cycleStart
        while(cursor<notes.size){val e=notes[cursor];val offset=min(e.offset,cycleLength-1);if(offset>relative)break;cursor++;if(relative-offset<=85)output.note(e)}
    }
}
