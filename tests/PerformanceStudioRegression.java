package com.mitora.airstrings;
public class PerformanceStudioRegression {
  static int checks; static void check(boolean v){checks++;if(!v)throw new AssertionError("check "+checks);}
  static boolean near(float a,float b){return Math.abs(a-b)<.00001;}
  public static void main(String[] args){
    LayoutHistory h=new LayoutHistory(3);h.reset("");check(!h.canUndo()&&!h.canRedo());h.record("A");h.record("A");h.record("B");h.record("C");h.record("D");
    check("C".equals(h.undo()));check("B".equals(h.undo()));check("A".equals(h.undo()));check(h.undo()==null);
    check("B".equals(h.redo()));h.record("new");check(!h.canRedo());check("B".equals(h.undo()));check("new".equals(h.redo()));h.reset("orig");check(!h.canUndo());
    StringEngine e=new StringEngine((n,v)->{});Layouts.apply(e,0);String original=e.encode();h.reset(original);Layouts.apply(e,3);String alternate=e.encode();h.record(alternate);e.clear();h.record(e.encode());
    e.decode(h.undo());check(e.encode().equals(alternate));e.decode(h.undo());check(e.encode().equals(original));e.decode(h.redo());check(e.encode().equals(alternate));e.decode(h.redo());check(e.strings().isEmpty());
    for(int n=0;n<=100;n++){float v=n/100f; for(int i=0;i<3;i++){float vel=PerformanceSettings.velocity(v,i);check(vel>=.1f&&vel<=1f);}
      for(int p=-100;p<=100;p++){float pan=p/100f;float l=PerformanceSettings.channel(v,.8f,pan,true),r=PerformanceSettings.channel(v,.8f,pan,false);check(l>=0&&l<=.8f&&r>=0&&r<=.8f);if(p==0)check(near(l,r));if(p==-100)check(near(r,0));if(p==100)check(near(l,0));}}
    check(near(PerformanceSettings.channel(Float.NaN,.5f,0,true),0));check(PerformanceSettings.velocity(.5f,1)>.5f);check(PerformanceSettings.velocity(.5f,2)<.5f);
    System.out.println("PASS performance settings / layout history: "+checks+" checks");
  }
}
