package jp.rtmvvvf;

import static jp.rtmvvvf.Config.*;
import static jp.rtmvvvf.Dsp.*;

// Parameters inferred from the supplied synthesis video, not manufacturer data.
// Angular values in this class use turns except for the explicit radian conversion.
final class Hitachi {
    static double km(Profile p,int n,double hz){
        return (hz-Math.signum(n)*p.slip())*7.2*Math.PI*p.wheelM/(p.reduction()*p.activePoles());
    }
    static Stage[] schedule(Profile p,int n){
        double top=n>0?56.5:75;
        double start=km(p,n,.34*top),end=km(p,n,.48*top);
        double ma=n>0?.75:.74, mb=n>0?.95:.94;
        return new Stage[]{
            async(0,500,500,0,n>0?p.slip()/top:0,.34),
            async(start,500,1000,0,.34,.48),
            async(end,1000,1000,0,.48,ma),
            new Stage(km(p,n,ma*top),H3,.84,ma,mb),
            new Stage(km(p,n,mb*top),H1,0,mb,.999),
            new Stage(km(p,n,.999*top),1,0,.999,.999)};
    }
    static String asyncName(double m){return m<=.35?"ダイポーラ":m<.62?"移行中":"ユニポーラ";}
    // At low commands, the two switching boundaries sit at 1/4 and
    // 3/4 of the carrier height, giving four ripple groups per cycle.
    // Moving them towards the rails removes opposite-polarity dwell.
    static double dip(double ref,double triangle,double edge,double bias){
        double r=clamp(ref,-1,1),d=Math.max(Math.abs(r)*.5,bias);
        return .5*(Voice.leg(2*d+r-1-triangle,edge)+Voice.leg(r+1-2*d-triangle,edge));
    }
    static double width(Profile p,int mode,double freq,double m){
        double w=mode==H3T?p.h3Millis*.001*freq:p.h3Degrees/360;
        // q-w >= 0, q+w <= pi/2. Keep the requested fundamental feasible.
        if((2*Math.cos(TAU*w)-1)*Math.cos(TAU*w)<m||w>1./12)
            w=Math.min(w,Math.acos((1+Math.sqrt(1+8*m))*.25)/TAU);
        return Math.min(w,Math.min(1./12,m/TAU));
    }
    double first,second,third;
    void set(Profile p,int mode,double freq,double m){
        double w=width(p,mode,freq,m)*TAU,cos=Math.cos(w);
        // Positive half-cycle: [q-w,q], [q+w,pi-q-w], [pi-q,pi-q+w].
        // The Fourier fundamental / full six-step fundamental is
        // cos(q-w)-cos(q)+cos(q+w) = (2 cos(w)-1) cos(q).
        double c=clamp(m/(2*cos-1),0,1),s=Math.sqrt(Math.max(0,1-c*c));
        double t=c*Math.sin(w);
        first=Math.max(0,s*cos-t);second=s;third=s*cos+t;
    }
    double leg(double sine){
        double x=Math.abs(sine);
        return (x>=first&&x<second||x>=third)?Math.signum(sine):0;
    }
    static double single(double radians,double limit){
        double x=Math.sin(radians);
        return Math.abs(x)<limit?0:Math.signum(x);
    }
}
