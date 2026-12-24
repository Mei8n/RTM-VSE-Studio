package jp.rtmvvvf;
// Phenomenological narrow-band path from the actual PWM carrier phase.
// Neither changes carrier timing nor feeds back into the voltage commands.
final class HeldStart {
    double blend, level, target, amount;
    boolean engaged;
    void reset(){engaged=false;blend=target=amount=level=0;}
    void command(Config.Profile p,double v,int n){
        if(n<=0 || !p.pwmEnabled || p.startTone<=0 || v>=1.65 || p.pulses(v,n)!=0)engaged=false;
        else if(v<.015)engaged=true;
        target=engaged?1-Motor.smooth(v/1.65):0;
        amount=target*p.startTone;
    }
    boolean active(){return target>0 || blend>.00001 || level>.00001;}
    double run(double phase,double hz,double cabin){
        blend+=(target-blend)*(target>blend?.002:.00065);
        level+=(amount-level)*(amount>level?.00021:.00065);
        // Fundamental, third and fourth can be heard ahead of the dominant second.
        double base=Motor.sin(phase)*Motor.safe(hz);
        double two=Motor.sin(phase*2+.07)*Motor.safe(hz*2);
        double three=Motor.sin(phase*3+.18)*Motor.safe(hz*3);
        double four=Motor.sin(phase*4+.31)*Motor.safe(hz*4);
        return .026*level*(base+(.23-.08*cabin)*two+(.49-.15*cabin)*three+(.96-.15*cabin)*four);
    }
}
