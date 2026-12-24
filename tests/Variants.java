package jp.rtmvvvf;
import static jp.rtmvvvf.Config.*;
public class Variants{
 public static void main(String[] args)throws Exception{
   Profile p=CommonRun.arc();
   for(int i=0;i<6;i++){
      Profile q=Pack.copy(p);
      if(i==0){q.modal.pair=0;q.radiation.reflection=0;q.modal.screen=0;}
      if(i==1){q.modal.pair=0;}
      if(i==3)q.radiation.structure=0;
      if(i==4)q.radiation.air=0;
      q.check();CommonRun.record(q,"path"+i,i>=3,14,false);
   }
   CommonRun.record(p,"arcBrake",true,80/p.decel+1,true);
 }
}
