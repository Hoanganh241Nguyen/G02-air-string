package com.mitora.airstrings;
/** A user stopping at the end of a completed capture must not need a UI ticker to preserve it. */
public final class JamStopBoundaryRegression {
 static int checks,outputs;
 static void require(boolean ok,String why){if(!ok)throw new AssertionError(why);checks++;}
 static long at(long o,int b,int bpm){return o+(b*60000L+bpm-1)/bpm;}
 static JamEngine fresh(){return new JamEngine(new JamEngine.Output(){public void click(int b){outputs++;}public void note(JamEngine.Event e){outputs++;}});}
 public static void main(String[] args){
  for(int bpm:new int[]{50,100,180})for(int bars:new int[]{1,2,4})for(boolean ticked:new boolean[]{false,true})for(int delta:new int[]{-1,0,1}){
    long o=1000,r=at(o,4,bpm),end=at(o,4+4*bars,bpm);JamEngine j=fresh();j.start(o,bpm,bars,true,true);if(ticked)j.advance(r);require(j.record(r,2,64,1,.7f),"capture");
    int before=outputs;j.stop(end+delta);
    require(j.phase()==JamEngine.Phase.IDLE,"stop state");require(outputs==before,"no click or note on stop");
    require(j.canSave()==(delta>=0),"completed capture at boundary is saveable independently of ticker");
    j.advance(end+1000);require(outputs==before,"no delayed output");
    if(delta>=0)require(j.hasUnsavedTake()&&!j.start(end+2000,bpm,bars,true,false),"boundary take protected");
  }
  System.out.println("PASS: "+checks+" stop-boundary checks");
 }
}
