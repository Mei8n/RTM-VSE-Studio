package jp.rtmvvvf;
import java.io.*;
import java.util.*;
import java.util.zip.*;
import javax.script.*;
import static jp.rtmvvvf.Dsp.*;
import jp.ngt.rtm.sound.SoundUpdaterTrain;
import jp.ngt.rtm.entity.train.EntityTrainBase;
public class DetailTest {
    static void ok(boolean b,String msg){if(!b)throw new AssertionError(msg);}
    static String load(ZipFile f,String name)throws Exception{
        try(Scanner s=new Scanner(f.getInputStream(f.getEntry(name)),"UTF-8")){return s.useDelimiter("\\A").next();}
    }
    public static void main(String[] args)throws Exception{
        Config.Profile p=Config.defaults().profiles.get("MIX-WMT102B");
        double sum=0;for(double x:Voice.fir)sum+=x;ok(Math.abs(sum-1)<1.e-8,"fir DC gain");
        for(int f:new int[]{30000,48000,96000,144000}){
            double x=0,y=0;
            for(int j=0;j<Voice.fir.length;j++){
                x+=Math.cos(TAU*j*f/(8*SR))*Voice.fir[j];y+=Math.sin(TAU*j*f/(8*SR))*Voice.fir[j];
            }
            ok(Math.hypot(x,y)<.001,"stopband");
        }
        Config.Profile g=Config.defaults().profiles.get("MIX-MT68");
        g.motorEnabled=false;
        for(boolean three:new boolean[]{false,true}){
            g.threeLevel=three;
            Dsp d=new Dsp();
            for(int v:new int[]{2,3,6,12,19,30,40,51,63}){
                for(int i=0;i<120;i++)d.render(new Input[]{new Input(1,g,v,5,1,0,true)});
                ok((PcmTestSupport.energy(d,0)>100)==(v<61),"8x PWM "+v);
            }
        }
        p.joint=new float[7200];p.cp=new float[48000];p.joint[0]=.4f;
        for(int i=0;i<p.cp.length;i++)p.cp[i]=(float)(.22*Math.sin(TAU*128*i/SR));
        Effects e=new Effects();
        e.begin(new Input(1,p,90,5,1,0,false));
        for(int i=0;i<SR*3-1;i++)e.read(0);
        ok(e.shots==12,"distance "+e.shots);
        e.begin(new Input(1,p,0,0,1,0,false));
        for(int i=0;i<SR;i++)e.read(0);
        ok(e.shots==12,"stopped");
        File temp=File.createTempFile("test-aux",".zip");
        try{
            boolean encoded=Pack.export(temp,p,"test",false,true,t->{});
            try(ZipFile f=new ZipFile(temp)){
                String json=load(f,"vehicle-fragment.json");
                ok(json.contains("sound_JointReverb")&&json.contains("drv_test:joint"),"fragment");
                for(String id:new String[]{"joint","cp"}){
                    ok(f.getEntry("wav/"+id+".wav")!=null,"wav");
                    if(encoded)ok(f.getEntry("assets/drv_test/sounds/"+id+".ogg")!=null,"ogg");
                }
                ScriptEngine se=new javax.script.ScriptEngineManager().getEngineByName("nashorn");
                se.eval(load(f,"assets/minecraft/scripts/sound_drv_test.js"));
                SoundUpdaterTrain su=new EntityTrainBase().getSu();
                for(int v:new int[]{0,99,0}){su.speed=v;((Invocable)se).invokeFunction("onUpdate",su);
                    ok(su.playing.contains("cp")==su.isComplessorActive()&&!su.playing.contains("train.313_cp")&&!su.playing.contains("joint"),"custom CP");}
            }
            System.out.println("FIR / 8x / 2L & 3L / joint / CP verified. Vorbis="+encoded);
        }finally{temp.delete();}
        if(args.length>0){
            p.cp=p.joint=null;
            for(int voices:new int[]{1,8})for(boolean hq:new boolean[]{false,true}){
                p.hq=hq;Dsp d=new Dsp();Input[] a=new Input[voices];
                for(int i=0;i<voices;i++)a[i]=new Input(i,p,16+i*.2,5,.7,0,true);
                for(int j=0;j<90;j++)d.render(a);
                double[] t=new double[220];
                for(int j=0;j<t.length;j++){long s=System.nanoTime();d.render(a);t[j]=(System.nanoTime()-s)/1.e6;}
                Arrays.sort(t);System.out.printf(Locale.ROOT,"%d voices %dx median=%.3f ms p95=%.3f ms / 10 ms%n",voices,hq?8:4,t[110],t[209]);
            }
        }
    }
}
