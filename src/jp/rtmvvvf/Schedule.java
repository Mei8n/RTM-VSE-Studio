package jp.rtmvvvf;
import javax.swing.*;
import javax.swing.table.*;
import java.awt.*;
import java.util.*;
import static jp.rtmvvvf.Config.*;

final class Schedule extends JPanel {
    final Studio owner;final int dir;
    final JLabel info=new JLabel();
    final Grid model=new Grid();
    final JTable table=new JTable(model);
    final String note="0 非同期　／　2～999 同期　／　W3 広域 2L　／　H3 日立 3L・角度固定　／　H3T 時間固定　／　H1 可変1P　／　1 最終1P";
    Stage[] data(){return owner.p().rows(dir);}
    static String text(double n){return java.math.BigDecimal.valueOf(n).stripTrailingZeros().toPlainString();}
    class Grid extends AbstractTableModel {
        final String[] names={"開始 km/h","パルス","始点 Hz","終点 Hz","拡散 ±Hz","周期 ms","電圧 開始%","電圧 終了%","音量 %","曲がり %"};
        public String getColumnName(int col){return names[col];}
        public int getColumnCount(){return names.length;}
        public int getRowCount(){return owner==null?0:data().length;}
        public boolean isCellEditable(int i,int j){
            if(i==0 && j==0)return false;
            if(i==getRowCount()-1)return j==0||j==6;
            if(j==9)return data()[i].mode==0;
            return j<2||j>5||data()[i].mode==0;
        }
        public Object getValueAt(int i,int j){
            Stage s=data()[i];
            if(j==1)return s.mode<0?s.name():Integer.toString(s.mode);
            if(j>1&&!isCellEditable(i,j))return "—";
            double[] v={s.from,0,s.hzA,s.hzB,s.spread,s.intervalMs,s.mA*100,s.mB*100,s.gain*100,s.bend*100};
            return text(Math.round(v[j]*100000.)/100000.);
        }
        public void setValueAt(Object val,int i,int j){
            if(!isCellEditable(i,j))return;
            try{
                Stage[] a=copy(data()); Stage s=a[i];
                String raw=val.toString().trim().toUpperCase(Locale.ROOT);
                double v;
                if(j==1&&raw.equals("H3"))v=H3;
                else if(j==1&&raw.equals("H3T"))v=H3T;
                else if(j==1&&raw.equals("H1"))v=H1;
                else v=j==1&&raw.equals("W3")?WIDE:Double.parseDouble(raw.replaceAll("P$",""));
                switch(j){
                    case 0:s.from=v;break;
                    case 1:
                        if(!Double.isFinite(v)||v!=(int)v)throw new IllegalArgumentException("整数または W3・H3・H3T・H1 を入力してください");
                        s.mode=(int)v;break;
                    case 2:s.hzA=v;break;case 3:s.hzB=v;break;
                    case 4:s.spread=v;break;case 5:s.intervalMs=v;break;
                    case 6:s.mA=v/100;if(s.mode==1)s.mB=s.mA;break;case 7:s.mB=v/100;break;case 8:s.gain=v/100;break;case 9:s.bend=v/100;break;
                }
                replace(a,i);
            }catch(Exception ex){error(ex);}
        }
    }
    void error(Exception ex){info.setForeground(new Color(165,44,31));info.setText("未反映  "+ex.getMessage());}
    void replace(Stage[] a,int i){
        Profile.validate(a);
        if(dir<0)owner.p().brake=a;else owner.p().power=a;
        owner.snapshot();model.fireTableDataChanged();info.setForeground(owner.ink);info.setText(note);
        table.setRowSelectionInterval(i,i);
    }
    void edit(int op){
        if(table.isEditing())table.getCellEditor().stopCellEditing();
        int i=table.getSelectedRow();
        try{
            ArrayList<Stage> a=new ArrayList<Stage>(Arrays.asList(copy(data())));
            if(op==0){
                if(JOptionPane.showConfirmDialog(this,"反対側の設定をこの表にコピーしますか？","コピー",JOptionPane.YES_NO_OPTION)==0)
                    replace(copy(owner.p().rows(-dir)),0);
                return;
            }
            if(op>0){
                if(i<0||i==a.size()-1)i=a.size()-2;
                Stage q=copy(data())[i];
                q.from=(q.from+a.get(i+1).from)*.5;
                q.from=Math.round(q.from*10000.)/10000.;
                double mid=(q.mA+q.mB)*.5;a.get(i).mB=mid;q.mA=mid;
                double bend=q.bend;
                mid=q.hzA+(q.hzB-q.hzA)*(.5+.25*bend);
                a.get(i).bend=bend/(2+bend);q.bend=bend/(2-bend);a.get(i).hzB=mid;q.hzA=mid;
                a.add(++i,q);
            }else{
                if(i<0||i==a.size()-1||a.size()<3)throw new IllegalArgumentException("最終行以外の削除する区間を選んでください");
                a.remove(i);a.get(0).from=0;
            }
            replace(a.toArray(new Stage[0]),i);
        }catch(Exception e){error(e);}
    }
    Schedule(Studio main,int direction){
        super(new BorderLayout(0,6));owner=main;dir=direction;
        table.setRowHeight(26);table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.putClientProperty("terminateEditOnFocusLost",Boolean.TRUE);
        table.getTableHeader().setReorderingAllowed(false);
        table.setSelectionBackground(new Color(195,229,222));table.setSelectionForeground(owner.ink);
        DefaultTableCellRenderer cell=new DefaultTableCellRenderer();
        cell.setHorizontalAlignment(SwingConstants.CENTER);table.setDefaultRenderer(Object.class,cell);
        table.setPreferredScrollableViewportSize(new Dimension(860,245));
        table.setFillsViewportHeight(true);JScrollPane view=new JScrollPane(table);view.setColumnHeaderView(table.getTableHeader());add(view);
        info.setText(note);info.setFont(info.getFont().deriveFont(12f));add(info,"North");
        JPanel tools=Studio.row();JButton split=new JButton("選択区間を分割"),remove=new JButton("行削除"),clone=new JButton(dir<0?"力行からコピー":"制動からコピー");
        split.addActionListener(e->edit(1));remove.addActionListener(e->edit(-1));clone.addActionListener(e->edit(0));
        tools.add(split);tools.add(remove);tools.add(clone);
        tools.add(new JLabel("曲がり −100～100%　正は早め、負は遅め、0 は直線（非同期）"));
        add(tools,"South");
    }
}
