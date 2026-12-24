package jp.rtmvvvf;
import java.awt.*;
import java.awt.event.*;
import javax.swing.*;
import static jp.rtmvvvf.Config.*;

/** Reversible view. Plot coordinates always increase in the direction of travel. */
final class PatternPlot extends JPanel {
    final Schedule s;
    double lo=0,hi=0,maxHz;
    int boundary=-1,endpoint=-1;
    boolean leftEnd,drag;
    Stage[] preview;
    static final int X=53,Y=24,B=23;
    int bottom(){return getHeight()-B;}
    int width(){return Math.max(1,getWidth()-X-17);}
    double top(){return Math.min(400,Math.max(10,Math.max(s.owner.p().autoTop,s.data()[s.data().length-1].from*1.1)));}
    double high(){return hi>lo?hi:top();}
    int x(double v){return X+(int)Math.round((s.dir>0?v-lo:high()-v)/(high()-lo)*width());}
    int y(double hz){return bottom()-(int)Math.round((bottom()-Y)*hz/Math.max(1,maxHz));}
    double velocity(int x){double r=Dsp.clamp((x-X)/(double)width(),0,1);return lo+(high()-lo)*(s.dir>0?r:1-r);}
    double hz(int y){return Math.max(30,Math.min(12000,(bottom()-y)*maxHz/Math.max(1,bottom()-Y)));}
    void reset(){lo=hi=0;preview=null;boundary=endpoint=-1;repaint();}
    int near(int z){int found=-1,d=8;for(int i=1;i<s.data().length;i++){int gap=Math.abs(x(s.data()[i].from)-z);if(gap<d){found=i;d=gap;}}return found;}
    int handle(int z,int h){
        if(h<Y-6)return -1;
        Stage[] a=s.data();
        for(int i=0;i+1<a.length;i++)if(a[i].mode==0){
            if(Math.abs(z-x(a[i].from))<=6&&Math.abs(h-y(a[i].hzA))<=6){leftEnd=true;return i;}
            if(Math.abs(z-x(a[i+1].from))<=6&&Math.abs(h-y(a[i].hzB))<=6){leftEnd=false;return i;}
        }return -1;
    }
    PatternPlot(Schedule page){
        s=page;setPreferredSize(new Dimension(740,151));setToolTipText("速度の境界を左右、白い点を上下にドラッグ。Shiftで微調整");
        MouseAdapter mouse=new MouseAdapter(){
            public void mousePressed(MouseEvent e){
                if(!s.finish())return;
                double v=velocity(e.getX());int k=near(e.getX());
                if(SwingUtilities.isRightMouseButton(e)){
                    s.owner.audition(s.dir,s.dir>0?v:0,s.dir>0?Math.max(v,top()):v,false);return;
                }
                if(!SwingUtilities.isLeftMouseButton(e))return;
                int h=handle(e.getX(),e.getY());
                if(e.getClickCount()==2&&k>0){
                    String value=JOptionPane.showInputDialog(s,"切替速度  km/h",Schedule.fmt(s.data()[k].from));
                    if(value!=null)try{s.setBoundary(k,Double.parseDouble(value.trim()));}catch(Exception ex){s.error(ex);}
                    return;
                }
                int i=h>=0?h:k>0?(s.dir>0?k-1:k):s.owner.p().index(v,s.dir);
                s.select(s.idx(i),h>=0?s.col(leftEnd?Schedule.HZA:Schedule.HZB):Schedule.END);
                endpoint=h;boundary=h>=0?-1:k;drag=false;
                if(k>=0||h>=0)preview=copy(s.data());
            }
            public void mouseMoved(MouseEvent e){
                int z=e.getX(),h=e.getY();double v=velocity(z);
                setCursor(Cursor.getPredefinedCursor(handle(z,h)>=0?Cursor.N_RESIZE_CURSOR:near(z)>0?Cursor.E_RESIZE_CURSOR:Cursor.CROSSHAIR_CURSOR));
                s.report(String.format(java.util.Locale.ROOT," %.2f km/h     %s     搬送波 %.1f Hz     出力 %.2f Hz     ｜    右クリックでここから試聴",v,Schedule.modeName(s.owner.p().at(v,s.dir)),s.owner.p().carrierDisplay(v,s.dir),s.owner.p().freq(v,s.dir>0?5:-7)));
            }
            public void mouseExited(MouseEvent e){if(preview==null)s.report(s.note);}
            public void mouseDragged(MouseEvent e){
                if(preview==null)return;
                drag=true;
                if(endpoint>=0){
                    double q=e.isShiftDown()?10:1,v=Math.round(hz(e.getY())*q)/q;
                    if(leftEnd)preview[endpoint].hzA=v;else preview[endpoint].hzB=v;
                    s.report("キャリア  "+Schedule.fmt(v)+" Hz");
                }else{
                    double q=e.isShiftDown()?100:10,v=Math.round(velocity(e.getX())*q)/q;
                    double min=preview[boundary-1].from,max=boundary+1==preview.length?400.001:preview[boundary+1].from;
                    if(v>min&&v<max)preview[boundary].from=v;
                    s.report("切替速度  "+Schedule.fmt(preview[boundary].from)+" km/h");
                }
                repaint();
            }
            public void mouseReleased(MouseEvent e){
                Stage[] a=preview;preview=null;boundary=endpoint=-1;
                if(drag&&a!=null)try{s.commit(a);}catch(Exception ex){s.error(ex);}
                drag=false;repaint();
            }
            public void mouseWheelMoved(MouseWheelEvent e){
                double span=high()-lo,v=velocity(e.getX()),size=Math.max(1,Math.min(top(),span*Math.pow(1.22,e.getPreciseWheelRotation())));
                lo=Dsp.clamp(v-(v-lo)/span*size,0,top()-size);hi=lo+size;repaint();
            }
        };
        addMouseListener(mouse);addMouseMotionListener(mouse);addMouseWheelListener(mouse);
    }
    protected void paintComponent(Graphics g0){
        super.paintComponent(g0);
        Graphics2D g=(Graphics2D)g0.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(s.owner.ink);g.fillRect(0,0,getWidth(),getHeight());
        Stage[] a=preview==null?s.data():preview;Profile p=s.owner.p();int n=s.dir>0?5:-7;
        if(preview==null){
            maxHz=400;
            for(int i=0;i+1<a.length;i++){
                Stage t=a[i];if(a[i+1].from<lo||t.from>high())continue;
                maxHz=Math.max(maxHz,t.mode==0?Math.max(t.hzA+t.spread,t.hzB+t.widthB()):(t.mode>1?t.mode:Config.h3(t.mode)||t.mode==WIDE?3:1)*p.freq(Math.min(high(),a[i+1].from),n));
            }
            maxHz=Math.ceil(maxHz/100)*100;
        }
        int bottom=bottom();g.setFont(getFont().deriveFont(12f));
        g.setColor(new Color(63,98,113));for(int j=0;j<3;j++){int h=y(j*.5*maxHz);g.drawLine(X,h,X+width(),h);}
        g.setColor(Color.WHITE);g.drawString("Hz",10,15);g.drawString(String.valueOf((int)maxHz),5,Y+5);g.drawString("km/h",6,getHeight()-6);
        g.clipRect(X-5,0,width()+15,getHeight());
        int last=-1000;
        for(int r=0;r<a.length;r++){
            int i=s.idx(r);Stage t=a[i];double stop=i+1<a.length?a[i+1].from:Math.max(high(),t.from);
            if(stop<lo||t.from>high())continue;
            int x0=x(t.from),x1=x(stop),l=Math.min(x0,x1),u=Math.max(x0,x1);
            if(s.table.isRowSelected(r)){g.setColor(new Color(79,202,173,48));g.fillRect(l,0,u-l,bottom);}
            g.setColor(new Color(121,162,175));g.drawLine(x0,0,x0,bottom);
            int start=Math.max(l,X),end=Math.min(u,X+width());
            String label=Schedule.modeName(t);g.setColor(Color.WHITE);
            if(end-start>g.getFontMetrics().stringWidth(label)+6)g.drawString(label,start+4,16);
            int k=s.boundary(r,false);
            if(l>=X&&l>last+38){g.drawString(k==a.length?Schedule.fmt(Math.round(high()*10)/10.):Schedule.fmt(Math.round(a[k].from*100)/100.),l,getHeight()-5);last=l;}
            if(i+1==a.length)continue;
            int old=0;
            for(int z=start;z<=end;z++){
                double v=velocity(z),q=Dsp.clamp((v-t.from)/(stop-t.from),0,1);
                q+=q*(1-q)*t.bend;
                double f=t.mode==0?t.hzA+(t.hzB-t.hzA)*q:(t.mode>1?t.mode:Config.h3(t.mode)||t.mode==WIDE?3:1)*p.freq(v,n);
                int h=y(f);
                if(t.mode==0&&t.width(q)>0){g.setColor(new Color(87,195,242,85));g.drawLine(z,y(f+t.width(q)),z,y(f-t.width(q)));}
                g.setColor(s.owner.mint);if(z>start){g.drawLine(z-1,old,z,h);g.drawLine(z-1,old+1,z,h+1);}old=h;
            }
            if(t.mode==0){g.setColor(Color.WHITE);g.fillOval(x0-4,y(t.hzA)-4,9,9);g.fillOval(x1-4,y(t.hzB)-4,9,9);}
        }
        if(last<X+width()-39){String label=Schedule.fmt(Math.round(velocity(X+width())*10)/10.);g.drawString(label,X+width()-g.getFontMetrics().stringWidth(label),getHeight()-5);}
        g.setColor(new Color(255,185,80));int marker=x(s.owner.velocity);g.drawLine(marker,1,marker,bottom);
        g.dispose();
    }
}
