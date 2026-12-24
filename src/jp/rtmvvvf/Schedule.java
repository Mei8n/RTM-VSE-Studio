package jp.rtmvvvf;
import javax.swing.*;
import javax.swing.table.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.datatransfer.*;
import java.util.*;
import static jp.rtmvvvf.Config.*;

/** The file always runs low-to-high. Only this view maps to travel order. */
final class Schedule extends JPanel {
    final Studio owner; final int dir;
    final JLabel info=new JLabel();
    final String note;
    final Grid model;
    final JTable table;
    final PatternPlot plot;
    final JCheckBox repeat=new JCheckBox("ループ");
    final class Revision {
        final Stage[] pattern=copy(data());
        final double base=dir>0?owner.p().basePower:owner.p().baseBrake;
        final double boost=dir>0?owner.p().boostPower:owner.p().boostBrake;
        void restore(){
            Profile p=owner.p();
            if(dir>0){p.basePower=base;p.boostPower=boost;}else{p.baseBrake=base;p.boostBrake=boost;}
            apply(pattern);
        }
    }
    final ArrayDeque<Revision> undo=new ArrayDeque<>(),redo=new ArrayDeque<>();
    Stage[] baseline;
    Stage[] data(){return owner.p().rows(dir);}
    static String text(double n){return java.math.BigDecimal.valueOf(n).stripTrailingZeros().toPlainString();}
    static String fmt(double n){return text(Math.round(n*100000.)/100000.);}
    int idx(int row){return dir>0?row:data().length-1-row;}
    int boundary(int row,boolean end){return idx(row)+((end==(dir>0))?1:0);}
    int selected(){return Math.max(0,table.getSelectedRow());}
    static String modeName(Stage s){return s.mode==0?"非同期":s.mode==WIDE?"広域3P":s.name();}
    static String dispersion(Stage s){
        if(s.spread==0&&s.widthB()==0)return "なし";
        return s.vibratoShare==0?"ランダム":s.vibratoShare==1?"ビブラート":"併用";
    }
    static final int START=0,MODE=1,END=2,NEXT=3,HZA=4,HZB=5,TYPE=6,WA=7,WB=8,MS=9,VA=10,VB=11,GAIN=12,BEND=13;
    static final String[] names={"開始 km/h","変調","終了 km/h","次の変調","開始 Hz","終了 Hz","拡散方式","始 ±Hz","終 ±Hz","周期 ms","始電圧 %","終電圧 %","音量 %","曲がり %"};
    static final int[] widths={87,86,87,80,75,75,110,65,65,70,77,77,68,70};
    int col(int j){
        if(dir>0)return j;
        switch(j){case HZA:return HZB;case HZB:return HZA;case WA:return WB;case WB:return WA;case VA:return VB;case VB:return VA;default:return j;}
    }
    boolean editable(Stage[] a,int row,int j){
        int i=idx(row);
        if(j==START||j==END){int k=boundary(row,j==END);return k>0&&k<a.length;}
        if(j==NEXT)return false;
        if(i==a.length-1)return col(j)==VA;
        return j==MODE||j==VA||j==VB||j==GAIN||a[i].mode==0;
    }
    boolean automatic(int r,int c){Stage s=data()[idx(r)];return col(c)==VA?s.autoA:col(c)==VB&&s.autoB;}
    class Grid extends AbstractTableModel {
        public String getColumnName(int col){return names[col];}
        public int getColumnCount(){return names.length;}
        public int getRowCount(){return data().length;}
        public boolean isCellEditable(int r,int j){return editable(data(),r,j);}
        public Object getValueAt(int r,int j){
            Stage[] a=data();int i=idx(r);Stage s=a[i];
            if(j==START||j==END){int k=boundary(r,j==END);return k==a.length?"最高速度":fmt(a[k].from);}
            if(j==MODE)return modeName(s);
            if(j==NEXT)return r+1==a.length?(dir<0?"停止":"—"):modeName(a[idx(r+1)]);
            if(!isCellEditable(r,j))return "—";
            switch(col(j)){
                case HZA:return fmt(s.hzA);case HZB:return fmt(s.hzB);case TYPE:return dispersion(s);
                case WA:return fmt(s.spread);case WB:return fmt(s.widthB());case MS:return fmt(s.intervalMs);
                case VA:return fmt(s.mA*100);case VB:return fmt(s.mB*100);
                case GAIN:return fmt(s.gain*100);default:return fmt(dir*s.bend*100);
            }
        }
        public void setValueAt(Object value,int r,int j){
            if(!isCellEditable(r,j))return;
            try{
                if(!automatic(r,j)&&getValueAt(r,j).equals(value.toString()))return;
                Stage[] a=copy(data());write(a,r,j,value.toString());
                commit(a);
            }catch(Exception ex){error(ex);}
        }
    }
    static int pulse(String raw){
        switch(raw){
            case "非同期":case "ASYNC":return 0;case "W3":case "広域3P":return WIDE;
            case "H3":return H3;case "H3T":return H3T;case "H1":return H1;
        }
        int x=Integer.parseInt(raw.replaceFirst("P$",""));
        if(x<0||x>999||x==1)throw new IllegalArgumentException("非同期、2～999P、W3、H3、H3T、H1 を指定してください");
        return x;
    }
    void write(Stage[] a,int r,int j,String value){
        int i=idx(r);Stage s=a[i];String raw=value.trim().toUpperCase(Locale.ROOT);
        if(!editable(a,r,j)||raw.equals("—"))return;
        if(j==TYPE&&raw.equals(dispersion(s)))return;
        if(j==MODE){s.mode=raw.isEmpty()?0:pulse(raw);return;}
        if(j==TYPE){
            switch(raw){
                case "":case "なし":s.spread=0;s.spreadEnd=-1;s.vibratoShare=0;return;
                case "ランダム":s.vibratoShare=0;break;
                case "ビブラート":s.vibratoShare=1;break;
                case "併用":s.vibratoShare=.5;break;
                default:throw new IllegalArgumentException("拡散方式を確認してください");
            }
            if(s.spread==0&&s.widthB()==0){s.spread=Math.min(30,.08*Math.min(s.hzA,s.hzB));s.spreadEnd=-1;}
            return;
        }
        boolean auto=raw.isEmpty()||raw.equals("自動")||raw.equals("AUTO");
        if(j==VA||j==VB){
            if(col(j)==VA){s.autoA=auto;if(!auto)s.mA=Double.parseDouble(raw)/100;}
            else{s.autoB=auto;if(!auto)s.mB=Double.parseDouble(raw)/100;}
            if(s.mode==1){s.mB=s.mA;s.autoB=s.autoA;}return;
        }
        if(j==START||j==END){
            if(!raw.isEmpty()&&!raw.equals("最高速度"))a[boundary(r,j==END)].from=Double.parseDouble(raw);
            return;
        }
        double v=raw.isEmpty()?(j==GAIN?100:j==MS?6:j==HZA||j==HZB?400:0):Double.parseDouble(raw);
        switch(col(j)){
            case HZA:s.hzA=v;break;case HZB:s.hzB=v;break;
            case WA:
                if(dir<0&&s.spreadEnd<0)s.spreadEnd=s.spread;
                s.spread=v;break;
            case WB:
                if(dir<0&&s.spreadEnd<0)s.spread=v;
                else s.spreadEnd=v;
                break;
            case MS:s.intervalMs=v;break;case GAIN:s.gain=v/100;break;case BEND:s.bend=dir*v/100;break;
        }
    }
    void error(Exception ex){info.setForeground(new Color(174,53,36));info.setText("未反映　"+(ex instanceof NumberFormatException?"数値やパルス名を確認してください":ex.getMessage()));}
    void report(String msg){info.setForeground(owner.ink);info.setText(msg);}
    void cancelEdit(){if(table.isEditing())table.getCellEditor().cancelCellEditing();}
    boolean finish(){return !table.isEditing()||table.getCellEditor().stopCellEditing();}
    void reload(){
        if(baseline!=data()){undo.clear();redo.clear();baseline=data();plot.reset();report(note);}
        model.fireTableDataChanged();
    }
    void commit(Stage[] next){
        Profile.validate(next);
        undo.push(new Revision());if(undo.size()>80)undo.removeLast();redo.clear();
        apply(next);
    }
    void apply(Stage[] a){
        int r=selected(),c=Math.max(0,table.getSelectedColumn());
        boolean resized=a.length!=data().length;
        if(dir<0)owner.p().brake=a;else owner.p().power=a;
        if(owner.silentStart()&&owner.projects.file==null){
            owner.p().pwmEnabled=true;owner.pwmOn.setSelected(true);
        }
        baseline=a;owner.snapshot();report(note);
        if(resized){model.fireTableDataChanged();select(Math.min(a.length-1,r),c);}
        else model.fireTableRowsUpdated(0,a.length-1);
        plot.repaint();
    }
    void history(boolean back){
        ArrayDeque<Revision> from=back?undo:redo,to=back?redo:undo;
        if(!from.isEmpty()){to.push(new Revision());from.pop().restore();}
    }
    void select(int r,int c){table.changeSelection(r,c,false,false);table.scrollRectToVisible(table.getCellRect(r,c,true));}
    void edit(int op){
        if(!finish())return;
        try{
            if(op==0){
                if(JOptionPane.showConfirmDialog(this,"現在の表を置き換えますか？","反対側からコピー",JOptionPane.YES_NO_OPTION)==0)
                    commit(copy(owner.p().rows(-dir)));
                return;
            }
            int i=idx(selected());
            ArrayList<Stage> a=new ArrayList<>(Arrays.asList(copy(data())));
            if(op>0){
                if(i==a.size()-1)i--;
                Stage q=copy(data())[i],p=a.get(i);
                q.from=(p.from+a.get(i+1).from)*.5;
                double b=q.bend,t=.5+.25*b;
                p.mB=q.mA=(p.mA+p.mB)*.5;p.autoB=q.autoA=p.autoA&&q.autoB;
                p.hzB=q.hzA=p.hzA+(p.hzB-p.hzA)*t;
                if(p.spreadEnd>=0)p.spreadEnd=q.spread=p.width(t);
                p.rateB=q.rateA=p.rate(t);p.bend=b/(2+b);q.bend=b/(2-b);
                a.add(++i,q);
            }else{
                if(a.size()<3||i==a.size()-1)throw new IllegalArgumentException("最終1Pと最低1区間は必要です");
                a.remove(i);a.get(0).from=0;
            }
            commit(a.toArray(new Stage[0]));select(idx(i),MODE);
        }catch(Exception ex){error(ex);}
    }
    static final Clipboard local=new Clipboard("Studio");
    Clipboard clipboard(){return GraphicsEnvironment.isHeadless()?local:Toolkit.getDefaultToolkit().getSystemClipboard();}
    String selectedText(){
        StringBuilder out=new StringBuilder();
        for(int r:table.getSelectedRows()){
            if(out.length()>0)out.append('\n');
            boolean first=true;
            for(int c:table.getSelectedColumns()){if(!first)out.append('\t');out.append(model.getValueAt(r,c));first=false;}
        }
        return out.toString();
    }
    void paste(String input,boolean clear,boolean down){
        int[] rr=table.getSelectedRows(),cc=table.getSelectedColumns();
        if(rr.length==0||cc.length==0)return;
        String[] lines=input.replace("\r","").split("\n",-1);
        int h=lines.length;if(h>1&&lines[h-1].isEmpty())h--;
        String[][] fields=new String[h][];
        for(int i=0;i<h;i++)fields[i]=lines[i].split("\t",-1);
        boolean fill=clear||down||h==1&&fields[0].length==1;
        Stage[] a=copy(data());boolean touched=false;
        for(int k=0;k<(fill?rr.length:h);k++){
            int r=fill?rr[k]:rr[0]+k;
            if(r>=a.length)throw new IllegalArgumentException("貼り付け先の行が不足しています");
            for(int l=0;l<(fill?cc.length:fields[k].length);l++){
                int j=fill?cc[l]:cc[0]+l;
                if(j>=names.length)throw new IllegalArgumentException("貼り付け先の列が不足しています");
                if(!editable(a,r,j)||down&&k==0)continue;
                String v=clear?"":down?model.getValueAt(rr[0],j).toString():fill?fields[0][0]:fields[k][l];
                write(a,r,j,v);touched=true;
            }
        }
        if(touched)commit(a);
    }
    void copyRows(){
        int[] selected=table.getSelectedRows();
        if(selected.length==0)return;
        int i=idx(selected[0]),j=idx(selected[selected.length-1]);
        owner.copiedRows=copy(Arrays.copyOfRange(data(),Math.min(i,j),Math.max(i,j)+1));
        report(selected.length+" 行をコピーしました。Ctrl+Shift+V で選択区間内に配置します。");
    }
    void insertRows(){
        if(owner.copiedRows==null)return;
        Stage[] bins=copy(owner.copiedRows),old=copy(data());
        int k=idx(selected());
        if(k==old.length-1||bins[bins.length-1].mode==1)
            throw new IllegalArgumentException("固定の最終1Pを除いて選択してください");
        double step=(old[k+1].from-old[k].from)/(bins.length+1);
        ArrayList<Stage> out=new ArrayList<>(Arrays.asList(old));
        for(int i=0;i<bins.length;i++){
            bins[i].from=old[k].from+step*(i+1);
            out.add(k+1+i,bins[i]);
        }
        commit(out.toArray(new Stage[0]));select(idx(k+1),MODE);
    }
    void command(String cmd){
        try{
            switch(cmd){
                case "copy":case "cut":
                    clipboard().setContents(new StringSelection(selectedText()),null);
                    if(cmd.equals("cut"))paste("",true,false);break;
                case "paste":paste((String)clipboard().getData(DataFlavor.stringFlavor),false,false);break;
                case "clear":paste("",true,false);break;
                case "down":paste("",false,true);break;
                case "undo":history(true);break;case "redo":history(false);break;
                case "row":table.setColumnSelectionInterval(0,names.length-1);break;
                case "insert":edit(1);break;
                case "rowsCopy":copyRows();break;
                case "rowsPaste":insertRows();break;
                case "delete":edit(-1);break;
                default:table.selectAll();
            }
        }catch(Exception ex){error(ex);}
    }
    void key(String stroke,String cmd){
        table.getInputMap(JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT).put(KeyStroke.getKeyStroke(stroke),cmd);
        table.getActionMap().put(cmd,new AbstractAction(){public void actionPerformed(ActionEvent e){command(cmd);}});
    }
    JButton button(JPanel bar,String name,Runnable run){
        JButton b=new JButton(name);b.addActionListener(e->{if(finish())try{run.run();}catch(Exception ex){error(ex);}});bar.add(b);return b;
    }
    void jump(boolean around){
        int r=selected(),i=idx(r);
        double low=data()[i].from,hi=i+1<data().length?data()[i+1].from:Math.max(Studio.top(owner.p()),low+5);
        double cut=dir>0?hi:low;
        if(around&&boundary(r,true)>0&&boundary(r,true)<data().length){low=cut-3;hi=cut+3;}
        owner.audition(dir,Math.max(0,low),Math.min(400,hi),repeat.isSelected());
    }
    void setBoundary(int k,double value){
        if(k<=0||k>=data().length)throw new IllegalArgumentException("この端点は固定です");
        Stage[] a=copy(data());a[k].from=value;commit(a);
    }
    void voltage(){
        Profile p=owner.p();boolean power=dir>0;
        JTextField base=new JTextField(fmt(power?p.basePower:p.baseBrake)),boost=new JTextField(fmt((power?p.boostPower:p.boostBrake)*100));
        JComboBox<String> policy=new JComboBox<>(new String[]{"手動指定を維持","全区間を自動に戻す","全区間を手動に固定"});
        JPanel g=new JPanel(new GridLayout(0,2,6,8));
        g.add(new JLabel("定電圧の開始 km/h（0＝最終1P）"));g.add(base);
        g.add(new JLabel("低速補償 %"));g.add(boost);g.add(new JLabel("電圧の扱い"));g.add(policy);
        if(JOptionPane.showConfirmDialog(this,g,"電圧制御   /   V/f 近似",JOptionPane.OK_CANCEL_OPTION)!=0)return;
        double b=Double.parseDouble(base.getText()),u=Double.parseDouble(boost.getText())/100;
        checkRange(b,0,400);checkRange(u,0,1);
        
        Stage[] a=copy(data());
        if(policy.getSelectedIndex()!=0)for(Stage s:a)s.autoA=s.autoB=policy.getSelectedIndex()==1;
        Profile.validate(a);undo.push(new Revision());if(undo.size()>80)undo.removeLast();redo.clear();
        if(power){p.basePower=b;p.boostPower=u;}else{p.baseBrake=b;p.boostBrake=u;}
        apply(a);
    }
    void spreadSettings(){
        int i=idx(selected());Stage[] a=copy(data());Stage s=a[i];
        if(s.mode!=0)throw new IllegalArgumentException("非同期の行を選択してください");
        JPanel g=new JPanel(new GridLayout(0,3,7,7));
        JComboBox<String> wave=new JComboBox<>(new String[]{"三角波","正弦波"});wave.setSelectedIndex(s.wave);
        JTextField share=new JTextField(fmt(s.vibratoShare*100));
        JTextField[][] f=new JTextField[3][2];
        g.add(new JLabel("拡散範囲・変調"));g.add(new JLabel("開始"));g.add(new JLabel("終了"));
        for(int k=0;k<3;k++){
            g.add(new JLabel(new String[]{"下限 Hz","上限 Hz","ビブラート Hz"}[k]));
            for(int c=0;c<2;c++){
                boolean l=(c==0)==(dir>0);double v=l?s.hzA:s.hzB,w=l?s.spread:s.widthB();
                f[k][c]=new JTextField(fmt(k==2?(l?s.rateA:s.rateB):k==0?v-w:v+w),9);g.add(f[k][c]);
            }
        }
        g.add(new JLabel("波形"));g.add(wave);g.add(new JLabel(""));
        g.add(new JLabel("ビブラート比率 %"));g.add(share);g.add(new JLabel("残りはランダム"));
        g.add(new JLabel("乱数更新 ms"));JTextField interval=new JTextField(fmt(s.intervalMs));g.add(interval);g.add(new JLabel("0＝搬送波1周期ごと"));
        if(JOptionPane.showConfirmDialog(this,g,"非同期の拡散   /   上下限から中心と幅を計算",JOptionPane.OK_CANCEL_OPTION)!=0)return;
        for(int k=0;k<2;k++){
            double l=Double.parseDouble(f[0][k].getText()),h=Double.parseDouble(f[1][k].getText()),v=(l+h)*.5,w=(h-l)*.5;
            double freq=Double.parseDouble(f[2][k].getText());
            if(w<0)throw new IllegalArgumentException("下限が上限を超えています");
            if((k==0)==(dir>0)){s.hzA=v;s.spread=w;s.rateA=freq;}else{s.hzB=v;s.spreadEnd=w;s.rateB=freq;}
        }
        s.intervalMs=Double.parseDouble(interval.getText());s.wave=wave.getSelectedIndex();s.vibratoShare=Double.parseDouble(share.getText())/100;
        commit(a);
    }
    Schedule(Studio main,int direction){
        super(new BorderLayout(0,4));owner=main;dir=direction;
        note=(dir>0?"力行　低速 → 高速":"制動　高速 → 低速")+"　｜　境界をドラッグ・ダブルクリックで数値入力・右クリックで試聴　｜　灰色の電圧は自動";
        model=new Grid();table=new JTable(model);plot=new PatternPlot(this);
        table.setRowHeight(28);
        table.setSurrendersFocusOnKeystroke(true);table.setCellSelectionEnabled(true);table.setSelectionMode(ListSelectionModel.SINGLE_INTERVAL_SELECTION);
        table.putClientProperty("terminateEditOnFocusLost",Boolean.TRUE);table.getTableHeader().setReorderingAllowed(false);
        table.setSelectionBackground(new Color(190,234,226));table.setSelectionForeground(owner.ink);
        DefaultTableCellRenderer cell=new DefaultTableCellRenderer(){
            public Component getTableCellRendererComponent(JTable t,Object v,boolean sel,boolean focus,int r,int c){
                super.getTableCellRendererComponent(t,v,sel,focus,r,c);
                boolean fixed=!model.isCellEditable(r,c),auto=automatic(r,c);
                setForeground(sel?owner.ink:auto||fixed?new Color(99,117,132):c==END?new Color(3,107,93):owner.ink);
                setBackground(sel?t.getSelectionBackground():auto||fixed?new Color(233,238,242):r%2==0?Color.WHITE:new Color(245,250,250));
                setToolTipText(auto?"V/f 自動値。数値で個別指定、Delete で自動に復帰":c==MS?"0 でキャリア周期ごとに更新":c==END?"この速度で次の変調へ移ります":null);
                return this;
            }
        };
        cell.setHorizontalAlignment(JLabel.CENTER);table.setDefaultRenderer(Object.class,cell);
        table.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
        for(int j=0;j<names.length;j++)table.getColumnModel().getColumn(j).setPreferredWidth(widths[j]);
        JComboBox<String> modes=new JComboBox<>(new String[]{"非同期","45P","27P","15P","9P","7P","5P","3P","広域3P","H3","H3T","H1"});
        modes.setEditable(true);table.getColumnModel().getColumn(MODE).setCellEditor(new DefaultCellEditor(modes));
        table.getColumnModel().getColumn(TYPE).setCellEditor(new DefaultCellEditor(new JComboBox<>(new String[]{"なし","ランダム","ビブラート","併用"})));
        table.setPreferredScrollableViewportSize(new Dimension(1140,226));table.setFillsViewportHeight(true);
        key("ctrl C","copy");key("ctrl X","cut");key("ctrl V","paste");key("ctrl D","down");key("ctrl A","all");
        key("ctrl shift C","rowsCopy");key("ctrl shift V","rowsPaste");key("ctrl Z","undo");key("ctrl Y","redo");key("DELETE","clear");key("shift SPACE","row");key("INSERT","insert");key("ctrl DELETE","delete");
        table.getSelectionModel().addListSelectionListener(e->plot.repaint());
        JPanel north=new JPanel(new BorderLayout());north.add(plot);north.add(info,"South");add(north,"North");JScrollPane view=new JScrollPane(table);view.setColumnHeaderView(table.getTableHeader());add(view);
        table.getTableHeader().setPreferredSize(new Dimension(1000,27));
        table.getTableHeader().setBackground(new Color(223,235,238));
        JPanel tools=new JPanel(new GridLayout(2,1)),a=Studio.row(),b=Studio.row();tools.add(a);tools.add(b);
        button(a,"区間を分割",()->edit(1));button(a,"行削除",()->edit(-1));button(a,dir<0?"力行からコピー":"制動からコピー",()->edit(0));
        button(a,"拡散の詳細",this::spreadSettings);button(a,"電圧制御",this::voltage);
        button(a,"特殊パルス",()->JOptionPane.showMessageDialog(this,owner.tabs.getComponentAt(12),"特殊パルス",JOptionPane.PLAIN_MESSAGE));
        button(b,"区間試聴",()->jump(false));button(b,"切替前後 ±3 km/h",()->jump(true));b.add(repeat);
        button(b,"現在速度を終了点に",()->setBoundary(boundary(selected(),true),owner.velocity));
        button(b,"全体表示",plot::reset);button(b,"元に戻す",()->history(true));button(b,"やり直す",()->history(false));
        button(b,"操作ガイド",()->JOptionPane.showMessageDialog(this,
                "変調欄は選択と直接入力に対応。非同期、2～999P、広域3P、H3、H3T、H1 を指定できます。\n"
                +"開始・終了は走行順です。終了速度を変えると次の開始速度も動きます。\n"
                +"青の帯が拡散範囲です。白丸で周波数を、縦線で切替速度を調整できます。\n"
                +"拡散の周期 0 は搬送波 1 周期ごとに乱数を更新します。\n"
                +"Ctrl+C / X / V   コピー・切り取り・貼り付け　　Ctrl+D   下方向にコピー\n"
                +"Ctrl+Z / Y   元に戻す・やり直す　　Delete   初期化（電圧は自動）\n"
                +"Insert   区間を分割　　Ctrl+Delete   行を削除　　Shift+Space   行を選択\n"
                +"Ctrl+Shift+C / V   設定行を複製して選択区間を等分し挿入　　F2   セルを編集",
                "パターン編集",JOptionPane.INFORMATION_MESSAGE));
        add(tools,"South");report(note);
    }
}
