package jp.rtmvvvf;
import static jp.rtmvvvf.Config.*;

// Fitted to a coil recording. Knots are (electrical Hz, estimated carrier Hz).
// Fits, oscillator bias and high modulation curve are synthesis choices.
final class Mitsubishi {
    static final String M2="223-2000 三菱 2次～", M1="223-2000 三菱 1次";
    static final double[][] P={{0,220},{2.5,220},{6,300},{10,470},{16,780},{21,1000},{24,1100},{38,1315},{57.6,1315}};
    static final double[][] B={{0,250},{2.5,270},{6,380},{12,615},{20,845},{25,1030},{30,1120},{45,1315},{62,1315}};
    static Stage[] rows(Profile p,int dir){
        double[][] knots=dir>0?P:B;
        int len=knots.length;
        double top=knots[len-1][0];
        java.util.ArrayList<Stage> list=new java.util.ArrayList<Stage>();
        for(int i=0;i<len-1;i++){
            double f=knots[i][0],next=knots[i+1][0];
            double km=i==0?0:Hitachi.km(p,dir,f);
            if(dir>0&&next<=p.slip())continue;
            if(list.size()==0){km=0;if(dir>0)f=Math.max(p.slip(),f);}
            double start=knots[i][1]+(knots[i+1][1]-knots[i][1])*(f-knots[i][0])/(next-knots[i][0]);
            Stage a=async(km,start,knots[i+1][1],0,Math.max(.035,f/top),next/top);
            list.add(a);
        }
        list.add(off(Hitachi.km(p,dir,top)));
        return list.toArray(new Stage[0]);
    }
    static void add(Config cfg,Profile source,boolean first){
        Profile p=G.fromJson(G.toJson(source),Profile.class);
        p.exteriorTone(false);
        p.dipolar=false;p.mitsuPower=1;p.mitsuBrake=first?2:1;
        p.sweepEnd=1550;p.lateOut=1.07;p.lateIn=.88;
        p.power=rows(p,5);p.brake=rows(p,-7);
        p.brakeLow=Hitachi.km(p,-7,first?8:2.5);
        p.frameHz=1180;p.frameDb=4.1;p.corner=520;p.pwmGain=1.6;
        p.autoTop=100;p.accel=2.3;p.decel=2.3;p.coastSec=3;
        cfg.profiles.put(first?M1:M2,p);
    }
    // A different zero dwell from the 4fc family. The outer switching
    // boundaries are closer together, so 2fc dominates at low speed.
    static double bias(int type,double m){
        if(type==2)return 0;
        if(type==1)return .43*(1-Motor.smooth((m-.21)/.16));
        return .25*(1-Motor.smooth((m-.35)/.27));
    }
    static String phase(int type,double m){
        if(type==0)return Hitachi.asyncName(m);
        return type==2||m>=.37?"ユニポーラ":m<=.21?"ダイポーラ":"移行中";
    }
}
