package jp.rtmvvvf;

import java.util.Arrays;

// The marked method body is also compiled into the model pack script by build.py.
// It consumes km/h and the RTM notch directly. No JS VM on the PCM thread.
final class Drive {
    // RTM script retains its per-channel limit. Studio has a floating-point mixer.
    final boolean studio;
    Drive(){this(false);}
    Drive(boolean studio){this.studio=studio;}
    static final int[] ref=Loops.REF;
    static final int RECORD=ref.length*3;
    final double[] volume=new double[RECORD+1],pitch=new double[RECORD+1];
    int count;
    final double[] memory={-1,0};
    void reset(){memory[0]=-1;memory[1]=0;}
    static double limit(double x){return Math.min(1,Math.max(0,x));}
    static double motorScale(double speed,double lift){double t=limit((speed-20)/40.0);return 1+lift*t*t*(3-2*t);}
    static boolean play(double v,double p){return v>.001&&p>=.5&&p<=2;}
    void sound(int id,double v,double p){
        if(play(v,p)){volume[id]=(float)(studio?v:Math.min(1,v));pitch[id]=(float)p;}
    }
    void begin(Dsp.Input x){begin(x,50);}
    void begin(Dsp.Input x,double dt){
        Arrays.fill(volume,0);
        count=0;
        if(x==null){reset();return;}
        Config.Profile p=x.p;
        count=p.baked()&&p.motorOn()?p.loops.count:0;
        onUpdate(x.speed,x.notch,p.motorGain,p.motorLift,p.fullElectric,p.brakeLow,0,0,p.lagMs,dt);
    }
    void onUpdate(double speed,int notch,double gain,double lift,boolean full,double cut,double clipRef,double clipGain,double lagMs,double dt){
        // BEGIN CONTROL
        if(count>0){
            double load=notch>0?limit(notch/3.0):notch==0||notch==-8?0:0.83*limit(-notch/4.0)*(full?1:limit((speed-cut)/2.0));
            double pull=notch>0?load:0,brake=notch<0?load:0;
            double blend=memory[0]<0||speed<=2||lagMs<=0?1:1-Math.exp(-dt/lagMs);
            memory[0]+=blend*(pull-memory[0]);
            memory[1]+=blend*(brake-memory[1]);
            double amp=gain*motorScale(speed,lift)*limit((speed-2)/4.0)*limit((2-speed/ref[count-1])/0.18);
            for(int i=0;i<count;i++){
                double base=ref[i],w=1;
                if(i>0)w*=limit((speed-ref[i-1])/(base-ref[i-1]));
                if(i+1<count)w*=limit((ref[i+1]-speed)/(ref[i+1]-base));
                double a=amp*Math.sqrt(w);
                sound(i*3,a*limit(1-memory[0]-memory[1]),speed/base);
                sound(i*3+1,a*memory[0],speed/base);
                sound(i*3+2,a*memory[1],speed/base);
            }
        }
        if(clipRef>0){
            double ratio=speed/clipRef;
            sound(RECORD,clipGain*limit((ratio-0.5)/0.16)*limit((2-ratio)/0.2),ratio);
        }
        // END CONTROL
    }
    static String name(int id){return id==RECORD?"recorded":(id%3==0?"roll_":id%3==1?"pull_":"brake_")+ref[id/3];}
}
