package org.kylebeep.legacyconnector.v1_13_2.world;

import java.util.BitSet;
import java.util.Random;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.CarvingMask;
import net.minecraft.world.level.levelgen.carver.WorldCarver;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

/** What 1.13.2's carvers need around them: the world of the running step, the blocks its carvers have been at, and calls of a carver by its interface. */
public final class Carvers1132 {
    private static final ThreadLocal<Step> RUNNING = new ThreadLocal<>();

    private Carvers1132() {}

    /** Runs the carving of a chunk; {@code region} is the world its 1.13.2 carvers get. */
    public static void during(WorldGenRegion region, Runnable carving) {
        Step before = RUNNING.get();
        RUNNING.set(new Step(region, null));
        try {
            carving.run();
        } finally {
            if (before == null) RUNNING.remove();
            else RUNNING.set(before);
        }
    }

    /** The running step of the chunk, or null outside one (a mod's generator that carves in a step of its own has no world to give). */
    static Step step(ChunkPos chunk) {
        Step step = RUNNING.get();
        return step != null && step.region.getCenter().equals(chunk) ? step : null;
    }

    /** One chunk's carving. 1.13.2 kept one set of visited blocks for all carvers of the step. */
    static final class Step {
        private final WorldGenRegion region;
        private LevelAccessor level;
        private BitSet carved;

        Step(WorldGenRegion region, LevelAccessor level) {
            this.region = region;
            this.level = level;
        }

        LevelAccessor level() {
            if (level == null) level = new Region(region.getLevel(), region);
            return level;
        }

        /** The visited blocks as 1.13.2 numbered them ({@code x | z << 4 | y << 8}), beginning with those the game's own carvers took before. */
        BitSet carved(CarvingMask mask, ChunkPos chunk) {
            if (carved == null) {
                carved = new BitSet(65536);
                mask.stream(chunk).forEach(p -> {
                    if (p.getY() >= 0 && p.getY() < 256) carved.set(p.getX() & 15 | (p.getZ() & 15) << 4 | p.getY() << 8);
                });
            }
            return carved;
        }
    }

    /**
     * The region with an answer for the biomes beside the chunk. The game mixes a position's biome from its neighbours', which reach into the next chunk, and
     * the region of this step throws there; 1.13.2 read one column of the chunk.
     */
    private static final class Region extends WorldGenRegion {
        Region(ServerLevel level, WorldGenRegion of) {
            super(level, of.cache, of.generatingStep, of.getChunk(of.getCenter().x, of.getCenter().z));
        }

        @Override
        public Holder<Biome> getNoiseBiome(int x, int y, int z) {
            ChunkPos center = getCenter();
            boolean inside = QuartPos.toSection(x) == center.x && QuartPos.toSection(z) == center.z;
            return inside ? super.getNoiseBiome(x, y, z) : getUncachedNoiseBiome(x, y, z);
        }
    }

    /** {@link Carver1132}'s numbering into 1.21.1's mask. */
    static void copy(BitSet carved, CarvingMask mask, int minY, int maxY) {
        for (int i = carved.nextSetBit(0); i >= 0; i = carved.nextSetBit(i + 1)) {
            int y = i >> 8;
            if (y >= minY && y < maxY) mask.set(i & 15, y, i >> 4 & 15);
        }
    }

    // ---- a mod's call of IWorldCarver's methods: the carver may be one of the game's --------------------------------------------------

    public static boolean func_212246_a(WorldCarver<?> carver, BlockGetter level, Random random, int chunkX, int chunkZ, FeatureConfiguration config) {
        return of(carver).func_212246_a(level, random, chunkX, chunkZ, config);
    }

    public static boolean func_202522_a(WorldCarver<?> carver, LevelAccessor level, Random random, int chunkX, int chunkZ, int originalX, int originalZ,
            BitSet mask, FeatureConfiguration config) {
        return of(carver).func_202522_a(level, random, chunkX, chunkZ, originalX, originalZ, mask, config);
    }

    @SuppressWarnings("unchecked")
    private static Carver1132<FeatureConfiguration> of(WorldCarver<?> carver) {
        Carver1132<?> own = carver instanceof Carver1132<?> c ? c : carver == WorldCarver.CANYON ? Games.CANYON
                : carver == WorldCarver.NETHER_CAVE ? Games.NETHER_CAVE : Games.CAVE;
        return (Carver1132<FeatureConfiguration>) own;
    }

    /** The game's carvers as 1.13.2 had them, made when a mod first calls one itself. */
    private static final class Games {
        static final Carver1132<?> CAVE = new CaveWorldCarver1132();
        static final Carver1132<?> CANYON = new CanyonWorldCarver1132();
        static final Carver1132<?> NETHER_CAVE = new NetherCaveWorldCarver1132();
    }
}
