package jp.rtmvvvf;
import java.io.*;
import java.util.*;
import javax.sound.sampled.*;
import java.util.concurrent.TimeUnit;
import static jp.rtmvvvf.Dsp.SR;

// Studio only. Store spectral parameters; build fresh periodic noise and narrow lines.
final class Samples {
    static class Link {String s;double v;}
    static class Row {
        String name;double[] noise,bands;double[][] peaks;Link[] js;
        public String toString(){return name+(js.length==0?"":"   /   "+js[0].s);}
    }
    static class Data {Row[] rows;double[] axis;}
    static final Data bank=bank();
    static Data bank(){
        try(Reader in=new InputStreamReader(Samples.class.getResourceAsStream("/bank.json"),"UTF-8")){
            return Config.G.fromJson(in,Data.class);
        }catch(Exception e){throw new IllegalStateException(e);}
    }
    static float[] build(Row row){
        final int n=131072;double df=SR/(double)n;
        double[] a=new double[n],b=new double[n],axis=bank.axis;
        double[] bands={25,120,350,650,1500,2600,4800,10000},power=new double[7];
        int first=(int)Math.ceil(25/df),end=(int)Math.ceil(10000/df);
        for(int i=first,j=1;i<end;i++){
            double f=i*df;
            while(j<axis.length-1&&axis[j]<f)j++;
            double u=(f-axis[j-1])/(axis[j]-axis[j-1]);
            a[i]=df*Math.pow(10,(row.noise[j-1]*(1-u)+row.noise[j]*u)*.1);
        }
        for(double[] peak:row.peaks){
            double f=peak[0],sd=Math.max(df*.67,peak[2]);
            for(int i=Math.max(first,(int)((f-4*sd)/df));i<end&&i*df<=f+4*sd;i++){
                double t=(i*df-f)/sd;
                a[i]+=Math.pow(10,peak[1]/10)*df/(2.50663*sd)*Math.exp(-.5*t*t);
            }
        }
        for(int i=first,j=0;i<end;i++){
            if(i*df>=bands[j+1])j++;power[j]+=a[i];
        }
        Random rng=new Random(92713);
        for(int i=first,j=0;i<end;i++){
            if(i*df>=bands[j+1])j++;
            double phase=rng.nextDouble()*2*Math.PI;
            double m=Math.sqrt(.5*a[i]*Math.pow(10,row.bands[j]/10)/Math.max(1.e-14,power[j]));
            a[i]=a[n-i]=m*Math.cos(phase);b[i]=m*Math.sin(phase);b[n-i]=-b[i];
        }
        for(int i=0;i<n;i++){
            int j=Integer.reverse(i)>>>15;
            if(i<j){double u=a[i];a[i]=a[j];a[j]=u;u=b[i];b[i]=b[j];b[j]=u;}
        }
        for(int m=2;m<=n;m*=2){
            double c=Math.cos(2*Math.PI/m),s=Math.sin(2*Math.PI/m);
            for(int i=0;i<n;i+=m){
                double x=1,y=0;
                for(int j=i;j<i+m/2;j++){
                    int k=j+m/2;
                    double u=x*a[k]-y*b[k],v=y*a[k]+x*b[k],z=x*c-y*s;
                    y=x*s+y*c;x=z;
                    a[k]=a[j]-u;b[k]=b[j]-v;a[j]+=u;b[j]+=v;
                }
            }
        }
        float[] out=new float[n];
        for(int i=0;i<n;i++)out[i]=(float)(.19*a[i]);
        return out;
    }
    static void restore(Config config){
        for(Config.Profile p:config.profiles.values()){
            if(p.reference==null||p.reference.isEmpty())continue;
            for(Row r:bank.rows)if(r.name.equals(p.reference)){p.clip=build(r);p.clipName=r.name;break;}
        }
    }
    static final AudioFormat mono=new AudioFormat(SR,16,1,true,false);
    static float[] read(InputStream in,int limit)throws IOException{
        ByteArrayOutputStream output=new ByteArrayOutputStream();byte[] buf=new byte[16384];
        while(output.size()<limit*2){
            int n=in.read(buf,0,Math.min(buf.length,limit*2-output.size()));if(n<=0)break;output.write(buf,0,n);
        }
        byte[] b=output.toByteArray();float[] w=new float[b.length/2];
        for(int i=0;i<w.length;i++)w[i]=((b[i*2]&255)+(b[i*2+1]<<8))/32768f;
        return w;
    }
    static float[] load(File file,boolean ir)throws Exception{return load(file,ir,false);}
    static float[] load(File file,boolean ir,boolean shot)throws Exception{
        int limit=ir?Response.MAX*Dsp.N:SR*60;
        float[] raw;
        if(file.getName().toLowerCase(Locale.ROOT).endsWith(".ogg")){
            String cmd=StudioChildren.ffmpeg();
            Process proc;
            try{
                proc=StudioChildren.start(new ProcessBuilder(cmd,"-nostdin","-loglevel","error","-f","ogg","-i",file.getAbsolutePath(),"-vn","-t",ir?"0.3":"60","-ac","1","-ar","48000","-f","s16le","pipe:1").redirectError(ProcessBuilder.Redirect.INHERIT));
            }catch(IOException e){throw new IOException("OGG の読込には FFmpeg が必要です。PCM WAV は直接開けます。");}
            java.util.concurrent.ScheduledFuture<?> timeout=StudioChildren.limit(proc,12);
            try(InputStream stream=proc.getInputStream()){
                raw=read(stream,limit);
                if(!proc.waitFor(8,TimeUnit.SECONDS)||proc.exitValue()!=0)throw new IOException("OGG を読み込めません");
            }finally{timeout.cancel(false);StudioChildren.finish(proc);}
        }else{
            try(AudioInputStream stream=AudioSystem.getAudioInputStream(file);
                AudioInputStream pcm=AudioSystem.getAudioInputStream(mono,stream)){raw=read(pcm,limit);}
        }
        if(raw.length<(ir?2:shot?480:4800))throw new IOException("素材が短すぎます。走行音には 0.1 秒以上の音声を指定してください。");
        double energy=0;for(float v:raw)energy+=v*v;
        if(energy<1.e-12)throw new IOException("無音の素材です");
        if(shot)return raw;
        if(ir){
            double scale=.74/Math.sqrt(energy);
            for(int j=0;j<raw.length;j++)raw[j]*=scale;
            return raw;
        }
        int fade=Math.min(2400,raw.length/8),n=raw.length-fade;
        float[] x=Arrays.copyOfRange(raw,fade,raw.length);
        for(int i=0;i<fade;i++){
            double w=.5-.5*Math.cos(Math.PI*i/(fade-1));
            x[n-fade+i]=(float)((1-w)*x[n-fade+i]+w*raw[i]);
        }
        return x;
    }
}
