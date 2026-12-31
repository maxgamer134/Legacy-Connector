package org.kylebeep.legacyconnector.core.worldgen;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * {@code legacyconnector:legacy_generator}: runs exactly one legacy world generator (named by the config, see {@link LegacyGenerators})
 * for the chunk the feature is placed in, with the legacy per-chunk seeding and the mod's generation lock. The feature's own random is
 * not used: the legacy seed formula makes generation the same as on the legacy version. Never throws: a failing generator is logged
 * (throttled) and the chunk goes on.
 */
public class LegacyGeneratorFeature extends Feature<LegacyGeneratorFeature.Config> {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/WorldGen");
    private static final Set<ResourceLocation> UNKNOWN = ConcurrentHashMap.newKeySet();

    /** The id of the legacy generator to run ({@code <modid>:legacy_worldgen/<name>}). */
    public record Config(ResourceLocation generator) implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.CODEC.fieldOf("generator").forGetter(Config::generator)).apply(i, Config::new));
    }

    public LegacyGeneratorFeature() {
        super(Config.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        ResourceLocation id = ctx.config().generator();
        if (LegacyWorldGenFeature.legacyGeneratorsOff() || RegionChunks.populatedBefore(ctx.level())) return false;
        if (LatePopulation.postpone(ctx.level(), ctx.origin(), id)) return true;
        return generate(ctx.level(), ctx.origin().getX() >> 4, ctx.origin().getZ() >> 4, id);
    }

    /** Runs a generator for one chunk. */
    static boolean generate(WorldGenLevel level, int chunkX, int chunkZ, ResourceLocation id) {
        org.kylebeep.legacyconnector.core.ServerWork.enter(); // server work on a generation worker (see ServerWork)
        try {
            org.kylebeep.legacyconnector.core.SafeLog.repair(); // a thread whose log4j state broke (see SafeLog)
            if (LegacyWorldGenFeature.legacyGeneratorsOff()) return false;
            LegacyGenerators.Generator g = LegacyGenerators.byId(id);
            if (g == null) {
                if (UNKNOWN.add(id)) LOG.warn("No legacy world generator {} is loaded; its feature does nothing", id);
                return false;
            }
            // what the run builds becomes a locatable structure start (LegacyGeneratorStructures); generation itself is unchanged
            LegacyGeneratorStructures.Observation observed = LegacyGeneratorStructures.begin(level, id);
            var audit = org.kylebeep.legacyconnector.core.worldgen.GenAudit.begin(g.modId(), g.generator(), org.kylebeep.legacyconnector.core.worldgen.GenAudit.dimensionOf(level));
            try {
                g.runner().run(level, chunkX, chunkZ);
                return true;
            } catch (RuntimeException | LinkageError e) {
                if (observed != null) observed.undone = true; // a failed run is not recorded
                GenerationFailures.report(LOG, "world generator " + id, g.generator(), "chunk " + chunkX + "," + chunkZ + " of " + level.getLevel().dimension().location(), e);
                return false;
            } finally {
                org.kylebeep.legacyconnector.core.worldgen.GenAudit.end(audit);
                LegacyGeneratorStructures.end(observed);
            }
        } finally {
            org.kylebeep.legacyconnector.core.ServerWork.exit();
        }
    }
}
