package legacyconnector.v1_12_2.net.minecraft.world.gen.feature;

import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;

/** Base of 1.12.2 tree generators: what a tree may grow into, and the dirt under it. */
public abstract class WorldGenAbstractTree extends WorldGenerator {
    public WorldGenAbstractTree(boolean notify) {
        super(notify);
    }

    /** The vanilla blocks 1.12.2's test for room passes: air, leaves, logs, saplings, vines, grass and dirt; not water, not tall grass, not snow. */
    static boolean growsInto(net.minecraft.world.level.block.state.BlockState s) {
        if (s.isAir()) return true;
        var b = s.getBlock();
        return b instanceof net.minecraft.world.level.block.LeavesBlock || b instanceof net.minecraft.world.level.block.RotatedPillarBlock && s.is(net.minecraft.tags.BlockTags.LOGS)
                || b instanceof net.minecraft.world.level.block.SaplingBlock || b instanceof net.minecraft.world.level.block.VineBlock
                || s.is(net.minecraft.world.level.block.Blocks.GRASS_BLOCK) || s.is(net.minecraft.world.level.block.Blocks.DIRT)
                || s.is(net.minecraft.world.level.block.Blocks.COARSE_DIRT) || s.is(net.minecraft.world.level.block.Blocks.PODZOL);
    }

    protected boolean canGrowInto(Block blockType) {
        if (blockType == null) return true;
        if (blockType.mcc$modern instanceof net.minecraft.world.level.block.Block modern && !(modern instanceof org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Block)) {
            return growsInto(modern.defaultBlockState());
        }
        IBlockState state = blockType.getDefaultState();
        Material m = state == null ? null : state.getMaterial();
        return m == Material.AIR || m == Material.LEAVES;
    }

    public void generateSaplings(World worldIn, Random random, BlockPos pos) {
    }

    /** Dirt under the trunk (grass and podzol become dirt, as 1.12 did). */
    protected void setDirtAt(World worldIn, BlockPos pos) {
        var s = mcc$modernAt(worldIn, pos);
        if (!s.is(net.minecraft.world.level.block.Blocks.DIRT)) mcc$setModern(worldIn, pos, net.minecraft.world.level.block.Blocks.DIRT.defaultBlockState());
    }

    /** Forge: the soil under a grown trunk hears {@code onPlantGrow} and decides: grass and farmland turn into dirt, podzol and a mod's soil stay. */
    protected void mcc$plantGrows(World worldIn, BlockPos soil, BlockPos source) {
        IBlockState state = worldIn.getBlockState(soil);
        if (state != null) state.getBlock().onPlantGrow(state, worldIn, soil, source);
    }

    public boolean isReplaceable(World world, BlockPos pos) {
        var s = mcc$modernAt(world, pos);
        if (s.getBlock() instanceof org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Block) {
            IBlockState legacy = world.getBlockState(pos);
            return legacy == null || mcc$roomIn(legacy, world, pos);
        }
        // air, leaves and logs answer for themselves; every other block goes to canGrowInto, which mods override
        if (s.isAir() || s.getBlock() instanceof net.minecraft.world.level.block.LeavesBlock || s.is(net.minecraft.tags.BlockTags.LOGS)) return true;
        IBlockState legacy = world.getBlockState(pos);
        return legacy == null || canGrowInto(legacy.getBlock());
    }

    /** 1.12.2 asked the block itself first: a mod's logs hold up the roof of its forest, and the trees under it have room all the same. */
    protected boolean mcc$roomIn(IBlockState state, World world, BlockPos pos) {
        Block block = state.getBlock();
        return block.isAir(state, world, pos) || block.isLeaves(state, world, pos) || block.isWood(world, pos) || canGrowInto(block);
    }

    /** Whether a tree puts its leaves (and an oak its trunk) here: air and leaves, a mod's block being asked. */
    protected boolean mcc$airOrLeaves(World world, BlockPos pos) {
        var s = mcc$modernAt(world, pos);
        if (s.getBlock() instanceof org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Block) {
            IBlockState legacy = world.getBlockState(pos);
            return legacy == null || legacy.getBlock().isAir(legacy, world, pos) || legacy.getBlock().isLeaves(legacy, world, pos);
        }
        return s.isAir() || s.getBlock() instanceof net.minecraft.world.level.block.LeavesBlock;
    }

    /** Whether leaves may go there: a mod's block is asked with {@code canBeReplacedByLeaves}. */
    protected boolean mcc$takesLeaves(World world, BlockPos pos) {
        if (!(mcc$modernAt(world, pos).getBlock() instanceof org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Block)) return mcc$airOrLeaves(world, pos);
        IBlockState legacy = world.getBlockState(pos);
        return legacy == null || legacy.getBlock().canBeReplacedByLeaves(legacy, world, pos);
    }

    /** Whether the block under a tree can hold it: grass, dirt, podzol, farmland (not mycelium); a mod's block is asked, as 1.12.2 asked every block. */
    protected boolean mcc$canSustain(World world, BlockPos pos) {
        var s = mcc$modernAt(world, pos);
        if (s.is(net.minecraft.tags.BlockTags.DIRT) && !s.is(net.minecraft.world.level.block.Blocks.MYCELIUM) || s.is(net.minecraft.world.level.block.Blocks.FARMLAND)) return true;
        if (s.getBlock() instanceof org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Block) {
            IBlockState legacy = world.getBlockState(pos);
            return legacy != null && mcc$soil(legacy, world, pos);
        }
        return false;
    }

    protected boolean mcc$soil(IBlockState state, World world, BlockPos pos) {
        return state.getBlock().canSustainPlant(state, world, pos, legacyconnector.v1_12_2.net.minecraft.util.EnumFacing.UP,
                (legacyconnector.v1_12_2.net.minecraftforge.common.IPlantable) legacyconnector.v1_12_2.net.minecraft.init.Blocks.SAPLING);
    }

    /** The trunk or leaves, placed so that modern leaves do not decay before their distance is computed. */
    @Override
    protected void setBlockAndNotifyAdequately(World worldIn, BlockPos pos, IBlockState state) {
        var modern = org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122.toModern(state);
        if (modern.getBlock() instanceof net.minecraft.world.level.block.LeavesBlock && modern.hasProperty(net.minecraft.world.level.block.LeavesBlock.DISTANCE)) {
            mcc$setModern(worldIn, pos, modern.setValue(net.minecraft.world.level.block.LeavesBlock.DISTANCE, 1));
            return;
        }
        super.setBlockAndNotifyAdequately(worldIn, pos, state);
    }
}
