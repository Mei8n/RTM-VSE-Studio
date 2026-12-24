package jp.rtmvvvf;

import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;
import static jp.rtmvvvf.Config.*;
import static jp.rtmvvvf.Dsp.*;

// Studio document, independent of game JSON and the motor-only WAV bank.
// Store decoded samples so opening a document never launches an external decoder.
final class Project {
    static final String EMPTY="新規・空の音色",FORMAT="RTM Drive Studio";
    static final int JSON_LIMIT=16*1024*1024;
    String format;int version;
    Config config;
    Map<String,Media> media=new LinkedHashMap<>();
    boolean pairBank,inside=true,auto=true,hold,visual,aux,autoSpec=true;
    double time,velocity;
    int notch,view=1,tab,kind=1,bank;
    String tag="train01",targetSpeed="80",order="6",measured="391.09";
    int sound=-1,sync,target;
    String[] draft;
    static final class Media {
        String clip,ir,joint,cp,loops;
        boolean useLoops,cpTest,dual;
        int count;
    }
    Project(){}
    Project(Config c){format=FORMAT;version=1;config=c;}
    static Config blank(){
        Config c=new Config();c.defaultProfile=EMPTY;c.master=1;
        Profile p=new Profile();p.standardLevels();p.modal.paths=.61;p.modal.hall=.48;p.modal.rt60=.68;p.modal.enabled=true;p.modal.syncBody=true;p.modal.rtmExterior=true;p.modal.exteriorFX=true;p.modal.soft=.72;p.modal.vehicle=true;p.field.enabled=true;p.pwmEnabled=p.motorEnabled=p.clipOn=false;
        p.power=new Stage[]{async(0,360,360,0,.1,1),off(60)};
        p.sync=true;for(Stage stage:p.power)stage.automatic();p.brake=copy(p.power);p.recalc();c.profiles.put(EMPTY,p);return c;
    }
    static void link(Profile from,Profile to){
        to.clip=from.clip;to.custom=from.custom;to.cp=from.cp;to.joint=from.joint;
        to.loops=from.loops;to.useLoops=from.useLoops;to.cpTest=from.cpTest;
        to.clipName=from.clipName;to.irName=from.irName;to.jointName=from.jointName;to.cpName=from.cpName;
    }
    // Keep the data arrays immutable and share them with the background writer.
    static Project capture(Studio s){
        Config c=G.fromJson(G.toJson(s.cfg),Config.class);
        for(String k:c.profiles.keySet())link(s.cfg.profiles.get(k),c.profiles.get(k));
        Project d=new Project(c);
        d.pairBank=s.pairBank.isSelected();d.inside=s.cabin.isSelected();d.auto=s.cycle.isSelected();d.hold=s.hold.isSelected();
        d.velocity=s.velocity;d.time=s.t;d.notch=s.notch.getSelectedIndex();
        d.tab=s.tabs.getSelectedIndex();d.view=s.monitor.view;d.visual=s.visual.isSelected();
        d.tag=s.packTag.getText();d.kind=s.packKind.getSelectedIndex();d.aux=s.aux.isSelected();
        d.targetSpeed=s.peakSpeed.getText();d.order=s.peakOrder.getText();d.measured=s.measured.getText();
        d.autoSpec=s.autoSpec.isSelected();d.bank=s.bank.getSelectedIndex();
        Easy e=s.easy;d.sound=e.sound.getSelectedIndex();d.sync=e.sync.getSelectedIndex();d.target=e.target.getSelectedIndex();
        d.draft=new String[]{e.start.getText(),e.end.getText(),e.valley.getText(),e.cut.getText(),e.off.getText(),e.spread.getText()};
        return d;
    }
    void check(){
        if(!FORMAT.equals(format)||version!=1)throw new IllegalArgumentException("未対応のプロジェクト形式です");
        config.check();
        for(String k:config.profiles.keySet())if(k==null||k.trim().isEmpty())throw new IllegalArgumentException("音色名が空です");
        checkRange(velocity,0,400);checkRange(time,0,10000);checkRange(notch,0,13);
        checkRange(tab,0,27);checkRange(view,0,4);checkRange(kind,0,1);
        checkRange(bank,0,Samples.bank.rows.length-1);checkRange(sound,-1,5);checkRange(sync,0,5);checkRange(target,0,2);
        if(sound>=0&&(draft==null||draft.length!=6))throw new IllegalArgumentException("かんたん設定が不正です");
    }
    static void put(ZipOutputStream zip,String path,float[] values)throws IOException{
        if(values==null)return;
        if(values.length==0||values.length>60*SR)throw new IOException("音声の長さが不正です");
        ByteBuffer b=ByteBuffer.allocate(4*values.length).order(ByteOrder.LITTLE_ENDIAN);
        b.asFloatBuffer().put(values);Pack.put(zip,path,b.array());
    }
    void save(File f)throws Exception{
        check();
        Pack.save(f,z->{
            int index=0;media.clear();
            for(Map.Entry<String,Profile> row:config.profiles.entrySet()){
                String dir="media/"+index+++"/";
                Profile p=row.getValue();Media m=new Media();media.put(row.getKey(),m);
                if(p.clip!=null){m.clip=p.clipName;put(z,dir+"clip.f32",p.clip);}
                if(p.cp!=null){m.cp=p.cpName;m.cpTest=p.cpTest;put(z,dir+"cp.f32",p.cp);}
                if(p.joint!=null){m.joint=p.jointName;put(z,dir+"joint.f32",p.joint);}
                if(p.custom!=null){m.ir=p.irName;put(z,dir+"ir.f32",p.custom.samples);}
                if(p.loops!=null){
                    m.dual=p.loops.cabin!=null;m.count=p.loops.count;m.loops=p.loops.name;m.useLoops=p.useLoops;
                    for(int i=0;i<m.count;i++)for(int t=0;t<3;t++){
                        float[] a=p.loops.get(i,t);
                        if(a==null||a.length!=p.loops.roll[i].length||a.length>4*SR)throw new IOException("モーター素材が不完全です");
                        put(z,dir+Pack.id(i,t)+".f32",a);
                        if(m.dual){
                            float[] cab=p.loops.cabin.get(i,t);
                            if(cab==null||cab.length!=a.length)throw new IOException("車内外の長さが一致しません");
                            put(z,dir+"cabin/"+Pack.id(i,t)+".f32",cab);
                        }
                    }
                }
            }
            byte[] text=G.toJson(this).getBytes(StandardCharsets.UTF_8);
            if(text.length>JSON_LIMIT)throw new IOException("設定が大きすぎます");
            Pack.put(z,"project.json",text);
        });
    }
    static byte[] read(ZipFile z,String path,int max)throws IOException{
        ZipEntry entry=z.getEntry(path);
        if(entry==null||entry.getSize()<=0||entry.getSize()>max)throw new IOException("項目がないか長さが不正です  "+path);
        byte[] data=new byte[(int)entry.getSize()];
        try(DataInputStream in=new DataInputStream(z.getInputStream(entry))){
            in.readFully(data);
            CRC32 crc=new CRC32();crc.update(data);
            if(in.read()!=-1||crc.getValue()!=entry.getCrc())throw new IOException("データが破損しています  "+path);
        }
        return data;
    }
    static float[] audio(ZipFile z,String path,int limit)throws IOException{
        byte[] bytes=read(z,path,limit*4);
        if(bytes.length%4!=0)throw new IOException("PCMの長さが不正です");
        float[] a=new float[bytes.length/4];
        ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer().get(a);
        for(float v:a)if(!Float.isFinite(v))throw new IOException("音声が不正です");
        return a;
    }
    static Project load(File file)throws IOException{
        try(ZipFile z=new ZipFile(file)){
            Project d=G.fromJson(new String(read(z,"project.json",JSON_LIMIT),StandardCharsets.UTF_8),Project.class);
            d.check();
            if(!d.media.keySet().equals(d.config.profiles.keySet()))throw new IOException("素材の一覧が不正です");
            long total=0;
            for(Enumeration<? extends ZipEntry> e=z.entries();e.hasMoreElements();){
                long size=e.nextElement().getSize();
                if(size<0||(total+=size)>Runtime.getRuntime().maxMemory()/2)throw new IOException("プロジェクトを開くためのメモリが不足しています");
            }
            int index=0;
            for(Map.Entry<String,Media> item:d.media.entrySet()){
                Profile p=d.config.profiles.get(item.getKey());Media m=item.getValue();
                String dir="media/"+index+++"/";
                if(m.clip!=null){p.clipName=m.clip;p.clip=audio(z,dir+"clip.f32",60*SR);}
                if(m.cp!=null){p.cpName=m.cp;p.cp=audio(z,dir+"cp.f32",60*SR);p.cpTest=m.cpTest;}
                if(m.joint!=null){p.jointName=m.joint;p.joint=audio(z,dir+"joint.f32",60*SR);}
                if(m.ir!=null){p.irName=m.ir;p.custom=new Response.Kernel(audio(z,dir+"ir.f32",Response.MAX*N));}
                if(m.loops!=null){
                    checkRange(m.count,1,Loops.REF.length);p.loops=new Loops(m.count,m.loops);p.useLoops=m.useLoops;if(m.dual)p.loops.cabin=new Loops(m.count,m.loops);
                    for(int i=0;i<m.count;i++)for(int t=0;t<3;t++){
                        float[] a=audio(z,dir+Pack.id(i,t)+".f32",4*SR);
                        if(t>0&&a.length!=p.loops.roll[i].length)throw new IOException("ループ長が一致しません");
                        (t==0?p.loops.roll:t==1?p.loops.pull:p.loops.brake)[i]=a;
                        if(m.dual){
                            float[] cab=audio(z,dir+"cabin/"+Pack.id(i,t)+".f32",4*SR);
                            if(cab.length!=a.length)throw new IOException("車内外の長さが一致しません");
                            Loops v=p.loops.cabin;(t==0?v.roll:t==1?v.pull:v.brake)[i]=cab;
                        }
                    }
                }else if(m.count!=0||m.useLoops)throw new IOException("モーター素材の設定が不正です");
            }
            return d;
        }
    }
}
