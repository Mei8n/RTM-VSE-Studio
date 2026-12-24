package jp.rtmvvvf;
import java.util.*;
import static jp.rtmvvvf.Dsp.*;
/** Optional headless benchmark. No audio device, GUI, OGG or game. */
public class StudioBench {
 public static void main(String[] args){
    for(int n:new int[]{1,8}){
        Dsp d=new Dsp();Input[] inputs=new Input[n];
        Config.Profile p=StudioModal.example();p.hq=false;
        for(int i=0;i<n;i++)inputs[i]=new Input(i+1,p,24+i*.12,5,.5,0,false);
        long[] cost=new long[1000];int over=0;
        for(int i=-500;i<cost.length;i++){
            long t=System.nanoTime();d.render(inputs);if(i>=0){
                cost[i]=System.nanoTime()-t;
                if(cost[i]>10000000)over++;
            }
        }
        Arrays.sort(cost);System.out.printf(Locale.ROOT,"%d voices median %.3f ms, p99 %.3f ms, max %.3f ms, over 10 ms %d/1000%n",n,cost[499]/1e6,cost[989]/1e6,cost[999]/1e6,over);
    }
 }
}
