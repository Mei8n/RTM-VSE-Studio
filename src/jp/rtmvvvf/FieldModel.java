package jp.rtmvvvf;

import static jp.rtmvvvf.Dsp.*;
import static jp.rtmvvvf.Motor.*;
import static jp.rtmvvvf.Config.checkRange;

/** Reduced-order induction machine radiation. Units are relative, not Pa.
 * One instance per voice. No allocation, trig or FFT in the audio loop. */
final class FieldModel {
    static final int PWM=0, SLOT=1, MIX=2, MECH=3;
    static final class Band {
        boolean mute,solo;
        double gain=1,hz=700,q=2.4,db=3;
        Band(){}
        Band(double f,double d){hz=f;db=d;}
        void check(){
            checkRange(gain,0,3);checkRange(hz,40,8000);
            checkRange(q,.3,24);checkRange(db,-18,18);
        }
    }
    static final class Settings {
        // Missing object in a legacy profile intentionally means legacy sound.
        boolean enabled,imWhenOff=true;
        int secondMode=-1,zr=38,zs=36,k=1,l=1,mode=2,firstK=3,firstL=3,nMin=1,nMax=4;
        double center=.26,side=1,saturation=0,early=.65,limit=1520,box=.22;
        Band[] bands={new Band(1250,0),new Band(735,5),new Band(1310,3),new Band(380,0)};
        boolean isolated(){for(Band b:bands)if(b.solo)return true;return false;}
        boolean im(Config.Profile p){
            return !p.direct()&&!p.motor.dc()&&p.motor!=Kind.PMSM&&p.motor!=Kind.SynRM
                &&(p.motor!=Kind.OFF||imWhenOff);
        }
        void check(){
            if(bands==null||bands.length!=4)throw new IllegalArgumentException("layers");
            for(Band b:bands){if(b==null)throw new IllegalArgumentException("band");b.check();}
            checkRange(zr,4,180);checkRange(zs,4,180);checkRange(k,1,8);checkRange(l,0,8);
            checkRange(firstK,1,8);checkRange(firstL,0,8);checkRange(mode,0,24);checkRange(secondMode,-1,24);
            checkRange(nMin,1,4);checkRange(nMax,nMin,4);
            for(double a:new double[]{center,side,saturation,early,box})checkRange(a,0,2);
            checkRange(limit,500,9000);
        }
    }
    static final class Bus {
        final EQ peak=new EQ(2,700,2,0);
        double target,level;
        void set(Band b,boolean solo,boolean fresh){
            target=b.mute||(solo&&!b.solo)?0:b.gain;
            if(fresh)level=target;
            peak.set(2,b.hz,b.q,b.db);
        }
        double run(double x){
            level+=.0018*(target-level);
            return level*peak.run(x);
        }
    }
    // Phase-sensitive detection of the n-th carrier group of the actual
    // Clarke current residual. Two matched real LP stages per quadrature.
    // Remodulation retains sidebands and the instantaneous carrier phase.
    static final class Group {
        double i,q,ii,qq,gate,target;
        double read(double a,double phase,double lp){
            double c=sin(phase+.25),s=sin(phase);
            i+=lp*(a*c-i);q+=lp*(a*s-q);
            ii+=lp*(i-ii);qq+=lp*(q-qq);
            gate+=.001*(target-gate);
            return 2*gate*(ii*c+qq*s);
        }
    }
    final Bus[] bus={new Bus(),new Bus(),new Bus(),new Bus()};
    final Group[] groups={new Group(),new Group(),new Group(),new Group()};
    final EQ out=new EQ(0,4800,.7,0),floor=new EQ(2,520,1.5,3),in=new EQ(0,1380,.66,0);
    final EQ housing=new EQ(2,410,3,5),wall=new EQ(0,1650,.7,0);
    final EQ dc=new EQ(1,90,.7,0),earlyLP=new EQ(0,1100,.72,0);
    Settings cfg;
    boolean induction;
    double fr,requested,spins,earlySpins,det,earlyDet,load,torque,lp,link,external,internal;
    double enable,target,sel0,minus,plus,satL,satH,fast,spatial,bandwidth;
    double slotForce,mixedForce;
    double lower,higher,flux,addition;
    static double overlap(int order,int mode){
        int d=Math.abs(Math.abs(order)-mode);
        return d>5?0:1/(1+.18*d*d);
    }
    double select(int order){
        double main=overlap(order,cfg.mode);
        return cfg.secondMode<0?main:Math.max(main,.83*overlap(order,cfg.secondMode));
    }
    void configure(Config.Profile p,boolean fresh){
        cfg=p.field;
        induction=cfg.im(p);
        target=cfg.enabled?1:0;
        if(fresh)enable=target;
        boolean solo=cfg.isolated();
        for(int j=0;j<4;j++)bus[j].set(cfg.bands[j],solo,fresh);
        int base=cfg.k*cfg.zr-cfg.l*cfg.zs,poles=p.activePoles();
        sel0=select(base);
        minus=select(base-poles);plus=select(base+poles);
        satL=select(base-2*poles);satH=select(base+2*poles);
        int front=cfg.firstK*cfg.zr-cfg.firstL*cfg.zs;
        fast=front>0?-1:1;
        spatial=select(front+(int)fast*poles);
        link=p.direct()||p.coupling==Coupling.OFF?0:cfg.box*p.couplingGain;
        double resonance=p.coupling==Coupling.WN?p.wnBodyHz:p.coupling==Coupling.TD?p.tdBodyHz:p.resHz;
        housing.set(2,resonance,2.4,6);
        out.set(0,Math.min(7800,p.outsideLP),.72,0);
        in.set(0,Math.min(2050,p.cabinLP),.67,0);
        floor.set(2,p.floorHz,1.5,p.floorDb);
        earlyLP.set(0,cfg.limit*.74,.69,0);
        external=Math.pow(10,p.asyncOut/20);
        internal=Math.pow(10,p.asyncIn/20);
    }
    void command(Config.Profile p,double km,int notch,double f,double fc,boolean fresh){
        requested=p.shaft(km);
        if(fresh)fr=requested;
        torque=Math.min(1,Math.abs(notch)/(notch<0?5.:4.));
        bandwidth=Math.min(.34*fc,Math.max(54,4.2*f+20));
        lp=1-Math.exp(-TAU*bandwidth/SR);
        for(int n=1;n<=4;n++){
            Group g=groups[n-1];
            g.target=n<cfg.nMin||n>cfg.nMax?0:safe(n*fc+4*f+requested*cfg.zr*cfg.k);
            if(fresh)g.gate=g.target;
        }
    }
    void tickModal(){
        addition=0;
        load+=.00065*(torque-load);
        fr+=.00055*(requested-fr);
        enable+=.0015*(target-enable);
        for(int k=0;k<3;k++){Bus b=bus[k];b.level+=.0018*(b.target-b.level);}
    }
    void tick(){
        enable+=.0015*(target-enable);
        if(Math.abs(enable-target)<1e-8)enable=target;
        slotForce=mixedForce=addition=0;
        if(enable==0)return;
        load+=.00065*(torque-load);
        fr+=.00055*(requested-fr);
        if(enable>0&&induction){
            double dz=cfg.k*cfg.zr*fr/SR,dh=cfg.firstK*cfg.zr*fr/SR;
            spins+=dz;spins-=Math.floor(spins);
            earlySpins+=dh;earlySpins-=Math.floor(earlySpins);
            det+=.0042*dz;det-=Math.floor(det);
            earlyDet+=.005*dh;earlyDet-=Math.floor(earlyDet);
        }
    }
    double mechanical(double x){
        if(enable==0)return x;
        return x+enable*(bus[MECH].run(x)-x);
    }
    // Electrical angle and current are from the shared PWM solver. Rotor
    // phase never follows carrier jitter. Integrated orders avoid pitch resets.
    double render(double raw,double angle,double car,double ia,double ib,
                  double fe,double m,double weight,double cabin,double co,double ci,double natural){
        if(enable==0)return raw;
        double w=enable*weight;
        double pwm=raw*(external+(internal-external)*cabin);
        double pure=bus[PWM].run(raw+weight*(pwm-raw));
        if(induction&&weight>0){
            double z=cfg.k*cfg.zr*fr,h=cfg.firstK*cfg.zr*fr;
            double e2=2*angle;
            // V/f is a bounded proxy for air-gap flux. No inferred absolute current.
            flux+=.001*(Math.min(1,m*52/Math.max(4,fe))-flux);
            double drive=(.32+.68*load)*(.38+.62*flux);
            double a=spins-e2,b=spins+e2;
            lower=Math.abs(z-2*fe);higher=z+2*fe;
            double low=minus*(sin(a+.21)+.31*sin(a+det)+.16*sin(a-det+.4));
            double high=plus*(sin(b+.36)+.32*sin(b-det+.15)+.15*sin(b+det));
            double slot=cfg.center*sel0*sin(spins)+cfg.side*(.88*low+.79*high);
            if(cfg.saturation>0)slot+=.36*flux*flux*cfg.saturation*(satL*sin(spins-2*e2)+satH*sin(spins+2*e2));
            slot*=safe(z+4*fe)*(.14+.86*smooth((z-266)/223));
            double u=earlySpins+fast*e2,f1=Math.abs(h+fast*2*fe);
            double early=earlyLP.run(cfg.early*spatial*smooth((f1-145)/320)*smooth((cfg.limit-f1)/(.36*cfg.limit))
                       *(sin(u)+.34*sin(u+earlyDet)+.22*sin(u-earlyDet+.3)));
            double field=bus[SLOT].run(.43*drive*(slot+early));
            // Actual residual spectrum x rotor permeance. For an input at
            // 2fc +/- fe this includes 2fc +/- (Zr*fr +/- fe); the 2fe
            // term can also produce +/-3fe. No fabricated missing carriers.
            double current=0;
            for(int j=0;j<4;j++)current+=groups[j].read(ia+.41*ib,(j+1)*car,lp);
            double permeance=.76*sel0*sin(spins)+.30*(minus*sin(a)+plus*sin(b));
            // Fundamental-flux x PWM-current forces modulated by the slot wave.
            double cross=.22*flux*(minus*sin(spins-angle)+plus*sin(spins+angle));
            double mixed=bus[MIX].run(2.8*drive*current*(permeance+cross)*smooth(z/100));
            // Coupling-mediated gearbox radiation carries the electromagnetic
            // lines; the true kinematic mesh remains on Motor's mechanical bus.
            slotForce=w*field;mixedForce=w*mixed;
            if(natural==1)return pure;
            double vibration=dc.run(field+mixed);
            double box=link*wall.run(housing.run(vibration));
            double exterior=co*external*out.run(vibration+.62*box);
            double interior=ci*internal*.78*in.run(floor.run(vibration+box));
            addition=w*(exterior+cabin*(interior-exterior));
        }
        return raw+enable*(pure-raw);
    }
}
