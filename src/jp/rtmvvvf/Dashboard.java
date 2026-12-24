package jp.rtmvvvf;
import javax.swing.*;
import java.awt.*;
import java.util.Locale;
import java.util.function.*;
import static jp.rtmvvvf.Config.*;

final class Dashboard {
    static JPanel motion(Studio s){
        JPanel p=new JPanel(){
            protected void paintComponent(Graphics base){
                super.paintComponent(base); Profile a=s.p();if(a==null)return;
                Graphics2D g=(Graphics2D)base.create();g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
                int w=getWidth(),h=getHeight(),bottom=h-45;
                g.setColor(s.ink);g.fillRoundRect(0,0,w,h,18,18);
                g.setColor(Color.WHITE);g.setFont(getFont().deriveFont(Font.BOLD,16));g.drawString("自動走行   /   速度と経過時間",22,31);
                double max=Studio.top(a),secs=Math.max(1,Studio.duration(a));
                int x0=48+(int)((w-80)*a.standstill()/secs);
                int x1=48+(int)((w-80)*Studio.length(a)/secs),x2=48+(int)((w-80)*(Studio.length(a)+Studio.coast(a))/secs);
                g.setColor(new Color(71,99,111));for(int i=0;i<5;i++){int y=bottom-(bottom-70)*i/4;g.drawLine(48,y,w-32,y);}
                g.setColor(new Color(61,121,128));g.fillPolygon(new int[]{x0,x1,x2,w-32},new int[]{bottom,70,70,bottom},4);
                g.setColor(s.mint);g.setStroke(new BasicStroke(3));g.drawPolyline(new int[]{48,x0,x1,x2,w-32},new int[]{bottom,bottom,70,70,bottom},5);
                if(a.standstill()>0)g.drawString("発進前 "+Schedule.fmt(a.standstill())+" 秒",w-168,31);
                g.drawString(Schedule.fmt(max)+" km/h",52,61);
                g.setColor(Color.WHITE);g.setFont(getFont().deriveFont(13f));g.drawString("0 s",35,bottom+23);g.drawString(String.format(Locale.ROOT,"%.1f s",secs),w-80,bottom+23);
                g.drawString("力行",w/4,bottom-12);g.drawString("制動",3*w/4-20,bottom-12);g.dispose();
            }
        };p.setPreferredSize(new Dimension(460,310));return p;
    }
    static JPanel gears(Studio s){
        return new JPanel(){
            void wheel(Graphics2D g,int x,int y,int r,int teeth){
                g.setColor(new Color(39,102,115));g.fillOval(x-r,y-r,2*r,2*r);g.setColor(s.mint);
                for(int i=0;i<teeth;i++){
                    double t=i*Math.PI*2/teeth,dx=Math.sin(t),dy=Math.cos(t);
                    g.drawLine(x+(int)((r-4)*dx),y+(int)((r-4)*dy),x+(int)((r+2)*dx),y+(int)((r+2)*dy));
                }
                g.setColor(s.ink);g.fillOval(x-6,y-6,12,12);
            }
            protected void paintComponent(Graphics g0){
                super.paintComponent(g0);Graphics2D g=(Graphics2D)g0.create();Profile a=s.p();int y=getHeight()/2;
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
                g.setColor(s.ink);g.fillRoundRect(0,0,getWidth(),getHeight(),12,12);
                if(!a.direct())wheel(g,40,y,19,(int)a.teeth);
                wheel(g,103,y,40,a.direct()?0:(int)Math.round(a.teeth*a.ratio));
                g.setFont(getFont().deriveFont(Font.BOLD,17));g.setColor(Color.WHITE);
                g.drawString(a.direct()?"DDM    直接駆動":String.format(Locale.ROOT,"小歯車 %d 枚   /   減速比 %.4f",a.teeth,a.ratio),164,y-5);
                g.setFont(getFont().deriveFont(13f));g.setColor(s.mint);
                g.drawString(String.format(Locale.ROOT,"60 km/h 時     電動機 %.0f rpm     車輪 %.0f rpm",a.shaft(60)*60,a.shaft(60)*60/a.reduction()),164,y+23);
                g.dispose();
            }
            public Dimension getPreferredSize(){return new Dimension(470,100);}
        };
    }
    static void fader(Studio s,JPanel bank,String name,int max,DoubleSupplier read,DoubleConsumer write){
        JPanel strip=new JPanel(new BorderLayout(0,6));strip.setBackground(s.ink);strip.setBorder(BorderFactory.createEmptyBorder(10,6,10,6));
        JLabel label=new JLabel(name,JLabel.CENTER);label.setForeground(Color.WHITE);strip.add(label,"North");
        JSlider bar=new JSlider(JSlider.VERTICAL,0,max,0);bar.setOpaque(false);bar.setMajorTickSpacing(25);bar.setPaintTicks(true);
        JSpinner field=new JSpinner(new SpinnerNumberModel(0,0,max,1));
        boolean[] block={false};
        Runnable show=()->{block[0]=true;int x=(int)Math.round(read.getAsDouble()*100);bar.setValue(x);field.setValue(x);block[0]=false;};
        java.util.function.IntConsumer apply=x->{if(!block[0]&&!s.changing){write.accept(x*.01);show.run();s.snapshot();}};
        bar.addChangeListener(e->apply.accept(bar.getValue()));field.addChangeListener(e->apply.accept((Integer)field.getValue()));
        s.loads.add(show);s.liveLevels.add(show);strip.add(bar);strip.add(field,"South");bank.add(strip);
    }
    static JPanel mixer(Studio s,JPanel eq){
        JPanel out=new JPanel(new GridLayout(1,2,10,0)),mix=new JPanel(new BorderLayout()),bank=new JPanel(new GridLayout(1,3,3,0));
        fader(s,bank,"全体",100,()->s.cfg.master,v->s.cfg.master=v);
        fader(s,bank,"VVVF",300,()->s.p().pwmGain,v->s.p().pwmGain=v);
        fader(s,bank,"モーター",300,()->s.p().motorGain,v->s.p().motorGain=v);
        JButton standard=new JButton("標準音量に設定");
        standard.setToolTipText("全体 100%・VVVF 200%・モーター 200%・中高速 +65%");
        standard.addActionListener(e->{s.cfg.master=1;s.p().standardLevels();s.loadControls();});
        mix.add(bank);mix.add(standard,"South");out.add(mix);out.add(eq);return out;
    }
}
