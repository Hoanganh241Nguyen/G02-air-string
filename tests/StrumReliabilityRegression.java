package com.mitora.airstrings;
import java.util.*;
public final class StrumReliabilityRegression {
 static int c;static void ck(boolean b,String m){c++;if(!b)throw new AssertionError(m);}
 static StringEngine.Point p(float x,float y){return new StringEngine.Point(x,y);}
 static StringEngine.Hand hand(float x,float y,float ratio){return new StringEngine.Hand(p(x,y+.15f),p(x-.045f,y),p(x,y),p(x,y+.045f),null,"Left",ratio);}
 static class Rig {
  List<Integer> hits=new ArrayList<>();StringEngine e=new StringEngine((n,v)->hits.add(n));long now=1000;
  Rig(StringEngine.Mode mode,StringEngine.Sensitivity s){e.setMode(mode);e.setSensitivity(s);e.add(p(.2f,.5f),p(.8f,.5f));}
  void frame(float x,float y,long dt){now+=dt;e.update(List.of(hand(x,y,.45f)),now);}
  void loss(){now+=30;e.update(List.of(),now);}
 }
 public static void main(String[] args){
  for(var mode:List.of(StringEngine.Mode.STUDIO,StringEngine.Mode.PLAY))for(var s:StringEngine.Sensitivity.values())for(int dt:new int[]{16,33,70,130}){
   Rig r=new Rig(mode,s);r.frame(.5f,.45f,dt);r.frame(.5f,.504f,dt);ck(r.hits.equals(List.of(0)),"raw shallow intersection "+mode+" "+s);
   r.frame(.5f,.505f,dt);r.frame(.5f,.502f,dt);ck(r.hits.size()==1,"no chatter");
   r.frame(.5f,.55f,dt);r.frame(.5f,.45f,100);ck(r.hits.size()==2,"reverse rearmed");
   r=new Rig(mode,s);r.frame(.5f,.44f,dt);r.frame(.5f,.5005f,dt);ck(r.hits.isEmpty(),"tiny penetration filtered");r.frame(.5f,.504f,dt);ck(r.hits.size()==1,"pending crossing");
   r=new Rig(mode,s);r.frame(.5f,.45f,dt);r.frame(.5f,.5f,dt);r.frame(.5f,.504f,dt);ck(r.hits.size()==1,"exact-on-line sample");
   r=new Rig(mode,s);r.frame(.89f,.43f,dt);r.frame(.89f,.57f,dt);ck(r.hits.isEmpty(),"outside endpoints rejected");
   r=new Rig(mode,s);r.frame(.808f,.43f,dt);r.frame(.808f,.57f,dt);ck(r.hits.size()==1,"finite end tolerance");
   r=new Rig(mode,s);r.frame(.45f,.42f,dt);r.loss();r.frame(.45f,.58f,dt);ck(r.hits.isEmpty(),"no cross over explicit loss");
   r=new Rig(mode,s);r.e.add(p(.2f,.65f),p(.8f,.65f));r.e.add(p(.2f,.3f),p(.8f,.3f));r.frame(.5f,.22f,dt);r.frame(.5f,.75f,dt);ck(r.hits.equals(List.of(2,0,1)),"fast full hand swipe, order: "+r.hits);
  }
  System.out.println("PASS strum reliability: "+c+" assertions");
 }
}
