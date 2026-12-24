package jp.rtmvvvf;
import java.io.*;
import static jp.rtmvvvf.Dsp.*;
public class LegacyPCM {
    public static void main(String[] args)throws Exception{
        for(String name:args){
            Config config=Project.load(new File(name)).config;
            Config.Profile p=config.profiles.get(config.defaultProfile);
            Dsp d=new Dsp();
            for(int i=0;i<700;i++){
                double v=i<350?i*.25:(700-i)*.25;
                d.render(new Input[]{new Input(1,p,v,i<330?5:i<375?0:-6,.65,0,i%148<74)});
                System.out.write(d.pcm);
            }
        }
        System.out.flush();
    }
}
