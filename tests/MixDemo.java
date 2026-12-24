package jp.rtmvvvf;
import java.awt.*;
import java.awt.image.*;
import java.util.*;
import java.io.*;
import static jp.rtmvvvf.Dsp.*;
public class MixDemo {
 public static void main(String[] args)throws Exception{
    Config.Profile p=Config.defaults().profiles.get("MIX-WMT102B");
    p.accel=9;p.decel=10;p.autoTop=110;p.coastSec=1.5;
    p.loops=Pack.read(new File("examples/west_ogg.zip"));p.useLoops=true;
    BufferedImage img=new BufferedImage(1200,676,BufferedImage.TYPE_3BYTE_BGR);
    Graphics2D g=img.createGraphics();
    OutputStream output=new BufferedOutputStream(new FileOutputStream(FileDescriptor.out));
    try(OutputStream audio=new BufferedOutputStream(new FileOutputStream(args[0]))){
        Monitor panel=new Monitor();panel.setSize(1200,675);
        Dsp d=new Dsp();d.trace=panel.trace;d.bed=new Dsp.Bed();
        for(int i=0;i<2516;i++){
            double t=i*.01,v=Studio.velocity(p,t);int n=Studio.control(p,t);
            d.render(new Input[]{new Input(1,p,v,n,.75,0,true)});
            audio.write(d.pcm);
            if(i%4==3){
                panel.view=t<3?0:t<6?1:t<10?2:t<16?3:t<19?2:t<22?4:0;
                panel.update(p,"WMT102B  +  PWM",v,n,true,true);panel.printAll(g);
                output.write(((DataBufferByte)img.getRaster().getDataBuffer()).getData());
            }
        }
    }
    output.flush();g.dispose();
 }
}
