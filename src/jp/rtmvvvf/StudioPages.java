package jp.rtmvvvf;

import java.awt.*;
import javax.swing.*;
import java.util.ArrayList;

/** Stable legacy page IDs for old documents. The visible hierarchy is independent. */
final class StudioPages extends JPanel {
    final String[] groups={"車両","VVVF","モーター","駆動装置","音響","出力"};
    final int[][] pages={{3},{0,1,2,5,6},{7,23,20,11,22},{16,15,13,14,17},{26,19,24,21,25,8,4},{10,27}};
    final ArrayList<Component> items=new ArrayList<>();
    final ArrayList<String> titles=new ArrayList<>();
    final JPanel primary=new JPanel(new GridLayout(1,6,2,0)),secondary=Studio.row();
    final JPanel body=new JPanel(new CardLayout());
    final JButton[] nav=new JButton[6];
    final int[] selected={3,0,7,16,26,10};
    final Color navy=new Color(25,52,69),teal=new Color(12,113,103);
    int active=0,group=1;boolean orders=true,ready;
    Motor.Coupling coupling;
    final Studio s;
    StudioPages(Studio s){
        super(new BorderLayout(0,4));this.s=s;
        JPanel head=new JPanel(new BorderLayout());head.add(primary,"North");head.add(secondary);
        secondary.setBackground(new Color(226,235,238));
        for(int i=0;i<6;i++){
            int j=i;nav[i]=button(groups[i],true);
            nav[i].addActionListener(e->setSelectedIndex(selected[j]));primary.add(nav[i]);
        }
        add(head,"North");add(body);
    }
    JButton button(String label,boolean main){
        JButton b=new JButton(label);b.setContentAreaFilled(false);b.setOpaque(true);
        b.setFont(b.getFont().deriveFont(main?Font.BOLD:Font.PLAIN,main?16f:14f));
        b.setBorder(BorderFactory.createEmptyBorder(main?8:5,main?16:10,main?8:5,main?16:10));
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));return b;
    }
    void addTab(String label,Component c){titles.add(label);items.add(c);}
    void insertTab(String label,Icon icon,Component c,String hint,int index){titles.add(index,label);items.add(index,c);}
    Component getComponentAt(int index){return items.get(index);}
    String getTitleAt(int index){return titles.get(index);}
    int getSelectedIndex(){return active;}
    boolean isEnabledAt(int index){
        if(index==13)return coupling==Motor.Coupling.WN;
        if(index==14)return coupling==Motor.Coupling.TD;
        if(index==22)return orders;
        return index!=9&&index!=12&&index!=18;
    }
    void setEnabledAt(int index,boolean enabled){
        if(index==22)orders=enabled;
        coupling=s.p().coupling;
        if(ready)setSelectedIndex(active);
    }
    void build(JComponent effects,JComponent export){
        titles.set(3,"車両諸元");titles.set(7,"形式・回転音");titles.set(10,"RTM 用パック");
        titles.set(23,"電磁加振・構造");titles.set(4,"補正・空間");titles.set(19,"電磁音");
        addTab("ミキサー",effects);addTab("WAV・設定ファイル",export);
        for(int[] ids:pages)for(int id:ids)body.add(items.get(id),Integer.toString(id));
        ready=true;setSelectedIndex(0);
    }
    void setSelectedIndex(int target){
        if(!ready)return;
        if(target==12)target=1;
        if(target==9)target=26;
        if(target==18||target==22&&!orders)target=23;
        if(!isEnabledAt(target))target=16;
        if(target<0||target>=items.size())target=0;
        if(active!=target){s.power.finish();s.brake.finish();}
        for(int i=0;i<pages.length;i++)for(int id:pages[i])if(id==target)group=i;
        selected[group]=active=target;
        for(int i=0;i<6;i++){nav[i].setForeground(Color.WHITE);nav[i].setBackground(group==i?teal:navy);}
        secondary.removeAll();
        for(int id:pages[group])if(isEnabledAt(id)){
            JButton b=button(titles.get(id),false);
            b.setBackground(id==active?Color.WHITE:secondary.getBackground());b.setForeground(id==active?teal:navy);
            if(id==active)b.setFont(b.getFont().deriveFont(Font.BOLD));
            b.addActionListener(e->setSelectedIndex(id));secondary.add(b);
        }
        ((CardLayout)body.getLayout()).show(body,Integer.toString(active));
        secondary.revalidate();secondary.repaint();body.repaint();
    }
}
