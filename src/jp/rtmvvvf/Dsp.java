package jp.rtmvvvf;
import java.util.Arrays;
final class Dsp {
    static final int SR=48000, N=480, OS=4;
    static final double TAU=2*Math.PI;
    static final class EQ {
        double b0,b1,b2,a1,a2,z1,z2;
        // type 0 low pass, 1 high pass, 2 peaking EQ
        EQ(int type, double f, double q, double db) {set(type,f,q,db);}
        void set(int type,double f,double q,double db){
            double w=TAU*f/SR, c=Math.cos(w), a=Math.sin(w)/(2*q);
            double g=Math.pow(10,db/40), d=1+a/g;
            a1=-2*c/d; a2=(1-a/g)/d;
            if(type==2){b0=(1+a*g)/d; b1=a1; b2=(1-a*g)/d;}
            else {int s=type==0?1:-1; b0=b2=(1-s*c)/(2*d); b1=2*s*b0;}
        }
        double run(double x){
            double y=b0*x+z1;
            z1=b1*x-a1*y+z2; z2=b2*x-a2*y;
            return y;
        }
    }
    // Optional single-voice Studio tap. Publish only complete 10 ms blocks.
    static final class Trace {
        static final int MASK=32767;
        final float[] phase=new float[MASK+1],line=new float[MASK+1],pcm=new float[MASK+1],motor=new float[MASK+1],pwm=new float[MASK+1];
        volatile int end;
        int slot;
        volatile double hz,fc,m,angle;
        volatile int mode;
        double oneAngle;
        void wave(double u,double v,double w){
            phase[slot]=(float)((2*u-v-w)/4);
            line[slot]=(float)((u-v)*.5);
        }
        void finish(Input x,Voice a,byte[] out){
            int at=end;
            int pulse=x==null?-1:x.p.pulses(x.speed,x.notch);
            boolean one=Config.one(pulse)&&x.p.pwmEnabled&&x.notch!=0;
            double oneM=one?x.p.interpolate(x.speed,x.notch,true):1;
            double limit=Math.sqrt(Math.max(0,1-oneM*oneM));
            boolean idle=x==null||!x.p.pwmEnabled||x.notch==0||x.p.level(x.speed,x.notch)<=0;
            double freq=one?x.p.freq(x.speed,x.notch):a.frequency;
            if(!one)oneAngle=a.th;
            for(int i=0;i<N;i++){
                slot=(at+i)&MASK;
                pcm[slot]=(float)((short)((out[i*4]&255)|(out[i*4+1]<<8))/32768.);
                if(one){
                    wave(Hitachi.single(oneAngle,limit),Hitachi.single(oneAngle-TAU/3,limit),Hitachi.single(oneAngle+TAU/3,limit));
                    oneAngle+=TAU*freq/SR;if(oneAngle>=TAU)oneAngle-=TAU;
                }else if(idle)wave(0,0,0);
            }
            hz=idle&&!one?0:freq;angle=one?oneAngle:a.th;
            fc=idle?0:pulse==0?Math.max(20,a.carrier+a.noise+a.cycleOffset+a.vibOffset):pulse>1?freq*pulse:0;
            m=one?oneM:idle?0:a.mod;mode=pulse;end=(at+N)&MASK;
        }
    }
    Trace trace;
    static final class Voice {
        Trace tap;
        final Motor motor;double pwmBus;
        final Modal modal;
        boolean common;
        final Radiation rad=new Radiation();
        final FieldModel field=new FieldModel();
        final AsyncTone tone=new AsyncTone();
        // Normalized ripple current from the stationary alpha/beta residual.
        // Dynamics are an adjustable first-order RL approximation, not a measured motor.
        // 8x path evaluates the winding and force before the rate change.
        // 97-tap low-pass, polyphase output evaluated once every 8 samples.
        static final int HI=8;
        static final double[] fir=new double[97];
        static {
            double sum=0;
            for(int i=0;i<97;i++){
                double x=i-48, w=.42-.5*Math.cos(TAU*i/96)+.08*Math.cos(2*TAU*i/96);
                double fc=15500./(HI*SR);
                fir[i]=w*(x==0?2*fc:Math.sin(TAU*fc*x)/(Math.PI*x));sum+=fir[i];
            }
            for(int i=0;i<97;i++)fir[i]/=sum;
        }
        final double[] xHi=new double[HI],yHi=new double[HI],history=new double[128];
        double hiAlpha,grid,rough,dcBus=1;
        int cursor;
        double inject,hfiPhase,signal,compensation=1;
        double th,car,va,vb,ia,ib,alpha,blend,drive,width,delPhase;
        final EQ frame=new EQ(2,865,4.7,5.2),shell=new EQ(2,1510,3,2.5);
        final double[] stereoLine=new double[512];
        int delayIndex;
        double delayed(double samples){
            int j=(int)samples;
            double a=stereoLine[(delayIndex-j)&511];
            return a+(samples-j)*(stereoLine[(delayIndex-j-1)&511]-a);
        }
        final EQ miFrame=new EQ(1,735,.76,0);
        final EQ cutBand=new EQ(2,2800,6,0);double asym;
        final EQ hp=new EQ(1,145,.71,0), roll=new EQ(0,5200,.7,0),
            peak=new EQ(2,780,3,3), body=new EQ(2,430,3,6),
            wall=new EQ(0,1180,.68,0), floor=new EQ(0,720,.77,0),
            metal=new EQ(2,1640,2,2.8);
        double cabTrim=1,extTrim=1,ci=1,co=1;
        final EQ outsidePresence=new EQ(2,3000,1,0);
        final EQ openAir=new EQ(0,1840,.72,0),openRoll=new EQ(0,3650,.66,0);
        double gain,pan,cabin,frequency,carrier,mod,noise,drift,soft;
        // Short propagation paths and a band-limited mechanical response.
        final EQ fieldLP=new EQ(0,1030,.64,0), cone=new EQ(0,2380,.63,0),
            presence=new EQ(2,1690,.72,-3.1), lowBody=new EQ(2,405,1.05,2.0);
        final double[] reflections=new double[2048];
        int rp;
        double smear(double x){
            double y=cone.run(presence.run(lowBody.run(fieldLP.run(x))));
            reflections[rp]=y;
            double mix=.21*reflections[(rp-61)&2047]+.16*reflections[(rp-143)&2047]
                -.14*reflections[(rp-227)&2047]+.12*reflections[(rp-463)&2047]
                +.09*reflections[(rp-877)&2047]-.065*reflections[(rp-1351)&2047];
            rp=(rp+1)&2047;
            return 1.22*(y+mix);
        }
        int counter,seed,mode,previous,remaining;
        Config.Stage lastAsync;
        int lastDirection;
        double cycleRange,cycleOffset,vibPhase,vibOffset;
        double vibrato(double increment,double depth,int shape){
            if(depth<=0)return 0;
            vibPhase+=increment;
            if(vibPhase>=1)vibPhase-=1;
            return depth*(shape==0?1-4*Math.abs(vibPhase-.5):Math.sin(TAU*vibPhase));
        }
        double random(){
            seed=1664525*seed+1013904223;
            return seed/2147483648.0;
        }
        static final int XFADE=1152;  // 24 ms at 48 kHz
        Config.Profile profile;
        final Orders orders;
        final double[] insideOrder=new double[N],outsideOrder=new double[N];
        final Exterior env;
        final SyncBody bodyQ=new SyncBody();
        Voice(int i){env=new Exterior(i);modal=new Modal(i);orders=new Orders(i);motor=new Motor(i);car=(i*.381966)%1; th=(i*.611)%TAU; seed=i*563+709;}
        void configure(Config.Profile p){
            if(profile==p)return;
            if(profile==null){pwmBus=p.pwmEnabled?p.pwmGain:0;blend=p.mix;drive=p.saturation;width=p.radiation.enabled?0:p.stereo;}
            ci=Math.pow(10,p.cabinDb/20);co=Math.pow(10,p.exteriorDb/20);
            if(profile==null){cabTrim=ci;extTrim=co;}
            tone.configure(p,profile==null);field.configure(p,profile==null);rad.set(p,profile==null);
            common=p.modal.enabled;
            if(common)modal.set(p);else orders.configure(p.orders);
            profile=p;profile3=p.threeLevel;
            hiAlpha=1-Math.exp(-TAU*p.corner/(SR*HI));
            alpha=1-Math.exp(-TAU*p.corner/SR);
            cutBand.set(2,p.notchHz,p.notchQ,p.notchDb);
            frame.set(2,p.frameHz,p.frameQ,p.frameDb);
            shell.set(2,Math.min(6500,1.84*p.frameHz),3,.43*p.frameDb);
            openAir.set(0,p.airCut,.72,0);
            openRoll.set(0,p.airTop,.66,0);
            outsidePresence.set(2,p.airHz,1.05,p.airPresence);
            roll.set(0,p.outsideLP,.7,0);
            peak.set(2,p.peakHz,3,p.peakDb);
            body.set(2,p.floorHz,3,p.floorDb);
            wall.set(0,p.cabinLP,.68,0);
            floor.set(0,p.cabinLP*.55,.75,0);
        }
        double[] indoorSend;
        final HeldStart held=new HeldStart();
        final Trackside station=new Trackside();
        void add(Input input,double[] l,double[] r,double[] send){
            if(input!=null)configure(input.p);
            if(profile==null)return;
            double v=input==null?0:input.speed;
            int n=input==null?0:input.notch;
            if(n!=0)dipType=profile.dipType(n);
            held.command(profile,v,n);
            tone.command(v,n);if(n!=0&&(mode!=0||gain==0))tone.speed=v;
            double level=input==null||!profile.pwmEnabled?0:profile.level(v,n)*input.volume;
            boolean rolling=motor.begin(input,profile);
            boolean switching=gain>=1e-5||level>0;
            boolean overlay=Orders.available(profile)&&(input!=null||orders.tail());
            boolean onQ=common && profile.modal.syncBody && level>0 && input.cabin==0
                && profile.pulses(v,n)!=0 && !Config.one(profile.pulses(v,n));
            boolean runQ=bodyQ.begin(profile.modal,onQ,v,env,profile.modal.exteriorFX &&
                               (profile.modal.paths>0||profile.modal.hall>0));
            boolean reflections=station.begin(profile.modal,switching||rolling||overlay);
            boolean air=env.begin(profile.modal,v,(switching||overlay)&&(input==null?cabin<1:input.cabin==0));
            if(!switching){
                bodyQ.clear();held.reset();
                gain=0;carrier=0;
                if(!rolling&&!overlay){
                    if(air||reflections){
                        double pl=Math.sqrt(1-pan),pr=Math.sqrt(1+pan);
                        for(int i=0;i<N;i++){
                            if(air){env.run(0,profile.modal,cabin);l[i]+=pl*env.left;r[i]+=pr*env.right;}
                            if(reflections){station.run(0,cabin);l[i]+=pl*station.left;r[i]+=pr*station.right;}
                        }
                    }
                    return;
                }
            }
            splitForce=common||overlay&&orders.split;
            if(overlay)orders.render(profile,input,insideOrder,outsideOrder);
            asym=profile.even*(1-.8*Motor.smooth(v/65));
            double bus=profile.pwmEnabled?profile.pwmGain:0;
            double f=profile.freq(v,n),fc=profile.carrier(v,n);
            Config.Stage stage=profile.at(v,n);
            int wanted=level==0?mode:profile.pulses(v,n);
            double spread=wanted==0?profile.spread(v,n):0;
            double depth=spread*stage.vibratoShare;
            double vibStep=depth>0?stage.rate(profile.progress(v,n))/SR:0;
            spread-=depth;
            cycleRange=stage.intervalMs==0?spread:0;
            if(cycleRange>0)cycleOffset=clamp(cycleOffset,-cycleRange,cycleRange);
            if(spread==0){noise=0;counter=0;}
            if(cycleRange>0){spread=0;noise=0;}else cycleOffset=0;
            int span=Math.max(1,(int)Math.round(stage.intervalMs*SR/1000.));
            if(counter>span)counter=span;
            double smooth=1.0/Math.max(1,span*.18);
            field.command(profile,v,n,f,fc,carrier==0);
            if(common){
                modal.block(profile.shaft(v),f);
                if(n!=0)modal.spectrum(profile.carrierDisplay(v,n),f,profile.threeLevel);
            }
            double replace=common||!field.induction||profile.pwmEnabled&&profile.pulses(v,n)==0?1:0;
            if(carrier==0)soft=profile.softness;
            if(level==0){f=frequency;fc=carrier;}
            if(carrier==0){mode=previous=wanted;remaining=0;}
            // Keep carrier phase continuous. A sync row has no asynchronous
            // carrier: its placeholder Hz must never bend the outgoing PWM.
            if(level>0&&wanted==0){
                boolean step=mode!=0||lastAsync==null||lastDirection!=Integer.signum(n);
                if(!step&&lastAsync.from!=stage.from){
                    double gap=stage.from>lastAsync.from?stage.hzA-lastAsync.hzB:lastAsync.hzA-stage.hzB;
                    step=Math.abs(gap)>1.e-6;
                }
                if(step)carrier=fc;
                lastAsync=stage;lastDirection=Integer.signum(n);
            }else if(level>0){
                if(mode==0||previous==0&&remaining>0)fc=carrier;
                lastAsync=null;
            }
            if(mode!=wanted){
                previous=mode;mode=wanted;remaining=XFADE;
            }
            if(carrier==0 && input!=null){
                if(switching){frequency=f;carrier=fc;mod=Config.h3(mode)?profile.interpolate(v,n,true):.08;}
                if(motor.gain==0){pan=input.pan;cabin=input.cabin;}
            }
            double targetPan=input==null?pan:input.pan, inside=input==null?cabin:input.cabin;
            double targetInject=profile.injection(v,n);
            double m=profile.interpolate(v,n,true);
            double stopped=profile.stopWeight(v,n);
            m+=stopped*(Math.max(.19,m)-m);
            if(level==0)m=mod;
            // Interpolate continuous commands for a single 10 ms block.
            double df=(f-frequency)/N,dc=(fc-carrier)/N;

            for(int i=0;i<N;i++){
                if(spread>0 && --counter<=0){
                    drift=random();counter=span;
                }
                noise+=(drift*spread-noise)*smooth;
                vibOffset=vibrato(vibStep,depth,stage.wave);
                soft+=(profile.softness-soft)*.001;
                gain+=(level-gain)*.0011;
                pan+=(targetPan-pan)*.001;
                cabin+=(inside-cabin)*.00125;
                cabTrim+=(ci-cabTrim)*.00125;extTrim+=(co-extTrim)*.00125;
                frequency=i==N-1?f:frequency+df;
                carrier=i==N-1?fc:carrier+dc;
                mod+=(m-mod)*.0007;
                inject+=(targetInject-inject)*.001;
                signal=0;
                if(inject>1.e-6){
                    signal=inject*Math.sin(hfiPhase);
                    hfiPhase+=TAU*profile.hfiHz/SR;if(hfiPhase>=TAU)hfiPhase-=TAU;
                }
                if(tap!=null)tap.slot=(tap.end+i)&Trace.MASK;
                // Soft compensation for quiet low-modulation PWM. The gain
                // follows the command, never microphone noise or the output.
                double lift=mode==0?clamp((carrier-420)/610,0,1)*clamp((.62-mod)/.5,0,1):0;
                if(common)compensation=1;else compensation+=(1+lift*2.45-compensation)*.00036;
                pwmBus+=(bus-pwmBus)*.001;
                if(switching&&profile.detail&&profile.ripple>0){
                    grid+=100./SR;if(grid>=1)grid-=1;
                    rough+=.0018*(random()-rough);
                    dcBus=1+profile.ripple*(Motor.sin(grid)+4*rough);
                }else dcBus=1;
                if(common){field.tickModal();modal.side=0;}else{field.tick();rad.tick();}
                motor.replaceSlot+=.0015*((common?1:field.enable*replace)-motor.replaceSlot);
                double pwm=switching?sample(frequency,Math.max(20,(carrier+noise+vibOffset)*(1+(dcBus-1)*.045)),clamp(mod/dcBus,0,1))*gain*dcBus*compensation*pwmBus:0;
                if(held.active()&&switching){
                    double path=(1-cabin)*extTrim+cabin*cabTrim;
                    double enabled=1+field.enable*(field.bus[0].level-1);
                    double added=held.run(car,carrier+noise+vibOffset+cycleOffset,cabin);
                    pwm=pwm*(1-.82*held.blend*Math.min(1,profile.startTone))+added*path*enabled*gain*pwmBus;
                }
                pwm+=field.addition*gain*pwmBus;
                double orig=1;
                if(overlay){
                    orig=orders.dry();
                    pwm=pwm*orig+pwmBus*((1-cabin)*extTrim*outsideOrder[i]+cabin*cabTrim*insideOrder[i]);
                    if(switching&&orders.nativeCount>0)pwm+=gain*pwmBus*orders.forces(roundForce,ovalForce,shearForce,field,cabin,cabTrim,extTrim);
                }
                double traction=field.mechanical(rolling?motor.sample(cabin,cabTrim,extTrim):0);
                if(tap!=null){tap.motor[tap.slot]=(float)traction;tap.pwm[tap.slot]=(float)pwm;}
                double x=pwm+traction;
                if(common)width=0;else width+=(profile.stereo*(1-rad.amount)-width)*.0006;
                stereoLine[delayIndex]=x;
                double sd=common?modal.side*gain*dcBus*pwmBus:rad.side*rad.amount*gain*pwmBus*orig;
                double a=x+sd,b=x-sd;
                if(air){
                    env.run(pwm*(1-cabin),profile.modal,cabin);
                    a+=(env.direct-1)*(pwm+sd)+env.left;
                    b+=(env.direct-1)*(pwm-sd)+env.right;
                }
                if(runQ){
                    double live=gain*pwmBus*extTrim*profile.modal.output/.65;
                    double scale=live*(1+field.enable*(field.bus[0].level-1));
                    bodyQ.run(pwm,sd,roundForce,shearForce,scale,live,a-traction,b-traction,profile.modal.syncFill,cabin);
                    // Broad high-order groups retain more of the signed housing response.
                    double correction=1-.76*modal.fineLevel*modal.highOrder;
                    a+=correction*bodyQ.left;b+=correction*bodyQ.right;
                }
                if(reflections){
                    station.run((a+b)*.5,cabin);
                    a+=station.left;b+=station.right;
                }
                if(width>1.e-5){
                    // Two moving paths, shared source. No change to PWM timing.
                    a+=width*(delayed(142+26*Math.sin(delPhase))-.45*x);
                    b+=width*(delayed(229-37*Math.sin(delPhase*2+.7))-.45*x);
                    delPhase+=TAU*.193/SR;if(delPhase>TAU)delPhase-=TAU;
                }
                delayIndex=(delayIndex+1)&511;
                l[i]+=a*Math.sqrt(1-pan);
                r[i]+=b*Math.sqrt(1+pan);
                x*=common?0:1-rad.amount;
                if(indoorSend!=null)indoorSend[i]+=cabin*x;
                send[i]+=(1-cabin)*x;
            }
        }
        static double leg(double v, double edge){
            return Math.min(1.,Math.max(-1.,v*edge));
        }
        // Three identical phase patterns displaced by 120 electrical degrees.
        // For 5P this differs from comparing all legs with one common triangle.
        double compare(double ref,double tri,double edge){
            if(!profile3)return leg(ref-tri,edge);
            // Two phase-disposition carriers occupying the upper and lower half-bands.
            return .5*(leg(2*ref-tri-1,edge)+leg(2*ref-tri+1,edge));
        }
        boolean profile3;int dipType;
        static double triangle(double cycles){
            double t=cycles-Math.floor(cycles);
            return 4*Math.abs(t-.5)-1;
        }
        // Bipolar three-pulse approximation. A pair of notches about each
        // zero crossing narrows as the normalized fundamental approaches one.
        static double wideLeg(double sin,double threshold,double edge){
            return leg(sin,edge)*leg(Math.abs(sin)-threshold,edge);
        }
        final Hitachi gate=new Hitachi();
        boolean special(int count){return Config.h3(count)||count==0&&profile3&&profile!=null&&(profile.dipolar||dipType!=0);}
        void hitachi(int count,double s,double c,double m,double f,double fc,double mix,int os){
            double U=0,V=0,W=0, step=TAU*f/(os*SR);
            double bias=Mitsubishi.bias(dipType,m);
            if(count!=0)gate.set(profile,count,f,m);
            double command=m*4/Math.PI;
            for(int i=0;i<os;i++){
                double dt=step*(i+.5);
                double a=s+dt*c,b=c-dt*s,v=-.5*a-.866025404*b,w=-.5*a+.866025404*b;
                double u0,v0,w0;
                if(count==0){
                    double stride=Math.max(20,fc+cycleOffset)/(os*SR),t=triangle(car+stride*.5),e=.5/stride;
                    car+=stride;
                    if(car>=1){car--;if(cycleRange>0)cycleOffset=random()*cycleRange;}
                    u0=Hitachi.dip((command+signal)*a,t,e,bias);
                    v0=Hitachi.dip((command+signal)*v,t,e,bias);
                    w0=Hitachi.dip((command+signal)*w,t,e,bias);
                }else{u0=gate.leg(a);v0=gate.leg(v);w0=gate.leg(w);}
                U+=u0;V+=v0;W+=w0;
                double ax=(2*u0-v0-w0)/3-command*a,by=(v0-w0)*.577350269+command*b;
                if(mix==1){xHi[i]=ax;yHi[i]=by;}else{xHi[i]+=mix*(ax-xHi[i]);yHi[i]+=mix*(by-yHi[i]);}
            }
            if(tap!=null&&count==mode)tap.wave(U/os,V/os,W/os);
        }
        // A final six-step leg or H1 variable zero dwell. Subtract its
        // fundamental on the same grid used for the other switching patterns.
        void singleLeg(double s,double c,double m,double f,double mix,int os){
            double step=TAU*f/(os*SR),lim=Math.sqrt(Math.max(0,1-m*m)),u=0,v=0,w=0;
            double edge=1.8/Math.max(step,1e-9);
            for(int i=0;i<os;i++){
                double dt=step*(i+.5),a=s+c*dt,b=c-s*dt;
                double l=-.5*a-.866025404*b,r=-.5*a+.866025404*b;
                double U=Math.copySign(clamp((Math.abs(a)-lim)*edge,0,1),a);
                double V=Math.copySign(clamp((Math.abs(l)-lim)*edge,0,1),l);
                double W=Math.copySign(clamp((Math.abs(r)-lim)*edge,0,1),r);
                double alpha=(2*U-V-W)/3-4/Math.PI*m*a,beta=(V-W)*.577350269+4/Math.PI*m*b;
                xHi[i]+=mix*(alpha-xHi[i]);yHi[i]+=mix*(beta-yHi[i]);
                u+=U;v+=V;w+=W;
            }
            if(tap!=null&&Config.one(mode))tap.wave(u/os,v/os,w/os);
        }
        double excitation(int count,double s,double c,double m,double f,double fc){
            va=vb=0;
            if(common&&Config.one(count)||special(count)){
                if(common&&Config.one(count))singleLeg(s,c,m,f,1,OS);else hitachi(count,s,c,m,f,fc,1,OS);
                for(int j=0;j<OS;j++){va+=xHi[j]/OS;vb+=yHi[j]/OS;}
                return va;
            }
            double u=m*s, v=m*(-.5*s-.866025404*c), w=m*(-.5*s+.866025404*c);
            double U=0,V=0,W=0;
            if(count==0){
                // Pulsating voltage on the estimated rotor axis. Keep it
                // in the residual when removing the traction fundamental.
                double uu=u+signal*s,vv=v+signal*(-.5*s-.866025404*c),ww=w+signal*(-.5*s+.866025404*c);
                double step=Math.max(20,fc+cycleOffset)/(OS*SR), edge=.5/step;
                for(int i=0;i<OS;i++){
                    car+=step;
                    if(car>=1){
                        car-=1;
                        if(cycleRange>0)cycleOffset=random()*cycleRange;
                    }
                    double tri=4*Math.abs(car-.5)-1;
                    U+=compare(uu,tri,edge);V+=compare(vv,tri,edge);W+=compare(ww,tri,edge);
                }
            }else if(count==Config.WIDE){
                double k=.5*(1+m),limit=Math.sqrt(Math.max(0,1-k*k));
                double step=TAU*f/(OS*SR),edge=1.6/Math.max(1e-8,step);
                for(int i=0;i<OS;i++){
                    double dt=(i+.5)*step;
                    double a=s+dt*c,b=c-dt*s;
                    U+=wideLeg(a,limit,edge);
                    V+=wideLeg(-.5*a-.866025404*b,limit,edge);
                    W+=wideLeg(-.5*a+.866025404*b,limit,edge);
                }
                u*=4/Math.PI;v*=4/Math.PI;w*=4/Math.PI;
            }else if(count>1){
                if(count*f>=18000){if(tap!=null&&count==mode)tap.wave(0,0,0);return 0;}
                double step=count*f/(OS*SR),edge=.5/Math.max(step,1e-9);
                double phase=th*(count/TAU)+.25;
                double offset=(count%3)/3.0;
                for(int i=0;i<OS;i++){
                    double pos=phase+(i+.5)*step;
                    double tu=triangle(pos);
                    U+=compare(u,tu,edge);
                    V+=compare(v,(offset==0?tu:triangle(pos-offset)),edge);
                    W+=compare(w,(offset==0?tu:triangle(pos+offset)),edge);
                }
            }else return 0;
            if(tap!=null&&count==mode)tap.wave(U/OS,V/OS,W/OS);
            U=U/OS-u; V=V/OS-v; W=W/OS-w;
            // Simplified excitation derived from the three switching residuals.
            double a=(2*U-V-W)/3, b=(V-W)*.577350269;
            va=a;vb=b;
            double x=.72*(a*s-b*c)+.43*(a*(.900447*s+.434966*c)+b*(.900447*c-.434966*s))+.28*(U-V);
            return x;
        }
        void fine(int count,double s,double c,double m,double f,double fc,double mix){
            if(common&&Config.one(count)){singleLeg(s,c,m,f,mix,HI);return;}
            if(special(count)){hitachi(count,s,c,m,f,fc,mix,HI);return;}
            double uSum=0,vSum=0,wSum=0;
            double phase=th/TAU,step=f/(HI*SR),offset=(count%3)/3.;
            double lim=count==Config.WIDE?Math.sqrt(Math.max(0,1-.25*(1+m)*(1+m))):0;
            boolean valid=count==0||count==Config.WIDE||count>1&&count*f<18000;
            for(int i=0;i<HI;i++){
                double dt=(i+.5)*step;
                double a=s+TAU*dt*c,b=c-TAU*dt*s;
                double v=-.5*a-.866025404*b,w=-.5*a+.866025404*b;
                double U=0,V=0,W=0;
                double fundamental=m;
                if(count==0){
                    double stride=Math.max(20,fc+cycleOffset)/(HI*SR);
                    double t=triangle(car+.5*stride);
                    car+=stride;
                    if(car>=1){car-=1;if(cycleRange>0)cycleOffset=random()*cycleRange;}
                    double edge=.5/stride;
                    U=compare((m+signal)*a,t,edge);V=compare((m+signal)*v,t,edge);W=compare((m+signal)*w,t,edge);
                }else if(count==Config.WIDE){
                    double edge=1.6/Math.max(1e-8,step);
                    U=wideLeg(a,lim,edge);V=wideLeg(v,lim,edge);W=wideLeg(w,lim,edge);
                    fundamental*=4/Math.PI;
                }else if(valid){
                    double pos=(phase+dt)*count+.25,edge=.5/Math.max(1e-9,count*step),t=triangle(pos);
                    U=compare(m*a,t,edge);V=compare(m*v,offset==0?t:triangle(pos-offset),edge);W=compare(m*w,offset==0?t:triangle(pos+offset),edge);
                }else fundamental=0;
                uSum+=U;vSum+=V;wSum+=W;
                double ax=(2*U-V-W)/3-fundamental*a,by=(V-W)*.577350269+fundamental*b;
                if(mix==1){xHi[i]=ax;yHi[i]=by;}else{xHi[i]+=mix*(ax-xHi[i]);yHi[i]+=mix*(by-yHi[i]);}
            }
            if(tap!=null&&count==mode)tap.wave(uSum/HI,vSum/HI,wSum/HI);
        }
        boolean splitForce;
        final double[] radialHist=new double[128],ovalHist=new double[128],shearHist=new double[128];
        double roundForce,ovalForce,shearForce,sineForce;
        final double[] sineHist=new double[128];
        double reduce(double[] z){
            double q=0;
            for(int j=0;j<48;j++)q+=fir[j]*(z[(cursor-1-j)&127]+z[(cursor-97+j)&127]);
            return q+fir[48]*z[(cursor-49)&127];
        }
        double force(double s,double c){
            if(common){
                roundForce=2*(s*ia-c*ib)+.62*(ia*ia+ib*ib);
                ovalForce=2*(s*ia+c*ib)+.62*(ia*ia-ib*ib);
                sineForce=2*(c*ia-s*ib)-1.24*ia*ib;
                shearForce=c*ia+s*ib;
                if(profile.hq){ovalHist[cursor]=ovalForce;sineHist[cursor]=sineForce;shearHist[cursor]=shearForce;}
                return roundForce;
            }
            double radial=2*(s*ia-c*ib)+.62*(ia*ia+ib*ib);
            double oval=2*(s*ia+c*ib)+.62*(ia*ia-ib*ib);
            if(splitForce){
                roundForce=radial;ovalForce=oval;shearForce=c*ia+s*ib;
                if(profile.hq){radialHist[cursor]=radial;ovalHist[cursor]=oval;shearHist[cursor]=shearForce;}
            }
            return .96*radial+.47*oval+.32*(c*ia+s*ib);
        }
        double sample(double f,double fc,double m){
            double s=Math.sin(th), c=Math.cos(th),a=0,b=0,pressure=0;
            double t=(double)remaining/XFADE,k=t*t*(3-2*t);
            if(remaining>0)remaining--;
            if(profile.hq){
                fine(mode,s,c,m,f,fc,1);
                if(k>0)fine(previous,s,c,m,f,fc,k);
                for(int i=0;i<HI;i++){
                    double dt=TAU*(i+.5)*f/(HI*SR);
                    a+=xHi[i];b+=yHi[i];
                    ia+=hiAlpha*(xHi[i]-ia);ib+=hiAlpha*(yHi[i]-ib);
                    history[cursor]=force(s+dt*c,c-dt*s);cursor=(cursor+1)&127;
                }
                for(int i=0;i<48;i++)pressure+=fir[i]*(history[(cursor-1-i)&127]+history[(cursor-97+i)&127]);
                pressure+=fir[48]*history[(cursor-49)&127];
                if(common){roundForce=pressure;ovalForce=reduce(ovalHist);sineForce=reduce(sineHist);shearForce=reduce(shearHist);}
                else if(splitForce){roundForce=reduce(radialHist);ovalForce=reduce(ovalHist);shearForce=reduce(shearHist);}
                a/=HI;b/=HI;
            }else{
                excitation(mode,s,c,m,f,fc);a=va;b=vb;
                if(k>0){excitation(previous,s,c,m,f,fc);a+=k*(va-a);b+=k*(vb-b);}
                ia+=alpha*(a-ia);ib+=alpha*(b-ib);pressure=force(s,c);
            }
            if(common){
                th+=TAU*f/SR;if(th>=TAU)th-=TAU;
                return modal.emit(roundForce,ovalForce,sineForce,shearForce,s,c,f,m,field,cabin,cabTrim,extTrim);
            }
            double magnetic=frame.run(shell.run(pressure));
            drive+=(profile.saturation-drive)*.001;
            magnetic+=asym*.38*magnetic*magnetic/(1+magnetic*magnetic);
            magnetic/=Math.sqrt(1+drive*2.6*magnetic*magnetic);
            blend+=(profile.mix-blend)*.001;
            double weight=mode==0?(previous==0?1:1-k):previous==0?k:0;
            th+=TAU*f/SR; if(th>=TAU)th-=TAU;
            double raw=0,exterior=0,interior=0;
            if(rad.amount<1){
                double x=blend*magnetic+(1-blend)*(.75*a-.4330127*b);
                x+=field.enable*weight*(magnetic-x);
                if(dipType!=0 && profile3 && mode==0){
                    // Additional band-limited radiation at high carrier frequency.
                    // Crossfade instead of changing the gain abruptly at the knots.
                    double mid=Motor.smooth((fc-450)/560);
                    double top=Motor.smooth((m-.69)/.28);
                    double casing=miFrame.run(x);
                    x=x*(1-.71*top)+casing*(1.2+mid*4.2)*(1-.54*top);
                }
                x=roll.run(hp.run(x));if(profile.notchDb<0)x=cutBand.run(x);

                // Separate transfer functions, kept warm while changing the listener.
                double open=metal.run(peak.run(x));
                exterior=extTrim*(open+soft*(openRoll.run(openAir.run(open))-open));
                exterior=outsidePresence.run(exterior);
                double transmission=wall.run(x);
                double enclosed=.17*transmission+.67*floor.run(body.run(x));
                interior=cabTrim*(enclosed+soft*(smear(enclosed)-enclosed)+.15*transmission);
                raw=exterior+cabin*(interior-exterior);
            }
            double result=field.render(raw,th/TAU,car,ia,ib,f,mod,weight,cabin,extTrim,cabTrim,rad.amount);
            if(rad.amount<1&&tone.active&&weight>0&&field.enable<1){
                double legacy=tone.mix(exterior,interior,cabin,extTrim,cabTrim,car,th/TAU,carrier,weight,compensation,f);
                result+=(1-field.enable)*(legacy-raw);
            }
            if(rad.amount>0){
                double radiated=rad.emit(magnetic,c*ia+s*ib,dcBus*compensation,weight,field,cabin,extTrim,cabTrim);
                field.addition=field.addition*(1-rad.amount)+rad.amount*radiated;
                result*=1-rad.amount;
            }
            return result;
        }
    }
    static final class Comb {
        double[] b; int i; double damp,feedback;
        Comb(int n){b=new double[n];}
        double run(double x, double feedback) {
            double z=b[i]; damp+=.42*(z-damp);
            b[i]=x+feedback*damp; if(++i==b.length)i=0;
            return z;
        }
    }
    static final class Room {
        Comb[] combs=new Comb[4];
        double[] delay=new double[2048]; int p; double theta;
        Room(boolean cabin){
            int[] lengths=cabin?new int[]{547,739,937,1123}:new int[]{1493,1801,2069,2549};
            for(int i=0;i<4;i++)combs[i]=new Comb(lengths[i]);
        }
        double decay;
        boolean active;
        void clear(){
            if(!active)return;
            active=false;Arrays.fill(delay,0);p=0;theta=0;
            for(Comb c:combs){Arrays.fill(c.b,0);c.damp=0;c.i=0;}
        }
        void setDecay(double d){
            if(d==decay)return;
            decay=d;
            for(Comb c:combs)c.feedback=Math.pow(.001,c.b.length/(SR*d));
        }
        double run(double x,double inside,double reverb,double chorus){
            if(reverb==0&&chorus==0){clear();return 0;}

            active=true;delay[p]=x;
            double interior=.15*delay[(p-174)&2047]-.095*delay[(p-353)&2047];
            double exterior=.15*delay[(p-493)&2047]-.095*delay[(p-1057)&2047];
            double early=exterior+inside*(interior-exterior);
            if(chorus>.00001){
                double d=672+17*Math.sin(theta); int j=(int)d;
                theta+=TAU*.39/SR; if(theta>TAU)theta-=TAU;
                double v=delay[(p-j)&2047];
                early=early*reverb+chorus*.48*(v+(d-j)*(delay[(p-j-1)&2047]-v));
            }
            else early*=reverb;
            p=(p+1)&2047;
            double wet=0;
            if(reverb>0)for(Comb comb:combs)wet+=comb.run(x,comb.feedback);
            return early+reverb*(.155+.145*inside)*wet;
        }
    }
    static double clamp(double v,double lo,double hi){return v<lo?lo:v<=hi?v:hi;}
    static final class Input {
        final int id,notch;
        final double speed,volume,pan,cabin;
        final Config.Profile p;
        Input(int id,Config.Profile p,double speed,int notch,double volume,double pan,boolean in){
            this.id=id;this.p=p;this.speed=clamp(Math.abs(speed),0,400);this.notch=notch;
            this.volume=clamp(volume,0,1);this.pan=clamp(pan,-.94,.94);cabin=in?1:0;
        }
    }
    static final Input[] NONE=new Input[0];
    private final Voice[] voices=new Voice[16];
    private final int[] ids=new int[16];
    private final Input[] assigned=new Input[16];
    private final double[] l=new double[N],r=new double[N],send=new double[N];
    // Optional reference layers for Studio only. RTM keeps the car pack OGG tracks.
    static final class Bed {
        final Loops.Player player=new Loops.Player();
        final Trackside station=new Trackside();
        boolean reflections;
        double gearPhase,wheelPhase,mesh,wheel,v,gear,roll;
        double seat,level=1,monitor=1,listen=1;
        final EQ cab=new EQ(0,760,.68,0),underfloor=new EQ(2,260,1.2,3);
        int seed=33;
        final EQ air=new EQ(0,1050,.69,0),rollLP=new EQ(0,315,.7,0),cut=new EQ(1,56,.68,0);
        double run(Input x){
            double km=x==null?0:x.speed;
            double target=x==null?0:km/(3.6*Math.PI*x.p.wheelM);
            wheel+=(target-wheel)*.00055;
            mesh+=((x==null?0:x.p.meshHz(km))-mesh)*.00055;
            v+=(Math.min(1,km/70)-v)*.00055;
            gear+=((x==null||x.p.direct()?0:x.p.gear*x.volume*(x.notch==0?.33:1))-gear)*.00055;
            roll+=((x==null?0:x.p.track*x.volume)-roll)*.00055;
            wheelPhase+=TAU*wheel/SR;if(wheelPhase>=TAU)wheelPhase-=TAU;
            gearPhase+=TAU*mesh/SR;gearPhase%=TAU;
            seed=seed*1664525+1013904223;
            double noise=air.run(seed/2147483648.);
            double rumble=cut.run(rollLP.run(noise));
            double whine=mesh>9500?0:Math.sin(gearPhase+.21*Math.sin(wheelPhase*3))+.14*Math.sin(gearPhase*2);
            double a=gear*.61*Math.sqrt(v)*whine+roll*v*(8*rumble+1.05*noise);
            double b=.85*cab.run(underfloor.run(a));
            return level*(a+seat*(b-a));
        }
    }
    Bed bed;
    private final double[] indoor=new double[N];
    private final Room room=new Room(true),outdoor=new Room(false);
    private double in,rv,ch,ir;
    private final Response cabIR=new Response(),openIR=new Response();
    private Config.Profile space;
    final byte[] pcm=new byte[N*4];
    Dsp(){for(int i=0;i<16;i++){voices[i]=new Voice(i);voices[i].indoorSend=indoor;}}
    void render(Input[] inputs){
        Arrays.fill(l,0);Arrays.fill(r,0);Arrays.fill(send,0);Arrays.fill(indoor,0);Arrays.fill(assigned,null);
        // Preserve phase when distance sorting changes.
        for(Input x:inputs){
            for(int i=0;i<16;i++)if(voices[i].profile!=null && ids[i]==x.id){assigned[i]=x;break;}
        }
        for(Input x:inputs){
            int slot=-1;
            for(int i=0;i<16;i++){
                if(assigned[i]==x){slot=-1;break;}
                if(assigned[i]==null && (slot<0||voices[i].gain+voices[i].motor.gain<voices[slot].gain+voices[slot].motor.gain))slot=i;
            }
            if(slot>=0){
                if(ids[slot]!=x.id){voices[slot].station.clear();voices[slot].held.reset();voices[slot].env.reset(x.id);voices[slot].bodyQ.clear();}
                assigned[slot]=x;ids[slot]=x.id;
            }
        }
        voices[0].tap=trace;
        if(trace!=null){int start=trace.end;for(int i=0;i<N;i++){
            int j=(start+i)&Trace.MASK;trace.motor[j]=trace.pwm[j]=0;
        }}
        for(int i=0;i<16;i++)voices[i].add(assigned[i],l,r,send);
        if(inputs.length>0){
            Input x=inputs[0];space=null;
            for(Input source:inputs)if(!source.p.modal.enabled&&!source.p.radiation.enabled){space=source.p;break;}
            if(space!=null){room.setDecay(space.decay);outdoor.setDecay(space.decay);}
            double rvTarget=space==null?0:space.reverb,chTarget=space==null?0:space.chorus;
            rv+=(rvTarget-rv)*.2;ch+=(chTarget-ch)*.2;
            if(rvTarget==0&&rv<1.e-7)rv=0;
            if(chTarget==0&&ch<1.e-7)ch=0;
            in+=(x.cabin-in)*.48;
            if(bed!=null){
                bed.seat=in;
                bed.level+=(Math.pow(10,(x.cabin==1?x.p.cabinDb:x.p.exteriorDb)/20)-bed.level)*.48;
            }
        }
        if(bed!=null){
            Input main=inputs.length==0?null:inputs[0];
            bed.listen=main!=null&&main.p.field.enabled&&(main.p.field.isolated()||main.p.field.bands[3].mute)?0:1;
            if(main!=null&&bed.monitor==1&&bed.listen==0&&bed.v==0)bed.monitor=0;
            bed.player.begin(main);
            bed.reflections=bed.station.begin(main==null?null:main.p.modal,main!=null&&bed.listen>0);
        }
        if(bed!=null)for(int i=0;i<N;i++){
                bed.monitor+=.002*(bed.listen-bed.monitor);
                double pre=bed.player.sample(in)*bed.level*bed.monitor;
                if(trace!=null)trace.motor[(trace.end+i)&Trace.MASK]+=(float)pre;
                double under=pre+bed.monitor*bed.run(inputs.length==0?null:inputs[0]);
                l[i]+=under;r[i]+=under;
                if(bed.reflections){bed.station.run(under,in);l[i]+=bed.station.left;r[i]+=bed.station.right;}
                if(inputs.length>0&&(inputs[0].p.modal.enabled||inputs[0].p.radiation.enabled))continue;send[i]+=(1-in)*under;indoor[i]+=in*under;
        }
        double irTarget=space==null?0:space.irMix;
        if(irTarget>0||ir>1.e-6){
            int delay=space==null?0:(int)Math.round(space.preMs*48);
            Response.Kernel k=space==null?null:space.custom;
            cabIR.run(indoor,k==null?Response.CAB:k,delay);
            openIR.run(send,k==null?Response.OUT:k,delay);
        }else if(cabIR.last!=null){cabIR.run(indoor,null,0);openIR.run(send,null,0);}
        boolean roomOn=rv>0||ch>0;
        if(!roomOn){room.clear();outdoor.clear();}
        if(!roomOn&&irTarget==0&&ir<1e-6){
            ir=0;

        }else for(int i=0;i<N;i++){
            ir+=(irTarget-ir)*.001;
            double wet=ir*(cabIR.wet[i]+openIR.wet[i])+(roomOn?room.run(indoor[i],1,rv,ch)+outdoor.run(send[i],0,rv,ch):0);
            l[i]+=wet;r[i]+=wet;
        }
        output.write(l,r,pcm);
        if(trace!=null)trace.finish(assigned[0],voices[0],pcm);
    }
    final OutputStage output=new OutputStage();
}
