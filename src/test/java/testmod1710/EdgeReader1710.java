package testmod1710;

import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity;

/** A machine that reads one block, in its tick and when it goes. */
public class EdgeReader1710 extends TileEntity {
    public int x, y, z;
    public Block inTick, atUnload, atInvalidate;
    /** Run in the tick, before the read. */
    public Runnable first = () -> {};

    @Override
    public void updateEntity() {
        first.run();
        inTick = worldObj.getBlock(x, y, z);
    }

    public int unloads;

    @Override
    public void onChunkUnload() {
        unloads++;
        atUnload = worldObj.getBlock(x, y, z);
    }

    @Override
    public void invalidate() {
        super.invalidate();
        atInvalidate = worldObj.getBlock(x, y, z);
    }
}
