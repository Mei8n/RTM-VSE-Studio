package jp.rtmvvvf;
import java.awt.*;
import javax.swing.*;

final class StudioVehicle extends JPanel {
    final Studio s;
    final JCheckBox enable=new JCheckBox("車両音響を使う");
    final JLabel status=new JLabel();
    Modal.Settings a(){return s.p().modal;}
    StudioVehicle(Studio owner){
        super(new BorderLayout(0,6));s=owner;
        JPanel head=Studio.row();head.add(enable);head.add(status);
        JButton reset=new JButton("このページを標準値に戻す");
        head.add(reset);add(head,"North");
        reset.addActionListener(e->{
            Modal.Settings d=new Modal.Settings(),m=a();
            m.pair=d.pair;m.variance=d.variance;m.spacing=d.spacing;m.height=d.height;
            m.ground=d.ground;m.screen=d.screen;m.link=d.link;m.lining=d.lining;m.seat=d.seat;m.decay=d.decay;
            s.loadControls();
        });
        enable.addActionListener(e->{if(!s.changing){
            a().vehicle=enable.isSelected();
            if(a().vehicle)a().enabled=true;
            s.loadControls();
        }});
        JPanel grid=new JPanel(new GridLayout(1,2,10,0));add(grid);
        JPanel l=s.section("主電動機と床下空間"),r=s.section("台車・車体と客室");grid.add(l);grid.add(r);
        s.slider(l,"第2電動機",0,100,"%",()->100*a().pair,v->a().pair=v/100);
        s.slider(l,"共振の個体差",0,4,"%",()->100*a().variance,v->a().variance=v/100);
        s.slider(l,"電動機の間隔",1.4,3,"m",()->a().spacing,v->a().spacing=v);
        s.slider(l,"音源の地上高",.25,.83,"m",()->a().height,v->a().height=v);
        s.slider(l,"地面の反射",0,100,"%",()->100*a().ground,v->a().ground=v/100);
        s.slider(l,"床下の遮蔽",0,100,"%",()->100*a().screen,v->a().screen=v/100);
        s.slider(r,"リンク側の比率",0,100,"%",()->100*a().link,v->a().link=v/100);
        s.slider(r,"内装の放射",0,150,"%",()->100*a().lining,v->a().lining=v/100);
        s.slider(r,"台車からの距離",0,100,"%",()->100*a().seat,v->a().seat=v/100);
        s.slider(r,"客室の減衰時間",80,650,"ms",()->1000*a().decay,v->a().decay=v/1000);
        r.add(new JLabel("  距離は 0% が台車直上、100% が車体中央寄り。"));
        r.add(new JLabel("  固体伝搬・空気透過は「車内外の響き」で調整。"));
        JPanel foot=new JPanel(new GridLayout(3,1));
        foot.add(new JLabel("  電動機2台に同じPWMを供給します。第2電動機を 0% にすると1台の音を確認できます。"));
        foot.add(new JLabel("  「車内外の響き」で筐体・台車・床板の共振を、「電磁加振・構造」で鉄心径・減衰・音の広がりを調整できます。"));
        foot.add(new JLabel("  C キーで車内外を切替。モデル変更や位置調整の比較には、停止してから「先頭へ」を使ってください。"));
        add(foot,"South");
        s.loads.add(()->{
            boolean yes=a().enabled&&a().vehicle;
            enable.setSelected(yes);status.setText(yes?"共通 PWM  ／  2つの放射位置・独立した車内外経路":
                (a().enabled?"0.9.2 互換  ／  オンで新しい音響経路へ":"オフ  ／  オンにすると共通 PWM に切り替わります"));
            status.setForeground(yes?new Color(0,113,85):s.ink);
        });
        s.tabs.addTab("車両音響",this);
    }
}
