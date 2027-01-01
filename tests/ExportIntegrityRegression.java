package com.mitora.airstrings;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import javax.sound.midi.*;
public final class ExportIntegrityRegression {
 static int checks;
 static void require(boolean yes,String why){if(!yes)throw new AssertionError(why);checks++;}
 static StudioData.Recording take(String id,long duration,long noteTime){return new StudioData.Recording(id,"QA",0,duration,List.of(new StudioData.NoteEvent(noteTime,0,.7f,0,60)));}
 public static void main(String[] args)throws Exception{
  File dir=Files.createTempDirectory("export-integrity").toFile();
  try{
   for(long duration:new long[]{1000,2000,5333,19200}){
    Sequence s=MidiSystem.getSequence(MidiExport.render(dir,take("rest"+duration,duration,0)));
    require(s.getTickLength()==duration,"MIDI trailing rest lost: expected "+duration+" got "+s.getTickLength());
   }
   Sequence tail=MidiSystem.getSequence(MidiExport.render(dir,take("tail",1000,999)));
   require(tail.getTickLength()==1239,"late note-off must not be truncated");
   StudioData.Recording r=take("cache",1600,400);
   File wav=AudioExport.render(dir,r);byte[] valid=Files.readAllBytes(wav.toPath());
   require(valid.length>44,"valid WAV");
   for(int mode=0;mode<5;mode++){
    byte[] bad=valid.clone();
    switch(mode){case 0: bad[0]=0;break;case 1: bad=Arrays.copyOf(bad,100);break;case 2: bad[40]=0;bad[41]=0;bad[42]=0;bad[43]=0;break;case 3: bad[24]=0;bad[25]=0;break;case 4: bad=Arrays.copyOf(bad,bad.length+2);break;}
    Files.write(wav.toPath(),bad);
    require(Arrays.equals(valid,Files.readAllBytes(AudioExport.render(dir,r).toPath())),"invalid WAV cache reused mode="+mode);
   }
   require(Arrays.equals(valid,Files.readAllBytes(AudioExport.render(dir,r).toPath())),"valid cached output preserved");
  }finally{for(File f:Objects.requireNonNull(dir.listFiles()))f.delete();dir.delete();}
  System.out.println("PASS: "+checks+" MIDI duration and WAV cache integrity assertions (host)");
 }
}
