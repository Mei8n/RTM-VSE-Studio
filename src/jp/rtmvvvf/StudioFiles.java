package jp.rtmvvvf;

import java.awt.*;
import java.awt.event.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;
import javax.swing.*;
import javax.swing.filechooser.FileNameExtensionFilter;

/** One native picker per request. No hidden owner, modal progress window or automatic second picker. */
final class StudioFiles {
    static final String PREFIX="VSE1:";
    // Fixed, ASCII-only command. Pass filenames and all user input through the environment.
    // Flush a complete terminal line before disposal. Do not wait for host shutdown or EOF.
    static final String SCRIPT=
        "$ErrorActionPreference='Stop';$ProgressPreference='SilentlyContinue';$d=$null;"+
        "function Reply([string]$s){[Console]::WriteLine();[Console]::WriteLine('VSE1:'+$s);[Console]::Out.Flush()};"+
        "try{Add-Type -AssemblyName System.Windows.Forms;[System.Windows.Forms.Application]::EnableVisualStyles();"+
        "if($env:VSE_SAVE -eq '1'){$d=New-Object System.Windows.Forms.SaveFileDialog;$d.OverwritePrompt=$false}"+
        "else{$d=New-Object System.Windows.Forms.OpenFileDialog;$d.CheckFileExists=$true};"+
        "$d.AutoUpgradeEnabled=$true;$d.RestoreDirectory=$true;$d.ShowHelp=$false;"+
        "$d.Title=$env:VSE_TITLE;$d.Filter=$env:VSE_FILTER;$d.DefaultExt=$env:VSE_EXT;"+
        "$d.AddExtension=($env:VSE_SAVE -ne '1');if($env:VSE_NAME){$d.FileName=$env:VSE_NAME};"+
        "if($env:VSE_DIR){$d.InitialDirectory=$env:VSE_DIR};Reply 'READY';"+
        "if($d.ShowDialog() -eq [System.Windows.Forms.DialogResult]::OK){"+
        "Reply ('OK:'+ [Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes($d.FileName)))}"+
        "else{Reply 'CANCEL'}}catch{Reply 'ERROR'}finally{if($null -ne $d){$d.Dispose()}}";
    static String filter(String label,String... ext){
        String pattern="*."+String.join(";*.",ext);
        return label+" ("+pattern+")|"+pattern+"|すべてのファイル (*.*)|*.*";
    }
    static File decode(String result)throws IOException{
        if("CANCEL".equals(result))return null;
        if(!result.startsWith("OK:")||result.length()==3)throw new IOException("ファイル選択の応答を取得できませんでした。");
        try {
            String path=new String(Base64.getDecoder().decode(result.substring(3)),StandardCharsets.UTF_8);
            if(path.isEmpty()||path.indexOf(0)>=0)throw new IOException("ファイル名が不正です。");
            return new File(path);
        }catch(IllegalArgumentException ex){throw new IOException("ファイル名を読み取れませんでした。",ex);}
    }
    static ProcessBuilder command(File host,File dir,String title,boolean save,String name,String label,String...ext){
        ProcessBuilder pb=new ProcessBuilder(host.getAbsolutePath(),"-NoLogo","-NoProfile","-NonInteractive","-STA",
            "-WindowStyle","Hidden","-OutputFormat","Text","-Command",SCRIPT);
        Map<String,String> env=pb.environment();
        env.put("VSE_SAVE",save?"1":"0");env.put("VSE_TITLE",title);
        env.put("VSE_FILTER",filter(label,ext));env.put("VSE_EXT",ext[0]);
        env.put("VSE_NAME",name);env.put("VSE_DIR",dir==null?"":dir.getAbsolutePath());
        return pb.redirectErrorStream(true);
    }
    static final class Request implements Runnable {
        final ProcessBuilder pb;
        volatile boolean ready,cancelled,done;
        volatile Process process;
        File result;
        Exception failure;
        Request(ProcessBuilder pb){this.pb=pb;}
        void cancel(){
            cancelled=true;
            Process p=process;
            if(p!=null && p.isAlive())p.destroyForcibly();
        }
        public void run(){
            try{
                if(cancelled)return;
                process=StudioChildren.start(pb);
                if(cancelled)return;
                process.getOutputStream().close();
                BufferedReader lines=new BufferedReader(new InputStreamReader(process.getInputStream(),StandardCharsets.US_ASCII));
                String line;
                while(!cancelled && (line=lines.readLine())!=null){
                    if(!line.startsWith(PREFIX))continue;
                    String msg=line.substring(PREFIX.length());
                    if(msg.equals("READY")){ready=true;continue;}
                    result=decode(msg);
                    return;
                }
                if(!cancelled)throw new IOException("Windows のファイル選択が応答せずに終了しました。");
            }catch(Exception ex){failure=ex;}
            finally{
                try{
                    if(process!=null){
                        try{ process.waitFor(350,java.util.concurrent.TimeUnit.MILLISECONDS); }
                        catch(InterruptedException e){Thread.currentThread().interrupt();}
                        StudioChildren.finish(process);
                    }
                }finally{done=true;}
            }
        }
    }

    private static Request active;
    private static boolean closeRequested;
    static boolean cancelForClose(){
        if(active==null)return false;
        closeRequested=true;
        active.cancel();
        return true;
    }
    static boolean choosing(){return active!=null;}
    // Run a nested event pump, not a blocking get() on the Swing thread. The main
    // frame stays responsive and its close button can always cancel this request.
    static File pick(JRootPane root,Request job,int startupMs)throws IOException {
        if(!EventQueue.isDispatchThread())throw new IllegalStateException("EDT required");
        if(active!=null)return null;
        Window owner=SwingUtilities.getWindowAncestor(root);
        Component old=root.getGlassPane();
        boolean visible=old.isVisible();
        JPanel glass=new JPanel(new BorderLayout());
        glass.setOpaque(false);
        glass.addMouseListener(new MouseAdapter(){});
        glass.addMouseWheelListener(MouseWheelEvent::consume);
        JPanel bar=new JPanel(new FlowLayout(FlowLayout.CENTER,12,6));
        bar.add(new JLabel("Windows のファイル選択中"));
        JButton cancel=new JButton("中止  (Esc)");
        cancel.addActionListener(e->job.cancel());bar.add(cancel);
        glass.add(bar,BorderLayout.NORTH);
        KeyboardFocusManager keys=KeyboardFocusManager.getCurrentKeyboardFocusManager();
        KeyEventDispatcher guard=e->{
            if(keys.getFocusedWindow()!=owner)return false;
            if(e.getID()==KeyEvent.KEY_PRESSED&&e.getKeyCode()==KeyEvent.VK_ESCAPE)job.cancel();
            return true;
        };
        SecondaryLoop loop=Toolkit.getDefaultToolkit().getSystemEventQueue().createSecondaryLoop();
        long start=System.nanoTime();
        Timer watch=new Timer(40,e->{
            if(job.done||job.cancelled||(!job.ready && (System.nanoTime()-start)/1000000>=startupMs))loop.exit();
        });
        active=job;closeRequested=false;
        try{
            root.setGlassPane(glass);glass.setVisible(true);
            keys.addKeyEventDispatcher(guard);
            Thread t=new Thread(job,"Studio file selection");t.setDaemon(true);t.start();
            watch.start();
            if(!loop.enter())throw new IOException("ファイル選択を開始できませんでした。");
            if(job.cancelled)return null;
            if(!job.done)throw new IOException("Windows のファイル選択の起動がタイムアウトしました。");
            if(job.failure!=null)throw new IOException(job.failure.getMessage(),job.failure);
            return job.result;
        }finally{
            watch.stop();keys.removeKeyEventDispatcher(guard);
            if(!job.done)job.cancel();
            glass.setVisible(false);root.setGlassPane(old);old.setVisible(visible);
            active=null;
            if(closeRequested&&owner!=null)EventQueue.invokeLater(()->owner.dispatchEvent(new WindowEvent(owner,WindowEvent.WINDOW_CLOSING)));
            else if(owner!=null)owner.toFront();
        }
    }
    static File choose(Component parent,File dir,String title,boolean save,String name,String label,String...ext){
        if(choosing())return null;
        if(File.separatorChar=='\\'){
            try{
                File host=new File(System.getenv("SystemRoot"),"System32\\WindowsPowerShell\\v1.0\\powershell.exe");
                if(!host.isFile())throw new IOException("Windows PowerShell が見つかりません。");
                return pick(SwingUtilities.getRootPane(parent),new Request(command(host,dir,title,save,name,label,ext)),15000);
            }catch(IOException|SecurityException ex){
                int choice=JOptionPane.showOptionDialog(parent,"ファイル選択を完了できませんでした。\n"+ex.getMessage(),
                    title,JOptionPane.DEFAULT_OPTION,JOptionPane.WARNING_MESSAGE,null,
                    new String[]{"閉じる","Java の選択画面を使う"},"閉じる");
                if(choice!=1)return null;
            }
        }
        JFileChooser picker=new JFileChooser(dir);
        picker.setDialogTitle(title);picker.setFileFilter(new FileNameExtensionFilter(label+" (*."+String.join(", *.",ext)+")",ext));
        if(!name.isEmpty())picker.setSelectedFile(new File(dir,name));
        int result=save?picker.showSaveDialog(parent):picker.showOpenDialog(parent);
        return result==JFileChooser.APPROVE_OPTION?picker.getSelectedFile():null;
    }
}
