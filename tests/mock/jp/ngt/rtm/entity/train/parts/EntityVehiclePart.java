package jp.ngt.rtm.entity.train.parts;
import jp.ngt.rtm.entity.vehicle.EntityVehicleBase;
public class EntityVehiclePart extends net.minecraft.entity.Entity {
 public EntityVehicleBase owner;
 public EntityVehicleBase getVehicle(){return owner;}
}
