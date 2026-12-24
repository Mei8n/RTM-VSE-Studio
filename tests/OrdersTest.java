package jp.rtmvvvf;
import static jp.rtmvvvf.Config.*;
import static jp.rtmvvvf.Dsp.*;
import java.util.*;
import java.nio.file.*;
import java.io.*;
import java.util.zip.*;
import javax.swing.*;
import jp.ngt.rtm.entity.train.EntityTrainBase;

public class OrdersTest {
    static void check(boolean x,String label){if(!x)throw new AssertionError(label);}
    static void parity(Profile p,Profile q){
        Dsp a=new Dsp(),b=new Dsp();
        boolean heard=false;
        for(int i=0;i<570;i++){
            int n=i<250?5:i<280?0:i<310?3:-7;
            double v=i<310?Math.min(80,i*.36):Math.max(0,80-(i-310)*.31);
            a.render(new Input[]{new Input(7,p,v,n,.65,0,i%130<65)});
            b.render(new Input[]{new Input(7,q,v,n,.65,0,i%130<65)});
            check(Arrays.equals(a.pcm,b.pcm),"PCM "+i);
            for(byte d:a.pcm)heard|=d!=0;
        }
        check(heard,"empty");
        for(int i=0;i<150;i++)a.render(NONE);
        check(Arrays.equals(a.pcm,new byte[a.pcm.length]),"tail");
    }
    static void bank(int j,File dest,Config c)throws Exception{
        String tag=StudioPresets.tags[j],name=StudioPresets.names[j];
        Config t=new Config();t.defaultProfile=name;
        Profile p=c.profiles.get(name);t.profiles.put(name,p);
        Project doc=new Project(t);doc.tab=22;doc.tag=tag;doc.inside=true;doc.kind=0;
        File f=new File(dest,tag+".rtmstudio");doc.save(f);
        Profile opened=Project.load(f).config.profiles.get(name);
        String key="JS_"+tag;
        File cfg=new File(dest,"config");cfg.mkdirs();
        File zip=new File(dest,tag+"-RTM.zip");
        Pack.export(zip,opened,tag,false,false,x->{});
        try(ZipFile z=new ZipFile(zip);InputStream input=z.getInputStream(z.getEntry("config/rtmvvvf-profiles/"+key+".json"))){
            Files.copy(input,new File(cfg,key+".json").toPath(),StandardCopyOption.REPLACE_EXISTING);
        }
        Config game=Config.defaults();game.extra(cfg);Profile q=game.profiles.get(key);
        check(q!=null&&q.orders.enabled&&G.toJson(p.orders).equals(G.toJson(q.orders)),tag);
        parity(p,q);
        System.out.println(tag+" project -> RTM ZIP -> profile & PCM match OK, rows="+p.orders.lines.length);
    }
    static void gui(File dir)throws Exception{
        SwingUtilities.invokeAndWait(()->{
            Studio s=new Studio();
            try{
                StudioOrders ui=(StudioOrders)s.tabs.getComponentAt(22);
                for(String tag:StudioPresets.tags){
                    Project d=Project.load(new File(dir,tag+".rtmstudio"));s.projects.install(d,null);
                    check(ui.tones.getRowCount()==s.current.orders.lines.length,tag);
                }
                ui.insert(false);
                int r=ui.chosen;
                ui.tones.setValueAt("9",r,1);ui.tones.setValueAt("18",r,4);
                ui.tones.setValueAt("1.85",r,13);ui.point(true);ui.points.setValueAt("-17.25",1,1);
                ui.peak(true);
                int k=ui.peaks.getRowCount()-1;ui.peaks.setValueAt("613",k,1);
                ui.peaks.setValueAt("-8",k,2);
                check(s.current.orders.peaks[k].q>0,"invalid Q");
                ui.remove();check(ui.tones.getRowCount()==r+1,"reference");
                File f=new File(dir,"test.rtmstudio");Project.capture(s).save(f);
                Project d=Project.load(f);s.projects.install(d,f);
                Orders.Settings a=s.current.orders;
                check(a.lines[r].e==18&&a.lines[r].hit==1.85&&a.lines[r].curve[1][1]==-17.25&&a.peaks[k].hz==613,"edit/save");
                check(f.delete(),"tmp");
                System.out.println("Studio: editor, peak links, validation, save/reopen OK");
            }catch(Exception e){throw new RuntimeException(e);}
            finally{s.clock.stop();}
        });
    }
    static void unit(Profile p){
        Orders o=new Orders(0);
        Orders.Settings t=new Orders.Settings();t.enabled=true;
        Orders.Line l=new Orders.Line();l.mode="9";l.hit=1.85;l.core=1;l.am=l.fm=0;l.dir="P";
        t.lines=new Orders.Line[]{l};t.leak=0;t.echo=0;t.scatter=0;t.check();
        Profile q=Pack.copy(p);q.orders=t;o.configure(t);
        Orders b=new Orders(0);Orders.Settings clean=G.fromJson(G.toJson(t),Orders.Settings.class);
        clean.lines[0].hit=0;b.configure(clean);
        double early=0,late=0;
        double[] x=new double[N],y=new double[N],base=new double[N],out=new double[N];
        for(int j=0;j<120;j++){
            Input in=new Input(1,q,j<10?22:24,5,1,0,true);o.render(q,in,x,y);b.render(q,in,base,out);
            for(int u=0;u<N;u++){
                if(j<10)check(x[u]==0,"offstage");
                if(j>=10&&j<16)early+=x[u]*x[u]-base[u]*base[u];
                if(j>80)late+=Math.abs(x[u]-base[u]);
            }
        }
        check(early>.01&&late<.0001,"entry response "+early+" "+late);
        for(int i=0;i<3;i++)o.render(q,new Input(1,q,28,-6,1,0,true),x,y);
        for(double a:x)check(a==0,"direction");
        System.out.println("9P attack, decay, direction, quiet before switch OK");
    }
    public static void main(String[] args)throws Exception{
        File dir=args.length>0?new File(args[0]):Files.createTempDirectory("orders").toFile();dir.mkdirs();
        Config c=Config.defaults();StudioPresets.install(c);
        for(int j=0;j<5;j++)bank(j,dir,c);
        unit(c.profiles.get(StudioPresets.names[1]));gui(dir);
    }
}
