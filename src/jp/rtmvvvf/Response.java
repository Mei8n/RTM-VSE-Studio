package jp.rtmvvvf;
import java.util.Arrays;
import static jp.rtmvvvf.Dsp.*;

// Uniform 10 ms partitioned, zero-padded convolution. Each output block
// covers the same time interval as its input block. No extra lookahead.
final class Response {
    static final int L=1024,Z=2*L,MAX=30;
    static final double[] cos=new double[L],sin=new double[L];
    static final int[] index=new int[L];
    static {
        for(int i=0;i<L;i++){
            index[i]=Integer.reverse(i)>>>22;
            cos[i]=Math.cos(TAU*i/L);sin[i]=Math.sin(TAU*i/L);
        }
    }
    static void fft(double[] a,boolean inv){
        for(int i=0;i<L;i++){
            int j=index[i];if(i<j)for(int k=0;k<2;k++){double v=a[2*j+k];a[2*j+k]=a[2*i+k];a[2*i+k]=v;}
        }
        for(int m=2;m<=L;m*=2){
            int step=L/m;
            for(int i=0;i<Z;i+=2*m)for(int j=i,k=0;j<i+m;j+=2,k+=step){
                int l=j+m;double c=cos[k],s=inv?sin[k]:-sin[k];
                double x=c*a[l]-s*a[l+1],y=c*a[l+1]+s*a[l];
                a[l]=a[j]-x;a[l+1]=a[j+1]-y;a[j]+=x;a[j+1]+=y;
            }
        }
        if(inv)for(int i=0;i<Z;i++)a[i]/=L;
    }
    static final class Kernel {
        final double[][] blocks;
        final float[] samples;
        Kernel(float[] x){
            samples=Arrays.copyOf(x,Math.min(x.length,MAX*N));
            int n=Math.min(MAX,(x.length+N-1)/N);
            if(n==0)throw new IllegalArgumentException("IR が空です");
            blocks=new double[n][Z];
            for(int i=0;i<n;i++){
                for(int j=0;j<N&&i*N+j<x.length;j++)blocks[i][j*2]=x[i*N+j];
                fft(blocks[i],false);
            }
        }
    }
    static Kernel make(boolean cabin){
        float[] h=new float[cabin?7200:9120];
        int[] taps=cabin?new int[]{32,124,248,395,673,920,1444}:new int[]{17,98,271,558,1011,1554,2011};
        double[] amp={.36,-.20,.17,.13,-.11,.09,-.06};
        int seed=cabin?1937:779;
        double lo=0;
        for(int i=0;i<h.length;i++){
            seed=seed*1664525+1013904223;
            lo+=(cabin?.16:.36)*(seed/2147483648.-lo);
            double t=i/(double)SR;
            h[i]=(float)(.012*Math.sin(TAU*t*(cabin?264:810))*Math.exp(-t*131)
                +(i>380?.047*lo*Math.exp(-t*(cabin?46:36)):0));
        }
        for(int i=0;i<taps.length;i++)h[taps[i]]+=amp[i];
        return new Kernel(h);
    }
    static final Kernel CAB=make(true),OUT=make(false);
    final double[][] ring=new double[MAX][Z];
    final double[] sum=new double[Z],tail=new double[N],wet=new double[N];
    final double[] delay=new double[4096];
    int head,valid,cursor;
    Kernel last;
    void run(double[] input,Kernel h,int predelay){
        if(h!=last){last=h;valid=0;Arrays.fill(tail,0);Arrays.fill(delay,0);}
        if(h==null){Arrays.fill(wet,0);return;}
        head=(head+1)%MAX;
        double[] block=ring[head];Arrays.fill(block,0);
        for(int j=0;j<N;j++)block[2*j]=input[j];
        fft(block,false);
        Arrays.fill(sum,0);
        valid=Math.min(valid+1,h.blocks.length);
        for(int i=0;i<valid;i++){
            double[] a=ring[(head+MAX-i)%MAX],b=h.blocks[i];
            for(int j=0;j<Z;j+=2){
                sum[j]+=a[j]*b[j]-a[j+1]*b[j+1];
                sum[j+1]+=a[j]*b[j+1]+a[j+1]*b[j];
            }
        }
        fft(sum,true);
        for(int i=0;i<N;i++){
            delay[cursor]=sum[2*i]+tail[i];tail[i]=sum[2*(i+N)];
            wet[i]=delay[(cursor-predelay)&4095];cursor=(cursor+1)&4095;
        }
    }
}
