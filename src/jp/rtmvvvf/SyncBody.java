package jp.rtmvvvf;
import java.util.Arrays;
import static jp.rtmvvvf.Dsp.*;

/** 48 kHz exterior pressure model. No oscillator, velocity window or pulse-count table.
 * The conventional path continues running so that disabling the model remains reversible.
 * Inputs are signed, base-rate generalized forces and the pre-environment modal pressure.
 */
final class SyncBody {
    private static final class Cascade {
        final EQ[] z;
        Cascade(double... v) {
            z=new EQ[v.length/5];
            for(int j=0,k=0;j<z.length;j++){
                EQ a=z[j]=new EQ(0,500,1,0);
                a.b0=v[k++];a.b1=v[k++];a.b2=v[k++];a.a1=v[k++];a.a2=v[k++];
            }
        }
        double run(double x){for(EQ a:z)x=a.run(x);return x;}
        void clear(){for(EQ a:z)a.z1=a.z2=0;}
    }
    // Bilinear Butterworth sections. Each row is b0 b1 b2 a1 a2, normalized to a0=1.
    // high order 5 500 Hz, low order 2 2400 Hz
    private static Cascade radUpper(){return new Cascade(
        0.89949350254575344,-0.89949350254575344,0,-0.9366022079920614,0,
        1,-2,1,-1.8954265748960721,0.89949353636520657,
        1,-2,1,-1.9561820795416798,0.96037940232351504,
        0.020083365564211232,0.040166731128422464,0.020083365564211232,-1.5610180758007182,0.64135153805756306);}
    // high order 5 492 Hz, low order 2 2200 Hz
    private static Cascade shearUpper(){return new Cascade(
        0.90101989235009938,-0.90101989235009938,0,-0.9375856023709972,0,
        1,-2,1,-1.8970788547246669,0.90101992360037164,
        1,-2,1,-1.9569346878719993,0.96100010369325073,
        0.017146595847246416,0.034293191694492832,0.017146595847246416,-1.5969294448714479,0.66551582826043365);}
    // high order 3 48 Hz, low order 2 125 Hz
    private static Cascade foundation(){return new Cascade(
        0.99373650235398747,-0.99373650235398747,0,-0.99373647154161471,0,
        1,-2,1,-1.9936971785141078,0.99373653316636057,
        6.6165543533214328e-05,0.00013233108706642866,6.6165543533214328e-05,-1.9768609995157977,0.97712566168993065);}
    // band order 3 [260, 435] Hz
    private static Cascade radBass(){return new Cascade(
        1.4687511942912461e-06,2.9375023885824923e-06,1.4687511942912461e-06,-1.9754352126355523,0.9773509787544713,
        1,0,-1,-1.983089686517461,0.98610865594257147,
        1,-2,1,-1.9898924670334424,0.99112193201737697);}
    // band order 3 [255, 445] Hz
    private static Cascade shearBass(){return new Cascade(
        1.876084000357937e-06,3.7521680007158739e-06,1.876084000357937e-06,-1.9735130224182182,0.97543329040909144,
        1,0,-1,-1.9815651396376117,0.98470839339260019,
        1,-2,1,-1.9893971411394917,0.99058467371892067);}
    // band order 2 [180, 490] Hz
    private static Cascade bass(){return new Cascade(
        0.00040012744571683292,0.00080025489143366584,0.00040012744571683292,-1.9583823369255806,0.96157344462086891,
        1,-2,1,-1.9812662672763304,0.98196176949805447);}
    // band order 2 [588, 655] Hz
    private static Cascade resonance(){return new Cascade(
        1.9110812685678388e-05,3.8221625371356776e-05,1.9110812685678388e-05,-1.986486956660293,0.99358296125515078,
        1,-2,1,-1.9879596879748085,0.99405242550925976);}
    // band order 3 [581, 654] Hz
    private static Cascade body(){return new Cascade(
        1.080324950675475e-07,2.1606499013509499e-07,1.080324950675475e-07,-1.9840133621624925,0.99048968871342968,
        1,0,-1,-1.9877989712848592,0.9949905269726792,
        1,-2,1,-1.9896167561905085,0.99547671854931774);}
    // high order 2 34 Hz
    private static Cascade cut(){return new Cascade(
        0.9968579046529763,-1.9937158093059526,0.9968579046529763,-1.9937059365184149,0.99372568209349044);}
    private static EQ bp(double hz,double q){
        EQ a=new EQ(0,hz,1,0);
        double k=Math.tan(Math.PI*hz/(SR*q)),d=1/(1+k);
        a.b0=k*d;a.b1=0;a.b2=-a.b0;a.a1=-2*d*Math.cos(TAU*hz/SR);a.a2=(1-k)*d;
        return a;
    }
    private static EQ dip(double hz,double q,double db){return new EQ(2,hz,q,db);}
    final EQ br=bp(620,23),bt=bp(623,16),bell=bp(1240,21),high=bp(1237,17),
        r621=bp(621,24),t619=bp(619,26),shoulder=bp(829,15),
        mud=dip(318,3,-3),edge=dip(645,2.4,-5),dip1=dip(647,39,-8),dip2=dip(679,37,-9);
    final EQ[] single={br,bt,bell,high,r621,t619,shoulder,mud,edge,dip1,dip2};
    final Cascade ru=radUpper(),su=shearUpper(),foundationPath=foundation(),rb=radBass(),sb=shearBass();
    final Cascade[] groups={ru,su,foundationPath,rb,sb};
    static final class Ear {
        final Cascade low=bass(),top=resonance(),mid=body(),hp=cut(),old=cut();
        double tone,peak,h,a;
        void step(double k,double main,double original){
            tone=low.run(k);peak=top.run(main);
            h=hp.run(main);a=old.run(original);
        }
        void clear(){low.clear();top.clear();mid.clear();hp.clear();old.clear();}
    }
    final Ear l=new Ear(),r=new Ear();
    final double[] ring=new double[256],bassRing=new double[256];
    final Exterior hall=new Exterior(0),bassHall=new Exterior(0);
    final Modal.Settings room=new Modal.Settings();
    static final double LOW=alpha(65),HIGH=alpha(80),CORE=alpha(55);
    static double alpha(double ms){return 1-Math.exp(-1000/(SR*ms));}
    static double power(double a,double b){return .5*(a*a+b*b);}
    int pos;
    double lowE,highE,coreE,originalE,g,w,blend,ramp,amount;
    boolean active,engage,air;
    double left,right;
    void clear(){
        if(!active)return;
        for(EQ x:single)x.z1=x.z2=0;
        for(Cascade x:groups)x.clear();
        l.clear();r.clear();
        Arrays.fill(ring,0);Arrays.fill(bassRing,0);
        pos=0;lowE=highE=coreE=originalE=g=w=blend=ramp=0;active=false;
    }
    boolean begin(Modal.Settings m,boolean on,double speed,Exterior old,boolean fx){
        if(!on && (!active || blend==0)){clear();return false;}
        if(!active){
            active=true;amount=m.syncFill;
            // At entry clone the pre-existing early paths so the non-synchronous section
            // does not need to run the two extra reverberators.
            hall.copyFrom(old,true);bassHall.copyFrom(old,false);
        }
        engage=on;
        air=fx && m.exteriorFX;
        if(air){
            double s=m.syncRoomBoost?ramp*ramp*(3-2*ramp):0;
            room.enabled=room.exteriorFX=true;
            room.motion=Math.min(1,m.motion*(1+s*(.10/.38)));
            room.paths=Math.min(1,m.paths*(1+s*.34));
            room.hall=Math.min(1,m.hall*(1+s*(.48/.34)));
            room.rt60=Math.min(1.2,m.rt60*(1+s*(.46/.49)));
            hall.begin(room,speed,true);bassHall.begin(room,speed,true);
        }
        ramp=clamp(ramp+(on?1:-1)/26.,0,1);
        return true;
    }
    void run(double raw,double sd,double radial,double shear,double forceScale,double ref,
             double aL,double aR,double fill,double cabin){
        blend=clamp(blend+(engage?1./4560:-1./3840),0,1);
        double mix=blend*blend*(3-2*blend);
        double f=radial*forceScale,t=-shear*forceScale;
        double x=f*mix,y=t*mix;
        double b=br.run(x),u=ru.run(x);
        // Two paths with identical anti-resonances are combined before the notches.
        double span=.32*u+.46*su.run(y)+1.46*r621.run(x)+2.78*t619.run(y)+.48*(1.38*b+2.65*bt.run(y));
        double highSound=.30*edge.run(mud.run(raw))+dip2.run(dip1.run(span))
              +1.32*bell.run(x)+.37*high.run(y)+.39*foundationPath.run(x)+.17*shoulder.run(u);
        double stereo=.45*sd+.068*ring[(pos-179)&255];
        double lower=sb.run(t),k=.33*rb.run(f)+.21*lower,ks=.073*bassRing[(pos-123)&255];
        ring[pos]=b;bassRing[pos]=lower;pos=(pos+1)&255;
        double hl=highSound+stereo,hr=highSound-stereo,kl=k+ks,kr=k-ks;
        if(air){
            hall.run(highSound,room,0);bassHall.run(k,room,0);
            hl=hl*hall.direct+hall.left;hr=hr*hall.direct+hall.right;
            kl=kl*bassHall.direct+bassHall.left;kr=kr*bassHall.direct+bassHall.right;
        }
        l.step(kl,hl,aL);r.step(kr,hr,aR);
        lowE+=LOW*(power(l.tone,r.tone)-lowE);
        highE+=HIGH*(power(l.peak,r.peak)-highE);
        // Scale the detector floor with distance, not the resonance gain itself.
        double norm=ref*ref+1e-15;
        g+=.0005*(lowE/(lowE+.0025*norm+7*highE)-g);
        double ol=l.h+1.213*g*(l.tone+.21*l.h),or=r.h+1.213*g*(r.tone+.21*r.h);
        coreE+=CORE*(power(l.mid.run(ol),r.mid.run(or))-coreE);
        originalE+=LOW*(power(l.a,r.a)-originalE);
        amount+=.001*(fill-amount);
        double base=originalE+.0001*norm;
        w+=.00055*(.84*amount*base/(base+3.6*coreE)-w);
        double wet=mix*(1-cabin);
        left=wet*(ol+w*(l.a-.15*ol)-aL);
        right=wet*(or+w*(r.a-.15*or)-aR);
    }
}
