package com.mitora.airstrings;
import java.util.*;
/** Tests actual Kotlin StringEngine with synthetic landmarks; no device FPS or latency claim. */
public final class TwoHandDrawRegression {
 static int checks;
 static void check(boolean ok,String msg){checks++;if(!ok)throw new AssertionError(msg);}
 static StringEngine.Point p(float x,float y){return new StringEngine.Point(x,y);}
 static StringEngine.Hand hand(float x,float y,boolean pinch,String label){
  float half=pinch?.006f:.08f;
  return new StringEngine.Hand(p(x,y+.15f),p(x+half,y),p(x-half,y),p(x,y+.025f),null,label,pinch?.09f:.99f);
 }
 static void same(StringEngine.Point q,float x,float y,String msg){check(Math.abs(q.x()-x)<.001f&&Math.abs(q.y()-y)<.001f,msg);}
 static class Rig {
  final List<Integer> notes=new ArrayList<>();
  final StringEngine e=new StringEngine((n,v)->notes.add(n));long t=1000;final int dt;
  Rig(int dt,StringEngine.Sensitivity sensitivity){this.dt=dt;e.setSensitivity(sensitivity);e.setMode(StringEngine.Mode.STUDIO);}
  void send(List<StringEngine.Hand> hands){e.update(hands,t);t+=dt;}
  void pose(float ax,float ay,float bx,float by,boolean left,boolean right,int count){
   for(int j=0;j<count;j++){
    var a=hand(ax,ay,left,"Left");var b=hand(bx,by,right,"Right");
    send(j%2==0?List.of(a,b):List.of(b,a));
   }
  }
  void start(){pose(.3f,.38f,.68f,.38f,true,true,12);check(e.drawing()&&e.drafts().size()==1,"one connected draft");}
  void open(){pose(.18f,.41f,.83f,.41f,false,false,12);}
 }
 static void run(int dt,StringEngine.Sensitivity s){
  Rig r=new Rig(dt,s);var e=r.e;var tune=new Tuning(3,2,-1);e.setTuning(tune);
  for(int i=0;i<12;i++)r.send(List.of(hand(.3f,.38f,true,"Left")));
  check(!e.drawing()&&e.strings().isEmpty(),"single pinch cannot create a string");
  r.start();int startNote=e.draftPreviews().get(0).note();check(e.heldEndpoints()==2,"both pinches confirmed");
  r.pose(.16f,.32f,.84f,.44f,true,true,5);
  var d=e.draftPreviews().get(0);check(d.valid()&&d.note()<startNote,"longer string lowers the pitch");
  same(d.a(),.16f,.32f,"left endpoint independent");same(d.b(),.84f,.44f,"right endpoint independent");
  int preview=tune.midi(d.note());check(Tuning.frequencyHz(69)==440,"frequency reference");
  // A single open observation is not enough for fast samples: freeze rather than move the opening endpoint.
  r.pose(.16f,.32f,.84f,.58f,true,false,1);
  if(e.drawing()){var q=e.draftPreviews().get(0);same(q.b(),.84f,.44f,"release freezes last measured closed endpoint");}
  r.pose(.16f,.32f,.84f,.58f,true,false,12);
  check(!e.drawing()&&e.strings().size()==1&&r.notes.isEmpty(),"release one hand commits exactly one without audio");
  same(e.strings().get(0).a,.16f,.32f,"committed left equals preview");same(e.strings().get(0).b,.84f,.44f,"committed right equals preview");
  check(tune.midi(e.strings().get(0).note)==preview,"rendered pitch equals playback slot");
  r.pose(.2f,.35f,.78f,.35f,true,true,14);check(!e.drawing()&&e.strings().size()==1,"held hand cannot re-arm without both open");
  r.open();r.start();check(e.draftPreviews().get(0).note()==startNote,"same geometry same pitch, independent of count");
  // A missing observation cannot count as release, even if the hand reappears open.
  r.send(List.of(hand(.3f,.38f,true,"Left")));check(!e.drawing()&&e.strings().size()==1,"one missing hand cancels");
  r.pose(.3f,.38f,.68f,.38f,true,true,12);check(!e.drawing(),"lost draft is not resurrected");
  r.open();r.start();r.pose(.46f,.38f,.53f,.38f,true,true,8); // short, distinct wrists at threshold may cancel rather than hold
  r.pose(.46f,.38f,.53f,.38f,false,false,12);check(e.strings().size()==1,"short string rejected");
  r.open();r.start();e.resetHands();check(!e.drawing()&&e.strings().size()==1,"stale frame reset cancels");
  r.pose(.3f,.38f,.68f,.38f,true,true,12);check(!e.drawing(),"reset cannot recreate half-finished draft");
  r.open();r.start();e.setMode(StringEngine.Mode.PLAY);check(!e.drawing(),"lock cancels draft");
  r.pose(.3f,.38f,.68f,.38f,true,true,12);check(!e.drawing()&&e.strings().size()==1,"play mode cannot create");
 }
 static void touchAndPlay(){
  Rig r=new Rig(34,StringEngine.Sensitivity.FAST);var e=r.e;
  e.tickStudioTouchEndpoints(p(.2f,.4f),p(.7f,.4f),0);
  e.tickStudioTouchEndpoints(p(.1f,.5f),p(.9f,.5f),1);var d=e.draftPreviews().get(0);
  same(d.a(),.1f,.5f,"touch first endpoint");same(d.b(),.9f,.5f,"touch second endpoint");
  r.pose(.3f,.25f,.68f,.25f,true,true,12);check(e.drafts().size()==1,"camera and touch cannot create competing drafts");
  e.tickStudioTouchEndpoints(p(.1f,.5f),p(.9f,.5f),2);
  check(!e.drawing()&&e.strings().size()==1,"touch lift commits once");e.tickStudioTouchEndpoints(p(.1f,.5f),p(.9f,.5f),2);check(e.strings().size()==1,"duplicate UP ignored");
  r.open();r.notes.clear();
  for(int i=0;i<8;i++)r.send(List.of(hand(.5f,.30f,false,"Left")));
  for(int i=0;i<8;i++)r.send(List.of(hand(.5f,.65f,false,"Left")));
  check(r.notes.equals(List.of(d.note())),"single open hand can strum newly created wire");
  e.tickStudioTouchEndpoints(p(.1f,.2f),p(.8f,.2f),0);e.tickStudioTouchEndpoints(null,null,3);check(!e.drawing()&&e.strings().size()==1,"touch cancel");
  e.setPlayEnabled(false);e.tickStudioTouchEndpoints(p(.1f,.2f),p(.8f,.2f),0);e.tickStudioTouchEndpoints(p(.1f,.2f),p(.8f,.2f),2);check(e.strings().size()==2,"draw still works while audio loading");
  e.tickTouch(p(.5f,.2f),0,9000);e.tickTouch(p(.5f,.2f),2,9050);check(r.notes.size()==1,"audio gate unchanged");
  e.clear();for(int i=0;i<12;i++)check(e.add(p(.1f,.05f+i*.07f),p(.9f,.05f+i*.07f)),"fill slots");
  r.open();r.pose(.3f,.38f,.68f,.38f,true,true,12);check(!e.drawing()&&e.strings().size()==12,"max strings protected");
 }
 public static void main(String[] args){
  for(int dt:new int[]{8,16,33,50,80,130,200,260})for(var s:StringEngine.Sensitivity.values())run(dt,s);
  touchAndPlay();
  System.out.println("PASS two-hand endpoint drawing / pitch preview: "+checks+" assertions, 24 cadence/profile combinations");
 }
}
