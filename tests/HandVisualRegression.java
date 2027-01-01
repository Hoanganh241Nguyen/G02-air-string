package com.mitora.airstrings;
import java.util.*;
public final class HandVisualRegression {
    static int checks;
    static void check(boolean condition,String desc){checks++;if(!condition)throw new AssertionError(desc);}
    static StringEngine.Point point(float x,float y){return new StringEngine.Point(x,y);}
    static StringEngine.Hand real(float x,float y,boolean missing,String label){
        StringEngine.Point w=point(x,y), thumb=point(x-.06f,y-.08f), index=point(x+.03f,y-.12f),mid=point(x,y-.08f);
        StringEngine.Point[] a=new StringEngine.Point[21];
        for(int i=0;i<21;i++)a[i]=point(x+(i%5-2)*.013f,y-(i/5)*.022f);
        a[0]=w;a[4]=thumb;a[8]=index;a[9]=mid;if(missing)a[12]=null;
        return new StringEngine.Hand(w,thumb,index,mid,a,label,.9f);
    }
    static StringEngine.ObservedHand synthetic(int slot,int revision,float x,float y,boolean missing,long capture,String label){
        StringEngine.Hand h=real(x,y,missing,label);
        return new StringEngine.ObservedHand(slot,revision,new StringEngine.TrackedHand(h.landmarks(),h.index(),h.thumb(),h.wrist(),false,label,.9f,capture));
    }
    static void send(HandVisualFilter f,int slot,int revision,float x,boolean missing,long capture,long arrival){f.accept(List.of(synthetic(slot,revision,x,.55f,missing,capture,"Left")),capture,arrival);}
    public static void main(String[] args){
        // Different inference latencies cannot prematurely expire a freshly delivered frame.
        for(int period:new int[]{16,20,33,50,80,100,130,150,180})
            for(int delay:new int[]{0,30,75,120,170,250}){
                HandVisualFilter f=new HandVisualFilter();long start=1000+delay;
                for(int i=0;i<35;i++){
                    long at=start+i*period;send(f,0,0,.45f,false,1000+i*period,at);
                    for(long tick=at;tick<at+period;tick+=8){
                        check(f.advance(tick),"active between results");check(f.pose(0).opacity>=.849f,"brightness must not pulse due to inference delay");
                    }
                }
            }
        HandVisualFilter f=new HandVisualFilter();send(f,1,0,.66f,false,100,200);
        f.advance(260);check(!f.pose(0).present()&&f.pose(1).present(),"stable slot color remains #1");
        f.accept(List.of(),140,270);f.advance(300);check(f.pose(1).opacity>.99f,"one dropped hand result retains display");
        send(f,1,0,.68f,true,160,310);check(f.pose(1).alpha(12)>.95f,"optional landmark dropout does not blink");
        float before=f.pose(1).x[8];send(f,1,0,.75f,false,210,360);float first=f.pose(1).x[8];check(first>before&&Math.abs(first-.78f)<.0001f,"new input updates exactly on arrival");
        f.advance(376);check(Math.abs(f.pose(1).x[8]-first)<.0001f,"no delayed vsync interpolation");
        f.advance(430);check(Math.abs(f.pose(1).x[8]-.78f)<.012f,"fast enough to converge");
        send(f,1,1,.75f,false,260,435);check(f.pose(1).opacity>.98f,"nearby engine re-arm does not flash");
        long fadeAt=435+f.pose(1).holdMs()+90;f.advance(fadeAt);check(f.pose(1).opacity>.35f&&f.pose(1).opacity<.65f,"smooth midpoint fade");float faded=f.pose(1).opacity;
        f.advance(fadeAt+50);check(f.pose(1).opacity<faded,"fade monotonic");
        f.advance(1000);check(!f.pose(1).present()&&!f.advance(1016),"long lost hand fully removed; no render loop");
        send(f,0,0,.25f,false,800,1100);send(f,0,1,.85f,false,830,1133);check(Math.abs(f.pose(0).x[0]-.85f)<.001f,"different hand never glides across stage");
        send(f,0,2,.2f,false,820,1150);check(Math.abs(f.pose(0).x[0]-.85f)<.001f,"out of order capture ignored");
        f.clear();check(!f.advance(1151),"camera/focus switch clears visual poses");
        // Real gesture engine misses must immediately re-arm sound even while rendered pose remains.
        int[] plucks={0};StringEngine e=new StringEngine((n,v)->plucks[0]++);e.setMode(StringEngine.Mode.STUDIO);e.add(point(.1f,.5f),point(.9f,.5f));
        long c=2000;f.clear();
        e.update(List.of(real(.45f,.48f,false,"Left")),c);f.accept(e.observedHands(c),c,c+120);
        e.update(List.of(),c+35);f.accept(e.observedHands(c+35),c+35,c+155);check(e.observedHands(c+35).isEmpty(),"empty inference produces no fresh engine observations");
        check(f.advance(c+170),"still renders held visual");
        e.update(List.of(real(.45f,.75f,false,"Left")),c+70);f.accept(e.observedHands(c+70),c+70,c+190);
        check(plucks[0]==0,"visual dropout/reacquisition must not synthesize notes");
        check(e.observedHands(c+70).size()==1,"valid observation");
        e.resetHands();f.clear();check(!f.advance(c+200),"reset isolation");
        System.out.println("PASS HandVisualFilter: "+checks+" checks (synthetic latency, cadence, fade, slot, opt joints, no ghost plucks)");
    }
}
