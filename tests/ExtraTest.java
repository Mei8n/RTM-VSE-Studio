package jp.rtmvvvf;
import java.io.*;
import java.nio.file.*;
import javax.swing.*;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import java.util.zip.*;
public class ExtraTest {
 public static void main(String[] a)throws Exception{
  File temp=Files.createTempFile("s",".wav").toFile();
  try(ZipFile z=new ZipFile("examples/west_ogg.zip")){
    Files.copy(z.getInputStream(z.getEntry("wav/roll_85.wav")),temp.toPath(),StandardCopyOption.REPLACE_EXISTING);
    float[] sample=Samples.load(temp,false),ir=Samples.load(temp,true);
    if(sample.length<96000||ir.length!=14400)throw new AssertionError();
  }
  temp.delete();
  float[] sample=Samples.load(new File(a[0]),false);
  if(sample.length<48000)throw new AssertionError();
  SwingUtilities.invokeAndWait(()->{
   try{
    for(Object k:new java.util.ArrayList<Object>(UIManager.getDefaults().keySet()))if(k.toString().endsWith(".font"))UIManager.put(k,new javax.swing.plaf.FontUIResource("Dialog",java.awt.Font.PLAIN,14));
    Studio s=new Studio();s.profile.setSelectedItem("MIX-WMT102B");s.setSize(s.getPreferredSize());s.p().loops=Pack.read(new File("examples/west_ogg.zip"));s.p().useLoops=true;s.loadControls();
    s.cycle.setSelected(false);s.velocity=83;s.refresh();
    for(int i:new int[]{0,7,8,9,10,11}){
     s.tabs.setSelectedIndex(i);s.refresh();StudioTest.layout(s);if(i==10&&!s.decisions[0].getText().contains("pull_85"))throw new AssertionError();
     BufferedImage im=new BufferedImage(s.getWidth(),s.getHeight(),BufferedImage.TYPE_INT_RGB);s.printAll(im.createGraphics());
     ImageIO.write(im,"png",new File("../work/panel"+i+".png"));
    }
   }catch(Exception e){throw new RuntimeException(e);}
  });
  System.out.println("WAV/OGG, IR and all new tabs OK");
 }
}
