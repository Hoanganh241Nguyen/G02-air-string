package com.mitora.airstrings;
import java.io.*;
import java.util.*;
public class ExportTest {
 public static void main(String[] args)throws Exception{
  File dir=java.nio.file.Files.createTempDirectory("airstrings-export").toFile();
  StudioData.Recording take=new StudioData.Recording("qa-only","QA",0,700,List.of(new StudioData.NoteEvent(0,0,.6f,0),new StudioData.NoteEvent(420,4,.45f,1)));
  File wav=AudioExport.render(dir,take);
  try(RandomAccessFile f=new RandomAccessFile(wav,"r")){
   if(f.readInt()!=0x52494646)throw new AssertionError("RIFF header");
   int count=0;f.seek(44);while(f.getFilePointer()<f.length())if(f.readShort()!=0)count++;
   if(count<500||f.length()<100000)throw new AssertionError("empty render");
  }
  if(!AudioExport.render(dir,take).equals(wav))throw new AssertionError("cache");
  wav.delete();dir.delete();
  System.out.println("PASS: user-event WAV rendering, nonzero PCM, cache");
 }
}
