package jp.rtmvvvf;
import java.io.*;
import java.util.*;
import static jp.rtmvvvf.Config.*;
import static jp.rtmvvvf.Dsp.*;
public class AsyncTest {
 static void check(boolean ok,String desc){if(!ok)throw new AssertionError(desc);}
 static int[] samples(Profile p,int notch,double speed,boolean inside){
   Dsp d=new Dsp();Input[] inputs={new Input(1,p,speed,notch,.65,0,inside)};
   int[] a=new int[12000];
   for(int j=-20;j<25;j++){
     d.render(inputs);
     if(j>=0)for(int i=0;i<N;i++)a[j*N+i]=(short)((d.pcm[i*4]&255)|(d.pcm[i*4+1]<<8));
   }
   return a;
 }
 static double peak(int[] x,int[] y,double expected){
   double best=0,at=0;
   for(int f=(int)expected-35;f<expected+35;f++){
     double a=0,b=0;
     for(int j=0;j<x.length;j++){double t=TAU*f*j/SR;
       a+=Math.sin(t)*(x[j]-y[j]);b+=Math.cos(t)*(x[j]-y[j]);}
     if(a*a+b*b>best){best=a*a+b*b;at=f;}
   }
   return at;
 }
 static void run(Profile p){
   p=Pack.copy(p);p.field.enabled=false; // exercise the retained pre-0.8.4 path
   Profile off=Pack.copy(p);off.sweepIn=off.sweepOut=0;
   for(int n:new int[]{5,-7})for(boolean inside:new boolean[]{true,false}){
      for(double v:new double[]{8,14}){
         int[] a=samples(p,n,v,inside),b=samples(off,n,v,inside);
         double expected=p.shaft(v)*p.sweepOrder;
         check(Math.abs(peak(a,b,expected)-expected)<12,"order "+v+" "+expected);
      }
      Profile same=Pack.copy(p);if(inside)same.sweepOut=0;else same.sweepIn=0;
      check(Arrays.equals(samples(p,n,10,inside),samples(same,n,10,inside)),"listener");
   }
   for(double v:new double[]{10,29,86}){
     if(p.pulses(v,5)!=0)check(Arrays.equals(samples(p,5,v,false),samples(off,5,v,false)),"sync");
     check(Arrays.equals(samples(p,0,v,false),samples(off,0,v,false)),"coast");
   }
 }
 public static void main(String[] args)throws Exception{
   Config c=Config.defaults();int count=0;
   for(Profile p:c.profiles.values())if(p.pwmEnabled){
     check(p.sweepIn>0&&p.sweepOut>0,"missing sweep");
     count++;
   }
   Profile q=c.profiles.get("fixed");
   run(q);q.gears(19,87,920);run(q);
   run(c.profiles.get(West.T));run(c.profiles.get(West.M));run(c.profiles.get(JR223));
   System.out.println(count+" PWM templates; shaft order, listener isolation, both directions, sync/coast OK");
   for(String s:args){
      Project doc=Project.load(new File(s));Profile p=doc.config.profiles.get(doc.config.defaultProfile);
      System.out.println(doc.config.defaultProfile+" "+p.sweepIn+" "+p.sweepOut+" "+p.sweepOrder);
      check(p.sweepIn>0&&p.sweepOut>0,"old defaults");run(p);
   }
   for(String id:new String[]{"jr225_toyo","jr223_m2","jr223_h3"}){
      File f=new File("examples/"+id+"_ogg.zip");
      {DriveTest.js(f,id,true);System.out.println(id+" JS OK");}
   }
 }
}
