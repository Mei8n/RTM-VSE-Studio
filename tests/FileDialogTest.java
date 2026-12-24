package jp.rtmvvvf;

import java.awt.Component;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.concurrent.TimeUnit;
import javax.swing.*;

/** Real subprocess and Swing event loop, with a stand-in for the Windows UI. */
public final class FileDialogTest {
    static final String NAME="車両 & '試験' $1.vsestudio";
    static void check(boolean ok,String msg){if(!ok)throw new AssertionError(msg);}
    static void child(String mode)throws Exception{
        if(mode.equals("silent")){ Thread.sleep(12000); return; }
        System.out.println("#< CLIXML");
        System.err.println("diagnostic");
        System.out.println("VSE1:READY");System.out.flush();
        if(mode.equals("malformed")){System.out.println("VSE1:OK:%%");return;}
        if(mode.equals("eof"))return;
        if(mode.equals("cancel")){System.out.println("VSE1:CANCEL");return;}
        if(mode.equals("hang")||mode.equals("close")){Thread.sleep(12000);return;}
        if(mode.equals("slow"))Thread.sleep(1600);
        System.out.println("VSE1:OK:"+Base64.getEncoder().encodeToString(NAME.getBytes(StandardCharsets.UTF_8)));
        System.out.flush();
        if(mode.equals("linger"))Thread.sleep(12000);
    }
    static ProcessBuilder mock(String mode)throws Exception{
        String java=new File(System.getProperty("java.home"),"bin/java"+(File.separatorChar=='\\'?".exe":"")).getAbsolutePath();
        String cp=new File(FileDialogTest.class.getProtectionDomain().getCodeSource().getLocation().toURI()).getAbsolutePath();
        return new ProcessBuilder(java,"-cp",cp,FileDialogTest.class.getName(),mode).redirectErrorStream(true);
    }
    static void run(String mode)throws Exception{
        JRootPane root=new JRootPane();
        Component previous=root.getGlassPane();
        StudioFiles.Request r=new StudioFiles.Request(mock(mode));
        Timer cancel=new Timer(40,ev->{
            if(!r.ready)return;
            if(mode.equals("hang")){
                JPanel glass=(JPanel)root.getGlassPane();
                JPanel bar=(JPanel)glass.getComponent(0);
                ((JButton)bar.getComponent(1)).doClick(0);
            }
            if(mode.equals("close"))check(StudioFiles.cancelForClose(),"close handler");
        });
        long start=System.nanoTime();
        boolean fail=mode.equals("malformed")||mode.equals("silent")||mode.equals("eof");
        try{
            cancel.start();
            File f=StudioFiles.pick(root,r,mode.equals("silent")?250:mode.equals("slow")?1400:6000);
            check(!fail,"missing error "+mode);
            if(mode.equals("cancel")||mode.equals("hang")||mode.equals("close"))check(f==null,mode);
            else check(f!=null&&NAME.equals(f.getName()),"selected path "+mode);
        }catch(IOException ex){
            if(!fail)throw ex;
        }finally{cancel.stop();}
        check(!StudioFiles.choosing()&&previous==root.getGlassPane()&&!previous.isVisible(),"restore UI");
        if(r.process!=null)check(r.process.waitFor(2,TimeUnit.SECONDS),"orphan "+mode);
        check(System.nanoTime()-start<9000000000L,"blocked "+mode);
        System.out.println("File picker "+mode+" OK");
    }
    public static void main(String[] args)throws Exception{
        if(args.length!=0){child(args[0]);return;}
        File dir=new File("試験 $ ' &");
        ProcessBuilder pb=StudioFiles.command(new File("powershell.exe"),dir,"保存",true,NAME,"Studio","vsestudio");
        check(!pb.command().toString().contains(NAME)&&NAME.equals(pb.environment().get("VSE_NAME")),"literal file name");
        check(dir.getAbsolutePath().equals(pb.environment().get("VSE_DIR"))&&"1".equals(pb.environment().get("VSE_SAVE")),"save parameters");
        check(StudioFiles.SCRIPT.chars().allMatch(c->c<128)&&!StudioFiles.SCRIPT.contains("\""),"fixed ASCII command");
        SwingUtilities.invokeAndWait(()->{
            try{
                for(String mode:new String[]{"ok","cancel","malformed","eof","silent","slow","linger","hang","close","ok"})run(mode);
            }catch(Exception ex){throw new RuntimeException(ex);}
        });
        Process p=StudioChildren.start(mock("silent"));
        StudioChildren.limit(p,1);
        check(p.waitFor(5,TimeUnit.SECONDS),"stuck child");
        StudioChildren.finish(p);
        System.out.println("Child timeout OK");
    }
}
