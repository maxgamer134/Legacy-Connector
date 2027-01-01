package org.kylebeep.legacyconnector.v1_13_2.world;

import com.google.common.collect.ImmutableSet;
import java.util.BitSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import org.kylebeep.legacyconnector.v1_15_2.migrate.Biomes1152;

/**
 * 1.13.2's abstract {@code WorldCarver}: what its carvers share, read in its bytecode. The members carry 1.13.2's ids where 1.14 dropped them; a mod's carver calls
 * and overrides them.
 */
public abstract class WorldCarver1132<C extends FeatureConfiguration> extends Carver1132<C> {
    /** The blocks a carver takes; 1.13.2's, and deepslate and tuff, which 1.21.1 puts where 1.13.2 had stone (y 0 to 8). */
    protected Set<Block> field_202531_g = ImmutableSet.of(Blocks.STONE, Blocks.GRANITE, Blocks.DIORITE, Blocks.ANDESITE, Blocks.DIRT, Blocks.COARSE_DIRT,
            Blocks.PODZOL, Blocks.GRASS_BLOCK, Blocks.TERRACOTTA, Blocks.WHITE_TERRACOTTA, Blocks.ORANGE_TERRACOTTA, Blocks.MAGENTA_TERRACOTTA,
            Blocks.LIGHT_BLUE_TERRACOTTA, Blocks.YELLOW_TERRACOTTA, Blocks.LIME_TERRACOTTA, Blocks.PINK_TERRACOTTA, Blocks.GRAY_TERRACOTTA,
            Blocks.LIGHT_GRAY_TERRACOTTA, Blocks.CYAN_TERRACOTTA, Blocks.PURPLE_TERRACOTTA, Blocks.BLUE_TERRACOTTA, Blocks.BROWN_TERRACOTTA,
            Blocks.GREEN_TERRACOTTA, Blocks.RED_TERRACOTTA, Blocks.BLACK_TERRACOTTA, Blocks.SANDSTONE, Blocks.RED_SANDSTONE, Blocks.MYCELIUM, Blocks.SNOW,
            Blocks.PACKED_ICE, Blocks.DEEPSLATE, Blocks.TUFF);
    /** The fluids a carver stays away from. */
    protected Set<Fluid> field_204634_f = ImmutableSet.of(Fluids.WATER);
    protected static final BlockState field_202525_a = Blocks.AIR.defaultBlockState();

    /** How many chunks away a cave may start. */
    public int func_202520_b() {
        return 4;
    }

    /** Carves the part of an ellipsoid that lies in the chunk. */
    protected abstract boolean func_202516_a(LevelAccessor level, long seed, int chunkX, int chunkZ, double x, double y, double z, double horizontal,
            double vertical, BitSet mask);

    /** Whether the carver takes the block. */
    protected boolean func_202519_b(BlockState state) {
        return field_202531_g.contains(state.getBlock());
    }

    /** The same with the block above: sand and gravel only where no water would come down. */
    protected boolean canReplaceBlock(BlockState state, BlockState above) {
        return func_202519_b(state) || (state.is(Blocks.SAND) || state.is(Blocks.GRAVEL)) && !above.getFluidState().is(FluidTags.WATER);
    }

    /** Whether one of the carver's fluids lies at the walls, the floor or the ceiling of the box. */
    protected boolean func_202524_a(LevelReader level, int chunkX, int chunkZ, int minX, int maxX, int minY, int maxY, int minZ, int maxZ) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int x = minX; x < maxX; x++) {
            for (int z = minZ; z < maxZ; z++) {
                for (int y = minY - 1; y <= maxY + 1; y++) {
                    if (field_204634_f.contains(level.getFluidState(pos.set(x + chunkX * 16, y, z + chunkZ * 16)).getType())) return true;
                    if (y != maxY + 1 && x != minX && x != maxX - 1 && z != minZ && z != maxZ - 1) y = maxY;
                }
            }
        }
        return false;
    }

    /** Whether a tunnel with that many steps left still reaches the chunk. */
    protected boolean func_202515_a(int chunkX, int chunkZ, double x, double z, int step, int steps, float width) {
        double dx = x - (chunkX * 16 + 8);
        double dz = z - (chunkZ * 16 + 8);
        double left = steps - step;
        double reach = width + 2.0F + 16.0F;
        return dx * dx + dz * dz - left * left <= reach * reach;
    }

    // ---- shared by the game's own ellipsoids --------------------------------------------------------------------------------------------

    /** The box of an ellipsoid inside a chunk: x and z in the chunk, both ends as 1.13.2 rounded them. Null when it lies too far away. */
    record Box(int minX, int maxX, int minY, int maxY, int minZ, int maxZ) {
        static Box of(int chunkX, int chunkZ, double x, double y, double z, double horizontal, double vertical, int top) {
            double centerX = chunkX * 16 + 8;
            double centerZ = chunkZ * 16 + 8;
            if (x < centerX - 16.0 - horizontal * 2.0 || z < centerZ - 16.0 - horizontal * 2.0 || x > centerX + 16.0 + horizontal * 2.0
                    || z > centerZ + 16.0 + horizontal * 2.0) return null;
            return new Box(Math.max(Mth.floor(x - horizontal) - chunkX * 16 - 1, 0), Math.min(Mth.floor(x + horizontal) - chunkX * 16 + 1, 16),
                    Math.max(Mth.floor(y - vertical) - 1, 1), Math.min(Mth.floor(y + vertical) + 1, top),
                    Math.max(Mth.floor(z - horizontal) - chunkZ * 16 - 1, 0), Math.min(Mth.floor(z + horizontal) - chunkZ * 16 + 1, 16));
        }

        boolean valid() {
            return minX <= maxX && minY <= maxY && minZ <= maxZ;
        }
    }

    /** One column of a cave or canyon under way: whether the surface was opened above. */
    static final class Column {
        final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        final BlockPos.MutableBlockPos beside = new BlockPos.MutableBlockPos();
        boolean surface;
    }

    /** A block of a cave or canyon: air, lava below {@code lavaBelow}, and the biome's top block on dirt that lies open now. */
    final boolean take(LevelAccessor level, BitSet mask, Column column, int worldX, int y, int worldZ, int lavaBelow, int index) {
        if (mask.get(index)) return false;
        mask.set(index);
        BlockPos.MutableBlockPos pos = column.pos.set(worldX, y, worldZ);
        BlockState state = level.getBlockState(pos);
        BlockState above = level.getBlockState(column.beside.set(worldX, y + 1, worldZ));
        if (state.is(Blocks.GRASS_BLOCK) || state.is(Blocks.MYCELIUM)) column.surface = true;
        if (!canReplaceBlock(state, above)) return false;
        if (y < lavaBelow) {
            level.setBlock(pos, LAVA.createLegacyBlock(), 2);
        } else {
            level.setBlock(pos, CAVE_AIR, 2);
            if (column.surface && level.getBlockState(column.beside.set(worldX, y - 1, worldZ)).is(Blocks.DIRT)) {
                level.setBlock(column.beside, Biomes1152.getSurfaceBuilderConfig(level.getBiome(pos).value()).getTopMaterial(), 2);
            }
        }
        return true;
    }
}
