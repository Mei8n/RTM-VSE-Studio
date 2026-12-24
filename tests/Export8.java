package jp.rtmvvvf;
import static jp.rtmvvvf.Config.*;
import static jp.rtmvvvf.Dsp.*;
import java.io.*;
import javax.swing.*;
public class Export8 {
 static void sweep(Profile p,String name,boolean cabin)throws Exception{
    Dsp d=new Dsp();d.bed=new Bed();
    try(OutputStream out=new BufferedOutputStream(new FileOutputStream("../work8/"+name+".pcm"))){
        for(int i=0;i<1760;i++){
            d.render(new Input[]{new Input(1,p,i*.023,5,.65,0,cabin)});out.write(d.pcm);
        }
    }
 }
 public static void main(String[] args)throws Exception{
    if(args.length>0&&args[0].equals("old")){
        Config a=Config.defaults();
        sweep(a.profiles.get(JR223),"before",false);sweep(a.profiles.get(JR223),"inside0",true);return;
    }
    Config c=Config.defaults();Profile p=c.profiles.get(JR223);
    c.save(new File("examples/rtmvvvf.json"));
    Config recipe=new Config();recipe.defaultProfile=JR223;recipe.profiles.put(JR223,p);recipe.profiles.put(EXPRESS,c.profiles.get(EXPRESS));
    recipe.save(new File("examples/JR223-Hitachi.json"));
    SwingUtilities.invokeAndWait(()->{
        try{
            Studio s=new Studio();s.profile.setSelectedItem(JR223);s.tabs.setSelectedIndex(6);s.exterior.doClick(0);
            s.profile.setSelectedItem(EXPRESS);s.profile.setSelectedItem(JR223);s.packTag.setText("jr223_h3");
            Project d=Project.capture(s);File f=new File("examples/JR223-Hitachi.rtmstudio");d.save(f);
            s.projects.install(Project.load(f),f);if(!s.exterior.isSelected()||s.current.airPresence!=1.75)throw new AssertionError();
            s.clock.stop();
        }catch(Exception e){throw new RuntimeException(e);}
    });
    sweep(p,"after",false);sweep(p,"inside1",true);
    for(String tag:new String[]{"jr223_h3_live","jr223_m1_live","jr223_m2_live","jr223_m2_ogg","jr223_h3_ogg"}){
        boolean ogg=tag.endsWith("_ogg");
        File f=new File("examples/"+tag+".zip");
        Profile use=tag.contains("_h3")?p:c.profiles.get(tag.contains("_m1")?Mitsubishi.M1:Mitsubishi.M2);
        if(!Pack.export(f,use,tag,ogg,!ogg,t->{}))throw new AssertionError();DriveTest.js(f,tag,ogg);
        System.out.println(tag+" OK");
    }
 }
}
