package jp.rtmvvvf;
import static jp.rtmvvvf.Config.*;
import static jp.rtmvvvf.Dsp.*;
import javax.swing.*;
public class RevisionTest {
    static void ok(boolean x,String msg){if(!x)throw new AssertionError(msg);}
    static void eq(double x,double y){ok(Math.abs(x-y)<1e-6,x+" != "+y);}
    static void trip(){
        Studio s=new Studio();s.clock.stop();
        s.projects.install(new Project(Project.blank()),null);
        s.easy.preset();s.easy.apply();s.snapshot();
        s.cycle.setSelected(true);s.playing=true;
        double stop=Studio.arrival(s.current);
        s.t=stop-.01;s.last=System.nanoTime()-50000000;s.refresh();
        for(int i=0;i<10;i++)s.refresh();
        ok(!s.playing&&s.velocity==0&&s.notch.getSelectedIndex()==5&&s.t==stop,"arrival");
        s.play.doClick(0);ok(s.playing&&s.t<.2&&s.notch.getSelectedIndex()==0,"restart");
        s.play.doClick(0);
    }
    static void block(Voice v,Profile p,double speed){
        v.add(new Input(3,p,speed,5,.5,0,false),new double[N],new double[N],new double[N]);
        eq(v.frequency,p.freq(speed,5));
    }
    public static void main(String[] args)throws Exception{
        SwingUtilities.invokeAndWait(RevisionTest::trip);
        Profile p=StudioModal.example();p.ripple=0;p.sync=true;p.motorEnabled=false;
        p.power=new Stage[]{async(0,500,500,0,.05,.2),async(10,1053.8,1053.8,0,.2,.5),new Stage(20,9,1,.5,.7),off(60)};
        for(boolean hi:new boolean[]{false,true}){
            p.hq=hi;Voice v=new Voice(0);v.indoorSend=new double[N];
            block(v,p,9);eq(v.carrier,500);double phase=v.car;
            block(v,p,11);eq(v.carrier,1053.8);eq(v.car,(phase+10.538)%1);
            for(int i=0;i<3;i++){block(v,p,21);eq(v.carrier,1053.8);}
            for(int i=0;i<35;i++)block(v,p,22);
            eq(v.bodyQ.room.rt60,p.modal.rt60);eq(v.bodyQ.room.hall,p.modal.hall);
            p.modal.syncRoomBoost=true;block(v,p,22);eq(v.bodyQ.room.rt60,.95);eq(v.bodyQ.room.hall,.82);
            p.modal.syncRoomBoost=false;block(v,p,19);eq(v.carrier,1053.8);
            block(v,p,9);eq(v.carrier,500);
        }
        eq(Drive.motorScale(15,.28),1);eq(Drive.motorScale(40,.28),1.14);eq(Drive.motorScale(80,.28),1.28);
        p.loops=new Loops(Loops.REF.length,"r2");p.useLoops=p.motorEnabled=true;p.motorGain=.78;
        Drive drive=new Drive();drive.begin(new Input(1,p,70,5,1,0,false));eq(drive.volume[6*3+1],.78*1.28);
        String js=Pack.js("JS_test","drv_test",Loops.REF,.78,2,true,0,0,10,.21);
        ok(js.contains("lift=0.21")&&js.contains("function motorScale(speed,lift)")&&js.contains("gain*motorScale(speed,lift)"),"JS boost");
        System.out.println("Arrival, manual restart, carrier steps, PWM phase, sync room A/B and speed-dependent motor level OK");
    }
}
