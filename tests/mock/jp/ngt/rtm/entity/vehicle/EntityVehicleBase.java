package jp.ngt.rtm.entity.vehicle;
import jp.ngt.rtm.sound.SoundUpdaterTrain;
public class EntityVehicleBase extends net.minecraft.entity.Entity {
 protected final SoundUpdaterTrain soundUpdater=new SoundUpdaterTrain(this);
 public String getModelName(){return "TestTrain";}
 public SoundUpdaterTrain getSu(){return soundUpdater;}
}
