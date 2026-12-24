package jp.rtmvvvf;
import java.io.*;
import java.util.*;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipFile;
import static jp.rtmvvvf.Dsp.*;

public class Studio102Test {
    static void check(boolean yes,String reason){if(!yes)throw new AssertionError(reason);}
    static int sample(byte[] x,int i){return (short)((x[i]&255)|(x[i+1]<<8));}
    static void output(){
        double[] a=new double[N],b=new double[N]; byte[] buf=new byte[N*4];
        OutputStage mix=new OutputStage();
        Arrays.fill(a,1);Arrays.fill(b,-.5);mix.write(a,b,buf);
        check(sample(buf,0)==8192 && sample(buf,2)==-4096,"linear below ceiling");
        for(int i=0;i<N;i++){a[i]=i%79==0?25:1;b[i]=-a[i]/2;}
        mix.write(a,b,buf);
        for(int i=0;i<buf.length;i+=4){
            int l=sample(buf,i),r=sample(buf,i+2);
            check(l<=30146&&l>0&&Math.abs(l+2*r)<=1,"stereo peak "+l+" "+r);
        }
    }
    static long[] render(Config.Profile p,boolean cabin,double v){
        Dsp d=new Dsp();d.bed=new Bed();
        Input[] input={new Input(1,p,v,5,1,0,cabin)};
        long power=0,side=0,hash=7;
        for(int k=0;k<60;k++){
            d.render(input);if(k<28)continue;
            for(int i=0;i<d.pcm.length;i+=4){
                long l=sample(d.pcm,i),r=sample(d.pcm,i+2);
                check(Math.max(Math.abs(l),Math.abs(r))<=30146,"peak");
                power+=l*l+r*r;side+=(l-r)*(l-r);hash=hash*31+l*7+r;
            }
        }
        return new long[]{power,side,hash};
    }
    public static void main(String[] args)throws Exception{
        output();
        String path="テスト & '日本語' $1.vsestudio";
        check(StudioFiles.decode("OK:"+Base64.getEncoder().encodeToString(path.getBytes(StandardCharsets.UTF_8))).getName().equals(path),"unicode");
        check(StudioFiles.decode("CANCEL")==null,"cancel");
        check(StudioFiles.filter("VSE","vsestudio","rtmstudio").contains("|*.vsestudio;*.rtmstudio|"),"extensions");
        Config config=Project.blank();Config.Profile p=config.profiles.get(config.defaultProfile);
        check(config.master==1&&p.pwmGain==2&&p.motorGain==2&&p.motorLift==.65,"standard levels");
        p.clip=new float[48000];Arrays.fill(p.clip,.5f);p.clipOn=true;p.clipName="old";
        check(render(p,false,80)[0]==0,"legacy clip muted");
        File f=File.createTempFile("roundtrip",".vsestudio"),pack=File.createTempFile("export",".zip");
        try{
            p.motorGain=p.pwmGain=3;p.motorLift=2;p.modal.roofM=8.4;p.modal.platform=.98;p.pwmEnabled=true;
            new Project(config).save(f);
            Config.Profile q=Project.load(f).config.profiles.get(config.defaultProfile);
            check(q.motorGain==3&&q.pwmGain==3&&q.motorLift==2&&q.modal.roofM==8.4&&q.modal.platform==.98&&q.clip[0]==.5f,"roundtrip");
            Pack.export(pack,q,"compat",false,false,t->{});
            try(ZipFile z=new ZipFile(pack)){
                check(z.getEntry("wav/recorded.wav")==null,"recording exported");
                Config.Profile out=Config.G.fromJson(new InputStreamReader(z.getInputStream(z.getEntry("config/rtmvvvf-profiles/JS_compat.json")),StandardCharsets.UTF_8),Config.Profile.class);
                check(out.pwmGain==2&&out.motorLift==1&&out.motorGain==2,"legacy range");
            }
        }finally{f.delete();pack.delete();}
        p=StudioModal.example();p.modal.exteriorFX=true;p.pwmEnabled=true;p.motorEnabled=false;
        for(double v:new double[]{5,15,25}){
            p.modal.detail=0;p.modal.platform=0;
            long[] in=render(p,true,v),outside=render(p,false,v);
            p.modal.detail=.65;
            long[] detail=render(p,false,v);
            check(outside[0]>0&&detail[2]!=outside[2],"force paths "+v);
            p.modal.platform=.62;
            check(detail[2]!=render(p,false,v)[2],"platform "+v);
            check(Arrays.equals(in,render(p,true,v)),"cabin unchanged "+v);
        }
        p.pwmEnabled=false;p.motorEnabled=p.useLoops=true;
        p.loops=new Loops(Loops.REF.length,"test");
        float[] wave=p.loops.pull[6]=new float[4800];
        for(int j=0;j<wave.length;j++)wave[j]=(float)(.02*Math.sin(j*.07));
        p.motorGain=1;p.motorLift=0;p.modal.platform=0;
        long[] low=render(p,false,70);p.motorGain=2;p.motorLift=1;
        long[] high=render(p,false,70);
        check(low[0]>0&&high[0]>15*low[0]&&high[1]==0,"loop gain");
        p.modal.platform=1;
        check(render(p,false,70)[1]>0,"loop stereo reflection");
        check(render(p,true,70)[1]==0,"interior isolation");
        System.out.println("Studio 0.10.2: levels, limits, recording exclusion, dialog protocol, exterior paths and cabin isolation OK");
    }
}
