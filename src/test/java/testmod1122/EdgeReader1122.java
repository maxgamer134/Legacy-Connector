package testmod1122;

import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_12_2.net.minecraft.util.ITickable;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;

/** A machine that reads one block, in its tick and when it goes. */
public class EdgeReader1122 extends TileEntity implements ITickable {
    public BlockPos at;
    public Block inTick, atUnload, atInvalidate;
    /** Run in the tick, before the read. */
    public Runnable first = () -> {};

    private Block read() {
        return world.getBlockState(at).getBlock();
    }

    @Override
    public void update() {
        first.run();
        inTick = read();
    }

    public int unloads;

    @Override
    public void onChunkUnload() {
        unloads++;
        atUnload = read();
    }

    @Override
    public void invalidate() {
        super.invalidate();
        atInvalidate = read();
    }
}
