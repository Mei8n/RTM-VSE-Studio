package jp.rtmvvvf;
import java.util.*;
import static jp.rtmvvvf.Config.*;
import static jp.rtmvvvf.Dsp.*;
import javax.swing.*;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import java.io.*;

public class CommonTest {
 static void check(boolean x,String n){if(!x)throw new AssertionError(n);}
 static double energy(byte[] arr){
   double total=0;
   for(int k=0;k<arr.length;k+=2){
      int val=(arr[k]&255)+arr[k+1]*256;total+=(double)val*val;
   }
   return total/(arr.length/2)/1073741824.;
 }
 static byte[] sweep(Profile p,double lo,double hi,int n,int blocks){
   Dsp d=new Dsp();byte[] z=new byte[blocks*4*N];
   for(int i=-45;i<blocks;i++){
     double v=lo+(hi-lo)*Math.max(0,i)/blocks;
     d.render(new Input[]{new Input(1,p,v,n,.65,0,true)});
     if(i>=0)System.arraycopy(d.pcm,0,z,i*4*N,4*N);
   }
   return z;
 }
 static void change(Profile p,double v,double end,int before,int after){
   Profile q=Pack.copy(p);for(Stage t:q.power)if(t.mode==before)t.mode=after;
   int size=(int)((end-v)/p.accel*100)+1;
   byte[] a=sweep(p,v,end,5,size),b=sweep(q,v,end,5,size);
   double x=energy(a),y=energy(b);
   check(x>1e-10&&y>1e-10&&!Arrays.equals(a,b),"no change");
   double ab=0;for(int i=0;i<a.length;i+=2)ab+=((a[i]&255)+256*a[i+1])*(double)((b[i]&255)+256*b[i+1]);
   double rho=ab/(a.length/2)/1073741824./Math.sqrt(x*y);
   System.out.printf(Locale.ROOT,"cabin %.2f..%.2f km/h %d->%d P, %.2f -> %.2f dBFS, change %+.2f dB, correlation %.3f%n",v,end,before,after,10*Math.log10(x),10*Math.log10(y),10*Math.log10(y/x),rho);
 }
 static void bench(Profile[] all,int count,boolean hq){
    for(Profile p:all)p.hq=hq;
    Dsp d=new Dsp();Input[] x=new Input[count];long[] a=new long[2000];long sum=0;int over=0;
    for(int k=-500;k<a.length;k++){
     for(int i=0;i<count;i++){
       Profile p=all[i%all.length];
       x[i]=new Input(i+1,p,Math.abs(k)*.04*(1-i*.019),5,.15,0,i==0);
     }
     long t=System.nanoTime();d.render(x);t=System.nanoTime()-t;
     if(k>=0){a[k]=t;sum+=t;if(t>10000000)over++;}
    }
    Arrays.sort(a);
    System.out.printf(Locale.ROOT,"%d voices %dx mean %.3f ms p99 %.3f ms max %.3f ms >10 ms %d/2000%n",count,hq?8:4,sum/2e9,a[1979]/1e6,a[1999]/1e6,over);
 }
 static void ui()throws Exception{
   SwingUtilities.invokeAndWait(()->{
    for(Object k:new ArrayList<Object>(UIManager.getDefaults().keySet()))if(k.toString().endsWith(".font"))UIManager.put(k,new javax.swing.plaf.FontUIResource("Dialog",java.awt.Font.PLAIN,14));
    Studio s=new Studio();
    try{
     StudioModal page=(StudioModal)s.tabs.getComponentAt(23);
     StudioVehicle vehicle=(StudioVehicle)s.tabs.getComponentAt(24);
     for(String v:CommonRun.keys){
       Project t=Project.load(new File("out/u_"+v.toLowerCase(Locale.ROOT)+".rtmstudio"));s.projects.install(t,null);
       check(s.current.modal.enabled&&s.tabs.getSelectedIndex()==24&&!s.tabs.isEnabledAt(22),"load");
       check(s.current.modal.vehicle&&vehicle.enable.isSelected(),"vehicle loaded");
       vehicle.enable.doClick(0);check(!s.current.modal.vehicle&&s.current.modal.enabled,"compat");
       vehicle.enable.doClick(0);check(s.current.modal.vehicle&&s.current.modal.enabled,"vehicle");
     }
     s.profile.setSelectedItem(StudioModal.NAME);page.on.doClick(0);check(!s.current.modal.enabled&&s.tabs.isEnabledAt(22),"off");
     page.on.doClick(0);check(s.current.modal.enabled,"on");s.tabs.setSelectedIndex(24);s.refresh();
     s.setSize(s.getPreferredSize());StudioTest.layout(s);
     BufferedImage shot=new BufferedImage(s.getWidth(),s.getHeight(),BufferedImage.TYPE_INT_RGB);
     s.printAll(shot.createGraphics());ImageIO.write(shot,"png",new File("logs/common.png"));
     System.out.println("8 GUI projects opened, vehicle and modal toggles OK");
    }catch(Exception e){throw new RuntimeException(e);}finally{s.clock.stop();}
   });
 }
 public static void main(String[] args)throws Exception{
    Profile[] all=CommonRun.profiles();
    if(args.length>0){bench(all,1,false);bench(all,8,false);bench(all,8,true);return;}
    ui();Profile p=all[0];
    for(Profile a:all){
       Profile q=Pack.copy(a);
       q.orders=Pack.copy(Config.defaults().profiles.get("GTO-45")).orders;
       q.orders.enabled=true;Orders.Line line=new Orders.Line();line.solo=true;line.hit=5;
       q.orders.lines=new Orders.Line[]{line};q.orders.original=q.orders.originalBrake=0;
       q.orders.peaks=new Orders.Peak[]{new Orders.Peak()};
       q.check();check(Arrays.equals(sweep(a,0,80,5,260),sweep(q,0,80,5,260)),"order leakage");
    }
    System.out.println("8 sweeps bit identical even with a forced solo, resonance, attack and original=0 in order table");
    change(all[1],8.15,19.48,15,21);change(all[2],23.30,28.60,9,15);change(all[5],13.56,24.84,15,21);
    byte[] r=sweep(p,1,77,5,140);
    for(int i=0;i<7;i++){
       Profile q=Pack.copy(p);
       switch(i){
       case 0:q.field.zr+=4;break;case 1:q.field.zs-=2;break;case 2:q.poles=6;break;
       case 3:q.ratio+=1;break;case 4:q.modal.diameter+=50;break;
       case 5:q.modal.stiffness+=.25;break;case 6:q.power[0].hzA+=100;break;}
       q.check();check(!Arrays.equals(r,sweep(q,1,77,5,140)),"parameter "+i);
    }
    System.out.println("Rotor, stator, poles, gearing, diameter, stiffness and carrier sensitivity OK");
    for(boolean hq:new boolean[]{false,true}){
     for(int m:new int[]{0,45,27,21,17,15,11,9,7,5,3,WIDE,H3,H3T,H1,1}){
      Profile q=Pack.copy(p);q.hq=hq;
      if(m==1)q.power[6].from=48;
      else q.power[3].mode=m;
      double v=m==1?62:26;
      q.check();double e=energy(sweep(q,v,v,5,30));check(e>1e-9&&e<.36,"energy "+m);
     }
     Dsp d=new Dsp();Profile q=Pack.copy(p);q.hq=hq;
     for(int i=0;i<150;i++)d.render(new Input[]{new Input(1,q,i*.43,5,.65,0,false)});
     for(int i=0;i<125;i++)d.render(NONE);check(energy(d.pcm)==0,"tail");
    }
    System.out.println("16 modes x 4x/8x non-silent, bounded and stop OK");
    Random r0=new Random(20261223);
    for(int n=0;n<24;n++){
       Profile a=Pack.copy(all[6]);a.gears(13,65+r0.nextInt(55),760+r0.nextInt(170));
       a.poles=2+2*r0.nextInt(4);a.field.zr=24+r0.nextInt(34);a.field.zs=24+6*r0.nextInt(7);
       a.power[0].hzA=210+r0.nextInt(1900);a.power[0].hzB=280+r0.nextInt(1400);
       a.power[1].mode=r0.nextInt(15)*2+9;a.power[2].mode=5+2*r0.nextInt(6);
       a.brake=copy(a.power);a.threeLevel=n%2==0;a.hq=n%3==0;a.check();
       for(int dir:new int[]{5,-7}){double y=energy(sweep(a,3,79,dir,105));check(y>1e-8&&y<.36,"random "+n);}
    }
    System.out.println("24 randomized 2L/3L configurations x P/B non-silent and bounded");
 }
}
