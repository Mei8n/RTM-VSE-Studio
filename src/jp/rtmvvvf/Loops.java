package jp.rtmvvvf;

import static jp.rtmvvvf.Dsp.*;

// Stereo placement and room response are applied by the mixer after sampling.
final class Loops {
    static final int[] REF={4,8,16,28,40,55,70,85,100,115,135,160,190,225,265,310,360,400};
    final float[][] roll=new float[REF.length][],pull=new float[REF.length][],brake=new float[REF.length][];
    float[] get(int i,int t){return t==0?roll[i]:t==1?pull[i]:brake[i];}
    Loops cabin;
    final int count;
    final String name;
    Loops(int count,String name){this.count=count;this.name=name;}
    static int count(double top){
        int n=0;do{n++;}while(n<REF.length&&REF[n-1]<Math.max(160,top));return n;
    }
    static final class Player {
        final Drive drive=new Drive();
        final EQ wall=new EQ(0,2300,.72,0),recorded=new EQ(0,2200,.7,0);
        final Track[] tracks=new Track[Drive.RECORD+1];
        final int[] active=new int[tracks.length];
        int size;
        Player(){for(int i=0;i<tracks.length;i++)tracks[i]=new Track();}
        static final class Track {
            double pos,volume,target,step,rate;
            float[] a,inside;
            double lastInside;
            boolean update(float[] next,double v,double pitch){
                if(v>0&&next!=null){
                    if(next!=a||target==0){pos=volume=0;step=pitch;a=next;}
                    rate=pitch;
                }
                target=v;
                if(v==0&&volume<1e-6){volume=0;a=null;}
                return a!=null;
            }
            double read(){
                volume+=(target-volume)*.002;
                step+=(rate-step)*.002;
                int i=(int)pos;
                double out=a[i]+(pos-i)*(a[i+1==a.length?0:i+1]-a[i]);
                if(inside!=null)lastInside=volume*(inside[i]+(inside[i+1==inside.length?0:i+1]-inside[i])*(pos-i));
                pos+=step;if(pos>=a.length)pos%=a.length;
                return volume*out;
            }
        }
        void begin(Input x){
            drive.begin(x,1000.*N/SR);size=0;
            Config.Profile p=x==null?null:x.p;
            if(p!=null)wall.set(0,Math.min(12000,p.cabinLP*1.55),.7,0);
            for(int i=0;i<tracks.length;i++){
                float[] audio=null;
                if(i==Drive.RECORD)audio=p==null?null:p.clip;
                else if(i<drive.count*3)audio=p.loops.get(i/3,i%3);
                if(audio!=null&&drive.volume[i]>0)tracks[i].inside=i==Drive.RECORD||p.loops.cabin==null?null:p.loops.cabin.get(i/3,i%3);
                if(tracks[i].update(audio,x==null?0:drive.volume[i]*x.volume,drive.pitch[i]))active[size++]=i;
            }
        }
        double sample(double cabin){
            if(size==0)return 0;
            double dry=0,clip=0,paired=0;
            for(int j=0;j<size;j++){
                int i=active[j];double s=tracks[i].read();
                if(i==Drive.RECORD)clip=s;else if(tracks[i].inside!=null)paired+=s+cabin*(tracks[i].lastInside-s);else dry+=s;
            }
            double out=paired+dry+cabin*(.86*wall.run(dry)-.86*dry);
            return 2*out+clip+cabin*(recorded.run(clip)-clip);
        }
    }
}
