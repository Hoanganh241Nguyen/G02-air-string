package com.mitora.airstrings;
import java.util.*;
import java.io.*;

public class EngineTest {
 static void check(boolean b,String m){if(!b)throw new AssertionError(m);}
 static StringEngine.Point p(float x,float y){return new StringEngine.Point(x,y);}
 static StringEngine.Hand hand(float x,float y,boolean pinch,String label){
  return new StringEngine.Hand(p(x,y+.21f),p(x+(pinch?.018f:.16f),y),p(x,y),p(x,y+.07f),null,label,pinch?.11f:.95f);
 }
 static int tests;
 public static void main(String[] args)throws Exception {
  List<Integer> played=new ArrayList<>();StringEngine e=new StringEngine((n,v)->{check(v>=0&&v<=1,"bounded velocity");played.add(n);});
  check(!e.add(p(.1f,.1f),p(.12f,.12f)),"reject tiny strings");tests++;
  e.update(List.of(hand(.2f,.5f,true,"Left")),1000);check(e.drafts().isEmpty(),"debounce initial pinch");
  e.update(List.of(hand(.2f,.5f,true,"Left")),1025);e.update(List.of(hand(.21f,.5f,true,"Left")),1055);
  check(e.drafts().size()==1,"pinch held starts draft");tests++;
  e.update(List.of(hand(.4f,.5f,true,"Left")),1090);e.update(List.of(hand(.58f,.5f,true,"Left")),1125);e.update(List.of(hand(.70f,.5f,true,"Left")),1160);
  e.update(List.of(hand(.70f,.5f,false,"Left")),1190);e.update(List.of(hand(.70f,.5f,false,"Left")),1240);check(e.strings().size()==1,"release commits one string");tests++;
  e.setMode(StringEngine.Mode.PLAY);
  e.update(List.of(hand(.4f,.4f,false,"Left")),1400);e.update(List.of(hand(.4f,.6f,false,"Left")),1450);check(played.equals(List.of(0)),"cross plucks");tests++;
  e.update(List.of(hand(.4f,.4f,false,"Left")),1490);check(played.size()==1,"cooldown");tests++;
  e.update(List.of(hand(.4f,.6f,false,"Left")),1600);check(played.size()==2,"later cross plucks");tests++;
  e.resetTracking();e.update(List.of(hand(.95f,.39f,false,"Left")),1800);e.update(List.of(hand(.95f,.60f,false,"Left")),1850);check(played.size()==2,"endpoint bounds");tests++;
  e.resetTracking();e.update(List.of(hand(.4f,.39f,false,"Left")),2000);e.update(List.of(),2040);e.update(List.of(hand(.4f,.61f,false,"Left")),2080);check(played.size()==2,"no cross on reacquisition");tests++;
  e.resetTracking();e.update(List.of(hand(.4f,.40f,false,"Left"),hand(.55f,.60f,false,"Right")),2200);e.update(List.of(hand(.55f,.60f,false,"Right"),hand(.4f,.40f,false,"Left")),2240);check(played.size()==2,"swapped result order safe");tests++;
  e.resetTracking();e.update(List.of(hand(.4f,.45f,false,"Left")),2400);float[] ys={.47f,.485f,.496f,.501f,.507f,.52f,.55f};for(int i=0;i<ys.length;i++)e.update(List.of(hand(.4f,ys[i],false,"Left")),2440+i*45);check(played.size()==3,"slow crossing deadband");tests++;
  e.clear();for(int i=0;i<14;i++)e.add(p(.1f,.1f),p(.9f,.1f));check(e.strings().size()==12,"cap");e.undo();check(e.strings().size()==11,"undo");tests++;
  for(int i=0;i<Layouts.TEMPLATES.length;i++){Layouts.apply(e,i);check(e.strings().size()==Layouts.TEMPLATES[i].count(),"template "+i);String serialized=e.encode();e.decode(serialized);check(e.strings().size()==Layouts.TEMPLATES[i].count(),"roundtrip "+i);}tests++;
  e.clear();e.setMode(StringEngine.Mode.DRAW);e.tickTouch(p(.1f,.5f),0,3000);e.tickTouch(p(.9f,.5f),2,3040);check(e.strings().size()==1,"draw by touch");e.setMode(StringEngine.Mode.PLAY);e.tickTouch(p(.4f,.4f),0,3200);e.tickTouch(p(.4f,.6f),1,3250);check(played.size()==4,"play by touch");e.tickTouch(p(.4f,.5f),0,3400);e.tickTouch(p(.4f,.5f),2,3420);check(played.size()==5,"touch tap plucks");tests++;
  PracticeEngine pr=new PracticeEngine(new int[]{1,3,2});check(!pr.accept(0)&&pr.misses()==1&&pr.current()==1,"wrong stays");check(pr.accept(1)&&pr.accept(3)&&pr.accept(2)&&pr.done()&&pr.accuracy()==75,"completion");tests++;
  for(int inst=0;inst<3;inst++){File f=File.createTempFile("airnote",".wav");WaveSynth.write(f,60,inst);try(RandomAccessFile r=new RandomAccessFile(f,"r")){check(r.readInt()==0x52494646,"RIFF");check(f.length()==44+(int)(WaveSynth.RATE*1.35)*2,"PCM length");}f.delete();}tests++;
  System.out.println("PASS: "+tests+" grouped cases — pinch debounce, release, crossing, cooldown, endpoint, loss, two-hand assignment, slow crossing, layouts, persistence, touch, practice, PCM.");
 }
}
