package jp.rtmvvvf;
final class PcmTestSupport {
 static int energy(Dsp d,int offset){int e=0;for(int i=offset;i<d.pcm.length;i+=4)e+=Math.abs((d.pcm[i]&255)+(d.pcm[i+1]<<8));return e;}
}
