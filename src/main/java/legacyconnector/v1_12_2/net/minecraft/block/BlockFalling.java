package legacyconnector.v1_12_2.net.minecraft.block;

import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;

/** A block that falls when nothing is under it (sand, gravel): a modern falling block entity carries its state. */
public class BlockFalling extends Block {
    /** World generation sets this so falling blocks drop at once instead of becoming entities. */
    public static boolean fallInstantly;

    public BlockFalling() {
        super(Material.SAND);
        setCreativeTab(legacyconnector.v1_12_2.net.minecraft.creativetab.CreativeTabs.BUILDING_BLOCKS);
    }

    public BlockFalling(Material material) {
        super(material);
    }

    private void mcc$scheduleFall(World world, BlockPos pos) {
        // through the accessor only: during generation it is the region, whose scheduled ticks go to the proto chunk (the real level is never read)
        var access = world == null ? null : world.mcc$access();
        if (access != null && mcc$modern instanceof net.minecraft.world.level.block.Block modern) access.scheduleTick(pos.mcc$modern(), modern, tickRate(world));
    }

    @Override
    public void onBlockAdded(World world, BlockPos pos, IBlockState state) {
        mcc$scheduleFall(world, pos);
    }

    @Override
    public void neighborChanged(IBlockState state, World world, BlockPos pos, Block block, BlockPos fromPos) {
        if (mcc$tellGame(world, pos, block, fromPos)) return;
        mcc$scheduleFall(world, pos);
    }

    @Override
    public void updateTick(World world, BlockPos pos, IBlockState state, Random rand) {
        if (!world.isRemote) checkFallable(world, pos);
    }

    private void checkFallable(World world, BlockPos pos) {
        if (!(world.mcc$access() instanceof net.minecraft.world.level.Level)) return; // generating: blocks do not fall
        var level = world.mcc$level();
        var mp = pos.mcc$modern();
        var below = mp.below();
        if (!(level instanceof net.minecraft.server.level.ServerLevel server) || mp.getY() < level.getMinBuildHeight()) return;
        var belowState = level.getBlockState(below);
        if (!(belowState.isAir() || net.minecraft.world.level.block.FallingBlock.isFree(belowState))) return;
        var state = level.getBlockState(mp);
        // also where a loaded chunk ticks no entities (1.12.2 had none such near loaded land): a falling block would hang there
        if (fallInstantly || !level.isAreaLoaded(mp, 32) || !server.isPositionEntityTicking(mp)) {
            level.removeBlock(mp, false);
            var p = below;
            while ((level.getBlockState(p).isAir() || net.minecraft.world.level.block.FallingBlock.isFree(level.getBlockState(p))) && p.getY() > level.getMinBuildHeight()) {
                p = p.below();
            }
            if (p.getY() > level.getMinBuildHeight()) level.setBlockAndUpdate(p.above(), state);
            return;
        }
        var falling = net.minecraft.world.entity.item.FallingBlockEntity.fall(server, mp, state);
        mcc$leaving = new Leaving(server, mp.immutable(), falling);
        org.kylebeep.legacyconnector.core.FallingStart.leftItsBlock(falling); // another block put there after this update tick, before the entity's first one
        if (org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.wrap(falling) instanceof legacyconnector.v1_12_2.net.minecraft.entity.item.EntityFallingBlock legacy) onStartFalling(legacy);
    }

    /** The block that began to fall in the running update tick, and where from. */
    private record Leaving(net.minecraft.server.level.ServerLevel level, net.minecraft.core.BlockPos from, net.minecraft.world.entity.Entity falling) {}

    private static Leaving mcc$leaving;
    static {
        org.kylebeep.legacyconnector.core.WorldStateReset.onServerStopped(BlockFalling::mcc$updateTickOver);
    }

    /**
     * A write of legacy code to the live level. 1.12's falling entity took its block away on its own first tick, and died when the block was no longer there: a mod's
     * marker block that calls the game's {@code updateTick} and then builds in its own place never fell. The modern entity takes the block at once, fell all the same,
     * and the marker built a second time where it landed (#788).
     */
    public static void mcc$wrote(net.minecraft.world.level.LevelAccessor level, net.minecraft.core.BlockPos pos) {
        Leaving l = mcc$leaving;
        if (l == null || l.level != level || !l.from.equals(pos)) return;
        mcc$leaving = null;
        l.falling.discard();
    }

    /** The update tick is over: what is written there from now on does not concern the falling block. */
    public static void mcc$updateTickOver() {
        mcc$leaving = null;
    }

    @Override
    public int tickRate(World world) {
        return 2;
    }

    /** Whether a falling block passes through the state (air, fire, liquids). */
    public static boolean canFallThrough(IBlockState state) {
        Material m = state.getMaterial();
        return m == Material.FIRE || m == Material.AIR || m == Material.WATER || m == Material.LAVA;
    }

    /** Called when the block turns into a falling block entity (mods override it to set the entity up). */
    protected void onStartFalling(legacyconnector.v1_12_2.net.minecraft.entity.item.EntityFallingBlock fallingEntity) {
    }

    public void onEndFalling(World world, BlockPos pos, IBlockState fallingState, IBlockState hitState) {
    }

    public void onBroken(World world, BlockPos pos) {
    }

    public int getDustColor(IBlockState state) {
        return -16777216;
    }

    /** 1.8 looked the block up itself. */
    public static boolean canFallInto(World world, BlockPos pos) {
        return canFallThrough(world.getBlockState(pos));
    }

    /** Dust trickles down from a block that hangs over nothing. */
    @Override
    public void randomDisplayTick(legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState stateIn, legacyconnector.v1_12_2.net.minecraft.world.World worldIn,
            legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, java.util.Random rand) {
        if (org.kylebeep.legacyconnector.v1_12_2.bridge.VanillaSwap1122.superToVanilla(this)) return; // a swapped vanilla block's super call
        if (rand.nextInt(16) != 0 || !canFallThrough(worldIn.getBlockState(pos.down()))) return;
        worldIn.spawnParticle(legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes.FALLING_DUST, pos.getX() + rand.nextFloat(), pos.getY() - 0.05D, pos.getZ() + rand.nextFloat(),
                0.0D, 0.0D, 0.0D, Block.getStateId(stateIn));
    }
}
