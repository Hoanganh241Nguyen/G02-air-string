package com.mitora.airstrings;
import java.io.*;
import java.nio.file.*;
import java.util.*;
public final class ChromaticPitchRegression {
 static int checks; static void ck(boolean b,String m){checks++;if(!b)throw new AssertionError(m);}
 static StringEngine.Point p(float x,float y){return new StringEngine.Point(x,y);}
 static float length(int slot,float aspect){double m=Math.hypot(1,aspect);return (float)(m*Math.pow(.09/m,slot/26.0));}
 static StringEngine.Hand h(float x,float y,boolean pinched,String label){
  float d=pinched?.006f:.08f;
  return new StringEngine.Hand(p(x,y+.15f),p(x+d,y),p(x-d,y),p(x,y+.025f),null,label,pinched?.09f:.99f);
 }
 public static void main(String[] args)throws Exception{
  var t=Tuning.studioDefault();ck(t.scale==4&&t.pitchCount()==27,"studio default full chromatic");
  ck(Tuning.label(t.midi(17)).equals("F5"),"F5 MIDI and label");ck(Math.abs(Tuning.frequencyHz(t.midi(17))-698.456)<.001,"F5 frequency");
  for(float a:new float[]{.5f,1f,1.5f,2f,2.5f,3.5f}){
   for(int slot=0;slot<27;slot++){
    float l=length(slot,a);
    ck(t.lengthSlot(l,a)==slot,"all semitones selectable for aspect "+a+" slot "+slot);
   }
  }
  for(int k=0;k<12;k++)for(int o=-1;o<=0;o++){
   Tuning old=new Tuning(k,0,o),next=new Tuning(k,4,o);
   for(int i=0;i<12;i++)ck(old.midi(i)==next.midi(next.remapSlot(i,old)),"migration preserves pitches");
   for(int n:next.pitches())ck(Tuning.rate(n,Tuning.nearestSample(n))>=.5&&Tuning.rate(n,Tuning.nearestSample(n))<=2,"playable sample resampling");
  }
  List<Integer> hits=new ArrayList<>();
  var e=new StringEngine((n,v)->hits.add(t.midi(n)));
  e.setTuning(t);e.setAspect(2);e.setMode(StringEngine.Mode.STUDIO);
  float l=length(17,2),x=.5f-l/2,b=.5f+l/2,y=.4f;
  // Actual two-hand camera gesture through the production engine.
  long now=1000;
  for(int i=0;i<8;i++){e.update(List.of(h(x,y,true,"Left"),h(b,y,true,"Right")),now);now+=33;}
  var d=e.draftPreviews().get(0);ck(d.valid()&&d.note()==17,"camera F5 preview");
  for(int i=0;i<8;i++){e.update(List.of(h(x,y,false,"Left"),h(b,y,false,"Right")),now);now+=33;}
  ck(e.strings().size()==1&&e.strings().get(0).note==17,"camera F5 commit");
  String saved=e.encode();e.decode(saved);ck(e.strings().get(0).note==17,"recover high pitch slot");
  for(int i=0;i<3;i++){e.update(List.of(h(.5f,.3f,false,"Left")),now);now+=33;}
  for(int i=0;i<3;i++){e.update(List.of(h(.5f,.6f,false,"Left")),now);now+=33;}
  ck(hits.equals(List.of(77)),"F5 played from camera crossings: "+hits);
  e.clear();e.tickStudioTouchEndpoints(p(x,y),p(b,y),0);
  ck(e.draftPreviews().get(0).note()==17,"touch F5 preview");
  e.tickStudioTouchEndpoints(p(x,y),p(b,y),2);ck(e.strings().get(0).note==17,"touch F5 commit");
  e.clear();e.decode(".1,.2,.8,.2,8;.1,.4,.8,.4,11");
  e.remapTuning(new Tuning(),t);ck(e.strings().get(0).note==19&&e.strings().get(1).note==26,"actual migrated geometry");
  e.clear();for(int i=0;i<12;i++)ck(e.addByLength(p(.1f,.04f+i*.08f),p(.1f+l,.04f+i*.08f)),"12 wired strings");
  ck(!e.addByLength(p(.1f,.3f),p(.8f,.3f)),"pitch expansion leaves wire limit intact");
  var j=new JamEngine(new JamEngine.Output(){public void click(int b){}public void note(JamEngine.Event e){}});
  j.start(1000,120,1,true,false);ck(j.record(3000,17,77,0,.8f),"record F5 event");j.advance(5000);j.stop(5000);
  var j2=new JamEngine(new JamEngine.Output(){public void click(int b){}public void note(JamEngine.Event e){}});
  ck(j2.restoreUnsavedTake(j.encodeUnsavedTake())&&j2.events().get(0).midi()==77&&j2.events().get(0).note()==17,"restore F5 recording");
  var r=new StudioData.Recording("f5","F5",0,1000,List.of(new StudioData.NoteEvent(0,17,.8f,0,77)));
  File dir=Files.createTempDirectory("r18-f5").toFile();
  File wav=AudioExport.render(dir,r);byte[] data=Files.readAllBytes(wav.toPath());
  boolean signal=false;for(int i=44;i<data.length;i++)if(data[i]!=0){signal=true;break;}
  ck(signal,"F5 WAV export is non-silent");ck(MidiExport.render(dir,r).length()>40,"MIDI F5 export");
  for(File f:dir.listFiles())f.delete();dir.delete();
  System.out.println("PASS full chromatic F5 and upgrade: "+checks+" assertions");
 }
}
