package com.mitora.airstrings;

import java.util.List;

/** Deterministic display-only tests; these do not represent camera-to-screen device latency. */
public final class LowLatencyOverlayRegression {
    static int checks;
    static void check(boolean ok,String label){checks++;if(!ok)throw new AssertionError(label);}
    static StringEngine.Point p(float x,float y){return new StringEngine.Point(x,y);}
    static StringEngine.ObservedHand hand(float x,long t){
        StringEngine.Point[] pts=new StringEngine.Point[21];
        for(int i=0;i<21;i++)pts[i]=p(x+(i%5-2)*.01f,.5f-(i/5)*.018f);
        pts[0]=p(x,.55f);pts[4]=p(x-.06f,.47f);pts[8]=p(x+.03f,.40f);pts[9]=p(x,.47f);
        return new StringEngine.ObservedHand(0,0,new StringEngine.TrackedHand(pts,pts[8],pts[4],pts[0],false,"Left",.9f,t));
    }
    public static void main(String[] args){
        for(int period:new int[]{16,33,50,80}){
            for(int delay:new int[]{0,25,60,120}){
                HandVisualFilter filter=new HandVisualFilter();
                filter.setSensitivity(StringEngine.Sensitivity.FAST);
                long t=1000L;
                filter.accept(List.of(hand(.35f,t)),t,t+delay);
                t+=period;
                filter.accept(List.of(hand(.47f,t)),t,t+delay);
                check(Math.abs(filter.pose(0).x[0]-.47f)<.0001f,"direct pose on delivery");
                filter.advance(t+delay+8);
                float at8=filter.pose(0).x[0];
                check((at8-.35f)/.12f>.88f,"fast step reaches at least 88% within next 8ms");
                filter.advance(t+delay+16);
                check(Math.abs(filter.pose(0).x[0]-.47f)<.002f,"fast step residual <.002 after 16ms");
                check(filter.pose(0).opacity>=.85f,"no flash on step");
                // Move consistently, then reverse; prediction bounded and cancelled for reversal.
                for(int i=1;i<=5;i++){t+=period;float x=.47f+i*.015f;filter.accept(List.of(hand(x,t)),t,t+delay);filter.advance(t+delay+16);check(Math.abs(filter.pose(0).x[0]-x)<.0001f,"no visual lead");}
                t+=period;filter.accept(List.of(hand(.45f,t)),t,t+delay);filter.advance(t+delay+16);
                check(Math.abs(filter.pose(0).x[0]-.45f)<.006f,"reversal cancels predictor");
                filter.clear();check(!filter.advance(t+delay+17),"lifecycle clear");
            }
        }
        System.out.println("PASS low-latency overlay: "+checks+" synthetic assertions; exact latest pose at delivery, no prediction. Not real-device latency.");
    }
}
