package jp.rtmvvvf;
import java.io.*;
import static jp.rtmvvvf.Config.*;
import static jp.rtmvvvf.Dsp.*;
import javax.swing.*;
public class MitsubishiTest {
    static void ok(boolean a){if(!a)throw new AssertionError();}
    static void render(Profile p, String name,boolean motor,double top)throws Exception{
        p=Pack.copy(p);p.motorEnabled=motor;p.autoTop=top;
        Dsp d=new Dsp();d.bed=new Bed();
        try(OutputStream out=new BufferedOutputStream(new FileOutputStream("../work/"+name+".pcm"))){
            for(int i=0;i<Math.ceil(Studio.duration(p)*100)+45;i++){
                double t=i*.01,v=Studio.velocity(p,t);
                int n=Studio.control(p,t);
                d.render(new Input[]{new Input(1,p,v,n,.65,0,true)});out.write(d.pcm);
            }
        }
    }
    public static void main(String[] args)throws Exception{
        Config cfg=Config.defaults();
        Profile p=cfg.profiles.get(Mitsubishi.M2),a=cfg.profiles.get(Mitsubishi.M1);
        ok(p.carrier(0,5)==220&&p.threeLevel&&p.hq);
        ok(a.level(6,-7)==0&&p.level(6,-7)>0&&p.level(3,-7)==0);
        ok(p.phaseName(6,-7).equals("ダイポーラ")&&a.phaseName(12,-7).equals("ユニポーラ"));
        ok(p.pulses(41,5)==0&&p.pulses(42,5)==1&&p.pulses(47,-7)==0&&p.pulses(48,-7)==1);
        for(int n:new int[]{5,-7})for(double v=0;v<100;v+=.5){
            int m=p.pulses(v,n);ok(m==0||m==1);
            if(n==5)ok(p.carrier(v,n)==a.carrier(v,n));
        }
        SwingUtilities.invokeAndWait(()->{
            Studio s=new Studio();s.profile.setSelectedItem(Mitsubishi.M2);
            ok(s.easy.sound.getSelectedIndex()==5);s.easy.apply();
            ok(s.current.mitsuPower==1&&s.current.mitsuBrake==1);s.easy.undo.doClick(0);
            s.profile.setSelectedItem(Mitsubishi.M1);s.easy.apply();ok(s.current.mitsuBrake==2);
            s.profile.setSelectedItem(JR223);ok(s.easy.sound.getSelectedIndex()==4&&s.easy.sync.isEnabled());
            s.clock.stop();
        });
        System.out.println("Mitsubishi 1/2, cutoff, pulse sequence and editor OK");
        if(args.length==0)return;
        render(p,"mi",false,53);render(p,"mix",true,53);
        if(!args[0].equals("all"))return;
        render(p,"Mitsubishi",true,100);render(a,"early",true,53);
        Config c=new Config();c.defaultProfile=Mitsubishi.M2;
        c.profiles.put(Mitsubishi.M2,p);c.profiles.put(Mitsubishi.M1,a);
        c.save(new File("examples/JR223-Mitsubishi.json"));
        ok(Config.load(new File("examples/JR223-Mitsubishi.json")).profiles.get(Mitsubishi.M2).mitsuBrake==1);
        for(String tag:new String[]{"jr223_m2_live","jr223_m1_live","jr223_m2_ogg"}){
            File f=new File("examples/"+tag+".zip");boolean ogg=tag.endsWith("_ogg");
            ok(Pack.export(f,tag.contains("_m1")?a:p,tag,ogg,!ogg,t->{}));DriveTest.js(f,tag,ogg);
        }
        System.out.println("Mitsubishi RTM profiles and JS exports OK");
    }
}
