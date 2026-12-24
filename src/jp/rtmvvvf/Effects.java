package jp.rtmvvvf;
import static jp.rtmvvvf.Dsp.*;

// Audition only. Actual track triggers stay on KaizPatchX bogies.
final class Effects {
    final EQ barrier=new EQ(0,1850,.72,0);
    final double[] offset=new double[16],rate=new double[16];
    final double[] axles={0,2.1,14.25,16.35};
    int count,next,shots,cpIndex;
    float[] hit,cp;
    double speed,distance,interval,level,cpLevel,cpTarget,pitch;
    void begin(Input x){
        if(x==null){count=cpIndex=0;hit=cp=null;cpLevel=0;distance=0;return;}
        Config.Profile p=x.p;
        if(hit!=p.joint){count=next=0;distance=0;hit=p.joint;}
        if(cp!=p.cp){cp=p.cp;cpIndex=0;cpLevel=0;}
        interval=p.jointM;distance%=interval;
        speed=x.speed/(3.6*SR);level=x.volume*p.jointVol;
        pitch=1+.5*x.speed/Math.max(1,p.autoTop);
        cpTarget=p.cpTest?x.volume*p.cpVol:0;
    }
    void trigger(){
        if(count<offset.length)count++;
        if(next>=count)next=0;
        offset[next]=0;rate[next++]=pitch;shots++;
    }
    double read(double cabin){
        double y=0;
        if(hit!=null){
            if(speed>0){
                double end=distance+speed;
                for(double wheel:axles){
                    double mark=(wheel+1)%interval;
                    if((distance<=mark&&end>mark)||(end>=interval&&end-interval>mark))trigger();
                }
                distance=end>=interval?end-interval:end;
            }
            for(int j=0;j<count;j++){
                int i=(int)offset[j];
                if(i<hit.length){
                    y+=hit[i]+(offset[j]-i)*((i+1==hit.length?0:hit[i+1])-hit[i]);
                    offset[j]+=rate[j];
                }
            }
            y*=level;
        }
        if(cp!=null){
            cpLevel+=(cpTarget-cpLevel)*.0008;
            if(cpLevel>1e-6){y+=cp[cpIndex++]*cpLevel;if(cpIndex>=cp.length)cpIndex=0;}
            else cpIndex=0;
        }
        return y+cabin*(barrier.run(y)-y)*.8;
    }
}
