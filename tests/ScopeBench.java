package jp.rtmvvvf;
import java.awt.*;
import java.awt.image.*;
import java.util.*;
public class ScopeBench {
 public static void main(String[] args){
   Config.Profile p=Config.defaults().profiles.get("fixed");
   Monitor m=new Monitor();m.setSize(900,506);
   BufferedImage b=new BufferedImage(900,506,BufferedImage.TYPE_INT_RGB);
   Graphics2D g=b.createGraphics();
   Dsp d=new Dsp();d.trace=m.trace;
   for(double speed:new double[]{4.7,5,7}){
     Dsp.Input[] f={new Dsp.Input(1,p,speed,5,.65,0,true)};
     for(int i=0;i<80;i++)d.render(f);
     long[] times=new long[120];long sum=0;
     for(int i=-25;i<times.length;i++){
       for(int j=0;j<3;j++)d.render(f);
       long start=System.nanoTime();
       m.update(p,"fixed",speed,5,true,true);m.printAll(g);
       if(i>=0){times[i]=System.nanoTime()-start;sum+=times[i];}
     }
     Arrays.sort(times);
     System.out.printf(Locale.ROOT,"fixed %.1f km/h, %.1f ms window, median %.3f ms, p95 %.3f ms, mean %.3f ms%n",speed,2000/m.trace.hz,times[60]/1e6,times[114]/1e6,sum/120e6);
   }g.dispose();
 }
}
