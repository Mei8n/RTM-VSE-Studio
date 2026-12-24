package jp.rtmvvvf;
import static jp.rtmvvvf.Config.*;
import java.io.*;
import java.nio.charset.StandardCharsets;

final class StudioPresets {
    static final String[] key={"207","225","223H","223M","66"};
    static final String[] tags={"jr207_toshiba","jr225_toyo","jr223_hitachi","jr223_mitsu","om66_hitachi"};
    static final String[] names={"207系1000 東芝GTO","225系 東洋IGBT E","223系 日立IGBT C","223系 三菱IGBT","66系 日立GTO F"};
    static void install(Config c){
        String[] base={"MIX-IM",West.T,JR223,West.M,"MIX-MT68"};
        for(int j=0;j<key.length;j++){
            Profile p=Pack.copy(c.profiles.get(base[j]));
            try(Reader r=new InputStreamReader(StudioPresets.class.getResourceAsStream("/orders/"+key[j]+".json"),StandardCharsets.UTF_8)){
                p.orders=G.fromJson(r,Orders.Settings.class);
            }catch(IOException x){throw new IllegalStateException(x);}
            p.autoTop=80;p.coastSec=2;p.radiation.enabled=true;p.field.enabled=true;
            p.cabinDb=0;p.exteriorDb=0;p.pwmGain=1.22;p.motorGain=.44;p.track=.035;p.gear=0;p.hq=false;
            if(j==0){
                p.sync=true;p.gears(14,99,860);p.poles=4;p.slipHz=1.45;p.accel=2.8;p.decel=3.1;
                p.threeLevel=false;p.fullElectric=false;p.brakeLow=4.5;p.stopTone=false;
                p.power=new Stage[]{async(0,366.21,366.21,0,.086,.269),
                    new Stage(8.1358,15,1,.269,.524),new Stage(19.5176,9,1,.524,.729),
                    new Stage(28.7056,5,1,.729,.866),new Stage(34.8195,3,1,.866,.995),off(40.131)};
                p.brake=copy(p.power);
                p.brake[0]=new Stage(0,27,.74,.10,.269);
                p.frameHz=831;p.frameQ=5;p.mitsuPower=p.mitsuBrake=0;
            }
            if(j==1){
                for(Stage a:p.power)if(a.mode==9)a.gain=1;
                p.orders.level=1.45;
            }
            if(j==4){
                p.accel=3.25;p.decel=3.5;p.poles=4;p.slipHz=2.1;
                p.ratio=7.61/3.25*3.6*Math.PI*p.wheelM/4;
                // Acoustic landmark fit. Higher speed stages are provisional.
                p.power=new Stage[]{async(0,200,200,0,.09,.16),
                    new Stage(2.17*3.25,45,1,.16,.22),new Stage(2.575*3.25,27,1,.22,.33),
                    new Stage(4.17*3.25,15,1,.33,.45),new Stage(7.65*3.25,9,1,.45,.63),
                    new Stage(32,5,.91,.63,.77),new Stage(40,3,.85,.77,.91),new Stage(50,WIDE,.7,.79,1),off(61)};
                p.orders.level=1.65;
            }
            p.check();c.profiles.put(names[j],p);
        }
    }
}
