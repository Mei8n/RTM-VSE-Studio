package jp.rtmvvvf;
import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.util.Locale;
import javax.imageio.ImageIO;
import javax.swing.*;

final class Monitor extends JPanel {
    final Dsp.Trace trace=new Dsp.Trace();
    final Color bg=new Color(10,15,21),tile=new Color(22,30,40),grid=new Color(44,59,70),
        white=new Color(240,245,243),grey=new Color(158,179,189),lime=new Color(174,245,114),
        gold=new Color(255,186,91),blue=new Color(92,213,245);
    final BufferedImage face,hand;
    final Spectrum spectrum=new Spectrum();
    String name="GTO-45";double speed;int notch;boolean inside,run;
    Config.Profile profile;
    int view;
    boolean mirrored;
    int lastEnd=-1;
    Monitor(){
        setBackground(bg);
        try{
            BufferedImage source=ImageIO.read(getClass().getResource("/gauges/hitachi-speedo-120kmh.png"));
            face=new BufferedImage(800,800,BufferedImage.TYPE_INT_ARGB);
            Graphics2D g=face.createGraphics();quality(g);
            g.drawImage(source.getScaledInstance(800,800,Image.SCALE_AREA_AVERAGING),0,0,null);g.dispose();
            hand=ImageIO.read(getClass().getResource("/gauges/toyo-analog-needle.png"));
        }catch(Exception e){throw new IllegalStateException(e);}
        setToolTipText("上段をクリックで相電圧・線間電圧・合成出力・モーター・VVVFを切替 ／ F11 またはダブルクリックで全画面");
    }
    // Render another view from the same trace, keeping this card mounted.
    JPanel mirror(){
        JPanel panel=new JPanel(){
            protected void paintComponent(Graphics g){
                super.paintComponent(g);drawFrame(g,getWidth(),getHeight());
            }
        };
        panel.setBackground(bg);
        return panel;
    }
    void update(Config.Profile p,String key,double v,int n,boolean in,boolean playing){
        profile=p;name=key;speed=v;notch=n;inside=in;run=playing;
        int end=trace.end;
        if(run && end!=lastEnd){spectrum.push(trace,end);lastEnd=end;}
        if(!mirrored)repaint();
    }
    static String dec(double d){return String.format(Locale.ROOT,"%.1f",d);}
    static void quality(Graphics2D g){
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BILINEAR);
    }
    void label(Graphics2D g,String s,int x,int y,int sz,Color c,int align){
        g.setColor(c);g.setFont(new Font("Dialog",sz>=21?Font.BOLD:Font.PLAIN,sz));
        g.drawString(s,x-g.getFontMetrics().stringWidth(s)*align/2,y);
    }
    void rect(Graphics2D g,int x,int y,int w,int h,Color c){g.setColor(c);g.fillRoundRect(x,y,w,h,9,9);}
    void dial(Graphics2D g){
        int limit=profile.autoTop>120||speed>120?160:120;
        if(limit==120)g.drawImage(face,28,352,282,282,null);
        else{
            g.setColor(tile);g.fillOval(28,352,282,282);
            for(int mark=0;mark<=160;mark+=2){
                double angle=Math.toRadians((mark-80)*115./80),dx=Math.sin(angle),dy=-Math.cos(angle);
                int r=mark%10==0?117:126;
                g.setColor(mark>130?gold:mark%10==0?white:grey);
                g.drawLine(169+(int)(r*dx),493+(int)(r*dy),169+(int)(134*dx),493+(int)(134*dy));
                if(mark%20==0)label(g,""+mark,169+(int)(99*dx),500+(int)(99*dy),18,white,1);
            }
            label(g,"km/h",169,576,19,grey,1);
        }
        AffineTransform save=g.getTransform();g.translate(169,493);g.rotate(Math.toRadians((Math.min(limit,speed)*2/limit-1)*115));
        g.setColor(new Color(13,18,23));g.fillPolygon(new int[]{-8,-6,0,6,8},new int[]{5,-97,-134,-97,5},5);
        g.drawImage(hand,-27,-132,54,134,null);
        g.fillOval(-16,-16,32,32);g.setColor(white);g.fillOval(-9,-9,18,18);g.setTransform(save);
    }
    void field(Graphics2D g,int x,int w,String key,String val,Color fg,Color back){
        rect(g,x,254,w,79,back);
        label(g,key,x+w/2,279,16,fg==white?grey:fg,1);label(g,val,x+w/2,318,29,fg,1);
    }
    // Rasterise one vertical envelope per screen column. Never build a
    // 10k-segment anti-aliased polygon or drop a subpixel PWM pulse.
    final BufferedImage strip=new BufferedImage(1101,129,BufferedImage.TYPE_INT_ARGB);
    final int[] pixels=((java.awt.image.DataBufferInt)strip.getRaster().getDataBuffer()).getData();
    void raster(float[] src,int start,int count,double scale,int rgb,int columns){
        java.util.Arrays.fill(pixels,0);
        int previous=64,offset=0;
        for(int x=0;x<columns;x++){
            int end=(x+1)*count/columns;
            int first=64-(int)Math.round(scale*src[(start+offset)&Dsp.Trace.MASK]);
            int lo=first,hi=first,last=first;
            if(x>0){
                lo=Math.min(lo,previous);hi=Math.max(hi,previous);
            }
            while(offset<end){
                last=64-(int)Math.round(scale*src[(start+offset++)&Dsp.Trace.MASK]);
                lo=Math.min(lo,last);hi=Math.max(hi,last);
            }
            previous=last;
            for(int y=Math.max(0,lo);y<=Math.min(128,hi);y++)pixels[y*1101+x]=rgb;
        }
    }
    void scope(Graphics2D g){
        int end=trace.end;
        double hz=trace.hz;
        boolean lock=hz>=9&&view<2;
        int count=lock?Math.min(11800,(int)(96000./hz)):view>=2?1680:2880;
        double phase=trace.angle+(view==1?Dsp.TAU/12:0);
        if(phase>=Dsp.TAU)phase-=Dsp.TAU;
        int start=end-count-(lock?(int)(phase*48000/(Dsp.TAU*hz)):0);
        float[] a=view==0?trace.phase:view==1?trace.line:view==3?trace.motor:view==4?trace.pwm:trace.pcm;
        rect(g,28,53,1144,189,tile);
        g.setColor(grid);
        for(int x=50;x<=1150;x+=55)g.drawLine(x,97,x,229);
        for(int y=99;y<=227;y+=32)g.drawLine(50,y,1150,y);
        label(g,new String[]{"U 相電圧","U − V  線間電圧","合成出力  /  L","モーター  /  空間処理前","VVVF  /  空間処理前"}[view],50,81,19,white,0);
        label(g,(lock?"2 cycles    ":"")+dec(count/48.)+" ms",1150,81,17,grey,2);
        int columns=Math.max(2,Math.min(1101,(int)Math.ceil(1100*g.getTransform().getScaleX())));
        double scale=62;
        if(view>=2){
            double max=.04;for(int i=0;i<count;i++)max=Math.max(max,Math.abs(a[(start+i)&Dsp.Trace.MASK]));
            scale/=max;
        }
        Color color=view>=2?blue:lime;
        if(run){
            raster(a,start,count,scale,color.getRGB(),columns);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            g.drawImage(strip,50,99,1151,228,0,0,columns,129,null);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        }else{g.setColor(color);g.drawLine(50,163,1150,163);}
    }
    protected void paintComponent(Graphics g0){
        super.paintComponent(g0);drawFrame(g0,getWidth(),getHeight());
    }
    void drawFrame(Graphics g0,int width,int height){
        if(profile==null||width<=0||height<=0)return;
        Graphics2D g=(Graphics2D)g0.create();quality(g);
        double k=Math.min(width/1200.,height/675.);
        g.translate((width-1200*k)/2,(height-675*k)/2);g.scale(k,k);
        Color active=notch==0?white:notch>0?lime:gold;
        label(g,"VVVF   /   "+(name.length()>24?name.substring(0,24):name),28,35,23,white,0);
        label(g,inside?"車内":"車外",977,34,18,grey,2);
        g.setColor(run?active:grey);g.fillOval(1010,21,12,12);
        label(g,run?(notch>0?"力行":notch==0?"惰行":profile.fullElectric?"全電気制動":"制動"):"停止中",1171,35,21,run?active:grey,2);
        if(profile.injection(speed,notch)>0)label(g,"HFI   "+dec(profile.hfiHz)+" Hz",830,34,19,blue,2);
        if(profile.motorOn())label(g,(profile.baked()?profile.loops.name:profile.motorName())+"   "+Math.round(60*profile.shaft(speed))+" rpm",612,34,18,blue,1);
        scope(g);
        int m=profile.pulses(speed,notch);
        boolean one=Config.one(m)&&notch!=0;
        String mode=notch==0?"惰行":m==-1?(profile.motorOn()?"モーター":"OGG"):one&&Orders.available(profile)?"1 P  /  次数":one?(profile.motorOn()?"1 P  /  駆動音":"1 P   /   消音"):profile.level(speed,notch)<=0?"電制切":"";
        if(m==Config.H1&&notch!=0)mode="1 P  /  可変";
        if(mode.isEmpty())mode=m==0?(profile.dipEnabled(notch)?profile.phaseName(speed,notch):"非同期"):m==Config.WIDE?"広域 3 P":Config.h3(m)?(m==Config.H3?"日立 3 P":"日立 3 P・時"):"同期 "+m+" P";
        if(profile.stopWeight(speed,notch)>0&&speed>0)mode="停止制御";
        double spread=profile.spread(speed,notch);
        double f=run?trace.hz:profile.freq(speed,notch),fc=run?trace.fc:profile.carrierDisplay(speed,notch);
        if(!profile.pwmEnabled)mode=profile.motorOn()?"駆動音":"PWM OFF";
        field(g,28,224,"制御モード",mode,bg,active);
        field(g,262,222,"基本波",!profile.pwmEnabled?"—":dec(f)+" Hz",white,tile);
        field(g,494,234,"キャリア",!profile.pwmEnabled||fc==0||notch==0?"—":dec(fc)+" Hz",white,tile);
        field(g,738,198,"電圧指令",!profile.pwmEnabled||notch==0||m==-1?"—":dec(100*(run?trace.m:profile.interpolate(speed,notch,true)))+" %",white,tile);
        field(g,946,226,"拡散幅",profile.pwmEnabled&&m==0&&notch!=0&&spread>0?"±"+dec(spread)+" Hz":"—",white,tile);
        dial(g);
        rect(g,328,352,212,136,tile);
        label(g,"速 度",434,383,17,grey,1);
        label(g,dec(speed),434,442,51,speed>120?gold:white,1);
        label(g,"km/h",434,474,18,grey,1);
        rect(g,328,499,212,135,tile);
        label(g,"ノッチ",434,531,17,grey,1);
        label(g,notch>0?"P"+notch:notch==0?"N":notch<-7?"EB":"B"+(-notch),434,587,46,active,1);
        for(int i=-8;i<=5;i++)rect(g,346+(i+8)*13,601,10,17,(i==0||i*notch>0&&Math.abs(i)<=Math.abs(notch))?active:grid);
        rect(g,556,352,616,282,tile);
        label(g,"音響出力   /   スペクトログラム",578,384,18,white,0);
        label(g,"0 – 6 kHz",1151,384,16,grey,2);
        spectrum.draw(g);
        label(g,"RTM-VSE   /   STUDIO    0.10.2-fix1",28,662,15,grey,0);
        label(g,"Gauge artwork    BVE Workshop    /    CC BY-NC 2.1 JP",1172,662,15,grey,2);
        g.dispose();
    }
    // 2048-point Hann-window FFT of the rendered left channel.
    static final class Spectrum {
        static final int B=2048,H=257,W=576;
        final double[] re=new double[B],im=new double[B],hann=new double[B];
        final BufferedImage img=new BufferedImage(W,H,BufferedImage.TYPE_INT_RGB);
        int head;
        Spectrum(){for(int j=0;j<B;j++)hann[j]=.5-.5*Math.cos(Dsp.TAU*j/B);}
        void push(Dsp.Trace t,int pos){
            for(int i=0;i<B;i++){
                int j=Integer.reverse(i)>>>21;
                re[j]=hann[i]*t.pcm[(pos-B+i)&Dsp.Trace.MASK];im[j]=0;
            }
            for(int n=2;n<=B;n<<=1){
                double c=Math.cos(Dsp.TAU/n),s=-Math.sin(Dsp.TAU/n);
                for(int base=0;base<B;base+=n){
                    double a=1,b=0;
                    for(int j=base;j<base+n/2;j++){
                        int k=j+n/2;
                        double x=a*re[k]-b*im[k],y=b*re[k]+a*im[k];
                        re[k]=re[j]-x;im[k]=im[j]-y;re[j]+=x;im[j]+=y;
                        double next=a*c-b*s;b=a*s+b*c;a=next;
                    }
                }
            }
            for(int i=0;i<H;i++){
                double db=10*Math.log10(1e-12+(re[i]*re[i]+im[i]*im[i])/(512.*512));
                double v=Dsp.clamp((db+84)/66,0,1);
                int r=(int)(8+247*Math.pow(v,3)),g=(int)(15+230*Math.pow(v,1.4)),b=(int)(23+130*Math.sin(v*Math.PI*.92));
                img.setRGB(head,H-1-i,(r<<16)|(g<<8)|b);
            }
            head=(head+1)%W;
        }
        void draw(Graphics2D g){
            int x=623,y=406,w=526,h=205,z=w*(W-head)/W;
            g.drawImage(img,x,y,x+z,y+h,head,0,W,H,null);
            if(head>0)g.drawImage(img,x+z,y,x+w,y+h,0,0,head,H,null);
            g.setFont(new Font("Dialog",Font.PLAIN,15));g.setStroke(new BasicStroke(1));
            for(int i=0;i<=6;i++){
                int py=y+h-h*i/6;g.setColor(new Color(159,181,194));
                g.drawString(i==0?"0":i+"k",584,py+5);g.setColor(new Color(130,165,183,60));g.drawLine(x,py,x+w,py);
            }
        }
    }
}
