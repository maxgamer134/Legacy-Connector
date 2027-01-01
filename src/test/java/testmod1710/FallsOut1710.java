package testmod1710;

import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;

/** A mod's entity that comes back by itself when it has fallen out of the world. */
public class FallsOut1710 extends Entity {
    public int told;

    public FallsOut1710(net.minecraft.world.entity.Entity modern) {
        super(modern);
    }

    @Override
    public void kill() {
        told++;
    }

    @Override
    public void entityInit() {}

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {}

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {}
}
