package legacyconnector.vb1_7_3.net.minecraft.block;

import java.util.Random;

import legacyconnector.vb1_7_3.net.minecraft.block.material.Material;
import legacyconnector.vb1_7_3.net.minecraft.entity.FallingBlockEntity;
import legacyconnector.vb1_7_3.net.minecraft.world.World;

/** Beta's falling block (MCP {@code BlockSand}): placed or touched, it looks three ticks later whether it has to fall. */
public class SandBlock extends Block {
    /** While a generator decorates, sand drops to its place at once instead of becoming an entity (MCP {@code fallInstantly}). */
    public static boolean fallInstantly = false;

    /** How far around the block the world has to be loaded for a falling entity. */
    private static final int LOADED_RADIUS = 32;

    public SandBlock(int id, int textureId) {
        super(id, textureId, Material.SAND);
    }

    @Override
    public void onPlaced(World world, int x, int y, int z) {
        world.scheduleBlockUpdate(x, y, z, id, getTickRate());
    }

    @Override
    public void neighborUpdate(World world, int x, int y, int z, int neighborId) { if(mcc$tellGame(world,x,y,z,neighborId))return;
        world.scheduleBlockUpdate(x, y, z, id, getTickRate());
    }

    @Override
    public void onTick(World world, int x, int y, int z, Random random) {
        // the floor of the hosting level: Beta's was always 0, a modern level may reach below it
        int floor = world.mcc$level() == null ? 0 : world.mcc$level().getMinBuildHeight();
        if (y < floor || !canFallThrough(world, x, y - 1, z)) return;
        // and where the hosting chunk ticks no entities (a falling block would hang there)
        boolean runs = !(world.mcc$level() instanceof net.minecraft.server.level.ServerLevel server) || server.isPositionEntityTicking(new net.minecraft.core.BlockPos(x, y, z));
        if (!fallInstantly && runs && world.isRegionLoaded(x, y, z, LOADED_RADIUS)) {
            world.spawnEntity(new FallingBlockEntity(world, x + 0.5F, y + 0.5F, z + 0.5F, id));
            return;
        }
        world.setBlock(x, y, z, 0);
        int landing = y;
        while (landing > floor && canFallThrough(world, x, landing - 1, z)) landing--;
        // as in Beta, what reaches the floor itself has fallen out of the world
        if (landing > floor) world.setBlock(x, landing, z, id);
    }

    @Override
    public int getTickRate() {
        return 3;
    }

    /** Whether sand falls through that place: air, fire, water or lava. */
    public static boolean canFallThrough(World world, int x, int y, int z) {
        int id = world.getBlockId(x, y, z);
        if (id == 0 || id == 51) return true;
        // the world answers for blocks without a legacy object too, which Beta could not have
        Material material = world.getMaterial(x, y, z);
        return material == Material.WATER || material == Material.LAVA;
    }
}
