package jp.rtmvvvf;
import java.io.*;
import javax.swing.*;
import java.util.*;
import java.awt.image.BufferedImage;
import static jp.rtmvvvf.Motor.Coupling.*;
import static jp.rtmvvvf.Dsp.*;
import static jp.rtmvvvf.Config.*;
public class ResonanceTest {
    static void ok(boolean b){if(!b)throw new AssertionError();}
    static byte[] play(Profile p){return TransmissionTest.stationary(p,5,80,48);}
    public static void main(String[] args)throws Exception{
        Config cfg=Config.load(new File("examples/JR223-Hitachi.json"));
        Profile p=cfg.profiles.get(JR223);
        ok(p.peak()==null);
        for(Motor.Coupling m:Motor.Coupling.values()){
            p.coupling=m;
            byte[] raw=play(p);
            Resonance r=p.editPeak();r.hz=p.shaft(80)*6;
            ok(Arrays.equals(raw,play(p)));
            r.db=4;ok(!Arrays.equals(raw,play(p)));
            r.enabled=false;ok(Arrays.equals(raw,play(p)));
        }
        p.coupling=WN;
        File f=File.createTempFile("cfg",".json");cfg.save(f);Profile reload=Config.load(f).profiles.get(JR223);f.delete();
        ok(reload.peak().db==4&&!reload.peak().enabled&&reload.drivePeaks.size()==8);
        reload.peak().q=0;try{reload.check();throw new AssertionError();}catch(IllegalArgumentException good){}
        SwingUtilities.invokeAndWait(()->{
            for(Object k:new ArrayList<Object>(UIManager.getDefaults().keySet()))if(k.toString().endsWith(".font"))UIManager.put(k,new javax.swing.plaf.FontUIResource("Dialog",java.awt.Font.PLAIN,14));
            Studio s=new Studio();s.profile.setSelectedItem(JR223);s.tabs.setSelectedIndex(17);
            s.tunePeak.doClick(0);double hz=s.p().shaft(80)*6;ok(Math.abs(hz-322.43)<.1&&s.current.peak().hz==hz);
            s.p().editPeak().db=4;s.enablePeak.doClick(0);ok(!s.current.peak().enabled);
            s.setCoupling(TD);ok(s.current.peak().db==0);s.setCoupling(WN);ok(s.current.peak().db==4&&!s.current.peak().enabled);
            s.enablePeak.doClick(0);s.cycle.setSelected(false);s.velocity=80;s.hold.setSelected(true);s.notch.setSelectedIndex(0);s.refresh();
            s.setSize(s.getPreferredSize());StudioTest.layout(s);
            BufferedImage image=new BufferedImage(s.getWidth(),s.getHeight(),BufferedImage.TYPE_INT_RGB);
            s.printAll(image.createGraphics());
            try{javax.imageio.ImageIO.write(image,"png",new File("h3-17.png"));}catch(Exception e){throw new RuntimeException(e);}
            s.peakOrder.setText("NaN");s.tunePeak.doClick(0);ok(s.current.peak().hz==hz);
            s.clock.stop();
        });
        System.out.println("Drive resonance, JSON, legacy, bypass and UI OK");
    }
}
