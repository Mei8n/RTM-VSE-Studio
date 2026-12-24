package jp.rtmvvvf;
import java.util.*;
import javax.script.*;
import jp.ngt.rtm.sound.SoundUpdaterTrain;
import jp.ngt.rtm.entity.train.EntityTrainBase;
import static jp.rtmvvvf.Dsp.*;
public class ParityTest {
    public static void main(String[] args)throws Exception{
        SoundUpdaterTrain su=new EntityTrainBase().getSu();
        Config.Profile p=Config.defaults().profiles.get("MIX-WMT102B");
        p.loops=new Loops(Loops.REF.length,"test");p.useLoops=true;
        p.clip=new float[48000];p.clipKmh=85;p.clipOn=true;
        int checks=0;
        for(boolean full:new boolean[]{true,false}){
            p.fullElectric=full;p.brakeLow=8;p.clipGain=full?1.35:.71;p.motorGain=full?1.85:.8;
            String code=Pack.js("JS_test","drv_test",Loops.REF,p.motorGain,p.brakeLow,full,p.clipKmh,p.clipGain,p.lagMs)
                +"\nfunction onUpdate(su){drive_drv_test(su);}";
            ScriptEngine se=new javax.script.ScriptEngineManager().getEngineByName("nashorn");
            se.eval(code);
            Drive drive=new Drive();
            for(int n=-8;n<=5;n++){
                su.notch=n;
                for(int i=-24;i<=800;i++){
                    su.speed=i*.5f;
                    ((Invocable)se).invokeFunction("onUpdate",su);
                    drive.begin(new Input(1,p,su.speed,n,.75,0,true));
                    int total=0;
                    for(int j=0;j<drive.volume.length;j++)if(drive.volume[j]>0){
                        total++;
                        float[] order=su.orders.get(Drive.name(j));
                        if(order==null||order[0]!=drive.volume[j]||order[1]!=drive.pitch[j])
                            throw new AssertionError("wrong instruction "+n+" "+i+" "+j);
                    }
                    if(total!=su.orders.size())throw new AssertionError("stop "+i);
                    checks++;
                }
            }
        }
        
        System.out.println("RTM JS vs preview play/stop, volume & pitch: "+checks+" states OK");
    }
}
