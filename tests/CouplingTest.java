package jp.rtmvvvf;
import java.util.*;
public class CouplingTest {
    public static void main(String[] args)throws Exception{
        Config.Profile p=Config.defaults().profiles.get(Config.JR223);
        Set<Double> levels=new HashSet<Double>();
        for(Motor.Coupling type:Motor.Coupling.values()){
            p.coupling=type;
            Config.Profile q=Config.G.fromJson(Config.G.toJson(p),Config.Profile.class);
            if(q.coupling!=type||q.ratio!=98./15)throw new AssertionError();
            double e=TDTest.sample(q,"Coupling",type.ordinal(),args.length>0);
            if(!(e>0)||!levels.add(e))throw new AssertionError("signal "+type);
        }
        System.out.println("Eight distinct drive states and JSON OK");
    }
}
