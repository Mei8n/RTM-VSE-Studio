package jp.rtmvvvf;
import java.awt.*;
import java.util.Arrays;
import javax.swing.*;
import javax.swing.table.*;
import static jp.rtmvvvf.Orders.*;
import static jp.rtmvvvf.Config.G;

final class StudioOrders extends JPanel {
    final Studio s;
    final JCheckBox on=new JCheckBox("次数別の音を有効化");
    final JLabel status=new JLabel(" ");
    JTable tones,points,peaks,levels;
    final JTabbedPane details=new JTabbedPane();
    int chosen;
    boolean loading;
    Settings cfg(){return s.p().orders;}
    Line line(){return chosen<0||chosen>=cfg().lines.length?null:cfg().lines[chosen];}
    void alert(String msg){status.setForeground(new Color(170,58,33));status.setText(msg);status.setToolTipText(msg);}
    void apply(){
        cfg().check();s.snapshot();plot.repaint();
        status.setForeground(new Color(20,103,90));
        status.setText("次数 "+cfg().lines.length+" / 64     共振 "+cfg().peaks.length+" / 96"+(s.p().pwmEnabled?"":"    PWM オフ"));
    }
    // The binding keys are explicit schema fields. Column order never changes IDs.
    final class Grid extends AbstractTableModel {
        final int type;final String[] labels,keys;
        Grid(int t,String header,String fields){type=t;labels=header.split(" ");keys=fields.split(" ");}
        public int getColumnCount(){return labels.length;}
        public String getColumnName(int c){return labels[c];}
        public int getRowCount(){return type==0?cfg().lines.length:type==1?line()==null?0:line().curve.length:type==2?cfg().peaks.length:1;}
        Object obj(int i){return type==0?cfg().lines[i]:type==1?line().curve[i]:type==2?cfg().peaks[i]:cfg();}
        public Class<?> getColumnClass(int c){return type==0&&c>=16?Boolean.class:String.class;}
        public boolean isCellEditable(int i,int c){return !keys[c].equals("#");}
        public Object getValueAt(int i,int c){
            if(!isCellEditable(i,c))return ""+(i+1);
            try{
                Object o=obj(i);
                Object v=type==1?(Object)((double[])o)[c]:o.getClass().getDeclaredField(keys[c]).get(o);
                return v instanceof Double?Schedule.text((double)v):v instanceof Boolean?v:v.toString();
            }catch(Exception e){throw new IllegalStateException(e);}
        }
        public void setValueAt(Object value,int i,int c){
            if(loading||i<0||i>=getRowCount()||!isCellEditable(i,c))return;
            Object o=obj(i);String str=String.valueOf(value).trim();
            try{
                if(type==1){
                    double[] a=(double[])o;double old=a[c];
                    try{a[c]=Double.parseDouble(str);apply();}catch(RuntimeException e){a[c]=old;throw e;}
                }else{
                    java.lang.reflect.Field f=o.getClass().getDeclaredField(keys[c]);Object old=f.get(o);
                    try{
                        if(f.getType()==double.class)f.setDouble(o,Double.parseDouble(str));
                        else if(f.getType()==int.class)f.setInt(o,Integer.parseInt(str));
                        else if(f.getType()==boolean.class)f.setBoolean(o,Boolean.TRUE.equals(value));
                        else f.set(o,str);
                        apply();
                    }catch(Exception e){f.set(o,old);throw e;}
                }
            }catch(Exception e){alert("未反映　"+e.getMessage());}
            fireTableCellUpdated(i,c);
        }
    }
    JTable table(int type,String labels,String fields){
        JTable t=new JTable(new Grid(type,labels,fields));
        t.setRowHeight(24);t.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        t.setAutoResizeMode(type==0?JTable.AUTO_RESIZE_OFF:JTable.AUTO_RESIZE_ALL_COLUMNS);
        t.setPreferredScrollableViewportSize(new Dimension(500,type==3?40:118));
        t.setFillsViewportHeight(true);t.putClientProperty("terminateEditOnFocusLost",true);
        t.getTableHeader().setReorderingAllowed(false);
        for(int j=0;j<t.getColumnCount();j++)t.getColumnModel().getColumn(j).setPreferredWidth(j==0&&type==0?38:76);
        return t;
    }
    void choices(int c,String... options){
        tones.getColumnModel().getColumn(c).setCellEditor(new DefaultCellEditor(new JComboBox<String>(options)));
    }
    void select(JTable table,int i){
        if(i>=0&&i<table.getRowCount()){
            table.setRowSelectionInterval(i,i);table.scrollRectToVisible(table.getCellRect(i,0,true));
        }else table.clearSelection();
    }
    void load(int id){
        loading=true;
        for(JTable t:new JTable[]{tones,points,peaks,levels}){
            if(t.isEditing())t.getCellEditor().cancelCellEditing();
            ((Grid)t.getModel()).fireTableDataChanged();
        }
        chosen=Math.min(id,cfg().lines.length-1);select(tones,chosen);
        on.setSelected(cfg().enabled);
        loading=false;plot.repaint();
        status.setForeground(new Color(20,103,90));
        status.setText("次数 "+cfg().lines.length+" / 64     共振 "+cfg().peaks.length+" / 96");
    }
    JButton button(String name,Runnable action){
        JButton b=new JButton(name);
        b.addActionListener(e->{try{action.run();}catch(RuntimeException x){alert(x.getMessage());}});
        return b;
    }
    void insert(boolean copy){
        Settings a=cfg();int n=a.lines.length;
        if(n>=MAX)return;
        Line l=copy&&line()!=null?G.fromJson(G.toJson(line()),Line.class):new Line();
        a.lines=Arrays.copyOf(a.lines,n+1);a.lines[n]=l;load(n);apply();
    }
    void remove(){
        Settings a=cfg();if(line()==null)return;
        for(Peak p:a.peaks)if(p.src==chosen+1){alert("先にこの行を使う共振を削除してください");return;}
        for(Peak p:a.peaks)if(p.src>chosen+1)p.src--;
        System.arraycopy(a.lines,chosen+1,a.lines,chosen,a.lines.length-chosen-1);
        a.lines=Arrays.copyOf(a.lines,a.lines.length-1);load(chosen);apply();
    }
    void point(boolean add){
        if(line()==null)return;
        double[][] a=line().curve;int i=points.getSelectedRow(),n=a.length;
        if(add){
            if(n>=256)return;
            if(i<0)i=n-1;
            double[] x=a[i].clone();
            x[0]=i+1<n?(a[i+1][0]+x[0])*.5:Math.min(2000,x[0]+5);
            if(x[0]<=a[i][0]||i+1<n&&x[0]>=a[i+1][0])return;
            double[][] b=Arrays.copyOf(a,n+1);
            System.arraycopy(a,i+1,b,i+2,n-i-1);b[++i]=x;line().curve=b;
        }else{
            if(n<=1||i<0)return;
            System.arraycopy(a,i+1,a,i,n-i-1);line().curve=Arrays.copyOf(a,n-1);
        }
        ((Grid)points.getModel()).fireTableDataChanged();select(points,Math.min(i,line().curve.length-1));apply();
    }
    void peak(boolean add){
        Settings a=cfg();int n=a.peaks.length,i=peaks.getSelectedRow();
        if(add){
            if(line()==null||n>=POLES)return;
            a.peaks=Arrays.copyOf(a.peaks,n+1);Peak k=new Peak();k.src=chosen+1;a.peaks[n]=k;i=n;
        }else{
            if(i<0)return;
            System.arraycopy(a.peaks,i+1,a.peaks,i,n-i-1);a.peaks=Arrays.copyOf(a.peaks,n-1);
        }
        ((Grid)peaks.getModel()).fireTableDataChanged();select(peaks,Math.min(i,a.peaks.length-1));apply();
    }
    final JPanel plot=new JPanel(){
        protected void paintComponent(Graphics g0){
            Graphics2D g=(Graphics2D)g0.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
            int w=getWidth(),h=getHeight();
            g.setColor(new Color(21,37,48));g.fillRect(0,0,w,h);
            if(line()!=null){
                double[][] a=line().curve;double start=a[0][0],range=Math.max(.001,a[a.length-1][0]-start);
                for(int j=0;j<=100;j+=20){
                    int y=12+(h-40)*j/100;g.setColor(new Color(55,76,90));g.drawLine(38,y,w-12,y);
                    g.setColor(Color.lightGray);g.drawString(""+(-j),3,y+4);
                }
                g.setColor(Color.white);g.drawString(Schedule.text(start),38,h-7);
                g.drawString(Schedule.text(a[a.length-1][0])+" "+line().axis,w-102,h-7);
                for(int c=1;c<=2;c++){
                    g.setColor(c==1?new Color(74,222,181):new Color(255,183,106));g.setStroke(new BasicStroke(1.6f));
                    g.drawString(c==1?"車内":"車外",w/2-46+42*(c-1),h-7);
                    int px=0,py=0;
                    for(int i=0;i<a.length;i++){
                        int x=38+(int)((w-52)*(a[i][0]-start)/range),y=12-(int)((h-40)*Math.max(-100,a[i][c])/100);
                        if(i>0)g.drawLine(px,py,x,y);
                        int d=points.getSelectedRow()==i?8:4;
                        g.fillOval(x-d/2,y-d/2,d,d);px=x;py=y;
                    }
                }
            }
            g.dispose();
        }
    };
    StudioOrders(Studio owner){
        super(new BorderLayout(0,4));s=owner;
        tones=table(0,"No. 段 運転 横軸 出力× 搬送× 軸× 固定Hz 幅Hz 集中率 AM比 FM幅Hz 揺れHz 突入倍率 上昇ms 減衰ms 消音 単独",
            "# mode dir axis e c r offset bw core am fm rate hit rise decay mute solo");
        choices(2,"±","P","B");choices(3,"km/h","Hz");
        points=table(1,"横軸値 車内dB 車外dB 補正Hz 幅倍率","x in out delta scale");
        peaks=table(2,"入力No. 共振Hz Q 車内倍率 車外倍率 開始km/h 終了km/h 端幅km/h","src hz q in out from to fade");
        levels=table(3,"元音P 元音B 次数音 固体 車外直達 透過 短い反射 地下反射 個体差","original originalBrake level body direct leak echo tunnel scatter");
        JPanel head=Studio.row();head.add(on);head.add(button("＋ 次数",()->insert(false)));head.add(button("複製",()->insert(true)));
        head.add(button("削除",this::remove));head.add(status);add(head,"North");
        on.addActionListener(e->{if(!s.changing){cfg().enabled=on.isSelected();apply();}});
        JPanel upper=new JPanel(new BorderLayout());upper.add(new JScrollPane(tones));
        upper.add(new JLabel("  段  * 全段 ／ A 非同期 ／ S 同期全段 ／ 15・9・H3 等　　運転  P 力行 ／ B 制動 ／ ± 両方　　横にスクロールして突入・単独を編集"),"South");
        JPanel curve=new JPanel(new BorderLayout(5,0)),pair=new JPanel(new GridLayout(1,2,6,0));
        JPanel tools=Studio.row();tools.add(button("＋ 選択点の後",()->point(true)));tools.add(button("点を削除",()->point(false)));
        tools.add(new JLabel("  Hz 軸は出力周波数。−120 dB で消音。"));curve.add(tools,"North");
        pair.add(new JScrollPane(points));pair.add(plot);curve.add(pair);
        details.addTab("選択行の音量曲線",curve);
        JPanel p=new JPanel(new BorderLayout()),bar=Studio.row();
        bar.add(button("＋ 選択した次数に共振を追加",()->peak(true)));bar.add(button("共振を削除",()->peak(false)));
        bar.add(button("＋ 電磁力",()->{
            Settings a=cfg();int n=a.peaks.length;if(n>=POLES)return;
            Peak k=new Peak();k.src=0;k.in=.15;k.out=.18;k.q=6;
            a.peaks=Arrays.copyOf(a.peaks,n+1);a.peaks[n]=k;
            ((Grid)peaks.getModel()).fireTableDataChanged();select(peaks,n);apply();
        }));
        bar.add(new JLabel("  0 径方向   −1 楕円   −2 せん断   −3 スロット   −4 混合"));
        p.add(bar,"North");p.add(new JScrollPane(peaks));details.addTab("独立共振",p);
        JPanel mix=new JPanel(new BorderLayout());
        mix.add(new JLabel("  元音は従来の磁励音。固体・車外直達・透過・反射は追加した次数に適用します。"),"North");
        mix.add(new JScrollPane(levels));details.addTab("配分・伝搬",mix);
        JTextArea help=new JTextArea("周波数 ＝ |出力周波数 × 出力次数 ＋ キャリア × 搬送次数 ＋ 軸回転Hz × 軸次数 ＋ 固定Hz ＋ 補正Hz|\n"
            +"幅・集中率（0～1）で周辺の広がりを調整。AM比は振幅、FM幅は音響成分の微細な揺れ。PWM制御は変化しません。\n"
            +"突入倍率は切替時の追加量です。立ち上がりと指数減衰の積で変化します。指定段への切替時に発動（* は除外）。\n"
            +"共振の入力No.は正数で次数の行番号、0以下でPWMからの加振力。端幅は共振の有効区間の両端を滑らかにします。\n"
            +"音量曲線の端の値は範囲外にも適用されます。単独は次数内の比較用です。機械音は上部でオフにできます。\n"
            +"セルをダブルクリックして編集し Enter で確定。曲線の横軸値は昇順。変更後はプロジェクトを保存してください。");
        help.setEditable(false);help.setLineWrap(true);help.setMargin(new Insets(8,10,8,10));details.addTab("操作ガイド",new JScrollPane(help));
        JSplitPane split=new JSplitPane(JSplitPane.VERTICAL_SPLIT,upper,details);split.setResizeWeight(.49);
        split.setBorder(null);split.setDividerSize(6);add(split);
        tones.getSelectionModel().addListSelectionListener(e->{
            if(!loading&&!e.getValueIsAdjusting()){
                if(points.isEditing())points.getCellEditor().stopCellEditing();
                chosen=tones.getSelectedRow();((Grid)points.getModel()).fireTableDataChanged();plot.repaint();
            }
        });
        points.getSelectionModel().addListSelectionListener(e->plot.repaint());
        s.loads.add(()->load(0));s.tabs.addTab("次数・共振",this);
    }
}
