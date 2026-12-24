package jp.rtmvvvf;
import java.awt.*;
import java.io.*;
import java.util.*;
import javax.sound.sampled.*;
import javax.swing.*;
import javax.swing.border.*;
import java.util.function.*;
import static jp.rtmvvvf.Dsp.*;

public final class Studio extends JPanel {
    final Config templates=Config.defaults();
    Config cfg=Project.blank();
    final ProjectBar projects=new ProjectBar(this);
    final Audio audio=new Audio();
    final Monitor monitor=new Monitor();
    final CardLayout cards=new CardLayout();
    final JPanel stage=new JPanel(cards);
    final JToggleButton visual=new JToggleButton("ビジュアライズ");
    JDialog screen;
    JPanel fullView;
    final javax.swing.Timer single=new javax.swing.Timer(400,e->{
        monitor.view=(monitor.view+1)%5;if(fullView!=null)fullView.repaint();else monitor.repaint();
    });
    void bindClicks(JPanel panel){
        panel.addMouseListener(new java.awt.event.MouseAdapter(){
            public void mouseClicked(java.awt.event.MouseEvent e){
                if(!SwingUtilities.isLeftMouseButton(e))return;
                if(e.getClickCount()==2){single.stop();fullscreen();return;}
                double scale=Math.min(panel.getWidth()/1200.,panel.getHeight()/675.);
                double y=(e.getY()-panel.getHeight()*.5)/scale+337.5;
                if(e.getClickCount()==1&&y>48&&y<250)single.restart();
            }
        });
    }
    void switchPlace(){if(cabin.isSelected())exterior.doClick(0);else cabin.doClick(0);}
    void updatePlace(){

        refresh();
    }
    void showMonitor(boolean on){
        single.stop();visual.setSelected(on);
        cards.show(stage,on?"scope":"editor");
        audio.trace=on?monitor.trace:null;if(on){monitor.setFocusable(true);monitor.requestFocusInWindow();}
        refresh();
    }
    void fullscreen(){
        if(screen!=null){
            screen.dispose();screen=null;fullView=null;monitor.mirrored=false;showMonitor(true);
            stage.revalidate();stage.repaint();SwingUtilities.getWindowAncestor(this).requestFocus();monitor.requestFocusInWindow();return;
        }
        showMonitor(true);
        screen=new JDialog(SwingUtilities.getWindowAncestor(this));
        screen.setUndecorated(true);
        screen.setBounds(getGraphicsConfiguration().getBounds());
        monitor.mirrored=true;fullView=monitor.mirror();bindClicks(fullView);screen.setContentPane(fullView);screen.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
        screen.addWindowListener(new java.awt.event.WindowAdapter(){
            public void windowClosing(java.awt.event.WindowEvent e){fullscreen();}
        });
        JRootPane root=screen.getRootPane();
        for(String key:new String[]{"ESCAPE","F11"})root.registerKeyboardAction(e->fullscreen(),KeyStroke.getKeyStroke(key),JComponent.WHEN_IN_FOCUSED_WINDOW);
        root.registerKeyboardAction(e->play.doClick(),KeyStroke.getKeyStroke("SPACE"),JComponent.WHEN_IN_FOCUSED_WINDOW);
        root.registerKeyboardAction(e->switchPlace(),KeyStroke.getKeyStroke("C"),JComponent.WHEN_IN_FOCUSED_WINDOW);
        screen.setVisible(true);fullView.requestFocusInWindow();fullView.repaint();
    }
    final JComboBox<String> profile=new JComboBox<String>();
    final JComboBox<String> notch=new JComboBox<String>(new String[]{"P5","P4","P3","P2","P1","N","B1","B2","B3","B4","B5","B6","B7","EB"});
    final JCheckBox sync=new JCheckBox("同期PWM"),full=new JCheckBox("全電気ブレーキ"),
        one=new JCheckBox("自動で1Pまで"),hold=new JCheckBox("速度固定"),
        cycle=new JCheckBox("自動走行",true);
    final JRadioButton cabin=new JRadioButton("車内",true),exterior=new JRadioButton("車外");
    final JCheckBox stopTone=new JCheckBox("停止直前にキャリアを切り替える");
    final JButton play=new JButton("再生"),wav=new JButton("走行 WAV");
    final JLabel badge=new JLabel(),meter=new JLabel(),state=new JLabel("停止中");
    final JSlider speed=new JSlider(0,1100,0);
    final JTextField number=new JTextField("0",6);
    final java.util.List<Runnable> loads=new ArrayList<Runnable>();
    final Color ink=new Color(22,49,65),mint=new Color(136,244,202);
    boolean changing,playing,updating;
    double t,velocity;
    long last;
    Config.Profile current;
    final Schedule power=new Schedule(this,1),brake=new Schedule(this,-1);
    final JTabbedPane tabs=new JTabbedPane();
    final javax.swing.Timer clock=new javax.swing.Timer(25,e->refresh());
    static JPanel row(){return new JPanel(new FlowLayout(FlowLayout.LEFT,7,3));}
    JPanel section(String title) {
        JPanel p=new JPanel(new GridLayout(0,1,0,3));
        p.setBorder(BorderFactory.createTitledBorder(new LineBorder(new Color(168,182,188)),title,0,0,getFont().deriveFont(Font.BOLD,14f),ink));
        return p;
    }
    void slider(JPanel parent,String name,double min,double max,String unit,DoubleSupplier get,DoubleConsumer set){
        JPanel panel=new JPanel(new BorderLayout(5,0));
        JLabel left=new JLabel(name),label=new JLabel(unit);
        left.setPreferredSize(new Dimension(114,26));label.setPreferredSize(new Dimension(51,26));
        JSlider bar=new JSlider(0,1000);bar.setPreferredSize(new Dimension(140,26));
        JTextField box=new JTextField(6);box.setHorizontalAlignment(JTextField.RIGHT);
        box.setToolTipText(Schedule.text(min)+" ～ "+Schedule.text(max));
        JPanel edit=new JPanel(new BorderLayout(4,0));edit.add(box);edit.add(label,"East");
        panel.add(left,"West");panel.add(bar);panel.add(edit,"East");parent.add(panel);
        boolean geared=Arrays.asList("歯車比","すべり上限","極数","小歯車の歯数","噛み合い","歯車音","通風音","ファン羽根数",
            "唸りの次数","唸りの強さ","高音の次数","高音の強さ","高音の開始","個体差","負荷変化の音").contains(name);
        if(geared)loads.add(()->{for(Component c:new Component[]{bar,box,left,label})c.setEnabled(!p().direct());});
        Runnable show=()->{
            double v=get.getAsDouble();
            bar.setValue((int)Math.round(1000*(v-min)/(max-min)));
            box.setText(Schedule.text(Math.round(v*100000.)/100000.));
        };
        Runnable commit=()->{
            if(changing)return;
            try{
                double v=Double.parseDouble(box.getText().trim());Config.checkRange(v,min,max);
                if((name.equals("スロット次数")||name.equals("ファン羽根数")||name.equals("小歯車の歯数"))&&v!=Math.rint(v))throw new IllegalArgumentException();
                if(name.endsWith("極数") && (v!=Math.rint(v)||((int)v)%2!=0))throw new IllegalArgumentException("偶数を入力してください");
                set.accept(v);snapshot();box.setBackground(Color.WHITE);
            }catch(Exception bad){Toolkit.getDefaultToolkit().beep();box.setBackground(new Color(255,221,204));}
            changing=true;show.run();changing=false;
        };
        box.addActionListener(e->commit.run());
        box.addFocusListener(new java.awt.event.FocusAdapter(){public void focusLost(java.awt.event.FocusEvent e){commit.run();}});
        bar.addChangeListener(e->{
            if(!changing){
                double v=min+bar.getValue()*(max-min)/1000;
                v=name.endsWith("極数")?2*Math.round(v/2):Math.round(v*1000.)/1000.;
                if(name.equals("スロット次数")||name.equals("ファン羽根数"))v=Math.round(v);
                if(name.equals("小歯車の歯数"))v=Math.round(v);
                set.accept(v);box.setBackground(Color.WHITE);box.setText(Schedule.text(v));snapshot();
            }
        });
        loads.add(show);
    }
    boolean silentStart(){
        return Project.EMPTY.equals(cfg.defaultProfile)&&current!=null&&!current.pwmEnabled&&!current.motorOn()
            &&!current.hasLoop()&&current.cp==null&&current.joint==null&&current.track==0&&current.gear==0;
    }
    Config.Profile p(){return cfg.profiles.get(cfg.defaultProfile);}
    void snapshot(){
        current=Config.G.fromJson(Config.G.toJson(p()),Config.Profile.class);
        current.joint=p().joint;current.cp=p().cp;current.cpTest=p().cpTest;
        current.loops=p().loops;current.useLoops=p().useLoops;current.clip=p().clip;current.custom=p().custom;
        one.setEnabled(!current.driveRun());
        one.setToolTipText(current.driveRun()?"モーター設定の自動最高速度を使用中":"");
        updating=true;
        speed.setMaximum((int)Math.min(4000,Math.max(current.driveRun()?Math.max(1100,current.autoTop*10):1100,Math.ceil((Math.max(velocity,Math.max(current.end(5),current.end(-5)))+5)*10))));
        updating=false;
        if(t>=duration(current))t=0;
        plot.repaint();
    }
    void loadControls(){
        changing=true;
        profile.setToolTipText("プリセットを選択して編集。別の音色を選んでも変更はプロジェクトに残ります。");
        profile.removeAllItems();
        for(String k:cfg.profiles.keySet())profile.addItem(k);
        for(String k:templates.profiles.keySet())if(!cfg.profiles.containsKey(k))profile.addItem(k);
        projects.reset.setEnabled(templates.profiles.containsKey(cfg.defaultProfile)||Project.EMPTY.equals(cfg.defaultProfile));
        profile.setSelectedItem(cfg.defaultProfile);
        stopTone.setSelected(p().stopTone);full.setSelected(p().fullElectric);sync.setSelected(p().sync);one.setSelected(p().includeOne);
        for(Runnable r:loads)r.run();
        power.model.fireTableDataChanged();brake.model.fireTableDataChanged();
        snapshot();changing=false;
    }
    final JPanel plot=new JPanel(){
        protected void paintComponent(Graphics g0){
            super.paintComponent(g0);if(current==null)return;
            Graphics2D g=(Graphics2D)g0.create();int width=getWidth(),height=getHeight();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(ink);g.fillRect(0,0,width,height);
            if(silentStart()){
                g.setFont(getFont().deriveFont(Font.BOLD,16f));g.setColor(mint);
                g.drawString("音色を作成するか、プロジェクトを開いてください",20,32);
                g.setFont(getFont().deriveFont(14f));g.setColor(Color.WHITE);
                g.drawString("「かんたん」で作成して適用  ／  右上でプリセットを選択  ／  保存済みの作品は左上の「開く」から",20,60);
                g.dispose();return;
            }
            int n=tabs.getSelectedComponent()==brake?-5:5;
            Config.Stage[] rows=current.rows(n);
            double end=Math.max(1,current.end(n)),max=400;
            for(int x=0;x<width;x++)max=Math.max(max,current.carrierDisplay(x*end/width,n));
            max=Math.ceil(max/100)*100;
            int top=21,bottom=height-17;
            g.setFont(new Font("Dialog",Font.PLAIN,12));
            g.setColor(new Color(65,95,110));g.drawLine(0,bottom,width,bottom);
            g.drawLine(0,(bottom+top)/2,width,(bottom+top)/2);
            int lastX=-40;
            for(Config.Stage s:rows){
                if(s.from>=end)break;
                int x=(int)(s.from*width/end);g.setColor(new Color(51,85,101));g.drawLine(x,0,x,bottom);
                if(x-lastX>29){g.setColor(Color.WHITE);g.drawString(s.mode==0?"A":s.name(),x+3,15);
                    if(x<width-94)g.drawString(Schedule.text(Math.round(s.from*10)/10.),x+3,height-3);lastX=x;}
            }
            g.setColor(mint);g.setStroke(new BasicStroke(2));int old=0;
            for(int x=0;x<width;x++){
                double f=current.carrierDisplay(x*end/width,n);
                int y=bottom-(int)((bottom-top)*f/max);
                if(x>0)g.drawLine(x-1,old,x,y);old=y;
            }
            g.setColor(new Color(255,193,98));int x=(int)(velocity*width/end);g.drawLine(x,0,x,height);
            g.setColor(Color.WHITE);g.drawString((int)max+" Hz",width-75,15);g.drawString(Schedule.text(Math.round(end*10)/10.)+" km/h",width-72,height-3);
            g.dispose();
        }
    };
    final JComboBox<Motor.Kind> motorList=new JComboBox<>(Motor.Kind.values());
    final JCheckBox pwmOn=new JCheckBox("VVVF"),rotOn=new JCheckBox("モーター"),clipOn=new JCheckBox("素材"),
        phase3=new JCheckBox("3レベル PWM"),autoSpec=new JCheckBox("車輪径・歯車比・極数も変更",true);
    final JComboBox<String> origin=new JComboBox<>(new String[]{"軸回転基準","電気基本波基準"});
    final JLabel rpm=new JLabel(),buzz=new JLabel(),clipText=new JLabel(),irText=new JLabel();
    final JComboBox<Samples.Row> bank=new JComboBox<>(Samples.bank.rows);
    final JComboBox<Motor.Coupling> couplingSelect=new JComboBox<>(Motor.Coupling.values());
    void setCoupling(Motor.Coupling next){
        if(changing||next==null)return;
        if(next!=Motor.Coupling.OFF){
            if(p().motor==Motor.Kind.OFF)Motor.Kind.IM.apply(p(),false);
            p().motorEnabled=true;
        }
        p().coupling=next;p().useLoops=false;loadControls();refresh();
    }
    final JLabel transmissionHz=new JLabel();
    final JTextField peakSpeed=new JTextField("80",6),peakOrder=new JTextField("6",5);
    final JButton tunePeak=new JButton("速度と次数から中心周波数を設定");
    final JCheckBox enablePeak=new JCheckBox("追加の共振を使う（オフで原音と比較）");
    final JLabel peakReadout=new JLabel(),peakNote=new JLabel();
    void livePeak(){
        if(p().baked()){
            p().useLoops=false;useBaked.setSelected(false);
            packKind.setSelectedIndex(0);
            bankLabel.setText("  生合成に切替済み。変更後は素材を再生成してください。");
        }
    }
    void resonancePanel(){
        JPanel left=section("駆動方式別の追加共振　／　合成モーター音"),right=section("軸の回転数から狙う音を探す");
        JComboBox<Motor.Coupling> types=new JComboBox<>(Motor.Coupling.values());
        types.addActionListener(e->setCoupling((Motor.Coupling)types.getSelectedItem()));
        left.add(types);left.add(enablePeak);
        enablePeak.addActionListener(e->{livePeak();p().editPeak().enabled=enablePeak.isSelected();snapshot();});
        loads.add(()->{types.setSelectedItem(p().coupling);enablePeak.setSelected(p().editPeak().enabled);});
        slider(left,"中心周波数",40,8000,"Hz",()->p().editPeak().hz,v->{livePeak();p().editPeak().hz=v;});
        slider(left,"強さ", -12,12,"dB",()->p().editPeak().db,v->{livePeak();p().editPeak().db=v;});
        slider(left,"鋭さ（Q）",.3,24,"",()->p().editPeak().q,v->{livePeak();p().editPeak().q=v;});
        left.add(new JLabel("  0 dB で原音。Q を上げると狭い帯域だけ変わります。"));
        JButton reset=new JButton("この方式だけ初期値に戻す");
        reset.addActionListener(e->{livePeak();p().drivePeaks.remove(p().coupling.name());loadControls();refresh();});
        left.add(reset);
        JPanel entry=row();entry.add(new JLabel("速度"));entry.add(peakSpeed);entry.add(new JLabel("km/h   ×   軸"));entry.add(peakOrder);entry.add(new JLabel("次"));
        right.add(entry);right.add(tunePeak);
        tunePeak.addActionListener(e->{
            try{
                double v=Double.parseDouble(peakSpeed.getText().trim()),order=Double.parseDouble(peakOrder.getText().trim());
                Config.checkRange(v,.01,400);Config.checkRange(order,.01,500);
                double hz=p().shaft(v)*order;Config.checkRange(hz,40,8000);
                livePeak();p().editPeak().hz=hz;loadControls();refresh();
            }catch(IllegalArgumentException ex){peakNote.setText("  速度 0.01～400、次数 0.01～500、結果 40～8000 Hz");}
        });
        peakSpeed.addActionListener(e->tunePeak.doClick());peakOrder.addActionListener(e->tunePeak.doClick());
        right.add(peakNote);
        loads.add(()->peakNote.setText("  周波数だけ設定します。強さは左で調整してください。"));
        JButton listen=new JButton("入力した速度で力行（P5）に固定");
        listen.addActionListener(e->{
            try{
                double v=Double.parseDouble(peakSpeed.getText().trim());Config.checkRange(v,.01,400);
                livePeak();snapshot();cycle.setSelected(false);hold.setSelected(true);velocity=v;notch.setSelectedIndex(0);refresh();
            }catch(IllegalArgumentException ex){peakNote.setText("  速度は 0.01～400 km/h で入力してください。");}
        });
        right.add(listen);right.add(peakReadout);
        right.add(new JLabel("  中心周波数は固定。速度で変わる音がここを通ります。"));
        right.add(new JLabel("  調整すると生合成に切り替わります。素材は再生成。"));
        JPanel box=new JPanel(new GridLayout(1,2,12,0));box.add(left);box.add(right);tabs.addTab("駆動共振",box);
    }
    void couplingPanel(){
        JPanel a=section("駆動方式を比較"),b=section("選択中の方式を調整");
        ButtonGroup group=new ButtonGroup();
        JPanel options=new JPanel(new GridLayout(4,2,3,4));
        CardLayout layout=new CardLayout();
        JPanel settings=new JPanel(layout);
        for(Motor.Coupling type:new Motor.Coupling[]{Motor.Coupling.TD,Motor.Coupling.WN,Motor.Coupling.HOLLOW,Motor.Coupling.RIGHT,
                Motor.Coupling.HUNG,Motor.Coupling.DDM,Motor.Coupling.OFF,Motor.Coupling.CROSS}){
            JToggleButton btn=new JToggleButton(type.label);
            btn.setMargin(new Insets(3,2,3,2));btn.addActionListener(e->setCoupling(type));group.add(btn);options.add(btn);
            loads.add(()->btn.setSelected(p().coupling==type));
            JPanel card=new JPanel(new GridLayout(0,1,0,4));
            String line="";
            switch(type){
                case TD:
                    line="回転に沿う低い唸りと、高速域の風切り音";
                    JCheckBox quiet=new JCheckBox("円筒形を想定して風切り音を抑える");
                    quiet.addActionListener(e->{p().quietTD=quiet.isSelected();snapshot();});
                    loads.add(()->quiet.setSelected(p().quietTD));card.add(quiet);
                    card.add(new JLabel("  低音と惰行は「TD 駆動」で調整"));
                    break;
                case WN:
                    line="歯車箱を通る高音と、負荷が抜ける瞬間の響き";
                    card.add(new JLabel("  ゴー・キーン・ビビりは「WN 駆動」で調整"));break;
                case HOLLOW:
                    line="ねじり軸とたわみ板を想定した中域の唸り";
                    slider(card,"中空軸の共振",120,1000,"Hz",()->p().discHz,v->p().discHz=v);break;
                case RIGHT:
                    line="低い唸りと、かさ歯車の噛み合い音";
                    slider(card,"低域の共振",90,800,"Hz",()->p().angleHz,v->p().angleHz=v);
                    slider(card,"歯音の鋭さ",0,100,"%",()->p().bevelEdge*100,v->p().bevelEdge=v/100);break;
                case HUNG:
                    line="噛み合いの倍音と車軸から伝わる振動";
                    slider(card,"歯車箱の共振",130,1400,"Hz",()->p().hungHz,v->p().hungHz=v);break;
                case DDM:
                    line="車軸直結の同期機  /  歯車なし・すべりゼロ";
                    slider(card,"DDM 極数",2,40,"極",()->p().directPoles,v->p().directPoles=(int)v);
                    slider(card,"電磁音",0,200,"%",()->p().ddFlux*100,v->p().ddFlux=v/100);break;
                case CROSS:
                    line="0.6互換  /  十字軸の脈動のみ";
                    slider(card,"十字軸の共振",65,400,"Hz",()->p().crossHz,v->p().crossHz=v);break;
                default:line="比較用  /  モーターと通常の歯車音を残す";
            }
            card.add(new JLabel("  "+line),0);
            settings.add(card,type.name());
        }
        loads.add(()->layout.show(settings,p().coupling.name()));
        JButton steady=new JButton("80 km/h・P5 に固定");
        steady.addActionListener(e->{cycle.setSelected(false);hold.setSelected(true);velocity=80;notch.setSelectedIndex(0);refresh();});
        JPanel info=new JPanel(new GridLayout(3,1,0,4));info.add(steady);info.add(transmissionHz);
        info.add(new JLabel("  切替で生合成に戻ります。OGG は再生成してください。"));
        a.setLayout(new BorderLayout(0,10));a.add(options);a.add(info,"South");
        JPanel shared=new JPanel(new GridLayout(0,1,0,3));
        slider(shared,"方式別の音量",0,200,"%",()->p().couplingGain*100,v->p().couplingGain=v/100);
        slider(shared,"共振の強さ",0,200,"%",()->p().boxGain*100,v->p().boxGain=v/100);
        slider(shared,"負荷変化の音",0,200,"%",()->p().impact*100,v->p().impact=v/100);
        b.setLayout(new GridLayout(2,1,0,8));b.add(settings);b.add(shared);
        JPanel box=new JPanel(new GridLayout(1,2,12,0));box.add(a);box.add(b);tabs.addTab("駆動方式",box);
    }
    void mix(){
        JPanel a=section("回転数と音色"),b=section("ミキサー");
        JPanel pick=row();pick.add(motorList);a.add(pick);a.add(autoSpec);
        slider(a,"唸りの次数",1,50,"次",()->p().lowOrder,v->p().lowOrder=v);
        slider(a,"唸りの強さ",0,250,"%",()->p().lowGain*100,v->p().lowGain=v/100);
        slider(a,"高音の次数",1,80,"次",()->p().highOrder,v->p().highOrder=v);
        slider(a,"高音の強さ",0,300,"%",()->p().highGain*100,v->p().highGain=v/100);
        slider(a,"高音の開始",0,200,"km/h",()->p().rise,v->p().rise=v);
        slider(a,"個体差",0,200,"%",()->p().detune*100,v->p().detune=v/100);
        a.add(rpm);
        slider(b,"VVVF",0,200,"%",()->p().pwmGain*100,v->p().pwmGain=v/100);
        slider(b,"モーター全体",0,200,"%",()->p().motorGain*100,v->p().motorGain=v/100);
        slider(b,"噛み合い",0,200,"%",()->p().meshGain*100,v->p().meshGain=v/100);
        slider(b,"通風音",0,200,"%",()->p().airGain*100,v->p().airGain=v/100);
        slider(b,"駆動系の共振",100,6000,"Hz",()->p().resHz,v->p().resHz=v);
        slider(b,"自動最高速度",1,400,"km/h",()->p().autoTop,v->p().autoTop=v);
        slider(b,"自動の惰行",0,60,"秒",()->p().coastSec,v->p().coastSec=v);
        b.add(new JLabel("  モーターまたは素材を選択すると自動最高速度が有効"));
        JPanel choose=row();choose.add(new JLabel(" 駆動 "));choose.add(couplingSelect);b.add(choose);
        couplingSelect.addActionListener(e->setCoupling((Motor.Coupling)couplingSelect.getSelectedItem()));
        loads.add(()->couplingSelect.setSelectedItem(p().coupling));
        JPanel ab=new JPanel(new GridLayout(1,2,12,0));ab.add(a);ab.add(b);tabs.addTab("モーター",ab);
        a=section("追加する倍音  /  駆動負荷に連動");b=section("磁励音の補正・空間応答");
        a.add(origin);
        slider(a,"追加次数",1,100,"次",()->p().harmonic,v->p().harmonic=v);
        slider(a,"振幅",0,200,"%",()->p().extraGain*100,v->p().extraGain=v/100);
        slider(a,"出現速度",0,400,"km/h",()->p().addStart,v->p().addStart=v);
        slider(a,"消失速度",0,400,"km/h",()->p().addEnd,v->p().addEnd=v);
        slider(a,"減衰幅",.1,100,"km/h",()->p().addFade,v->p().addFade=v);
        a.add(buzz);a.add(new JLabel("  モーター合成時に有効。出現速度 ≧ 消失速度で無効"));
        a.add(new JLabel("  スペクトログラムは合成後の音声を表示します"));
        slider(b,"偶数次の強調",0,100,"%",()->p().even*100,v->p().even=v/100);
        slider(b,"カット中心",50,16000,"Hz",()->p().notchHz,v->p().notchHz=v);
        slider(b,"カット幅",.2,30,"Q",()->p().notchQ,v->p().notchQ=v);
        slider(b,"カット量",-36,0,"dB",()->p().notchDb,v->p().notchDb=v);
        slider(b,"IR 加算",0,100,"%",()->p().irMix*100,v->p().irMix=v/100);
        slider(b,"IR 遅延",0,75,"ms",()->p().preMs,v->p().preMs=v);
        JPanel ir=row();JButton read=new JButton("IR を開く"),reset=new JButton("内蔵 IR に戻す");
        read.addActionListener(e->importFile(true));reset.addActionListener(e->{p().custom=null;p().irName="";loadControls();});
        ir.add(read);ir.add(reset);b.add(ir);b.add(irText);b.add(new JLabel("  外部 IR は先頭 300 ms まで。Studio と WAV 専用"));
        ab=new JPanel(new GridLayout(1,2,12,0));ab.add(a);ab.add(b);tabs.addTab("倍音・IR",ab);
        a=section("速度連動ループ  /  RTM 出力時は OGG");b=section("重ね方");
        a.add(bank);JPanel libs=row();JButton make=new JButton("選択した音を再合成"),file=new JButton("WAV / OGG を開く"),clear=new JButton("外す");
        libs.add(make);libs.add(file);libs.add(clear);a.add(libs);a.add(clipText);
        slider(a,"基準速度",1,400,"km/h",()->p().clipKmh,v->p().clipKmh=v);
        slider(a,"素材の音量",0,200,"%",()->p().clipGain*100,v->p().clipGain=v/100);
        JButton listen=new JButton("基準速度で定速試聴");
        listen.addActionListener(e->{if(!p().hasLoop()){JOptionPane.showMessageDialog(this,"先に素材を読み込んでください。");return;}
            cycle.setSelected(false);hold.setSelected(true);velocity=p().clipKmh;notch.setSelectedIndex(0);
            p().clipOn=true;clipOn.setSelected(true);snapshot();if(!playing)play.doClick(0);else refresh();});
        a.add(listen);
        a.add(new JLabel("  内蔵音は周波数分布から生成した試聴用ループです"));
        for(String text:new String[]{"内蔵 43 種類、または外部音声 1 本を選びます。","OGG は FFmpeg が必要です。PCM WAV は直接開けます。","基準速度で原速。0.5 ～ 2.0 倍の範囲で発音します。","元 JS のピッチ 1.0 があれば最初の設定を反映します。","対応がない場合は基準速度を手で調整してください。","既存の駆動音を使う時は上のモーターをオフにします。","プロジェクト保存で使用中の音声も一緒に保存します。"})b.add(new JLabel("  "+text));
        ab=new JPanel(new GridLayout(1,2,12,0));ab.add(a);ab.add(b);tabs.addTab("録音・素材",ab);
        make.addActionListener(e->{
            Samples.Row r=(Samples.Row)bank.getSelectedItem();
            p().clip=Samples.build(r);p().clipName=p().reference=r.name;p().clipOn=true;
            if(r.js.length>0)p().clipKmh=r.js[0].v;
            loadControls();
        });
        clear.addActionListener(e->{p().reference=p().clipName="";p().clip=null;loadControls();});
        file.addActionListener(e->importFile(false));
        motorList.addActionListener(e->{
            if(changing)return;
            Motor.Kind k=(Motor.Kind)motorList.getSelectedItem();k.apply(p(),autoSpec.isSelected());p().useLoops=false;
            p().motorEnabled=k!=Motor.Kind.OFF;
            loadControls();refresh();
        });
        origin.addActionListener(e->{if(!changing){p().electricOrder=origin.getSelectedIndex()==1;snapshot();}});
        for(JCheckBox box:new JCheckBox[]{pwmOn,rotOn,clipOn,phase3})box.addActionListener(e->{
            if(changing)return;
            if(box==rotOn&&rotOn.isSelected()&&!p().baked()&&p().motor==Motor.Kind.OFF){
                Motor.Kind.IM.apply(p(),false);p().motorEnabled=true;loadControls();
            }
            p().pwmEnabled=pwmOn.isSelected();p().motorEnabled=rotOn.isSelected();
            p().clipOn=clipOn.isSelected();p().threeLevel=phase3.isSelected();snapshot();refresh();
        });
        loads.add(()->{
            motorList.setSelectedItem(p().motor);pwmOn.setSelected(p().pwmEnabled);
            rotOn.setSelected(p().motorEnabled&&(p().motor!=Motor.Kind.OFF||p().baked()));
            clipOn.setSelected(p().clipOn&&p().hasLoop());clipOn.setEnabled(p().hasLoop());
            phase3.setSelected(p().threeLevel);origin.setSelectedIndex(p().electricOrder?1:0);
            clipText.setText(p().hasLoop()?"  使用中　"+p().clipName:"  素材なし");
            irText.setText(p().custom==null?"  内蔵  /  車内・車外で自動切替":"  外部応答　"+p().irName);
            if(p().hasLoop())for(Samples.Row r:Samples.bank.rows)if(r.name.equals(p().reference))bank.setSelectedItem(r);
        });
    }
    final JCheckBox detailOn=new JCheckBox("駆動系の質感"),fineOn=new JCheckBox("高精細 PWM（8倍）"),cpPlay=new JCheckBox("CP を試聴中に鳴らす");
    final JLabel jointFile=new JLabel(),cpFile=new JLabel(),linesHz=new JLabel();
    void attach(boolean isCP){
        JFileChooser dialog=new JFileChooser();
        dialog.setDialogTitle(isCP?"CP のループ音を開く":"ジョイント 1 打を開く");
        dialog.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter("PCM WAV / OGG","wav","ogg"));
        if(dialog.showOpenDialog(this)!=JFileChooser.APPROVE_OPTION)return;
        File file=dialog.getSelectedFile();Config.Profile dest=p();
        projects.imports++;
        new SwingWorker<float[],Void>(){
            protected float[] doInBackground()throws Exception{return Samples.load(file,false,!isCP);}
            protected void done(){projects.imports--;try{
                float[] w=get();
                if(isCP){dest.cp=w;dest.cpName=file.getName();dest.cpTest=true;}
                else {dest.joint=w;dest.jointName=file.getName();}
                if(dest==p()){loadControls();refresh();}
            }catch(Exception ex){JOptionPane.showMessageDialog(Studio.this,"音声を開けません。PCM WAV または OGG を指定してください。 "+ex.getCause());}}
        }.execute();
    }
    void detail(){
        jointFile.setPreferredSize(new Dimension(340,24));cpFile.setPreferredSize(new Dimension(340,24));
        JPanel a=section("負荷・うなり・機械音"),b=section("実録を重ねる  /  PCM WAV・OGG");
        JPanel top=row();top.add(detailOn);top.add(fineOn);a.add(top);
        slider(a,"スロット次数",10,100,"次",()->p().slots,v->p().slots=Math.round(v));
        slider(a,"スロットの強さ",0,200,"%",()->100*p().slotLevel,v->p().slotLevel=v/100);
        slider(a,"ファン羽根数",2,36,"枚",()->p().blades,v->p().blades=Math.round(v));
        slider(a,"ファンの音程成分",0,200,"%",()->100*p().fanTone,v->p().fanTone=v/100);
        slider(a,"歯車・軸受ノイズ",0,200,"%",()->100*p().texture,v->p().texture=v/100);
        slider(a,"負荷の応答時間",0,500,"ms",()->p().lagMs,v->p().lagMs=v);
        slider(a,"電圧の揺れ",0,4,"%",()->p().ripple*100,v->p().ripple=v/100);
        a.add(linesHz);
        a.add(new JLabel("  音声素材を使用中は音色変更後に再生成してください。"));
        for(boolean cp:new boolean[]{false,true}){
            JButton add=new JButton(cp?"CP ループを開く":"ジョイント 1 打を開く"),clear=new JButton("外す");
            add.addActionListener(e->attach(cp));
            clear.addActionListener(e->{if(cp){p().cp=null;p().cpName="";p().cpTest=false;}else{p().joint=null;p().jointName="";}loadControls();refresh();});
            JPanel files=row();files.add(add);files.add(clear);b.add(files);b.add(cp?cpFile:jointFile);
            if(cp){slider(b,"CP 音量",0,100,"%",()->100*p().cpVol,v->p().cpVol=v/100);b.add(cpPlay);}
            else{slider(b,"ジョイント音量",0,100,"%",()->100*p().jointVol,v->p().jointVol=v/100);
                slider(b,"試聴の継目間隔",10,100,"m",()->p().jointM,v->p().jointM=v);}
        }
        b.add(new JLabel("  RTM では台車の継目通過と CP の稼働状態に連動。"));
        b.add(new JLabel("  読み込んだ音声は RTM 用 ZIP に含まれます。"));
        cpPlay.addActionListener(e->{p().cpTest=cpPlay.isSelected();snapshot();});
        detailOn.addActionListener(e->{p().detail=detailOn.isSelected();snapshot();});
        fineOn.addActionListener(e->{p().hq=fineOn.isSelected();snapshot();});
        loads.add(()->{
            detailOn.setSelected(p().detail);fineOn.setSelected(p().hq);cpPlay.setSelected(p().cpTest);cpPlay.setEnabled(p().cp!=null);
            jointFile.setText("  "+(p().joint==null?"未選択   /   台車の既存設定を使用":p().jointName));
            cpFile.setText("  "+(p().cp==null?"未選択   /   車両側の設定を使用":p().cpName));
        });
        JPanel box=new JPanel(new GridLayout(1,2,12,0));box.add(a);box.add(b);tabs.addTab("質感・実録",box);
    }
    final JLabel hitStatus=new JLabel(),hitWidth=new JLabel();
    final JCheckBox wnActive=new JCheckBox("WN 駆動音を重ねる");
    final JLabel wnBase=new JLabel(),wnFreq=new JLabel();
    void wnPanel(){
        JPanel a=section("WN 駆動  /  速度と負荷に追従"),b=section("キーン  /  高音の調整");
        a.add(wnActive);wnActive.addActionListener(e->setCoupling(wnActive.isSelected()?Motor.Coupling.WN:Motor.Coupling.OFF));
        loads.add(()->wnActive.setSelected(p().coupling==Motor.Coupling.WN));
        slider(a,"ゴー（低中音）",0,200,"%",()->p().wnRoar*100,v->p().wnRoar=v/100);
        slider(a,"ビビり",0,200,"%",()->p().wnBuzz*100,v->p().wnBuzz=v/100);
        slider(a,"箱の共振",120,800,"Hz",()->p().wnBodyHz,v->p().wnBodyHz=v);
        slider(a,"惰行時のゴー",0,100,"%",()->p().wnCoast*100,v->p().wnCoast=v/100);
        slider(a,"高速惰行の低音",0,200,"%",()->p().wnFastBass*100,v->p().wnFastBass=v/100);
        slider(a,"台車直上の響き",0,100,"%",()->p().wnSeat*100,v->p().wnSeat=v/100);
        a.add(new JLabel("  生合成で調整し、音声素材は調整後に再生成します。"));
        slider(b,"キーン（高音）",0,200,"%",()->p().wnTone*100,v->p().wnTone=v/100);
        slider(b,"噛合いの倍率",1,5,"倍",()->p().wnOrder,v->p().wnOrder=v);
        slider(b,"軸回転の加算",-2,2,"次",()->p().wnSide,v->p().wnSide=v);
        slider(b,"惰行時の高音",0,100,"%",()->p().wnHighCoast*100,v->p().wnHighCoast=v/100);
        b.add(wnBase);b.add(wnFreq);
        JButton cut=new JButton("130 km/h で力行 → 3 秒後にノッチオフ");
        cut.addActionListener(e->{
            cycle.setSelected(false);hold.setSelected(true);notch.setSelectedIndex(0);velocity=130;
            refresh();if(!playing)play.doClick(0);
            final Config.Profile selected=p();
            javax.swing.Timer coast=new javax.swing.Timer(3000,t->{
                if(playing&&p()==selected&&!cycle.isSelected()&&hold.isSelected()&&velocity==130&&notch.getSelectedIndex()==0){
                    notch.setSelectedIndex(5);hold.setSelected(false);refresh();
                }
            });
            coast.setRepeats(false);coast.start();
        });b.add(cut);
        b.add(new JLabel("  223系素材を参考にした仮説で、発生源は未同定です。"));
        JPanel box=new JPanel(new GridLayout(1,2,12,0));box.add(a);box.add(b);tabs.addTab("WN 駆動",box);
    }
    final JCheckBox tdActive=new JCheckBox("TD 駆動音を重ねる");
    final JLabel tdFrequency=new JLabel();
    void tdPanel(){
        JPanel a=section("TD 駆動  /  回転に沿う低音"),b=section("床を通して聞こえる響き");
        a.add(tdActive);
        tdActive.addActionListener(e->setCoupling(tdActive.isSelected()?Motor.Coupling.TD:Motor.Coupling.OFF));
        loads.add(()->tdActive.setSelected(p().coupling==Motor.Coupling.TD));
        slider(a,"唸り（モー）",0,200,"%",()->p().tdHum*100,v->p().tdHum=v/100);
        slider(a,"回転の何倍か",1,12,"倍",()->p().tdRatio,v->p().tdRatio=v);
        slider(a,"風切り・濁り",0,200,"%",()->p().tdAir*100,v->p().tdAir=v/100);
        a.add(tdFrequency);
        a.add(new JLabel("  MT73・MT75 で有効。WN と切り替えて試せます。"));
        slider(b,"共振の中心",70,400,"Hz",()->p().tdBodyHz,v->p().tdBodyHz=v);
        slider(b,"車内の強さ",0,200,"%",()->p().tdSeat*100,v->p().tdSeat=v/100);
        slider(b,"惰行時の残り",0,100,"%",()->p().tdCoast*100,v->p().tdCoast=v/100);
        b.add(new JLabel("  回転音が共振の中心を通ると唸りが強まります。"));
        b.add(new JLabel("  低音の発生源・次数は仮定です。"));
        b.add(new JLabel("  素材再生の場合は調整後に再生成してください。"));
        JPanel box=new JPanel(new GridLayout(1,2,12,0));box.add(a);box.add(b);tabs.addTab("TD 駆動",box);
    }
    final JTextField pinion=new JTextField(4),bull=new JTextField(4),diameter=new JTextField(6),measured=new JTextField("391.09",7);
    final JLabel geoStatus=new JLabel(),gearRPM=new JLabel(),gearLine=new JLabel(),gearLow=new JLabel(),gearFund=new JLabel(),gearInverse=new JLabel();
    void gearSet(int input){
        try{
            int small=input==0?Integer.parseInt(pinion.getText().trim()):input;
            int big=Integer.parseInt(bull.getText().trim());
            double mm=Double.parseDouble(diameter.getText().trim());
            p().gears(small,big,mm);
            loadControls();refresh();
            geoStatus.setText("  適用済み。再生素材を使う場合は再生成してください。");
        }catch(Exception ex){geoStatus.setText("  歯数は整数、小歯車 5～80、比 1～12、径 400～1600 mm");}
    }
    double inverseSpeed(){
        double hz=Double.parseDouble(measured.getText().trim());
        double v=p().meshSpeed(hz);Config.checkRange(v,1,400);return v;
    }
    void gearPanel(){
        JPanel a=section("歯数で設定  /  小歯車 → 大歯車"),b=section("走行中の周波数と録音の原速");
        loads.add(()->{
            pinion.setText(""+p().teeth);bull.setText(""+Math.round(p().ratio*p().teeth));
            diameter.setText(Schedule.text(p().wheelM*1000));
            geoStatus.setText(Math.abs(p().ratio*p().teeth-Math.rint(p().ratio*p().teeth))>.00001?
                "  大歯車は推定値です。適用すると整数歯に揃えます。":"  適用すると車両設定とモーターの数値も更新します。");
        });
        JPanel sizes=row();sizes.add(new JLabel(" 小歯車"));sizes.add(pinion);sizes.add(new JLabel(" 大歯車"));sizes.add(bull);
        sizes.add(new JLabel(" 車輪径"));sizes.add(diameter);sizes.add(new JLabel("mm"));a.add(sizes);
        JButton apply=new JButton("歯数と車輪径を適用");apply.addActionListener(e->gearSet(0));a.add(apply);
        for(JTextField f:new JTextField[]{pinion,bull,diameter})f.addActionListener(e->gearSet(0));
        a.add(geoStatus);
        a.add(new JLabel("  小歯車だけ変更して試聴  /  上の大歯車と径を使用"));
        JPanel choices=new JPanel(new GridLayout(1,4,4,0));
        for(int z:new int[]{14,15,16,17}){
            JButton btn=new JButton(z+" 歯");btn.addActionListener(e->gearSet(z));choices.add(btn);
        }
        a.add(choices);
        JButton steady=new JButton("80 km/h・P5 に固定");
        steady.addActionListener(e->{cycle.setSelected(false);hold.setSelected(true);velocity=80;notch.setSelectedIndex(0);refresh();});a.add(steady);
        a.add(new JLabel("  切替速度は維持します。必要に応じて表を再設定。"));
        b.add(gearRPM);b.add(gearLine);b.add(gearLow);b.add(gearFund);
        JPanel meas=row();meas.add(new JLabel(" 噛み合いの実測値"));meas.add(measured);meas.add(new JLabel("Hz"));meas.add(gearInverse);b.add(meas);
        JButton saveRef=new JButton("逆算した速度を「録音・素材」の基準速度に設定");
        saveRef.addActionListener(e->{try{p().clipKmh=inverseSpeed();loadControls();geoStatus.setText("  基準速度を更新しました。");}
            catch(Exception bad){geoStatus.setText("  1～400 km/h 相当の噛み合い周波数を指定してください。");}});b.add(saveRef);
        loads.add(()->{
            boolean enabled=!p().direct();
            for(Component c:new Component[]{pinion,bull,diameter,measured,apply,saveRef})c.setEnabled(enabled);
            for(Component c:choices.getComponents())c.setEnabled(enabled);
            if(!enabled)geoStatus.setText("  DDM は直結です。車輪径は車両設定で変更できます。");
        });
        b.add(new JLabel("  噛み合いの基本成分を入力します。倍音にご注意。"));
        JPanel box=new JPanel(new GridLayout(1,2,12,0));box.add(a);box.add(b);tabs.addTab("歯車比",box);
    }
    void hitachiPanel(){
        JPanel a=section("223系2000番台  /  日立 3レベル IGBT"),b=section("同期 3 パルスの幅");
        JButton load=new JButton("223系2000番台に切替");
        load.addActionListener(e->{profile.setSelectedItem(Config.JR223);monitor.view=1;});
        a.add(load);
        a.add(new JLabel("  力行　非同期 → H3 → H1 → 1"));
        a.add(new JLabel("  制動　1 → H1 → H3 → 非同期"));
        JCheckBox dip=new JCheckBox("非同期でダイポーラからユニポーラへ移行");
        dip.addActionListener(e->{if(changing)return;p().mitsuPower=p().mitsuBrake=0;p().dipolar=dip.isSelected();if(p().dipolar)p().threeLevel=true;loadControls();refresh();});
        loads.add(()->{dip.setSelected(p().dipolar&&p().mitsuPower==0&&p().mitsuBrake==0);
            dip.setText("日立の非同期変調を使用（両方向）");});
        a.add(dip);a.add(new JLabel("  上の 3レベル PWM がオンのときに有効"));
        a.add(new JLabel("  W3 は 2レベル広域、H3 は 3レベル日立型の近似。"));
        a.add(hitStatus);
        b.add(new JLabel("  H3 は電気角固定、H3T は時間固定の試作用です。"));
        slider(b,"H3 の幅",1,15,"度",()->p().h3Degrees,v->p().h3Degrees=v);
        slider(b,"H3T の幅",.05,1.5,"ms",()->p().h3Millis,v->p().h3Millis=v);
        b.add(new JLabel("  電圧指令を満たせない範囲では幅を自動で制限。"));
        b.add(new JLabel("  H1 は電圧が変化する 1 パルスです。"));
        b.add(new JLabel("  1 パルスでは波形のみを表示し、PWM 音は消えます。"));
        b.add(hitWidth);
        JPanel box=new JPanel(new GridLayout(1,2,12,0));box.add(a);box.add(b);tabs.addTab("日立 3P",box);
    }
    void importFile(boolean ir){
        JFileChooser dialog=new JFileChooser();
        dialog.setDialogTitle(ir?"インパルス応答を開く":"走行音を開く");
        dialog.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter("PCM WAV / OGG","wav","ogg"));
        if(dialog.showOpenDialog(this)!=JFileChooser.APPROVE_OPTION)return;
        final File f=dialog.getSelectedFile();final Config.Profile q=p();
        projects.imports++;
        new SwingWorker<float[],Void>(){
            protected float[] doInBackground()throws Exception{return Samples.load(f,ir);}
            protected void done(){projects.imports--;try{
                float[] data=get();
                if(ir){q.custom=new Response.Kernel(data);q.irName=f.getName();if(q.irMix==0)q.irMix=.25;}
                else{q.clip=data;q.clipName=f.getName();q.reference="";q.clipOn=true;}
                if(p()==q)loadControls();
            }catch(Exception ex){JOptionPane.showMessageDialog(Studio.this,"読込エラー　"+ex.getCause());}}
        }.execute();
    }
    final JCheckBox aux=new JCheckBox("RTM 標準の転動音・トンネル音・コンプレッサーも鳴らす");
    final JCheckBox useBaked=new JCheckBox("生成した音声を使う（RTM の JS と同じ制御）");
    final JButton unison=new JButton("JS 制御で重ねる");
    final JLabel[] decisions={new JLabel(),new JLabel(),new JLabel(),new JLabel()};
    final Drive preview=new Drive();
    void decisions(double v,int n){
        if(tabs.getSelectedIndex()!=10){preview.reset();return;}
        preview.begin(new Input(1,current,v,n,1,0,false),playing?25:10000);
        String[] lines={"","","",""};int active=0;
        for(int i=0;i<preview.volume.length;i++)if(preview.volume[i]>0){
            lines[active/2]+=String.format(Locale.ROOT,"  %s  %.3f / ×%.3f    ",Drive.name(i),preview.volume[i],preview.pitch[i]);
            active++;
        }
        if(active==0)lines[0]=current.motorOn()&&!current.baked()?"  モーターは MOD 内で合成。素材の再生指示なし":"  該当なし（停止）";
        for(int i=0;i<lines.length;i++)decisions[i].setText(lines[i]);
    }
    final JLabel bankLabel=new JLabel("  未生成"),jobLabel=new JLabel(" ");
    final JButton createBank=new JButton("WAV 素材を生成"),openBank=new JButton("素材 ZIP を開く"),buildPack=new JButton("RTM 用 ZIP 保存");
    final JTextField packTag=new JTextField("train01",14);
    final JComboBox<String> packKind=new JComboBox<>(new String[]{"モーターも MOD で合成","モーターは OGG で再生"});
    Easy easy;
    final KeyEventDispatcher arrows=e->{
        if(!visual.isSelected()||!isShowing()||e.getID()!=java.awt.event.KeyEvent.KEY_PRESSED||e.getModifiersEx()!=0)return false;
        Window w=KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusedWindow();
        if(w==null||w!=screen&&w!=SwingUtilities.getWindowAncestor(this))return false;
        int code=e.getKeyCode();
        if(code!=java.awt.event.KeyEvent.VK_UP&&code!=java.awt.event.KeyEvent.VK_DOWN)return false;
        if(KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner() instanceof JTextField||profile.isPopupVisible()||notch.isPopupVisible())return false;
        step(code==java.awt.event.KeyEvent.VK_UP?-1:1);return true;
    };
    public void addNotify(){super.addNotify();KeyboardFocusManager.getCurrentKeyboardFocusManager().addKeyEventDispatcher(arrows);}
    public void removeNotify(){KeyboardFocusManager.getCurrentKeyboardFocusManager().removeKeyEventDispatcher(arrows);super.removeNotify();}
    void step(int delta){
        cycle.setSelected(false);hold.setSelected(false);
        notch.setSelectedIndex(Math.max(0,Math.min(notch.getItemCount()-1,notch.getSelectedIndex()-delta)));
        last=System.nanoTime();refresh();
    }
    final JCheckBox pairBank=new JCheckBox("車内外を別々に生成（Studio用・RTMのOGGは車外のみ）");
    void rtm(){
        JPanel cols=new JPanel(new GridLayout(1,2,12,0));
        JPanel a=section("1   モーター音の事前生成"),b=section("2   KaizPatchX 用の走行音 JS");
        a.add(new JLabel("  力行・惰行・回生の音を作り、速度とノッチで PWM に重ねます。"));
        JPanel l=row();l.add(unison);l.add(createBank);l.add(openBank);a.add(l);a.add(bankLabel);a.add(useBaked);
        a.add(pairBank);
        a.add(new JLabel("  再生指示のプレビュー　素材名　音量 / ピッチ"));
        for(JLabel line:decisions){line.setPreferredSize(new Dimension(400,22));a.add(line);}
        unison.addActionListener(e->packageJob(3));
        JPanel name=row();name.add(new JLabel("識別名"));name.add(packTag);b.add(name);
        b.add(packKind);b.add(aux);
        b.add(new JLabel("  OGG 方式は使用中の WAV 素材を優先します。"));
        b.add(new JLabel("  OGG 変換は FFmpeg を使用。未導入時は変換手順を同梱。"));
        b.add(new JLabel("  英小文字・数字・下線で車種ごとに識別名を付けます。"));
        b.add(buildPack);b.add(jobLabel);cols.add(a);cols.add(b);tabs.addTab("RTM 出力",cols);
        useBaked.addActionListener(e->{if(changing)return;p().useLoops=useBaked.isSelected();
            if(p().baked())p().motorEnabled=true;packKind.setSelectedIndex(p().baked()?1:0);loadControls();refresh();});
        createBank.addActionListener(e->packageJob(0));openBank.addActionListener(e->packageJob(1));buildPack.addActionListener(e->packageJob(2));
        loads.add(()->{
            if(p().baked())packKind.setSelectedIndex(1);
            useBaked.setEnabled(p().loops!=null);useBaked.setSelected(p().baked());
            bankLabel.setText(p().loops==null?"  未生成":"  "+p().loops.name+(p().loops.cabin==null?"":" 車内外")+"  /  "+p().loops.count+" 速度帯  /  "+(p().baked()?"音声を使用":"音声を保管中"));
        });
    }
    void packageJob(int action){
        final boolean pair=pairBank.isSelected();
        final boolean ogg=packKind.getSelectedIndex()==1,withAux=aux.isSelected();
        if(action==2&&!ogg&&p().baked()&&p().motorEnabled){
            jobLabel.setText("  MOD 合成に戻すには左の「生成した音声」をオフにします。");return;
        }
        final String tag=packTag.getText().trim();
        if(action==2&&!tag.matches("[a-z0-9_]{1,32}")){jobLabel.setText("  識別名は英小文字・数字・_ の 1～32 文字です。");return;}
        File file=action==3?null:choose(action!=1,action==2?tag+"_RTM.zip":"Motor-"+p().motorName()+".zip");if(action!=3&&file==null)return;
        final Config.Profile ref=p(),frozen=current;
        unison.setEnabled(false);createBank.setEnabled(false);openBank.setEnabled(false);buildPack.setEnabled(false);
        jobLabel.setText("  処理中…");
        new SwingWorker<Loops,String>(){
            boolean converted=true;
            protected Loops doInBackground()throws Exception{
                if(action==3)return (pair?Pack.pair(frozen,t->publish(t)):Pack.render(frozen,t->publish(t)));
                if(action==1)return Pack.read(file);
                if(action==0){
                    Loops m=(pair?Pack.pair(frozen,t->publish(t)):Pack.render(frozen,t->publish(t)));Pack.save(file,z->Pack.bank(z,m));
                    return Pack.read(file);
                }
                converted=Pack.export(file,frozen,tag,ogg,withAux,t->publish(t));return null;
            }
            protected void process(java.util.List<String> msg){jobLabel.setText("  "+msg.get(msg.size()-1));}
            protected void done(){
                try{
                    Loops m=get();
                    if(m!=null){ref.loops=m;ref.useLoops=true;ref.motorEnabled=true;
                        if(ref==p()){packKind.setSelectedIndex(1);loadControls();refresh();}}
                    jobLabel.setText(action==3?"  JS 制御で試聴できます。保存時は RTM 用 ZIP 保存へ。":converted?"  完了　"+file.getName():"  WAV で保存。展開後に convert.cmd を実行");
                }catch(Exception e){JOptionPane.showMessageDialog(Studio.this,"処理できませんでした。 "+e.getCause());jobLabel.setText("  中止");}
                finally{unison.setEnabled(true);createBank.setEnabled(true);openBank.setEnabled(true);buildPack.setEnabled(true);}
            }
        }.execute();
    }
    Studio(){
        super(new BorderLayout(0,6));
        StudioModal.install(templates);StudioPresets.install(templates);
        for(Config.Profile t:templates.profiles.values())if(t.pwmEnabled&&!t.motor.dc()){
            t.radiation.enabled=true;
            if(t.field.im(t))t.field.enabled=true;
        }
        setBorder(new EmptyBorder(10,14,10,14));
        monitor.view=1;audio.studio=true;
        JPanel top=new JPanel(new BorderLayout(0,4));
        meter.setOpaque(true);meter.setBackground(ink);meter.setForeground(mint);
        meter.setBorder(new EmptyBorder(10,12,10,12));meter.setFont(new Font("Monospaced",Font.BOLD,19));
        JPanel header=new JPanel(new BorderLayout(0,5));header.add(projects,"North");header.add(meter);
        top.add(header,"North");
        ButtonGroup listener=new ButtonGroup();listener.add(cabin);listener.add(exterior);
        cabin.addActionListener(e->updatePlace());exterior.addActionListener(e->updatePlace());
        JPanel transport=row();
        for(Component c:new Component[]{play,cycle,hold,new JLabel("ノッチ"),notch,cabin,exterior,pwmOn,rotOn,clipOn,profile})transport.add(c);
        JPanel selectors=new JPanel(new GridLayout(2,1));selectors.add(transport);
        JPanel modes=row();for(Component c:new Component[]{sync,phase3,full,one})modes.add(c);
        modes.add(new JLabel("  ｜  "));modes.add(badge);selectors.add(modes);top.add(selectors);
        JPanel control=new JPanel(new BorderLayout(8,0));
        control.add(new JLabel("速度  km/h"),"West");control.add(speed);control.add(number,"East");
        number.setHorizontalAlignment(JTextField.RIGHT);speed.setMajorTickSpacing(100);speed.setPaintTicks(true);
        top.add(control,"South");add(top,"North");
        JPanel banks=new JPanel(new GridLayout(1,2,12,0));
        JPanel a=section("駆動と試聴"),b=section("音響");
        slider(a,"加速度",.3,12,"km/h/s",()->p().accel,v->p().accel=v);
        slider(a,"減速度",.3,12,"km/h/s",()->p().decel,v->p().decel=v);
        slider(a,"電制終了",0,200,"km/h",()->p().brakeLow,v->p().brakeLow=v);
        slider(a,"車輪径",400,1600,"mm",()->p().wheelM*1000,v->p().wheelM=v/1000);
        slider(a,"歯車比",1,12,"",()->p().ratio,v->p().ratio=v);
        slider(a,"極数",2,10,"極",()->p().poles,v->p().poles=(int)v);
        slider(a,"すべり上限",0,15,"Hz",()->p().slipHz,v->p().slipHz=v);
        slider(a,"音量（共通）",0,100,"%",()->cfg.master*100,v->cfg.master=v/100);
        slider(b,"柔らかさ",0,100,"%",()->p().softness*100,v->p().softness=v/100);
        slider(b,"共通 LPF",500,18000,"Hz",()->p().outsideLP,v->p().outsideLP=v);
        slider(b,"車内 LPF",250,10000,"Hz",()->p().cabinLP,v->p().cabinLP=v);
        slider(b,"床の共振",120,2200,"Hz",()->p().floorHz,v->p().floorHz=v);
        slider(b,"床の強調",-12,12,"dB",()->p().floorDb,v->p().floorDb=v);
        slider(b,"車外ピーク",-12,12,"dB",()->p().peakDb,v->p().peakDb=v);
        slider(b,"残響",0,100,"%",()->p().reverb*100,v->p().reverb=v/100);
        slider(b,"コーラス",0,100,"%",()->p().chorus*100,v->p().chorus=v/100);
        banks.add(a);banks.add(b);
        tabs.addTab("力行パターン",power);tabs.addTab("制動パターン",brake);tabs.addTab("車両・音響設定",banks);
        JPanel paths=new JPanel(new GridLayout(1,2,12,0));
        JPanel magnet=section("磁励音と筐体"),space=section("空間と試聴用の走行音");
        slider(magnet,"磁励音の割合",0,100,"%",()->p().mix*100,v->p().mix=v/100);
        slider(magnet,"電流 LPF",30,1600,"Hz",()->p().corner,v->p().corner=v);
        slider(magnet,"筐体の共振",180,4000,"Hz",()->p().frameHz,v->p().frameHz=v);
        slider(magnet,"共振の強さ",-12,12,"dB",()->p().frameDb,v->p().frameDb=v);
        slider(magnet,"共振の鋭さ",.5,15,"Q",()->p().frameQ,v->p().frameQ=v);
        slider(magnet,"飽和",0,100,"%",()->p().saturation*100,v->p().saturation=v/100);
        magnet.add(new JLabel("  100 % で電圧波形の直接混合を停止"));
        slider(space,"左右の揺らぎ",0,100,"%",()->p().stereo*100,v->p().stereo=v/100);
        slider(space,"残響時間",.08,.6,"秒",()->p().decay,v->p().decay=v);
        slider(space,"歯車音",0,100,"%",()->p().gear*100,v->p().gear=v/100);
        slider(space,"小歯車の歯数",5,80,"枚",()->p().teeth,v->p().teeth=(int)v);
        slider(space,"転動・風切音",0,100,"%",()->p().track*100,v->p().track=v/100);
        space.add(new JLabel("  歯車と転動音は Studio と WAV 限定"));
        space.add(new JLabel("  モータータブの合成音は RTM でも使用可能"));
        paths.add(magnet);paths.add(space);tabs.addTab("磁励音・空間",paths);
        JPanel hfi=new JPanel(new GridLayout(1,2,12,0));
        JPanel field=section("低速域の高周波重畳"),help=section("使い方");
        slider(field,"重畳周波数",50,5000,"Hz",()->p().hfiHz,v->p().hfiHz=v);
        slider(field,"重畳振幅",0,40,"%",()->p().hfiDepth*100,v->p().hfiDepth=v/100);
        slider(field,"力行上限",0,100,"km/h",()->p().hfiPower,v->p().hfiPower=v);
        slider(field,"制動上限",0,100,"km/h",()->p().hfiBrake,v->p().hfiBrake=v);
        field.add(new JLabel("  振幅 0 % で無効  ／  非同期区間のみ有効"));
        for(String line:new String[]{"PMSM-HFI で発進と停止直前を比較できます。","重畳振幅は三角波の振幅に対する比率です。","キャリアの半分未満の周波数から試してください。","上限に近づくと徐々に弱くなります。","回転子の位置推定動作は音響用の近似です。"})help.add(new JLabel("  "+line));
        hfi.add(field);hfi.add(help);tabs.addTab("高周波重畳",hfi);
        JPanel finish=new JPanel(new GridLayout(1,2,12,0));
        JPanel stop=section("全電気ブレーキの停止音"),place=section("車内・車外の音量");
        stop.add(stopTone);
        stopTone.addActionListener(e->{p().stopTone=stopTone.isSelected();snapshot();refresh();});
        slider(stop,"切替開始速度",0,30,"km/h",()->p().stopKmh,v->p().stopKmh=v);
        slider(stop,"停止キャリア",80,1200,"Hz",()->p().stopHz,v->p().stopHz=v);
        slider(stop,"降下する幅",0,15,"km/h",()->p().stopRamp,v->p().stopRamp=v);
        slider(stop,"停止音の音量",0,200,"%",()->p().stopGain*100,v->p().stopGain=v/100);
        stop.add(new JLabel("  全電気ブレーキ ON・制動側の非同期区間で有効"));
        JButton demo=new JButton("12 km/h から停止まで試聴");
        demo.addActionListener(e->{
            cycle.setSelected(false);hold.setSelected(false);velocity=12;
            notch.setSelectedIndex(12);last=System.nanoTime();
            if(!playing)play.doClick(0);else refresh();
        });
        stop.add(demo);
        slider(place,"車内ゲイン",-24,6,"dB",()->p().cabinDb,v->p().cabinDb=v);
        slider(place,"車外ゲイン",-24,6,"dB",()->p().exteriorDb,v->p().exteriorDb=v);
        slider(place,"車外 LPF",500,12000,"Hz",()->p().airCut,v->p().airCut=v);
        slider(place,"車外ハイカット",800,18000,"Hz",()->p().airTop,v->p().airTop=v);
        slider(place,"高域の中心",500,9000,"Hz",()->p().airHz,v->p().airHz=v);
        slider(place,"高域の強さ",-9,9,"dB",()->p().airPresence,v->p().airPresence=v);
        JPanel compare=row();JButton old=new JButton("従来の車外音"),bright=new JButton("日立・高域を通す");
        old.addActionListener(e->{p().exteriorTone(false);exterior.setSelected(true);loadControls();refresh();});
        bright.addActionListener(e->{p().exteriorTone(true);exterior.setSelected(true);loadControls();refresh();});
        compare.add(old);compare.add(bright);place.add(compare);
        place.add(new JLabel("  LPF・ハイカット・高域は車外の磁励音専用。C キーで車内外を比較。"));
        finish.add(stop);finish.add(place);tabs.addTab("停止音・車内外",finish);
        mix();rtm();detail();hitachiPanel();wnPanel();tdPanel();gearPanel();couplingPanel();resonancePanel();easy=new Easy(this);
        tabs.insertTab("かんたん",null,easy,"低速の音と切替速度から自動作成",0);
        JPanel airTab=new JPanel(new GridLayout(1,2,12,0));
        JPanel wind=section("非同期の磁励音"),sweep=section("速度に合わせて上がる音  ／  ヒューン");
        slider(wind,"車外の増減",-18,15,"dB",()->p().asyncOut,v->p().asyncOut=v);
        slider(wind,"車内の増減",-18,15,"dB",()->p().asyncIn,v->p().asyncIn=v);
        slider(wind,"三菱の響き",0,100,"%",()->p().fanBand*100,v->p().fanBand=v/100);
        slider(wind,"キャリアの3倍",0,200,"%",()->p().thirdBand*100,v->p().thirdBand=v/100);
        wind.add(new JLabel("  拡散幅は力行・制動パターンの各区間で調整できます。"));
        wind.add(new JLabel("  同期音、モーター、惰行時の音量はそのままです。"));
        slider(sweep,"1回目・車外",0,200,"%",()->p().sweepOut*100,v->p().sweepOut=v/100);
        slider(sweep,"1回目・車内",0,200,"%",()->p().sweepIn*100,v->p().sweepIn=v/100);
        slider(sweep,"1回目の次数",1,1600,"次",()->p().sweepOrder,v->p().sweepOrder=v);
        slider(sweep,"1回目の終点",800,12000,"Hz",()->p().sweepEnd,v->p().sweepEnd=v);
        slider(sweep,"2回目・車外",0,200,"%",()->p().lateOut*100,v->p().lateOut=v/100);
        slider(sweep,"2回目・車内",0,200,"%",()->p().lateIn*100,v->p().lateIn=v/100);
        sweep.add(new JLabel("  2回目は「質感・実録」のスロット次数に追従。"));
        sweep.add(new JLabel("  電磁音モデル ON 時は従来の補助音を自動停止。"));
        sweep.add(new JLabel("  C キーで車内・車外を切替。"));
        airTab.add(wind);airTab.add(sweep);tabs.addTab("従来の非同期音",airTab);
        new StudioLayers(this);
        StudioHearing.add(this);
        new StudioOrders(this);
        new StudioModal(this);
        new StudioVehicle(this);
        new StudioSpace(this);
        tabs.setSelectedIndex(0);tabs.addChangeListener(e->plot.repaint());
        JPanel mid=new JPanel(new BorderLayout(0,5));
        plot.setPreferredSize(new Dimension(980,86));mid.add(plot,"North");mid.add(tabs);
        stage.add(mid,"editor");stage.add(monitor,"scope");add(stage);
        visual.addActionListener(e->showMonitor(visual.isSelected()));
        visual.setToolTipText("F11 または計器をダブルクリックで全画面、Esc で戻る");
        registerKeyboardAction(e->fullscreen(),KeyStroke.getKeyStroke("F11"),JComponent.WHEN_IN_FOCUSED_WINDOW);
        Object interval=Toolkit.getDefaultToolkit().getDesktopProperty("awt.multiClickInterval");
        single.setRepeats(false);single.setInitialDelay(interval instanceof Integer?(Integer)interval:500);
        bindClicks(monitor);
        sync.addActionListener(e->{p().sync=sync.isSelected();snapshot();refresh();});
        full.addActionListener(e->{p().fullElectric=full.isSelected();snapshot();refresh();});
        one.addActionListener(e->{p().includeOne=one.isSelected();snapshot();refresh();});
        JButton open=new JButton("JSON 読込"),save=new JButton("JSON 書出"),reset=new JButton("先頭へ");
        JPanel actions=row();actions.add(visual);for(JButton button:new JButton[]{reset,open,save,wav})actions.add(button);
        actions.add(state);add(actions,"South");
        profile.addActionListener(e->{if(!changing&&profile.getSelectedItem()!=null){cfg.defaultProfile=(String)profile.getSelectedItem();t=0;
            if(!cfg.profiles.containsKey(cfg.defaultProfile))
                cfg.profiles.put(cfg.defaultProfile,Pack.copy(templates.profiles.get(cfg.defaultProfile)));
            packKind.setSelectedIndex(p().baked()?1:0);
            matchPreset();
            loadControls();refresh();}});
        play.addActionListener(e->{playing=!playing;last=System.nanoTime();play.setText(playing?"停止":"再生");if(!playing)audio.send(NONE);refresh();});
        reset.addActionListener(e->{t=velocity=0;last=System.nanoTime();notch.setSelectedIndex(0);refresh();});
        cycle.addActionListener(e->{if(cycle.isSelected())t=0;last=System.nanoTime();refresh();});
        speed.addChangeListener(e->{if(!updating&&!cycle.isSelected()){velocity=speed.getValue()/10.;if(!number.hasFocus())number.setText(Schedule.text(velocity));}});
        Runnable enter=()->{
            try{
                double v=Double.parseDouble(number.getText().trim());Config.checkRange(v,0,400);
                if(v*10>speed.getMaximum()){updating=true;speed.setMaximum((int)Math.ceil(v*10));updating=false;}
                velocity=v;number.setBackground(Color.WHITE);
            }catch(Exception e){number.setBackground(new Color(255,222,201));number.setText(Schedule.text(velocity));}
        };
        number.addActionListener(e->{enter.run();speed.requestFocusInWindow();});
        number.addFocusListener(new java.awt.event.FocusAdapter(){public void focusLost(java.awt.event.FocusEvent e){if(!cycle.isSelected())enter.run();}});
        open.addActionListener(e->file(false));save.addActionListener(e->file(true));wav.addActionListener(e->export());
        loadControls();refresh();projects.checkpoint(null);
    }
    static double top(Config.Profile p){
        if(p.driveRun()||Orders.available(p)||p.modal.enabled&&p.sync)return p.autoTop;
        double a=p.end(5),b=p.end(-5);
        if(p.includeOne)return Math.min(400,Math.max(a,b)+3);
        double v=Math.min(a,b);return Math.max(0,v-Math.min(v*.1,p.sync?.95:p.fadeKmh+.2));
    }
    static double length(Config.Profile p){return top(p)/p.accel;}
    static double coast(Config.Profile p){return p.driveRun()?p.coastSec:0;}
    static double duration(Config.Profile p){return length(p)+coast(p)+top(p)/p.decel+.4;}
    static double velocity(Config.Profile p,double t){
        return Math.max(0,Math.min(p.accel*t,top(p)-p.decel*Math.max(0,t-length(p)-coast(p))));
    }
    static int control(Config.Profile p,double t){return t<length(p)?5:t<length(p)+coast(p)?0:-7;}
    static double advance(Config.Profile p,double v,int n,double dt){
        double rate=n>0?p.accel*n/5.:n==0?-.055:-p.decel*(-n)/7.;
        return clamp(v+rate*dt,0,400);
    }
    void refresh(){
        long now=System.nanoTime();double dt=Math.min(.15,(now-last)*1e-9);last=now;
        boolean auto=cycle.isSelected();speed.setEnabled(!auto);notch.setEnabled(!auto);number.setEnabled(!auto);hold.setEnabled(!auto);
        if(auto){
            if(playing)t=(t+dt)%duration(current);
            velocity=velocity(current,t);
            int index=5-control(current,t);
            if(index!=notch.getSelectedIndex())notch.setSelectedIndex(index);
        }
        int n=5-notch.getSelectedIndex();
        if(!auto&&playing&&!hold.isSelected()&&!speed.getValueIsAdjusting()&&!number.hasFocus())
            velocity=advance(current,velocity,n,dt);
        updating=true;
        if(speed.getMaximum()<velocity*10)speed.setMaximum(Math.min(4000,100+(int)(velocity*10)));
        if(!speed.getValueIsAdjusting())speed.setValue((int)Math.round(velocity*10));
        updating=false;
        if(!number.hasFocus())number.setText(Schedule.text(Math.round(velocity*100)/100.));
        double v=velocity,carrier=current.carrierDisplay(v,n);
        if(!visual.isSelected())decisions(v,n);else preview.reset();
        if(tabs.getSelectedIndex()==12){
            int mode=current.pulses(v,n);double freq=current.freq(v,n),m=current.interpolate(v,n,true);
            hitStatus.setText(n==0?"  惰行":String.format(Locale.ROOT,"  %s   /   %.2f Hz    電圧 %.1f %%",current.modeLabel(v,n),freq,m*100));
            double deg=Hitachi.width(current,mode,freq,m)*360;
            hitWidth.setText(n!=0&&Config.h3(mode)&&freq>0?String.format(Locale.ROOT,"  現在の幅   %.2f°   /   %.3f ms",deg,deg*1000/(360*freq)):"  H3・H3T 区間で現在の幅を表示します。");
        }
        double shaft=current.shaft(v);
        if(tabs.getSelectedIndex()==17){
            Config.Resonance r=current.peak();
            String status=!current.motorOn()?"モーター OFF":current.baked()?"素材再生中":r==null||!r.enabled||r.db==0?"原音":String.format(Locale.ROOT,"%+.1f dB",r.db);
            peakReadout.setText(String.format(Locale.ROOT,"  %s    軸 %.2f Hz    %s",status,shaft,shaft>0&&r!=null?String.format(Locale.ROOT,"中心は軸 %.2f 次",r.hz/shaft):""));
        }
        if(tabs.getSelectedIndex()==16)
            transmissionHz.setText(String.format(Locale.ROOT,"  %.1f km/h   /   %.0f rpm   /   %s",v,shaft*60,
                current.direct()?"直結":String.format(Locale.ROOT,"噛合 %.1f Hz",current.meshHz(v))));
        if(tabs.getSelectedIndex()==15){
            gearRPM.setText(String.format(Locale.ROOT,"  歯車比 %.5f   /   軸 %.1f Hz   %.0f rpm",current.reduction(),shaft,60*shaft));
            gearLine.setText(String.format(Locale.ROOT,"  噛み合い %.2f Hz   /   軸 2 次の %.1f 倍",current.meshHz(v),current.teeth*.5));
            gearLow.setText(String.format(Locale.ROOT,"  軸 2 次 %.2f   /   4 次 %.2f   /   8 次 %.2f Hz",shaft*2,shaft*4,shaft*8));
            gearFund.setText(String.format(Locale.ROOT,"  電気基本波の計算値 %.2f Hz   /   %.2f km/h",current.freq(v,n),v));
            try{gearInverse.setText(String.format(Locale.ROOT," → %.2f km/h",inverseSpeed()));}
            catch(Exception bad){gearInverse.setText("  範囲外");}
        }
        if(tabs.getSelectedIndex()==14)tdFrequency.setText(String.format(Locale.ROOT,"  軸回転 %.1f Hz   /   唸り %.1f Hz",shaft,shaft*current.tdRatio));
        if(tabs.getSelectedIndex()==13){
            wnBase.setText(String.format(Locale.ROOT,"  軸回転 %.1f Hz   /   歯車噛合い %.1f Hz",shaft,shaft*current.teeth));
            wnFreq.setText(String.format(Locale.ROOT,"  キーン %.1f Hz   /   軸回転の %.2f 倍",shaft*(current.wnOrder*current.teeth+current.wnSide),current.wnOrder*current.teeth+current.wnSide));
        }
        if(tabs.getSelectedIndex()==11)linesHz.setText(String.format(Locale.ROOT,"  スロット %.0f Hz   /   噛合 %.0f Hz   /   ファン %.0f Hz",shaft*current.slots,shaft*current.teeth,shaft*current.blades));
        rpm.setText(String.format(Locale.ROOT,"  軸 %.1f Hz   /   唸り %.1f Hz   /   高音 %.1f Hz",shaft,shaft*current.lowOrder,shaft*current.highOrder));
        buzz.setText(String.format(Locale.ROOT,"  現在 %.1f Hz   /   速度カーブ %.0f %%",(current.electricOrder?current.freq(v,n):shaft)*current.harmonic,100*current.harmonicGain(v)));
        if(current.direct()){
            gearLine.setText("  減速歯車なし");gearInverse.setText("  直結");
            linesHz.setText(String.format(Locale.ROOT,"  DDM   スロット %.1f Hz   閉鎖形",shaft*current.slots));
            wnBase.setText("  DDM 使用中");wnFreq.setText("  WN 歯車音なし");tdFrequency.setText("  DDM 使用中");
            rpm.setText("  DDM 専用音源  /  極数は「駆動方式」で設定");
        }
        badge.setText((current.motorOn()?(current.baked()?current.loops.name+" WAV":current.motorName())+"    "+Math.round(shaft*60)+" rpm":"モーター OFF")+"    /    "+(current.pwmEnabled?(current.threeLevel?"3L":"2L"):"PWM OFF")+"    /    自動 "+Schedule.text(Math.round(top(current)*10)/10.)+" km/h");
        meter.setText(String.format(Locale.ROOT,"%6.2f km/h   %2s    FUND %6.1f Hz   CARRIER %5s Hz   %s",v,notch.getSelectedItem(),current.freq(v,n),carrier==0||n==0?"--":String.format(Locale.ROOT,"%.0f",carrier),current.modeLabel(v,n)));
        if(silentStart()){
            meter.setText("  RTM-VSE STUDIO     /     NEW PROJECT");
            badge.setText("音源未選択");
        }
        if(playing)audio.send(new Input[]{new Input(1,current,v,n,cfg.master,0,cabin.isSelected())});
        state.setText(playing&&!audio.error.isEmpty()?"出力エラー":(playing?"再生中":"停止中")+"  /  "+(cabin.isSelected()?"車内":"車外")+"  /  "+(auto?"自動":hold.isSelected()?"定速":"手動")+(current.modal.enabled?"   •   共通 PWM":"   •   48 kHz"));
        state.setToolTipText(audio.error);
        if(visual.isSelected()&&audio.error.isEmpty())state.setText("↑ ブレーキ　↓ 力行　／　"+(auto?"自動":"手動"));
        if(visual.isSelected())monitor.update(current,cfg.defaultProfile,v,n,cabin.isSelected(),playing&&audio.error.isEmpty());
        else plot.repaint();
        if(fullView!=null)fullView.repaint();
    }
    File choose(boolean save,String filename){
        JFileChooser d=new JFileChooser();d.setSelectedFile(new File(filename));
        int result=save?d.showSaveDialog(this):d.showOpenDialog(this);
        if(result!=JFileChooser.APPROVE_OPTION)return null;
        File f=d.getSelectedFile();
        if(save&&!f.getName().toLowerCase(Locale.ROOT).endsWith(filename.substring(filename.lastIndexOf('.'))))f=new File(f+filename.substring(filename.lastIndexOf('.')));
        if(save&&f.exists()&&JOptionPane.showConfirmDialog(this,"上書きしますか？","保存",JOptionPane.YES_NO_OPTION)!=0)return null;
        return f;
    }
    void matchPreset(){
            if(Config.JR223.equals(cfg.defaultProfile)||Config.EXPRESS.equals(cfg.defaultProfile))easy.sound.setSelectedIndex(4);
            else if(Mitsubishi.M2.equals(cfg.defaultProfile)||Mitsubishi.M1.equals(cfg.defaultProfile))easy.sound.setSelectedIndex(5);
            else if(easy.sound.getSelectedIndex()>=4)easy.sound.setSelectedIndex(0);
    }
    void file(boolean save){
        File f=choose(save,"rtmvvvf.json");if(f==null)return;
        try{if(save)cfg.save(f);else{Config next=Config.load(f);Samples.restore(next);if(projects.replaceOK())projects.install(new Project(next),null);}}
        catch(Exception ex){JOptionPane.showMessageDialog(this,ex.toString());}
    }
    void export(){
        final File f=choose(true,cfg.defaultProfile.replaceAll("[^a-zA-Z0-9_-]","_")+".wav");if(f==null)return;
        final Config.Profile p=current;final boolean inside=cabin.isSelected();final double gain=cfg.master;
        wav.setEnabled(false);
        new SwingWorker<Void,Void>(){
            protected Void doInBackground()throws Exception{renderWave(f,p,gain,inside);return null;}
            protected void done(){wav.setEnabled(true);try{get();JOptionPane.showMessageDialog(Studio.this,"自動走行を書き出しました。");}catch(Exception ex){JOptionPane.showMessageDialog(Studio.this,ex.toString());}}
        }.execute();
    }
    static void renderWave(File f,final Config.Profile p,final double gain,final boolean inside)throws Exception{
        final int blocks=(int)Math.ceil(100*duration(p));final Dsp d=new Dsp();d.bed=new Dsp.Bed();
        InputStream pcm=new InputStream(){
            int block=0,offset=d.pcm.length;
            public int read() throws IOException {byte[] b=new byte[1];return read(b,0,1)<0?-1:(b[0]&255);}
            public int read(byte[] b,int start,int len){
                if(offset>=d.pcm.length){
                    if(block>=blocks)return -1;
                    double sec=block++*.01;
                    d.render(new Input[]{new Input(1,p,velocity(p,sec),control(p,sec),gain,0,inside)});
                    offset=0;
                }
                int n=Math.min(len,d.pcm.length-offset);System.arraycopy(d.pcm,offset,b,start,n);offset+=n;return n;
            }
        };
        try(AudioInputStream in=new AudioInputStream(pcm,Audio.FORMAT,(long)blocks*N)){
            AudioSystem.write(in,AudioFileFormat.Type.WAVE,f);
        }
    }
    public static void main(String[] args)throws Exception{
        if(args.length>0&&args[0].equals("--demo")){
            Config c=Config.defaults();c.save(new File("rtmvvvf.json"));
            for(boolean in:new boolean[]{true,false})renderWave(new File(in?"inside.wav":"outside.wav"),c.profiles.get(args.length>1?args[1]:c.defaultProfile),c.master,in);
            return;
        }
        SwingUtilities.invokeLater(()->{
            try{UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());}catch(Exception ignored){}
            for(Object key:new ArrayList<Object>(UIManager.getDefaults().keySet()))
                if(key.toString().endsWith(".font"))UIManager.put(key,new javax.swing.plaf.FontUIResource("Dialog",Font.PLAIN,14));
            Studio s=new Studio();
            if(args.length>0){
                try{
                    File projectFile=ProjectBar.resolveProjectArgument(args[0]).getAbsoluteFile();
                    s.projects.install(Project.load(projectFile),projectFile);
                }catch(Exception error){
                    JOptionPane.showMessageDialog(s,"プロジェクトを開けませんでした。\n"+error,"RTM-VSE Studio",JOptionPane.ERROR_MESSAGE);
                }
            }
            JFrame window=new JFrame("RTM-VSE Studio   /   0.9.5");window.setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
            window.addWindowListener(new java.awt.event.WindowAdapter(){public void windowClosing(java.awt.event.WindowEvent e){
                if(!s.projects.busy&&s.projects.replaceOK()){s.clock.stop();s.audio.send(NONE);window.dispose();System.exit(0);}
            }});
            JScrollPane scroll=new JScrollPane(s);scroll.setBorder(null);scroll.getVerticalScrollBar().setUnitIncrement(18);
            window.setContentPane(scroll);window.pack();Rectangle max=GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
            window.setSize(Math.min(window.getWidth()+3,max.width),Math.min(window.getHeight()+4,max.height));window.setMinimumSize(new Dimension(720,500));window.setLocationRelativeTo(null);window.setVisible(true);s.clock.start();
        });
    }
}
