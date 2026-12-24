package jp.rtmvvvf;
import static jp.rtmvvvf.Dsp.*;
import static jp.rtmvvvf.Config.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
public class FieldTest {
 static void check(boolean x,String why){if(!x)throw new AssertionError(why);}
 static Profile reference(int solo){
    Profile p=new Profile();
    p.field.enabled=true;p.slipHz=2;p.poles=4;p.stereo=p.chorus=p.reverb=p.ripple=p.saturation=p.even=0;
    p.power=new Stage[]{async(0,1000,1000,0,.53,.53),off(80)};p.brake=copy(p.power);
    p.field.nMin=p.field.nMax=2;p.field.early=0;p.field.center=1;
    p.field.bands[solo].solo=true;p.hq=true;p.check();return p;
 }
 static int[] signal(Profile p,double fr){
    Dsp d=new Dsp();
    Input[] a={new Input(1,p,fr/p.shaft(1),5,.6,0,false)};
    int[] out=new int[SR];
    for(int b=-35;b<100;b++){
        d.render(a);
        if(b>=0)for(int i=0;i<N;i++)out[b*N+i]=(short)((d.pcm[i*4]&255)|(d.pcm[i*4+1]<<8));
    }
    return out;
 }
 static double amp(int[] x,int f){
    double r=0,i=0;
    for(int j=0;j<x.length;j++){double w=TAU*f*j/SR;r+=Math.cos(w)*x[j];i+=Math.sin(w)*x[j];}
    return 2*Math.hypot(r,i)/x.length;
 }
 static void line(int[] x,int hz){
    double a=amp(x,hz);int best=hz;
    for(int f=hz-3;f<=hz+3;f++)if(amp(x,f)>amp(x,best))best=f;
    System.out.printf(Locale.ROOT," %d/%d(%.1f)",hz,best,a);
    check(a>.45&&best==hz,"line "+hz);
 }
 static void parity(String name,String tag)throws Exception{
    Project d=Project.load(new File("projects",name+".rtmstudio"));
    Profile p=d.config.profiles.get(d.config.defaultProfile);
    String key="JS_"+tag;
    Path tmp=Files.createTempDirectory("rtmmodel");
    Path json=tmp.resolve(key+".json");
    try(ZipFile z=new ZipFile("examples/"+tag+"_ogg.zip");InputStream in=z.getInputStream(z.getEntry("config/rtmvvvf-profiles/"+key+".json"))){
       Files.copy(in,json);
    }
    Config rt=Config.defaults();rt.extra(tmp.toFile());
    Files.delete(json);Files.delete(tmp);
    Profile q=rt.profiles.get(key);
    check(p.radiation.enabled&&G.toJson(p.radiation).equals(G.toJson(q.radiation))&&!q.motorEnabled,"radiation and OGG routing");
    check(p.field.enabled&&G.toJson(p.field).equals(G.toJson(q.field)),"runtime settings");
    Dsp a=new Dsp(),b=new Dsp();
    for(int j=0;j<600;j++){
       int n=j<260?5:j<300?0:-7;
       double km=j<300?j*.19:(600-j)*.19;
       a.render(new Input[]{new Input(1,p,km,n,.65,0,j%170>80)});
       b.render(new Input[]{new Input(1,q,km,n,.65,0,j%170>80)});
       check(Arrays.equals(a.pcm,b.pcm),"shared path PCM "+tag+" "+j);
    }
    File temp=File.createTempFile("studio",".rtmstudio");
    p.field.bands[2].mute=true;p.field.bands[3].solo=true;p.radiation.panelHz=653;p.radiation.air=.13;p.field.k=2;p.field.zs=92;p.field.bands[3].q=9.7;
    d.save(temp);
    Profile saved=Project.load(temp).config.profiles.get(d.config.defaultProfile);
    check(G.toJson(p.field).equals(G.toJson(saved.field))&&G.toJson(p.radiation).equals(G.toJson(saved.radiation)),"reload");
    temp.delete();System.out.println(tag+" shared PCM 288000 frames matched, save/load OK");
 }
 static void transition(){
    Profile p=reference(1);
    p.sync=true;p.field.early=.5;
    p.power=new Stage[]{async(0,1000,1000,0,.53,.53),new Stage(17,9,1,.53,.53),off(50)};
    Voice voice=new Voice(0);
    double[] a=new double[N],b=new double[N],send=new double[N];
    double max=0,err=0,last=0,step=0;
    for(int i=0;i<800;i++){
       double fr=5+10*(1-Math.abs(i-400)/400.);
       double v=fr/p.shaft(1);
       double before=voice.field.spins,shaft=i==0?fr:voice.field.fr;
       double phase=before;
       for(int j=0;j<N;j++){shaft+=.00055*(fr-shaft);phase+=shaft*38/SR;}
       Arrays.fill(a,0);voice.add(new Input(1,p,v,5,.65,0,false),a,b,send);
       err=Math.max(err,Math.abs(Math.IEEEremainder(phase-voice.field.spins,1)));
       for(int j=0;j<N;j++){
           double diff=Math.abs(a[j]-last);
           max=Math.max(max,diff);
           if(j==0&&Math.abs(v-17)<.1)step=Math.max(step,diff);
           last=a[j];
       }
    }
    System.out.printf(Locale.ROOT,"5-15-5 r/s A/9P/A: phase error %.3g cycles, boundary step %.5f, max sample step %.5f%n",err,step,max);
    check(err<1e-10&&max<.25&&step<.12,"discontinuity");
 }
 public static void main(String[] args)throws Exception{
    System.out.println("Hz expected/measured (PCM peak units)");
    for(int r:new int[]{5,10,15}){
       int e=2*r+2,z=38*r;
       int[] slot=signal(reference(1),r),mix=signal(reference(2),r),pwm=signal(reference(0),r);
       System.out.print("fr="+r+" slot");line(slot,z);
       System.out.print(" PWM");line(pwm,2000);
       System.out.print(" mixed");
       for(int sign:new int[]{-1,1})for(int side:new int[]{-3,-1,1,3})line(mix,2000+sign*(z+side*e));
       System.out.println();
    }
    Profile p=reference(1);
    double v=10/p.shaft(1);
    check(p.freq(v,5)==22&&p.freq(v,-7)==18,"slip");
    int[] pure=signal(p,10);p.power[0].spread=90;p.power[0].intervalMs=0;
    check(Arrays.equals(pure,signal(p,10)),"carrier leaked to pure slot");
    p.teeth=20;check(p.meshHz(v)==200&&p.shaft(v)==10&&Arrays.equals(pure,signal(p,10)),"pinion isolation");
    p.gears(16,96,860);
    check(Math.abs(p.meshHz(v)-v*96/(3.6*Math.PI*.86))<1e-8,"axle");
    Profile alt=reference(2);
    int[] fixed=signal(alt,10);alt.power[0].spread=90;alt.power[0].intervalMs=0;
    check(!Arrays.equals(fixed,signal(alt,10)),"no jitter in mixed");
    for(Motor.Kind kind:new Motor.Kind[]{Motor.Kind.PMSM,Motor.Kind.SynRM,Motor.Kind.DC}){
       p.motor=kind;check(p.slip()==0&&Arrays.equals(signal(p,10),new int[SR]),"wrong motor");
    }
    p=reference(2);p.field.bands[2].mute=true;
    check(Arrays.equals(signal(p,10),new int[SR]),"mute");
    p=reference(1);p.field.mode=24;
    check(Arrays.equals(signal(p,10),new int[SR]),"spatial rejection");
    Profile a=Config.defaults().profiles.get(West.T),b=Pack.copy(a);a.field.enabled=false;check(b.field.enabled,"225 default");
    check(Arrays.equals(signal(a,21),signal(b,21)),"9P altered");
    Profile m=Config.defaults().profiles.get(West.M),m1=Pack.copy(m);m.field.enabled=false;check(m1.field.enabled,"223 default");
    check(Arrays.equals(signal(m,36),signal(m1,36)),"1P altered");
    System.out.println("jitter, mute, spatial selection, slip, gears, motor types, steady 9P/1P OK");
    transition();
    parity("JR223-Mitsubishi-085","jr223_m2");parity("JR225-Toyo-085","jr225_toyo");parity("JR223-Hitachi-085","jr223_h3");
 }
}
