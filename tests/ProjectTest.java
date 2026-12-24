package jp.rtmvvvf;
import static jp.rtmvvvf.Config.*;
import static jp.rtmvvvf.Dsp.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.util.*;
import javax.swing.*;
import javax.imageio.ImageIO;
public class ProjectTest {
 static void ok(boolean a,String name){if(!a)throw new AssertionError(name);}
 static byte[] play(Profile p,boolean inside,double v){
    Dsp d=new Dsp();d.bed=new Bed();ByteArrayOutputStream b=new ByteArrayOutputStream();
    for(int j=0;j<48;j++){d.render(new Input[]{new Input(1,p,v,5,.65,0,inside)});b.write(d.pcm,0,d.pcm.length);}
    return b.toByteArray();
 }
 static void shot(Studio s,String path)throws Exception{
    s.setSize(s.getPreferredSize());StudioTest.layout(s);
    BufferedImage img=new BufferedImage(s.getWidth(),s.getHeight(),BufferedImage.TYPE_INT_RGB);
    s.printAll(img.createGraphics());ImageIO.write(img,"png",new File(path+".png"));
 }
 static void desktop()throws Exception{
    for(Object k:new ArrayList<Object>(UIManager.getDefaults().keySet()))if(k.toString().endsWith(".font"))UIManager.put(k,new javax.swing.plaf.FontUIResource("Dialog",java.awt.Font.PLAIN,14));
    Studio s=new Studio();ok(s.cfg.defaultProfile.equals(Project.EMPTY)&&!s.current.motorOn()&&!s.current.pwmEnabled&&s.cfg.profiles.size()==1,"blank");
    ok(s.projects.saved.equals(s.projects.fingerprint()),"clean");shot(s,"start");
    s.profile.setSelectedItem(JR223);s.projects.duplicate("試験車");
    Profile p=s.p();p.airPresence=3.1;
    p.clip=Samples.build(Samples.bank.rows[0]);p.clipName="車内録音.ogg";p.clipOn=true;
    p.joint=new float[]{.35f,-.005f};p.jointName="継目.wav";
    p.cp=new float[]{0,.01f,-.01f};p.cpName="CP.wav";p.cpTest=true;
    p.custom=new Response.Kernel(new float[]{1,.15f,0,-.125f});p.irName="床下.wav";
    p.loops=new Loops(Loops.count(80),"ABC");p.useLoops=true;
    for(int i=0;i<p.loops.count;i++){p.loops.pull[i]=p.clip;p.loops.roll[i]=p.clip;p.loops.brake[i]=p.clip;}
    s.loadControls();s.exterior.setSelected(true);s.cycle.setSelected(false);s.hold.setSelected(true);
    s.velocity=15.5;s.notch.setSelectedIndex(2);s.packTag.setText("x_test");s.tabs.setSelectedIndex(6);s.refresh();
    s.easy.start.setText("519.5");s.monitor.view=4;
    File f=File.createTempFile("Roundtrip",".rtmstudio");
    Project.capture(s).save(f);
    s.projects.install(new Project(Project.blank()),null);
    ok(!s.p().pwmEnabled&&!s.p().motorOn()&&s.cfg.profiles.size()==1,"clear");
    Project doc=Project.load(f);f.delete();s.projects.install(doc,null);
    Profile q=s.p();
    ok(s.cfg.defaultProfile.equals("試験車")&&s.exterior.isSelected()&&s.velocity==15.5&&!s.playing&&s.notch.getSelectedIndex()==2&&s.hold.isSelected(),"state");
    ok(s.current.airPresence==3.1&&s.monitor.view==4&&s.easy.start.getText().equals("519.5")&&s.packTag.getText().equals("x_test"),"mix");
    ok(q.baked()&&q.cpTest&&q.clipName.equals(p.clipName)&&Arrays.equals(q.loops.brake[3],p.clip)&&Arrays.equals(p.joint,q.joint)&&Arrays.equals(p.cp,q.cp)&&Arrays.deepEquals(p.custom.blocks,q.custom.blocks),"assets");
    ok(Arrays.equals(play(q,false,14),play(p,false,14)),"PCM");
    s.profile.setSelectedItem(JR223);ok(s.p().airPresence==1.75,"template");s.p().airPresence=6;s.projects.resetTone();ok(s.p().airPresence==1.75,"reset");
    s.refresh();shot(s,"air");s.clock.stop();
 }
 public static void main(String[] args)throws Exception{
    SwingUtilities.invokeAndWait(()->{try{desktop();}catch(Exception e){throw new RuntimeException(e);}});
    Config c=Config.defaults();
    Profile a=c.profiles.get(JR223),b=Pack.copy(a);b.exteriorTone(false);
    ok(Arrays.equals(play(a,true,12),play(b,true,12)),"indoor changed");
    ok(!Arrays.equals(play(a,false,12),play(b,false,12)),"outdoor ineffective");
    ok(Arrays.equals(play(a,false,80),play(b,false,80)),"motor changed");
    ok(c.profiles.get(Mitsubishi.M2).airPresence==0,"Mitsubishi changed");
    System.out.println("Studio project round trip including IR, WAV, loop PCM, blank, presets and exterior isolation passed");
 }
}
