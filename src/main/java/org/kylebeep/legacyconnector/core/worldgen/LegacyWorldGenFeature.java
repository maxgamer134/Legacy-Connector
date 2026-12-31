package org.kylebeep.legacyconnector.core.worldgen;

import com.mojang.serialization.Codec;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import org.slf4j.LoggerFactory;

/**
 * One feature placed once per chunk in every biome (first in the generated biome modifier {@code legacyconnector:legacy_worldgen}),
 * which runs every registered legacy chunk decorator: the populate terrain events, and the legacy world generators that have no
 * placed feature of their own ({@link LegacyGenerators}: registered after the generated pack was built). Legacy decorators wrote into
 * the 2x2 chunk area offset by +8; a modern WorldGenRegion allows writes into all neighbours of the decorated chunk, so those writes
 * are legal.
 */
public class LegacyWorldGenFeature extends Feature<NoneFeatureConfiguration> {
    static final net.minecraft.resources.ResourceLocation ID = net.minecraft.resources.ResourceLocation.parse(LegacyGenerators.MODIFIER);

    /** Implemented by each legacy family's world generator bridge. */
    public interface Decorator {
        void decorate(WorldGenLevel level, int chunkX, int chunkZ, long seed);
    }

    private static final List<Decorator> DECORATORS = new CopyOnWriteArrayList<>();

    public LegacyWorldGenFeature(Codec<NoneFeatureConfiguration> codec) {
        super(codec);
    }

    /** Set while a legacy generator's populate decorates a chunk (ModernTerrain1710): the legacy world generators stay out. */
    private static final ThreadLocal<Boolean> GENERATORS_OFF = new ThreadLocal<>();

    /**
     * Runs a decoration without the legacy world generators (this feature, the per-generator features and their deep passes). 1.7.10's
     * {@code IChunkProvider.populate} placed the dimension's own features only; the generators ran from {@code GameRegistry.generateWorld},
     * which a mod regenerating a chunk calls separately.
     */
    public static void withoutLegacyGenerators(Runnable decoration) {
        Boolean previous = GENERATORS_OFF.get();
        GENERATORS_OFF.set(Boolean.TRUE);
        try {
            decoration.run();
        } finally {
            if (previous == null) GENERATORS_OFF.remove();
        }
    }

    /** Whether the legacy world generators are left out of the decoration running on this thread. */
    public static boolean legacyGeneratorsOff() {
        return GENERATORS_OFF.get() != null;
    }

    public static void addDecorator(Decorator decorator) {
        DECORATORS.add(decorator);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
        if (DECORATORS.isEmpty() || legacyGeneratorsOff()) return false;
        // old land has nothing to wait for: its decorators do what is left at once, while the chunk still says that it is old
        if (!RegionChunks.populatedBefore(ctx.level()) && LatePopulation.postpone(ctx.level(), ctx.origin(), ID)) return true;
        return decorate(ctx.level(), ctx.origin().getX() >> 4, ctx.origin().getZ() >> 4);
    }

    /** Runs the decorators for one chunk. */
    static boolean decorate(WorldGenLevel level, int chunkX, int chunkZ) {
        org.kylebeep.legacyconnector.core.ServerWork.enter(); // server work on a generation worker (see ServerWork)
        try {
            org.kylebeep.legacyconnector.core.SafeLog.repair(); // a thread whose log4j state broke (see SafeLog)
            if (DECORATORS.isEmpty() || legacyGeneratorsOff()) return false;
            for (Decorator d : DECORATORS) {
                try {
                    RegionChunks.previewing(level, () -> d.decorate(level, chunkX, chunkZ, level.getSeed()));
                } catch (RuntimeException | LinkageError e) {
                    GenerationFailures.report(LoggerFactory.getLogger("LegacyConnector/WorldGen"), "chunk decoration", null, "chunk " + chunkX + "," + chunkZ, e);
                }
            }
            return true;
        } finally {
            org.kylebeep.legacyconnector.core.ServerWork.exit();
        }
    }
}
