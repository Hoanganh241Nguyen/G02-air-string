package com.mitora.airstrings;
import java.util.*;
/** Integration of the camera-boundary decoder and actual production engine; mapper is synthetic. */
public final class HandFrameRegression {
 static int cases;
 static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);cases++;}
 static float[] raw(float indexY,float middleY){float[] a=new float[42];for(int i=0;i<21;i++){a[2*i]=400;a[2*i+1]=600;}a[1]=800;a[8]=400;a[9]=indexY*1000;a[16]=600;a[17]=indexY*1000;a[24]=600;a[25]=middleY*1000;return a;}
 static StringEngine.Hand decode(float[] a,boolean mirror){return HandFrame.decode(a,1000,1000,"Left",.95f,xy->{for(int i=0;i<xy.length;i+=2){if(!Float.isFinite(xy[i])||!Float.isFinite(xy[i+1]))throw new AssertionError("nonfinite mapper input");if(mirror)xy[i]=1000-xy[i];}});}
 static long frames(StringEngine e,long time,float indexY,float midY,boolean mirror){for(int j=0;j<6;j++){StringEngine.Hand h=decode(raw(indexY,midY),mirror);if(h==null)throw new AssertionError("valid core rejected");e.update(List.of(h),time);time+=34;}return time;}
 public static void main(String[] args){
  for(boolean mirror:new boolean[]{false,true})for(int joint=0;joint<21;joint++)for(float bad:new float[]{Float.NaN,Float.POSITIVE_INFINITY,Float.NEGATIVE_INFINITY}){
   float[] a=raw(.65f,.34f);a[joint*2]=bad;float[] original=a.clone();StringEngine.Hand h=decode(a,mirror);
   boolean core=joint==0||joint==4||joint==8||joint==9;
   check(core?h==null:h!=null&&h.landmarks()[joint]==null,"core/optional handling "+joint);
   check(Arrays.equals(a,original),"raw frame mutated");
   if(!core)check(Math.abs(h.index().x()-(mirror?.4f:.6f))<.0001f,"finite point mapping");
  }
  for(boolean mirror:new boolean[]{false,true})for(var mode:List.of(StringEngine.Mode.STUDIO,StringEngine.Mode.PLAY))for(var sensitivity:StringEngine.Sensitivity.values()){
   List<Integer> notes=new ArrayList<>();StringEngine e=new StringEngine((n,v)->notes.add(n));e.setMode(mode);e.setSensitivity(sensitivity);e.setTwoFingers(true);e.add(new StringEngine.Point(.1f,.5f),new StringEngine.Point(.9f,.5f));
   long t=frames(e,1000,.65f,.34f,mirror);t=frames(e,t,.65f,Float.NaN,mirror);
   check(e.renderHands(t-34).get(0).points()[12]==null,"invalid middle overlay");
   t=frames(e,t,.65f,.67f,mirror);check(notes.isEmpty(),"reacquire middle no ghost");
   t=frames(e,t,.65f,.34f,mirror);check(notes.equals(List.of(0)),"one intentional middle note");
   t=frames(e,t,.65f,Float.NaN,mirror);t=frames(e,t,.34f,Float.NaN,mirror);check(notes.equals(List.of(0,0)),"index stays playable");
  }
  check(HandFrame.decode(null,1000,1000,"",0,x->{})==null,"null frame");
  check(HandFrame.decode(new float[42],0,1000,"",0,x->{})==null,"zero dimension");
  check(HandFrame.decode(raw(.65f,.34f),1000,1000,"",0,x->x[16]=Float.NaN)==null,"mapped core invalid");
  System.out.println("PASS camera-frame bridge: "+cases+" assertions");
 }
}
