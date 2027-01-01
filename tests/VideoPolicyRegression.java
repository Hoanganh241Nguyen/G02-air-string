package com.mitora.airstrings;
import java.io.*;
import java.nio.file.*;
import java.util.*;
public final class VideoPolicyRegression {
 static int c;static void ck(boolean b,String m){c++;if(!b)throw new AssertionError(m);}
 public static void main(String[] args)throws Exception{
  for(int w:new int[]{320,540,720,1080,1440,1600,2160})for(int h:new int[]{300,640,720,1280,1920,2560,3120}){
   var s=VideoPolicy.size(w,h);
   ck(s.getWidth()<=540&&s.getHeight()<=960&&s.getWidth()>0&&s.getHeight()>0,"bounded dimensions");
   ck(s.getWidth()%2==0&&s.getHeight()%2==0,"codec aligned");
   ck(Math.abs(((double)s.getWidth()/s.getHeight())/((double)w/h)-1)<.04,"retain aspect");
  }
  long previous=-1;
  for(int t=0;t<90000;t+=41){long p=VideoPolicy.timestampUs(1000,1000+t,previous);ck(p>previous,"monotonic");previous=p;}
  ck(VideoPolicy.timestampUs(1000,1000,previous)>previous,"duplicate clock monotonic");
  ck(VideoPolicy.durationMs(89999999)==90000,"maximum duration");
  ck(VideoPolicy.pcmSamples(1000)==44100&&VideoPolicy.pcmSamples(90000)==3969000,"PCM duration");
  File dir=Files.createTempDirectory("video-policy").toFile();
  File v1=new File(dir,VideoPolicy.clipName(1000,1500,"abc"));Files.write(v1.toPath(),new byte[]{1});
  File v2=new File(dir,VideoPolicy.clipName(2000,3000,"def"));Files.write(v2.toPath(),new byte[]{1,2});
  Files.write(new File(dir,".unfinished.part").toPath(),new byte[]{1});
  Files.write(new File(dir,"airstrings-video-9999-0-abc.mp4").toPath(),new byte[]{1});
  new File(dir,"airstrings-video-9999-1500-abc.mp4").createNewFile();
  var clips=VideoPolicy.clips(dir);ck(clips.size()==2,"only finalized nonempty valid clips");
  ck(clips.get(0).getDate()==2000&&clips.get(1).getDuration()==1500,"recent order and duration");
  File wav=AudioExport.render(dir,new StudioData.Recording("video-audio","video",0,2000,List.of(new StudioData.NoteEvent(350,17,.5f,0,77))));
  byte[] bytes=Files.readAllBytes(wav.toPath());int onset=44+350*44100/1000*2;
  boolean before=false,after=false;for(int i=44;i<onset;i++)if(bytes[i]!=0){before=true;break;}
  for(int i=onset;i<bytes.length;i++)if(bytes[i]!=0){after=true;break;}
  ck(!before&&after,"video soundtrack note at exact offset");
  File silent=AudioExport.render(dir,new StudioData.Recording("video-silent","",0,1000,List.of()));
  byte[] silence=Files.readAllBytes(silent.toPath());boolean signal=false;for(int i=44;i<silence.length;i++)if(silence[i]!=0){signal=true;break;}
  ck(!signal,"silent clip PCM");
  for(var f:dir.listFiles())f.delete();dir.delete();
  System.out.println("PASS video geometry, monotonic timeline, clip listing and soundtrack: "+c+" assertions (host only)");
 }
}
