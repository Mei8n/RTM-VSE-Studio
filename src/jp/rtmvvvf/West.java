package jp.rtmvvvf;
import static jp.rtmvvvf.Config.*;
final class West {
 static final String T="225-0 東洋・非同期強調",M="223-2000 三菱・拡散";
 static Profile copyOf(Profile p){return G.fromJson(G.toJson(p),Profile.class);}
 static final double FC=1053.8;
 static double km(Profile p,int n,double f){return Hitachi.km(p,n,f);}
 static Stage[] rows(Profile p,boolean up){
    int dir=up?5:-7;
    double at=km(p,dir,up?32.9:30.2),last=km(p,dir,up?78:86);
    Stage start=async(0,FC,FC,0,.052,up?.575:.40);
    start.gain=1.25;
    return new Stage[]{start,
      new Stage(at,9,up?.56:.64,up?.575:.40,.71),
      new Stage(km(p,dir,43),9,up?.91:.76,.71,.86),
      new Stage(km(p,dir,55),9,.54,.86,.969),
      new Stage(km(p,dir,66),9,.24,.969,.999),off(last)};
 }
 static Profile create(Profile base,int top,boolean soft){
    Profile p=copyOf(base);
    p.threeLevel=false;p.sync=true;p.hq=true;p.fullElectric=true;p.stopTone=false;p.hfiDepth=0;
    p.autoTop=top;p.accel=2.3;p.decel=2.6;p.coastSec=3;p.slipHz=1.6;
    p.power=rows(p,true);p.brake=rows(p,false);
    p.frameHz=606;p.frameQ=10.6;p.frameDb=soft?5:10.8;
    p.corner=430;p.saturation=.055;p.floorHz=595;p.floorDb=soft?1.5:3.2;
    p.peakHz=625;p.peakDb=soft?1:3;p.airHz=2100;p.airPresence=1.5;
    p.airCut=2350;p.airTop=4350;p.outsideLP=5100;
    p.cabinLP=2050;p.softness=.79;p.irMix=.22;p.reverb=.33;p.chorus=.05;p.stereo=.235;
    p.notchDb=0;p.ripple=.003;p.even=.065;p.pwmGain=1.35;p.motorGain=.78;
    p.slots=42;p.slotLevel=.82;p.lowGain=.72;p.highGain=.046;p.meshGain=.54;p.wnTone=.38;
    p.wnRoar=.89;p.wnBuzz=.26;p.wnHighCoast=.21;p.wnFastBass=1.14;
    p.editPeak().hz=628;p.editPeak().q=5;p.editPeak().db=soft?1:5.4;p.wnSeat=.43;p.wnBodyHz=330;p.resHz=410;p.wnCoast=.71;
    p.harmonic=6;p.electricOrder=true;p.extraGain=.37;p.addStart=16;p.addEnd=88;p.addFade=21;
    p.detune=.54;p.track=.04;p.texture=.77;
    p.asyncOut=3.4;p.asyncIn=6.3;p.sweepOrder=146;p.sweepEnd=2690;p.sweepOut=1.04;p.sweepIn=.78;p.thirdBand=.98;
    p.power[0].spread=19;p.brake[0].spread=22;p.power[0].intervalMs=p.brake[0].intervalMs=0;
    p.check();return p;
 }

 static Profile mits(Profile base,boolean sharp){
   Profile p=copyOf(base);p.autoTop=52;p.coastSec=2;p.decel=2.55;
   p.fanBand=.98;p.sweepOrder=130;p.sweepEnd=1550;p.lateIn=.92;p.lateOut=1.12;p.sweepIn=.81;p.sweepOut=1.16;
   p.ripple=.004;p.stereo=.31;p.reverb=.52;p.decay=.27;p.chorus=.065;
   p.frameHz=826;p.frameQ=3.9;p.frameDb=3.4;p.corner=355;
   p.pwmGain=1.42;p.notchDb=0;p.track=.085;p.irMix=.31;
   p.motorGain=.74;p.peakHz=3000;p.peakDb=2.5;
   int[] pull={24,31,42,56,75,90,108,103};
   double[] shape={220,220,299,448,675,894,997,1315,1315};
   int[] regen={32,37,48,65,76,90,104,110};
   for(Stage[] rows:new Stage[][]{p.power,p.brake}){
     for(int i=0;i<rows.length-1;i++){
       Stage r=rows[i];r.spread=(rows==p.power?pull:regen)[i]*(sharp?.67:1);
       if(rows==p.power){r.hzA=shape[i];r.hzB=shape[i+1];}
       r.intervalMs=0;
     }
   }
   p.check();return p;
 }
 static void physical(Profile p,boolean mits){
    FieldModel.Settings f=p.field;
    f.enabled=true;
    f.zr=mits?42:50;f.zs=mits?44:48;
    f.secondMode=mits?6:-1;
    f.center=mits?.18:.28;f.side=mits?Math.min(2,1.13*Math.max(1,p.lateOut)):.88;
    f.early=mits?.90:.88;f.limit=mits?1320:2460;
    f.box=mits?.19:.16;
    f.bands[0].gain=mits?.45:1;
    f.bands[1].gain=mits?1:.84;
    f.bands[1].hz=mits?716:672;f.bands[1].db=mits?4.6:4;
    f.bands[2].gain=mits?.85:.69;
    f.bands[2].hz=mits?860:2040;
 }
 static void add(Config c){
    c.profiles.put(M,mits(c.profiles.get(Mitsubishi.M2),false));
    c.profiles.put(T,create(c.profiles.get("MIX-WMT106A"),66,false));
    physical(c.profiles.get(M),true);physical(c.profiles.get(T),false);
 }
}
