package jp.rtmvvvf;
import static jp.rtmvvvf.Config.*;
import static jp.rtmvvvf.Dsp.*;
import java.util.*;
import java.io.*;
import java.util.zip.*;
import java.nio.charset.StandardCharsets;

public class CommonRun {
    static final String[] keys={"demo","207","225","223H","223M","66","blind","arc"};
    static Profile[] profiles(){
        Config c=Config.defaults();StudioPresets.install(c);
        Profile[] all=new Profile[keys.length];
        all[0]=StudioModal.example();
        for(int j=0;j<5;j++){
            Profile old=c.profiles.get(StudioPresets.names[j]),p=StudioModal.example();
            p.power=copy(old.power);p.brake=copy(old.brake);p.ratio=old.ratio;p.wheelM=old.wheelM;p.teeth=old.teeth;
            p.slipHz=old.slipHz;p.poles=old.poles;p.accel=old.accel;p.decel=old.decel;
            p.threeLevel=old.threeLevel;p.dipolar=old.dipolar;p.h3Degrees=old.h3Degrees;p.h3Millis=old.h3Millis;
            p.fullElectric=old.fullElectric;p.brakeLow=old.brakeLow;
            p.mitsuPower=old.mitsuPower;p.mitsuBrake=old.mitsuBrake;
            p.stopTone=old.stopTone;p.stopKmh=old.stopKmh;p.stopHz=old.stopHz;p.stopRamp=old.stopRamp;
            p.sync=old.sync;
            for(Stage a:p.power)a.gain=1;
            for(Stage a:p.brake)a.gain=1;
            all[j+1]=p;
        }
        all[6]=blind();all[7]=arc();
        for(Profile p:all)p.check();return all;
    }
    static Profile arc(){
        Profile p=StudioModal.example();p.threeLevel=true;
        p.accel=3.1;p.decel=3.7;
        p.power=new Stage[]{async(0,478,478,0,.075,.17),async(5.1,478,816,0,.17,.33),
            async(12.2,816,816,0,.33,.435),new Stage(18.9,13,1,.435,.56),
            new Stage(25,7,1,.56,.72),new Stage(34.4,5,1,.72,.84),
            new Stage(43,3,1,.84,.97),off(56)};
        p.power[1].bend=-.41;p.brake=copy(p.power);
        return p;
    }
    static Profile blind(){
        Profile b=StudioModal.example();
        b.power=new Stage[]{async(0,923,462,11,.07,.41),new Stage(15.8,17,1,.41,.53),
            new Stage(21.3,11,1,.53,.66),new Stage(28.4,7,1,.66,.82),new Stage(39,3,1,.82,.979),off(55)};
        b.brake=copy(b.power);return b;
    }
    static void generate(Profile p,int i)throws Exception{
        Config c=new Config();String key="u_"+keys[i].toLowerCase(Locale.ROOT);
        c.defaultProfile="共通 PWM  /  "+keys[i];c.profiles.put(c.defaultProfile,p);
        Project doc=new Project(c);doc.tag=key;doc.tab=24;doc.inside=false;
        File file=new File("out/"+key+".rtmstudio");doc.save(file);
        File z=new File("out/"+key+"-RTM.zip");Pack.export(z,p,key,false,false,x->{});
        try(ZipFile zip=new ZipFile(z);Reader reader=new InputStreamReader(zip.getInputStream(zip.getEntry("config/rtmvvvf-profiles/JS_"+key+".json")),StandardCharsets.UTF_8)){
            Profile game=G.fromJson(reader,Profile.class);game.check();
            Profile disk=Project.load(file).config.profiles.get(c.defaultProfile);disk.check();
            if(!game.modal.enabled||game.orders.lines.length!=0||game.orders.peaks.length!=0||game.motorEnabled)throw new AssertionError();
            Dsp d=new Dsp(),e=new Dsp();
            for(int a=0;a<360;a++){
                double v=a<170?a*.49:Math.max(0,80-(a-180)*.49);int n=a<170?5:a<180?0:-6;
                d.render(new Input[]{new Input(1,disk,v,n,.65,0,a%81<43)});
                e.render(new Input[]{new Input(1,game,v,n,.65,0,a%81<43)});
                if(!Arrays.equals(d.pcm,e.pcm))throw new AssertionError("export "+a);
            }
            System.out.println(key+" disk + RTM matched, no rows / peaks / mechanical layer");
        }
    }
    static void record(Profile p,String name,boolean inside,double end,boolean regen)throws Exception{
        Dsp d=new Dsp();d.bed=new Bed();
        try(FileOutputStream out=new FileOutputStream("media/"+name+".pcm")){
            for(int a=0;a<end*100;a++){
                double v=regen?Math.max(0,80-a*.01*p.decel):Math.min(80,a*.01*p.accel);
                int n=regen?(v>0?-7:0):v<80?5:0;
                d.render(new Input[]{new Input(1,p,v,n,.65,0,inside)});out.write(d.pcm);
            }
        }
    }
    public static void main(String[] a)throws Exception{
        Profile[] all=profiles();
        for(int i=0;i<all.length;i++){
            Profile p=all[i];
            if(a.length>0&&a[0].equals("quick")){
                if(i==0||i==1||i==2||i==3||i==5)
                    record(p,"q"+keys[i],false,24,false);
                continue;
            }
            generate(p,i);
            for(boolean in:new boolean[]{false,true})record(p,keys[i]+(in?"i":"o"),in,80/p.accel+1,false);
        }
        if(a.length==0){
            record(all[0],"brake",true,80/all[0].decel+1,true);
            Profile p=Pack.copy(all[0]);p.motorEnabled=true;record(p,"mechanical",false,80/p.accel+1,false);
        }
    }
}
