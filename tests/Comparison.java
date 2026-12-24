package jp.rtmvvvf;
import java.awt.*;
import java.awt.image.*;
import java.io.*;
import static jp.rtmvvvf.Dsp.*;
public class Comparison {
 public static void main(String[] args)throws Exception{
    Config.Profile p=Config.defaults().profiles.get("MIX-WMT102B");
    p.loops=Pack.read(new File(args[1]));p.useLoops=true;
    BufferedImage img=new BufferedImage(1200,676,BufferedImage.TYPE_3BYTE_BGR);
    Graphics2D g=img.createGraphics();
    OutputStream out=new BufferedOutputStream(new FileOutputStream(FileDescriptor.out));
    try(OutputStream audio=new BufferedOutputStream(new FileOutputStream(args[0]))){
        Monitor panel=new Monitor();panel.setSize(1200,675);
        Dsp d=new Dsp();d.trace=panel.trace;d.bed=new Dsp.Bed();
        for(int i=0;i<1660;i++){
            double t=i*.01,v=t<7.5?10*t:t<10?75:Math.max(0,75-12.5*(t-10));
            int n=t<8?5:t<10?0:-6;
            d.render(new Input[]{new Input(1,p,v,n,.77,0,true)});
            audio.write(d.pcm);
            if(i%4==3){
                panel.view=t<1.5?0:t<4?4:t<7?2:t<12?3:2;
                panel.update(p,args[2],v,n,true,t<16);panel.printAll(g);
                out.write(((DataBufferByte)img.getRaster().getDataBuffer()).getData());
            }
        }
    }
    out.flush();g.dispose();
 }
}
