package com.mitora.airstrings;
import java.util.*;
/** New Studio input contract: both hands (camera) or two independent pointers (touch). */
public final class UnifiedStudioTest {
 static int checks;
 static void check(boolean ok,String msg){checks++;if(!ok)throw new AssertionError(msg);}
 static StringEngine.Point p(float x,float y){return new StringEngine.Point(x,y);}
 public static void main(String[] args){
  List<Integer> notes=new ArrayList<>();var e=new StringEngine((n,v)->notes.add(n));e.setMode(StringEngine.Mode.STUDIO);
  e.tickTouch(p(.2f,.4f),0,1000);
  e.tickStudioTouchEndpoints(p(.25f,.50f),p(.55f,.50f),0);
  e.tickStudioTouchEndpoints(p(.15f,.50f),p(.85f,.50f),1);
  check(e.draftPreviews().size()==1,"preview");int pitch=e.draftPreviews().get(0).note();
  e.tickStudioTouchEndpoints(p(.15f,.50f),p(.85f,.50f),2);
  check(e.strings().size()==1&&!e.drawing()&&notes.isEmpty(),"two endpoint draw without stray sound");
  e.tickTouch(p(.5f,.5f),0,1300);e.tickTouch(p(.5f,.5f),2,1350);
  check(notes.equals(List.of(pitch)),"single touch tap");
  e.tickTouch(p(.5f,.3f),0,1600);e.tickTouch(p(.5f,.7f),2,1650);
  check(notes.equals(List.of(pitch,pitch)),"single touch swipe");
  e.tickStudioTouchEndpoints(p(.1f,.2f),p(.8f,.2f),0);e.tickStudioTouchEndpoints(null,null,3);
  check(!e.drawing()&&e.strings().size()==1,"touch cancellation");
  e.setPlayEnabled(false);e.tickStudioTouchEndpoints(p(.1f,.25f),p(.82f,.25f),0);e.tickStudioTouchEndpoints(p(.1f,.25f),p(.82f,.25f),2);
  check(e.strings().size()==2,"drawing when sound not ready");
  e.tickTouch(p(.5f,.25f),0,2000);e.tickTouch(p(.5f,.25f),2,2050);check(notes.size()==2,"audio gate");
  System.out.println("PASS unified studio: "+checks+" checks; camera pair scenarios covered in TwoHandDrawRegression");
 }
}
