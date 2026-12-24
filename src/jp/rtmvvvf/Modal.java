package jp.rtmvvvf;
import static jp.rtmvvvf.Dsp.*;
import static jp.rtmvvvf.Motor.*;
import static jp.rtmvvvf.Config.checkRange;

/**
 * Common relative-pressure model. No preset key, stage, speed, timer
 * or switch notification enters the radiation solver. Frequencies in Hz.
 * Inputs are ripple current, electrical angle, V/f flux proxy and rotor phase.
 */
final class Modal {
    static final class Settings {
        boolean enabled,vehicle;
        boolean exteriorFX, syncBody, rtmExterior, syncRoomBoost;
        double syncFill=.50,platform=.62,roofM=4.8,detail=.65;
        double paths=.50,motion=.38,hall=.34,rt60=.49;
        double pair=.60, variance=.012, spacing=2.15, height=.49, ground=.65,
               screen=.42, link=.58, seat=.24, decay=.23, lining=.68;
        
        double soft; // zero preserves the 0.9.1 path on existing documents
        double diameter=440,stiffness=1,damping=1,eccentricity=.045,slot=.85,mixing=.8,
               isolation=1, hf=1, output=1, rated=56, diffuse=.32;
        void check(){
            checkRange(platform,0,1);checkRange(roofM,3.4,9);checkRange(detail,0,1);
            checkRange(syncFill,0,1);checkRange(paths,0,1);checkRange(motion,0,1);checkRange(hall,0,1);checkRange(rt60,.10,1.2);
            checkRange(pair,0,1);checkRange(variance,0,.04);checkRange(spacing,1.4,3);
            checkRange(height,.25,.83);checkRange(ground,0,1);checkRange(screen,0,1);
            checkRange(link,0,1);checkRange(seat,0,1);checkRange(decay,.08,.65);checkRange(lining,0,1.5);
            checkRange(soft,0,1);checkRange(diffuse,0,1);checkRange(diameter,240,780);checkRange(stiffness,.45,2);checkRange(damping,.4,3);
            checkRange(eccentricity,0,.2);checkRange(slot,0,2);checkRange(mixing,0,2);
            checkRange(isolation,.3,3);checkRange(hf,.2,2);checkRange(output,0,3);checkRange(rated,20,200);
        }
    }
    // Three rotor slot families. Retain nearest stator harmonic, centre
    // and both signed sidebands. Projection is a leaky low-order truncation.
    static final class Family {
        double g0,g2,g4,h0,h2,h4,j0,j2,j4,weight,w,step;
        static double overlap(int delta,int order){
            double d=Math.abs(delta)-order;
            return 1/(1+2.6*d*d);
        }
        void config(int k,int zr,int zs,int poles){
            int d=k*zr-(int)Math.round(k*zr/(double)zs)*zs;
            double a=1/(1+.45*(k-1));
            g0=a*overlap(d,0);g2=a*overlap(d,2);g4=a*overlap(d,4);
            h0=a*overlap(d-poles,0);h2=a*overlap(d-poles,2);h4=a*overlap(d-poles,4);
            j0=a*overlap(d+poles,0);j2=a*overlap(d+poles,2);j4=a*overlap(d+poles,4);
        }
        void plan(double maxHz){weight=safe(maxHz);step=(weight-w)/N;}
        void emit(Modal b,double r,double i,double a,double h){
            w+=step;
            double c=.65*r*w,l=(r*a+i*h)*w,u=(r*a-i*h)*w;
            b.slot0+=g0*c+h0*l+j0*u;
            b.slot2+=g2*c+h2*l+j2*u;
            b.slot4+=g4*c+h4*l+j4*u;
        }
    }
    // Complex scattered response. Two coloured quadratures per band
    // scale the band itself and a short delayed copy; no independent hiss.
    final class Scatter {
        double a,b,c,d,x,y,dx,dy,energy,weight=1;
        final double[] history=new double[32];
        final int delay;
        final double alpha,norm,compression;
        Scatter(int n,double bw,double k){
            delay=n;alpha=1-Math.exp(-TAU*bw/1000);
            norm=Math.sqrt((2-alpha)*(2-alpha)*(2-alpha)/(alpha*(1+(1-alpha)*(1-alpha))));
            compression=k;
        }
        double apply(double value){
            if(clock==0){
                a+=alpha*(rand()-a);b+=alpha*(a-b);
                c+=alpha*(rand()-c);d+=alpha*(c-d);
                dx=(norm*b-x)/48;dy=(norm*d-y)/48;
            }
            x+=dx;y+=dy;
            double e=value*value;
            energy+=(e-energy)*(e>energy?.00042:.000075);
            weight+=.001*(1/Math.sqrt(1+compression*energy)-weight);
            history[pos&31]=value;
            return weight*(value*(1+spreadAmount*.52*x)+spreadAmount*y*history[(pos-delay)&31]);
        }
    }
    int seed,clock;
    double rand(){seed=1664525*seed+1013904223;return seed*8.06549e-10;}
    final Scatter low=new Scatter(19,7,21),mid=new Scatter(8,11,62),high=new Scatter(6,14,155);
    final Family first=new Family(),second=new Family(),third=new Family();
    final Radiation.Mode[] poles=new Radiation.Mode[16];
    final Spread[] radiators=new Spread[16];
    double intensity,spreadAmount=.32,upperTarget=1,midTarget=1,upperGain=1,midGain=1;
    boolean init;
    double scale;
    // Reduce reinforcement of very high switching orders in a low carrier
    // drive. Gains move on the structural branches, not on final PCM.
    void spectrum(double carrier,double f,boolean three){
        double base=carrier>0?carrier:Math.max(1,6*f);
        targetOrder=smooth((base/Math.max(1,f)-14)/21);
        double pivot=Math.max(base*(three?4.7:3.15),6*f);
        double x=pivot/(s.upperHz*scale);
        double y=pivot/(1.46*s.shellHz*scale);
        upperTarget=.39+.61*smooth((x-.08)/.90);
        midTarget=.34+.66*smooth((y-.12)/.95);
        if(!init){upperGain=upperTarget;midGain=midTarget;init=true;}
    }
    final EQ hp0=new EQ(1,95,.69,0),hp2=new EQ(1,85,.65,0),
        hp4=new EQ(1,115,.68,0),hpT=new EQ(1,55,.69,0),
        aperture=new EQ(0,8600,.72,0),leak=new EQ(0,2850,.72,0),
        mount=new EQ(0,1290,.69,0), mixLP=new EQ(0,5900,.72,0);
    final double[] room=new double[1024],air=new double[1024];
    int pos;
    double flux,shaft,side,slot0,slot2,slot4,energy,amp=1,
           overlap2,overlap4,rotor,stator;
    Settings m;
    Radiation.Settings s;
    boolean induction;
    final VehicleSound train;
    Modal(int id){train=new VehicleSound(id);seed=id*31+9421;for(int k=0;k<poles.length;k++){poles[k]=new Radiation.Mode();radiators[k]=new Spread(id,k);}}
    void mode(int k,double hz,double q){
        radiators[k].tune(clamp(hz,70,9700));
        poles[k].tune(clamp(hz,70,9700),clamp(q/m.damping,1,60));
    }
    // Additional exterior radiation only. Excite a support and two
    // split shell modes independently, using the actual three-phase force.
    final Radiation.Mode footPath=new Radiation.Mode(),shellPath=new Radiation.Mode(),
        ribPath=new Radiation.Mode(),lipPath=new Radiation.Mode();
    double fineLevel,highOrder,targetOrder;
    void set(Config.Profile p){
        m=p.modal;s=p.radiation;
        induction=p.field.im(p);
        int z=p.field.zr,u=p.field.zs,h=p.activePoles();
        rotor=z;stator=u;
        first.config(1,z,u,h);second.config(2,z,u,h);third.config(3,z,u,h);
        overlap2=Family.overlap(h,2);overlap4=Family.overlap(h,4);
        // Approximate geometric scaling only, not a calibrated FEM.
        scale=440/m.diameter*Math.sqrt(m.stiffness);double q=s.quality/3.5;
        double shell=s.shellHz*scale,upper=s.upperHz*scale;
        mode(0,1.89*shell,13*q);mode(1,upper*1.29,10*q);
        mode(2,.546*shell,22*q);mode(3,.571*shell,14*q);
        mode(4,.97*shell,11*q);mode(5,1.46*shell,15*q);
        mode(6,upper*.81,15*q);mode(7,upper,12*q);mode(8,upper*1.68,9*q);
        mode(9,s.supportHz,4.8);mode(10,s.panelHz,7.5);mode(11,1.18*s.panelHz,13);
        mode(12,1.83*s.panelHz,5.5);mode(13,.355*shell,8*q);
        mode(14,.347*shell,7.8*q);mode(15,.736*shell,11*q);
        if(m.vehicle)train.configure(m,s,scale);
        footPath.tune(clamp(shell*.36,85,3000),clamp(6*q/m.damping,1,35));
        shellPath.tune(clamp(shell*.81,180,5500),clamp(11*q/m.damping,1,40));
        ribPath.tune(clamp(upper*.67,600,8500),clamp(9*q/m.damping,1,40));
        lipPath.tune(clamp(upper*1.13,750,9800),clamp(7*q/m.damping,1,35));
        mount.set(0,clamp(1270/m.isolation,400,4200),.72,0);
        leak.set(0,clamp(2750/Math.sqrt(m.isolation),800,6200),.69,0);
    }
    void block(double fr,double fe){
        first.plan(fr*rotor+2*fe);second.plan(fr*rotor*2+2*fe);third.plan(fr*rotor*3+2*fe);
    }
    double at(int k,double x){
        double value=poles[k].run(x);
        if(intensity==0)return value;
        return radiators[k].run(value);
    }
    double emit(double common,double x,double y,double torque,double sn,double cs,
                double f,double modulation,FieldModel b,double cabin,double ci,double co){
        intensity+=(m.soft-intensity)*.0018;
        if(Math.abs(m.soft-intensity)<1e-7)intensity=m.soft;
        spreadAmount=m.diffuse*(1-.76*intensity);
        if(clock==0&&intensity!=0){
            double z=Math.min(1.35,intensity*1.43)*Math.min(1.25,m.diffuse/.32);
            if(m.vehicle)train.update(z);
            else for(int k=0;k<16;k++)radiators[k].update(k>=9&&k<=12?.76*z:z);
        }
        upperGain+=.001*(upperTarget-upperGain);
        midGain+=.001*(midTarget-midGain);
        double target=clamp(modulation*m.rated/Math.max(f,3),0,1.08);
        flux+=.00086*(target-flux);
        shaft+=b.fr/SR;shaft-=Math.floor(shaft);
        // Slow amplitude variation from a rotating imperfection, not PWM jitter.
        double ecc=m.eccentricity*sin(shaft);
        double c2=cs*cs-sn*sn,s2=2*sn*cs;
        slot0=slot2=slot4=0;
        double permeance=0;
        if(induction){
            double r=sin(shaft*rotor+.25),i=sin(shaft*rotor);
            double rr=r*r-i*i,ii=2*i*r;
            first.emit(this,r,i,c2,s2);
            second.emit(this,rr,ii,c2,s2);
            third.emit(this,rr*r-ii*i,rr*i+ii*r,c2,s2);
            permeance=r*first.w;
        }else{
            // Smooth rotor approximation: teeth interacting with a rotating field.
            double a=stator*b.fr+2*f;
            slot2=.36*sin(shaft*stator)*safe(a);
            slot4=.21*sin(shaft*stator)*c2*safe(a);
        }
        double effort=.32+.68*b.load;
        double slotStrength=.062*m.slot*flux*flux*effort*(1+.8*ecc)*smooth(b.fr*rotor/175);
        double pwr=flux*(.56+.44*effort);
        double g=1+b.enable*(b.bus[0].level-1),v=1+b.enable*(b.bus[1].level-1);
        double mix=1+b.enable*(b.bus[2].level-1);
        // Rotate the 2p doublet relative to the mounting points. Distinct
        // modes carry distinct histories, including across PWM transitions.
        double a=pwr*g*(1+ecc),d=x*.84+y*.54,e=y*.84-x*.54;
        double cross=m.mixing*mix*pwr*mixLP.run(.58*common+.42*d)*permeance*.55;
        double sc=slotStrength*v;
        double f0=hp0.run(a*common+sc*slot0+.27*cross);
        double f2=hp2.run(a*(.19+.81*overlap2)*d+sc*slot2+.61*cross);
        double f4=hp4.run(a*(.12+.88*overlap4)*e+sc*slot4-.42*cross);
        double t=hpT.run(a*torque);
        if(m.vehicle){
            if(++clock==48)clock=0;
            double out=train.run(f0,f2,f4,t,1+intensity*(midGain-1),1+intensity*(upperGain-1),
                                 cabin,ci,co,intensity);
            side=train.side;
            fineLevel+=.0016*(m.detail-fineLevel);
            highOrder+=.001*(targetOrder-highOrder);
            double drive=smooth(modulation);
            double shoe=footPath.run(t+.32*f0);
            double cover=shellPath.run(f2+(.16+.42*drive)*f0-.21*t);
            double ribs=ribPath.run(f4-.27*f2+(.22+.28*drive)*t);
            double lip=lipPath.run(f0-.24*f4);
            double amount=(1-cabin)*fineLevel*co*m.output*s.shellGain;
            double high=m.hf*s.upper*(.6+drive*.5);
            double pressure=(1.32-.62*drive)*shoe+(1.15+highOrder)*cover+high*(1.32*ribs+1.56*lip);
            side+=amount*(.21*cover-.33*high*ribs);
            return out+amount*pressure;
        }
        double breathing=1.04*at(0,f0)+1.02*at(1,f0);
        double ellipse=low.apply(1.75*at(2,f2+.19*f0)+1.15*at(3,f2-.12*t+.11*f0)+.95*at(4,f2));
        double flex=mid.apply(1.26*at(5,f4)+1.17*at(6,f4));
        double teeth=1.39*at(7,f4+.24*t)+1.22*at(8,f0-.35*f4);
        double foot=at(13,t);
        double z=intensity;
        double core=z==0?0:at(14,f0+.18*f2)+1.06*at(15,f0-.35*f4);
        double shell=s.shellGain*(.98*ellipse+.72*flex*(1+z*(midGain-1))+.21*foot+
            s.upper*m.hf*high.apply(breathing+teeth)*(1+z*(upperGain-1))+z*core*.42);
        double outside=aperture.run(shell+.086*(1-.97*z)*(f0+f2+f4));
        double support=mount.run((1-.38*z)*(.8*t+.64*f2+.29*f0)+.48*ellipse-.21*flex+.6*foot+.23*z*core);
        double body=1.25*at(9,support)+1.31*at(10,support)+1.37*at(11,support)+.92*at(12,support);
        double inside=s.structure*(body+.23*(1-.9*z)*support)/Math.sqrt(m.isolation)+s.air*leak.run(outside)/m.isolation;
        // Common soft knee on mechanical response; no stage/rpm gain maps.
        if(++clock==48)clock=0;
        double power=outside*outside+inside*inside;
        energy+=(power-energy)*(power>energy?.00056:.00012);
        amp+=.0016*(1/Math.sqrt(1+energy*72)-amp);
        double level=amp*7.4*m.output;
        double o=outside*level*co,l=inside*level*ci;
        int k=pos;air[k]=o;room[k]=l;pos=(k+1)&1023;
        double u=air[(k-89)&1023],v2=air[(k-248)&1023],a1=room[(k-173)&1023],a2=room[(k-392)&1023];
        side=s.reflection*((1-cabin)*(.17*u+.09*v2)+cabin*(.12*a1-.14*a2));
        return (1-cabin)*(o+s.reflection*(.23*u-.14*v2))+cabin*(l+s.reflection*(.26*a1+.17*a2));
    }
}
