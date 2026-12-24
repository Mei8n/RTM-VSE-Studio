package jp.ngt.rtm.sound;
public class SoundUpdaterTrain {
 public final java.util.Set<String> playing=new java.util.HashSet<String>();
 public final java.util.Map<String,float[]> orders=new java.util.HashMap<>();
 public void playSound(String domain,String id,float vol,float pitch){if(!(vol>0&&vol<=1&&pitch>=.5&&pitch<=2))throw new AssertionError();playing.add(id);orders.put(id,new float[]{vol,pitch});}
 public void stopSound(String domain,String id){playing.remove(id);orders.remove(id);}
 public boolean isComplessorActive(){return speed>85;}
 public boolean inTunnel(){return speed>70;}
 public float speed=11;public int notch=5;
 private net.minecraft.entity.Entity t;
 public SoundUpdaterTrain(net.minecraft.entity.Entity train){t=train;}
 public net.minecraft.entity.Entity getEntity(){return t;}
 public float getSpeed(){return speed;}
 public int getNotch(){return notch;}
}
