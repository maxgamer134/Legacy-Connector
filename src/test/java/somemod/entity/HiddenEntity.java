package somemod.entity;

import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.world.World;

/** A mod's entity that hides itself, as a light helper does. */
public class HiddenEntity extends Entity {
    public HiddenEntity() {
        super((World) null);
    }

    @Override
    public boolean isInRangeToRender3d(double x, double y, double z) {
        return false;
    }

    @Override
    public void entityInit() {}

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {}

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {}
}
