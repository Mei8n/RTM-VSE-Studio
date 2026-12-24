package jp.rtmvvvf;
import static jp.rtmvvvf.Dsp.*;
/** Light stochastic quadrature scattering of an existing mechanical mode.
 * No additive signal, carrier phase feedback or per-vehicle maps.
 * A first order all-pass is in quadrature at the modal centre. Coefficients
 * interpolate for 48 frames, including the phase across the quadrature pair.
 */
final class Spread {
    private int seed;
    private double beta,k,norm,prior,ar,ai,br,bi,re=1,im,dr,di,depth;
    Spread(int voice,int mode){seed=3811+voice*122561+mode*313309;}
    double rand(){seed=seed*1664525+1013904223;return seed*8.06549e-10;}
    void tune(double hz){
        double w=Math.tan(Math.PI*hz/SR);
        beta=(w-1)/(w+1);
        double bw=Math.min(43,8+.008*hz);
        k=1-Math.exp(-TAU*bw/1000);
        norm=Math.sqrt(Math.pow(2-k,3)/(k*(1+(1-k)*(1-k))));
        depth=Math.min(.97,.67+.000078*hz);
    }
    void update(double amount){
        ar+=k*(rand()-ar);br+=k*(ar-br);
        ai+=k*(rand()-ai);bi+=k*(ai-bi);
        // Partially coherent response, with a bounded radius so stochastic
        // lobes do not cause deep amplitude pumping or isolated loud spikes.
        double scatter=Math.min(.966,amount*depth);
        double anchor=Math.sqrt(1-scatter*scatter);
        double u=anchor+.70710678*norm*scatter*br,v=.70710678*norm*scatter*bi;
        double gain=(1+.03*scatter)/Math.sqrt(.085+.915*(u*u+v*v));
        dr=(gain*u-re)/48;di=(gain*v-im)/48;
    }
    double run(double input){
        double quad=beta*input+prior;
        prior=input-beta*quad;
        re+=dr;im+=di;
        return re*input+im*quad;
    }
}
