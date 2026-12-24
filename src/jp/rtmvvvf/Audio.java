package jp.rtmvvvf;
import javax.sound.sampled.*;

final class Audio implements Runnable {
    static final AudioFormat FORMAT=new AudioFormat(48000,16,2,true,false);
    private volatile Dsp.Input[] frame=Dsp.NONE;
    private volatile long last,retry;
    private volatile Thread thread;
    boolean studio;
    volatile Dsp.Trace trace;
    volatile String error="";
    void send(Dsp.Input[] f){
        frame=f;
        if(f.length==0)return;
        last=System.nanoTime();
        if(thread==null && (retry==0 || last-retry>=0))start();
    }
    private synchronized void start(){
        if(thread!=null)return;
        thread=new Thread(this,"RTM-VSE PCM");thread.setDaemon(true);thread.start();
    }
    public void run(){
        SourceDataLine line=null;
        try{
            Dsp d=new Dsp();if(studio)d.bed=new Dsp.Bed();
            line=AudioSystem.getSourceDataLine(FORMAT);
            line.open(FORMAT,6*d.pcm.length);line.start();error="";
            for(;;){
                long gap=System.nanoTime()-last;
                if(gap>1800000000L)break;
                d.trace=trace;
                d.render(gap>350000000L?Dsp.NONE:frame);
                int off=0;
                while(off<d.pcm.length){
                    int n=line.write(d.pcm,off,d.pcm.length-off);
                    if(n<=0)throw new IllegalStateException("PCM output stopped");
                    off+=n;
                }
            }
        }catch(Exception e){
            error=e.toString();retry=System.nanoTime()+5000000000L;
            System.err.println("[RTM-VSE Studio] "+error);
        }finally{
            try{if(line!=null)line.close();}finally{thread=null;}
        }
    }
}
