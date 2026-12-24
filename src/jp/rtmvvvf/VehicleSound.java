package jp.rtmvvvf;
import static jp.rtmvvvf.Dsp.*;

/**
 * Two motor housings sharing one electromagnetic solution. All geometry
 * and modal residues are engineering approximations, never selected by
 * profile, pulse number, speed, time or control transition. Relative units.
 */
final class VehicleSound {
    static final class Bank {
        final Radiation.Mode[] modes;
        final Spread[] motion;
        Bank(int n,int id){
            modes=new Radiation.Mode[n];motion=new Spread[n];
            for(int i=0;i<n;i++){modes[i]=new Radiation.Mode();motion[i]=new Spread(id,i);}
        }
        void set(int i,double f,double q){
            f=clamp(f,60,10500);
            modes[i].tune(f,clamp(q,1.2,72));motion[i].tune(f);
        }
        void scatter(double v){
            for(int i=0;i<motion.length;i++)motion[i].update(i<3?.72*v:v);
        }
        double at(int k,double x,double z){
            double y=modes[k].run(x);
            return z==0?y:motion[k].run(y);
        }
    }
    // Signed modal participation. Separate barrel, end cover, fins and
    // support reactions are kept until radiation / mounting respectively.
    static final class Housing {
        final Bank b;
        final boolean far;
        double barrel,cap,fins,shoe;
        Housing(int id,boolean second){b=new Bank(12,id);far=second;}
        void set(double shell,double upper,double q,double variation){
            double d=far?variation:0;
            b.set(0,.55*shell*(1+d),19*q);
            b.set(1,.604*shell*(1-.79*d),16*q);
            b.set(2,.342*shell*(1-d),10*q);
            b.set(3,.943*shell*(1+.61*d),14*q);
            b.set(4,1.48*shell*(1+d),14*q);
            b.set(5,.659*upper*(1-.72*d),13*q);
            b.set(6,.809*upper*(1+d),15*q);
            b.set(7,upper*(1-.8*d),12*q);
            b.set(8,1.29*upper*(1+d),13*q);
            b.set(9,1.72*upper*(1-d),11*q);
            b.set(10,.72*shell*(1+.85*d),10*q);
            b.set(11,.88*shell*(1-.71*d),12*q);
        }
        void run(double u,double a,double h,double t,double mid,double high,double z){
            // The other mounting sees a different projection of the doublet.
            double v=far?.78*a-.30*h:a, w=far?.86*h+.39*a:h;
            double ring=b.at(0,v+.24*u-.06*t,z);
            double split=b.at(1,.87*v+.19*u+.12*t,z);
            double plate=b.at(2,.65*t+.52*u+.24*v,z);
            double end=b.at(3,.89*v+.36*w+.31*u,z);
            double bend=b.at(4,w-.22*t,z);
            double breath=b.at(5,u+.10*w,z);
            double rib=b.at(6,w+.13*u,z);
            double tooth=b.at(7,w+.19*t,z);
            double edge=b.at(8,u-.18*w,z);
            double vent=b.at(9,u-.32*w,z);
            double cover=b.at(10,v+.46*u-.21*w,z);
            double rib2=b.at(11,.78*w+.64*u+.24*v,z);
            barrel=1.88*ring+1.64*split+.83*end+mid*(.94*bend+.78*rib2)+high*1.26*breath;
            cap=.71*plate+.79*end-.24*split+.85*cover+high*(1.09*rib+1.13*edge);
            fins=high*(1.12*tooth+.73*edge+.89*vent+.36*rib);
            shoe=.52*t+.29*v+.12*u+.65*ring+.36*split+.57*plate-.25*bend+.13*end;
        }
    }
    static final class Delay {
        final double[] a=new double[2048];
        int k;
        void push(double x){k=(k+1)&2047;a[k]=x;}
        double get(int n){return a[(k-n)&2047];}
    }
    // A damped, orthogonal four-line feedback network for short diffuse
    // energy in the saloon. Each loop gain is set from its own path length.
    static final class Room {
        final int[] len={331,491,733,977};
        final Delay[] lines={new Delay(),new Delay(),new Delay(),new Delay()};
        final double[] g=new double[4],y=new double[4];
        double side;
        void set(double decay){
            for(int i=0;i<4;i++)g[i]=.5*Math.pow(.001,len[i]/(SR*decay));
        }
        double run(double floor,double window){
            for(int i=0;i<4;i++)y[i]+=.57*(lines[i].get(len[i]-1)-y[i]);
            double a=y[0]+y[1],b=y[0]-y[1],c=y[2]+y[3],d=y[2]-y[3];
            lines[0].push(floor+g[0]*(a+c));lines[1].push(window+g[1]*(b+d));
            lines[2].push(.62*floor-.43*window+g[2]*(a-c));
            lines[3].push(.46*floor+.61*window+g[3]*(b-d));
            side=.55*(b+d);
            return .61*(a-c)+.35*d;
        }
    }
    final Housing near,far;
    final Bank car;
    final Delay shell=new Delay(),end=new Delay(),remote=new Delay(),road=new Delay(),link=new Delay(),room=new Delay();
    final EQ shadow=new EQ(0,2450,.70,0),ballast=new EQ(0,3650,.71,0),edge=new EQ(0,4900,.68,0),
             traction=new EQ(0,1400,.75,0),spring=new EQ(0,450,.68,0),
             glass=new EQ(0,3600,.71,0),deck=new EQ(0,950,.73,0);
    final Room cabin=new Room();
    Modal.Settings m; Radiation.Settings r;
    int along,bounce,ceiling,axle,seat;
    double dist,side,iso,nearWeight;
    VehicleSound(int id){near=new Housing(3*id,false);far=new Housing(3*id+1,true);car=new Bank(8,3*id+2);}
    static int path(double length){return (int)Math.round(length*SR/343.0);}
    void configure(Modal.Settings p,Radiation.Settings s,double scale){
        m=p;r=s;
        double q=s.quality/(3.5*m.damping);
        near.set(s.shellHz*scale,s.upperHz*scale,q,0);
        far.set(s.shellHz*scale,s.upperHz*scale,q,m.variance);
        double f=s.supportHz,h=s.panelHz;
        car.set(0,.68*f,5.6);car.set(1,f,7.3);car.set(2,1.52*f,9);
        car.set(3,.68*h,6);car.set(4,h,8.6);car.set(5,1.19*h,11);
        car.set(6,1.84*h,10);car.set(7,2.96*h,9);
        // Relative image-source paths for a nominal receiver at trackside.
        double a=2.0,b=1.18,base=Math.hypot(a,b-m.height);
        double other=Math.hypot(base,m.spacing);
        along=path(other-base);dist=base/other;
        bounce=path(Math.hypot(a,b+m.height)-base);
        ceiling=path(2*(1.07-m.height));
        axle=path(m.spacing*343/1540);
        seat=path(.27+2.35*m.seat);
        cabin.set(m.decay);iso=1/Math.sqrt(m.isolation);nearWeight=1/Math.sqrt(1+m.pair*m.pair*.6);
        glass.set(0,clamp(3600*iso,900,6200),.69,0);
        deck.set(0,clamp(980*iso,390,2250),.66,0);
    }
    void update(double z){
        near.b.scatter(.96*z);far.b.scatter(z);car.scatter(.58*z);
    }
    double run(double u,double a,double h,double t,double mid,double high,double inside,double ci,double co,double z){
        double top=high*r.upper*m.hf;
        near.run(u,a,h,t,mid,top,z);far.run(u,a,h,t,mid,top,z);
        // Independent outlet directions before first reflections.
        shell.push(near.barrel);end.push(near.cap+.72*near.fins);
        remote.push(far.barrel+.71*far.cap+.8*far.fins);
        double other=dist*m.pair*remote.get(along);
        double direct=shell.get(0)+.76*end.get(19)+.41*near.fins+other;
        double diffracted=shadow.run(shell.get(28)+end.get(42)+.73*other);
        double underneath=shell.get(8)+.71*end.get(1)+.56*other;
        road.push(ballast.run(underneath));
        double ground=m.ground*(.72*road.get(bounce)+.24*road.get(bounce+ceiling+23));
        double roof=.52*edge.run(shell.get(ceiling)-.41*end.get(ceiling+31)+.45*other);
        double aperture=(1-.50*m.screen)*direct+.51*m.screen*diffracted;
        double outScale=r.shellGain*nearWeight;
        double outside=outScale*(aperture+r.reflection*(ground+roof));
        double wide=outScale*(.21*other-.12*end.get(19)+r.reflection*(.42*ground-.39*roof+.12*road.get(bounce+71)*m.ground));
        // Two bogie interfaces. No saloon gain, listener position or room
        // state is used above this line. No shared signal-dependent AGC.
        link.push(far.shoe);
        double force=nearWeight*(near.shoe+.75*m.pair*link.get(axle));
        double rigid=traction.run(force),elastic=spring.run(force);
        double frame=car.at(0,elastic,z)+.96*car.at(1,rigid,z)+.62*car.at(2,rigid-.38*elastic,z);
        double drive=(.27+1.05*m.link)*rigid+(1-m.link)*elastic+.63*frame;
        double floor=.65*frame+.71*car.at(3,drive,z)+1.21*car.at(4,drive,z)+1.39*car.at(5,drive,z);
        double trim=m.lining*(.85*car.at(6,drive+.25*floor,z)+.70*car.at(7,drive,z));
        double body=.93*r.structure*iso*((1-.57*m.seat)*floor+(1-.22*m.seat)*trim+.11*drive);
        // Through-floor and sidewall illumination are not the trackside mix.
        double below=deck.run(outScale*(underneath+.51*r.reflection*ground));
        double window=glass.run(outScale*(.61*aperture+.32*r.reflection*roof));
        double air=r.air*(.92*below+1.68*window)/m.isolation;
        room.push(body);
        double local=room.get(seat),diffuse=cabin.run(local,air);
        double hall=local+air+r.reflection*(.47*diffuse+.24*room.get(seat+126));
        double across=.12*room.get(seat+32)+r.reflection*(.39*cabin.side-.11*room.get(seat+191));
        double g=5.55*m.output;
        side=g*((1-inside)*co*wide+inside*ci*across);
        return g*((1-inside)*co*outside+inside*ci*hall);
    }
}
