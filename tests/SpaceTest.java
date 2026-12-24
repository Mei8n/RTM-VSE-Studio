package jp.rtmvvvf;
import static jp.rtmvvvf.Config.*;
import static jp.rtmvvvf.Dsp.*;
import java.util.*;
import java.io.*;
import java.nio.*;
import java.util.zip.*;
import javax.swing.SwingUtilities;
import java.nio.charset.StandardCharsets;

public class SpaceTest {
    static void ok(boolean b,String m){if(!b)throw new AssertionError(m);}
    static final String title="225-Exterior-094";
    static Profile setup()throws Exception{
        Project doc=Project.load(new File("projects","u_225.rtmstudio"));
        Profile p=doc.config.profiles.get(doc.config.defaultProfile);
        ok(!p.modal.exteriorFX,"legacy bypass");
        for(Stage a:p.power)a.spread=0;
        for(Stage a:p.brake)a.spread=0;
        p.ripple=0;p.modal.exteriorFX=true;
        p.motorEnabled=false;p.clipOn=false;p.check();
        doc.tag="space225";doc.inside=false;doc.tab=25;
        File file=new File("projects",title+".rtmstudio");doc.save(file);
        Project reload=Project.load(file);
        Profile q=reload.config.profiles.get(reload.config.defaultProfile);
        ok(q.modal.exteriorFX&&q.modal.paths==.50&&q.modal.rt60==.49,"save");
        File bundle=new File(title+"-RTM.zip");
        Pack.export(bundle,q,"space225",false,false,x->{});
        try(ZipFile z=new ZipFile(bundle);Reader r=new InputStreamReader(z.getInputStream(z.getEntry("config/rtmvvvf-profiles/JS_space225.json")),StandardCharsets.UTF_8)){
            Profile g=G.fromJson(r,Profile.class);g.check();
            ok(g.modal.exteriorFX&&Arrays.equals(render(q,false,1300),render(g,false,1300)),"RTM parity");
        }
        System.out.println("Old profile dry, project and RTM roundtrip matched");
        return q;
    }
    static byte[] render(Profile p,boolean cabin,int blocks){
        Dsp d=new Dsp();byte[] a=new byte[blocks*N*4];
        for(int b=0;b<blocks;b++){
            d.render(new Input[]{new Input(1,p,.023*b,5,.65,0,cabin)});
            System.arraycopy(d.pcm,0,a,b*N*4,N*4);
        }
        return a;
    }
    static void raw(String file,byte[] b)throws Exception{try(FileOutputStream o=new FileOutputStream("clips/"+file)){o.write(b);}}
    static void record(Profile q)throws Exception{
        Profile dry=Pack.copy(q);dry.modal.exteriorFX=false;
        Profile roof=Pack.copy(q);
        roof.modal.paths=.68;roof.modal.hall=.57;roof.modal.motion=.52;roof.modal.rt60=.85;
        Profile flat=Pack.copy(q);flat.modal.motion=0;flat.modal.hall=0;
        String[] labels={"Dry","Reflections","Platform","Roof"};
        Profile[] ps={dry,flat,q,roof};
        for(int k=0;k<ps.length;k++)raw("Studio-"+labels[k]+".pcm",render(ps[k],false,2000));
        ok(Arrays.equals(render(dry,true,500),render(q,true,500)),"unaffected cabin");
        Profile motor=Pack.copy(q);motor.pwmEnabled=false;motor.motorEnabled=true;
        byte[] engine=render(motor,false,500);motor.modal.exteriorFX=false;
        ok(!Arrays.equals(engine,new byte[engine.length])&&Arrays.equals(engine,render(motor,false,500)),"unaffected motor");
        Dsp a=new Dsp(),b=new Dsp();a.trace=new Trace();b.trace=new Trace();
        for(int i=0;i<1150;i++){
            a.render(new Input[]{new Input(1,dry,i*.023,5,.6,0,false)});
            b.render(new Input[]{new Input(1,q,i*.023,5,.6,0,false)});
            if(i%50==0)ok(Arrays.equals(a.trace.line,b.trace.line)&&Arrays.equals(a.trace.pwm,b.trace.pwm),"PWM drift");
        }
        ok(!Arrays.equals(a.pcm,b.pcm),"wet");
        for(int i=0;i<200;i++)b.render(NONE);
        ok(Arrays.equals(b.pcm,new byte[b.pcm.length]),"tail");
        System.out.println("Cabin, motor and pre-FX voltage/pressure matched. FX output changed. Silence OK.");
        if(!new File("q2.raw").exists())return;
        byte[] data=java.nio.file.Files.readAllBytes(new File("q2.raw").toPath());
        for(int k=0;k<ps.length;k++){
            FloatBuffer src=ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer();
            ByteBuffer out=ByteBuffer.allocate(data.length*2).order(ByteOrder.LITTLE_ENDIAN);
            Exterior f=new Exterior(1);
            for(int j=0;j<2000;j++){
                Modal.Settings m=ps[k].modal;
                boolean active=f.begin(m,j*.023,true);
                for(int i=0;i<N;i++){
                    double x=src.get();
                    if(active)f.run(x,m,0);
                    out.putFloat((float)(x*f.direct+f.left));out.putFloat((float)(x*f.direct+f.right));
                }
            }
            raw("Q2-"+labels[k]+".raw",out.array());
        }
    }
    static void bench(Profile p,boolean on,int count){
        p=Pack.copy(p);p.modal.exteriorFX=on;
        Dsp d=new Dsp();Input[][] events=new Input[400][count];
        for(int j=0;j<400;j++)for(int i=0;i<count;i++)events[j][i]=new Input(i+1,p,10+(.09*j+i*4)%35,5,.20,0,false);
        long[] times=new long[1200];long sum=0;int over=0;
        for(int i=-450;i<times.length;i++){
            Input[] e=events[(i+800)%400];
            long t=System.nanoTime();d.render(e);long dt=System.nanoTime()-t;
            if(i>=0){times[i]=dt;sum+=dt;if(dt>10000000L)over++;}
        }
        Arrays.sort(times);
        System.out.printf(Locale.ROOT,"voices %d, FX %s, mean %.3f p50 %.3f p99 %.3f max %.3f ms over10 %d/1200%n",count,on,sum/1200e6,times[599]/1e6,times[1187]/1e6,times[1199]/1e6,over);
    }
    public static void main(String[] args)throws Exception{
        Profile q=setup();record(q);
        SwingUtilities.invokeAndWait(()->{
            Studio ui=new Studio();
            try{
                File f=new File("projects",title+".rtmstudio");
                ui.projects.install(Project.load(f),f);
                ok(ui.tabs.getSelectedIndex()==25&&ui.tabs.getTitleAt(25).equals("車外環境")&&ui.current.modal.exteriorFX,"UI");
                System.out.println("Studio project opens on exterior tab");
            }catch(Exception e){throw new RuntimeException(e);}finally{ui.clock.stop();}
        });
        bench(q,false,8);bench(q,true,8);bench(q,true,16);
    }
}
