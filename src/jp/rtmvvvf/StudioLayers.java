package jp.rtmvvvf;

import java.awt.*;
import javax.swing.*;
import java.util.function.*;

/** Bind to the selected profile, never to a previous project's objects. */
final class StudioLayers {
    final Studio s;
    FieldModel.Settings f(){return s.p().field;}
    void flag(JPanel panel,String text,BooleanSupplier read,Consumer<Boolean> write){
        JCheckBox c=new JCheckBox(text);
        c.addActionListener(e->{if(!s.changing){write.accept(c.isSelected());s.snapshot();}});
        s.loads.add(()->c.setSelected(read.getAsBoolean()));
        panel.add(c);
    }
    void number(JPanel panel,String label,int min,int max,IntSupplier read,IntConsumer write){
        panel.add(new JLabel(label));
        JSpinner n=new JSpinner(new SpinnerNumberModel(min,min,max,1));
        n.addChangeListener(e->{if(!s.changing){
            write.accept((int)n.getValue());s.snapshot();
            s.changing=true;for(Runnable r:spinners)r.run();s.changing=false;
        }});
        Runnable update=()->n.setValue(read.getAsInt());
        spinners.add(update);s.loads.add(update);panel.add(n);
    }
    final java.util.ArrayList<Runnable> spinners=new java.util.ArrayList<>();
    StudioLayers(Studio owner){
        s=owner;
        JPanel mix=new JPanel(new BorderLayout(0,5)),header=Studio.row(),grid=new JPanel(new GridLayout(2,2,10,4));
        flag(header,"電磁音モデルを使用",()->f().enabled,v->f().enabled=v);
        header.add(new JLabel("従来の補助音と自動切替　／　複数ソロ可・ミュート優先　／　RTM 出力にも反映"));
        String[] names={"純 PWM　推定電流からの加振","スロット　回転追従","混合電磁音　Slotting PWM","歯車・機械音　モーター合成"};
        for(int i=0;i<4;i++){
            final int j=i;
            Supplier<FieldModel.Band> b=()->f().bands[j];
            JPanel panel=s.section(names[i]),buttons=Studio.row();
            flag(buttons,"ソロ",()->b.get().solo,v->b.get().solo=v);
            flag(buttons,"ミュート",()->b.get().mute,v->b.get().mute=v);
            panel.add(buttons);
            s.slider(panel,"強さ",0,300,"%",()->100*b.get().gain,v->b.get().gain=v/100);
            s.slider(panel,"固有周波数",40,8000,"Hz",()->b.get().hz,v->b.get().hz=v);
            s.slider(panel,"共振の鋭さ",.3,24,"Q",()->b.get().q,v->b.get().q=v);
            s.slider(panel,"共振ゲイン",-18,18,"dB",()->b.get().db,v->b.get().db=v);
            grid.add(panel);
        }
        mix.add(header,"North");mix.add(grid);s.tabs.addTab("電磁音ミキサー",mix);
        JPanel shape=new JPanel(new GridLayout(1,2,10,0));
        JPanel a=s.section("誘導機　／　スロットと空間モード"),b=s.section("加振の配分　／　非同期区間");
        JPanel row=Studio.row();
        number(row,"回転子 Zr",4,180,()->f().zr,v->f().zr=v);
        number(row,"固定子 Zs",4,180,()->f().zs,v->f().zs=v);
        number(row,"モード",0,24,()->f().mode,v->f().mode=v);
        a.add(row);
        s.slider(a,"極数",2,10,"極",()->s.p().poles,v->s.p().poles=(int)v);
        s.slider(a,"すべり上限",0,15,"Hz",()->s.p().slipHz,v->s.p().slipHz=v);
        row=Studio.row();
        number(row,"主成分　 k",1,8,()->f().k,v->f().k=v);
        number(row,"l",0,8,()->f().l,v->f().l=v);
        number(row,"副モード (−1 無効)",-1,24,()->f().secondMode,v->f().secondMode=v);a.add(row);
        row=Studio.row();
        number(row,"先行音　 k",1,8,()->f().firstK,v->f().firstK=v);
        number(row,"l",0,8,()->f().firstL,v->f().firstL=v);a.add(row);
        row=Studio.row();
        number(row,"混合キャリア次数 n",1,4,()->f().nMin,v->{f().nMin=v;f().nMax=Math.max(v,f().nMax);});
        number(row,"～",1,4,()->f().nMax,v->{f().nMax=v;f().nMin=Math.min(v,f().nMin);});a.add(row);
        flag(a,"モーター未指定時は誘導機を仮定",()->f().imWhenOff,v->f().imWhenOff=v);
        a.add(new JLabel("  PMSM・SynRM・DDM・直流は誘導機の加振対象外"));
        a.add(new JLabel("  空間次数 |k Zr − l Zs + q p| がモードから離れると減衰"));
        s.slider(b,"中心  q = 0",0,200,"%",()->f().center*100,v->f().center=v/100);
        s.slider(b,"側帯  q = ±2",0,200,"%",()->f().side*100,v->f().side=v/100);
        s.slider(b,"飽和  q = ±4",0,200,"%",()->f().saturation*100,v->f().saturation=v/100);
        s.slider(b,"先行音の強さ",0,200,"%",()->f().early*100,v->f().early=v/100);
        s.slider(b,"先行音の上限",500,9000,"Hz",()->f().limit,v->f().limit=v);
        s.slider(b,"歯車箱へ伝達",0,200,"%",()->f().box*100,v->f().box=v/100);
        b.add(new JLabel("  歯車箱への伝達は継手を経由する電磁振動の放射量です。"));
        b.add(new JLabel("  噛み合い周波数は「歯車比」の小歯車歯数に追従します。"));
        b.add(new JLabel("  「電磁音ミキサー」でモデルを有効にしてください。"));
        shape.add(a);shape.add(b);s.tabs.addTab("スロット・次数",shape);
    }
}
