package legacyconnector.v1_7_10.com.mitchej123.hodgepodge.mixins.interfaces;

import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess;

/** Hodgepodge's interface on the seeds whose plant its own patch corrects; farming code asks for it when that library is installed. */
public interface INetherSeed {
    Block hodgepodge$getPlant(IBlockAccess world, int x, int y, int z);
}
