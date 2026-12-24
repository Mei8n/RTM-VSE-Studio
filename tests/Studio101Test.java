package jp.rtmvvvf;

import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.*;
import javax.swing.*;
import static jp.rtmvvvf.Config.*;
import static jp.rtmvvvf.Schedule.*;

public final class Studio101Test {
    static void expect(boolean value,String what){if(!value)throw new AssertionError(what);}
    static void eq(double x,double y,String what){expect(Math.abs(x-y)<1e-6,what+" "+x+" expected "+y);}
    static void stroke(Schedule view,String key){
        Object id=view.table.getInputMap(JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT).get(KeyStroke.getKeyStroke(key));
        Action action=view.table.getActionMap().get(id);
        expect(action!=null,"shortcut "+key);
        action.actionPerformed(new ActionEvent(view.table,0,key));
    }
    static void layout(Container p){p.doLayout();for(Component c:p.getComponents())if(c instanceof Container)layout((Container)c);}
    static void render(Studio s,int id){
        s.tabs.setSelectedIndex(id);s.refresh();
        expect(s.tabs.getSelectedIndex()==id,"unavailable "+id);
        s.setSize(s.getPreferredSize());layout(s);
        BufferedImage img=new BufferedImage(s.getWidth(),s.getHeight(),BufferedImage.TYPE_INT_RGB);
        Graphics2D g=img.createGraphics();s.printAll(g);g.dispose();
    }
    static void click(PatternPlot p,int id,int x,int y){
        p.dispatchEvent(new MouseEvent(p,id,System.currentTimeMillis(),0,x,y,1,false,MouseEvent.BUTTON1));
    }
    static void check(Studio s)throws Exception{
        expect(ProjectBar.projectName("例.VSESTUDIO")&&ProjectBar.projectName("例.RTMSTUDIO"),"suffix");
        expect(ProjectBar.saveTarget(new File("例.rtmstudio")).getName().equals("例.vsestudio"),"legacy save target");
        expect(ProjectBar.saveTarget(new File("例")).getName().equals("例.vsestudio"),"default suffix");
        expect(s.projects.file==null&&s.silentStart()&&s.profile.getParent()==null,"empty startup");
        expect(!s.tabs.isEnabledAt(9),"legacy page visible");
        s.tabs.setSelectedIndex(9);expect(s.tabs.getSelectedIndex()==26,"legacy clip page redirect");
        double saved=s.p().modal.platform;
        s.compareExterior.doClick(0);eq(s.current.modal.platform,0,"bypass platform");
        eq(s.current.modal.detail,0,"bypass radiation");eq(s.p().modal.platform,saved,"stored value");
        s.compareExterior.doClick(0);eq(s.current.modal.platform,saved,"restore platform");
        expect(s.tabs.nav.length==6&&s.tabs.groups[5].equals("出力"),"categories");
        for(int[] ids:s.tabs.pages)for(int id:ids)if(s.tabs.isEnabledAt(id))render(s,id);
        for(Motor.Coupling type:new Motor.Coupling[]{Motor.Coupling.WN,Motor.Coupling.TD}){
            s.setCoupling(type);render(s,type==Motor.Coupling.WN?13:14);
        }
        s.p().modal.enabled=false;s.loadControls();render(s,22);
        s.projects.install(new Project(Project.blank()),null);
        s.easy.preset();s.easy.apply();
        Schedule p=s.power,b=s.brake;
        int last=p.data().length-1;
        expect(last==4&&b.data().length==5&&p.data()[0].autoA,"generated defaults");
        eq(b.idx(0),last,"descending order");
        b.model.setValueAt("31.25",last,START);
        eq(s.p().brake[1].from,31.25,"brake boundary");expect(b.model.getValueAt(last-1,END).equals("31.25"),"adjacent rows");
        b.select(last,HZA);b.paste("910\t460",false,false);
        eq(b.data()[0].hzA,460,"brake exit");eq(b.data()[0].hzB,910,"brake entry");
        b.paste("80\t40",false,false);stroke(b,"ctrl Z");eq(b.data()[0].hzB,910,"undo");
        stroke(b,"ctrl Y");eq(b.data()[0].hzB,80,"redo");stroke(b,"ctrl Z");
        p.model.setValueAt("13.4",0,VA);
        s.p().ratio=4;s.snapshot();eq(p.data()[0].mA,.134,"override");
        double prior=p.data()[0].mB;
        p.model.setValueAt("21.5",0,END);expect(p.data()[0].mB!=prior,"voltage refresh");
        eq(p.data()[0].mB,p.data()[1].mA,"continuous");p.select(0,VA);stroke(p,"DELETE");expect(p.data()[0].autoA,"restore automatic");
        p.select(0,HZA);p.paste("750\t1000",false,false);
        p.select(0,TYPE);p.paste("ビブラート\t250\t0",false,false);
        Stage t=p.data()[0];t.rateA=12;t.rateB=24;
        eq(s.p().spread(10.75,5),125,"taper");eq(s.p().carrier(10.75,5),875,"centre");
        eq(s.p().spread(10.75,5)+s.p().carrier(10.75,5),1000,"upper bound");
        p.select(0,MODE);p.edit(1);eq(s.p().carrier(10.75,5),875,"split carrier");eq(s.p().spread(10.75,5),125,"split spread");
        p.select(0,WA);p.table.setRowSelectionInterval(0,1);stroke(p,"ctrl D");eq(p.data()[1].spread,250,"fill");
        stroke(p,"ctrl Z");p.select(0,HZA);stroke(p,"ctrl C");b.select(last,HZA);stroke(b,"ctrl V");eq(b.data()[0].hzB,750,"clipboard");
        p.select(0,HZA);p.table.setRowSelectionInterval(0,1);p.paste("765",false,false);eq(p.data()[1].hzA,765,"fill selection");
        p.select(0,HZA);String before=G.toJson(p.data());
        try{p.paste("795\tA",false,false);throw new AssertionError("accepted invalid");}catch(NumberFormatException ok){}
        expect(G.toJson(p.data()).equals(before),"paste atomic");
        render(s,1);PatternPlot graph=p.plot;
        int from=graph.x(p.data()[1].from),to=graph.x(12);
        click(graph,MouseEvent.MOUSE_PRESSED,from,8);click(graph,MouseEvent.MOUSE_DRAGGED,to,8);click(graph,MouseEvent.MOUSE_RELEASED,to,8);
        expect(Math.abs(p.data()[1].from-12)<.12,"drag boundary "+p.data()[1].from);
        render(s,2);expect(b.plot.x(30)<b.plot.x(5),"brake plot direction");
        java.lang.reflect.Field guard=Audio.class.getDeclaredField("retry");guard.setAccessible(true);guard.setLong(s.audio,System.nanoTime()+10000000000L);
        b.select(last-1,END);b.repeat.setSelected(true);b.jump(true);
        eq(s.rangeStart,34.25,"brake start");eq(s.rangeEnd,28.25,"brake end");
        s.velocity=28;s.refresh();eq(s.velocity,34.25,"loop");s.play.doClick(0);expect(s.rangeDirection==0,"stop");
        s.tabs.setSelectedIndex(26);
        Path file=Files.createTempFile("vse-日本語",".vsestudio");
        try{
            Project.capture(s).save(file.toFile());Project q=Project.load(file.toFile());
            s.projects.install(q,file.toFile());expect(s.tabs.getSelectedIndex()==26,"new tab reload");
            eq(s.p().power[0].vibratoShare,1,"vibrato persisted");expect(s.p().power[0].autoA,"auto persisted");
        }finally{Files.deleteIfExists(file);}
        System.out.println("Studio 0.10.1-r2: GUI pages, automatic voltage, travel direction, edit, clipboard, graph, loop and save OK");
    }
    static void dsp(){
        Dsp.Voice v=new Dsp.Voice(1);
        for(int shape=0;shape<2;shape++){
            v.vibPhase=0;double min=1e6,max=-min;
            for(int i=0;i<Dsp.SR;i++){
                double k=v.vibrato(10./Dsp.SR,50,shape);min=Math.min(min,k);max=Math.max(max,k);
            }
            eq(min,-50,"lower");eq(max,50,"upper");
        }
        Profile p=StudioModal.example();p.ripple=0;Stage t=p.power[0];t.hzA=t.hzB=750;t.spread=50;t.rateA=t.rateB=10;
        for(double share:new double[]{0,1,.5}){
            t.vibratoShare=share;
            Dsp d=new Dsp();d.trace=new Dsp.Trace();
            Dsp.Input[] list={new Dsp.Input(1,p,8,5,.7,0,false)};
            double min=1e6,max=-min;
            for(int i=0;i<35;i++){d.render(list);if(i>=10){min=Math.min(min,d.trace.fc);max=Math.max(max,d.trace.fc);}}
            expect(min>=699.999&&max<=800.001&&max-min>15,"modulation bounds "+min+" "+max);
        }
        System.out.println("48 kHz PWM: triangle, sine, random, vibrato and combined spread OK");
    }
    public static void main(String[] args)throws Exception{
        SwingUtilities.invokeAndWait(()->{Studio s=new Studio();try{check(s);}catch(Exception e){throw new RuntimeException(e);}finally{s.clock.stop();}});
        dsp();
    }
}
