package org.kylebeep.legacyconnector.v1_7_10.bridge;

import legacyconnector.v1_7_10.net.minecraft.world.ChunkCache;
import legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess;
import legacyconnector.v1_7_10.net.minecraft.world.World;

/**
 * The build range of the world a legacy method was handed. 1.7.10 code hard-codes 0..255 on its y parameter (RotaryCraft's and
 * ChromatiCraft's {@code ItemBlockPlacer.checkValidBounds}: {@code y >= 0 && y < world.provider.getHeight() - 1}, so machines could
 * not be placed below y=0 of a modern overworld); the loader's BuildHeightRewriter turns {@code y < 0}, {@code y > 0},
 * {@code y >= 256} and {@code y > 255} on such a parameter into comparisons with these. Generation views and worlds that are
 * 0..256 answer 1.7.10's range, so nothing changes there.
 */
public final class BuildHeight {
    private BuildHeight() {}

    /** The lowest y (0 in 1.7.10). */
    public static int bottom(IBlockAccess world) {
        if (world instanceof World w) return w.mcc$buildBottom();
        if (world instanceof ChunkCache c && c.worldObj != null) return c.worldObj.mcc$buildBottom();
        if (BlockAccessView.behind(world) instanceof BlockAccessView v) return v.buildBottom();
        return 0;
    }

    /** One above the highest y (256 in 1.7.10). */
    public static int top(IBlockAccess world) {
        if (world instanceof World w) return w.mcc$buildTop();
        if (world instanceof ChunkCache c && c.worldObj != null) return c.worldObj.mcc$buildTop();
        if (BlockAccessView.behind(world) instanceof BlockAccessView v) return v.buildTop();
        return 256;
    }

    /**
     * {@code floor} blocks above the bottom of the tile entity's world: the loader's WorldFloorClampRewriter turns a tile's
     * {@code if (y < 5) y = 5} on a height picked around itself (Thaumcraft's Arcane Lamp) into a clamp to this, so it means
     * "above the bedrock floor" in a world that starts below y=0 too.
     */
    public static int aboveFloor(legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity tile, int floor) {
        World world = tile == null ? null : tile.worldObj;
        return world == null ? floor : world.mcc$buildBottom() + floor;
    }

    /** The block coordinate of a position: the loader's replacement for {@code (int) posY}, which is wrong below y=0. */
    public static int floor(double y) {
        return (int) Math.floor(y);
    }

    /**
     * {@code world.getBlock(x, y, z)} counted from the world's bottom: the loader's WorldFloorReadRewriter makes a read of 1.7.10's bedrock
     * layer by its literal height ({@code getBlock(x, 0, z)}, "is there ground under this column", Too Much TNT's house TNTs) read the
     * real bottom layer of a world that starts below y=0. The same read in worlds that keep 1.7.10's range.
     */
    public static legacyconnector.v1_7_10.net.minecraft.block.Block floorBlock(IBlockAccess world, int x, int y, int z) {
        return world.getBlock(x, bottom(world) + y, z);
    }

    /** {@code world.isAirBlock(x, y, z)} counted from the world's bottom, as {@link #floorBlock} ("void world" checks). */
    public static boolean floorAir(IBlockAccess world, int x, int y, int z) {
        return world.isAirBlock(x, bottom(world) + y, z);
    }

    /** {@code world.getBlockMetadata(x, y, z)} counted from the world's bottom, as {@link #floorBlock}. */
    public static int floorMeta(IBlockAccess world, int x, int y, int z) {
        return world.getBlockMetadata(x, bottom(world) + y, z);
    }

    /** The highest y (255 in 1.7.10). */
    public static int lastY(IBlockAccess world) {
        return top(world) - 1;
    }

    /** {@link #bottom(IBlockAccess)} of the world an entity is in. */
    public static int bottom(legacyconnector.v1_7_10.net.minecraft.entity.Entity entity) {
        return entity == null ? 0 : bottom(legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$worldObj(entity));
    }

    /** {@link #top(IBlockAccess)} of the world an entity is in. */
    public static int top(legacyconnector.v1_7_10.net.minecraft.entity.Entity entity) {
        return entity == null ? 256 : top(legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$worldObj(entity));
    }

    /** {@link #lastY(IBlockAccess)} of the world an entity is in. */
    public static int lastY(legacyconnector.v1_7_10.net.minecraft.entity.Entity entity) {
        return top(entity) - 1;
    }

    /** Shifts a 1.7.10 negative void-kill threshold (e.g. {@code posY > -10.0}) by the world's real build bottom. */
    public static double shiftBottom(legacyconnector.v1_7_10.net.minecraft.entity.Entity entity, double threshold) {
        return threshold + (entity != null ? bottom(legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$worldObj(entity)) : 0);
    }

    /**
     * Shifts a 1.7.10 negative void threshold that code compares with the camera entity's position by the bottom of the world being viewed (the
     * client's level; the threshold itself without one, or where the level keeps 1.7.10's range).
     */
    public static double shiftBottomView(double threshold) {
        if (!net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) return threshold;
        return threshold + ClientBottom.get();
    }

    private static final class ClientBottom {
        static int get() {
            var level = net.minecraft.client.Minecraft.getInstance().level;
            return level == null ? 0 : Math.min(0, level.getMinBuildHeight());
        }
    }
}
