package jp.rtmvvvf;
public class Preview93 {
    public static void main(String[] args)throws Exception{
        Config.Profile[] all=CommonRun.profiles();
        for(int i:new int[]{2,3,5,0,6,1,4,7}){
            Config.Profile p=all[i];
            if(args.length>1)p.modal.vehicle=false;
            for(boolean in:new boolean[]{false,true})CommonRun.record(p,args[0]+CommonRun.keys[i]+(in?"i":"o"),in,16,false);
        }
    }
}
