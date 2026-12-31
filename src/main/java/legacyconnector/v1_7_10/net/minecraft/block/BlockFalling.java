package legacyconnector.v1_7_10.net.minecraft.block;

import java.util.Random;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaOps;

/**
 * A block that falls when nothing holds it up (sand, gravel, anvils, mods' falling blocks). A mod's falling block falls as a modern
 * falling block entity carrying its state; vanilla blocks fall through the modern game.
 */
public class BlockFalling extends Block {
    /** Set while chunks generate: blocks drop to the ground at once instead of becoming falling entities. */
    public static boolean fallInstantly; // for mods to link against: reads and writes go through the two methods below
    private static final ThreadLocal<Boolean> FALL_INSTANTLY = new ThreadLocal<>();

    /** The old game's {@code fallInstantly}: each thread has its own, as several chunks are populated at once and sand elsewhere falls as ever. */
    public static boolean mcc$get$fallInstantly() {
        return FALL_INSTANTLY.get() != null;
    }

    public static void mcc$set$fallInstantly(boolean value) {
        if (value) FALL_INSTANTLY.set(Boolean.TRUE);
        else FALL_INSTANTLY.remove();
    }

    public BlockFalling(org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaInfo info) {
        super(info);
    }

    protected BlockFalling(Material material) {
        super(material);
    }

    public BlockFalling() {
        this(Material.sand);
        setCreativeTab(legacyconnector.v1_7_10.net.minecraft.creativetab.CreativeTabs.tabBlock);
    }

    @Override
    public void onBlockAdded(World world, int x, int y, int z) {
        if (mcc$vanilla != null) super.onBlockAdded(world, x, y, z);
        else world.scheduleBlockUpdate(x, y, z, this, tickRate(world));
    }

    @Override
    public void onNeighborBlockChange(World world, int x, int y, int z, Block neighbor) {
        if (mcc$vanilla != null) super.onNeighborBlockChange(world, x, y, z, neighbor);
        else world.scheduleBlockUpdate(x, y, z, this, tickRate(world));
    }

    @Override
    public void updateTick(World world, int x, int y, int z, Random random) {
        if (mcc$vanilla != null) {
            super.updateTick(world, x, y, z, random);
            return;
        }
        if (!world.isRemote) mcc$tryToFall(this, world, x, y, z);
    }

    /** {@code func_149830_m}: starts falling (or, in generation, drops straight to the ground) when the block below is free. */
    static void mcc$tryToFall(Block self, World world, int x, int y, int z) {
        if (!canFallBelow(world, x, y - 1, z) || y < world.mcc$buildBottom()) return;
        var level = VanillaOps.server(world);
        if (!mcc$get$fallInstantly() && level != null) {
            var pos = VanillaOps.pos(x, y, z);
            var state = level.getBlockState(pos);
            if (org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter.sameFamily(state.getBlock(), org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge.modernBlock(self))) {
                // the block stands until the entity's first tick (core/FallingStart); its tile entity's data is carried and lands with it
                var be = level.getBlockEntity(pos);
                var data = be != null ? be.saveWithoutMetadata(level.registryAccess()) : null;
                var legacy = new legacyconnector.v1_7_10.net.minecraft.entity.item.EntityFallingBlock(world, x + 0.5F, y + 0.5F, z + 0.5F, self, world.getBlockMetadata(x, y, z));
                if (legacy.mcc$entity instanceof net.minecraft.world.entity.item.FallingBlockEntity falling) {
                    org.kylebeep.legacyconnector.v1_7_10.entity.ModernAccess.setFallingBlockState(falling, state);
                    if (data != null) falling.blockData = data;
                }
                if (self instanceof BlockFalling own) {
                    try {
                        own.onStartFalling(legacy);
                    } catch (RuntimeException | LinkageError e) {
                        org.kylebeep.legacyconnector.core.degraded.LegacyCall.failed("onStartFalling", self, e, null);
                    }
                }
                world.spawnEntityInWorld(legacy);
            }
            return;
        }
        boolean egg = self instanceof BlockDragonEgg; // set down without its metadata, and without telling its neighbours
        int meta = egg ? 0 : world.getBlockMetadata(x, y, z);
        world.setBlockToAir(x, y, z);
        int bottom = world.mcc$buildBottom();
        while (canFallBelow(world, x, y - 1, z) && y > bottom) --y;
        if (y > bottom) world.setBlock(x, y, z, self, meta, egg ? 2 : 3);
    }

    /** {@code func_149829_a}: called with the falling entity before it spawns (anvils make it hurt what it lands on). */
    protected void onStartFalling(legacyconnector.v1_7_10.net.minecraft.entity.item.EntityFallingBlock entity) {
    }

    @Override
    public int tickRate(World world) {
        return 2;
    }

    /** {@code func_149831_e}: whether a falling block can move into the position (air, fire, water or lava). */
    public static boolean canFallBelow(World world, int x, int y, int z) {
        Block block = world.getBlock(x, y, z);
        if (block.isAir(world, x, y, z)) return true;
        if (block == legacyconnector.v1_7_10.net.minecraft.init.Blocks.fire) return true;
        Material material = block.getMaterial();
        return material == Material.water || material == Material.lava;
    }

    /** {@code func_149828_a}: called where the block landed (anvils play their landing sound). */
    public void playSoundWhenFallen(World world, int x, int y, int z, int meta) {
    }
}
