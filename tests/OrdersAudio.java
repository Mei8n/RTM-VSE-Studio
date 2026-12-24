package jp.rtmvvvf;
import static jp.rtmvvvf.Config.*;
import static jp.rtmvvvf.Dsp.*;
import java.util.*;
import java.io.*;
public class OrdersAudio {
    public static void main(String[] args)throws Exception{
        Config c=Config.defaults();StudioPresets.install(c);
        if(args.length==0){
            for(int j=0;j<5;j++){
                Profile p=c.profiles.get(StudioPresets.names[j]);
                for(boolean inside:new boolean[]{true,false}){
                    Dsp d=new Dsp();d.bed=new Bed();
                    try(FileOutputStream out=new FileOutputStream(StudioPresets.key[j]+(inside?"i":"o")+".pcm")){
                        for(int i=0;i<(int)(100*(Studio.length(p)+1.6));i++){
                            double sec=i*.01;
                            d.render(new Input[]{new Input(1,p,Studio.velocity(p,sec),Studio.control(p,sec),.65,0,inside)});
                            out.write(d.pcm);
                        }
                    }
                }
            }
        }else{
            for(int num:new int[]{1,8}){
                Dsp d=new Dsp();Input[] x=new Input[num];
                long[] tt=new long[2000];long sum=0;int over=0;
                for(int i=-500;i<tt.length;i++){
                    for(int a=0;a<num;a++){
                        Profile p=c.profiles.get(StudioPresets.names[a%5]);
                        x[a]=new Input(a+1,p,Math.abs(i)*.026*(1-a*.016),5,.15,0,a==0);
                    }
                    long t=System.nanoTime();d.render(x);t=System.nanoTime()-t;
                    if(i>=0){sum+=t;tt[i]=t;if(t>10000000)over++;}
                }
                Arrays.sort(tt);
                System.out.printf(Locale.ROOT,"%d voices mean %.3f ms p99 %.3f ms max %.3f ms >10ms %d/%d%n",num,sum/2e9,tt[1980]/1e6,tt[1999]/1e6,over,tt.length);
            }
        }
    }
}
