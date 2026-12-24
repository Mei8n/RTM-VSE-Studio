package jp.rtmvvvf;
import javax.swing.*;
import java.awt.*;
import java.util.function.Supplier;
final class StudioHearing {
    static void add(Studio s){
        Supplier<Radiation.Settings> r=()->s.p().radiation;
        JPanel tab=new JPanel(new BorderLayout(0,6)),head=Studio.row(),grid=new JPanel(new GridLayout(1,2,10,0));
        JCheckBox enabled=new JCheckBox("主電動機の放射音");
        JLabel state=new JLabel();
        Runnable update=()->{enabled.setEnabled(!s.p().modal.enabled);state.setText(s.p().modal.enabled?"共通 PWM 使用中　／　下の設定は有効。旧経路用のチェックは不要です。":enabled.isSelected()
            ?"全パルスで電磁力を使用　／　従来の残響・コーラス・IR・ステレオ遅延を停止"
            :"0.8.4 互換　／　下の設定は放射音を有効にすると反映されます");};
        enabled.addActionListener(e->{if(!s.changing){r.get().enabled=enabled.isSelected();update.run();s.snapshot();}});
        s.loads.add(()->{enabled.setSelected(r.get().enabled);update.run();});
        head.add(enabled);head.add(state);tab.add(head,"North");
        JPanel a=s.section("車外　／　主電動機と歯車箱"),b=s.section("車内　／　台車・床板と空気透過");
        s.slider(a,"筐体の共振",350,2400,"Hz",()->r.get().shellHz,v->r.get().shellHz=v);
        s.slider(a,"高域の共振",1900,6200,"Hz",()->r.get().upperHz,v->r.get().upperHz=v);
        s.slider(a,"共振の鋭さ",.7,14,"Q",()->r.get().quality,v->r.get().quality=v);
        s.slider(a,"筐体の放射",0,200,"%",()->r.get().shellGain*100,v->r.get().shellGain=v/100);
        s.slider(a,"高域の放射",0,200,"%",()->r.get().upper*100,v->r.get().upper=v/100);
        a.add(new JLabel("  歯車箱への伝達量は「スロット・次数」で調整します。"));
        s.slider(b,"台車側の共振",95,480,"Hz",()->r.get().supportHz,v->r.get().supportHz=v);
        s.slider(b,"床板の共振",300,1050,"Hz",()->r.get().panelHz,v->r.get().panelHz=v);
        s.slider(b,"固体伝搬",0,200,"%",()->r.get().structure*100,v->r.get().structure=v/100);
        s.slider(b,"空気透過",0,150,"%",()->r.get().air*100,v->r.get().air=v/100);
        s.slider(b,"短い反射（共通）",0,100,"%",()->r.get().reflection*100,v->r.get().reflection=v/100);
        b.add(new JLabel("  車外の放射特性は空気透過成分にも反映されます。"));
        grid.add(a);grid.add(b);tab.add(grid);
        tab.add(new JLabel("  駆動音の各成分は「電磁音ミキサー」で分離できます。モーター素材の OGG は別経路です。"),"South");
        s.tabs.addTab("車内外の響き",tab);
    }
}
