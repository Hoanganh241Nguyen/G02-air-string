package com.mitora.airstrings;
import java.util.*;
/** Deterministic synthetic landmarks. Does not claim real camera recognition accuracy. */
public final class ExperienceRegression {
 static void check(boolean b,String m){if(!b)throw new AssertionError(m);}
 static StringEngine.Point p(float x,float y){return new StringEngine.Point(x,y);}
 static StringEngine.Hand h(float x,float y,boolean pinch,String label){
  return new StringEngine.Hand(p(x,y+.16f),p(x+(pinch?.013f:.13f),y),p(x,y),p(x,y+.045f),null,label,pinch?.10f:.95f);
 }
 static StringEngine instrument(List<Integer> notes){
  StringEngine e=new StringEngine((n,v)->notes.add(n));e.add(p(.10f,.50f),p(.90f,.50f));e.setMode(StringEngine.Mode.PLAY);return e;
 }
 public static void main(String[] args){
  Random random=new Random(2906);int checks=0,hit=0,expected=0,ghost=0;long start=System.nanoTime();
  List<Integer> notes=new ArrayList<>();
  for(StringEngine.Sensitivity sensitivity:StringEngine.Sensitivity.values()){
   for(int fps:new int[]{15,24,30,60})for(int j=0;j<100;j++){
    StringEngine e=instrument(notes);e.setSensitivity(sensitivity);notes.clear();long base=10000;long dt=1000/fps;
    float x=.20f+random.nextFloat()*.6f;
    boolean reverse=(j&1)==1;
    // Stable hand -> cross fully -> settle; small independent landmark noise.
    for(int i=0;i<15;i++){float frac=Math.max(0,Math.min(1,(i-3)/7f));float y=(reverse?.67f:.33f)+(reverse?-.34f:.34f)*frac+(random.nextFloat()-.5f)*.008f;e.update(List.of(h(x,y,false,"Left")),base+i*dt);}
    expected++;if(notes.size()==1)hit++;else if(notes.size()>1)ghost+=notes.size()-1;
   }
   for(int fps:new int[]{15,24,30,60})for(int j=0;j<60;j++){
    StringEngine e=instrument(notes);e.setSensitivity(sensitivity);notes.clear();long dt=1000/fps;
    for(int i=0;i<120;i++){float y=.50f+(random.nextFloat()-.5f)*sensitivity.deadband*1.25f;e.update(List.of(h(.45f,y,false,"Right")),1000+i*dt);}
    ghost+=notes.size();checks++;
   }
  }
  System.out.println("Synthetic stable-cross expected="+expected+" exactly_one="+hit+" false_extra="+ghost);
  check(hit==expected&&ghost==0,"stable crossings/noise regression");checks++;
  // Safety: loss, timestamp regression, sound gate and touch fallback.
  StringEngine e=instrument(notes);notes.clear();
  e.setPlayEnabled(false);e.tickTouch(p(.4f,.5f),0,1000);e.tickTouch(p(.4f,.6f),2,1040);check(notes.isEmpty(),"no silent-audio credit");checks++;
  e.setPlayEnabled(true);e.tickTouch(p(.4f,.5f),0,1100);check(notes.equals(List.of(0)),"first touch after sound ready");checks++;
  notes.clear();e.resetTracking();e.update(List.of(h(.4f,.3f,false,"Left")),1500);e.update(List.of(h(.4f,.7f,false,"Left")),1499);check(notes.isEmpty(),"ignore out-of-order frames");checks++;
  e.resetTracking();e.update(List.of(h(.4f,.3f,false,"Left")),2000);e.update(List.of(),2050);e.update(List.of(h(.4f,.7f,false,"Left")),2100);check(notes.isEmpty(),"no stale jump on loss");checks++;
  e.clear();e.setMode(StringEngine.Mode.DRAW);
  for(int i=0;i<4;i++)e.update(List.of(h(.2f+i*.1f,.4f,true,"Left")),3000+i*35);
  check(e.drafts().size()==1,"draft begins");check(e.expireHands(3500)&&e.drafts().isEmpty()&&e.strings().isEmpty(),"camera stalled cancels draft");checks++;
  e.update(List.of(h(.5f,.4f,false,"Left")),3600);check(e.strings().isEmpty(),"no ghost commits after stale draft");checks++;
  // Up event can be the first frame after a fast touchscreen swipe.
  e=instrument(notes);notes.clear();e.tickTouch(p(.4f,.35f),0,5000);e.tickTouch(p(.4f,.65f),2,5040);
  check(notes.equals(List.of(0)),"fast down/up swipe not dropped");checks++;
  // A reverse strum must emit notes in crossed order, not layout insertion order.
  e.clear();for(int i=0;i<3;i++)e.add(p(.12f,.40f+i*.1f),p(.88f,.40f+i*.1f));notes.clear();
  e.tickTouch(p(.5f,.68f),0,6000);e.tickTouch(p(.5f,.32f),1,6040);
  check(notes.equals(List.of(2,1,0)),"reverse strum note ordering");checks++;
  // Stress 60k frames with twelve strings, two hands and intermittent tracking loss.
  e.clear();for(int i=0;i<12;i++)e.add(p(.08f,.07f+i*.075f),p(.92f,.07f+i*.075f));e.setMode(StringEngine.Mode.PLAY);notes.clear();
  long before=System.nanoTime();
  for(int i=0;i<60000;i++){
    float y=.50f+.24f*(float)Math.sin(i*.057);List<StringEngine.Hand> in=i%61==0?List.of():List.of(h(.30f,y,false,"Left"),h(.66f,1-y,false,"Right"));
    e.update(in,10000+i*33L);
    if(notes.size()>10000)notes.clear();
  }
  double ms=(System.nanoTime()-before)/1e6;
  check(e.strings().size()==12,"stress retained geometry");checks++;
  System.out.printf(Locale.US,"Stress 60000 synthetic frames: %.2f ms total, %.4f ms/frame (host JVM; NOT Android latency).%n",ms,ms/60000);
  System.out.println("PASS: "+checks+" regression groups in "+((System.nanoTime()-start)/1000000)+" ms");
 }
}
