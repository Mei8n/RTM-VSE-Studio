package jp.rtmvvvf;
import java.io.*;
import static jp.rtmvvvf.Dsp.*;
public class Listen {
    public static void main(String[] args)throws Exception{
        Config.Profile p=Config.defaults().profiles.get(args[1]);
        if(args.length>2){p.loops=Pack.read(new File(args[2]));p.useLoops=true;}
        Dsp d=new Dsp();d.bed=new Bed();
        try(OutputStream out=new BufferedOutputStream(new FileOutputStream(args[0]))){
            for(int i=0;i<1660;i++){
                double s=i*.01;
                double km=s<7.5?10*s:s<10?75:Math.max(0,75-12.5*(s-10));
                int n=s<8?5:s<10?0:-6;
                d.render(new Input[]{new Input(1,p,km,n,.77,0,true)});
                out.write(d.pcm);
            }
        }
    }
}
