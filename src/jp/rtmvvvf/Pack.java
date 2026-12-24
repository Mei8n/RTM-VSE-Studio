package jp.rtmvvvf;

import java.io.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.zip.*;
import javax.sound.sampled.*;
import static jp.rtmvvvf.Dsp.*;

final class Pack {
    static Config.Profile copy(Config.Profile p){return Config.G.fromJson(Config.G.toJson(p),Config.Profile.class);}
    static float[] bake(Config.Profile p,double speed,int notch,int frames){
        return bake(p,speed,notch,frames,false);
    }
    static float[] bake(Config.Profile p,double speed,int notch,int frames,boolean cabin){
        int fade=6000,lead=9600;float[] a=new float[frames+fade];
        Motor motor=new Motor(0);
        FieldModel model=new FieldModel();model.configure(p,true);
        if(p.modal.enabled||p.field.enabled&&(!model.induction||p.pwmEnabled&&p.pulses(speed,notch)==0))motor.replaceSlot=1;
        Input x=new Input(1,p,speed,notch,1,0,cabin);
        for(int i=-lead;i<a.length;i++){
            if((i+lead)%N==0)motor.begin(x,p);
            float y=(float)model.mechanical(motor.sample(cabin?1:0,1,1));
            if(i>=0)a[i]=y;
        }
        float[] out=Arrays.copyOfRange(a,fade,a.length);
        for(int j=0;j<fade;j++){
            double t=Motor.smooth((double)j/(fade-1));
            out[frames-fade+j]=(float)((1-t)*out[frames-fade+j]+t*a[j]);
        }
        return out;
    }
    static Loops render(Config.Profile original,Consumer<String> status){
        return render(original,status,false);
    }
    static Loops render(Config.Profile original,Consumer<String> status,boolean cabin){
        if(original.motor==Motor.Kind.OFF)throw new IllegalArgumentException("モーター形式を選択してください");
        Config.Profile p=copy(original);p.motorEnabled=true;p.motorGain=1;p.motorLift=0;
        Loops loops=new Loops(Loops.count(p.autoTop),p.motorName());
        for(int i=0;i<loops.count;i++){
            int speed=Loops.REF[i];status.accept(speed+" km/h を合成中");
            double rot=p.shaft(speed);
            int frames=(int)Math.round(SR*Math.max(1,Math.round(rot*3))/rot);
            frames=Math.max(2*SR,Math.min(4*SR,frames));
            float[] a=bake(p,speed,0,frames,cabin),b=bake(p,speed,5,frames,cabin),c=bake(p,speed,-7,frames,cabin);
            double peak=1.94;
            for(int j=0;j<frames;j++)peak=Math.max(Math.max(peak,Math.abs(c[j])),Math.max(Math.abs(a[j]),Math.abs(b[j])));
            for(int j=0;j<frames;j++){
                a[j]=(float)(Math.round(a[j]*.97/peak*32767)/32768.);
                c[j]=(float)(Math.round(c[j]*.97/peak*32767)/32768.);
                b[j]=(float)(Math.round(b[j]*.97/peak*32767)/32768.);
            }
            loops.roll[i]=a;loops.pull[i]=b;loops.brake[i]=c;
        }
        return loops;
    }
    static byte[] wave(float[] x)throws IOException{
        byte[] buf=new byte[2*x.length];
        for(int i=0;i<x.length;i++){
            int y=(int)clamp(Math.round(x[i]*32768),-32768,32767);buf[2*i]=(byte)y;buf[2*i+1]=(byte)(y>>8);
        }
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        try(AudioInputStream in=new AudioInputStream(new ByteArrayInputStream(buf),Samples.mono,x.length)){
            AudioSystem.write(in,AudioFileFormat.Type.WAVE,out);
        }
        return out.toByteArray();
    }
    static void put(ZipOutputStream z,String path,byte[] data)throws IOException{
        z.putNextEntry(new ZipEntry(path));z.write(data);z.closeEntry();
    }
    static void text(ZipOutputStream z,String path,String text)throws IOException{put(z,path,text.getBytes(StandardCharsets.UTF_8));}
    interface Job{void run(ZipOutputStream z)throws Exception;}
    static void save(File dest,Job job)throws Exception{
        Path out=dest.getAbsoluteFile().toPath(),tmp=Files.createTempFile(out.getParent(),"drive",".tmp");
        try{
            try(ZipOutputStream z=new ZipOutputStream(new BufferedOutputStream(Files.newOutputStream(tmp)))){job.run(z);}
            Files.move(tmp,out,StandardCopyOption.REPLACE_EXISTING);
        }finally{Files.deleteIfExists(tmp);}
    }
    static String id(int i,int t){return Drive.name(3*i+t);}
    static void bank(ZipOutputStream z,Loops m)throws Exception{
        text(z,"motor.txt",m.name+"\n"+m.count+"\n3\n");
        for(int i=0;i<m.count;i++)for(int t=0;t<3;t++)put(z,"wav/"+id(i,t)+".wav",wave(m.get(i,t)));
        if(m.cabin!=null)for(int i=0;i<m.count;i++)for(int t=0;t<3;t++)
            put(z,"cabin/"+id(i,t)+".wav",wave(m.cabin.get(i,t)));
    }
    static Loops pair(Config.Profile p,Consumer<String> status){
        Loops a=render(p,t->status.accept("車外 "+t),false);
        a.cabin=render(p,t->status.accept("車内 "+t),true);
        return a;
    }
    static Loops read(File file)throws Exception{
        try(ZipFile zip=new ZipFile(file)){
            ZipEntry entry=zip.getEntry("motor.txt");
            if(entry==null||entry.getSize()>128)throw new IOException("モーター素材 ZIP を指定してください");
            Loops m;boolean three;
            try(BufferedReader r=new BufferedReader(new InputStreamReader(zip.getInputStream(entry),"UTF-8"))){
                String token=r.readLine();String name="DDM".equals(token)?token:Motor.Kind.valueOf(token).name();int count=Integer.parseInt(r.readLine());
                if(count<2||count>Loops.REF.length)throw new IOException("速度帯を確認してください");
                m=new Loops(count,name);three="3".equals(r.readLine());
            }
            boolean pair=zip.getEntry("cabin/"+id(0,0)+".wav")!=null;
            if(pair)m.cabin=new Loops(m.count,m.name);
            for(int side=0;side<=(pair?1:0);side++){
            Loops dst=side==0?m:m.cabin;
            for(int i=0;i<m.count;i++)for(int t=0;t<(three?3:2);t++){
                ZipEntry wav=zip.getEntry((side==0?"wav/":"cabin/")+id(i,t)+".wav");
                if(wav==null||wav.getSize()>SR*9)throw new IOException("WAV の長さまたは名前が不正です");
                try(AudioInputStream a=AudioSystem.getAudioInputStream(new BufferedInputStream(zip.getInputStream(wav)))){
                    if(!Samples.mono.matches(a.getFormat()))throw new IOException("48 kHz mono PCM のみ対応");
                    float[] w=Samples.read(a,SR*4);
                    if(w.length<SR||(t!=0&&w.length!=m.roll[i].length))throw new IOException("音声の長さを確認してください");
                    if(side==1&&w.length!=m.get(i,t).length)throw new IOException("車内外の長さが一致しません");
                    if(t==0)dst.roll[i]=w;else if(t==1){dst.pull[i]=w;if(!three)dst.brake[i]=w;}else dst.brake[i]=w;
                
                }
            }
            }
            return m;
        }
    }
    static String js(String key,String domain,int[] speeds,double gain,double brakeCut,boolean full,double clipRef,double clipGain,double lagMs){
        return js(key,domain,speeds,gain,brakeCut,full,clipRef,clipGain,lagMs,.28);
    }
    static String js(String key,String domain,int[] speeds,double gain,double brakeCut,boolean full,double clipRef,double clipGain,double lagMs,double lift){
        String f="drive_"+domain;
        String s="var "+f+"_state=new java.util.WeakHashMap();\nvar "+f+"_api=null;\ntry { "+f+"_api=Java.type('jp.rtmvvvf.VVVF'); } catch(err) { print('[Drive] MOD unavailable: '+err); }\n"
            +"function "+f+"(su) {\n"
            +"  if ("+f+"_api!==null) "+f+"_api.update(su,'"+key+"',1.0);\n";
        if(speeds.length>0||clipRef>0){
            s+="  var speed=Math.abs(Number(su.getSpeed())), notch=Number(su.getNotch()), domain='"+domain+"';\n"
               +"  if(!isFinite(speed))speed=0;\n"
               +"  var ref="+Arrays.toString(speeds)+", count=ref.length, gain="+gain+", lift="+lift+", full="+full+", cut="+brakeCut+";\n"
               +"  var clipRef="+clipRef+", clipGain="+clipGain+", RECORD="+Drive.RECORD+";\n"
               +"  var lagMs="+lagMs+",dt=50,memory="+f+"_state.get(su);\n"
               +"  if(memory==null){memory=Java.to([-1,0],'double[]');"+f+"_state.put(su,memory); }\n"
               +"  function sound(slot,volume,pitch){\n"
               +"    var id=slot===RECORD?'recorded':(slot%3===0?'roll_':slot%3===1?'pull_':'brake_')+ref[Math.floor(slot/3)];\n"
               +"    if(play(volume,pitch))su.playSound(domain,id,Math.min(1,volume),pitch);\n"
               +"    else su.stopSound(domain,id);\n  }\n";
            try(Scanner in=new Scanner(Pack.class.getResourceAsStream("/control.js"),"UTF-8")){
                s+=in.useDelimiter("\\A").next();
            }
        }
        return s+"}\n";
    }
    static boolean encode(byte[] raw,ZipOutputStream z,String dest)throws Exception{
        Path temp=Files.createTempFile("drive",".ogg");
        try{
            Process pr;
            try{
                pr=StudioChildren.start(new ProcessBuilder(StudioChildren.ffmpeg(),"-y","-v","error","-f","wav","-i","pipe:0","-c:a","libvorbis","-q:a","6",temp.toString())
                    .redirectError(ProcessBuilder.Redirect.INHERIT));
            }catch(IOException e){return false;}
            java.util.concurrent.ScheduledFuture<?> timeout=StudioChildren.limit(pr,20);
            try{
                try(OutputStream pipe=pr.getOutputStream()){pipe.write(raw);}
                if(!pr.waitFor(15,TimeUnit.SECONDS)||pr.exitValue()!=0)return false;
                put(z,dest,Files.readAllBytes(temp));return true;
            }finally{timeout.cancel(false);StudioChildren.finish(pr);}
        }finally{Files.deleteIfExists(temp);}
    }
    static boolean export(File file,Config.Profile p,String tag,boolean ogg,boolean withAux,Consumer<String> status)throws Exception{
        if(!tag.matches("[a-z0-9_]{1,32}"))throw new IllegalArgumentException("識別名は英小文字・数字・_ の1～32文字です");
        final String domain="drv_"+tag,key="JS_"+tag;
        boolean live=p.motorOn()&&!ogg;
        final boolean isolate=p.field.enabled&&(p.field.isolated()||p.field.bands[3].mute);
        final boolean aux=withAux&&!isolate;
        // Pre-existing recordings cannot be unmixed. Never leak them into isolated exports.
        boolean bankAllowed=!isolate||(!p.baked()&&p.field.bands[3].solo&&!p.field.bands[3].mute);
        Loops m=ogg&&bankAllowed&&p.motorOn()?(p.useLoops&&p.loops!=null?p.loops:render(p,status)):null;
        if(!p.pwmEnabled&&!live&&m==null)throw new IllegalArgumentException("再生する音源を選択してください");
        Config.Profile q=copy(p);
        // Keep the MOD profile readable by 0.9.x validators. Studio gains stay intact.
        q.pwmGain=Math.min(2,q.pwmGain);q.motorGain=Math.min(2,q.motorGain);q.motorLift=Math.min(1,q.motorLift);
        q.motorEnabled=live;q.reference="";q.clipOn=false;
        String call="drive_"+domain+"(su);";
        String body=js(key,domain,m==null?new int[0]:Arrays.copyOf(Loops.REF,m.count),p.motorGain,p.brakeLow,p.fullElectric,0,0,p.lagMs,p.motorLift);
        final String auxFn="aux_"+domain;
        final String auxBody=aux?"function "+auxFn+"(su){\n"
            +"  var v=Math.abs(Number(su.getSpeed()));\n"
            +"  var run=Math.min(0.75,Math.max(0,(v-3)/110));\n"
            +"  var tunnel=run>0&&su.inTunnel();\n"
            +"  if (run>0&&!tunnel)su.playSound('rtm','train.223_run',run,1.0);else su.stopSound('rtm','train.223_run');\n"
            +"  if (tunnel)su.playSound('rtm','train.223_run_tunnel',run,1.0);else su.stopSound('rtm','train.223_run_tunnel');\n"
            +"  if(su.isComplessorActive())su.playSound('rtm','train.313_cp',0.62,1.0);else su.stopSound('rtm','train.313_cp');\n}\n" : "";
        String invoke=call+(aux?" "+auxFn+"(su);":"");
        String script="scripts/sound_"+domain+".js",root="assets/"+domain+"/";
        boolean[] converted={true};
        save(file,z->{
            text(z,"assets/minecraft/"+script,body+auxBody+"\nfunction onUpdate(su){\n    "+invoke+"\n}\n");
            text(z,"merge.txt","/* Add inside your existing onUpdate(su): "+invoke+" */\n"+body+auxBody);
            Map<String,Object> vehicle=new LinkedHashMap<>();vehicle.put("soundScriptPath",script);
            text(z,"vehicle-fragment.json",Config.G.toJson(vehicle));
            com.google.gson.JsonObject settings=Config.G.toJsonTree(q).getAsJsonObject();
            for(String legacy:new String[]{"jointVol","jointM","cpVol"})settings.remove(legacy);
            text(z,"config/rtmvvvf-profiles/"+key+".json",Config.G.toJson(settings));
            if(m!=null)bank(z,m);
            if(m!=null){
                Map<String,Object> events=new LinkedHashMap<>();
                Map<String,float[]> sounds=new LinkedHashMap<>();
                if(m!=null)for(int j=0;j<m.count*3;j++)sounds.put(id(j/3,j%3),m.get(j/3,j%3));
                for(String id:sounds.keySet()){
                    status.accept("OGG  "+id);
                    byte[] data=wave(sounds.get(id));
                    if(converted[0])converted[0]=encode(data,z,root+"sounds/"+id+".ogg");
                    Map<String,Object> event=new LinkedHashMap<>();event.put("category","neutral");event.put("sounds",new String[]{id});events.put(id,event);
                }
                text(z,root+"sounds.json",Config.G.toJson(events));
                if(!converted[0])text(z,"convert.cmd","@echo off\r\nsetlocal\r\ncd /d \"%~dp0\"\r\nif not exist assets\\"+domain+"\\sounds mkdir assets\\"+domain+"\\sounds\r\nfor %%F in (wav\\*.wav) do (\r\n  ffmpeg -v error -y -i \"%%F\" -c:a libvorbis -q:a 6 \"assets\\"+domain+"\\sounds\\%%~nF.ogg\" || exit /b 1\r\n)\r\necho Done\r\npause\r\n");
            }
            text(z,"README.txt","\ufeffRTM-VSE Studio 0.10.2-fix1  /  "+key+"\r\n"
                +"車外の加振補正とホーム反射、最終段のピーク制御は Studio 用です。RTM の OGG 各音源は最大 100% です。\r\n"
                +(p.pwmGain>2||p.motorGain>2||p.motorLift>1?"MOD 設定の上限は VVVF 200%、モーター 200%、中高速の増量 100% です。\r\n":"")
                +(q.startTone>0||q.startHoldSec>0?"停車力行の保持時間と追加音は Studio 試聴専用です。MOD 0.9.5 では反映されません。\r\n":"")
                +(q.advancedSpread()?"ビブラート・可変拡散幅の再現には対応版 MOD が必要です。0.9.5 では開始幅のランダム変調になります。\r\n":"")
                +(converted[0]?"":"先に FFmpeg を用意して展開先で convert.cmd を実行してください。\r\n")
                +"クライアントの mods に RTM-VSE-1.7.10-0.9.5.jar を入れ、config をインスタンス直下へ統合します。\r\n"
                +"assets は車両パック直下へ統合。車両 JSON に \"soundScriptPath\": \""+script+"\" を指定します。\r\n"
                +"既存の補機音などを残す場合は元のパスを維持し、merge.txt の関数と変数を関数の外に追記、既存の onUpdate(su) の先頭に "+invoke+" を追加します。二重の駆動音は外してください。\r\n"
                +"既存ファイルの上書きに注意。同じ識別名は同じ設定を指します。ゲームを再起動して反映します。\r\n"
                +"RTM 磁励音の聴点　"+(q.modal.rtmExterior?"車外固定":"乗車状態・視点に連動")+"\r\n"
                +"RTM 標準の転動音 "+(aux?"ON":"OFF")+"\r\n"
                +"PWM "+(q.pwmEnabled?"MOD":"OFF")+" / モーター "+(live?"MOD":m!=null?"OGG":"OFF")+"\r\n");
        });
        return converted[0];
    }
}
