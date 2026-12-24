package jp.rtmvvvf;
import static jp.rtmvvvf.Motor.*;
import static jp.rtmvvvf.Dsp.*;

// Acoustic approximations, not contact forces or measured transfer functions.
// Fixed modes stay in Hz. Rotating orders follow the integrated phases in Motor.
final class Transmission {
    // Constant peak bandpass, direct form II transposed. Each voice owns its history.
    static final class Mode {
        double b,a1,a2,z1,z2;
        void tune(double hz,double q){
            double t=TAU*hz/SR,alpha=Math.sin(t)/(2*q);
            b=alpha/(1+alpha);a1=-2*Math.cos(t)/(1+alpha);a2=1-2*b;
        }
        double tick(double x){
            double y=b*x+z1;z1=z2-a1*y;z2=-b*x-a2*y;return y;
        }
        void reset(){z1=z2=0;}
    }
    final Mode box=new Mode(),mount=new Mode(),upper=new Mode(),knock=new Mode();
    Coupling type;
    double signedTorque,tail,rough,fanCurve,mesh2,mesh3,mesh4,mesh5,mesh6,peak;
    void configure(Config.Profile p){
        if(type!=p.coupling){
            type=p.coupling;box.reset();mount.reset();upper.reset();knock.reset();tail=rough=0;
            signedTorque=Double.NaN;
        }
        double f=690,m=185,u=1790;
        switch(type){
            case WN:f=1090;m=p.wnBodyHz;u=3020;break;
            case TD:f=850;m=p.tdBodyHz;u=1450;break;
            case HOLLOW:f=p.discHz;m=218;u=990;break;
            case RIGHT:f=645;m=p.angleHz;u=1270;break;
            case HUNG:f=p.hungHz;m=156;u=2.12*f;break;
            case DDM:f=465;m=172;u=1180;break;
            default:break;
        }
        box.tune(f,4.3);mount.tune(m,2.1);upper.tune(u,4.6);knock.tune(f*.78,12);
    }
    void command(Config.Profile p,double torque,double fr,boolean starting){
        // Load release and torque reversal can move contact to the other flank.
        // Ignore first allocation, setting changes and tiny notch fluctuations.
        if(!starting&&!Double.isNaN(signedTorque)&&!p.direct()){
            double change=Math.abs(torque-signedTorque);
            if(change>.16)tail=Math.min(1.5,tail+(change-.16)*smooth(fr/9));
        }else tail=0;
        signedTorque=torque;
        double mesh=fr*p.teeth;
        mesh2=safe(2*mesh);mesh3=safe(3*mesh);mesh4=safe(4*mesh);mesh5=safe(5*mesh);mesh6=safe(6*mesh);
        fanCurve=smooth(fr/63);
    }
    double geared(Config.Profile p,double mesh,double slot,double gear,double body,double rot,
        double shaft,double wheel,double q,double noise,double air,double load,double brake,double seat,double flow){
        if(type==Coupling.OFF||type==Coupling.CROSS)return mesh;
        double rotor=sin(shaft),axle=sin(wheel),mid=sin(2*shaft);
        rough+=.005*(noise-rough);
        double force=body*(.23+.77*load);
        double roll=body*(.68+.32*load);
        double add=0;
        double impact=0;
        if(tail>1e-5){
            double burst=knock.tick(noise*tail);
            impact=p.impact*gear*tail*safe(rot*p.teeth)*(.41*sin(q+.13*rotor)+3*burst);
            tail*=type==Coupling.HUNG?.99955:.99936;
        }
        switch(type){
            case WN:
                // Drive excitation transmitted to housing; no fixed 3150 Hz oscillator.
                add=box.tick(mesh)*.57+upper.tick(slot+.12*mesh)*.69
                    +.31*mount.tick(mesh+.26*air*roll)+impact*.94;
                break;
            case TD:
                // Turbulent sound persists at zero torque. A shroud reduces this path.
                double wind=p.tdAir*flow*fanCurve*(p.quietTD?.13:.52);
                add=wind*(1+.18*mid+.11*axle)*(air*.64+upper.tick(noise)*1.23)
                    +box.tick(mesh)*.18+mount.tick(.17*mesh+.16*roll*mid)+.16*impact;
                break;
            case HOLLOW:
                // Separate flex plate vibration from the motor's own cooling orders.
                double twist=sin(4*shaft+.022*axle+.16*rough);
                double pair=.47*twist+.32*sin(8*shaft+.19)+.19*sin(16*shaft+.03*rotor);
                add=.32*box.tick(mesh)+.36*mount.tick(roll*pair)
                    +upper.tick(roll*air*.56+mesh*.31)+.37*roll*pair+.27*impact;
                break;
            case RIGHT:
                // Axial transfer and low housing resonance for a right-angle bevel gear.
                double movement=.045*axle+.023*mid+.05*brake+.14*rough;
                double tooth=gear*force*safe(rot*p.teeth)*(.37*sin(q+movement)
                    +p.bevelEdge*(.55*mesh2*sin(2*q+movement)+.26*mesh3*sin(3*q+.04*axle)));
                double draw=sin(4*shaft+.035*axle)+.57*mid+.32*sin(6*shaft+.11*rotor);
                double pull=body*(.4+.81*load+.12*brake)*(.83+.17*seat);
                add=(.3+.44*p.bevelEdge)*mesh+tooth+.59*box.tick(tooth+.5*mesh)
                    +pull*(.48*draw+.78*mount.tick(draw+.48*air))+.32*impact;
                break;
            case HUNG:
                // A rougher tooth-force waveform, wheel-rate modulation and stronger structure path.
                double phase=q+.064*axle+.035*rotor+.28*rough+.045*brake;
                double teeth=safe(rot*p.teeth)*(sin(phase)+.66*mesh2*sin(2*phase+.12)
                    +.39*mesh3*sin(3*phase+.31)+.23*mesh4*sin(4*phase+.42)
                    +.15*mesh5*sin(5*phase+.05)+.09*mesh6*sin(6*phase+.19));
                double drive=gear*body*(.26+.82*load+.12*brake)*(1+.19*axle+.12*mid+1.25*rough);
                double contact=drive*teeth;
                double support=mount.tick((1+.29*axle)*(air*1.15+.61*mid+.31*sin(4*shaft)));
                add=.79*mesh+contact*.81+.78*box.tick(contact+.46*mesh)+.32*upper.tick(contact)
                    +roll*(.6+.48*seat)*support+1.19*impact;
                break;
            default:break;
        }
        double gain=p.couplingGain*p.boxGain;
        if(type==Coupling.HUNG||type==Coupling.RIGHT)return mesh*.39+gain*add;
        return mesh+gain*add;
    }
    // Independent low-speed enclosed PM drive. No pinion phase or cooling blade input.
    double direct(Config.Profile p,double body,double rot,double shaft,double hz,double e,
        double load,double regen,double noise,double drift,double flow){
        double ripple=.27*drift+.019*sin(shaft);
        double radius=.48*sin(2*e+ripple)+.16*sin(4*e+.12);
        double torque=.56*sin(6*e+.13*regen+ripple)+.21*safe(12*hz)*sin(12*e+.03);
        double slots=p.slots*shaft;
        double line=safe(p.slots*rot+2*hz)*p.slotLevel*(.4*sin(slots)+.28*sin(slots+2*e)+.24*sin(slots-2*e));
        double field=(.16+.84*load)*body*(.78*radius+torque+line);
        double casing=.42*box.tick(field)+.29*upper.tick(field);
        double bearing=mount.tick(noise*flow*1.8+body*.15*sin(4*shaft));
        return p.couplingGain*(p.ddFlux*(field+p.boxGain*casing)+bearing+.035*flow*noise);
    }
}
