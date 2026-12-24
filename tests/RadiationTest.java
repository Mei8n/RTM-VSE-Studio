package jp.rtmvvvf;
import static jp.rtmvvvf.Config.*;
import static jp.rtmvvvf.Dsp.*;
import java.util.*;
import java.io.*;
public class RadiationTest {
    static void require(boolean v,String what){if(!v)throw new AssertionError(what);}
    static void invariance(Profile p,int notch,double velocity){
        p=Pack.copy(p);p.radiation.enabled=true;p.motorEnabled=false;
        Profile q=Pack.copy(p);q.mix=0;q.softness=0;q.reverb=0;q.irMix=0;q.stereo=0;q.chorus=0;
        Profile old=Pack.copy(p);old.radiation.enabled=false;
        Dsp a=new Dsp(),b=new Dsp(),c=new Dsp();a.trace=new Trace();c.trace=new Trace();
        a.render(NONE);b.render(NONE);c.render(NONE);
        boolean audible=false;
        for(int i=0;i<55;i++){
           boolean in=i>25;
           a.render(new Input[]{new Input(1,p,velocity,notch,.65,0,in)});
           b.render(new Input[]{new Input(1,q,velocity,notch,.65,0,in)});
           c.render(new Input[]{new Input(1,old,velocity,notch,.65,0,in)});
           require(Arrays.equals(a.pcm,b.pcm),"voltage or legacy FX leaked at "+velocity);
           for(byte v:a.pcm)if(v!=0)audible=true;
        }
        require(audible,"silent "+velocity);
        require(Arrays.equals(a.trace.phase,c.trace.phase)&&Arrays.equals(a.trace.line,c.trace.line),"scope changed");
    }
    public static void main(String[] args)throws Exception{
        Room room=new Room(false);room.setDecay(.17);
        for(int i=0;i<2800;i++)room.run(.1,0,0,0);
        require(!room.active&&room.p==0&&room.combs[0].i==0,"room wet=0");
        Profile old=G.fromJson("{}",Profile.class);
        require(!old.radiation.enabled,"legacy must be opt-in");
        Config c=Config.defaults();
        for(String k:new String[]{West.M,West.T,JR223,"GTO-45","IGBT-STOP","PMSM-HFI"}){
            Profile p=c.profiles.get(k);
            for(int n:new int[]{5,-7})for(double v:new double[]{9,24,33}){
                if(p.level(v,n)>.01)invariance(p,n,v);
            }
        }
        Profile t=c.profiles.get(West.T);t.radiation.enabled=true;
        require(t.pulses(26,5)==9,"9P");
        Profile h=c.profiles.get(JR223);h.radiation.enabled=true;
        require(h3(h.pulses(35,5)),"Hitachi");
        Profile m=c.profiles.get(West.M);m.radiation.enabled=true;
        m.field.bands[1].solo=true;
        int[] slot=FieldTest.signal(m,m.shaft(40.8));
        double z=m.shaft(40.8)*42,fe=m.freq(40.8,5);
        for(double f:new double[]{z-2*fe,z+2*fe})
            require(FieldTest.amp(slot,(int)Math.round(f))>50,"late Mitsubishi "+f);
        m.field.bands[1].mute=true;
        require(Arrays.equals(FieldTest.signal(m,12),new int[SR]),"solo/mute");
        // A listener that only receives one path must remain audible.
        t.motorEnabled=false;
        int[] aa=AsyncTest.samples(t,5,17,false);
        Profile q=Pack.copy(t);q.radiation.structure=0;
        int[] air=AsyncTest.samples(q,5,17,true);
        require(Arrays.equals(aa,AsyncTest.samples(q,5,17,false)),"paths not independent");
        q.radiation.structure=1;q.radiation.air=0;int[] body=AsyncTest.samples(q,5,17,true);
        require(!Arrays.equals(air,body)&&!Arrays.equals(body,new int[body.length])&&!Arrays.equals(air,new int[air.length]),"air and structure");
        q.radiation.structure=0;
        require(Arrays.equals(AsyncTest.samples(q,5,17,true),new int[body.length]),"cabin leakage");
        System.out.println("Natural radiation / legacy FX bypass, raw scope invariance, signed load, A/45/9/H3 families, silent solo, late sidebands, cabin separation OK");
    }
}
