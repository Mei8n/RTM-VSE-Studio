package jp.rtmvvvf;
import java.util.Arrays;
import java.io.File;
import static jp.rtmvvvf.Dsp.*;
import static jp.rtmvvvf.CommonTest.*;
import static jp.rtmvvvf.Config.*;
public class VehicleTest {
    static byte[] render(Profile p,boolean cabin,int blocks,double end){
        Dsp d=new Dsp();byte[] bytes=new byte[blocks*N*4];
        for(int i=0;i<blocks;i++){
            d.render(new Input[]{new Input(1,p,i*end/blocks,5,.65,0,cabin)});
            System.arraycopy(d.pcm,0,bytes,i*4*N,N*4);
        }
        return bytes;
    }
    public static void main(String[] args)throws Exception{
        Profile[] all=CommonRun.profiles();String shared=G.toJson(all[0].modal);
        int count=0;
        for(int k=0;k<all.length;k++){
            Profile p=all[k];check(p.modal.vehicle&&shared.equals(G.toJson(p.modal))&&G.toJson(all[0].radiation).equals(G.toJson(p.radiation)),"shared");
            Profile q=Pack.copy(p);
            q.radiation.structure=q.radiation.air=0;
            q.modal.isolation=.51;q.modal.link=.1;q.modal.decay=.6;q.modal.lining=1.24;q.modal.seat=.84;
            int blocks=1600;
            byte[] x=render(p,false,blocks,p.accel*16);
            check(energy(x)>0 && Arrays.equals(x,render(q,false,blocks,p.accel*16)),"outside coupling");
            check(energy(render(q,true,180,40))==0,"cabin mute");
            count+=blocks*N;
            System.out.println(CommonRun.keys[k]+" outside unchanged by saloon paths; saloon mute OK");
        }
        System.out.println(count+" frames identical, all examples use same acoustics");
        for(int k=0;k<10;k++){
            Profile p=all[2],q=Pack.copy(p);
            Modal.Settings v=q.modal;
            switch(k){
                case 0:v.pair=0;break;case 1:v.variance=.032;break;case 2:v.spacing=2.85;break;
                case 3:v.height=.36;break;case 4:v.ground=0;break;case 5:v.screen=.91;break;
                case 6:v.link=0;break;case 7:v.lining=.08;break;case 8:v.seat=.98;break;case 9:v.decay=.65;
            }
            q.check();
            check(!Arrays.equals(render(p,k>=6,125,36),render(q,k>=6,125,36)),"dormant "+k);
        }
        Profile q=Pack.copy(all[0]); q.modal.pair=0;
        byte[] single=render(q,false,200,45);
        q.modal.variance=.04;q.modal.spacing=2.92;
        check(Arrays.equals(single,render(q,false,200,45)),"second motor leakage");
        q.modal.variance=.041;
        try{q.check();throw new AssertionError("validation");}catch(IllegalArgumentException ok){}
        VehicleSound z=new VehicleSound(1);z.configure(all[0].modal,all[0].radiation,1);
        double early=0,late=0;
        for(int i=0;i<48000;i++){
            double y=z.run(i==0?1:0,0,0,0,1,1,1,1,1,0);
            if(i>=1200&&i<4800)early+=y*y;
            if(i>=45600)late+=y*y;
        }
        check(early>1e-10&&late<early*1e-8,"room decay");
        System.out.println("10 parameter sweeps, disabled motor isolation, validation and impulse decay OK");
        if(args.length>0){
            for(int i=0;i<7;i++){
                Project old=Project.load(new File(args[0],"u_"+CommonRun.keys[i].toLowerCase(java.util.Locale.ROOT)+".rtmstudio"));
                Profile p=old.config.profiles.get(old.config.defaultProfile);
                check(p.modal.enabled&&!p.modal.vehicle,"legacy");
                for(boolean cabin:new boolean[]{false,true})
                    CommonRun.record(p,"legacy"+CommonRun.keys[i]+(cabin?"i":"o"),cabin,16,false);
            }
        }
    }
}
