package jp.rtmvvvf;
import static jp.rtmvvvf.Dsp.*;

/** Stereo-linked PCM peak control. Use only samples in the current render block.
 * Peak reduction propagates backwards 2 ms, recovers in about 120 ms.
 * A peak at the first sample must be handled immediately (no extra latency).
 */
final class OutputStage {
    private final double[] ceiling=new double[N];
    private double gain=1;
    void write(double[] l,double[] r,byte[] pcm){
        double limit=1;
        for(int i=N-1;i>=0;i--){
            double peak=Math.max(Math.abs(l[i]),Math.abs(r[i]));
            if(!Double.isFinite(peak)){l[i]=r[i]=0;peak=0;}
            limit=Math.min(limit+1./96,peak>3.68?3.68/peak:1);
            ceiling[i]=limit;
        }
        for(int i=0;i<N;i++){
            gain=Math.min(ceiling[i],gain+(1-gain)/5760);
            put(pcm,4*i,l[i]*gain);put(pcm,4*i+2,r[i]*gain);
        }
    }
    static void put(byte[] pcm,int i,double x){
        int y=(int)Math.round(8191.75*x);
        pcm[i]=(byte)y;pcm[i+1]=(byte)(y>>8);
    }
}
