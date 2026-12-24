package jp.rtmvvvf;
import static jp.rtmvvvf.Dsp.*;

// Rotation orders in cycles per shaft revolution. No per-sample allocation.
final class Motor {
    enum Coupling {
        OFF("標準・追加なし"),WN("WNドライブ"),TD("TD平行カルダン"),
        HOLLOW("中空軸平行カルダン"),RIGHT("直角カルダン"),HUNG("吊り掛け駆動"),
        DDM("DDM・直接駆動"),CROSS("旧版・十字軸のみ");
        final String label;
        Coupling(String s){label=s;}
        public String toString(){return label;}
    }
    enum Kind {
        OFF("合成なし",98,15,4,0,46,0,0,0,0,420),
        WMT102B("223系",98,15,3,.75,46,1, .60,1.08,1,410),
        MT75("E233・E531系",97,16,4,1.10,46,.09,.84,.36,.87,256),
        MT73("E231系",99,14,4,1.25,46,.13,.38,.23,.64,326),
        MT79("E235系",99,14,4,.97,56.5,.28,.39,.37,.55,260),
        MT76("高速域",89,15,4,.95,46,.14,.70,.32,.98,268),
        MT54("国鉄近郊形",82,17,4,.92,18,.86,.38,.42,.84,445),
        MB3110A("近鉄",83,18,9,.79,16,.60,.55,1,.92,754),
        MT68("209系",99,14,4,.85,46,.06,.50,.46,.86,237),
        WMT106A("225系",98,15,3,.68,46,.50,.75,.68,.96,875),
        IM("誘導",99,14,4,.87,44,.38,.62,.73,.86,470),
        PMSM("永久磁石同期",97,16,4,.95,36,.38,.5,.6,.48,570),
        SynRM("同期リラクタンス",97,16,4,.88,24,.43,.48,.57,.63,610),
        DC("直流・直巻",82,17,4,.88,18,.65,.5,.9,.94,460);
        final int big,small;
        final double lo,bass,hi,ring,detune,mesh,air,res;
        final String label;
        Kind(String title,int z,int n,double l,double b,double h,double w,double s,double g,double a,double r){
            big=z;small=n;lo=l;bass=b;hi=h;ring=w;detune=s;mesh=g;air=a;res=r;
            label=name().equals("OFF")?title:name()+"  /  "+title;
        }
        public String toString(){return label;}
        boolean dc(){return this==MT54||this==MB3110A||this==DC;}
        void apply(Config.Profile p,boolean geometry){
            p.motor=this;p.coupling=this==WMT102B||this==WMT106A?Coupling.WN:this==MT73||this==MT75?Coupling.TD:
                this==MT54?Coupling.HOLLOW:Coupling.OFF;
            if(this==WMT106A){p.wnTone=.51;p.wnRoar=.75;p.wnSeat=.41;p.wnBuzz=.29;p.wnHighCoast=.18;p.wnCoast=.71;p.wnFastBass=1.17;}
            if(this==WMT102B){p.wnTone=1.14;p.wnRoar=.9;p.wnSeat=.86;p.wnBuzz=.48;p.wnHighCoast=.11;p.wnCoast=.8;p.wnFastBass=1.55;}
            if(p.coupling==Coupling.TD){p.tdBodyHz=this==MT73?202:166;p.tdHum=this==MT73?.86:1.06;p.tdRatio=4;}
            if(this==OFF)return;
            if(geometry){
                p.ratio=(double)big/small;p.wheelM=this==MT76?.81:.86;p.teeth=small;p.poles=4;
                p.slipHz=dc()||this==PMSM||this==SynRM?0:1.6;
            }
            p.lowOrder=lo;p.lowGain=bass;p.highOrder=hi;p.highGain=this==WMT102B?.085:this==WMT106A?.06:ring;
            p.detune=detune;p.meshGain=mesh;p.airGain=air;p.resHz=res;
            p.rise=this==WMT102B?7:dc()?16:32;
            p.harmonic=6;p.extraGain=this==WMT102B?.21:this==SynRM?.35:.08;
            p.electricOrder=!dc();
        }
    }
    static final int MASK=16383;
    static final float[] SINE=new float[MASK+1];
    static {for(int i=0;i<SINE.length;i++)SINE[i]=(float)Math.sin(TAU*i/SINE.length);}
    static double sin(double phase){
        double x=(phase-Math.floor(phase))*(MASK+1);int i=(int)x;
        if(x<i)--i;
        return SINE[i&MASK]+(x-i)*(SINE[(i+1)&MASK]-SINE[i&MASK]);
    }
    static double smooth(double x){return x<=0?0:x>=1?1:x*x*(3-2*x);}
    static double safe(double f){return smooth((19000-f)/3500);}
    final EQ cabinLP=new EQ(0,1700,.66,0),floor=new EQ(2,310,1,3),shell=new EQ(2,500,3,3),
        hp=new EQ(1,28,.71,0),ext=new EQ(0,5600,.74,0),a=new EQ(0,330,.72,0),
        b=new EQ(0,1040,.67,0),c=new EQ(0,3650,.66,0);
    double gain,shaft,elec,wheel,rot,axle,fund,load,speed,drift,vibration,spread,diverge;
    double target,fr,fw,fe,traction,km,low,high,wind,gear,extra,hiCut,loCut,gearCut,octCut,magCut;
    double lowLevel,octLevel,highLevel,source,body,airflow,rumble,rapid;
    Config.Profile p;
    Kind kind;
    final EQ coupling=new EQ(0,180,.7,0), bearing=new EQ(1,46,.71,0), meshNoise=new EQ(0,120,.74,0),
        ringMode=new EQ(2,1440,3.8,4.7), windBand=new EQ(0,1000,.74,0);
    double regen,brake,lag,rotorLevel,fanLimit,meshLimit,modNoise,airMix;
    final EQ wnLow=new EQ(1,85,.72,0),wnTop=new EQ(0,750,.71,0),wnBox=new EQ(2,310,2.4,5.5);
    final EQ wnFloor=new EQ(2,164,1.43,5.7);
    double fastRoll;
    double couplingOrder,couplingCut,roarGain,whineGain,buzzGain,roughness;
    // Separate speed-dependent rotating orders and a fixed transfer resonance.
    final EQ tdBottom=new EQ(1,55,.72,0),tdTop=new EQ(0,330,.71,0),tdBox=new EQ(2,166,1.85,4.8);
    double tdGain,tdWind,tdRate;
    final EQ disc=new EQ(2,390,2.6,6),cross=new EQ(2,121,1.9,5);
    double discLevel,crossLevel;
    final EQ drivePeak=new EQ(2,420,4,0);
    double wet;
    boolean peakOn;
    final Transmission path=new Transmission();
    double lastOut,blendFrom,fade,replaceSlot;
    int seed,wnSeed=8179;
    Motor(int id){wnSeed+=113*id;seed=id*15439+27017;shaft=id*.314;wheel=id*.87;elec=id*.763;}
    void set(Config.Profile q){
        if(q==p)return;
        if(p!=null && p.coupling!=q.coupling){
            blendFrom=lastOut;fade=1;
            if(p.direct()!=q.direct())roarGain=whineGain=buzzGain=tdGain=tdWind=discLevel=crossLevel=0;
        }
        p=q;kind=q.motor;
        path.configure(p);
        Config.Resonance r=p.peak();
        peakOn=r!=null&&r.enabled&&r.db!=0;
        if(peakOn)drivePeak.set(2,r.hz,r.q,r.db);
        disc.set(2,p.discHz,2.6,6);cross.set(2,p.crossHz,1.9,5);
        tdBox.set(2,p.tdBodyHz,1.85,4.8);
        wnBox.set(2,p.wnBodyHz,2.4,5.5);
        couplingOrder=Math.max(1,p.wnOrder*p.teeth+p.wnSide);
        shell.set(2,q.resHz,3.6,3.4);
        cabinLP.set(0,Math.min(12000,1.55*q.cabinLP),.69,0);
        floor.set(2,q.floorHz,1.7,.67*q.floorDb);
        ext.set(0,q.outsideLP,.72,0);
    }
    boolean begin(Input in,Config.Profile q){
        boolean on=in!=null&&!q.baked()&&q.motorOn()&&in.speed>0;
        target=on?in.volume*q.motorGain*Drive.motorScale(in.speed,q.motorLift):0;
        if(!on&&gain<.00001){gain=0;return false;}
        if(on){
            set(q);km=in.speed;int n=in.notch;
            fw=km/(3.6*Math.PI*q.wheelM);fr=fw*q.reduction();fe=q.freq(km,n);
            traction=n==-8?0:n<0?Math.min(1,-n/4.)*(q.fullElectric?1:smooth((km-q.brakeLow)/2)):Math.min(1,n/3.);
            brake=n<0&&n!=-8?traction:0;
            path.command(p,traction-2*brake,fr,gain==0);
            lag=q.detail&&q.lagMs>0?1-Math.exp(-1000./(q.lagMs*SR)):.00064;
            couplingCut=safe((couplingOrder+2)*fr);
            tdTop.set(0,Math.min(480,125+fr*3.7),.71,0);
            wnTop.set(0,Math.min(1250,300+fr*11),.74,0);
            rotorLevel=safe(fr*q.slots+2*fe);
            fanLimit=safe(fr*q.blades);meshLimit=safe(fr*q.teeth+500);
            windBand.set(0,Math.min(7200,340+fr*32),.68,0);
            meshNoise.set(0,Math.min(1000,35+fr*2.2),.72,0);
            if(gain==0){regen=brake;rot=fr;axle=fw;fund=fe;speed=km;load=traction;}
        }
        double v=speed,mid=smooth((v-18)/26)*(1-smooth((v-53)/31)),fast=smooth((v-60)/50);
        double s=Math.min(1.17,v/100),ramp=smooth(v/14);
        boolean west=kind==Kind.WMT102B,e231=kind==Kind.MT73;
        lowLevel=e231?.28+.98*smooth((v-85)/25):west?.66+.28*fast:kind==Kind.MT79||kind==Kind.MT54?1.04:kind==Kind.MB3110A?.51:.78;
        octLevel=e231?1.26-1.10*smooth((v-85)/25):kind==Kind.MT54||kind==Kind.MT79?.6:kind==Kind.MB3110A?.06:kind==Kind.MT75?.42:.29;
        highLevel=west?.42+.79*mid+.12*fast:kind==Kind.MT79?.33:kind.dc()?.54:.38;
        fastRoll=smooth((v-63)/50);
        body=(.48+.52*s)*ramp;
        source=(west?1.45-.94*fast:kind==Kind.MT79?.53+1.21*mid:kind==Kind.MT54?.38:kind==Kind.MB3110A?1.01:.55)*smooth(v/10);
        airflow=Math.pow(s,1.22)*ramp;
        rumble=mid;rapid=smooth((v-p.rise)/35)*ramp;
        loCut=safe(p.lowOrder*rot);octCut=safe(2*p.lowOrder*rot);hiCut=safe(p.highOrder*rot);
        gearCut=safe(rot*p.teeth);magCut=safe(p.harmonic*(p.electricOrder?fund:rot));
        return true;
    }
    double sample(double seat,double cabinTrim,double exteriorTrim){
        gain+=(target-gain)*.00092;speed+=(km-speed)*.00058;load+=(traction-load)*lag;regen+=(brake-regen)*lag;
        rot+=(fr-rot)*.00058;fund+=(fe-fund)*.00058;axle+=(fw-axle)*.00058;
        shaft+=rot/SR;wheel+=axle/SR;elec+=fund/SR;
        spread+=(p.detune-spread)*.00041;diverge+=rot*.0029*spread/SR;
        seed=seed*1664525+1013904223;
        double noise=seed/2147483648.;
        drift+=.00037*(noise-drift);vibration+=.007*(noise-vibration);
        double x=shaft+diverge+.038*sin(wheel*.03)+.8*drift,y=shaft-.75*diverge-.05*sin(wheel*.063);
        double k=p.lowOrder,h=p.highOrder,w=sin(wheel),s=sin(shaft);
        if(p.direct()){
            double electromagnetic=path.direct(p,body,rot,shaft,fund,elec,load,regen,noise,drift,airflow);
            return output(electromagnetic,seat,cabinTrim,exteriorTrim);
        }
        double core=loCut*(.73*sin(k*shaft+drift)+.41*sin(k*x+.1)+.23*sin(k*y+.27));
        double oct=octCut*(.71*sin(2*k*shaft+.11)+.41*sin(2*k*y)+.28*sin(2*k*x+.4));
        double bass=lowLevel*core+octLevel*oct+.34*sin(2*shaft+.05)+.19*sin(2*x)+.17*s+.12*sin(y);
        double mag=kind.dc()?.07*sin(p.poles*shaft):.12*sin(2*elec)+.05*sin(4*elec);
        switch(kind){
            case WMT102B:mag+=rumble*(.65*sin(6*elec)+.29*sin(6*elec+12*(x-shaft)));break;
            case MT79:bass+=.36*sin(6*shaft+.18)+.12*sin(5*shaft)+.1*sin(7*x)+.074*sin(9*shaft);mag+=.22*rumble*sin(6*elec);break;
            case MT75:case MT76:case MT73:case MT68:bass+=.27*sin(3*shaft)+.11*sin(6*x);break;
            case MT54:case DC:bass+=.46*sin(2*y)+.24*sin(12*shaft)+.28*sin(16*x)+.19*sin(20*shaft)+.16*sin(14*y)+.15*sin(22*shaft)+.21*sin(30*x);break;
            case MB3110A:bass+=.34*sin(8*x)+.35*sin(15*shaft)+.23*sin(20*x)+.24*sin(14*y)+rumble*(.22*sin(7*shaft)+.24*sin(16*y));break;
            case WMT106A:mag+=.32*sin(6*elec)+.29*sin(13*y);break;
            case PMSM:mag+=.32*sin(6*elec)+.10*sin(12*elec);break;
            case SynRM:mag+=.28*sin(6*elec)+.16*sin(12*elec)+.09*sin(18*elec);break;
            default:break;
        }
        double q=p.teeth*shaft+.034*s+.015*w+drift;
        double mesh=gearCut*(.76*sin(q)+.32*sin(q+p.teeth*(x-shaft)+.2)+.19*sin(q+p.teeth*(y-shaft))
            +.32*safe(2*rot*p.teeth)*sin(2*q+.06)+.06*safe(3*rot*p.teeth)*sin(3*q));
        double ring=hiCut*(.78*sin(h*shaft+3*drift+.02*w)+.35*sin(h*x+.22)+.19*sin(h*y+.34));
        if(kind==Kind.MT79)ring+=safe(60.5*rot)*(.56*sin(48.5*y)+.47*sin(60.5*shaft)+.52*sin(28*x));
        double air=4.5*a.run(noise)+2.1*b.run(noise)+.93*c.run(noise)+.105*sin(9*shaft);
        low+=(p.lowGain-low)*.001;high+=(p.highGain-high)*.001;wind+=(p.airGain-wind)*.001;
        gear+=(p.meshGain-gear)*.001;extra+=(p.extraGain-extra)*.001;
        double add=magCut*extra*load*p.harmonicGain(speed)*sin(p.harmonic*(p.electricOrder?elec:shaft));
        double raw=body*(bass*low*(.78+.22*load)+mag*load)+add
            +wind*airflow*air
            +high*rapid*highLevel*(.82+.18*load)*ring;
        double teethSound=gear*source*(.24+.76*load)*mesh*(1+.09*s);
        double rotorSound=0;
        if(p.detail){
            // Effective rotor order and two rotating force sidebands. These are
            // tuning parameters, not measured bar counts for a particular model.
            double pole=p.slots*shaft, e2=2*elec;
            modNoise+=.00028*(noise-modNoise);
            double off=p.slots*diverge+1.2*modNoise;
            double rotor=.31*sin(pole)+(.52-.22*regen)*sin(pole-e2)+(.35+.4*regen)*sin(pole+e2)
                +.28*sin(pole-e2-off)+.24*sin(pole+e2+off*.87);
            double slot=kind.dc()?0:rotorLevel*p.slotLevel*load*(.17+.31*rapid)*rotor;
            // Shift band-limited random energy to the mesh frequency, rather
            // than adding independent wideband hiss. Retain some coast rumble.
            double band=meshNoise.run(noise)*13;
            double grit=meshLimit*gear*source*(.06+.20*load+.11*regen)*band*sin(q+.13*s);
            double bed=bearing.run(coupling.run(noise))*8*(.1+.34*body)*(1+.19*w+.12*s);
            double windFiltered=windBand.run(noise)*3;
            double fan=wind*airflow*airflow*fanLimit*p.fanTone*(.55+.32*windFiltered)*sin(p.blades*shaft+.04*w);
            double slotBody=ringMode.run(slot)*(1-replaceSlot);
            // Ease back the narrow lines as the load falls.
            raw-=body*bass*low*(.24-.11*load)+high*rapid*highLevel*(.14+.13*(1-load))*ring;
            rotorSound=slotBody;
            raw+=slotBody+.19*regen*body*sin(6*elec+.12*s)+fan+p.texture*(bed*smooth(speed/14)+wind*airflow*.22*windFiltered);
            teethSound+=p.texture*grit;
        }
        raw+=path.geared(p,teethSound,rotorSound,gear,body,rot,shaft,wheel,q,noise,air,load,regen,seat,airflow);
        // WN drive voicing. The high line is a hypothesis about the source
        // of the observed order, not a measured coupling tooth frequency.
        roarGain+=((p.coupling==Coupling.WN?p.couplingGain*p.wnRoar:0)-roarGain)*.001;
        whineGain+=((p.coupling==Coupling.WN?p.couplingGain*p.wnTone:0)-whineGain)*.001;
        buzzGain+=((p.coupling==Coupling.WN?p.couplingGain*p.wnBuzz:0)-buzzGain)*.001;
        if(roarGain+whineGain+buzzGain>1e-5){
            wnSeed=wnSeed*1664525+1013904223;
            double white=wnSeed/2147483648.;
            roughness+=(white-roughness)*.0017;
            double base=wnBox.run(wnTop.run(wnLow.run(white)));
            double boost=p.wnCoast+(1-p.wnCoast)*load;
            double envelope=1+.17*s+.13*w+.095*sin(2*shaft)+1.25*roughness;
            double rattle=(.35+.65*Math.abs(sin(3*shaft+.11*w)))*(.64*sin(6*shaft+.07*w)+.32*sin(9*x)+.2*sin(12*y));
            double roar=roarGain*base*6.3*envelope+buzzGain*rattle*(.7+1.1*base);
            double highOrder=couplingOrder;
            double whistle=sin(highOrder*shaft+.06*w+1.4*roughness)+.31*sin(highOrder*x)+.21*sin(highOrder*y)
                +.16*sin((highOrder-1)*shaft)+.14*sin((highOrder+1)*shaft);
            // A speed-dependent bed survives torque release. Cabin position adjusts
            // its transfer, not the shaft frequency or fundamental electrical command.
            double off=fastRoll*(1-load),seatPath=seat*(p.wnSeat-.5);
            double deep=wnFloor.run(roar);
            double bed=roar+off*(p.wnFastBass*deep-roar);
            double clear=p.wnHighCoast+(1-p.wnHighCoast)*load;
            raw+=boost*body*(.6+.45*smooth(speed/66))*(1+.42*seatPath)*bed
                +whineGain*couplingCut*rapid*highLevel*clear*(.84+.52*fastRoll)*(1+.9*seatPath)*whistle;
        }
        tdGain+=((p.coupling==Coupling.TD?p.couplingGain*p.tdHum:0)-tdGain)*.001;
        tdWind+=((p.coupling==Coupling.TD?p.couplingGain*p.tdAir:0)-tdWind)*.001;
        if(tdGain+tdWind>1e-5){
            // Tuning hypothesis only. Orders are not measured coupling forces.
            double m=p.tdRatio;
            tdRate+=rot*m/SR;
            double phase=tdRate+.018*w+.42*drift, diff=m*(x-shaft);
            double hum=.61*sin(phase+.08)+.32*sin(phase+diff+.17)
                +.22*sin(phase+m*(y-shaft)-.12)+.31*sin(.5*phase+.03)
                +.12*sin(2*phase+.15*regen);
            double breath=tdTop.run(tdBottom.run(noise))*6.2*(1+.25*sin(phase)+.11*w);
            double roll=tdBox.run(tdGain*hum+tdWind*breath*(p.quietTD?.55:1));
            double torque=p.tdCoast+(1-p.tdCoast)*load;
            raw+=roll*body*smooth(speed/38)*(.54+.46*airflow)*torque*(.66+seat*(p.tdSeat-.66));
        }
        // Additional illustrative transfer paths. Crossfade when changing joint type.
        discLevel+=((p.coupling==Coupling.HOLLOW?p.couplingGain:0)-discLevel)*.001;
        crossLevel+=((p.coupling==Coupling.CROSS?p.couplingGain:0)-crossLevel)*.001;
        if(discLevel>1e-5){
            double pair=.39*sin(6*shaft+.025*w)+.34*sin(6*x+.18)+.19*sin(6*y+.32);
            double plate=.34*sin(8*y+.08*s)+.18*sin(10*x)+.15*sin(3*shaft);
            raw+=discLevel*body*(.44+.56*load)*disc.run(pair+plate+.36*air*(.8+.2*s));
        }
        if(crossLevel>1e-5){
            double second=sin(2*shaft+.05*w+.45*drift);
            double force=.69*second+.34*sin(2*y+.26)+.23*sin(4*x+.06)+.13*sin(6*shaft);
            double throb=(.28+.25*second)*air+.15*gearCut*sin(q+.08*second);
            raw+=crossLevel*body*(.4+.6*load)*cross.run(force+throb);
        }
        return output(raw,seat,cabinTrim,exteriorTrim);
    }
    double output(double raw,double seat,double cabinTrim,double exteriorTrim){
        double dry=hp.run(shell.run(raw*(1+.061*sin(wheel)+.037*sin(shaft)+2.8*drift+.63*vibration)));
        if(peakOn||wet>0){
            // Fade on/off over 20 ms, retaining the old coefficients while bypassing.
            wet=peakOn?Math.min(1,wet+1./960):Math.max(0,wet-1./960);
            dry+=wet*(drivePeak.run(dry)-dry);
            if(wet==0)drivePeak.z1=drivePeak.z2=0;
        }
        double out=ext.run(dry)*exteriorTrim;
        double inside=(.86*cabinLP.run(floor.run(dry))+.14*dry)*cabinTrim;
        double sample=.43*gain*(out+seat*(inside-out));
        if(fade>0){fade*=.987;sample+=(blendFrom-sample)*fade;if(fade<1e-6)fade=0;}
        lastOut=sample;
        return sample;
    }
}
