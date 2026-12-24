package jp.rtmvvvf;
import java.awt.*;
import java.awt.event.*;
import java.awt.image.*;
import java.io.*;
import javax.swing.*;
import javax.imageio.ImageIO;
// Optional test on a desktop or a virtual display with AWT Robot.
public class FullscreenTest {
 static Studio s; static JFrame f; static Robot bot;
 static void click(boolean twice){
  for(int i=0;i<(twice?2:1);i++){
   bot.mousePress(InputEvent.BUTTON1_DOWN_MASK);bot.delay(28);
   bot.mouseRelease(InputEvent.BUTTON1_DOWN_MASK);bot.delay(45);
  } bot.waitForIdle();bot.delay(820);bot.waitForIdle();
 }
 static void press(int k){bot.keyPress(k);bot.keyRelease(k);bot.waitForIdle();bot.delay(425);}
 static void check(boolean val,String msg){if(!val)throw new AssertionError(msg);}
 static void checkScreen(String out)throws Exception{
  check(s.screen!=null && s.screen.isShowing(),"screen missing");
  Rectangle bounds=s.screen.getBounds();BufferedImage image=bot.createScreenCapture(bounds);
  int dark=0,green=0;
  for(int y=0;y<image.getHeight();y+=3)for(int x=0;x<image.getWidth();x+=3){
   int rgb=image.getRGB(x,y);if((rgb&255)<70&&((rgb>>16)&255)<55)dark++;
   if(((rgb>>8)&255)>185 && (rgb&255)<155)green++;
  }
  System.out.println("dark="+dark+" green="+green+" monitor showing="+s.monitor.isShowing()+" view="+s.monitor.view);
  if(out!=null)ImageIO.write(image,"png",new File(out));
  check(dark>image.getWidth()*image.getHeight()/25&&green>50,"blank fullscreen");
 }
 public static void main(String[] a)throws Exception{
  try{
   bot=new Robot();SwingUtilities.invokeAndWait(()->{
    s=new Studio();f=new JFrame();f.setContentPane(s);f.pack();f.setLocationRelativeTo(null);f.setVisible(true);
    s.visual.doClick();s.clock.start();
   });bot.waitForIdle();bot.delay(450);
   press(KeyEvent.VK_UP);check(!s.cycle.isSelected()&&s.notch.getSelectedIndex()==1,"notch up");
   press(KeyEvent.VK_DOWN);check(s.notch.getSelectedIndex()==0,"notch down");
   for(int k=0;k<6;k++)press(KeyEvent.VK_UP);
   check(s.notch.getSelectedIndex()==6,"up to B1");
   press(KeyEvent.VK_DOWN);check(s.notch.getSelectedIndex()==5,"down to N");
   press(KeyEvent.VK_DOWN);check(s.notch.getSelectedIndex()==4,"down to P1");
   for(int k=0;k<4;k++)press(KeyEvent.VK_DOWN);
   Point pt=s.monitor.getLocationOnScreen();
   bot.mouseMove(pt.x+s.monitor.getWidth()/2,pt.y+s.monitor.getHeight()/4);click(true);
   checkScreen(a.length>0?a[0]:null);check(s.monitor.view==1,"double-click changed wave");
   press(KeyEvent.VK_UP);check(s.notch.getSelectedIndex()==1,"full screen up");
   press(KeyEvent.VK_DOWN);check(s.notch.getSelectedIndex()==0,"full screen down");
   press(KeyEvent.VK_C);check(!s.monitor.inside&&s.exterior.isSelected(),"C to outside");
   press(KeyEvent.VK_C);check(s.monitor.inside&&s.cabin.isSelected(),"C to inside");
   press(KeyEvent.VK_ESCAPE);check(s.screen==null&&s.monitor.isShowing(),"Esc");
   bot.mouseMove(pt.x+50,pt.y+s.monitor.getHeight()-20);click(false);press(KeyEvent.VK_F11);checkScreen(null);
   bot.mouseMove(s.screen.getWidth()/2,s.screen.getHeight()/4);click(false);
   check(s.monitor.view==2,"single-click");click(true);
   check(s.screen==null&&s.monitor.isShowing()&&s.monitor.view==2,"double-click return");
   bot.mouseMove(pt.x+50,pt.y+s.monitor.getHeight()-20);click(false);press(KeyEvent.VK_F11);checkScreen(null);press(KeyEvent.VK_F11);
   check(s.screen==null&&s.monitor.isShowing(),"F11 return");
   System.out.println("Fullscreen transitions passed");
  }finally{SwingUtilities.invokeAndWait(()->{if(s!=null)s.clock.stop();if(f!=null)f.dispose();});}
 }
}
