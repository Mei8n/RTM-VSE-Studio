package jp.rtmvvvf;
import java.awt.*;
import javax.swing.*;
import java.util.*;
import static jp.rtmvvvf.Config.*;

final class Easy extends JPanel {
    final Studio app;
    final JComboBox<String> sound=new JComboBox<>(new String[]{"低い音から上昇","一定の高さ","一度下がって上昇（墜落）","高めの音＋ランダム変調","223系 日立 500 → 1000 Hz","223系 三菱 220 → 1315 Hz"});
    final JComboBox<String> sync=new JComboBox<>(new String[]{"9 → 5 → 3 → 1","広域 3P（2レベル）→ 1P","45 → 27 → 15 → 9 → 5 → 3 → 1","すぐに 1 パルス","日立 3P（3レベル）→ 可変 1P → 1P","日立 3P（時間固定）→ 1P"});
    final JComboBox<String> target=new JComboBox<>(new String[]{"力行と制動","力行だけ","制動だけ"});
    final JTextField start=new JTextField(),end=new JTextField(),valley=new JTextField(),cut=new JTextField(),off=new JTextField(),spread=new JTextField();
    final JLabel tip=new JLabel("  下の設定は「適用」で反映されます。");
    final JButton undo=new JButton("元に戻す");
    Profile changed;Stage[] a,b;boolean oldSync,oldPwm,oldDip,oldLevel;int oldMP,oldMB;
    final JLabel hint=new JLabel();
    void updateHint(){
        if(sound.getSelectedIndex()==5){
            hint.setText("  三菱は非同期から直接 1P。制動は別の曲線です。");return;
        }
        hint.setText(sound.getSelectedIndex()==4&&sync.getSelectedIndex()>=4&&target.getSelectedIndex()==0?
            "  速度は力行側。制動側は動画の周波数比で自動調整。":"  制動は高速側から逆にたどります。");
    }
    void defaultsForH3(){
        Stage[] rows=Hitachi.schedule(app.p(),target.getSelectedIndex()==2?-7:5);
        cut.setText(Schedule.text(Math.round(rows[3].from*1000)/1000.));
        off.setText(Schedule.text(Math.round(rows[4].from*1000)/1000.));
    }
    static double val(JTextField t,double min,double max){
        try{double x=Double.parseDouble(t.getText().trim());checkRange(x,min,max);return x;}
        catch(Exception e){t.requestFocusInWindow();t.selectAll();throw new IllegalArgumentException("入力できる範囲は "+Schedule.text(min)+" ～ "+Schedule.text(max)+" です");}
    }
    void line(JPanel panel,String title,JComponent widget){
        JPanel row=new JPanel(new BorderLayout(6,0));JLabel l=new JLabel(" "+title);l.setPreferredSize(new Dimension(161,24));
        row.add(l,"West");row.add(widget);panel.add(row);
    }
    void preset(){
        int i=sound.getSelectedIndex();
        start.setText(new String[]{"250","360","1050","1400","500","220"}[i]);
        end.setText(new String[]{"405","360","1500","1150","1000","1315"}[i]);valley.setText("535");
        end.setEnabled(i!=1);valley.setEnabled(i==2);
        cut.setText(i==2?"28":"25");off.setText("60");spread.setText(new String[]{"0","0","14","55","0","0"}[i]);
        sync.setEnabled(i!=5);sync.setSelectedIndex(i==5?3:i==4?4:i==2?1:0);
        if(i==5)defaultsForM();if(i==4)defaultsForH3();updateHint();
    }
    void defaultsForM(){
        int n=target.getSelectedIndex()==2?-7:5;
        start.setText(n<0?"250":"220");
        cut.setText(Schedule.text(Math.round(Hitachi.km(app.p(),n,n>0?57.6:62)*1000)/1000.));
    }
    Stage[] generate(int dir){
        int i=sound.getSelectedIndex(),mode=sync.getSelectedIndex();
        double lo=val(start,30,12000),hi=i==1?lo:val(end,30,12000),dip=i==2?val(valley,30,12000):lo;
        double at=val(cut,.1,400),last=mode==3?at:val(off,.2,400);
        if(mode!=3&&last<=at)throw new IllegalArgumentException("終了速度を切替速度より大きくしてください");
        double noise=val(spread,0,5000);
        if(noise>=Math.min(dip,Math.min(lo,hi)))throw new IllegalArgumentException("揺れ幅は最低音より小さくしてください");
        ArrayList<Stage> s=new ArrayList<>();
        if(i==5){
            Stage[] rows=Mitsubishi.rows(app.p(),dir);
            double base=dir>0?220:250;
            double left=dir<0&&target.getSelectedIndex()==0?lo*250/220:lo;
            double scale=at/(target.getSelectedIndex()==0?Hitachi.km(app.p(),5,57.6):rows[rows.length-1].from);
            for(Stage row:rows){
                row.from*=scale;if(row.mode!=0)continue;
                row.hzA=left+(hi-left)*(row.hzA-base)/(1315-base);
                row.hzB=left+(hi-left)*(row.hzB-base)/(1315-base);
                row.spread=noise;
            }
            Profile.validate(rows);return rows;
        }
        if(i==4&&mode>=4){
            Stage[] rows=Hitachi.schedule(app.p(),dir);
            Stage[] ref=target.getSelectedIndex()==0?Hitachi.schedule(app.p(),5):rows;
            double scale=at/ref[3].from, length=(last-at)/(ref[4].from-ref[3].from);
            double h3Start=rows[3].from;
            for(int j=0;j<rows.length;j++){
                rows[j].from=j<=3?rows[j].from*scale:h3Start*scale+(rows[j].from-h3Start)*length;
                if(j<3){rows[j].hzA=j==2?hi:lo;rows[j].hzB=j==0?lo:hi;rows[j].spread=noise;}
            }
            if(mode==5)rows[3].mode=H3T;
            Profile.validate(rows);return rows;
        }else if(i==4){
            s.add(async(0,lo,lo,noise,.03,.34));s.add(async(.45*at,lo,hi,noise,.34,.48));
            s.add(async(.64*at,hi,hi,noise,.48,mode==3?1:.76));
        }else if(i==2){
            s.add(async(0,lo,lo,noise,.10,.20));s.add(async(at*.18,lo,dip,noise,.20,.45));
            s.add(async(at*.57,dip,dip,noise,.45,.62));s.add(async(at*.86,dip,hi,noise,.62,.77));
        }else s.add(async(0,lo,hi,noise,.10,mode==3?1:.76));
        if(mode>=4){
            s.add(new Stage(at,mode==4?H3:H3T,.84,s.get(s.size()-1).mB,.95));
            s.add(new Stage(last,H1,0,.95,.999));
            s.add(new Stage(last+.245*(last-at),1,0,.999,.999));
            Stage[] rows=s.toArray(new Stage[0]);Profile.validate(rows);return rows;
        }
        int[] pulses=new int[][]{{9,5,3},{WIDE},{45,27,15,9,5,3},{}}[mode];
        double[] weights={0,.07,.18,.36,.55,.76,1};
        for(int j=0;j<pulses.length;j++){
            double u=mode==2?weights[j]:(double)j/pulses.length;
            double v=mode==2?weights[j+1]:(double)(j+1)/pulses.length;
            s.add(new Stage(at+(last-at)*u,pulses[j],.86-.26*u,.76+.23*u,.76+.23*v));
        }
        s.add(off(last));Stage[] rows=s.toArray(new Stage[0]);Profile.validate(rows);return rows;
    }
    void apply(){
        Profile p=app.p();
        Stage[] power=target.getSelectedIndex()!=2?generate(5):null;
        Stage[] brake=target.getSelectedIndex()!=1?generate(-7):null;
        oldMP=p.mitsuPower;oldMB=p.mitsuBrake;
        oldDip=p.dipolar;oldLevel=p.threeLevel;
        changed=p;a=copy(p.power);b=copy(p.brake);oldSync=p.sync;oldPwm=p.pwmEnabled;
        if(power!=null)for(Stage r:power)r.automatic();
        if(brake!=null)for(Stage r:brake)r.automatic();
        if(power!=null)p.power=power;
        if(brake!=null)p.brake=brake;
        boolean mits=sound.getSelectedIndex()==5;
        if(power!=null)p.mitsuPower=mits?1:0;
        if(brake!=null)p.mitsuBrake=mits?(Mitsubishi.M1.equals(app.cfg.defaultProfile)?2:1):0;
        if(sound.getSelectedIndex()>=4||sync.getSelectedIndex()>=4)p.threeLevel=true;
        if(sound.getSelectedIndex()==4)p.dipolar=true;
        else if(target.getSelectedIndex()==0)p.dipolar=false;
        p.sync=true;p.pwmEnabled=true;
        app.loadControls();app.refresh();undo.setEnabled(true);tip.setText("  反映しました。再生中も設定を変更できます。");
    }
    Easy(Studio studio){
        super(new GridLayout(1,2,12,0));app=studio;
        JPanel left=app.section("1   低速の音を作る（新規パターン）"),right=app.section("2   速度で音を切り替える");
        line(left,"音の変化",sound);line(left,"発進時の高さ  Hz",start);line(left,"途中の低い音  Hz",valley);
        line(left,"切替直前の高さ  Hz",end);line(left,"音の揺れ  ±Hz",spread);
        left.add(new JLabel("  高さはキャリア周波数。揺れ 0 でランダム変調なし。"));
        left.add(new JLabel("  電圧指令は速度に合わせて自動設定します。"));
        left.add(new JLabel("  細かく変えるときは力行・制動の表を使用します。"));
        line(right,"同期後の音",sync);line(right,"切替速度  km/h",cut);line(right,"PWM 音の終了  km/h",off);
        line(right,"設定する区間",target);
        right.add(hint);
        right.add(new JLabel("  選んだ区間の表を置き換えます。モーターはそのままです。"));
        JPanel buttons=Studio.row();JButton go=new JButton("適用"),test=new JButton("適用して発進");
        buttons.add(go);buttons.add(test);buttons.add(undo);right.add(buttons);right.add(tip);
        sync.addActionListener(e->{off.setEnabled(sync.getSelectedIndex()!=3);updateHint();});
        target.addActionListener(e->{if(sound.getSelectedIndex()==4)defaultsForH3();if(sound.getSelectedIndex()==5)defaultsForM();updateHint();});
        sound.addActionListener(e->preset());preset();undo.setEnabled(false);
        go.addActionListener(e->{try{apply();}catch(Exception err){tip.setText("  "+err.getMessage());}});
        test.addActionListener(e->{try{
            apply();app.cycle.setSelected(true);app.hold.setSelected(false);app.velocity=app.t=0;
            if(!app.playing)app.play.doClick(0);else app.refresh();
        }catch(Exception err){tip.setText("  "+err.getMessage());}});
        undo.addActionListener(e->{if(changed==app.p()){
            changed.power=a;changed.brake=b;changed.sync=oldSync;changed.pwmEnabled=oldPwm;changed.threeLevel=oldLevel;changed.dipolar=oldDip;changed.mitsuPower=oldMP;changed.mitsuBrake=oldMB;
            app.loadControls();app.refresh();tip.setText("  適用前のパターンに戻しました。");undo.setEnabled(false);
        }});
        app.loads.add(()->{if(app.p()!=changed){undo.setEnabled(false);tip.setText("  新しいパターンを作り、適用で反映します。");}});
        add(left);add(right);
    }
}
