package com.mitora.airstrings;
import java.nio.ByteBuffer;
import java.util.List;
public class TrackingRecoveryRegression {
    static int checks=0;
    static void check(boolean v,String s){checks++;if(!v)throw new AssertionError(s);}
    public static void main(String[] args){
        for(int latency:new int[]{20,120,180,181,250,350,500,750}){
            long start=1000,end=start+latency;
            check(TrackingFramePolicy.render(end,end),"new completed result must be renderable "+latency);
            check(TrackingFramePolicy.gesture(end,start,start,true)==(latency<=350),"stale images cannot play notes "+latency);
        }
        check(!TrackingFramePolicy.render(1300,1000),"stale UI queue suppressed");
        check(!TrackingFramePolicy.gesture(1200,1100,700,true),"old sensor capture cannot cause delayed notes");
        check(TrackingFramePolicy.gesture(1200,1100,-3000,false),"uncalibrated clock only uses process time");
        RgbaPlanePacker packer=new RgbaPlanePacker();
        ByteBuffer plane=ByteBuffer.allocateDirect(24);
        for(int i=0;i<24;i++)plane.put((byte)i);plane.flip();
        ByteBuffer packed=packer.pack(plane,2,2,12,4);
        check(packed!=null&&packed.isDirect()&&packed.remaining()==16,"padded plane packed");
        for(int i=0;i<16;i++)check(packed.get(i)==(byte)(i<8?i:i+4),"RGBA byte "+i);
        check(plane.position()==0,"source unchanged");
        check(packer.pack(plane,2,2,12,4)==packed,"storage reused");
        check(packer.pack(plane,2,3,12,4)==null,"short buffer safe fallback");
        check(packer.pack(plane,2,2,12,3)==null,"bad stride safe fallback");
        HandVisualFilter visual=new HandVisualFilter();
        StringEngine.Point w=new StringEngine.Point(.3f,.5f),i=new StringEngine.Point(.4f,.35f),t=new StringEngine.Point(.2f,.4f);
        StringEngine.Hand h=new StringEngine.Hand(w,t,i,w,null,"Left",.9f);
        visual.acceptVisualOnly(List.of(h),2000);
        check(Math.abs(visual.pose(0).x[8]-.4f)<.0001f,"visual only still renders");
        check(visual.nextWakeup(2000)>60,"stationary hand not requesting 120hz render");
        check(visual.advance(2100),"hold pose for lost frame");
        visual.acceptVisualOnly(List.of(h),2300);
        check(visual.pose(0).opacity==1f,"slow frames no opacity pulsing on arrival");
        visual.advance(4000);check(visual.nextWakeup(4000)==-1,"no infinite animation");
        System.out.println("PASS TrackingRecovery: "+checks+" assertions");
    }
}
