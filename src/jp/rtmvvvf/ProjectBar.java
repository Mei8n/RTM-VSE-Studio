package jp.rtmvvvf;
import java.awt.*;
import java.io.*;
import javax.swing.*;
import javax.swing.filechooser.FileNameExtensionFilter;
import static jp.rtmvvvf.Config.*;

final class ProjectBar extends JPanel {
    final Studio s;
    final JLabel title=new JLabel("無題");
    final JButton reset=new JButton("初期値に戻す");
    File file; boolean busy; int imports;
    String saved;
    ProjectBar(Studio app){
        super(new BorderLayout(8,0));s=app;
        JPanel left=Studio.row(),right=Studio.row();
        left.add(new JLabel("プロジェクト"));
        JButton fresh=new JButton("新規"),open=new JButton("開く"),save=new JButton("保存"),other=new JButton("名前を付けて保存");
        JButton folder=new JButton("フォルダを開く");folder.setName("openProjectsFolder");
        folder.setToolTipText("projects フォルダをエクスプローラーで開く");
        folder.addActionListener(e->openProjectsFolder());
        left.add(fresh);left.add(open);left.add(save);left.add(other);left.add(folder);
        JButton duplicate=new JButton("音色を複製");
        right.add(duplicate);right.add(reset);add(left,"West");add(title);add(right,"East");
        title.setForeground(new Color(22,76,86));title.setPreferredSize(new Dimension(120,28));
        fresh.addActionListener(e->{if(replaceOK())install(new Project(Project.blank()),null);});
        open.addActionListener(e->run(false,false));save.addActionListener(e->run(true,false));other.addActionListener(e->run(true,true));
        duplicate.addActionListener(e->{
            String name=JOptionPane.showInputDialog(this,"新しい音色名",s.cfg.defaultProfile+" コピー");
            if(name==null)return;
            name=name.trim();
            if(name.isEmpty()||s.cfg.profiles.containsKey(name)||s.templates.profiles.containsKey(name)){
                JOptionPane.showMessageDialog(this,"重複しない音色名を入力してください。");return;
            }
            duplicate(name);
        });
        reset.addActionListener(e->{
            if(JOptionPane.showConfirmDialog(this,"現在の音色を初期値に戻しますか？ この音色の素材も外れます。","初期化",JOptionPane.YES_NO_OPTION)==0)
                resetTone();
        });
        shortcut("ctrl S",save);shortcut("ctrl shift S",other);shortcut("ctrl O",open);shortcut("ctrl N",fresh);
    }
    void shortcut(String key,JButton b){
        registerKeyboardAction(e->{if(!busy){b.requestFocusInWindow();SwingUtilities.invokeLater(()->b.doClick(0));}},
            KeyStroke.getKeyStroke(key),JComponent.WHEN_IN_FOCUSED_WINDOW);
    }
    void duplicate(String name){
        Profile p=Pack.copy(s.p());Project.link(s.p(),p);
        s.cfg.profiles.put(name,p);s.cfg.defaultProfile=name;s.loadControls();s.refresh();
    }
    void resetTone(){
        String k=s.cfg.defaultProfile;
        Profile base=s.templates.profiles.get(k);
        if(base==null)base=Project.blank().profiles.get(Project.EMPTY);
        s.cfg.profiles.put(k,Pack.copy(base));s.t=s.velocity=0;
        s.matchPreset();s.loadControls();s.refresh();
    }
    String fingerprint(){
        Project d=Project.capture(s);
        // Transport drift and the visible tab alone are not unsaved sound edits.
        d.time=d.velocity=0;d.tab=d.view=0;d.visual=false;
        StringBuilder b=new StringBuilder(G.toJson(d));
        for(Profile p:s.cfg.profiles.values()){
            for(Object a:new Object[]{p.clip,p.custom,p.joint,p.cp,p.loops})b.append('/').append(System.identityHashCode(a));
            b.append(p.useLoops).append(p.cpTest);
        }
        return b.toString();
    }
    void checkpoint(File f){
        file=f;title.setText(f==null?"無題":f.getName());title.setToolTipText(f==null?null:f.getAbsolutePath());saved=fingerprint();
    }
    boolean ready(){
        if(busy)return false;
        if(imports>0||!s.unison.isEnabled()){
            JOptionPane.showMessageDialog(s,"素材の生成・読込が終わってからお試しください。");return false;
        }
        return true;
    }
    boolean replaceOK(){
        if(!ready())return false;
        if(fingerprint().equals(saved))return true;
        int action=JOptionPane.showOptionDialog(s,"プロジェクトの変更を保存しますか？","未保存の変更",
            JOptionPane.DEFAULT_OPTION,JOptionPane.QUESTION_MESSAGE,null,new String[]{"保存","保存しない","キャンセル"},"保存");
        return action==1||action==0&&run(true,false);
    }
    void install(Project d,File f){
        d.check();
        if(s.playing)s.play.doClick(0);
        if(s.visual.isSelected())s.showMonitor(false);
        s.cfg=d.config;s.t=d.time;s.velocity=d.velocity;
        s.cycle.setSelected(d.auto);s.hold.setSelected(d.hold);s.notch.setSelectedIndex(d.notch);
        (d.inside?s.cabin:s.exterior).setSelected(true);
        s.pairBank.setSelected(d.pairBank);s.autoSpec.setSelected(d.autoSpec);s.bank.setSelectedIndex(d.bank);
        s.packTag.setText(d.tag);s.aux.setSelected(d.aux);s.peakSpeed.setText(d.targetSpeed);
        s.peakOrder.setText(d.order);s.measured.setText(d.measured);
        Easy e=s.easy;e.changed=null;e.undo.setEnabled(false);e.target.setSelectedIndex(d.target);
        if(d.sound<0){e.sound.setSelectedIndex(0);s.matchPreset();}
        else{
            e.sound.setSelectedIndex(d.sound);e.sync.setSelectedIndex(d.sync);
            JTextField[] fields={e.start,e.end,e.valley,e.cut,e.off,e.spread};
            for(int i=0;i<fields.length;i++)fields[i].setText(d.draft[i]);
        }
        s.loadControls();s.packKind.setSelectedIndex(s.p().baked()?1:d.kind);
        s.tabs.setSelectedIndex(d.tab);s.monitor.view=d.view;s.showMonitor(d.visual);
        s.refresh();checkpoint(f);
    }
    // A shortcut or a shell can launch Studio with an unrelated working directory.
    static File studioDirectory(){
        try{
            java.security.CodeSource src=Studio.class.getProtectionDomain().getCodeSource();
            if(src!=null && src.getLocation()!=null && "file".equalsIgnoreCase(src.getLocation().getProtocol())){
                File location=new File(src.getLocation().toURI()).getAbsoluteFile();
                File dir=location.isDirectory()?location:location.getParentFile();
                if(dir!=null && dir.isDirectory())return dir;
            }
        }catch(java.net.URISyntaxException|IllegalArgumentException|SecurityException ignored){}
        return new File(".").getAbsoluteFile();
    }
    static File projectsDirectory(File studio){return new File(studio,"projects");}
    static File projectsDirectory(){return projectsDirectory(studioDirectory());}
    static File ensureProjectsDirectory()throws IOException{return ensureProjectsDirectory(studioDirectory());}
    static File ensureProjectsDirectory(File studio)throws IOException{
        File dir=projectsDirectory(studio);
        if(!dir.isDirectory()&&!dir.mkdirs()&&!dir.isDirectory())
            throw new IOException("projects フォルダを作成できません: "+dir);
        return dir;
    }
    static File resolveProjectArgument(String path,File working,File studio){
        File supplied=new File(path);
        if(supplied.isAbsolute())return supplied;
        File local=new File(working,path);
        if(local.isFile())return local;
        File relativeToStudio=new File(studio,path);
        if(relativeToStudio.isFile())return relativeToStudio;
        // Bare filenames from older launchers still open the relocated sample.
        if(supplied.getParent()==null)return new File(projectsDirectory(studio),path);
        return local;
    }
    static File resolveProjectArgument(String path){
        return resolveProjectArgument(path,new File(".").getAbsoluteFile(),studioDirectory());
    }
    void openProjectsFolder(){
        try{
            File dir=ensureProjectsDirectory();
            if(!Desktop.isDesktopSupported()||!Desktop.getDesktop().isSupported(Desktop.Action.OPEN))
                throw new IOException("ファイルマネージャーを利用できません");
            Desktop.getDesktop().open(dir);
        }catch(IOException|UnsupportedOperationException|SecurityException ex){
            JOptionPane.showMessageDialog(s,"projects フォルダを開けませんでした。\n"+ex,"プロジェクト",JOptionPane.ERROR_MESSAGE);
        }
    }
    File projectFolderOrError(){
        try{return ensureProjectsDirectory();}
        catch(IOException|SecurityException ex){
            JOptionPane.showMessageDialog(s,"projects フォルダを利用できません。\n"+ex,"プロジェクト",JOptionPane.ERROR_MESSAGE);
            return null;
        }
    }
    static boolean projectName(String name){
        return name.toLowerCase(java.util.Locale.ROOT).endsWith(".rtmstudio");
    }
    File chooseProject(){
        File dir=projectFolderOrError();
        if(dir==null)return null;
        Window owner=SwingUtilities.getWindowAncestor(s);
        FileDialog dialog=owner instanceof Dialog
            ?new FileDialog((Dialog)owner,"プロジェクトを開く",FileDialog.LOAD)
            :new FileDialog((Frame)owner,"プロジェクトを開く",FileDialog.LOAD);
        try{
            dialog.setDirectory(dir.getAbsolutePath());
            dialog.setFilenameFilter((parent,name)->projectName(name)||new File(parent,name).isDirectory());
            if(File.separatorChar=='\\')dialog.setFile("*.rtmstudio");
            dialog.setVisible(true);
            File[] selected=dialog.getFiles();
            return selected.length==0?null:selected[0];
        }finally{dialog.dispose();}
    }
    static JFileChooser newProjectSaveChooser(File dir){
        JFileChooser chooser=new JFileChooser(dir);
        chooser.setDialogTitle("プロジェクトを保存");
        chooser.setFileFilter(new FileNameExtensionFilter("RTM-VSE Studio (*.rtmstudio)","rtmstudio"));
        chooser.setSelectedFile(new File(dir,"Train.rtmstudio"));
        return chooser;
    }
    boolean run(boolean writing,boolean saveAs){
        if(!ready())return false;
        File dest=file;
        if(!writing){
            dest=chooseProject();
            if(dest==null||!replaceOK())return false;
        }else if(saveAs||dest==null){
            File dir=projectFolderOrError();
            if(dir==null)return false;
            JFileChooser chooser=newProjectSaveChooser(dir);
            if(chooser.showSaveDialog(s)!=JFileChooser.APPROVE_OPTION)return false;
            dest=chooser.getSelectedFile();
            if(!projectName(dest.getName()))dest=new File(dest+".rtmstudio");
            if(dest.exists()&&JOptionPane.showConfirmDialog(s,"同名ファイルを上書きしますか？","保存",JOptionPane.YES_NO_OPTION)!=0)return false;
        }
        final File target=dest;
        final Project data=writing?Project.capture(s):null;
        final JDialog wait=new JDialog(SwingUtilities.getWindowAncestor(s),writing?"保存":"読込",Dialog.ModalityType.APPLICATION_MODAL);
        wait.setDefaultCloseOperation(JDialog.DO_NOTHING_ON_CLOSE);
        JPanel panel=new JPanel(new BorderLayout(8,12));panel.setBorder(BorderFactory.createEmptyBorder(18,25,18,25));
        panel.add(new JLabel(writing?"プロジェクトと音声素材を保存中…":"プロジェクトと音声素材を読込中…"),"North");
        JProgressBar bar=new JProgressBar();bar.setIndeterminate(true);panel.add(bar);wait.add(panel);wait.pack();wait.setLocationRelativeTo(s);
        SwingWorker<Project,Void> work=new SwingWorker<Project,Void>(){
            protected Project doInBackground()throws Exception{
                if(writing){data.save(target);return data;}
                return Project.load(target);
            }
            protected void done(){wait.dispose();}
        };
        busy=true;
        try{
            work.execute();wait.setVisible(true);
            Project next=work.get();
            if(writing)checkpoint(target);else install(next,target);
            return true;
        }catch(Exception ex){
            Throwable cause=ex.getCause()==null?ex:ex.getCause();
            JOptionPane.showMessageDialog(s,(writing?"保存":"読込")+"に失敗しました。\n"+cause,"プロジェクト",JOptionPane.ERROR_MESSAGE);
            return false;
        }finally{busy=false;}
    }
}
