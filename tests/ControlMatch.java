package jp.rtmvvvf;
import java.util.Arrays;
import static jp.rtmvvvf.Dsp.*;
public class ControlMatch {
 public static void main(String[] args){
   int count=0;
   for(Config.Profile p: CommonRun.profiles()){
    Config.Profile a=Pack.copy(p),b=Pack.copy(p);a.modal.vehicle=false;b.modal.vehicle=true;
    Dsp d=new Dsp(),e=new Dsp();d.trace=new Trace();e.trace=new Trace();
    int changed=0;
    for(int i=0;i<600;i++){
      double v=(300-Math.abs(300-i))*(80./300);
      int n=i<295?5:i<305?0:-7;
      d.render(new Input[]{new Input(1,a,v,n,.65,0,true)});
      e.render(new Input[]{new Input(1,b,v,n,.65,0,true)});
      if(!Arrays.equals(d.pcm,e.pcm))changed++;
      if(d.trace.mode!=e.trace.mode||d.trace.fc!=e.trace.fc||d.trace.hz!=e.trace.hz)throw new AssertionError("control");
      for(int j=0;j<N;j++){
        int h=(d.trace.end-j-1)&Trace.MASK;
        if(d.trace.phase[h]!=e.trace.phase[h]||d.trace.line[h]!=e.trace.line[h])throw new AssertionError("duty");
        if(!Float.isFinite(e.trace.pwm[h]))throw new AssertionError("non-finite");
        count++;
      }
    }
    if(changed==0)throw new AssertionError("bypass");
   }
   System.out.println("vehicle off and on: matching carrier, frequency and mode with identical displayed phase/line samples, modified audio, finite outputs: "+count+" frames");
 }
}
