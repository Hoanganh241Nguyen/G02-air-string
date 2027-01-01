package com.mitora.airstrings;
import java.util.*;
/** Synthetic explicit-loss drawing policy; not a measurement of real tracking. */
public final class PinchGapRegression {
 static int cases;
 static StringEngine.Point p(float x,float y){return new StringEngine.Point(x,y);}
 static StringEngine.Hand hand(float x,float y,boolean closed,String label){return new StringEngine.Hand(p(x,y+.16f),p(x+(closed?.013f:.13f),y),p(x,y),p(x,y+.045f),null,label,closed?.10f:.95f);}
 static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
 static void run(StringEngine.Mode mode,StringEngine.Sensitivity sens,int dt,int gap,boolean stillClosed,boolean otherHand){
  List<Integer> notes=new ArrayList<>();StringEngine e=new StringEngine((n,v)->notes.add(n));e.setMode(mode);e.setSensitivity(sens);
  long t=1000;
  // Establish a real draft, then move across the preview while pinched.
  for(int i=0;i<12;i++){e.update(List.of(hand(.18f,.36f,true,"Left")),t);t+=dt;}
  for(int i=0;i<20;i++){e.update(List.of(hand(.18f+.022f*i,.36f,true,"Left")),t);t+=dt;}
  check(e.drafts().size()==1,"draft setup");
  for(int i=0;i<gap;i++){e.update(otherHand?List.of(hand(.92f,.72f,false,"Right")):List.of(),t);t+=dt;}
  for(int i=0;i<12;i++){e.update(List.of(hand(.64f,.36f,stillClosed,"Left")),t);t+=dt;}
  if(stillClosed)check(e.drafts().size()==1,"short loss while still closed should retain draft");
  else check(e.drafts().isEmpty()&&e.strings().isEmpty(),"unobserved release committed ghost string: "+mode+" "+sens+" dt="+dt+" gap="+gap+" other="+otherHand);
  for(int i=0;i<12;i++){e.update(List.of(hand(.64f,.36f,false,"Left")),t);t+=dt;}
  check(e.strings().size()==(stillClosed?1:0),"release count");check(notes.isEmpty(),"no ghost note");
  // A fresh deliberate pinch and release after loss must still work exactly once.
  e.clear();for(int i=0;i<12;i++){e.update(List.of(hand(.18f,.36f,true,"Left")),t);t+=dt;}
  for(int i=0;i<20;i++){e.update(List.of(hand(.18f+.022f*i,.36f,true,"Left")),t);t+=dt;}
  for(int i=0;i<12;i++){e.update(List.of(hand(.64f,.36f,false,"Left")),t);t+=dt;}
  check(e.strings().size()==1&&notes.isEmpty(),"new intentional draw works");
  if(mode==StringEngine.Mode.STUDIO){for(int i=0;i<12;i++){e.update(List.of(hand(.40f,.22f,false,"Left")),t);t+=dt;}notes.clear();for(int i=0;i<20;i++){e.update(List.of(hand(.40f,.52f,false,"Left")),t);t+=dt;}check(notes.equals(List.of(0)),"valid post-release crossing exactly one");}
  cases++;
 }
 public static void main(String[] args){for(var mode:List.of(StringEngine.Mode.DRAW))for(var sens:StringEngine.Sensitivity.values())for(int dt:new int[]{8,16,33,50,66})for(int gap:new int[]{1,2})for(boolean closed:new boolean[]{false,true})for(boolean other:new boolean[]{false,true})run(mode,sens,dt,gap,closed,other);System.out.println("PASS pinch gap regression: "+cases+" cases");}
}
