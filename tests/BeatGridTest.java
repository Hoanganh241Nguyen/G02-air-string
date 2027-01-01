package com.mitora.airstrings;
import java.nio.*;
import java.util.Arrays;

public final class BeatGridTest {
    private static int checks;
    private static void require(boolean ok,String why){checks++;if(!ok)throw new AssertionError(why);}
    public static void main(String[] unused){
        BeatGrid g=new BeatGrid(); require(!g.hasHits()&&g.bpm()==100,"blank default");
        for(int lane=0;lane<4;lane++)for(int step=0;step<16;step++)require(g.toggle(lane,step),"toggle on");
        require(g.count()==64,"all hits");g.toggleMute(2);require(!g.audible(2,3)&&g.active(2,3),"mute does not discard hits");g.tempo(137);
        BeatGrid restored=new BeatGrid();require(restored.restore(g.encode())&&restored.encode().equals(g.encode()),"roundtrip");
        String key=restored.encode();
        for(String invalid:new String[]{null,"","BG2,100,0,0,0,0,0","BG1,49,0,0,0,0,0","BG1,181,0,0,0,0,0","BG1,100,ff,0,0,0,0","BG1,100,0,10000,0,0,0","BG1,100,0,0,-1,0,0","BG1,100,0,0,0,0","BG1,100,0,0,0,0,0,1","BG1,100,0,    ,0,0,0"})require(!restored.restore(invalid)&&restored.encode().equals(key),"transactional invalid");
        require(!restored.toggle(-1,20)&&!restored.toggleMute(4),"safe bounds");
        restored.clear();require(!restored.hasHits()&&restored.muted(2)&&restored.bpm()==137,"clear preserves controls");
        restored.reset();require(restored.encode().equals("BG1,100,0,0,0,0,0"),"reset");
        for(int bpm=50;bpm<=180;bpm++){
            BeatGrid.Clock c=new BeatGrid.Clock();long start=120000;
            c.play(start,bpm);require(c.tick(start-1)==null,"not early");
            for(int step=0;step<16*30;step++){
                long due=start+(step*15000L+bpm-1)/bpm;
                require(c.nextDeadline()==due,"rational deadline");
                BeatGrid.Tick t=c.tick(due);require(t!=null&&t.step()==step%16&&t.audible(),"tick correct "+bpm+" "+step);
                require(c.tick(due)==null,"no duplicate");
            }
            c.pause();require(c.tick(start+999999)==null,"pause emits none");
            c.play(start+1000000,bpm);require(c.tick(start+1000000).step()==0,"resume next");
        }
        BeatGrid.Clock c=new BeatGrid.Clock();c.play(100,100);require(c.tick(100).step()==0,"start");
        require(!c.tick(1050).audible(),"stale hit skipped");require(c.tick(1050)==null,"skip no burst");
        c.tempo(1070,120);long due=c.nextDeadline();require(due>=1070,"new tempo keeps next deadline");
        require(c.tick(due).step()==7,"tempo keeps next step");c.pause();c.play(5000,120);require(c.tick(5000).step()==8,"pause resumes next");
        c.restart();c.play(7000,120);require(c.tick(7000).step()==0,"restart");
        byte[][] waves=new byte[4][];
        for(int lane=0;lane<4;lane++){
            byte[] wav=waves[lane]=BeatGrid.hitWav(lane);
            require(new String(wav,0,4,java.nio.charset.StandardCharsets.US_ASCII).equals("RIFF"),"RIFF");
            ByteBuffer b=ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN);require(b.getInt(4)==wav.length-8&&b.getInt(40)==wav.length-44,"length");
            require(b.getInt(24)==BeatGrid.SAMPLE_RATE&&b.getShort(34)==16,"PCM");
            int peak=0;for(int i=44;i<wav.length;i+=2)peak=Math.max(peak,Math.abs((int)b.getShort(i)));
            require(peak>3000&&peak<32767&&b.getShort(44)==0&&b.getShort(wav.length-2)==0,"nonzero bounded faded hit");
            require(Arrays.equals(wav,BeatGrid.hitWav(lane)),"deterministic");
            for(int other=0;other<lane;other++)require(!Arrays.equals(wav,waves[other]),"separate timbres");
        }
        System.out.println("PASS: "+checks+" Beat Lab pattern, mute, persistence, rational clock and isolated PCM checks (host only)");
    }
}
