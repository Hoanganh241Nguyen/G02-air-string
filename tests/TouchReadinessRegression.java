package com.mitora.airstrings;
import java.util.*;
/** Host test: pending touch note must be cancelled by an audio readiness transition;
 * drawing is independent of audio and must survive readiness/camera-only resets. */
public final class TouchReadinessRegression {
 static int checks;
 static void check(boolean value,String msg){if(!value)throw new AssertionError(msg);checks++;}
 static StringEngine.Point p(float x,float y){return new StringEngine.Point(x,y);}
 public static void main(String[] args){
  for(StringEngine.Sensitivity sensitivity:StringEngine.Sensitivity.values()){
   List<Integer> notes=new ArrayList<>();StringEngine e=new StringEngine((n,v)->notes.add(n));
   e.setMode(StringEngine.Mode.STUDIO);e.setSensitivity(sensitivity);e.add(p(.1f,.5f),p(.9f,.5f));
   e.tickTouch(p(.5f,.5f),0,1000);e.setPlayEnabled(false);e.setPlayEnabled(true);e.tickTouch(p(.5f,.5f),2,1200);
   check(notes.isEmpty(),sensitivity+": stale pending tap fired after audio disabled/re-enabled");
   e.tickTouch(p(.5f,.5f),0,1500);e.tickTouch(p(.5f,.5f),2,1530);check(notes.equals(List.of(0)),"fresh tap works");
   e.tickTouch(p(.5f,.3f),0,1800);e.setPlayEnabled(false);e.setPlayEnabled(true);e.tickTouch(p(.5f,.4f),1,1850);e.tickTouch(p(.5f,.7f),2,1900);check(notes.size()==1,"stale swipe must not restart mid-touch");
   e.tickTouch(p(.5f,.3f),0,2200);e.tickTouch(p(.5f,.7f),2,2250);check(notes.size()==2,"fresh swipe works");
   e.tickStudioTouchDraw(p(.1f,.2f),0);e.tickStudioTouchDraw(p(.7f,.2f),1);e.setPlayEnabled(false);e.resetHands();e.setPlayEnabled(true);
   check(e.drawing(),"audio and camera resets must preserve active touch draft");
   e.tickStudioTouchDraw(p(.8f,.2f),2);check(e.strings().size()==2&&!e.drawing()&&notes.size()==2,"draft committed exactly once, silently");
   e.tickTouch(p(.5f,.5f),0,2500);e.resetHands();e.tickTouch(p(.5f,.5f),2,2530);check(notes.size()==3,"camera-only reset preserves intentional touch tap");
  }
  System.out.println("PASS touch readiness: "+checks+" checks");
 }
}
