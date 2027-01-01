package com.mitora.airstrings;
import java.util.*;
/** Synthetic touch lifecycle, including the legacy Play path used by practice. */
public final class TouchLifecycleRegression {
 static int checks;
 static StringEngine.Point p(float x,float y){return new StringEngine.Point(x,y);}
 static void check(boolean v,String msg){if(!v)throw new AssertionError(msg);checks++;}
 static StringEngine setup(List<Integer> notes,StringEngine.Mode mode,StringEngine.Sensitivity sensitivity){
  StringEngine e=new StringEngine((n,v)->notes.add(n)); e.setMode(mode);e.setSensitivity(sensitivity);e.add(p(.1f,.5f),p(.9f,.5f));return e;
 }
 static void readiness(){
  for(var s:StringEngine.Sensitivity.values()){
   List<Integer> notes=new ArrayList<>();var e=setup(notes,StringEngine.Mode.PLAY,s);
   e.tickTouch(p(.5f,.2f),0,1000);e.setPlayEnabled(false);e.setPlayEnabled(true);
   e.tickTouch(p(.5f,.3f),1,1100);e.tickTouch(p(.5f,.7f),2,1200);
   check(notes.isEmpty(),"practice swipe resumed without fresh DOWN after readiness: "+s);
   e.tickTouch(p(.5f,.2f),0,1500);e.tickTouch(p(.5f,.7f),2,1550);
   check(notes.equals(List.of(0)),"fresh practice swipe");
   e.tickTouch(p(.5f,.2f),0,1800);e.tickTouch(p(.5f,.3f),1,1840);e.tickTouch(null,3,1850);
   e.tickTouch(p(.5f,.7f),2,1900);check(notes.size()==1,"cancelled practice swipe");
   e.tickTouch(p(.5f,.2f),1,2200);e.tickTouch(p(.5f,.7f),2,2250);check(notes.size()==1,"orphan move/up ignored");
   e.tickTouch(p(.5f,.2f),0,2500);e.resetHands();e.tickTouch(p(.5f,.7f),2,2550);check(notes.size()==2,"camera reset preserves real touch");
  }
 }
 static void invalidTerminal(){
  for(var s:StringEngine.Sensitivity.values())for(var bad:Arrays.asList(null,p(Float.NaN,.4f),p(.4f,Float.POSITIVE_INFINITY))) {
   List<Integer> notes=new ArrayList<>();var e=setup(notes,StringEngine.Mode.STUDIO,s);
   e.tickStudioTouchDraw(p(.1f,.2f),0);e.tickStudioTouchDraw(p(.7f,.2f),1);e.tickStudioTouchDraw(bad,2);
   check(!e.drawing()&&e.strings().size()==1,"invalid draw release must cancel draft");
   e.tickTouch(p(.5f,.5f),0,1000);e.tickTouch(p(.5f,.5f),2,1050);check(notes.equals(List.of(0)),"touch resumes after invalid release");
   e.tickTouch(p(.5f,.5f),0,1500);e.tickTouch(bad,2,1550);e.tickTouch(p(.5f,.5f),2,1600);check(notes.size()==1,"stale tap after invalid release");
   e.tickStudioTouchDraw(p(.1f,.2f),0);e.tickStudioTouchDraw(p(.8f,.2f),2);check(e.strings().size()==2&&!e.drawing(),"fresh draw works");
   e.setMode(StringEngine.Mode.DRAW);e.tickTouch(p(.1f,.8f),0,2000);e.tickTouch(bad,2,2050);check(!e.drawing()&&e.strings().size()==2,"legacy draw cancelled");
  }
 }
 public static void main(String[] args){if(args.length==0||args[0].equals("readiness"))readiness();if(args.length==0||args[0].equals("invalid"))invalidTerminal();System.out.println("PASS touch lifecycle: "+checks+" checks");}
}
