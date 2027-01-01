package com.mitora.airstrings;
import java.util.*;
/** Host-only checks of versioned draft round trips, validation and no auto-play. */
public class JamDraftRegression {
 static int checks, outputs;
 static void require(boolean ok,String why){if(!ok)throw new AssertionError(why);checks++;}
 static long at(long o,int b,int bpm){return o+(b*60000L+bpm-1)/bpm;}
 static JamEngine fresh(){return new JamEngine(new JamEngine.Output(){public void click(int b){outputs++;}public void note(JamEngine.Event e){outputs++;}});}
 public static void main(String[] args){
  for(int bpm=50;bpm<=180;bpm++)for(int bars:new int[]{1,2,4}){
   long o=1000,r=at(o,4,bpm),end=at(o,4+4*bars,bpm);JamEngine j=fresh();j.start(o,bpm,bars,true,false);
   require(j.record(r,0,61,1,.1f)&&j.record(end-1,11,85,2,1f),"capture boundaries");
   require(j.encodeUnsavedTake().isEmpty(),"partial not saved");j.stop(end);
   String payload=j.encodeUnsavedTake();JamEngine restored=fresh();int before=outputs;
   require(restored.restoreUnsavedTake(payload),"restore");require(restored.phase()==JamEngine.Phase.IDLE&&restored.hasUnsavedTake(),"idle unsaved");
   require(restored.events().equals(j.events())&&restored.bpm()==bpm&&restored.duration()==j.duration(),"exact notes tempo duration");
   restored.advance(end+10000);require(outputs==before,"never auto-play");require(!restored.start(end+1,100,1,true,false),"protect restored work");
   require(!restored.restoreUnsavedTake(payload),"cannot overwrite existing");restored.markSaved();require(restored.encodeUnsavedTake().isEmpty(),"saved removed from draft");
   require(restored.discardTake()&&restored.encodeUnsavedTake().isEmpty(),"discard clears");
  }
  String valid="J1,120,1;0,0,60,0,0.7";
  for(String bad:new String[]{null,"","J2,120,1;0,0,60,0,0.7","J1,49,1;0,0,60,0,0.7","J1,181,1;0,0,60,0,0.7","J1,120,3;0,0,60,0,0.7","J1,120,1","J1,120,1;","J1,120,1;-1,0,60,0,0.7","J1,120,1;2000,0,60,0,0.7","J1,120,1;0,27,60,0,0.7","J1,120,1;0,0,128,0,0.7","J1,120,1;0,0,60,3,0.7","J1,120,1;0,0,60,0,NaN","J1,120,1;0,0,60,0,Infinity","J1,120,1;0,0,60,0,0.01",valid+";",valid+";2,0,60,0,.7;1,0,60,0,.7","x".repeat(32769),"J1,120,1"+";0,0,60,0,.7".repeat(257)}){
    JamEngine j=fresh();require(!j.restoreUnsavedTake(bad)&&!j.canSave()&&j.phase()==JamEngine.Phase.IDLE,"invalid leaves empty");require(j.restoreUnsavedTake(valid),"valid after invalid");
  }
  System.out.println("PASS: "+checks+" draft codec and recovery checks");
 }
}
