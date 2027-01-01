package org.kylebeep.legacyconnector.v1_16_5.world;

import java.lang.ref.WeakReference;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.SurfaceRules;
import net.minecraft.world.level.levelgen.carver.CarvingContext;

/**
 * The biome whose builder lays a column. 1.16 ({@code NoiseBasedChunkGenerator.buildSurfaceAndBedrock}) asked for it once, one block above the ground,
 * and that biome's builder laid the whole column. 1.18 asks at the height of every block, so at the edge of a biome one column got the grounds of two.
 * A carver that dug through grass asked at the block itself, and still does.
 */
final class ColumnBiome1165 {
    /** The rules of one chunk are made one after the other on one thread and share this. */
    private static final ThreadLocal<WeakReference<ColumnBiome1165>> LAST = new ThreadLocal<>();

    private final SurfaceRules.Context context;
    private long column = Long.MIN_VALUE;
    private Holder<Biome> biome;

    private ColumnBiome1165(SurfaceRules.Context context) {
        this.context = context;
    }

    static ColumnBiome1165 of(SurfaceRules.Context context) {
        WeakReference<ColumnBiome1165> last = LAST.get();
        ColumnBiome1165 found = last == null ? null : last.get();
        if (found != null && found.context == context) return found;
        ColumnBiome1165 made = new ColumnBiome1165(context);
        LAST.set(new WeakReference<>(made));
        return made;
    }

    /** The biome of the column the surface system is at. The first block of a column is asked before anything in it changed. */
    Holder<Biome> get() {
        if (context.context instanceof CarvingContext) return context.biome.get();
        if (column != context.lastUpdateXZ) {
            int x = context.blockX;
            int z = context.blockZ;
            biome = context.biomeGetter.apply(new BlockPos(x, context.chunk.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x & 15, z & 15) + 1, z));
            column = context.lastUpdateXZ;
        }
        return biome;
    }
}
