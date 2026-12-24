package jp.rtmvvvf;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.swing.*;
import javax.imageio.ImageIO;
public class StudioTest {
 static void layout(Container parent) {
    parent.doLayout();
    for(Component c:parent.getComponents())if(c instanceof Container)layout((Container)c);
 }
 public static void main(String[] args)throws Exception{
    SwingUtilities.invokeAndWait(()->{
        try{
            for(Object k:new java.util.ArrayList<Object>(UIManager.getDefaults().keySet()))if(k.toString().endsWith(".font"))UIManager.put(k,new javax.swing.plaf.FontUIResource("Dialog",Font.PLAIN,14));
            Studio s=new Studio();
            s.setSize(s.getPreferredSize());layout(s);
            s.exterior.doClick(0);if(s.cabin.isSelected()||!s.state.getText().contains("車外"))throw new AssertionError();
            s.cabin.doClick(0);if(s.exterior.isSelected()||!s.state.getText().contains("車内"))throw new AssertionError();
            s.profile.setSelectedItem("IGBT-STOP");if(!s.stopTone.isSelected()||!s.full.isSelected())throw new AssertionError();
            s.profile.setSelectedItem("fixed");if(s.current.power[0].hzA!=360)throw new AssertionError();
            s.profile.setSelectedItem("random");if(s.current.power[0].spread!=55)throw new AssertionError();
            s.profile.setSelectedItem("sweep");
            s.cycle.doClick();s.speed.setValue(150);s.notch.setSelectedIndex(10);s.refresh();
            if(!s.meter.getText().contains("B5"))throw new AssertionError();
            s.speed.setValue(405);s.refresh();
            if(!s.meter.getText().contains("5P"))throw new AssertionError();
            s.sync.doClick();if(!s.meter.getText().contains("OGG"))throw new AssertionError();
            s.sync.doClick();s.speed.setValue(650);s.refresh();
            if(!s.meter.getText().contains("1P OFF"))throw new AssertionError();
            s.number.setText("12.35");s.number.postActionEvent();
            if(Math.abs(s.velocity-12.35)>.0001)throw new AssertionError();
            s.power.model.setValueAt("25",2,1);
            if(s.current.pulses(29)!=25||s.current.pulses(29,-5)!=9)throw new AssertionError();
            s.power.model.setValueAt("9",2,1);
            s.power.edit(1);s.power.edit(-1);
            s.profile.setSelectedItem("GTO-45");
            s.cycle.doClick();s.t=12/2.7;s.refresh();
            if(s.notch.getSelectedIndex()!=0||!s.meter.getText().contains("15P"))throw new AssertionError();
            layout(s);
            BufferedImage image=new BufferedImage(s.getWidth(),s.getHeight(),BufferedImage.TYPE_INT_RGB);
            s.printAll(image.createGraphics());ImageIO.write(image,"png",new File("panel.png"));
            s.visual.doClick();
            if(s.audio.trace!=s.monitor.trace)throw new AssertionError();
            Dsp d=new Dsp();d.trace=s.monitor.trace;
            for(int j=0;j<100;j++)d.render(new Dsp.Input[]{new Dsp.Input(1,s.current,12,5,.65,0,true)});
            if(d.trace.mode!=15||d.trace.fc<250||d.trace.hz<18)throw new AssertionError();
            s.monitor.update(s.current,"GTO-45",12,5,true,true);
            s.monitor.setSize(1200,675);
            BufferedImage shot=new BufferedImage(1200,675,BufferedImage.TYPE_INT_RGB);
            s.monitor.printAll(shot.createGraphics());ImageIO.write(shot,"png",new File("monitor.png"));
            s.visual.doClick();if(s.audio.trace!=null)throw new AssertionError();
            System.out.println("Studio controls and live trace OK");
        }catch(Exception ex){throw new RuntimeException(ex);}
    });
 }
}
