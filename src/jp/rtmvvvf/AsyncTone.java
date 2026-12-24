package jp.rtmvvvf;
import static jp.rtmvvvf.Motor.*;
import static jp.rtmvvvf.Dsp.SR;

/** Empirical radiation model. Only the asynchronous portion is processed.
 * No sample playback, no time sequence. The two listeners share phase. */
final class AsyncTone {
    boolean active;
    Config.Profile p;
    double gi,go,ti,to,orderHz,v,speed,braking,brake,phase,plus,minus,flutter,flutter2;
    double slotHz,slotPhase,slotDetune,lowGain,highGain,lateIn,lateOut;
    int seed=819299;
    void configure(Config.Profile q,boolean fresh){
        slotHz=q.shaft(1)*q.slots;
        if(fresh){lateIn=q.lateIn;lateOut=q.lateOut;}
        p=q;orderHz=q.shaft(1)*q.sweepOrder;
        ti=Math.pow(10,q.asyncIn/20);to=Math.pow(10,q.asyncOut/20);
        if(fresh){gi=ti;go=to;}
        active=q.lateIn!=0||q.lateOut!=0||q.asyncIn!=0||q.asyncOut!=0||q.fanBand!=0||q.thirdBand!=0||q.sweepIn!=0||q.sweepOut!=0;
    }
    void command(double km,int n){
        if(n!=0){v=km;brake=n<0?1:0;}
    }
    static double bell(double x){return 1/(1+x*x);}
    // The pair observed in the later part of the asynchronous range is
    // approximated by the slot order +/- twice the electrical fundamental.
    // 42 is an acoustic fit, not a verified slot count. No time-based trigger.
    static double response(double hz){
        return smooth((hz-370)/180)*(.40+.39*bell((hz-748)/210)+.28*bell((hz-550)/90))
            *smooth((1880-hz)/560);
    }
    double late(double elec,double fundamental){
        double center=speed*slotHz;
        double f=2*fundamental;
        double step=center*(1+.185*flutter)/SR;
        slotPhase+=step;slotPhase-=Math.floor(slotPhase);
        slotDetune+=step*.0052;slotDetune-=Math.floor(slotDetune);
        double lo=slotPhase-2*elec,hi=slotPhase+2*elec;
        double a=response(center-f),b=response(center+f);
        lowGain+=.0008*(a-lowGain);highGain+=.0008*(b-highGain);
        // Keep both lines present through the 1P boundary. The PWM bus handles
        // that crossfade and gate-off, independently of the motor bus.
        return .434*lowGain*(sin(lo+.21)+.36*sin(lo+slotDetune)+.21*sin(lo-slotDetune+.4))
              +.402*highGain*(sin(hi+.36)+.33*sin(hi-slotDetune+.15)+.22*sin(hi+slotDetune));
    }
    // Carrier harmonics use the PWM triangle's actual phase including its
    // random cycle lengths. Fast electrical sidebands remain in the PWM bus.
    double mix(double out,double in,double cabin,double outTrim,double inTrim,
               double car,double elec,double fc,double w,double compensation,double fundamental){
        gi+=.0015*(ti-gi);go+=.0015*(to-go);
        speed+=.00085*(v-speed);braking+=.001*(brake-braking);
        double hz=speed*orderHz;
        seed=1664525*seed+1013904223;
        flutter+=.0031*(seed/2147483648.-flutter);
        flutter2+=.001*(flutter-flutter2);
        double step=hz*(1+.072*flutter)/SR;phase+=step;phase-=Math.floor(phase);
        plus+=step*1.006;plus-=Math.floor(plus);minus+=step*.995;minus-=Math.floor(minus);
        double low=smooth((hz-140)/370),high=smooth((p.sweepEnd-hz)/(.41*p.sweepEnd));
        if(high==0||low==0)high=0;
        double whine=high==0?0:low*high*(.6+.82*bell((hz-730)/150)+.30*bell((hz-1250)/270))*
           (sin(phase)+.38*sin(plus+.92*flutter2)+.29*sin(minus+1.2*flutter));
        double third=0,body=0,air=0;
        if(p.thirdBand>0)third=p.thirdBand*.106*safe(fc*3.65)*smooth((speed-2)/10)*
            (sin(3*car+2*elec)+.68*sin(3*car-2*elec)+.36*sin(3*car+4*elec));
        double mix=p.fanBand;
        if(mix>0){
            double fade=smooth((1280-fc)/335)*.91+.09;
            double upper=smooth((fc-580)/220);
            double lowBand=(.39+.17*bell((fc-352)/69))*(.39+.61*smooth((fc-216)/91));
            double one=upper*(.25+.21*bell((fc-835)/145))*(sin(car+2*elec)+.76*sin(car-2*elec)+.43*sin(car-4*elec));
            double two=lowBand*(1-.44*upper)*(sin(2*car+.12)+.36*sin(2*car+2*elec)+.26*sin(2*car-2*elec));
            double tail=.23*(1-fade)*(lateOut+cabin*(lateIn-lateOut));
            body=(fade+tail)*one*safe(fc*1.4)+fade*two*safe(fc*2.4);
            air=.29*bell((6*fc-3060)/405)*sin(6*car)*safe(fc*6)+
                .13*bell((4*fc-3050)/440)*sin(4*car+2*elec)*safe(fc*4.3)+
                .17*bell((3*fc-3020)/440)*sin(3*car)*safe(fc*3);
        }
        // Radiation is mixed alongside the filtered signal. Cabin loses more
        // high frequencies. Cancel the existing low-modulation lift on this path.
        double s=whine*(1-.13*braking);
        double extraOut=outTrim*(s*.31*p.sweepOut+third+mix*(body+air));
        double extraIn=inTrim*(s*.22*p.sweepIn*bell(hz/1750)+.19*third+mix*(body*.55+air*.25));
        if(p.lateIn+p.lateOut+lateIn+lateOut>1e-6){
            lateIn+=.00085*(p.lateIn-lateIn);lateOut+=.00085*(p.lateOut-lateOut);
            double pair=late(elec,fundamental);
            extraOut+=outTrim*pair*lateOut;
            extraIn+=inTrim*pair*lateIn*.79;
        }
        double raw=1-.975*mix;
        double a=out+w*((raw*go-1)*out+go*extraOut/compensation);
        double b=in+w*((raw*gi-1)*in+gi*extraIn/compensation);
        return a+cabin*(b-a);
    }
}
