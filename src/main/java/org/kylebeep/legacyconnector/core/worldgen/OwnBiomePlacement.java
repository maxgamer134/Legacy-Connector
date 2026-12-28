package org.kylebeep.legacyconnector.core.worldgen;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.dimension.BuiltinDimensionTypes;
import net.minecraft.world.level.dimension.LevelStem;
import net.neoforged.neoforge.common.Tags;
import org.kylebeep.legacyconnector.core.LegacyConfig;
import org.kylebeep.legacyconnector.core.NativeMods;
import org.kylebeep.legacyconnector.mixin.BiomeSourcePossibleBiomesAccessor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Places the legacy biomes in the overworld unless they are TerraBlender regions: when TerraBlender is not installed, or no region could be registered.
 *
 * <p>The world's own biome is looked up first and only replaced where a legacy biome wins the area ({@link LegacyBiomeLayout}). Everything else stays as
 * the world has it: the biomes of world mods such as Terralith, and all oceans, rivers, shores, peaks and caves.
 */
public final class OwnBiomePlacement {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Biomes");

    /** The placement of the running server and the overworld biome sources it applies to. */
    private record Placement(List<MultiNoiseBiomeSource> sources, BiomeAreas areas, LegacyBiomeLayout<Holder<Biome>> layout) {}

    private static volatile Placement placement;

    private OwnBiomePlacement() {}

    /** The biome at a quart position: the legacy biome that belongs there, else {@code own}, the one the source chose. */
    public static Holder<Biome> replace(MultiNoiseBiomeSource source, Holder<Biome> own, int x, int y, int z, Climate.Sampler sampler) {
        Placement p = placement;
        return p == null || !isOneOf(p.sources, source) ? own : replace(p, own, sampler.sample(x, y, z), x, z);
    }

    /** The same for a climate that need not be the place's own ({@link BiomeVariants} asks for the land behind a beach). */
    static Holder<Biome> replace(MultiNoiseBiomeSource source, Holder<Biome> own, Climate.TargetPoint climate, int x, int z) {
        Placement p = placement;
        return p == null || !isOneOf(p.sources, source) ? own : replace(p, own, climate, x, z);
    }

    private static Holder<Biome> replace(Placement p, Holder<Biome> own, Climate.TargetPoint climate, int x, int z) {
        LegacyBiomeLayout.Contest<Holder<Biome>> contest = p.layout.at(climate);
        if (contest.analog() == null) return own;
        // a world mod may shape the land differently from vanilla's climate layout: water, shores, peaks and caves stay
        if (!own.is(contest.analog()) && keepsItsPlace(own)) return own;
        Holder<Biome> legacy = contest.winner(p.areas.at(x, z));
        return legacy == null ? own : legacy;
    }

    /** Whether legacy biomes are placed as {@code source} is asked: a copy of its climate table does not have them. */
    public static boolean placesIn(BiomeSource source) {
        Placement p = placement;
        return p != null && source instanceof MultiNoiseBiomeSource noise && isOneOf(p.sources, noise);
    }

    private static boolean isOneOf(List<MultiNoiseBiomeSource> sources, MultiNoiseBiomeSource source) {
        for (MultiNoiseBiomeSource s : sources) if (CopiedBiomeSource.same(s, source)) return true;
        return false;
    }

    private static boolean keepsItsPlace(Holder<Biome> own) {
        return own.is(BiomeTags.IS_OCEAN) || own.is(BiomeTags.IS_RIVER) || own.is(BiomeTags.IS_BEACH) || own.is(Biomes.STONY_SHORE)
                || own.is(Biomes.MUSHROOM_FIELDS) || own.is(Tags.Biomes.IS_MOUNTAIN_PEAK) || own.is(Tags.Biomes.IS_UNDERGROUND) || own.is(Tags.Biomes.IS_CAVE);
    }

    static void clear() {
        placement = null;
    }

    /** Before the server's worlds are made: sets up the placement for every dimension of the overworld's type. */
    static void bind(MinecraftServer server) {
        clear();
        if (BiomePlacement.hasTerraBlenderRegion()) return;
        try {
            double frequency = LegacyConfig.legacyBiomeFrequency();
            Registry<Biome> biomes = server.registryAccess().lookupOrThrow(Registries.BIOME);
            List<BiomePlacement.Entry> entries = BiomePlacement.entries(biomes);
            if (entries.isEmpty() || frequency <= 0) return;
            var layout = new LegacyBiomeLayout<Holder<Biome>>(BiomePlacement.vanillaOverworld(), entries, biomes::getOrThrow, frequency);
            List<MultiNoiseBiomeSource> sources = new ArrayList<>();
            for (LevelStem stem : server.registryAccess().lookupOrThrow(Registries.LEVEL_STEM)) {
                if (!stem.type().is(BuiltinDimensionTypes.OVERWORLD)) continue;
                if (!(stem.generator().getBiomeSource() instanceof MultiNoiseBiomeSource source)) continue;
                addPossibleBiomes(source, entries, biomes);
                stem.generator().refreshFeaturesPerStep();
                sources.add(source);
            }
            placement = new Placement(List.copyOf(sources), new BiomeAreas(server.getWorldData().worldGenOptions().seed()), layout);
            LOG.info("Legacy biomes: {} biome(s) placed by Legacy Connector ({}), in {} dimension(s)", entries.size(),
                    NativeMods.isLoaded("terrablender") ? "no TerraBlender region" : "no TerraBlender", sources.size());
        } catch (RuntimeException | LinkageError e) {
            LOG.error("Legacy biomes could not be placed; the overworld keeps its own biomes only", e);
        }
    }

    /** Trees, ores and structures only generate in biomes the source lists. */
    private static void addPossibleBiomes(MultiNoiseBiomeSource source, List<BiomePlacement.Entry> entries, Registry<Biome> biomes) {
        Set<Holder<Biome>> all = new LinkedHashSet<>(source.possibleBiomes());
        for (BiomePlacement.Entry e : entries) all.add(biomes.getOrThrow(e.biome()));
        Set<Holder<Biome>> fixed = java.util.Collections.unmodifiableSet(all);
        ((BiomeSourcePossibleBiomesAccessor) source).legacyconnector$setPossibleBiomes(() -> fixed);
    }
}
