package com.mitora.airstrings;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import javax.sound.midi.*;
public class MidiExportTest {
 public static void main(String[] args)throws Exception{
   File dir=Files.createTempDirectory("midi-qa").toFile();
   StudioData.NoteEvent old=new StudioData.NoteEvent(0,2,.7f,0);
   if(old.midi()!=64)throw new AssertionError("legacy pitch");
   StudioData.Recording take=new StudioData.Recording("midi-qa","QA",0,1500,List.of(old,new StudioData.NoteEvent(100,2,.8f,0,64),new StudioData.NoteEvent(100,2,.9f,0,64),new StudioData.NoteEvent(410,4,.5f,2,73)));
   File midi=MidiExport.render(dir,take);Sequence s=MidiSystem.getSequence(midi);if(s.getResolution()!=500)throw new AssertionError("PPQ");
   int on=0,off=0;boolean altered=false;Set<Integer> active=new HashSet<>();
   for(Track track:s.getTracks())for(int i=0;i<track.size();i++){
     MidiEvent e=track.get(i);if(e.getMessage() instanceof ShortMessage m){int id=m.getChannel()*128+m.getData1();
       if(m.getCommand()==ShortMessage.NOTE_ON&&m.getData2()>0){if(!active.add(id))throw new AssertionError("stacked note");on++;if(m.getData1()==73&&m.getChannel()==2&&e.getTick()==410)altered=true;}
       if(m.getCommand()==ShortMessage.NOTE_OFF){if(!active.remove(id))throw new AssertionError("orphan off");off++;}
     }
   }
   if(on!=3||off!=3||!altered||!active.isEmpty())throw new AssertionError("MIDI events");
   File wav=AudioExport.render(dir,take);if(wav.length()<44+44100*2*1.5)throw new AssertionError("WAV duration");
   for(File f:Objects.requireNonNull(dir.listFiles()))f.delete();dir.delete();
   System.out.println("PASS: MIDI parsed by JDK, altered pitch/channel/timestamps, deduplicated events and balanced note-off; WAV duration.");
 }
}
