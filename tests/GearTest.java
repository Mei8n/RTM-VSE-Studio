package jp.rtmvvvf;
import java.io.*;
import static jp.rtmvvvf.Dsp.*;
public class GearTest {
    public static void main(String[] args)throws Exception{
        Config.Profile p=Config.defaults().profiles.get("MIX-MT75");p.pwmEnabled=false;
        for(int z=14;z<=17;z++){
            p.gears(z,98,860);
            double mesh=98*80/(3.6*Math.PI*.86);
            if(Math.abs(p.meshSpeed(mesh)-80)>1e-7||Math.abs(p.shaft(80)-mesh/z)>1e-7)throw new AssertionError();
            if(args.length>0){
                Dsp d=new Dsp();d.bed=new Bed();
                try(OutputStream out=new BufferedOutputStream(new FileOutputStream("../work/gear"+z+".raw"))){
                    for(int i=0;i<580;i++){
                        double km=i<320?36+i*44./320:80;
                        d.render(new Input[]{new Input(1,p,km,5,.72,0,true)});
                        out.write(d.pcm);
                    }
                }
            }
        }
        System.out.println("Gear calculation and inverse OK");
    }
}
