package jp.rtmvvvf;
import java.io.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import com.google.gson.*;

final class Config {
    static final Gson G=new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    boolean previewRidden=true;
    String defaultProfile="sweep";
    double master=.65,range=64;
    int maxVoices=8;
    Map<String,String> models=new LinkedHashMap<String,String>();
    Map<String,Profile> profiles=new LinkedHashMap<String,Profile>();
    static final int WIDE=-3,H3=-4,H1=-5,H3T=-6;
    static final String EXPRESS="223-2000 日立 130";
    static final String JR223="223-2000 日立 H3";
    static boolean h3(int m){return m==H3||m==H3T;}
    static boolean one(int m){return m==1||m==H1;}
    static final class Stage {
        double from,gain=1,hzA=400,hzB=400,spread,intervalMs=6,mA=.1,mB=.8;
        double bend=0;
        // Defaults keep pre-0.10 projects fixed at their authored endpoints.
        boolean autoA,autoB;
        double spreadEnd=-1, vibratoShare=0, rateA=8,rateB=8;
        int wave=0;
        double widthB(){return spreadEnd<0?spread:spreadEnd;}
        double width(double t){return spread+(widthB()-spread)*t;}
        double rate(double t){return rateA+(rateB-rateA)*t;}
        void automatic(){autoA=autoB=true;}
        int mode;
        Stage(){}
        Stage(double v,int pulse,double volume,double a,double b){from=v;mode=pulse;gain=volume;mA=a;mB=b;}
        String name(){return mode==0?"ASYNC":mode==WIDE?"W3":mode==H3?"H3":mode==H3T?"H3T":mode==H1?"H1":mode+"P";}
        void check(){
            checkRange(bend,-1,1);checkRange(from,0,400);checkRange(gain,0,2);
            if(mode!=WIDE&&!h3(mode)&&mode!=H1)checkRange(mode,0,999);
            checkRange(hzA,30,12000);checkRange(hzB,30,12000);
            checkRange(spread,0,5000);checkRange(intervalMs,0,500);
            if(spreadEnd!=-1)checkRange(spreadEnd,0,5000);
            checkRange(wave,0,1);checkRange(vibratoShare,0,1);checkRange(rateA,.01,1000);checkRange(rateB,.01,1000);
            if(mode==0 && (spread>=hzA||widthB()>=hzB))throw new IllegalArgumentException("拡散幅はキャリア周波数より小さくしてください");
            checkRange(mA,0,1);checkRange(mB,0,1);
        }
    }
    static Stage async(double v,double a,double b,double spread,double m,double end){
        Stage s=new Stage(v,0,1,m,end);s.hzA=a;s.hzB=b;s.spread=spread;return s;
    }
    static Stage off(double v){return new Stage(v,1,0,1,1);}
    static Stage[] copy(Stage[] a){return G.fromJson(G.toJson(a),Stage[].class);}
    // A single extra peak in the motor bus. Missing entries preserve old profiles.
    static final class Resonance {
        double hz=420, q=4, db=0;
        boolean enabled=true;
        void check(){checkRange(hz,40,8000);checkRange(q,.3,24);checkRange(db,-12,12);}
    }
    static final class Profile {
        Modal.Settings modal=new Modal.Settings();
        Orders.Settings orders=new Orders.Settings();
        Radiation.Settings radiation=new Radiation.Settings();
        FieldModel.Settings field=new FieldModel.Settings();
        Map<String,Resonance> drivePeaks=new LinkedHashMap<String,Resonance>();
        Resonance peak(){return drivePeaks.get(coupling.name());}
        Resonance editPeak(){
            Resonance r=peak();
            if(r==null){
                r=new Resonance();
                switch(coupling){
                    case WN:r.hz=wnBodyHz;break;
                    case TD:r.hz=tdBodyHz;break;
                    case HOLLOW:r.hz=discHz;break;
                    case RIGHT:r.hz=angleHz;break;
                    case HUNG:r.hz=hungHz;break;
                    case DDM:r.hz=465;break;
                    case CROSS:r.hz=crossHz;break;
                    default:r.hz=resHz;
                }
                drivePeaks.put(coupling.name(),r);
            }
            return r;
        }
        double wheelM=.86,ratio=6.53,slipHz=3,brakeLow=4,fadeKmh=3;
        int poles=4;
        Motor.Kind motor=Motor.Kind.OFF;
        boolean pwmEnabled=true, motorEnabled=true, electricOrder=true, threeLevel=false;
        Motor.Coupling coupling=Motor.Coupling.OFF;
        // Geared values are retained while direct drive is selected.
        int directPoles=16;
        double angleHz=235,hungHz=510,impact=1,boxGain=1,bevelEdge=.26,ddFlux=1;
        boolean quietTD=false;
        boolean direct(){return coupling==Motor.Coupling.DDM;}
        String motorName(){return direct()?"DDM":motor.name();}
        double reduction(){return direct()?1:ratio;}
        double slip(){return direct()||field.enabled&&!field.im(this)?0:slipHz;}
        int activePoles(){return direct()?directPoles:poles;}
        double couplingGain=1,discHz=390,crossHz=121;
        double tdHum=1,tdAir=.82,tdRatio=4,tdBodyHz=176,tdCoast=.69,tdSeat=1;
        double wnHighCoast=.27,wnFastBass=1.22,wnSeat=.6;
        double wnTone=1,wnRoar=1,wnBuzz=.6,wnCoast=.54,wnBodyHz=310,wnOrder=3,wnSide=1;
        int mitsuPower,mitsuBrake;
        int dipType(int n){return n<0?mitsuBrake:mitsuPower;}
        boolean dipEnabled(int n){return threeLevel&&(dipolar||dipType(n)!=0);}
        String phaseName(double v,int n){return Mitsubishi.phase(dipType(n),interpolate(v,n,true));}
        boolean dipolar=false;double h3Degrees=9,h3Millis=.5;
        boolean detail=true,hq=false;
        double slots=44,blades=9,slotLevel=.62,fanTone=.3,texture=.68,ripple=.010,lagMs=125;
        // Inert legacy project fields. Keep original attachments on save.
        double jointVol=.46,cpVol=.34,jointM=25;
        transient float[] joint,cp;
        transient String jointName="",cpName="";
        transient boolean cpTest;
        void standardLevels(){pwmGain=motorGain=2;motorLift=.65;}
        double pwmGain=1,motorGain=.80,motorLift=.28,autoTop=110,coastSec=2;
        double lowOrder=4,lowGain=.9,highOrder=46,highGain=.5,detune=.6,meshGain=.8,airGain=.8,resHz=420,rise=32;
        double harmonic=6,extraGain=.1;
        boolean motorOn(){return motorEnabled&&(motor!=Motor.Kind.OFF||baked())&&motorGain>0;}
        boolean driveRun(){return motor!=Motor.Kind.OFF||baked();}
        double shaft(double speed){return speed*reduction()/(3.6*Math.PI*wheelM);}
        void gears(int pinion,int bull,double mm){
            checkRange(pinion,5,80);checkRange(mm,400,1600);
            double r=(double)bull/pinion;checkRange(r,1,12);
            ratio=r;teeth=pinion;wheelM=mm*.001;
        }
        double meshHz(double kmh){return direct()?0:shaft(kmh)*teeth;}
        double meshSpeed(double hz){if(direct())throw new IllegalStateException("DDM");return hz/meshHz(1);}
        boolean hasLoop(){return clip!=null;}
        transient float[] clip;
        transient Loops loops;
        transient boolean useLoops;
        boolean baked(){return useLoops&&loops!=null;}

        transient Response.Kernel custom;
        transient String clipName="",irName="";
        String reference="";
        double irMix=0,preMs=1.2,even=0,notchHz=2800,notchDb=0,notchQ=6;
        double addStart=0,addEnd=85,addFade=18;
        double harmonicGain(double v){
            return Motor.smooth((v-addStart)/Math.min(4,addFade))*Motor.smooth((addEnd-v)/addFade);
        }
        double clipKmh=85,clipGain=.65;
        boolean clipOn=true;
        boolean sync=false,fullElectric=false;
        // Exterior PWM only. Field defaults retain the 0.7.x curve for old JSON.
        double airCut=1840,airTop=3650,airPresence=0,airHz=3000;
        void exteriorTone(boolean bright){
            airCut=bright?2160:1840;airTop=bright?4150:3650;
            airPresence=bright?1.75:0;airHz=3000;
        }
        double outsideLP=4900,cabinLP=1250,floorHz=430,floorDb=4,peakHz=780,peakDb=1.2;
        double reverb=.38,chorus=.04,softness=.92;
        double mix=1,corner=185,frameHz=865,frameDb=5.2,frameQ=4.7,saturation=.16;
        double stereo=.26,decay=.19,gear=0,track=0;
        int teeth=15;
        double hfiHz=650,hfiDepth=0,hfiPower=5,hfiBrake=4;
        double injection(double v,int n){
            double end=n>0?hfiPower:hfiBrake;
            if(n==0||end==0||pulses(v,n)!=0||level(v,n)==0)return 0;
            return hfiDepth*Dsp.clamp((end-v)/Math.min(1.5,end),0,1);
        }
        // Use these defaults also for pre-0.8.1 profiles without a shaft-order layer.
        double lateIn=0,lateOut=0;
        double asyncIn=0,asyncOut=0,sweepIn=.66,sweepOut=.92,sweepOrder=144,sweepEnd=4200,fanBand=0,thirdBand=0;
        double cabinDb=-5,exteriorDb=0;
        boolean stopTone=false;
        double stopKmh=4.5,stopHz=200,stopRamp=.25,stopGain=.95;
        // Low-speed asynchronous PWM override. Disabled by default for old profiles.
        double stopWeight(double v,int n){
            if(!stopTone||!fullElectric||n>=0||v>=stopKmh||pulses(v,n)!=0)return 0;
            return stopRamp==0?1:Dsp.clamp((stopKmh-v)/Math.min(stopRamp,stopKmh),0,1);
        }
        double accel=2.7,decel=3.5;
        // Optional Studio standstill with positive torque. Zero keeps older projects unchanged.
        double startHoldSec=0,startTone=0;
        double standstill(){return pwmEnabled && power!=null && power.length>0 && power[0].mode==0?startHoldSec:0;}
        boolean includeOne=false;
        Stage[] power,brake;
        Stage[] rows(int n){return n<0?brake:power;}
        int index(double v,int n){
            Stage[] a=rows(n);int l=0,h=a.length;
            while(l+1<h){int j=(l+h)>>>1;if(v<a[j].from)h=j;else l=j;}
            return l;
        }
        Stage at(double v,int n){return rows(n)[index(v,n)];}
        double end(int n){
            Stage[] a=rows(n);
            if(!sync)for(Stage s:a)if(s.mode!=0)return s.from;
            return a[a.length-1].from;
        }
        int pulses(double v,int n){
            if(!sync&&v>=end(n))return -1;
            return at(v,n).mode;
        }
        int pulses(double v){return pulses(v,5);}
        double interpolate(double v,int n,boolean modulation){
            int i=index(v,n);Stage[] a=rows(n);Stage s=a[i];
            double r=i+1<a.length?Dsp.clamp((v-s.from)/(a[i+1].from-s.from),0,1):0;
            if(!modulation&&s.mode==0)r+=s.bend*r*(1-r);
            if(modulation&&s.autoA&&s.autoB&&i+1<a.length){
                double base=baseSpeed(n);
                if(s.from<base&&base<a[i+1].from)r=Dsp.clamp((v-s.from)/(base-s.from),0,1);
            }
            return modulation?s.mA+(s.mB-s.mA)*r:s.hzA+(s.hzB-s.hzA)*r;
        }
        double freq(double kmh,int n){
            double rotor=shaft(kmh)*activePoles()*.5;
            double slip=slip()*Math.min(1,.4+Math.abs(n)*.12);
            if(n<0 && fullElectric)return rotor-Math.min(slip,rotor*.55);
            return Math.max(0,rotor+Math.signum(n)*slip);
        }
        double carrier(double v,int n){
            double fc=interpolate(v,n,false);
            return fc+(stopHz-fc)*stopWeight(v,n);
        }
        double progress(double v,int n){
            int i=index(v,n);Stage[] a=rows(n);
            if(i+1>=a.length)return 0;
            double t=Dsp.clamp((v-a[i].from)/(a[i+1].from-a[i].from),0,1);
            return t+a[i].bend*t*(1-t);
        }
        double spread(double v,int n){return at(v,n).width(progress(v,n))*(1-stopWeight(v,n));}

        // V/f estimate at full notch. Store the results in mA/mB for the existing MOD.
        double basePower,baseBrake,boostPower=.065,boostBrake=.02;
        boolean advancedSpread(){
            for(Stage[] list:new Stage[][]{power,brake})for(Stage s:list)
                if(s.mode==0&&(s.widthB()!=s.spread||s.spread>0&&s.vibratoShare>0))return true;
            return false;
        }
        double baseSpeed(int dir){
            double set=dir>0?basePower:baseBrake;
            if(set>0)return set;
            Stage[] stages=rows(dir);
            return stages[stages.length-1].from;
        }
        double voltage(double v,int dir){
            int n=dir>0?5:-7;
            double base=baseSpeed(dir),boost=dir>0?boostPower:boostBrake;
            if(v>=base)return 1;
            double f=freq(v,n),ref=Math.max(.01,freq(base,n));
            double r=Math.min(1,f/ref);
            return Math.min(1, r+boost*(1-r)*(1-r));
        }
        void recalc(){
            for(int n:new int[]{5,-7}){
                Stage[] a=rows(n);
                for(int i=0;i<a.length;i++){
                    Stage s=a[i]; boolean last=i+1==a.length;
                    if(s.autoA)s.mA=voltage(s.from,n);
                    if(s.autoB)s.mB=last?s.mA:voltage(a[i+1].from,n);
                }
            }
        }
        double carrierDisplay(double v,int n){
            int m=pulses(v,n);return m==0?carrier(v,n):m<2?0:m*freq(v,n);
        }
        String modeLabel(double v,int n){
            int m=pulses(v,n);
            if(n==0)return motorOn()?"N / ROLL":"N / OFF";
            if(m==H1)return "H1 / 1P";
            if(m==1&&modal.enabled)return "1P / PWM";
            if(m==1&&Orders.available(this))return "1P / 次数";
            if(m==1)return motorOn()?"1P / MOTOR":"1P OFF";
            if(m==-1)return motorOn()?"MOTOR":"OGG";
            if(level(v,n)<=0)return "MUTE";
            if(m==0&&dipEnabled(n))return phaseName(v,n);
            return at(v,n).name();
        }
        double level(double v,int n){
            if(modal.enabled&&sync&&n!=0){
                Stage step=at(v,n);
                double b=n>=0?1:fullElectric?Dsp.clamp(v/.35,0,1):Dsp.clamp((v-brakeLow)/2,0,1);
                double g=one(step.mode)&&step.gain==0?1:step.gain;
                return (1+(stopGain-1)*stopWeight(v,n))*g*b*Math.min(1,.64+.08*Math.abs(n));
            }
            if(n==0||v>=end(n))return 0;
            int i=index(v,n);Stage[] a=rows(n);Stage s=a[i];
            if(one(s.mode))return 0;
            double off=i+1<a.length&&a[i+1].mode==H1?a[i+1].from:end(n);
            double taper=Dsp.clamp((off-v)/(sync?.75:fadeKmh),0,1);
            double b=n>=0?1:fullElectric?Dsp.clamp(v/.35,0,1):Dsp.clamp((v-brakeLow)/2,0,1);
            return (1+(stopGain-1)*stopWeight(v,n))*s.gain*taper*b*Math.min(1,.64+.08*Math.abs(n));
        }
        static void validate(Stage[] a){
            if(a==null||a.length<2||a[0].from!=0||a[a.length-1].mode!=1)
                throw new IllegalArgumentException("先頭は0 km/h、最後は1Pです");
            for(int i=0;i<a.length;i++){
                a[i].check();
                if(i>0&&a[i].from<=a[i-1].from)throw new IllegalArgumentException("開始速度は重複せず昇順で入力してください");
                if(i+1<a.length&&a[i].mode==1)throw new IllegalArgumentException("1Pは最後に置いてください");
            }
        }
        void check(){
            if(modal==null)throw new IllegalArgumentException("modal");modal.check();
            if(orders==null)throw new IllegalArgumentException("orders");orders.check();
            if(radiation==null)throw new IllegalArgumentException("radiation");radiation.check();
            if(field==null)throw new IllegalArgumentException("field");field.check();
            checkRange(angleHz,90,800);checkRange(hungHz,130,1400);checkRange(impact,0,2);checkRange(boxGain,0,2);
            checkRange(bevelEdge,0,1);checkRange(ddFlux,0,2);checkRange(directPoles,2,40);
            if(directPoles%2!=0)throw new IllegalArgumentException("DDM 極数");
            checkRange(couplingGain,0,2);checkRange(discHz,120,1000);checkRange(crossHz,65,400);
            if(drivePeaks==null)throw new IllegalArgumentException("drivePeaks");
            for(Map.Entry<String,Resonance> entry:drivePeaks.entrySet()){
                Motor.Coupling.valueOf(entry.getKey());
                if(entry.getValue()==null)throw new IllegalArgumentException("drivePeaks");
                entry.getValue().check();
            }
            if(coupling==null)throw new IllegalArgumentException("coupling");
            if(motor==null)throw new IllegalArgumentException("motor");
            checkRange(tdHum,0,2);checkRange(tdAir,0,2);checkRange(tdRatio,1,12);
            checkRange(tdBodyHz,70,400);checkRange(tdCoast,0,1);checkRange(tdSeat,0,2);
            checkRange(wnHighCoast,0,1);checkRange(wnFastBass,0,2);checkRange(wnSeat,0,1);
            checkRange(wnTone,0,2);checkRange(wnRoar,0,2);checkRange(wnBuzz,0,2);checkRange(wnCoast,0,1);
            checkRange(wnBodyHz,120,800);checkRange(wnOrder,1,5);checkRange(wnSide,-2,2);
            checkRange(mitsuPower,0,2);checkRange(mitsuBrake,0,2);
            checkRange(h3Degrees,1,15);checkRange(h3Millis,.05,1.5);
            checkRange(slots,10,100);checkRange(blades,2,36);
            checkRange(slotLevel,0,2);checkRange(texture,0,2);checkRange(fanTone,0,2);checkRange(ripple,0,.04);checkRange(lagMs,0,500);
            checkRange(jointVol,0,1);checkRange(cpVol,0,1);checkRange(jointM,10,100);
            checkRange(addStart,0,400);checkRange(addEnd,0,400);checkRange(addFade,.1,100);
            checkRange(irMix,0,1);checkRange(preMs,0,75);checkRange(even,0,1);
            checkRange(notchHz,50,16000);checkRange(notchDb,-36,0);checkRange(notchQ,.2,30);
            checkRange(pwmGain,0,3);checkRange(motorGain,0,3);checkRange(motorLift,0,2);
            checkRange(lowOrder,1,50);checkRange(highOrder,1,80);checkRange(harmonic,1,100);
            checkRange(lowGain,0,2.5);checkRange(highGain,0,3);checkRange(extraGain,0,2);
            checkRange(detune,0,2);checkRange(meshGain,0,2);checkRange(airGain,0,2);
            checkRange(rise,0,200);checkRange(resHz,100,6000);checkRange(autoTop,1,400);
            checkRange(coastSec,0,60);checkRange(clipKmh,1,400);checkRange(clipGain,0,2);
            validate(power);validate(brake);
            checkRange(basePower,0,400);checkRange(baseBrake,0,400);checkRange(boostPower,0,1);checkRange(boostBrake,0,1);
            checkRange(fadeKmh,.01,100);checkRange(brakeLow,0,200);
            checkRange(wheelM,.4,1.6);checkRange(ratio,1,12);checkRange(poles,2,10);
            if(poles%2!=0)throw new IllegalArgumentException("極数は偶数で指定してください");
            checkRange(startHoldSec,0,5);checkRange(startTone,0,2);checkRange(slipHz,0,15);checkRange(accel,.3,12);checkRange(decel,.3,12);
            checkRange(airCut,500,12000);checkRange(airTop,800,18000);
            checkRange(airPresence,-9,9);checkRange(airHz,500,9000);
            checkRange(outsideLP,500,18000);checkRange(cabinLP,250,10000);checkRange(floorHz,120,2200);
            checkRange(peakHz,150,6000);checkRange(floorDb,-12,12);checkRange(peakDb,-12,12);
            checkRange(asyncIn,-18,15);checkRange(asyncOut,-18,15);
            checkRange(sweepIn,0,2);checkRange(sweepOut,0,2);checkRange(sweepOrder,1,1600);checkRange(sweepEnd,800,12000);
            checkRange(lateIn,0,2);checkRange(lateOut,0,2);
            checkRange(fanBand,0,1);checkRange(thirdBand,0,2);
            checkRange(cabinDb,-24,6);checkRange(exteriorDb,-24,6);
            checkRange(stopKmh,0,30);checkRange(stopHz,80,1200);checkRange(stopRamp,0,15);checkRange(stopGain,0,2);
            checkRange(hfiHz,50,5000);checkRange(hfiDepth,0,.4);checkRange(hfiPower,0,100);checkRange(hfiBrake,0,100);
            checkRange(mix,0,1);checkRange(corner,30,1600);checkRange(frameHz,180,4000);
            checkRange(frameDb,-12,12);checkRange(frameQ,.5,15);checkRange(saturation,0,1);
            checkRange(stereo,0,1);checkRange(decay,.08,.6);checkRange(gear,0,1);checkRange(track,0,1);checkRange(teeth,5,80);
            checkRange(reverb,0,1);checkRange(chorus,0,1);checkRange(softness,0,1);
        }
    }
    static double val(JsonObject data,String k,double d){return data.has(k)?data.get(k).getAsDouble():d;}
    static Profile classic(Profile p,JsonObject legacy){
        double a=val(legacy,"startHz",250),b=val(legacy,"endHz",400),spread=val(legacy,"spreadHz",0);
        double cut=val(legacy,"cutKmh",27),v=cut;
        List<Stage> stages=new ArrayList<Stage>();
        stages.add(async(0,a,b,spread,.095,.6));
        stages.add(async(cut*.75,b,b,spread,.6,.755));
        double total=val(legacy,"width9",9)+val(legacy,"width5",12)+val(legacy,"width3",14);
        for(int n:new int[]{9,5,3}){
            double w=val(legacy,"width"+n,n==9?9:n==5?12:14);
            if(w<=0)continue;
            stages.add(new Stage(v,n,val(legacy,"gain"+n,n==9?.76:n==5?.67:.55),
                .755+.226*(v-cut)/total,.755+.226*(v+w-cut)/total));
            v+=w;
        }
        stages.add(off(v));p.power=stages.toArray(new Stage[0]);p.brake=copy(p.power);
        for(Stage s:p.brake)if(s.mode==0){s.hzA*=val(legacy,"brakeCarrier",1);s.hzB*=val(legacy,"brakeCarrier",1);s.spread=Math.min(s.spread,Math.min(s.hzA,s.hzB)-1);}
        return p;
    }
    static Config defaults(){
        Config c=new Config();c.defaultProfile="GTO-45";
        Profile h=new Profile();h.sync=true;h.brakeLow=3;
        h.power=new Stage[]{
            async(0,210,282,0,.09,.16),new Stage(2.6,45,1.06,.16,.22),
            new Stage(5.4,27,1.0,.22,.33),new Stage(10.2,15,.93,.33,.45),
            new Stage(17.6,9,.82,.45,.63),new Stage(28.0,5,.69,.63,.77),
            new Stage(39,3,.65,.77,.91),new Stage(49,WIDE,.6,.79,1),off(61)};
        h.brake=copy(h.power);
        double[] speeds={0,4.5,8.1,13.3,21,31,42,51,62};
        for(int i=0;i<speeds.length;i++)h.brake[i].from=speeds[i];
        c.profiles.put("GTO-45",h);
        Profile d=new Profile();d.sync=true;d.fullElectric=true;d.softness=.88;d.cabinLP=2850;d.corner=480;d.frameHz=1110;d.frameDb=6;
        d.power=new Stage[]{async(0,1050,1050,16,.10,.20),async(5,1050,535,12,.2,.45),
            async(16,535,535,7,.45,.62),async(24,535,1500,14,.62,.8),
            new Stage(28,WIDE,.65,.70,1),off(58)};
        d.power[0].gain=1.8;d.power[1].gain=1.4;
        d.brake=new Stage[]{async(0,570,570,12,.10,.42),async(14,570,1050,16,.42,.64),
            async(25,1050,1500,20,.64,.79),new Stage(31,WIDE,.65,.72,1),off(59)};
        c.profiles.put("DROP",d);
        Profile ig=G.fromJson(G.toJson(d),Profile.class);
        ig.stopTone=true;ig.fullElectric=true;ig.frameHz=880;ig.corner=300;ig.cabinLP=1650;
        ig.brake=new Stage[]{async(0,1050,1050,0,.13,.235),async(6,1050,700,0,.235,.48),
            async(17,700,700,0,.48,.7),async(25,700,1500,0,.7,.82),
            new Stage(31,WIDE,.65,.72,1),off(59)};
        ig.power[1].hzB=700;ig.power[2].hzA=ig.power[2].hzB=ig.power[3].hzA=700;
        c.profiles.put("IGBT-STOP",ig);
        Profile pm=new Profile();pm.sync=true;pm.fullElectric=true;pm.slipHz=0;
        pm.hfiDepth=.066;pm.hfiHz=650;pm.hfiPower=6;pm.hfiBrake=4;
        pm.frameHz=1120;pm.corner=470;pm.softness=.79;pm.cabinLP=3100;
        pm.power=new Stage[]{async(0,1530,1480,95,.10,.34),async(10,1480,1040,75,.34,.67),
            new Stage(30,15,.86,.67,.77),new Stage(40,9,.82,.77,.9),new Stage(51,WIDE,.6,.84,1),off(65)};
        pm.power[0].gain=1.45;pm.power[1].gain=1.45;pm.brake=copy(pm.power);
        pm.field.imWhenOff=false;c.profiles.put("PMSM-HFI",pm);
        for(String k:new String[]{"sweep","fixed","random"}){
            JsonObject j=new JsonObject();
            if(!k.equals("sweep")){
                j.addProperty("startHz",k.equals("fixed")?360:800);j.addProperty("endHz",k.equals("fixed")?360:800);
                j.addProperty("spreadHz",k.equals("fixed")?0:55);
            }
            Profile p=classic(new Profile(),j);p.sync=true;if(k.equals("random"))for(Stage[] rows:new Stage[][]{p.power,p.brake})for(Stage s:rows)s.intervalMs=0;
            c.profiles.put(k,p);
        }
        for(Motor.Kind kind:Motor.Kind.values()){
            if(kind==Motor.Kind.OFF)continue;
            Profile base=kind==Motor.Kind.MT68?h:kind==Motor.Kind.PMSM?pm:kind==Motor.Kind.WMT102B?d:ig;
            Profile q=G.fromJson(G.toJson(base),Profile.class);kind.apply(q,true);
            q.pwmEnabled=!kind.dc();q.autoTop=kind==Motor.Kind.WMT102B?130:110;
            q.cabinLP=kind==Motor.Kind.WMT102B?2500:1700;
            q.hq=true;
            q.slots=kind==Motor.Kind.WMT102B?42:kind==Motor.Kind.MT79?52:44;
            q.slotLevel=kind==Motor.Kind.WMT102B?.96:kind==Motor.Kind.MT75?.31:.54;
            q.pwmGain=1.1;q.irMix=.28;q.even=.18;q.notchDb=-2.4;
            c.profiles.put("MIX-"+kind.name(),q);
        }
        Profile jr=G.fromJson(G.toJson(c.profiles.get("MIX-WMT102B")),Profile.class);
        jr.threeLevel=jr.dipolar=jr.sync=jr.hq=true;
        jr.pwmGain=1.55;jr.ripple=0;jr.fullElectric=false;jr.brakeLow=4.9;jr.autoTop=66;
        jr.accel=2.3;jr.decel=2.1;jr.coastSec=2.5;jr.frameHz=1290;jr.corner=530;
        jr.power=Hitachi.schedule(jr,5);jr.brake=Hitachi.schedule(jr,-7);
        jr.wnTone=1.14;jr.wnRoar=.9;jr.wnCoast=.8;jr.wnBuzz=.48;
        jr.wnSeat=.86;jr.wnHighCoast=.11;jr.wnFastBass=1.55;jr.highGain=.085;
        jr.exteriorTone(true);
        c.profiles.put(JR223,jr);
        Profile express=G.fromJson(G.toJson(jr),Profile.class);
        express.autoTop=130;express.coastSec=7;express.accel=2.3;express.decel=2.1;
        c.profiles.put(EXPRESS,express);
        Mitsubishi.add(c,jr,false);
        Mitsubishi.add(c,jr,true);
        West.add(c);
        Profile angle=G.fromJson(G.toJson(c.profiles.get("MIX-IM")),Profile.class);
        angle.gears(16,96,910);angle.coupling=Motor.Coupling.RIGHT;angle.resHz=350;angle.floorHz=226;
        angle.autoTop=105;angle.extraGain=.19;angle.lowGain=.79;angle.highGain=.11;
        angle.fullElectric=false;angle.stopTone=false;angle.brakeLow=6;
        c.profiles.put("直角カルダン・IM",angle);
        Profile hung=G.fromJson(G.toJson(c.profiles.get("MIX-DC")),Profile.class);
        hung.gears(23,66,910);hung.coupling=Motor.Coupling.HUNG;hung.meshGain=1.12;
        hung.motorGain=.75;hung.lowGain=1.08;hung.airGain=.69;hung.highGain=.16;
        hung.resHz=510;hung.floorHz=194;hung.autoTop=80;hung.fullElectric=false;hung.brakeLow=12;
        c.profiles.put("吊り掛け・直流",hung);
        Profile dd=G.fromJson(G.toJson(c.profiles.get("MIX-PMSM")),Profile.class);
        dd.coupling=Motor.Coupling.DDM;dd.resHz=490;dd.floorHz=253;dd.autoTop=100;
        dd.slots=72;dd.hfiDepth=0;dd.pwmGain=.57;dd.fullElectric=true;
        c.profiles.put("DDM・直接駆動",dd);
        c.check();return c;
    }
    static void checkRange(double v,double min,double max){
        if(!(v>=min&&v<=max))throw new IllegalArgumentException(v+" outside ["+min+","+max+"]");
    }
    void check(){
        checkRange(master,0,1);checkRange(range,8,192);checkRange(maxVoices,1,16);
        if(!profiles.containsKey(defaultProfile))throw new IllegalArgumentException("defaultProfile");
        for(Profile p:profiles.values())p.check();
        for(String k:models.values())if(!profiles.containsKey(k)) throw new IllegalArgumentException("profile "+k);
    }
    static Config load(File f)throws IOException{
        try(Reader r=Files.newBufferedReader(f.toPath(),StandardCharsets.UTF_8)){
            JsonObject doc=new JsonParser().parse(r).getAsJsonObject();
            Config c=G.fromJson(doc,Config.class);
            for(Map.Entry<String,Profile> e:c.profiles.entrySet()){
                Profile p=e.getValue();
                if(p.power==null)classic(p,doc.getAsJsonObject("profiles").getAsJsonObject(e.getKey()));
                if(p.brake==null)p.brake=copy(p.power);
            }
            for(Map.Entry<String,Profile> e:defaults().profiles.entrySet())
                if(!c.profiles.containsKey(e.getKey()))c.profiles.put(e.getKey(),e.getValue());
            c.check();return c;
        }
    }
    void extra(File dir){
        File[] files=dir.listFiles();if(files==null)return;
        for(File file:files){
            String n=file.getName();
            if(!n.matches("JS_[a-z0-9_]{1,32}[.]json")||!file.isFile())continue;
            try(Reader r=Files.newBufferedReader(file.toPath(),StandardCharsets.UTF_8)){
                Profile p=G.fromJson(r,Profile.class);p.check();
                profiles.put(n.substring(0,n.length()-5),p);
            }catch(Exception ex){System.err.println("[RTM-VSE Studio] "+file+" "+ex);}
        }
    }
    void save(File f)throws IOException{
        check();
        Path path=f.getAbsoluteFile().toPath(),tmp=Files.createTempFile(path.getParent(),"vvvf",".tmp");
        try{
            Files.write(tmp,G.toJson(this).getBytes(StandardCharsets.UTF_8));
            Files.move(tmp,path,StandardCopyOption.REPLACE_EXISTING);
        }finally{Files.deleteIfExists(tmp);}
    }
}
