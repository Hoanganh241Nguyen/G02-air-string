package com.mitora.airstrings;
/** Synthetic host checks for losing a completed unsaved loop. */
public final class JamProtectionRegression {
 static int checks,outputs;
 static void require(boolean ok,String msg){if(!ok)throw new AssertionError(msg);checks++;}
 static long at(long origin,int beat,int bpm){return origin+(beat*60000L+bpm-1)/bpm;}
 static JamEngine fresh(){return new JamEngine(new JamEngine.Output(){public void click(int b){outputs++;}public void note(JamEngine.Event e){outputs++;}});}
 public static void main(String[] args){
  for(int bpm:new int[]{50,100,180})for(int bars:new int[]{1,2,4})for(boolean nextLoop:new boolean[]{false,true}){
   JamEngine j=fresh();long o=1000,r=at(o,4,bpm),end=at(o,4+4*bars,bpm);
   j.start(o,bpm,bars,true,false);require(j.record(r,2,64,1,.7f),"record");j.advance(end);j.stop();
   require(j.canSave(),"completed take available");var previous=j.events();long duration=j.duration();
   require(!j.start(end+10,123,2,nextLoop,false),"reject replacement");
   require(j.canSave()&&j.events().equals(previous)&&j.duration()==duration&&j.bpm()==bpm&&j.phase()==JamEngine.Phase.IDLE,"starting another session must not erase unsaved take");
   require(j.hasUnsavedTake(),"failed or not attempted save stays pending");
   j.markSaved();require(!j.hasUnsavedTake()&&j.canSave(),"saved take still exportable");
   require(j.start(end+11,123,2,nextLoop,false)&&!j.canSave(),"saved take can be replaced");
   j=fresh();j.start(o,bpm,bars,true,false);j.record(r,2,64,1,.7f);j.advance(end);
   require(!j.discardTake()&&j.hasUnsavedTake(),"cannot discard active take");j.stop();
   require(j.discardTake()&&!j.canSave(),"explicit idle discard");
   require(j.start(end+11,123,2,nextLoop,false),"new session after discard");
  }
  System.out.println("PASS: "+checks+" loop protection checks");
 }
}
