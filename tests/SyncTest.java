package jp.rtmvvvf;
import java.io.File;
import static jp.rtmvvvf.Dsp.*;
public class SyncTest {
    static int checks;
    static void check(boolean b){if(!b)throw new AssertionError("SyncTest "+checks);checks++;}
    public static void main(String[] args)throws Exception{
        Config.Profile old=Config.load(new File("tests/v010.json")).profiles.get("sweep");
        check(!old.sync && old.level(28,5)==0 && old.level(23,5)>0);
        Config.Profile p=Config.load(new File("examples/rtmvvvf.json")).profiles.get("sweep");
        int[] modes={0,9,5,3,1,3,5,9,0};
        double[] speeds={20,30,40,50,65,53,42,31,20};
        Dsp d=new Dsp();
        for(int k=0;k<modes.length;k++){
            double v=speeds[k];int n=k<5?5:-5;
            check(p.pulses(v)==modes[k]);
            Input[] frame={new Input(0,p,v,n,1,0,false)};
            for(int i=0;i<100;i++)d.render(frame);
            int e=PcmTestSupport.energy(d,0);
            check(modes[k]==1?e==0:e>5000);
        }
        for(int mode:new int[]{45,27,15,11,9,7,5,3,4,22,57}){
            // Verify switching edges and periodicity of the 3-phase residual.
            int edges=0;
            for(int j=1;j<=48000;j++){
                double t=j/48000.,t0=(j-1)/48000.;
                if(.89*Math.sin(TAU*t)>Voice.triangle(mode*t+.25)
                  && .89*Math.sin(TAU*t0)<=Voice.triangle(mode*t0+.25))edges++;
            }
            check(edges==mode);
            Voice a=new Voice(0);double[] cycle=new double[960];
            for(int j=0;j<1920;j++){
                a.th=TAU*j/960;
                double x=a.excitation(mode,Math.sin(a.th),Math.cos(a.th),.89,50,260+j%400);
                if(j<960)cycle[j]=x;
                else if(Math.abs(x-cycle[j-960])>1e-8)throw new AssertionError("phase drift");
            }
        }
        p.sync=false;check(p.level(28,5)==0);
        Config.Profile prev=Config.load(new File("tests/v020.json")).profiles.get("sweep");
        check(prev.pulses(30)==9&&prev.pulses(40)==5&&prev.pulses(56)==3);
        for(Config.Profile q:Config.defaults().profiles.values()){
            for(double time=0;time<Studio.length(q);time+=.01)if(Studio.control(q,time)!=5)
                throw new AssertionError("Unexpected N");
            check(q.level(12,5)>0);
            check(Studio.advance(q,12,5,1)>12);
            check(Studio.advance(q,12,-7,1)<12);
            check(Studio.advance(q,0,-7,1)==0);
            check(Studio.advance(q,400,5,1)==400);
        }
        Config.Profile g=Config.defaults().profiles.get("GTO-45");
        check(g.pulses(3.1,5)==45 && g.pulses(3.1,-5)==0 && g.pulses(51,5)==Config.WIDE);
        Config.Profile drop=Config.defaults().profiles.get("DROP");
        check(drop.carrier(10,5)>drop.carrier(15,5)&&drop.carrier(15,5)<drop.carrier(27,5));
        check(drop.level(.5,-5)>0 && drop.level(0,-5)==0 && g.level(.5,-5)==0);
        check(drop.freq(.15,-5)>0 && drop.freq(0,-5)==0);
        check(Voice.wideLeg(.2,.3,100)<0 && Voice.wideLeg(.2,.01,100)>0);
        Config.Profile q=Config.defaults().profiles.get("random");
        Voice voice=new Voice(0);
        voice.add(new Input(0,q,10,5,1,0,true),new double[N],new double[N],new double[N]);
        check(voice.cycleRange==55&&voice.cycleOffset!=0);
        Config.Profile hf=Config.defaults().profiles.get("PMSM-HFI");
        check(hf.injection(0,5)>0&&hf.injection(5,5)>0&&hf.injection(5,-7)==0&&hf.injection(.2,-7)>0&&hf.injection(1,0)==0);
        Dsp hf1=new Dsp(),hf2=new Dsp();hf1.trace=new Trace();hf2.trace=new Trace();
        Config.Profile off=Config.defaults().profiles.get("PMSM-HFI");off.hfiDepth=0;
        for(int block=0;block<100;block++){
            hf1.render(new Input[]{new Input(1,hf,1,5,.65,0,true)});
            hf2.render(new Input[]{new Input(1,off,1,5,.65,0,true)});
        }
        check(!java.util.Arrays.equals(hf1.trace.phase,hf2.trace.phase));
        check(PcmTestSupport.energy(hf1,0)>PcmTestSupport.energy(hf2,0));
        check(PcmTestSupport.energy(hf1,0)!=PcmTestSupport.energy(hf1,2));
        Config.Profile ig=Config.defaults().profiles.get("IGBT-STOP");
        check(ig.carrier(2,-7)==200&&ig.carrier(5,-7)==1050&&ig.carrier(2,5)==1050);
        check(ig.carrier(4.4,-5)>200&&ig.carrier(4.4,-5)<1050);
        ig.fullElectric=false;check(ig.carrier(2,-7)==1050);
        ig.fullElectric=true;check(ig.level(0,-7)==0);
        Dsp dc=new Dsp(),de=new Dsp(),sw=new Dsp();
        Input[] cab={new Input(1,g,12,5,.65,0,true)},ext={new Input(1,g,12,5,.65,0,false)};
        for(int i=0;i<150;i++){dc.render(cab);de.render(ext);sw.render(i<30?ext:cab);}
        check(!java.util.Arrays.equals(dc.pcm,de.pcm));
        check(java.util.Arrays.equals(dc.pcm,sw.pcm));
        for(int i=0;i<150;i++){de.render(ext);sw.render(ext);}
        check(java.util.Arrays.equals(de.pcm,sw.pcm));
        System.out.println(checks+" checks + 11 periodicity tests passed");
    }
}
