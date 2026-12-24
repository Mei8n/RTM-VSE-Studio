package jp.rtmvvvf;
import java.util.*;
import static jp.rtmvvvf.Dsp.*;
public class DetailTest {
    static void ok(boolean b,String msg){if(!b)throw new AssertionError(msg);}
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
        System.out.println("FIR / 8x / 2L & 3L verified");
        if(args.length>0){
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
