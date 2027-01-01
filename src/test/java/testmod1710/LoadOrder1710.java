package testmod1710;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagByte;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraftforge.common.IExtendedEntityProperties;

/** A mob whose extended properties steer how it is saved and read, as Gadomancy's do for Thaumcraft's golems. */
public final class LoadOrder1710 {
    private LoadOrder1710() {}

    /** A number that answers another one the first time it is asked. */
    public static class Once extends NBTTagByte {
        private boolean asked;

        public Once(byte data) {
            super(data);
        }

        @Override
        public byte getByte() {
            if (asked) return super.getByte();
            asked = true;
            return 9;
        }
    }

    /** Put into the mob's {@code ridingEntity} while it is saved: asked last, it ends the save. */
    public static class Mount extends Entity {
        private final Golem golem;
        private final NBTTagCompound save;

        public Mount(Golem golem, NBTTagCompound save) {
            super(golem.world);
            this.golem = golem;
            this.save = save;
        }

        @Override
        public boolean writeMountToNBT(NBTTagCompound tag) {
            golem.log.add("mount");
            save.setFloat("HealF", -golem.getHealth());
            save.setByte("Kind", (byte) 1);
            Entity.mcc$set$ridingEntity(golem, null);
            return false;
        }
    }

    public static class Golem extends legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityPig implements IExtendedEntityProperties {
        public final List<String> log = new ArrayList<>();
        public final World world;
        public boolean steer = true;
        public float health;
        public boolean attributes;

        public Golem(World world) {
            super(world);
            this.world = world;
            registerExtendedProperties("steer", this);
        }

        @Override
        public void init(Entity entity, World world) {}

        @Override
        public void saveNBTData(NBTTagCompound tag) {
            log.add("save properties");
            if (steer) Entity.mcc$set$ridingEntity(this, new Mount(this, tag));
        }

        @Override
        public void loadNBTData(NBTTagCompound tag) {
            log.add("load properties");
            health = tag.getFloat("HealF");
            attributes = tag.hasKey("Attributes", 9);
            if (steer) tag.setTag("Kind", new Once(tag.getByte("Kind")));
        }

        @Override
        public void writeEntityToNBT(NBTTagCompound tag) {
            super.writeEntityToNBT(tag);
            log.add("save entity");
            tag.setByte("Kind", (byte) 5);
        }

        @Override
        public void readEntityFromNBT(NBTTagCompound tag) {
            super.readEntityFromNBT(tag);
            log.add("load entity " + tag.getByte("Kind") + " " + tag.getByte("Kind"));
        }
    }
}
