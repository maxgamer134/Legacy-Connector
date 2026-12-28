package org.kylebeep.legacyconnector.v1_16_5.world;

import java.util.Optional;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.dimension.BuiltinDimensionTypes;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.SurfaceRules;
import net.minecraft.world.level.levelgen.VerticalAnchor;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

/**
 * 1.16 biomes in the overworld lay their own surface, as in 1.16, when TerraBlender is not installed (with it: {@code LegacySurfaceRules}). In the
 * columns of 1.16 biomes that brought a surface builder, {@link LegacySurfaceRule1165} runs after the bedrock floor; every other column goes straight to
 * the overworld's own rules.
 */
public final class OverworldSurface1165 {
    /** The overworld's settings, their own rule, and that rule with the 1.16 surfaces in front. */
    private record Joined(NoiseGeneratorSettings settings, SurfaceRules.RuleSource own, SurfaceRules.RuleSource rule) {}

    private static volatile NoiseGeneratorSettings overworld;
    private static volatile Joined joined;

    private OverworldSurface1165() {}

    /** From common setup, once. */
    public static void enable() {
        NeoForge.EVENT_BUS.addListener((ServerAboutToStartEvent e) -> bind(e.getServer()));
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent e) -> clear());
    }

    private static void clear() {
        overworld = null;
        joined = null;
    }

    private static void bind(MinecraftServer server) {
        clear();
        if (!BiomeTerrain1165.hasSurfaces()) return;
        for (var stem : server.registryAccess().registryOrThrow(Registries.LEVEL_STEM)) {
            if (stem.type().is(BuiltinDimensionTypes.OVERWORLD) && stem.generator() instanceof NoiseBasedChunkGenerator noise) {
                overworld = noise.generatorSettings().value();
                return;
            }
        }
    }

    /** The surface rule of {@code settings}: {@code own}, with the 1.16 surfaces in front when these are the overworld's settings. */
    public static SurfaceRules.RuleSource join(NoiseGeneratorSettings settings, SurfaceRules.RuleSource own) {
        if (settings != overworld) return own;
        Joined j = joined;
        if (j == null || j.settings != settings || j.own != own) joined = j = new Joined(settings, own, SurfaceRules.sequence(legacySurfaces(), own));
        return j.rule;
    }

    @SuppressWarnings("unchecked")
    private static SurfaceRules.RuleSource legacySurfaces() {
        ResourceKey<Biome>[] biomes = BiomeTerrain1165.surfaceIds().stream()
                .map(id -> ResourceKey.create(Registries.BIOME, Identifier.parse(id))).toArray(ResourceKey[]::new);
        return SurfaceRules.ifTrue(SurfaceRules.isBiome(biomes), rule());
    }

    /** The 1.16 biomes' own builders in 1.21.1's overworld (stone, water, sea level 63). */
    public static LegacySurfaceRule1165 builders() {
        return new LegacySurfaceRule1165(Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(), Blocks.STONE.defaultBlockState(),
                Blocks.WATER.defaultBlockState(), 63, true, true, Optional.empty(), Optional.empty());
    }

    /** The namespaces of the 1.16 biomes that brought a surface builder (TerraBlender picks a biome's surface rule by its namespace). */
    public static java.util.Set<String> namespaces() {
        java.util.Set<String> out = new java.util.TreeSet<>();
        for (String id : BiomeTerrain1165.surfaceIds()) out.add(Identifier.parse(id).getNamespace());
        return out;
    }

    /** Bedrock, then the 1.16 builders ({@link LegacySurfaceRule1165} for the overworld); null in a column no 1.16 builder laid. */
    public static SurfaceRules.RuleSource rule() {
        // vanilla's own bedrock rule: the builder answers for the whole column, bedrock would be missing under it
        SurfaceRules.RuleSource bedrock = SurfaceRules.ifTrue(
                SurfaceRules.verticalGradient("bedrock_floor", VerticalAnchor.bottom(), VerticalAnchor.aboveBottom(5)),
                SurfaceRules.state(Blocks.BEDROCK.defaultBlockState()));
        return SurfaceRules.sequence(bedrock, builders());
    }
}
