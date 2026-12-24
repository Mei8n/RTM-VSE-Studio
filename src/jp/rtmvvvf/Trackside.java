package jp.rtmvvvf;
import static jp.rtmvvvf.Dsp.*;
import java.util.Arrays;

/** Studio exterior image sources. Distances in metres above the rail.
 * A second instance on the loop bus has the same geometry and timing.
 * Only reflected pressure is coloured. No oscillator or random process.
 */
final class Trackside {
    private final double[] history=new double[4096];
    private final double[] delay=new double[6],step=new double[6];
    private double target,amount,shade,roof,ground,wall;
    private int pos,tail;
    double left,right;
    void clear(){
        Arrays.fill(history,0);Arrays.fill(delay,0);
        pos=tail=0;amount=target=shade=left=right=0;
    }
    void path(int k,double extra){
        double next=clamp(extra*SR/343,1,4093);
        if(delay[k]==0)delay[k]=next;
        step[k]=clamp((next-delay[k])/N,-.038,.038);
    }
    boolean begin(Modal.Settings m,boolean active){
        target=m!=null&&m.enabled&&m.exteriorFX?m.platform:0;
        if(target>0&&active)tail=history.length+N;
        if(tail<=0){if(amount!=0)clear();return false;}
        tail-=N;
        if(m!=null){
            double d=2.6,ear=2.45,h=m.height;
            double direct=Math.hypot(d,ear-h);
            double reflected=Math.hypot(d,ear+h);
            double overhead=Math.hypot(d,2*m.roofM-h-ear);
            double opposite=Math.hypot(d+7.2,ear-h);
            ground=.45*m.ground*direct/reflected;
            roof=.85*direct/overhead;
            wall=.75*direct/opposite;
            path(0,reflected-direct);path(1,reflected-direct+.07);
            path(2,overhead-direct);path(3,overhead-direct+.15);
            path(4,opposite-direct);path(5,opposite-direct+.58);
        }
        return true;
    }
    private double tap(int k){
        double d=delay[k]+=step[k];int i=(int)d;
        double x=history[(pos-i)&4095];return x+(d-i)*(history[(pos-i-1)&4095]-x);
    }
    void run(double pressure,double cabin){
        amount+=.002*(target-amount);
        double outside=1-cabin;
        shade+=.61*(pressure*outside-shade);
        history[pos]=shade;
        double g=outside*amount;
        left=g*(ground*tap(0)+roof*tap(2)+wall*tap(4));
        right=g*(ground*tap(1)+roof*tap(3)+wall*tap(5));
        pos=(pos+1)&4095;
    }
}
