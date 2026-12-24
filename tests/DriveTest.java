package jp.rtmvvvf;
import javax.script.*;
import javax.swing.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import static jp.rtmvvvf.Dsp.*;
import jp.ngt.rtm.entity.train.EntityTrainBase;
import jp.ngt.rtm.sound.SoundUpdaterTrain;
import jp.ngt.ngtlib.util.NGTUtilClient;

public class DriveTest {
 static void ok(boolean x,String message){if(!x)throw new AssertionError(message);}
 static double energy(Dsp d){return PcmTestSupport.energy(d,0)/480.;}
 static void checkMotor(Config.Profile p)throws Exception{
    Dsp d=new Dsp();d.trace=new Trace();d.bed=new Bed();
    for(int n:new int[]{0,5,-7,0,-8}){
        Input[] arr={new Input(1,p,100,n,.7,0,true)};
        for(int i=0;i<60;i++)d.render(arr);
        ok(energy(d)>20,"no motor "+p.motor+" "+n);
    }
    for(int i=0;i<100;i++)d.render(NONE);
    ok(energy(d)==0,"stop tail");
 }
 static void js(File file,String tag,boolean hybrid)throws Exception{
    Config cfg=Config.defaults();cfg.previewRidden=false;
    Path dir=Files.createTempDirectory("bridge");String key="JS_"+tag;
    try(ZipFile zip=new ZipFile(file)){
        String domain="drv_"+tag;
        Path json=dir.resolve(key+".json");
        try(InputStream in=zip.getInputStream(zip.getEntry("config/rtmvvvf-profiles/"+key+".json"))){Files.copy(in,json);}
        cfg.extra(dir.toFile());Files.delete(json);Files.delete(dir);
        ok(cfg.profiles.containsKey(key)&&cfg.profiles.get(key).motorOn()!=hybrid,"config");
        ScriptEngine se=new javax.script.ScriptEngineManager().getEngineByName("nashorn");
        se.eval("load('nashorn:mozilla_compat.js');");
        try(Reader reader=new InputStreamReader(zip.getInputStream(zip.getEntry("assets/minecraft/scripts/sound_"+domain+".js")),"UTF-8")){se.eval(reader);}

        EntityTrainBase train=new EntityTrainBase();SoundUpdaterTrain su=train.getSu();
        for(int n:new int[]{5,0,-2,-8}){
            su.notch=n;
            for(int i=0;i<310;i++){
                su.speed=i*.5f;
                ((Invocable)se).invokeFunction("onUpdate",su);
                if(!hybrid)ok(su.playing.contains("train.313_cp")==su.isComplessorActive()&&su.playing.contains("train.223_run_tunnel")==su.inTunnel(),"aux");
                if(hybrid){
                    ok(su.playing.size()<=6&&(su.playing.isEmpty()==(su.speed<=2)),"OGG control "+i);
                    for(String id:su.playing){
                        ok(zip.getEntry("assets/"+domain+"/sounds/"+id+".ogg")!=null,"missing "+id);
                        if(n==0||n==-8)ok(id.startsWith("roll"),"coast");
                    }
                }
            }
        }
        su.speed=0;((Invocable)se).invokeFunction("onUpdate",su);ok(su.playing.isEmpty(),"failed to stop");
        
    }
 }
 public static void main(String[] args)throws Exception{
    Config cfg=Config.defaults();Config.Profile p=cfg.profiles.get("MIX-WMT102B");
    for(Config.Profile q:cfg.profiles.values())if(q.motorOn())checkMotor(q);
    double[] test=new double[N];test[0]=1;Response ir=new Response();float[] taps=new float[2050];taps[0]=1;taps[479]=.5f;taps[480]=-.25f;taps[2049]=.1f;
    Response.Kernel kern=new Response.Kernel(taps);
    for(int i=0;i<6;i++){
        ir.run(test,kern,5);test[0]=0;
        for(int j=0;j<N;j++){int k=i*N+j-5;ok(Math.abs(ir.wet[j]-(k>=0&&k<taps.length?taps[k]:0))<1e-6,"IR");}
    }
    p.threeLevel=true;
    Voice v=new Voice(1);v.configure(p);ok(v.compare(0,.3,100)==0&&v.compare(.75,0,100)==1,"3L");
    p.threeLevel=false;
    SwingUtilities.invokeAndWait(()->{
        Studio st=new Studio();Easy e=st.easy;
        for(int k=0;k<5;k++){e.sound.setSelectedIndex(k);
            for(int j=0;j<6;j++){e.sync.setSelectedIndex(j);e.apply();st.p().check();e.undo.doClick(0);}
        }
        st.showMonitor(true);st.step(-1);ok(!st.cycle.isSelected()&&st.notch.getSelectedIndex()==1,"down");
        st.step(1);ok(st.notch.getSelectedIndex()==0,"up");
        for(int j=0;j<20;j++)st.step(-1);
        ok(st.notch.getSelectedIndex()==13,"end");
    });
    File dir=Files.createTempDirectory("Drive").toFile();
    File m=new File(dir,"test.zip");Loops loops=Pack.render(p,t->{});
    Pack.save(m,z->Pack.bank(z,loops));p.loops=Pack.read(m);p.useLoops=true;checkMotor(p);
    m.delete();dir.delete();
    for(Samples.Row row:Samples.bank.rows){float[] data=Samples.build(row);double sum=0;for(float f:data)sum+=f*f;ok(sum>0&&Double.isFinite(sum),"sample");}
    System.out.println("Drive, all 43 samples, loops, 3L, IR, easy and notch OK");
    if(args.length>0){
        File out=new File("examples");cfg.save(new File(out,"rtmvvvf.json"));
        for(boolean ogg:new boolean[]{false,true}){
            String name=ogg?"west_ogg":"west_live";
            File dest=new File(out,name+".zip");boolean encoded=Pack.export(dest,p,name,ogg,!ogg,t->{});
            if(encoded)js(dest,name,ogg);else System.out.println("OGG optional, FFmpeg missing");
        }
        System.out.println("Generated scripts tested");
        p.accel=9;p.decel=10;p.autoTop=110;p.coastSec=1.5;
        Studio.renderWave(new File("../mix4.wav"),p,.75,true);
        p.useLoops=false;
        Studio.renderWave(new File("../live4.wav"),p,.75,true);
        for(int count:new int[]{1,4,8}){
            Dsp d=new Dsp();Input[] voices=new Input[count];
            for(int i=0;i<count;i++)voices[i]=new Input(i,p,16,5,.45,0,true);
            for(int i=0;i<55;i++)d.render(voices);
            long start=System.nanoTime();for(int i=0;i<200;i++)d.render(voices);
            System.out.println(count+" voices, ms per 10ms = "+(System.nanoTime()-start)/2.e8);
        }
    }
 }
}
