package jp.rtmvvvf;
import static jp.rtmvvvf.Dsp.*;
import static jp.rtmvvvf.Config.checkRange;

/** Reduced-order radiation of a traction motor. Band-pass modes represent
 * damped modal velocity. Coefficients are design values, not measured FRFs. */
final class Radiation {
    static final class Settings {
        boolean enabled;
        double shellHz=1110,upperHz=3150,quality=3.5,shellGain=1,upper=.78;
        double supportHz=268,panelHz=535,structure=1,air=.34,reflection=.52;
        void check(){
            checkRange(shellHz,350,2400);checkRange(upperHz,1900,6200);
            checkRange(quality,.7,14);checkRange(shellGain,0,2);checkRange(upper,0,2);
            checkRange(supportHz,95,480);checkRange(panelHz,300,1050);
            checkRange(structure,0,2);checkRange(air,0,1.5);checkRange(reflection,0,1);
        }
    }
    static final class Mode {
        double b,a1,a2,z1,z2;
        void tune(double hz,double q){
            double w=TAU*hz/SR,a=Math.sin(w)/(2*q);
            b=a/(1+a);a1=2*Math.cos(w)/(1+a);a2=(1-a)/(1+a);
        }
        double run(double x){
            double y=b*x+z1;
            z1=a1*y+z2;z2=-b*x-a2*y;
            return y;
        }
    }
    final Mode stator=new Mode(),ring=new Mode(),rib=new Mode(),tooth=new Mode(),edge=new Mode(),
        mount=new Mode(),floor=new Mode(),panel=new Mode(),box=new Mode();
    final EQ suspension=new EQ(0,1220,.73,0),safety=new EQ(0,7350,.71,0),leak=new EQ(0,3050,.71,0),
        hp=new EQ(1,106,.69,0),peak=new EQ(2,700,2,0),cut=new EQ(2,3000,2,0);
    final double[] taps=new double[1024];
    int pos;
    Settings s;
    double amount,target,side,link,trim,air,body,bright,echo,level;
    boolean notch;
    void set(Config.Profile p,boolean fresh){
        s=p.radiation;target=s.enabled?1:0;
        if(fresh){amount=target;air=s.air;body=s.structure;bright=s.upper;echo=s.reflection;level=s.shellGain;}
        double q=s.quality;
        stator.tune(p.frameHz,Math.max(1,p.frameQ*.56));
        ring.tune(s.shellHz,q);
        rib.tune(.53*s.shellHz+.41*s.upperHz,q*.76);
        tooth.tune(s.upperHz,q*1.16);
        edge.tune(Math.min(7900,1.52*s.upperHz),q*.88);
        mount.tune(s.supportHz,2.75);
        floor.tune(s.panelHz,3.45);
        panel.tune(1.62*s.panelHz,2.04);
        box.tune(p.coupling==Motor.Coupling.WN?p.wnBodyHz:
                 p.coupling==Motor.Coupling.TD?p.tdBodyHz:p.resHz,2.6);
        link=p.direct()||p.coupling==Motor.Coupling.OFF?0:p.field.box*p.couplingGain;
        FieldModel.Band b=p.field.bands[0];
        peak.set(2,b.hz,b.q,b.db);notch=p.notchDb<0;cut.set(2,p.notchHz,p.notchQ,p.notchDb);
        trim=p.threeLevel&&p.mitsuPower!=0?2.39:1;
    }
    void tick(){
        if(amount!=target){
            amount+=.0016*(target-amount);
            if(Math.abs(amount-target)<1e-6)amount=target;
        }
        side=0;
    }
    // All inputs are force/current derived. No leg-voltage input exists here.
    double emit(double magnetic,double quadrature,double scale,double async,FieldModel field,double cabin,double co,double ci){
        air+=.001*(s.air-air);body+=.001*(s.structure-body);
        bright+=.001*(s.upper-bright);echo+=.001*(s.reflection-echo);level+=.001*(s.shellGain-level);
        double active=field.enable;
        double drive=magnetic*scale*(1+async*(trim-1));
        if(active>0){
            double adjusted=peak.run(drive)*field.bus[0].level;
            quadrature*=1+active*(field.bus[0].level-1);
            drive+=active*(adjusted-drive);
        }
        if(notch)drive=cut.run(drive);
        // Slot and mixed forces have distinct spatial couplings and their own
        // modal EQ. Keep the gearcase reradiation separate from gear mesh.
        double slot=field.slotForce,mix=field.mixedForce;
        double base=hp.run(drive);
        double shear=scale*quadrature;
        double caseForce=base+.48*mix+.22*slot-.18*shear;
        double highForce=base+.93*mix+.47*shear;
        double radiatedBox=link*box.run(.45*base+slot+.38*mix);
        double skin=(1.28-1.0*async)*stator.run(base)+.79*ring.run(caseForce)+.78*rib.run(caseForce+.34*shear)
            +bright*(1.38*tooth.run(highForce)+.71*edge.run(highForce-.85*shear));
        double direct=safety.run(level*(.26*base+skin)+.96*slot+.53*mix+.53*radiatedBox);
        // Coupled suspension -> body panels, plus independent acoustic leakage.
        double support=suspension.run(base+.34*shear+1.05*slot+.48*mix+1.12*radiatedBox);
        double pivot=mount.run(support);
        double solid=1.35*pivot+1.01*floor.run(support+.29*pivot)+.51*panel.run(support-.21*pivot);
        double through=leak.run(direct);
        double inside=body*solid+air*through;
        double o=co*(1+active*async*(field.external-1))*direct;
        double i=ci*(1+active*async*(field.internal-1))*inside;
        // Two fixed short paths per listener. No pitch modulation. Retain
        // both histories across viewpoint changes, including a shared mono sum.
        int k=pos;
        taps[k]=o;taps[512+k]=i;
        double g=taps[(k-83)&511],h=taps[(k-287)&511];
        double a=taps[512+((k-157)&511)],b=taps[512+((k-439)&511)];
        pos=(k+1)&511;
        side=echo*((1-cabin)*(.14*g+.08*h)+cabin*(.12*a-.09*b));
        return (1-cabin)*(o+echo*(.27*g-.135*h))+cabin*(i+echo*(.21*a+.14*b));
    }
}
