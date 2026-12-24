package jp.rtmvvvf;
import java.io.*;
import java.util.*;
import java.util.zip.*;
import static jp.rtmvvvf.Dsp.*;
public final class LegacyMediaTest {
    static void check(boolean x){if(!x)throw new AssertionError();}
    static String read(ZipFile f,String id)throws Exception{
        try(Scanner in=new Scanner(f.getInputStream(f.getEntry(id)),"UTF-8")){return in.useDelimiter("\\A").next();}
    }
    public static void main(String[] args)throws Exception{
        File project=File.createTempFile("legacy",".vsestudio"),pack=File.createTempFile("legacy",".zip");
        try{
            Config c=Project.blank(); Config.Profile p=c.profiles.get(c.defaultProfile);
            p.cp=new float[]{.4f,.3f};p.cpTest=true;p.cpName="old.wav";
            p.joint=new float[]{.7f,.5f};p.jointName="old2.wav";
            new Project(c).save(project);
            Project old=Project.load(project);old.save(project);
            Config.Profile q=Project.load(project).config.profiles.get(c.defaultProfile);
            check(Arrays.equals(p.cp,q.cp)&&Arrays.equals(p.joint,q.joint)&&q.cpTest);
            Dsp d=new Dsp();d.bed=new Bed();
            for(int i=0;i<130;i++){
                d.render(new Input[]{new Input(1,q,90,5,1,0,false)});
                for(byte x:d.pcm)check(x==0);
            }
            q.pwmEnabled=true;
            for(boolean aux:new boolean[]{true,false}){
                Pack.export(pack,q,"test",false,aux,t->{});
                try(ZipFile f=new ZipFile(pack)){
                    check(!read(f,"vehicle-fragment.json").contains("Joint"));
                    String js=read(f,"assets/minecraft/scripts/sound_drv_test.js");
                    check(!js.contains("cp_drv_test")&&js.contains("train.313_cp")==aux);
                    String cfg=read(f,"config/rtmvvvf-profiles/JS_test.json");
                    check(!cfg.contains("jointVol")&&!cfg.contains("cpVol"));
                    for(String id:new String[]{"joint","cp"}){
                        check(f.getEntry("wav/"+id+".wav")==null);
                        check(f.getEntry("assets/drv_test/sounds/"+id+".ogg")==null);
                    }
                }
            }
            System.out.println("Old attachments preserved on resave, silent in preview, absent in pack. Optional RTM aux OK.");
        }finally{project.delete();pack.delete();}
    }
}
