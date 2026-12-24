package jp.rtmvvvf;
import java.io.*;
import java.nio.file.*;
import java.util.zip.*;
import java.util.*;
public final class StudioBundleTest {
    public static void main(String[] args) throws Exception {
        int seen=0;
        File projects=new File("projects");
        File[] files=projects.isDirectory()?Objects.requireNonNull(projects.listFiles()):new File[0];
        for(File f:files){
            if(!f.isFile()||!ProjectBar.projectName(f.getName()))continue;
            Project p=Project.load(f);p.check();seen++;
            if(f.getName().startsWith("Q-")){
                Config.Profile q=p.config.profiles.get(p.config.defaultProfile);
                if(!q.baked()||!q.modal.syncBody)throw new AssertionError(f.toString());
                Dsp d=new Dsp();d.bed=new Dsp.Bed();
                long sum=0;
                for(int i=0;i<120;i++){
                    d.render(new Dsp.Input[]{new Dsp.Input(1,q,32+i*.02,5,.65,0,false)});
                    for(byte b:d.pcm)sum+=Math.abs((int)b);
                }
                if(sum==0)throw new AssertionError("No output "+f);
            }
        }
        System.out.println("Optional projects checked: "+seen);
        File sample=new File(projects,"Q-225.vsestudio");
        Project p=sample.isFile()?Project.load(sample):new Project(Project.blank());
        Path dir=Files.createTempDirectory("studio-check"), copy=dir.resolve("test.vsestudio"), pack=dir.resolve("test.zip");
        try{
            p.save(copy.toFile());
            Project reopened=Project.load(copy.toFile());
            Config.Profile q=reopened.config.profiles.get(reopened.config.defaultProfile);
            if(!sample.isFile())q.pwmEnabled=true;
            Pack.export(pack.toFile(),q,"qtest",false,false,x->{});
            try(ZipFile z=new ZipFile(pack.toFile())){
                if(z.getEntry("config/rtmvvvf-profiles/JS_qtest.json")==null||z.getEntry("assets/minecraft/scripts/sound_drv_qtest.js")==null)throw new AssertionError("Missing export");
            }
        }finally{Files.deleteIfExists(copy);Files.deleteIfExists(pack);Files.deleteIfExists(dir);}
        System.out.println("Save, reload and RTM export OK.");
    }
}
