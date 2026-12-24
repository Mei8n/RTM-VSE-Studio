package jp.rtmvvvf;
public class Render92 {
 public static void main(String[] args)throws Exception{
   Config.Profile[] pp=CommonRun.profiles();
   if(args.length>2)for(Config.Profile p:pp)p.modal.soft=Double.parseDouble(args[2]);
   for(int n:new int[]{0,5,3,2,1,6,4}){
     if(args.length>1&&args[1].equals("fast")&&n!=0&&n!=5&&n!=3&&n!=2)continue;
     for(boolean seat:new boolean[]{false,true}){
      if(args.length>1&&args[1].equals("fast")&&seat&&n!=5)continue;
      CommonRun.record(pp[n],args[0]+CommonRun.keys[n]+(seat?"i":"o"),seat,16,false);
     }
   }
 }
}
