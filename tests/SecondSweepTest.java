package jp.rtmvvvf;
import java.util.Arrays;
import java.io.File;
import static jp.rtmvvvf.Config.*;
import static jp.rtmvvvf.AsyncTest.*;
public class SecondSweepTest {
 public static void main(String[] args)throws Exception{
    Config cfg=Config.defaults();
    Profile m=cfg.profiles.get(West.M);m.field.enabled=false; // legacy sweep regression
    Profile old=Pack.copy(m);old.sweepEnd=2330;old.lateIn=old.lateOut=0;
    Profile off=Pack.copy(m);off.lateIn=off.lateOut=0;
    Profile saved=Project.load(new File("projects","JR223-Mitsubishi-085.rtmstudio")).config.profiles.get(West.M);
    check(saved.lateIn==m.lateIn&&saved.lateOut==m.lateOut&&saved.sweepEnd==m.sweepEnd,"settings");
    for(boolean inside:new boolean[]{true,false}){
       Profile muted=Pack.copy(m);if(inside)muted.lateIn=0;else muted.lateOut=0;
       for(int n:new int[]{5,-7}){
          for(double v:new double[]{23,32,m.end(n)-1}){
            int[] a=samples(m,n,v,inside),b=samples(off,n,v,inside);
            check(Arrays.equals(b,samples(muted,n,v,inside)),"location");
            check(!Arrays.equals(a,b),"missing late layer");
            for(int sign:new int[]{-1,1}){
               double expected=m.slots*m.shaft(v)+sign*2*m.freq(v,n);
               check(Math.abs(peak(a,b,expected)-expected)<16,"pair "+n+" "+expected);
            }
          }
          check(Arrays.equals(samples(m,n,m.end(n)+3,inside),samples(old,n,m.end(n)+3,inside)),"1P");
       }
       check(Arrays.equals(samples(m,0,30,inside),samples(old,0,30,inside)),"coast");
       check(Arrays.equals(samples(m,5,8,inside),samples(old,5,8,inside)),"initial rise");
    }
    System.out.println("Mitsubishi second sweep frequencies through late async; 1P, early tone, N, listener separation OK");
 }
}
