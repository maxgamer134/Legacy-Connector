package legacyconnector.v1_12_2.net.minecraft.world.gen.feature;

import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import org.kylebeep.legacyconnector.core.worldgen.OldForestTrees;

/** 1.12.2's swamp oak, hung with vines: the same shape from the same random numbers. */
public class WorldGenSwamp extends WorldGenAbstractTree {
    public WorldGenSwamp() {
        super(false);
    }

    @Override
    public boolean generate(World worldIn, Random rand, BlockPos position) {
        TreeSite site = new TreeSite(this, worldIn, Blocks.LOG.getStateFromMeta(0), Blocks.LEAVES.getStateFromMeta(0)) {
            /** Vines hang from whatever is of the material leaves: 1.12.2 asks that here, not isLeaves. */
            @Override
            public boolean isLeaves(int x, int y, int z) {
                return worldIn.getBlockState(new BlockPos(x, y, z)).getMaterial() == Material.LEAVES;
            }
        };
        return OldForestTrees.swampOak(site, site, new OldForestTrees.Water() {
            @Override
            public boolean deep(int x, int y, int z) {
                return worldIn.getBlockState(new BlockPos(x, y, z)).getMaterial() == Material.WATER;
            }

            @Override
            public boolean water(int x, int y, int z) {
                Block block = worldIn.getBlockState(new BlockPos(x, y, z)).getBlock();
                return block == Blocks.WATER || block == Blocks.FLOWING_WATER;
            }
        }, rand, position.getX(), position.getY(), position.getZ(), worldIn.getHeight());
    }
}
