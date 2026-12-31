package legacyconnector.v1_12_2.net.minecraft.world.gen.feature;

import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraftforge.common.IPlantable;
import org.kylebeep.legacyconnector.core.worldgen.OldGiantTrees;

/** 1.12.2's huge pine or spruce, by 1.12.2's algorithm, with the podzol around it. */
public class WorldGenMegaPineTree extends WorldGenHugeTrees {
    private boolean useBaseHeight;

    public WorldGenMegaPineTree(boolean notify, boolean useBaseHeightIn) {
        super(notify, 13, 15, Blocks.LOG.getStateFromMeta(1), Blocks.LEAVES.getStateFromMeta(1));
        this.useBaseHeight = useBaseHeightIn;
    }

    @Override
    public boolean generate(World worldIn, Random rand, BlockPos position) {
        int height = getHeight(rand);
        if (!ensureGrowable(worldIn, rand, position, height)) return false;
        return OldGiantTrees.pine(new GiantSite(this, worldIn), rand, position.getX(), position.getY(), position.getZ(), height,
                useBaseHeight ? baseHeight : 3);
    }

    @Override
    public void generateSaplings(World worldIn, Random random, BlockPos pos) {
        OldGiantTrees.podzol(new OldGiantTrees.Ground() {
            @Override
            public boolean podzol(int x, int y, int z) {
                BlockPos at = new BlockPos(x, y, z);
                IBlockState state = worldIn.getBlockState(at);
                if (!state.getBlock().canSustainPlant(state, worldIn, at, EnumFacing.UP, (IPlantable) Blocks.SAPLING)) return false;
                setBlockAndNotifyAdequately(worldIn, at, Blocks.DIRT.getStateFromMeta(2));
                return true;
            }

            @Override
            public boolean ends(int x, int y, int z) {
                return worldIn.getBlockState(new BlockPos(x, y, z)).getMaterial() != Material.AIR;
            }
        }, random, pos.getX(), pos.getY(), pos.getZ());
    }
}
