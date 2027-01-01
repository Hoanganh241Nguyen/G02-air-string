package com.mitora.airstrings;
import java.util.*;
/** Host-only deterministic clock acceptance. No real-device timing is inferred. */
public final class JamClockRegression {
 static int checks;
 static void require(boolean yes,String why){if(!yes)throw new AssertionError(why);checks++;}
 static long deadline(long origin,long beat,int bpm){return origin+(beat*60000+bpm-1)/bpm;}
 public static void main(String[] args){
   long origin=10000;
   for(int bpm=50;bpm<=180;bpm++)for(int bars:new int[]{1,2,4}){
     final List<Integer> clicks=new ArrayList<>();final List<JamEngine.Event> notes=new ArrayList<>();
     JamEngine j=new JamEngine(new JamEngine.Output(){public void click(int beat){clicks.add(beat);}public void note(JamEngine.Event e){notes.add(e);}});
     j.start(origin,bpm,bars,true,true);long record=deadline(origin,4,bpm),loop=deadline(origin,4+4L*bars,bpm);
     require(j.duration()==loop-record,"recorded duration BPM="+bpm+" bars="+bars);
     for(int b=0;b<4;b++){long t=deadline(origin,b,bpm);j.advance(t);require(j.beat(t)==b,"count-in beat");}
     require(!j.record(record-1,0,60,0,.5f),"no early record");
     require(j.record(record,0,60,0,.5f),"first note at boundary");
     j.advance(record);require(j.phase()==JamEngine.Phase.RECORD,"record transition");
     require(j.record(loop-1,1,62,0,.6f),"last ms still recordable");
     require(!j.record(loop,2,64,0,.6f),"end excluded");
     for(int c=0;c<20;c++){
       long start=deadline(origin,4+4L*bars*(c+1),bpm),end=deadline(origin,4+4L*bars*(c+2),bpm);
       j.advance(start);require(j.phase()==JamEngine.Phase.LOOP&&j.beat(start)==0&&j.bar(start)==1,"loop phase stays locked to global beat");
       require(notes.size()==2*c+1&&notes.get(notes.size()-1).note()==0,"one onset per cycle");
       j.advance(Math.min(start+j.duration()-1,end-1));require(notes.size()==2*c+2&&notes.get(notes.size()-1).note()==1,"last event remains in cycle");
     }
     j.stop();j.advance(deadline(origin,1000,bpm));require(notes.size()==40&&j.canSave(),"stop keeps completed take without new notes");
   }
   JamEngine j=new JamEngine(new JamEngine.Output(){public void click(int b){}public void note(JamEngine.Event e){}});
   j.start(origin,180,4,true,false);require(j.record(deadline(origin,4,180),0,60,0,.5f),"count-in timestamp input");
   j.advance(deadline(origin,100,180));require(j.canSave(),"scheduler suspension can enter loop without losing valid recording");
   System.out.println("PASS: "+checks+" deterministic beat-clock checks, 131 tempos x 3 bar counts x 20 cycles (host only)");
 }
}
