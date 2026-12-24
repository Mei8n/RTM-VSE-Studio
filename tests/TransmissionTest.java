package jp.rtmvvvf;
import static jp.rtmvvvf.Dsp.*;
import static jp.rtmvvvf.Motor.Coupling.*;
import java.io.*;
import java.util.*;
public class TransmissionTest {
    static void ok(boolean b,String what){if(!b)throw new AssertionError(what);}
    static byte[] stationary(Config.Profile p,int n,double v,int blocks){
        Dsp d=new Dsp();d.bed=new Bed();Input[] inputs={new Input(1,p,v,n,.65,0,true)};
        byte[] out=new byte[blocks*4*N];
        for(int i=0;i<blocks;i++){d.render(inputs);System.arraycopy(d.pcm,0,out,i*4*N,4*N);}
        return out;
    }
    static void check()throws Exception{
        Config cfg=Config.defaults();
        Config.Profile p=cfg.profiles.get("DDM・直接駆動");
        ok(p.direct()&&p.meshHz(110)==0&&Math.abs(p.shaft(120)*60-740.25)<1,"direct geometry");
        ok(p.freq(63,5)==p.freq(63,-4)&&p.freq(63,0)==p.shaft(63)*8,"synchronous");
        p.pwmEnabled=false;
        byte[] before=stationary(p,5,90,65);
        p.teeth=28;p.meshGain=2;p.gear=1;p.ratio=12;p.blades=31;p.slipHz=9;p.fanTone=2;
        ok(Arrays.equals(before,stationary(p,5,90,65)),"DDM leaked a mesh, fan or slip path");
        p.directPoles=22;ok(!Arrays.equals(before,stationary(p,5,90,65)),"pole control");
        Config.Profile t=cfg.profiles.get("MIX-MT75");
        t.pwmEnabled=false;byte[] open=stationary(t,0,120,90);t.quietTD=true;
        ok(!Arrays.equals(open,stationary(t,0,120,90)),"TD shroud");
        Transmission a=new Transmission();a.configure(t);a.command(t,1,60,true);ok(a.tail==0,"start");a.command(t,0,60,false);ok(a.tail>0,"unload");
        for(Motor.Coupling m:Motor.Coupling.values()){
            t.coupling=m;
            Motor k=new Motor(0);
            for(int speed:new int[]{1,5,30,80,130,200,400,0}){
                k.begin(new Input(1,t,speed,speed>80?-6:5,.8,0,true),t);
                for(int i=0;i<N;i++)ok(Double.isFinite(k.sample(.5,.6,1)),"finite");
            }
        }
        System.out.println("DDM gear isolation, load change, TD shape, drive sweep OK");
    }
    static void render(Config.Profile p,String fname,int duration,int curve)throws Exception{
        Dsp d=new Dsp();d.bed=new Bed();
        try(OutputStream out=new BufferedOutputStream(new FileOutputStream("../work/"+fname+".raw"))){
            for(int b=0;b<duration;b++){
                double t=b*.01;
                double v=curve==0?Math.max(0,Math.min(12+t*18,84)-Math.max(0,t-7.2)*18.9):curve==1?130:Studio.velocity(p,t);
                int n=curve==0?(t<5.2?5:t<7.2?0:-6):curve==1?(t<3?5:0):Studio.control(p,t);
                d.render(new Input[]{new Input(1,p,v,n,.65,0,true)});out.write(d.pcm);
            }
        }
    }
    public static void main(String[] args)throws Exception{
        check();if(args.length==0)return;
        Config cfg=Config.defaults();Config.Profile ref=cfg.profiles.get(Config.JR223);
        Config recipe=new Config();recipe.defaultProfile=Config.JR223;recipe.profiles.put(Config.JR223,ref);
        recipe.profiles.put(Config.EXPRESS,cfg.profiles.get(Config.EXPRESS));
        File file=new File("examples/JR223-Hitachi.json");recipe.save(file);
        Config read=Config.load(file);ok(read.profiles.get(Config.EXPRESS).autoTop==130&&read.profiles.get(read.defaultProfile).coupling==WN,"recipe");
        int j=0;
        for(Motor.Coupling m:new Motor.Coupling[]{TD,WN,HOLLOW,RIGHT,HUNG,DDM}){
            Config.Profile p=Pack.copy(cfg.profiles.get("MIX-IM"));p.coupling=m;p.pwmEnabled=false;
            p.gears(15,98,860);p.wnHighCoast=.11;p.wnCoast=.8;
            render(p,"compare"+j++,1200,0);
        }
        render(ref,"west130",800,1);
        render(cfg.profiles.get("MIX-WMT106A"),"next130",800,1);
        render(ref,"recipe", (int)Math.ceil(100*Studio.duration(ref)),2);
        for(String key:new String[]{"MIX-MT75",Config.JR223,"MIX-MT54","直角カルダン・IM","吊り掛け・直流","DDM・直接駆動"}){
            Config.Profile p=Pack.copy(cfg.profiles.get(key));p.pwmEnabled=false;
            render(p,"types"+p.coupling.name(),1200,0);
            String tag=p.coupling.name().toLowerCase(Locale.ROOT)+"_test";
            File zip=File.createTempFile("mech",".zip");
            try{Pack.export(zip,p,tag,false,true,x->{});DriveTest.js(zip,tag,false);}finally{zip.delete();}
        }
        System.out.println("Six live JS / config packs OK");
    }
}
