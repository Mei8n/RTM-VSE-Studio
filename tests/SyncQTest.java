package jp.rtmvvvf;
import java.io.*;
import java.util.*;
import java.util.zip.*;
import java.awt.*;
import javax.swing.*;
import static jp.rtmvvvf.Config.*;
import static jp.rtmvvvf.Dsp.*;
public class SyncQTest {
    static void ok(boolean x,String msg){if(!x)throw new AssertionError(msg);}
    static double smooth(double x){x=Math.max(0,Math.min(1,x));return x*x*(3-2*x);}
    static double bell(double x){return Math.exp(-.5*x*x);}
    // Periodic offline mechanical sources only. No switching, carrier or control audio.
    static Loops makeBank(Profile p){
        Loops m=new Loops(Loops.count(p.autoTop),"Q / IM "+p.teeth+"T");
        Random rng=new Random(910);
        for(int i=0;i<m.count;i++){
            double v=Loops.REF[i],f=p.shaft(v),u=Math.min(1.5,Math.pow(v/43,1.06));
            int rotations=Math.max(2,(int)Math.round(1.15*f)),len=(int)Math.round(SR*rotations/f);
            float[] roll=m.roll[i]=new float[len],pull=m.pull[i]=new float[len],brake=m.brake[i]=new float[len];
            double a=(.1+.068*bell((p.teeth*f-398)/46)+.03*bell((p.teeth*f-585)/70))*smooth((v-8)/27);
            double b=(.092+.034*bell((12*f-310)/42))*smooth((v-7)/24);
            double noise1=0,noise2=0;
            for(int j=0;j<len;j++){
                double z=TAU*j/len,theta=rotations*z,gear=p.teeth*theta+.04*Math.sin(3*z);
                double mesh=a*(Math.sin(gear)+.32*Math.sin(2*gear)+.12*Math.sin(3*gear));
                double motor=b*(Math.sin(12*theta+.06*Math.sin(5*z))+.25*Math.sin(24*theta)+.37*Math.sin(4*theta));
                double whine=.012*smooth((v-12)/43)*Math.sin(44*theta);
                double s=rng.nextGaussian();noise1+=.029*(s-noise1);noise2+=.16*(s-noise2);
                double wind=(.175*noise1+.029*noise2+.003*s)*u*smooth(Math.min(j,len-j)/650.);
                roll[j]=(float)(wind+.24*mesh+.84*motor+whine);
                pull[j]=(float)(wind+mesh+motor+whine);
                brake[j]=(float)(wind+.85*mesh+.95*motor+whine);
            }
        }
        return m;
    }
    static Profile profile(Project d){return d.config.profiles.get(d.config.defaultProfile);}
    static Profile sample(String name)throws Exception{
        Project doc=Project.load(new File("projects",name.equals("225")?"225-Exterior-094.rtmstudio":"u_"+(name.equals("209")?"207":name)+".rtmstudio"));
        Profile p=profile(doc);ok(!p.modal.syncBody,"legacy off");
        if(name.equals("209")){
            p.slipHz=2.2;p.ratio=99./14;p.accel=2.5;p.ripple=0;
            p.power=new Stage[]{async(0,365,365,0,.06,.35),async(15.3,365,520,0,.35,.43),new Stage(21.5,9,1,.43,.65),new Stage(32,5,1,.65,.84),new Stage(42.2,3,1,.84,.93),new Stage(47,WIDE,1,.93,.99),off(50)};
            p.brake=Config.copy(p.power);
        }
        if(name.equals("66"))p.accel=3.25;
        if(name.equals("arc"))p.accel=2.8;
        p.modal.rtmExterior=p.modal.enabled=p.modal.exteriorFX=p.modal.syncBody=true;p.modal.syncFill=.50;
        p.motorEnabled=p.useLoops=p.sync=true;p.clipOn=false;p.motorGain=.78;p.loops=makeBank(p);
        doc.tag="q"+name;doc.tab=25;doc.time=doc.velocity=0;doc.kind=1;doc.inside=doc.hold=doc.visual=false;doc.auto=true;
        doc.check();File out=new File("projects","Q-"+name.toUpperCase(Locale.ROOT)+".rtmstudio");
        doc.save(out);Project again=Project.load(out);Profile q=profile(again);
        ok(q.modal.syncBody&&q.modal.syncFill==.5&&q.baked(),"saved Q");
        File zip=new File("RTM/Q-"+name.toUpperCase(Locale.ROOT)+".zip");
        boolean ogg=Pack.export(zip,q,doc.tag,true,false,x->{});
        ok(ogg,"OGG encode failed");
        try(ZipFile z=new ZipFile(zip);Reader r=new InputStreamReader(z.getInputStream(z.getEntry("config/rtmvvvf-profiles/JS_"+doc.tag+".json")),"UTF-8")){
            Profile j=G.fromJson(r,Profile.class);j.check();
            ok(!j.motorEnabled&&j.modal.rtmExterior&&j.modal.syncBody,"mod PCM must exclude OGG bank");
            ok(Arrays.equals(SpaceTest.render(q,false,1900),SpaceTest.render(j,false,1900)),"Studio vs RTM");
            System.out.println(name+" saved. "+z.stream().filter(e->e.getName().endsWith(".ogg")).count()+" OGGs. Magnetic PCM identical in RTM export.");
        }
        return q;
    }
    static void preview(Profile p,String name)throws Exception{
        Dsp d=new Dsp();d.bed=new Dsp.Bed();
        try(OutputStream out=new BufferedOutputStream(new FileOutputStream("validate/"+name+".pcm"))){
            int blocks=(int)(100*(name.equals("225")?64:name.equals("223h")?52:60)/p.accel);
            for(int j=0;j<blocks;j++){
                d.render(new Input[]{new Input(1,p,j*p.accel/100,5,.65,0,false)});
                out.write(d.pcm);
            }
        }
    }
    static AbstractButton find(Container c,String tag){
        for(Component x:c.getComponents()){
            if(x instanceof AbstractButton&&tag.equals(x.getName()))return (AbstractButton)x;
            if(x instanceof Container){AbstractButton b=find((Container)x,tag);if(b!=null)return b;}
        }
        return null;
    }
    static void ui()throws Exception{
        SwingUtilities.invokeAndWait(()->{
            Studio app=new Studio();
            try{
                File file=new File("projects","Q-225.rtmstudio");
                app.projects.install(Project.load(file),file);
                ok(app.tabs.getSelectedIndex()==25&&app.current.modal.syncBody&&app.current.baked()&&!app.cabin.isSelected(),"view");
                for(int i:new int[]{0,2,1}){
                    find(app,"fill"+i).doClick(0);ok(app.current.modal.syncFill==i*.5,"button "+i);
                }
                find(app,"syncBody").doClick(0);ok(!app.current.modal.syncBody,"bypass");
                find(app,"syncBody").doClick(0);ok(app.current.modal.syncBody,"enable");
                System.out.println("Headless Studio load, view, O/Q/P and bypass controls OK");
            }catch(Exception e){throw new RuntimeException(e);}finally{app.clock.stop();}
        });
    }
    static void check(Profile p)throws Exception{
        Profile legacy=Pack.copy(p);legacy.modal.syncBody=false;legacy.motorEnabled=false;
        Profile q=Pack.copy(p);q.motorEnabled=false;
        ok(Arrays.equals(SpaceTest.render(q,true,1650),SpaceTest.render(legacy,true,1650)),"cabin changed");
        ok(Arrays.equals(SpaceTest.render(q,false,1013),SpaceTest.render(legacy,false,1013)),"async changed");
        ok(!Arrays.equals(SpaceTest.render(q,false,1350),SpaceTest.render(legacy,false,1350)),"no effect");
        Dsp d=new Dsp(); d.trace=new Trace();Dsp base=new Dsp();base.trace=new Trace();
        for(int i=0;i<2200;i++){
            double v=i<1000?i*.067:Math.max(0,(2000-i)*.067);int n=i<1000?5:i<1030?0:-6;
            d.render(new Input[]{new Input(11,q,v,n,.65,0,false)});
            base.render(new Input[]{new Input(11,legacy,v,n,.65,0,false)});
            if(i%20==0)ok(Arrays.equals(base.trace.line,d.trace.line),"PWM drift");
        }
        for(int j=0;j<240;j++)d.render(NONE);
        ok(Arrays.equals(d.pcm,new byte[N*4]),"stale sound");
        System.out.println("Cabin and asynchronous PCM, voltage trace, coast, deceleration and silence checks OK");
    }
    static void bench(Profile p,int count){
        Dsp d=new Dsp(); Input[][] events=new Input[300][count];
        for(int j=0;j<300;j++)for(int k=0;k<count;k++)events[j][k]=new Input(k+1,p,24+(k*3.3+.023*j)%28,5,.16,0,false);
        long[] times=new long[1500];long total=0;int over=0;
        for(int k=-600;k<times.length;k++){
            Input[] list=events[(k+600)%300];long start=System.nanoTime();d.render(list);long dt=System.nanoTime()-start;
            if(k>=0){times[k]=dt;total+=dt;if(dt>=10000000)over++;}
        }
        Arrays.sort(times);
        System.out.printf(Locale.ROOT,"Q=%b voices=%d mean=%.3f p99=%.3f max=%.3f ms over10=%d/%d%n",p.modal.syncBody,count,total/1.5e9,times[1484]/1e6,times[1499]/1e6,over,times.length);
    }
    public static void main(String[] args)throws Exception{
        new File("RTM").mkdirs();new File("validate").mkdirs();
        if(args.length==0)for(String n:new String[]{"225","223h","209","66","arc"})preview(sample(n),n);
        Profile p=profile(Project.load(new File("projects","Q-225.rtmstudio")));
        if(args.length==0||args[0].equals("check")){check(p);ui();}
        if(args.length==0||args[0].equals("bench")){
            p.modal.syncBody=false;bench(p,8);p.modal.syncBody=true;bench(p,8);bench(p,16);
        }
    }
}
