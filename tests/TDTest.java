package jp.rtmvvvf;
import java.io.*;
import static jp.rtmvvvf.Dsp.*;

public class TDTest {
    static double sample(Config.Profile p,String name,int variant,boolean export)throws Exception {
        p.pwmEnabled=false;
        Dsp d=new Dsp();d.bed=new Bed();
        double sum=0;
        try(OutputStream out=export?new BufferedOutputStream(new FileOutputStream("../work/"+name+variant+".raw")):null){
            for(int i=0;i<780;i++){
                double v=i<380?42+48*i/380.:i<540?90:90-(i-540)*.18;
                int n=i<380?5:i<540?0:-6;
                d.render(new Input[]{new Input(1,p,v,n,.72,0,true)});
                if(export)out.write(d.pcm);
                if(i>430&&i<535)for(int j=0;j<d.pcm.length;j+=4){
                    double sample=(short)((d.pcm[j]&255)|(d.pcm[j+1]<<8));sum+=sample*sample;
                }
            }
        }
        return sum;
    }
    public static void main(String[] args)throws Exception{
        Config cfg=Config.defaults();
        for(String name:new String[]{"MT73","MT75"}){
            Config.Profile p=cfg.profiles.get("MIX-"+name);
            if(p.coupling!=Motor.Coupling.TD)throw new AssertionError(name);
            p.coupling=Motor.Coupling.OFF;double a=sample(p,name,0,args.length>0);
            p.coupling=Motor.Coupling.TD;double b=sample(p,name,1,args.length>0);
            if(!(a>0&&b>a))throw new AssertionError(name+" coast signal");
            System.out.println(name+" coasting change in dB "+10*Math.log10(b/a));
        }
    }
}
