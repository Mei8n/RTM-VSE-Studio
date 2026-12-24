package jp.rtmvvvf;
import static jp.rtmvvvf.Dsp.*;
import static jp.rtmvvvf.Config.*;
import java.io.*;
public class PulseCompare {
 public static void main(String[] args)throws Exception{
    for(int mode:new int[]{WIDE,H3}){
        Profile p=Config.defaults().profiles.get(JR223);
        p.motorEnabled=false;p.power[3].mode=mode;
        double start=p.power[3].from, end=p.power[4].from;
        System.out.println(p.power[3].name()+" "+start+" to "+end);
        Dsp d=new Dsp();d.bed=new Bed();
        try(OutputStream out=new BufferedOutputStream(new FileOutputStream(p.power[3].name()+".pcm"))){
            for(int i=0;i<400;i++){
                d.render(new Input[]{new Input(1,p,start+(end-start)*i/400.,5,.65,0,true)});
                out.write(d.pcm);
            }
        }
    }
 }
}
