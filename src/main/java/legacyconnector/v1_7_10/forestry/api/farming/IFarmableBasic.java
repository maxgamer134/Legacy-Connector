package legacyconnector.v1_7_10.forestry.api.farming;

import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.world.World;

/**
 * Forestry 4.x API (hand-written, listed in tools/gen_forestry_api_1710.py HAND): a farmable that recognises its sapling by block and, when
 * metadata aware, metadata. The default methods are Forestry's own: farmables built against it implement only {@link #isSapling}.
 */
public interface IFarmableBasic extends legacyconnector.v1_7_10.forestry.api.farming.IFarmable {
    /** Forestry: the position is loaded and holds this farmable's sapling. */
    default boolean isSaplingAt(World world, int x, int y, int z) {
        return world.blockExists(x, y, z) && isSapling(world.getBlock(x, y, z), isMetadataAware() ? world.getBlockMetadata(x, y, z) : 0);
    }

    boolean isSapling(Block block, int meta);

    default boolean isMetadataAware() {
        return false;
    }
}
