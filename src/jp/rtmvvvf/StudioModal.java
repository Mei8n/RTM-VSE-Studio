package jp.rtmvvvf;
import javax.swing.*;
import java.awt.*;
import static jp.rtmvvvf.Config.*;

final class StudioModal extends JPanel {
    static final String NAME="共通 PWM  350–650 Hz";
    static Profile example(){
        Profile p=new Profile();Motor.Kind.IM.apply(p,true);
        p.modal.enabled=true;p.modal.syncBody=true;p.modal.rtmExterior=true;p.modal.exteriorFX=true;p.modal.soft=.72;p.modal.vehicle=true;p.field.enabled=true;p.sync=true;p.fullElectric=true;
        p.autoTop=80;p.accel=2.7;p.decel=3.4;p.motorEnabled=false;p.motorGain=.44;
        p.cabinDb=p.exteriorDb=0;p.track=p.gear=0;
        p.power=new Stage[]{async(0,350,650,0,.085,.29),new Stage(11,21,1,.29,.38),
            new Stage(16,15,1,.38,.51),new Stage(23,9,1,.51,.69),new Stage(31,5,1,.69,.81),
            new Stage(40,3,1,.81,.975),off(52)};
        p.brake=copy(p.power);return p;
    }
    static void install(Config c){c.profiles.put(NAME,example());}
    final Studio s;
    final JCheckBox on=new JCheckBox("共通の電磁加振モデルを使う");
    final JLabel status=new JLabel();
    Modal.Settings a(){return s.p().modal;}
    void showMode(){
        boolean yes=a().enabled;on.setSelected(yes);
        status.setText(yes&&a().vehicle?"車両音響 ON　／　個別の次数表・突入倍率なし":yes?"有効　／　個別の次数表・突入倍率を使用しません":"従来の合成経路を使用中");
        status.setForeground(yes?new Color(0,113,85):s.ink);
        s.tabs.setEnabledAt(22,!yes);
    }
    StudioModal(Studio owner){
        super(new BorderLayout(0,4));s=owner;
        JPanel header=Studio.row();header.add(on);header.add(status);
        JButton example=new JButton("架空の制御例を開く");
        example.addActionListener(e->s.profile.setSelectedItem(NAME));
        header.add(example);
        JPanel top=new JPanel(new BorderLayout());
        top.add(header,"North");
        s.slider(top,"波形感の抑制",0,100,"%",()->a().soft*100,v->a().soft=v/100);
        add(top,"North");
        on.addActionListener(e->{if(!s.changing){a().enabled=on.isSelected();s.loadControls();s.refresh();}});
        JPanel grid=new JPanel(new GridLayout(1,2,9,0));add(grid);
        JPanel x=s.section("電動機と加振力"),y=s.section("構造と伝搬");
        grid.add(x);grid.add(y);
        s.slider(x,"鉄心径の目安",240,780,"mm",()->a().diameter,v->a().diameter=v);
        s.slider(x,"定格周波数",20,200,"Hz",()->a().rated,v->a().rated=v);
        s.slider(x,"偏心の変調量",0,20,"%",()->a().eccentricity*100,v->a().eccentricity=v/100);
        s.slider(x,"スロット加振",0,200,"%",()->a().slot*100,v->a().slot=v/100);
        s.slider(x,"音の広がり",0,100,"%",()->a().diffuse*100,v->a().diffuse=v/100);
        s.slider(x,"混合加振",0,200,"%",()->a().mixing*100,v->a().mixing=v/100);
        s.slider(y,"剛性比",.45,2,"倍",()->a().stiffness,v->a().stiffness=v);
        s.slider(y,"減衰比率",.4,3,"倍",()->a().damping,v->a().damping=v);
        s.slider(y,"車内の遮音",.3,3,"倍",()->a().isolation,v->a().isolation=v);
        s.slider(y,"高域の放射",20,200,"%",()->a().hf*100,v->a().hf=v/100);
        s.slider(y,"巻線遮断周波数",30,1600,"Hz",()->s.p().corner,v->s.p().corner=v);
        s.slider(y,"磁励音出力",0,300,"%",()->a().output*100,v->a().output=v/100);
        JPanel foot=new JPanel(new GridLayout(3,1));
        foot.add(new JLabel("  波形感の抑制　72% が標準。「車両音響」をオフにすると 0.9.2 互換、さらに抑制 0% で 0.9.1 互換。"));
        foot.add(new JLabel("  極数・Zr・Zs は「スロット・次数」、固体伝搬と透過は「車内外の響き」の数値で調整します。"));
        foot.add(new JLabel("  磁励音だけを聴く場合は「モーター」「素材」をオフにします。磁励音の経路はこのタブのスイッチで切り替えます。"));
        add(foot,"South");
        s.loads.add(this::showMode);s.tabs.addTab("共通 PWM",this);
    }
}
