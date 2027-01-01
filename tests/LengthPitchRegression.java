package com.mitora.airstrings;
import java.util.*;
public final class LengthPitchRegression {
 static int c; static void ck(boolean b,String m){c++;if(!b)throw new AssertionError(m);}
 static StringEngine.Point p(float x,float y){return new StringEngine.Point(x,y);}
 public static void main(String[] args){
  for(int scale=0;scale<6;scale++)for(int key=0;key<12;key++)for(float a:new float[]{.5f,1f,2f,3f}){
   var t=new Tuning(key,scale,0);int prev=t.pitchCount();
   for(int j=9;j<=100;j++){int n=t.lengthSlot(j/100f,a);ck(n<=prev,"monotonic");prev=n;}
   ck(t.lengthSlot(.12f,a)>t.lengthSlot(.8f,a),"short higher");
  }
  var e=new StringEngine((n,v)->{});e.setAspect(2);e.setMode(StringEngine.Mode.STUDIO);
  ck(e.lengthNote(p(.2f,.2f),p(.8f,.2f))==e.lengthNote(p(.2f,.2f),p(.2f,.5f)),"metric correct for rectangular view");
  e.tickStudioTouchEndpoints(p(.2f,.2f),p(.8f,.2f),0);
  var d=e.draftPreviews().get(0);
  e.tickStudioTouchEndpoints(p(.2f,.2f),p(.8f,.2f),2);
  ck(e.strings().get(0).note==d.note(),"commit actual preview");
  e.addByLength(p(.2f,.4f),p(.8f,.4f));ck(e.strings().get(1).note==d.note(),"same length same pitch");
  var encoded=e.encode();e.decode(encoded);ck(e.encode().equals(encoded),"persist exact pitch");
  e.decode(".2,.2,.8,.2;.2,.4,.8,.4");ck(e.strings().get(1).note==1,"legacy layout readable");
  e.retuneByLength();ck(e.strings().get(0).note==e.strings().get(1).note,"retune same length");
  e.clear();e.addByLength(p(.2f,.2f),p(.35f,.2f));e.addByLength(p(.1f,.3f),p(.9f,.3f));ck(e.strings().get(0).note>e.strings().get(1).note,"creation order irrelevant");
  System.out.println("PASS length pitch: "+c+" assertions");
 }
}
