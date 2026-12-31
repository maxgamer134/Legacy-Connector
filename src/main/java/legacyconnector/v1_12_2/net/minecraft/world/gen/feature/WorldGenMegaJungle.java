package legacyconnector.v1_12_2.net.minecraft.world.gen.feature;

import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import org.kylebeep.legacyconnector.core.worldgen.OldGiantTrees;

/** 1.12.2's huge jungle tree, by 1.12.2's algorithm. */
public class WorldGenMegaJungle extends WorldGenHugeTrees {
    public WorldGenMegaJungle(boolean notify, int baseHeightIn, int extraRandomHeightIn, legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState woodMetadataIn, legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState leavesMetadataIn) {
        super(notify, baseHeightIn, extraRandomHeightIn, woodMetadataIn, leavesMetadataIn);
    }

    @Override
    public boolean generate(World worldIn, Random rand, BlockPos position) {
        int height = getHeight(rand);
        if (!ensureGrowable(worldIn, rand, position, height)) return false;
        return OldGiantTrees.jungle(new GiantSite(this, worldIn), rand, position.getX(), position.getY(), position.getZ(), height);
    }
}
