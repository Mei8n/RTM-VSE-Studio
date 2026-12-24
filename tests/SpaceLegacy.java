package jp.rtmvvvf;
import java.io.*;
import java.util.zip.CRC32;
public class SpaceLegacy {
    public static void main(String[] args)throws Exception{
        for(String name:new String[]{"225","blind","66"}){
            Project p=Project.load(new File("projects","u_"+name+".rtmstudio"));
            Config.Profile q=p.config.profiles.get(p.config.defaultProfile);
            for(boolean in:new boolean[]{false,true}){
                Dsp d=new Dsp();CRC32 crc=new CRC32();
                for(int i=0;i<1700;i++){
                    d.render(new Dsp.Input[]{new Dsp.Input(8,q,.026*i,i<1600?5:0,.64,.04,in)});
                    crc.update(d.pcm);
                }
                System.out.println(name+" "+in+" "+crc.getValue());
            }
        }
    }
}
