package com.mitora.airstrings;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

public class ChordTheoryRegression {
    static int checks;
    static void check(boolean v,String why){checks++;if(!v)throw new AssertionError(why);}
    public static void main(String[] ignored){
        for(int root=0;root<12;root++)for(ChordTheory.Quality q:ChordTheory.Quality.values()){
            for(boolean low:new boolean[]{false,true})for(int inversion=0;inversion<q.size();inversion++){
                int base=(low?48:60)+root;int[] expected=q.intervals();int[] v=ChordTheory.voice(root,q,inversion,low);
                check(v.length==expected.length,"voice count");
                int previous=-1;Set<Integer> pcs=new HashSet<>();
                for(int pitch:v){
                    check(pitch>previous,"ascending");previous=pitch;pcs.add(Math.floorMod(pitch-root,12));
                    float rate=Tuning.rate(pitch,Tuning.nearestSample(pitch));
                    check(rate>=.5f&&rate<=2f,"playable pitch "+pitch);
                }
                for(int e:expected)check(pcs.contains(e),"correct pitch classes");
                check(v[0]==base+expected[inversion],"inversion bass");
                check(v[v.length-1]-v[0]<12,"close voicing");
            }
        }
        for(int key=0;key<12;key++)for(boolean minor:new boolean[]{false,true}){
            int[] scale=minor?new int[]{0,2,3,5,7,8,10}:new int[]{0,2,4,5,7,9,11};
            ChordTheory.Guide[] guides=ChordTheory.diatonic(key,minor);check(guides.length==7,"seven");
            for(int i=0;i<7;i++){
                ChordTheory.Guide g=guides[i];
                check(g.key()==(key+scale[i])%12,"root");
                for(int p:ChordTheory.voice(g.key(),g.quality(),0,false)){
                    int pc=Math.floorMod(p-key,12);
                    check(Arrays.stream(scale).anyMatch(s->s==pc),"diatonic pitch");
                }
            }
        }
        check(Arrays.equals(ChordTheory.voice(0,ChordTheory.Quality.MAJOR,0,false),new int[]{60,64,67}),"C major");
        check(Arrays.equals(ChordTheory.voice(9,ChordTheory.Quality.MIN7,2,true),new int[]{64,67,69,72}),"Am7 2nd inversion");
        check(ChordTheory.name(-1,ChordTheory.Quality.DOM7).equals("B7"),"normalize label");
        check(ChordTheory.interval(0,64).equals("3"),"interval");
        check(ChordTheory.interval(1,60).equals("7"),"negative modulo");
        System.out.println("PASS: "+checks+" chord theory checks (12 qualities, inversions, pitch range, diatonic guides)");
    }
}
