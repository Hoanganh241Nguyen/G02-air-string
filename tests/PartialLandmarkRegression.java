package com.mitora.airstrings;
import java.util.*;
/** Synthetic per-landmark loss. No assertion about camera model accuracy. */
public final class PartialLandmarkRegression {
 static int checks;
 static void check(boolean b,String m){if(!b)throw new AssertionError(m);checks++;}
 static StringEngine.Point p(float x,float y){return new StringEngine.Point(x,y);}
 static StringEngine.Hand hand(float indexY,StringEngine.Point middle){
  StringEngine.Point[] points=new StringEngine.Point[21];points[12]=middle;
  return new StringEngine.Hand(p(.42f,.79f),p(.58f,indexY),p(.42f,indexY),p(.42f,.62f),points,"Left",.95f);
 }
 static long frames(StringEngine e,long start,float indexY,StringEngine.Point middle,int count){
  for(int i=0;i<count;i++)e.update(List.of(hand(indexY,middle)),start+i*34);
  return start+count*34;
 }
 public static void main(String[] args){
  for(var mode:List.of(StringEngine.Mode.PLAY,StringEngine.Mode.STUDIO))for(var s:StringEngine.Sensitivity.values())for(var invalid:Arrays.asList(null,p(Float.NaN,.5f))){
   List<Integer> notes=new ArrayList<>();StringEngine e=new StringEngine((n,v)->notes.add(n));
   e.setMode(mode);e.setSensitivity(s);e.setTwoFingers(true);e.add(p(.1f,.5f),p(.9f,.5f));
   long t=frames(e,1000,.65f,p(.6f,.34f),5);
   t=frames(e,t,.65f,invalid,2);
   boolean cleared=e.renderHands(t-34).get(0).points()[12]==null;
   t=frames(e,t,.65f,p(.6f,.67f),6);
   check(notes.isEmpty(),mode+" "+s+": missing middle fingertip bridged into phantom pluck");
   check(cleared,"missing middle fingertip must not render stale position");
   t=frames(e,t,.65f,p(.6f,.33f),6);
   check(notes.equals(List.of(0)),"fresh middle crossing after reacquisition works");
   t=frames(e,t,.65f,invalid,6);t=frames(e,t,.33f,invalid,6);
   check(notes.equals(List.of(0,0)),"index still plays during middle landmark loss");
  }
  System.out.println("PASS partial landmark loss: "+checks+" checks");
 }
}
