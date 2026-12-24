package jp.rtmvvvf;
import java.io.*;
import java.util.*;
import javax.swing.*;
import java.awt.image.*;
import javax.imageio.ImageIO;
import static jp.rtmvvvf.Config.*;
import static jp.rtmvvvf.Dsp.*;
public class H3Test {
 static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
 static void fit(Profile p,int n,double f,int expected,double m,double carrier){
    double v=Hitachi.km(p,n,f);
    check(p.pulses(v,n)==expected,"mode "+n+" "+f);
    check(Math.abs(p.interpolate(v,n,true)-m)<.015,"voltage "+n+" "+f);
    if(carrier>0)check(Math.abs(p.carrier(v,n)-carrier)<40,"carrier");
 }
 static void desktop()throws Exception{
    SwingUtilities.invokeAndWait(()->{
        try{
            for(Object k:new ArrayList<Object>(UIManager.getDefaults().keySet()))if(k.toString().endsWith(".font"))UIManager.put(k,new javax.swing.plaf.FontUIResource("Dialog",java.awt.Font.PLAIN,14));
            Studio s=new Studio();
            s.profile.setSelectedItem(JR223);
            check(JR223.equals(s.cfg.defaultProfile)&&s.easy.sound.getSelectedIndex()==4,"default");
            s.easy.apply();
            fit(s.p(),5,47,H3,.83,0);fit(s.p(),-7,60,H3,.80,0);
            s.easy.undo.doClick(0);s.cycle.setSelected(false);s.velocity=Hitachi.km(s.p(),5,47);s.refresh();
            s.setSize(s.getPreferredSize());
            for(int i:new int[]{0,1,12,13,14,15,16}){
                if(i==14){
                    s.tdActive.doClick(0);check(s.p().coupling==Motor.Coupling.TD,"TD toggle");
                    s.wnActive.doClick(0);check(s.p().coupling==Motor.Coupling.WN,"WN toggle");
                    s.profile.setSelectedItem("MIX-MT75");check(s.p().coupling==Motor.Coupling.TD,"TD default");
                }
                if(i==15){
                    s.velocity=80;s.bull.setText("98");s.gearSet(15);
                    check(Math.abs(s.inverseSpeed()-391.09*3.6*Math.PI*.86/98)<.0001,"reverse");
                    double hz=s.current.meshHz(80);
                    s.gearSet(14);check(Math.abs(s.current.meshHz(80)-hz)<1e-6&&s.current.ratio==7,"pinion");
                }
                if(i==16)for(Motor.Coupling c:Motor.Coupling.values()){
                    s.couplingSelect.setSelectedItem(c);check(s.current.coupling==c&&s.current.ratio==7&&s.current.motor==Motor.Kind.MT75,"coupling only");
                }
                if(i==16)s.couplingSelect.setSelectedItem(Motor.Coupling.RIGHT);
                s.tabs.setSelectedIndex(i);s.refresh();StudioTest.layout(s);
                BufferedImage img=new BufferedImage(s.getWidth(),s.getHeight(),BufferedImage.TYPE_INT_RGB);
                s.printAll(img.createGraphics());ImageIO.write(img,"png",new File("h3-"+i+".png"));
            }
            s.profile.setSelectedItem(JR223);
            s.power.model.setValueAt("H3T",3,1);check(s.p().power[3].mode==H3T,"H3T");
            s.power.model.setValueAt("H3",3,1);check(s.p().power[3].mode==H3,"H3");
        }catch(Exception ex){throw new RuntimeException(ex);}
    });
 }
 public static void main(String[] args)throws Exception{
    Profile p=Config.defaults().profiles.get(JR223);
    fit(p,5,16,0,.29,500);fit(p,5,24,0,.425,805);fit(p,5,41,0,.73,1000);
    fit(p,5,47,H3,.83,0);fit(p,5,55,H1,.97,0);fit(p,5,65,1,.999,0);
    fit(p,-7,71,H1,.95,0);fit(p,-7,60,H3,.80,0);fit(p,-7,54,0,.72,1000);fit(p,-7,31,0,.42,770);
    check(Math.abs(Hitachi.width(p,H3T,50,.8)*1000/50-.5)<1e-9,"time");
    for(double m:new double[]{.74,.75,.83,.9,.94,.95}){
        Hitachi gate=new Hitachi();gate.set(p,H3,47,m);
        int pulses=0;double last=0,fund=0;
        for(int i=0;i<36000;i++){
            double s=Math.sin(TAU*(i+.5)/36000),leg=gate.leg(s);
            if(leg>0&&last<=0)pulses++;
            fund+=s*leg*Math.PI/72000;last=leg;
        }
        check(pulses==3&&Math.abs(fund-m)<.0001,"pulse count or fundamental "+m+" "+fund);
        check(Math.abs(Math.asin(gate.second)-Math.asin(gate.first)-Math.PI/20)<1e-8,"width");
        check(Math.abs(Math.asin(gate.third)-Math.asin(gate.second)-Math.PI/20)<1e-8,"gap");
    }
    p.motorEnabled=false;
    for(boolean high:new boolean[]{true,false}){
        p.hq=high;
        Dsp d=new Dsp();d.trace=new Trace();
        for(int n:new int[]{5,-7}){
            for(int freq:new int[]{8,24,47,53,55,60,71,81}){
                double km=Hitachi.km(p,n,freq);
                Input[] inputs={new Input(1,p,km,n,.8,0,true)};
                for(int i=0;i<100;i++)d.render(inputs);
                int mode=p.pulses(km,n);
                check((PcmTestSupport.energy(d,0)>100)==!Config.one(mode),"PWM gate "+freq+" "+n);
                if(mode==1)check(d.trace.m==.999,"one voltage");
                if(args.length>0&&high)try(DataOutputStream o=new DataOutputStream(new BufferedOutputStream(new FileOutputStream("../work/"+n+"_"+freq+".dat")))){
                    for(int j=0;j<24000;j++){
                        int idx=(d.trace.end-24000+j)&Trace.MASK;o.writeFloat(d.trace.line[idx]);o.writeFloat(d.trace.pwm[idx]);
                    }
                }
            }
        }
    }
    if(args.length>0)desktop();
    System.out.println("223 H3/H3T, 9 degree gap, voltage, 4x/8x, power, brake, 1P OK");
 }
}
