package jp.rtmvvvf;
import static jp.rtmvvvf.Dsp.*;
import static jp.rtmvvvf.Config.*;
import java.io.*;
public class ResonanceSweep {
 public static void main(String[] args)throws Exception{
    Config cfg=Config.defaults();Profile p=cfg.profiles.get(EXPRESS);
    if(args.length>1){
        Resonance r=p.editPeak();r.hz=p.shaft(80)*6;r.db=4;r.q=4;
        System.out.println("Peak "+r.hz);
    }
    Dsp d=new Dsp();d.bed=new Bed();
    try(OutputStream out=new BufferedOutputStream(new FileOutputStream(args[0]))){
        for(int i=0;i<1000;i++){
            d.render(new Input[]{new Input(1,p,65+.03*i,5,.65,0,true)});
            out.write(d.pcm);
        }
    }
 }
}
