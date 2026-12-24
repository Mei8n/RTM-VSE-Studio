package jp.ngt.ngtlib.util;
import net.minecraft.entity.Entity;
public class NGTUtilClient {
 public static final MC MC1=new MC();
 public static MC getMinecraft(){return MC1;}
 public static class MC {
  public Entity field_71439_g=new Entity(),field_71451_h=field_71439_g;
  public World field_71441_e=new World();
  public Settings field_71474_y=new Settings();
  public boolean pause;
  public boolean func_147113_T(){return pause;}
 }
 public static class World {public java.util.List<Entity> field_72996_f=new java.util.ArrayList<Entity>();}
 public enum Category {MASTER}
 public static class Settings {
  public int field_74320_O;
  public float master=1;
  public float func_151438_a(Category a){return master;}
 }
}
