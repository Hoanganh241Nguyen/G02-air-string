package com.mitora.airstrings;
public final class HeroSizingRegression {
 public static void main(String[] args){
   int checks=0;
   for(int width=0;width<=2160;width++){
     int copy=HeroSizing.copyWidth(width);
     if(copy<0||copy>width||Math.abs(copy-width*.56f)>.51f)throw new AssertionError("copy width "+width);
     checks++;
   }
   for(int minimum : new int[]{0,96,180,188,360,540,564})
    for(int text : new int[]{0,64,100,180,188,210,400,1000}){
      int h=HeroSizing.height(minimum,text);
      if(h!=Math.max(minimum,text))throw new AssertionError("height "+h);
      checks++;
    }
   System.out.println("PASS HeroSizing: "+checks+" checks (pure measurement policy, not device rendering)");
 }
}
