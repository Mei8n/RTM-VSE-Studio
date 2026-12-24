package jp.rtmvvvf;
import static jp.rtmvvvf.Config.*;
import java.io.*;
public class ComparePWM{
 public static void main(String[] args)throws Exception{
    Profile[] p=CommonRun.profiles();
    int[] ids={2,5,1};int[] source={9,15,15};int[] target={15,21,21};
    for(int k=0;k<3;k++){
      Profile a=p[ids[k]],b=Pack.copy(a);
      for(Stage t:b.power)if(t.mode==source[k])t.mode=target[k];b.check();
      CommonRun.record(b,"alt"+CommonRun.keys[ids[k]],true,15,false);
    }
    Profile b=Pack.copy(p[0]);b.poles=6;b.field.zr=44;b.field.zs=48;b.gears(16,93,820);b.check();
    CommonRun.record(b,"six",false,80/b.accel+1,false);
    Profile frame=Pack.copy(p[0]);frame.modal.diameter=515;frame.check();
    CommonRun.record(frame,"larger",false,80/frame.accel+1,false);
 }
}
