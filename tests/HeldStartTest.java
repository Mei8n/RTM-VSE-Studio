package jp.rtmvvvf;
import static jp.rtmvvvf.Config.*;
import static jp.rtmvvvf.Dsp.*;
public class HeldStartTest {
 static void ok(boolean c){if(!c)throw new AssertionError();}
 public static void main(String[] a){
  Profile p=StudioModal.example();p.pwmEnabled=true;p.motorEnabled=false;p.sync=true;
  p.power=new Stage[]{async(0,1050,1050,0,.068,.35),async(14,1050,700,0,.35,.76),async(32,700,1800,0,.76,.92),new Stage(38,WIDE,1,.92,1),off(42)};
  p.brake=Config.copy(p.power);p.autoTop=90;
  double stop=Studio.arrival(p);ok(p.startTone==0&&p.startHoldSec==0);
  p.startHoldSec=1.4;p.startTone=1;ok(Math.abs(Studio.arrival(p)-stop-1.4)<1e-7);
  ok(Studio.velocity(p,1.3)==0&&Studio.control(p,1.3)==5);
  ok(Studio.velocity(p,1.5)>0&&Math.abs(Studio.velocity(p,Studio.arrival(p)))<1e-7);
  for(boolean h:new boolean[]{false,true}){
   p.hq=h;
   Voice v=new Voice(0);v.indoorSend=new double[N];double[] mono=new double[N],r=new double[N],s=new double[N];
   for(int k=0;k<20;k++)v.add(new Input(1,p,0,5,.65,0,true),mono,r,s);
   ok(v.held.engaged&&v.held.level>.8&&v.carrier==1050);
   v.add(new Input(1,p,1,5,.65,0,false),mono,r,s);
   ok(v.held.target>0&&v.held.target<1);
   for(int k=0;k<50;k++)v.add(new Input(1,p,2,5,.65,0,true),mono,r,s);
   ok(!v.held.active());
   for(double speed:new double[]{14,31.99,32,32.01,37.99}){
    v.add(new Input(1,p,speed,5,.65,0,true),mono,r,s);
    ok(Math.abs(v.carrier-p.carrier(speed,5))<1e-6);
   }
   for(int n:new int[]{0,-7}){v.add(new Input(1,p,0,n,.65,0,true),mono,r,s);ok(!v.held.engaged);}
   p.startTone=0;v.add(new Input(1,p,0,5,.65,0,true),mono,r,s);ok(!v.held.engaged);p.startTone=1;
   p.pwmEnabled=false;v.add(new Input(1,p,0,5,.65,0,true),mono,r,s);ok(!v.held.engaged);p.pwmEnabled=true;
  }
  System.out.println("Held start + live carrier + stop/mute: OK");
 }
}
