package com.mitora.airstrings;
import java.util.*;
public class ProductExpansionTest {
 static int count;
 static void check(boolean b,String message){if(!b)throw new AssertionError(message);count++;}
 public static void main(String[] args){
   Tuning standard=new Tuning();check(Arrays.equals(standard.pitches(),StringEngine.MIDI),"legacy tuning");
   for(int key=0;key<12;key++)for(int scale=0;scale<Tuning.VI.length;scale++)for(int octave=-1;octave<=0;octave++){
     Tuning t=new Tuning(key,scale,octave);int previous=-1;
     for(int midi:t.pitches()){check(midi>previous,"strict ascent");previous=midi;
       float r=Tuning.rate(midi,Tuning.nearestSample(midi));check(r>=.5f&&r<=2f,"SoundPool playback range");check(!Tuning.label(midi).isEmpty(),"label");}
   }
   List<Integer> clicks=new ArrayList<>();List<JamEngine.Event> played=new ArrayList<>();
   JamEngine j=new JamEngine(new JamEngine.Output(){public void click(int b){clicks.add(b);}public void note(JamEngine.Event e){played.add(e);}});
   j.start(1000,120,1,true,true);
   check(j.phase()==JamEngine.Phase.COUNT_IN&&!j.record(1500,1,62,0,.5f),"count-in ignores strikes");
   j.advance(1000);j.advance(1500);j.advance(2000);j.advance(2500);check(clicks.equals(List.of(0,1,2,3)),"count-in clicks");
   check(j.record(3000,0,61,1,.8f),"first boundary strike even before advance");
   j.advance(3000);check(j.phase()==JamEngine.Phase.RECORD,"record starts");
   check(j.record(3500,3,67,2,.7f),"record second");check(!j.record(3499,2,64,0,.6f),"out-of-order input");
   check(!j.record(5000,0,60,0,.4f),"end excluded");
   j.advance(5000);check(j.phase()==JamEngine.Phase.LOOP&&j.canSave(),"playback begins");check(played.size()==1&&played.get(0).midi()==61&&played.get(0).instrument()==1,"pitch and timbre preserved");
   j.advance(5000);check(played.size()==1,"no duplicate tick");
   j.advance(5500);check(played.size()==2,"second event");
   check(!j.record(5600,2,64,0,.5f),"loop never self-records");j.advance(7000);check(played.size()==3,"repeat begins");
   j.advance(7500);check(played.size()==4,"repeat event");
   j.advance(20000);check(played.size()==4,"no late burst");
   j.stop();check(j.canSave()&&j.events().size()==2,"save after stop");j.advance(21000);check(played.size()==4,"stop silence");
   j.markSaved();j.start(22000,100,2,false,false);check(j.phase()==JamEngine.Phase.CLICK&&!j.canSave(),"new metronome clears explicitly saved old take");int n=clicks.size();j.advance(22000);check(clicks.size()==n,"silent visual beat");
   j.start(30000,180,1,true,false);j.advance(30000+(8*60000L+179)/180);check(j.phase()==JamEngine.Phase.IDLE&&!j.canSave(),"empty loop stops");
   for(int i=0;i<Layouts.TEMPLATES.length;i++){StringEngine engine=new StringEngine((a,b)->{});Layouts.apply(engine,i);check(engine.strings().size()==Layouts.TEMPLATES[i].count(),"layout "+i);}
   for(PracticeEngine.Drill d:PracticeEngine.DRILLS){PracticeEngine p=new PracticeEngine(d.targets());for(int target:d.targets()){check(target>=0&&target<6,"target valid");check(p.accept(target),"exercise");}check(p.done()&&p.accuracy()==100,"completion");}
   System.out.println("PASS: "+count+" expansion checks (tuning, looper, layouts, drills).");
 }
}
