package jp.rtmvvvf;
import static jp.rtmvvvf.Config.checkRange;
import static jp.rtmvvvf.Dsp.*;
import static jp.rtmvvvf.Motor.smooth;

/** Pressure orders. Settings are immutable snapshots during playback.
 *  One bank per voice, with independent modal history per source/receiver pair. */
final class Orders {
    static final int MAX=64, POLES=96, STEP=48;
    static final class Settings {
        boolean enabled;
        double original=1, originalBrake=1, level=1, body=1, direct=1, leak=.06, echo=.25, tunnel=0, scatter=.03;
        Line[] lines={}; Peak[] peaks={};
        void check(){
            if(lines==null||lines.length>MAX||peaks==null||peaks.length>POLES)
                throw new IllegalArgumentException("次数は64行、共振は96行まで");
            for(double x:new double[]{original,originalBrake,level,body,direct})checkRange(x,0,3);
            for(double x:new double[]{leak,echo,tunnel,scatter})checkRange(x,0,1);
            for(Line l:lines){if(l==null)throw new IllegalArgumentException("次数");l.check();}
            for(Peak k:peaks){if(k==null)throw new IllegalArgumentException("共振");k.check(lines.length);}
        }
    }
    static final class Line {
        String mode="*",dir="±",axis="km/h";
        double e=6,c,r,offset,bw=7,core=.9,am=.05,fm=.2,rate=3,hit=0,rise=6,decay=57;
        boolean mute,solo;
        // axis, internal dB, external dB, frequency correction, spread multiplier
        double[][] curve={{0,-34,-35,0,1},{80,-34,-35,0,1}};
        void check(){
            if(mode==null||!mode.matches("\\*|A|S|H1|H3T?|W3|[1-9][0-9]{0,2}"))throw new IllegalArgumentException("段は * A S H3 H3T H1 W3 またはパルス数");
            if(!"±".equals(dir)&&!"P".equals(dir)&&!"B".equals(dir))throw new IllegalArgumentException("方向は ± P B");
            if(!"km/h".equals(axis)&&!"Hz".equals(axis))throw new IllegalArgumentException("横軸は km/h または Hz");
            checkRange(e,-500,500);checkRange(r,-800,800);checkRange(c,-40,40);checkRange(offset,-16000,16000);
            checkRange(bw,.1,180);checkRange(core,0,1);checkRange(am,0,.8);checkRange(fm,0,20);
            checkRange(rate,.1,100);checkRange(hit,0,8);checkRange(rise,1,500);checkRange(decay,1,1500);
            if(curve==null||curve.length==0||curve.length>256)throw new IllegalArgumentException("曲線は1～256点");
            double prev=-1;
            for(double[] p:curve){
                if(p==null||p.length!=5||p[0]<=prev)throw new IllegalArgumentException("横軸の値を昇順にしてください");
                checkRange(p[0],0,2000);prev=p[0];checkRange(p[1],-120,0);checkRange(p[2],-120,0);
                checkRange(p[3],-300,300);checkRange(p[4],0,4);
            }
        }
        int code(){
            if(mode.equals("*"))return -100;
            if(mode.equals("S"))return -101;
            if(mode.equals("A"))return 0;
            if(mode.equals("H3"))return Config.H3;
            if(mode.equals("H3T"))return Config.H3T;
            if(mode.equals("W3"))return Config.WIDE;
            if(mode.equals("H1"))return Config.H1;
            return Integer.parseInt(mode);
        }
    }
    static final class Peak {
        int src=1;
        double hz=598,q=28,in=1,out=.5,from=0,to=400,fade=1;
        void check(int size){
            checkRange(src,-4,size);checkRange(hz,20,16000);checkRange(q,.5,180);
            checkRange(in,-6,6);checkRange(out,-6,6);checkRange(from,0,400);checkRange(to,from+.001,400);checkRange(fade,0,80);
        }
    }
    static boolean available(Config.Profile p){
        return !p.modal.enabled&&p.orders.enabled&&(p.orders.lines.length!=0||p.orders.peaks.length!=0)&&p.pwmEnabled;
    }
    static final class Cloud {
        double a,b;
        double step(double h,double white){
            double w=TAU*.001*h,k=w/(1+.5*w);
            a+=white*Math.sqrt(k*(2-k))-k*a;b+=k*(a-b);
            return b*(2-k)/Math.sqrt(1+(1-k)*(1-k));
        }
    }
    static double amp(double db){return db<=-119.99?0:Math.exp(db*.11512925465);}
    static double mix(double x,double y,double u){return x+(y-x)*u;}
    final class Osc {
        final Cloud re=new Cloud(),im=new Cloud(),mod=new Cloud(),detune=new Cloud();
        Line l;int code;
        double phase=rand()*.25+.5,delta,dd,ax,ay,dx,dy,gi,go,di,dout,hitMs=20000,lock,voice=rand()*.5;
        double inside,outside;
        boolean active,ready;
        void plan(double v,double f,double fc,double shaft,int mode,int dir,boolean entered,boolean anySolo,double level){
            boolean matches=(code==-100||code==mode||code==-101&&mode!=0&&mode!=-1)
                &&(dir>0?!l.dir.equals("B"):dir<0&&!l.dir.equals("P"));
            boolean live=matches&&!l.mute&&(!anySolo||l.solo)&&level>0;
            if(entered&&live&&lock<=0&&code!=-100){hitMs=0;lock=220;}
            if(!matches)hitMs=20000;
            lock-=1;
            if(!live&&!active){inside=outside=0;gi=go=0;ready=false;return;}
            active=live;
            double pos=l.axis.equals("Hz")?f:v;
            double[][] a=l.curve;
            int lo=0,hi=a.length-1;
            while(hi-lo>1){int mid=(hi+lo)>>>1;if(pos<a[mid][0])hi=mid;else lo=mid;}
            double[] p=a[lo],q=a[hi];
            double t=lo==hi?0:clamp((pos-p[0])/(q[0]-p[0]),0,1);
            double bw=clamp(l.bw*mix(p[4],q[4],t),.1,180);
            double hz=Math.abs(f*l.e+fc*l.c+shaft*l.r+l.offset+mix(p[3],q[3],t));
            double norm=Math.sqrt(.5*(1-l.core*l.core));
            double u=l.core+norm*re.step(bw,rand()),z=norm*im.step(bw,rand());
            double volume=live?level*Motor.safe(hz)*smooth(hz/30.):0;
            if(hitMs<l.rise+7*l.decay)volume*=1+l.hit*smooth(hitMs/l.rise)*Math.exp(-hitMs/l.decay);
            hitMs++;
            volume*=Math.max(0,1+l.am*mod.step(l.rate,rand()))*(1+cfg.scatter*voice);
            double freq=clamp(hz+l.fm*detune.step(l.rate,rand()),0,20000)/SR;
            if(!ready){delta=freq;ready=true;}
            dd=(freq-delta)/STEP;
            double norm2=1.48/Math.sqrt(Math.sqrt(.0001+u*u+z*z));
            dx=(norm2*u-ax)/STEP;dy=(norm2*z-ay)/STEP;
            di=(volume*amp(mix(p[1],q[1],t))-gi)/STEP;
            dout=(volume*amp(mix(p[2],q[2],t))-go)/STEP;
        }
        void tick(){
            phase+=delta+.5*dd;delta+=dd;if(phase>=1)phase-=1;
            ax+=dx;ay+=dy;gi+=di;go+=dout;
            double y=Motor.sin(phase)*ax+Motor.sin(phase+.25)*ay;
            inside=gi*y;outside=go*y;
        }
    }
    static final class Pole {
        final Radiation.Mode i=new Radiation.Mode(),o=new Radiation.Mode();
        Peak p;Osc osc;
        double w,d;
        void plan(double v){
            double t=Math.min(v-p.from,p.to-v);
            double target=p.fade>0?smooth(t/p.fade):t>=0?1:0;
            d=(target-w)/STEP;
        }
    }
    private int seed,oldMode=-111,oldDir,used;
    private double prevSpeed,prevF,prevCarrier,prevShaft,drive,stepDrive,trim=1,target=1;
    private boolean first=true,solo;
    private Settings cfg;
    private final Osc[] tones=new Osc[MAX],running=new Osc[MAX];
    private final Pole[] filters=new Pole[POLES];
    private final Pole[] nativePoles=new Pole[POLES];
    int nativeCount,toneCount;
    boolean split;

    private final double[] room=new double[4096],air=new double[4096];
    private final EQ leak=new EQ(0,1550,.68,0);
    private int at;
    private double rand(){seed=seed*1664525+1013904223;return seed*8.065490087349327e-10;}
    Orders(int id){
        seed=207+id*3011;
        for(int j=0;j<MAX;j++)tones[j]=new Osc();
        for(int j=0;j<POLES;j++){filters[j]=new Pole();nativePoles[j]=new Pole();}
    }
    void configure(Settings s){
        cfg=s;solo=false;
        for(int j=0;j<s.lines.length;j++){
            Line l=s.lines[j];Osc o=tones[j];
            o.l=l;o.code=l.code();solo|=l.solo;
        }
        toneCount=nativeCount=0;split=false;
        for(int j=0;j<s.peaks.length;j++){
            Peak p=s.peaks[j];Pole b;
            if(p.src>0){b=filters[toneCount++];b.osc=tones[p.src-1];}
            else{b=nativePoles[nativeCount++];split|=p.src>=-2;}
            if(b.p==null||b.p.src!=p.src){b.i.z1=b.i.z2=b.o.z1=b.o.z2=0;b.w=0;}
            b.p=p;
            b.i.tune(p.hz,p.q);b.o.tune(p.hz,p.q);
        }
    }
    boolean tail(){return drive>1e-7||tailBlocks>0;}
    private int tailBlocks;
    // Physical sources are routed before any common frame EQ. Their gains still
    // follow the mixer, original notch gates, distance and voltage dynamics.
    double forces(double radial,double oval,double shear,FieldModel field,double cabin,double ci,double co){
        if(solo)return 0;
        double x=0,y=0;
        double amt=1+field.enable*(field.bus[0].level-1);
        for(int k=0;k<nativeCount;k++){
            Pole b=nativePoles[k];Peak p=b.p;b.w+=b.d;
            double u=p.src==0?radial*amt:p.src==-1?oval*amt:p.src==-2?shear*amt:p.src==-3?field.slotForce:field.mixedForce;
            double value=b.i.run(u)*b.w;
            x+=p.in*value;y+=p.out*value;
        }
        return cfg.level*(x*ci*cabin*cfg.body+y*co*(1-cabin)*cfg.direct);
    }
    void render(Config.Profile p,Input x,double[] left,double[] right){
        double v=x==null?prevSpeed:x.speed;
        int n=x==null?0:x.notch,dir=Integer.signum(n),mode=p.pulses(v,n);
        double f=n==0?prevF:p.freq(v,n),fc=n==0?prevCarrier:p.carrierDisplay(v,n),shaft=p.shaft(v);
        double b=n>=0?1:p.fullElectric?clamp(v/.35,0,1):clamp((v-p.brakeLow)/2,0,1);
        boolean play=mode!=-1&&n!=0&&p.pwmEnabled;
        double stage=Config.one(mode)?1:p.at(v,n).gain;

        for(int k=0;k<nativeCount;k++){Pole b0=nativePoles[k];b0.plan(v);b0.d/=10;}
        double dest=play?cfg.level*x.volume*stage*b*Math.min(1,.64+.08*Math.abs(n))*smooth(v/.42):0;
        if(p.field.enabled)dest*=p.field.bands[0].gain;
        if(p.field.enabled&&(p.field.bands[0].mute||p.field.isolated()&&!p.field.bands[0].solo))dest=0;
        target=solo?0:n<0?cfg.originalBrake:cfg.original;
        if(first){prevSpeed=v;prevF=f;prevCarrier=fc;prevShaft=shaft;trim=target;}
        if(dest>0)tailBlocks=16;else if(tailBlocks>0)tailBlocks--;
        stepDrive=(dest-drive)/N;
        boolean changed=!first&&oldMode!=mode&&oldDir==dir&&dir!=0;
        int event=0;
        if(changed&&v!=prevSpeed){
            double cut=v>prevSpeed?p.at(v,n).from:p.at(prevSpeed,n).from;
            event=(int)clamp((cut-prevSpeed)/(v-prevSpeed)*10,0,9);
        }
        for(int j=0;j<N;j+=STEP){
            double t=(j+STEP)/(double)N,s=mix(prevSpeed,v,t),h=mix(prevF,f,t),c=mix(prevCarrier,fc,t);
            boolean crossing=changed&&j/STEP==event;
            int m=changed&&j/STEP<event?oldMode:mode;
            if(changed)c=m==oldMode?prevCarrier:fc;
            // Keep the outgoing pitch and stage during the 10 ms neutral release.
            if(dir==0)m=oldMode;
            drive+=stepDrive*STEP;
            used=0;
            for(int k=0;k<cfg.lines.length;k++){
                Osc o=tones[k];boolean was=o.active;
                o.plan(s,h,c,mix(prevShaft,shaft,t),m,dir==0?oldDir:dir,crossing,solo,drive);
                if(was||o.active)running[used++]=o;
            }
            for(int k=0;k<toneCount;k++)filters[k].plan(s);
            for(int i=j;i<j+STEP;i++){
                double in=0,out=0;
                for(int k=0;k<used;k++){Osc o=running[k];o.tick();in+=o.inside;out+=o.outside;}
                for(int k=0;k<toneCount;k++){
                    Pole g=filters[k];g.w+=g.d;
                    in+=g.w*g.p.in*g.i.run(g.osc.inside);
                    out+=g.w*g.p.out*g.o.run(g.osc.outside);
                }
                out*=cfg.direct;in=cfg.body*in+cfg.leak*leak.run(out);
                int q=at;air[q]=out;room[q]=in;at=(q+1)&4095;
                left[i]=in+cfg.echo*(.19*room[(q-161)&4095]-.12*room[(q-414)&4095])
                    +cfg.tunnel*(.21*room[(q-1329)&4095]+.13*room[(q-2754)&4095]);
                right[i]=out+cfg.echo*(.16*air[(q-84)&4095]-.11*air[(q-210)&4095])
                    +cfg.tunnel*(.31*air[(q-1031)&4095]-.19*air[(q-2441)&4095]+.12*air[(q-3521)&4095]);
            }
        }
        oldDir=dir;oldMode=mode;first=false;
        prevSpeed=v;prevF=f;prevCarrier=fc;prevShaft=shaft;drive=dest;
    }
    double dry(){return trim+=.002*(target-trim);}
}
