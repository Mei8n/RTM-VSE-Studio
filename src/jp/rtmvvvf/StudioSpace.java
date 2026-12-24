package jp.rtmvvvf;
import java.awt.*;
import javax.swing.*;

final class StudioSpace extends JPanel {
    final Studio s;
    Modal.Settings m(){return s.p().modal;}
    void preset(String name,JPanel head,double early,double motion,double hall,double time){
        JButton b=new JButton(name);head.add(b);
        b.addActionListener(e->{
            Modal.Settings a=m();a.enabled=true;a.exteriorFX=true;
            a.platform=early<.3?.15:early<.7?.62:.90;
            a.roofM=early<.3?7:early<.7?4.8:4.1;
            a.paths=early;a.motion=motion;a.hall=hall;a.rt60=time;
            s.loadControls();
        });
    }
    StudioSpace(Studio owner){
        super(new BorderLayout(0,8));s=owner;
        JPanel head=Studio.row();JCheckBox on=new JCheckBox("車外の反射・残響");head.add(on);
        preset("近接",head,.22,.16,.10,.24);
        preset("ホーム",head,.61,.38,.48,.68);
        preset("屋根の深いホーム",head,.73,.52,.62,.91);
        head.add(s.compareExterior);
        s.compareExterior.setToolTipText("試聴と WAV のホーム反射・車外の加振補正を一時的に 0% にします。保存値は変わりません。");
        s.compareExterior.addActionListener(e->{s.snapshot();s.refresh();});
        JPanel top=new JPanel(new GridLayout(2,1,0,2));top.add(head);
        JPanel modes=Studio.row();
        JCheckBox use=new JCheckBox("同期音の共振補正（車外）");
        use.setName("syncBody");modes.add(use);
        use.addActionListener(e->{
            if(s.changing)return;
            Modal.Settings v=m();v.syncBody=use.isSelected();
            if(v.syncBody)v.enabled=true;
            s.loadControls();
        });
        String[] names={"O　補正量 0%","Q　標準","P　厚め"};
        for(int i=0;i<3;i++){
            final double fill=i*.5;
            JButton choose=new JButton(names[i]);choose.setName("fill"+i);modes.add(choose);
            choose.addActionListener(e->{
                Modal.Settings v=m();v.syncBody=true;v.enabled=true;v.syncFill=fill;
                s.loadControls();
            });
        }
        JCheckBox fixed=new JCheckBox("RTM は車外音に固定");
        fixed.setName("fixedEXT");modes.add(fixed);
        fixed.addActionListener(e->{if(!s.changing){m().rtmExterior=fixed.isSelected();s.snapshot();}});
        s.loads.add(()->fixed.setSelected(m().rtmExterior));
        top.add(modes);add(top,"North");
        JPanel grid=new JPanel(new GridLayout(1,2,10,0));add(grid);
        JPanel a=s.section("初期反射と広がり"),b=s.section("後から届く響き");grid.add(a);grid.add(b);
        s.slider(a,"初期反射",0,100,"%",()->m().paths*100,x->m().paths=x/100);
        s.slider(a,"反射の揺れ",0,100,"%",()->m().motion*100,x->m().motion=x/100);
        s.slider(a,"ホーム反射",0,100,"%",()->m().platform*100,x->m().platform=x/100);
        s.slider(b,"屋根高（対レール）",3.4,9,"m",()->m().roofM,x->m().roofM=x);
        s.slider(b,"残響の量",0,100,"%",()->m().hall*100,x->m().hall=x/100);
        s.slider(b,"残響時間の目安",100,1200,"ms",()->m().rt60*1000,x->m().rt60=x/1000);
        s.slider(a,"同期音の補正量",0,100,"%",()->m().syncFill*100,x->m().syncFill=x/100);
        JCheckBox boost=new JCheckBox("同期時だけ反射と残響を増やす（旧版）");
        boost.setName("syncRoomBoost");b.add(boost);
        boost.addActionListener(e->{if(!s.changing){m().syncRoomBoost=boost.isSelected();s.snapshot();}});
        JLabel state=new JLabel();
        JPanel foot=new JPanel(new GridLayout(4,1));add(foot,"South");foot.add(state);
        foot.add(new JLabel("  O・Q・P は共振補正の厚みです。補正自体を外すには「同期音の共振補正」のチェックを外します。"));
        foot.add(new JLabel("  初期反射を 0% にすると反射の揺れも聞こえなくなります。搬送波は変化しません。"));
        foot.add(new JLabel("  ホーム反射は磁励音とモーター音の両方に効きます。0% で比較できます。"));
        on.addActionListener(e->{if(!s.changing){m().exteriorFX=on.isSelected();if(on.isSelected())m().enabled=true;s.loadControls();}});
        s.loads.add(()->{
            boost.setSelected(m().syncRoomBoost);
            boost.setEnabled(m().enabled&&m().syncBody&&m().exteriorFX);
            use.setSelected(m().syncBody&&m().enabled);on.setSelected(m().exteriorFX&&m().enabled);
            state.setText("  車外の反射・残響  "+(on.isSelected()?"オン":"オフ")+"　／　同期音の共振補正  "+(use.isSelected()?"オン":"オフ")+"　／　ホーム反射は Studio 専用");});
        s.tabs.addTab("車外環境",this);
    }
}
