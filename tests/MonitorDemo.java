package jp.rtmvvvf;
import java.awt.*;
import java.awt.image.*;
import java.io.*;
import static jp.rtmvvvf.Dsp.*;
// Render with a JDK in headless mode, writing BGR24 1200x676 @25 fps
// to stdout and matching signed 16-bit stereo audio to the specified file.
public class MonitorDemo {
 public static void main(String[] args)throws Exception{
    Config c=Config.defaults();
    BufferedImage img=new BufferedImage(1200,676,BufferedImage.TYPE_3BYTE_BGR);
    Graphics2D g=img.createGraphics();
    OutputStream output=new BufferedOutputStream(new FileOutputStream(FileDescriptor.out));
    try(OutputStream audio=new BufferedOutputStream(new FileOutputStream(args[0]))){
        int index=0;for(String key:new String[]{"GTO-45","DROP","PMSM-HFI","PMSM-HFI"}){
            Config.Profile p=c.profiles.get(key);
            boolean brake=++index==4;
            boolean first=key.equals("GTO-45");
            int frames=first?555:key.equals("DROP")?275:125;
            Monitor panel=new Monitor();panel.setSize(1200,675);
            Dsp d=new Dsp();d.trace=panel.trace;d.bed=new Dsp.Bed();
            double from=brake?Studio.duration(p)-5:0;
            for(int i=0;i<frames*4;i++){
                double t=from+i*.01,v=Studio.velocity(p,t);int n=Studio.control(p,t);
                double fade=Math.min(1,Math.min(i,frames*4-i)/16.);
                d.render(new Input[]{new Input(1,p,v,n,c.master,0,first||brake)});
                for(int pos=0;pos<d.pcm.length;pos+=2){
                    int sample=(short)((d.pcm[pos]&255)|(d.pcm[pos+1]<<8));
                    int value=(int)Math.round(sample*fade);
                    audio.write(value);audio.write(value>>8);
                }
                if(i%4==3){
                    panel.update(p,key,v,n,first||brake,true);panel.printAll(g);
                    output.write(((DataBufferByte)img.getRaster().getDataBuffer()).getData());
                }
            }
        }
    }
    output.flush();g.dispose();
 }
}
