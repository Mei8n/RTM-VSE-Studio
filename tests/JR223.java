package jp.rtmvvvf;
import java.awt.*;
import java.awt.image.*;
import java.io.*;
import static jp.rtmvvvf.Dsp.*;
public class JR223 {
 static void bake()throws Exception{
    Config cfg=Config.defaults();
    Config.Profile p=cfg.profiles.get(Config.JR223);
    cfg.save(new File("examples/rtmvvvf.json"));
    for(boolean ogg:new boolean[]{false,true}){
        String tag=ogg?"jr223_h3_ogg":"jr223_h3_live";
        File dest=new File("examples/"+tag+".zip");
        if(!Pack.export(dest,p,tag,ogg,!ogg,t->{}))throw new AssertionError("needs FFmpeg");
        DriveTest.js(dest,tag,ogg);
    }
    System.out.println("223 pack scripts OK");
 }
 static void render()throws Exception{
    Config.Profile p=Config.defaults().profiles.get(Config.JR223);
    Monitor panel=new Monitor();panel.setSize(1200,675);panel.view=1;
    BufferedImage img=new BufferedImage(1200,676,BufferedImage.TYPE_3BYTE_BGR);
    Graphics2D g=img.createGraphics();
    OutputStream output=new BufferedOutputStream(new FileOutputStream(FileDescriptor.out));
    try(OutputStream audio=new BufferedOutputStream(new FileOutputStream("../work/223.raw"))){
        Dsp d=new Dsp();d.bed=new Bed();d.trace=panel.trace;
        for(int i=0;i<4*Math.ceil(Studio.duration(p)*25);i++){
            double t=i*.01,v=Studio.velocity(p,t);int n=Studio.control(p,t);
            d.render(new Input[]{new Input(1,p,v,n,.72,0,true)});audio.write(d.pcm);
            if(i%4==3){
                panel.update(p,"223-2000   日立 H3  +  WN",v,n,true,v>0||n>0);panel.printAll(g);
                output.write(((DataBufferByte)img.getRaster().getDataBuffer()).getData());
            }
        }
    }
    output.flush();g.dispose();
 }
 static void compare()throws Exception{
    Config.Profile p=Config.defaults().profiles.get(Config.JR223);
    p.pwmEnabled=false;
    for(int k=0;k<4;k++){
        p.coupling=k>0?Motor.Coupling.WN:Motor.Coupling.OFF;p.wnTone=k==1||k==3?1:0;p.wnRoar=k>=2?1:0;p.wnBuzz=k>=2?.6:0;
        Dsp d=new Dsp();d.bed=new Bed();
        try(OutputStream audio=new BufferedOutputStream(new FileOutputStream("../work/wn"+k+".raw"))){
            for(int i=0;i<680;i++){
                double v=i<300?38+i*.14:i<470?80:80-(i-470)*.13;int n=i<300?5:i<470?0:-6;
                d.render(new Input[]{new Input(1,p,v,n,.72,0,true)});audio.write(d.pcm);
            }
        }
    }
 }
 public static void main(String[] args)throws Exception{
    if(args[0].equals("video"))render();else if(args[0].equals("compare"))compare();else bake();
 }
}
