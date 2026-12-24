package jp.rtmvvvf;
import java.io.*;
import java.awt.image.*;
import javax.imageio.ImageIO;
public class OutputTest {
 public static void main(String[] args)throws Exception{
    Config c=Config.defaults();
    Config.Profile dd=c.profiles.get("DDM・直接駆動");
    File zip=File.createTempFile("direct",".zip");
    try{
        if(!Pack.export(zip,dd,"direct",true,false,t->{}))throw new AssertionError("FFmpeg");
        Loops bank=Pack.read(zip);
        if(!"DDM".equals(bank.name)||bank.count!=12)throw new AssertionError("loop read");
        DriveTest.js(zip,"direct",true);
    }finally{zip.delete();}
    System.out.println("DDM OGG JS + WAV loop reload OK");
    Monitor mon=new Monitor();mon.setSize(1200,675);mon.view=3;
    Config.Profile p=c.profiles.get(Config.EXPRESS);
    Dsp d=new Dsp();d.bed=new Dsp.Bed();d.trace=mon.trace;
    for(int i=0;i<670;i++){
        int notch=i<300?5:0;
        d.render(new Dsp.Input[]{new Dsp.Input(1,p,130,notch,.65,0,true)});
        if(i%2==0)mon.update(p,Config.EXPRESS,130,notch,true,true);
    }
    BufferedImage im=new BufferedImage(1200,675,BufferedImage.TYPE_INT_RGB);mon.printAll(im.createGraphics());
    ImageIO.write(im,"png",new File("monitor.png"));
 }
}
