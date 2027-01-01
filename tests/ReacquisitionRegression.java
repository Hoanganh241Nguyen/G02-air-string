package com.mitora.airstrings;
import java.util.*;
/** Lab 01 gap sweep adapted to the production engine; explicit full-hand loss. */
public final class ReacquisitionRegression {
 static int cases;
 static StringEngine.Point p(float x,float y){return new StringEngine.Point(x,y);}
 static StringEngine.Hand hand(float y,boolean middle){float indexY=middle?.65f:y;StringEngine.Point[] a=new StringEngine.Point[21];a[12]=p(.6f,middle?y:.65f);return new StringEngine.Hand(p(.4f,.8f),p(.4f,indexY),p(.6f,indexY),p(.4f,.6f),a,"Left",.95f);}
 static void run(StringEngine.Mode m,StringEngine.Sensitivity s,int step,int gap,int sign,boolean middle,float amplitude){
  List<Integer> notes=new ArrayList<>();StringEngine e=new StringEngine((n,v)->notes.add(n));e.setMode(m);e.setSensitivity(s);e.setTwoFingers(middle);e.add(p(.1f,.5f),p(.9f,.5f));
  long t=1000;float start=.5f+sign*amplitude,end=.5f-sign*.018f;
  for(int i=0;i<12;i++){e.update(List.of(hand(start,middle)),t);t+=step;}
  for(int i=0;i<gap;i++){e.update(List.of(),t);t+=step;}
  for(int i=0;i<12;i++){e.update(List.of(hand(end,middle)),t);t+=step;}
  if(!notes.isEmpty())throw new AssertionError("phantom after loss: "+m+" "+s+" step="+step+" gap="+gap+" sign="+sign+" middle="+middle+" amplitude="+amplitude+" notes="+notes);
  for(int i=0;i<24;i++){e.update(List.of(hand(start,middle)),t);t+=step;}
  if(!notes.equals(List.of(0)))throw new AssertionError("expected exactly one valid crossing: "+m+" "+s+" step="+step+" gap="+gap+" sign="+sign+" middle="+middle+" amplitude="+amplitude+" notes="+notes);
  cases++;
 }
 public static void main(String[] args){for(var m:List.of(StringEngine.Mode.STUDIO,StringEngine.Mode.PLAY))for(var s:StringEngine.Sensitivity.values())for(int step:new int[]{8,16,33,50,66})for(int sign:new int[]{-1,1})for(boolean middle:new boolean[]{false,true})for(float amplitude:new float[]{.12f,.45f})for(int gap:new int[]{1,2,3,6,10})run(m,s,step,gap,sign,middle,amplitude);System.out.println("PASS reacquisition sweep: "+cases+" cases");}
}
