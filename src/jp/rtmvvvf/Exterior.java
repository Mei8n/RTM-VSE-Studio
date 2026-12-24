package jp.rtmvvvf;
import java.util.Arrays;
import static jp.rtmvvvf.Dsp.*;

/** Exterior magnetic pressure only. All trajectories are on the wet branch.
 * A fixed direct path, six moving reflections, four-line damped orthogonal FDN.
 * State belongs to one voice, never to a sorted index in the current frame. */
final class Exterior {
    final double[] hist=new double[2048];
    final double[][] lines={new double[1277],new double[1601],new double[1879],new double[2221]};
    final double[] decay=new double[4],damp=new double[4];
    final int[] cursor=new int[4];
    final double[] base={179,297,468,728,1082,1556};
    final double[] d=new double[6],step=new double[6],v=new double[6],a=new double[6];
    double early,late,move,direct=1,left,right,shade,oldT=-1;
    int seed,pos,budget;
    boolean active;
    Exterior(int seed){reset(seed);}
    private double random(){seed=1664525*seed+1013904223;return seed/2147483648.;}
    void reset(int id){
        seed=0x7d456 + id*73244475;
        pos=budget=0;early=late=move=shade=left=right=0;direct=1;active=false;
        Arrays.fill(hist,0);
        for(double[] x:lines)Arrays.fill(x,0);
        Arrays.fill(cursor,0);Arrays.fill(damp,0);
        for(int j=0;j<6;j++){d[j]=base[j];a[j]=v[j]=step[j]=0;}
    }
    void copyFrom(Exterior e,boolean signal){
        reset(0);seed=e.seed;oldT=-1;
        move=e.move;pos=e.pos;early=e.early;late=e.late;active=e.active;budget=e.budget;
        for(int j=0;j<6;j++){d[j]=e.d[j];a[j]=e.a[j];v[j]=e.v[j];step[j]=e.step[j];}
        if(signal){
            shade=e.shade;
            System.arraycopy(e.hist,0,hist,0,hist.length);
            for(int j=0;j<4;j++){
                System.arraycopy(e.lines[j],0,lines[j],0,lines[j].length);
                cursor[j]=e.cursor[j];damp[j]=e.damp[j];
            }
        }
    }
    // Called once per 480 samples. Speed drives the rate of path changes, not the carrier.
    boolean begin(Modal.Settings m,double speed,boolean excite){
        boolean on=m.enabled&&m.exteriorFX&&(m.paths>0||m.hall>0);
        if(on&&excite)budget=(int)(SR*(.14+1.16*m.rt60));
        if(budget<=0){
            if(active)reset(seed);
            return false;
        }
        budget-=N;active=true;
        if(oldT!=m.rt60){
            oldT=m.rt60;
            for(int j=0;j<4;j++)decay[j]=Math.exp(-6.90775528*lines[j].length/(SR*oldT));
        }
        double rate=Math.min(.040,Math.abs(speed)/(3.6*343));
        move+=.17*((on?m.motion:0)-move);
        for(int j=0;j<6;j++){
            // Virtual reflectors slide past the train. Reverse before a delay boundary,
            // with unequal path excursions. Smoothly settle on the fixed taps at rest.
            double limit=105+52*j;
            double z=d[j]-base[j];
            if(a[j]==0 || (z*a[j]>0 && Math.abs(z)>limit*.72))
                a[j]=(a[j]==0?(j%2==0?1:-1):-Math.signum(a[j]))*(.65+.32*random());
            double vel=rate*move*(a[j]+.12*random())*2.12;
            v[j]+=.32*(vel-v[j]);
            double bound=clamp(.72*move+rate*8,0,1);
            step[j]=clamp(v[j]-(1-bound)*z/(N*39),
                     (-limit-z)/N,(limit-z)/N);
        }
        return true;
    }
    double tap(int j){
        double t=(d[j]+=step[j]);int k=(int)t;
        double x=hist[(pos-k)&2047];
        return x+(t-k)*(hist[(pos-k-1)&2047]-x);
    }
    void run(double x,Modal.Settings m,double cabin){
        double send=(m.enabled&&m.exteriorFX)?1-cabin:0;
        early+=.0017*(send*m.paths-early);late+=.0017*(send*m.hall-late);
        // Unit dry path at bypass. Keep fast edges in the direct sound.
        direct=1-.26*early-.14*late;
        shade+=.59*(x-shade);
        hist[pos]=shade;
        double p=.58*tap(0)-.39*tap(2)+.29*tap(4);
        double q=.56*tap(1)+.41*tap(3)-.28*tap(5);
        pos=(pos+1)&2047;
        for(int j=0;j<4;j++)damp[j]+=.49*(lines[j][cursor[j]]-damp[j]);
        double u=damp[0],w=damp[1],y=damp[2],z=damp[3];
        // Hadamard / 2 has operator norm 1. All feedback multipliers stay below 1.
        double src=.38*shade+.47*early*(p+q);
        lines[0][cursor[0]]=src+.5*decay[0]*(u+w+y+z);
        lines[1][cursor[1]]=-src+.5*decay[1]*(u-w+y-z);
        lines[2][cursor[2]]=src+.5*decay[2]*(u+w-y-z);
        lines[3][cursor[3]]=src+.5*decay[3]*(u-w-y+z);
        for(int j=0;j<4;j++)if(++cursor[j]==lines[j].length)cursor[j]=0;
        left=early*(1.28*p+.41*q)+late*.68*(u-w+y+.34*z);
        right=early*(1.28*q+.41*p)+late*.68*(y+z+u-.34*w);
    }
}
