package jp.rtmvvvf;
import static jp.rtmvvvf.Config.*;
import static jp.rtmvvvf.Dsp.*;
import java.util.*;
import java.io.*;
import java.nio.file.*;
import java.awt.image.*;
import javax.swing.*;
import javax.imageio.ImageIO;
public class OrderExtras {
    static void need(boolean value){if(!value)throw new AssertionError();}
    static byte[] sample(Profile p,boolean in){
        Dsp d=new Dsp();Input[] arr={new Input(1,p,14,5,.65,0,in)};
        for(int j=0;j<42;j++)d.render(arr);
        return d.pcm;
    }
    public static void main(String[] args)throws Exception{
        Config c=Config.defaults();StudioPresets.install(c);
        Profile p=Pack.copy(c.profiles.get(StudioPresets.names[1]));
        p.motorEnabled=false;
        p.orders=new Orders.Settings();p.orders.enabled=true;p.orders.original=0;
        Orders.Peak k=new Orders.Peak();p.orders.peaks=new Orders.Peak[]{k};
        k.in=0;k.out=1;k.hz=1200;k.q=3;
        for(boolean h:new boolean[]{false,true}){
            p.hq=h;byte[] prev=null;
            for(int src=0;src>=-4;src--){
                k.src=src;p.check();byte[] x=sample(p,false);
                need(!Arrays.equals(x,new byte[x.length])&&!Arrays.equals(x,prev));prev=x;
                byte[] z=sample(p,true);need(Arrays.equals(z,new byte[z.length]));
            }
        }
        System.out.println("Separate force paths 4x/8x and receiver isolation OK");
        p.power[0].hzA=200;p.power[0].hzB=500;p.power[0].bend=.8;
        need(Math.abs(p.carrier(.5*p.power[1].from,5)-410)<1e-6);
        final Profile curve=p;
        SwingUtilities.invokeAndWait(()->{
            for(Object key:new ArrayList<Object>(UIManager.getDefaults().keySet()))
                if(key.toString().endsWith(".font"))UIManager.put(key,new javax.swing.plaf.FontUIResource("Dialog",java.awt.Font.PLAIN,14));
            Studio ui=new Studio();
            try{
                ui.profile.setSelectedItem(StudioPresets.names[1]);ui.tabs.setSelectedIndex(22);
                StudioOrders g=(StudioOrders)ui.tabs.getComponentAt(22);
                for(JTable t:new JTable[]{g.tones,g.points,g.peaks,g.levels})
                    ((JScrollPane)t.getParent().getParent()).setColumnHeaderView(t.getTableHeader());
                ui.setSize(ui.getPreferredSize());StudioTest.layout(ui);g.select(g.tones,10);StudioTest.layout(ui);
                BufferedImage shot=new BufferedImage(ui.getWidth(),ui.getHeight(),BufferedImage.TYPE_INT_RGB);
                ui.printAll(shot.createGraphics());if(args.length>0)ImageIO.write(shot,"png",new File(args[0]));
                ui.p().power=copy(curve.power);ui.loadControls();ui.power.table.setRowSelectionInterval(0,0);ui.power.edit(1);
                for(int i=0;i<230;i++)need(Math.abs(ui.current.carrier(i*.1,5)-curve.carrier(i*.1,5))<.01);
            }catch(Exception err){throw new RuntimeException(err);}finally{ui.clock.stop();}
        });
        System.out.println("Carrier shape retained after split OK");
        p=c.profiles.get(StudioPresets.names[0]);
        Loops bank=Pack.pair(p,x->{});
        File f=File.createTempFile("bank",".zip");Pack.save(f,z->Pack.bank(z,bank));
        Loops read=Pack.read(f);need(read.cabin!=null&&read.count==12);need(f.delete());
        need(!Arrays.equals(read.roll[4],read.cabin.roll[4]));
        Config doc=new Config();doc.profiles.put("dual",p);doc.defaultProfile="dual";p.loops=read;p.useLoops=true;
        new Project(doc).save(f);Profile result=Project.load(f).config.profiles.get("dual");need(f.delete());
        need(Arrays.equals(result.loops.cabin.brake[5],read.cabin.brake[5]));
        Loops.Player pl=new Loops.Player();pl.begin(new Input(1,result,55,5,.65,0,true));
        double sum=0;for(int u=0;u<2000;u++)sum+=Math.abs(pl.sample(.8));need(sum>0);
        System.out.println("Dual bank bake, WAV bank and project round trip, player OK");
    }
}
