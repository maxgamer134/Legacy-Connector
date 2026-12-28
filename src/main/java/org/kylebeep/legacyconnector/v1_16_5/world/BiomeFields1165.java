package org.kylebeep.legacyconnector.v1_16_5.world;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import org.kylebeep.legacyconnector.v1_16_5.migrate.SurfaceBuilder1165;
import org.kylebeep.legacyconnector.v1_17_1.world.structure.Structures1171;

/**
 * 1.16's biome fields that 1.18 dropped or retyped, as mods' access helpers read and write them on built biomes (forward/1.16.5
 * mc-calls {@code $get$}/{@code $set$} rows). Writes reach what stands for them in 1.21.1: a structure start joins the structure's biomes, a
 * surface builder becomes the biome's 1.16 surface; the per-step structure map and the flower list are derived in 1.21.1 (a structure carries its
 * own step, flowers come from the biome's features), so writing them changes nothing.
 */
public final class BiomeFields1165 {
    private BiomeFields1165() {}

    /** 1.16 {@code biome.structuresByStep}: a fresh map (1.21.1 structures carry their own step). */
    public static Map<?, ?> structuresByStep(Biome biome) {
        return new HashMap<>();
    }

    /** 1.16 {@code biome.structuresByStep = map}: nothing to change (the step belongs to the structure). */
    public static void setStructuresByStep(Biome biome, Map<?, ?> map) {
    }

    /** 1.16 {@code settings.structureStarts}: a mutable copy of what {@code settings.structures()} answers. */
    public static List<Supplier<?>> structureStarts(BiomeGenerationSettings settings) {
        return new ArrayList<>(Structures1165.structures(settings));
    }

    /** 1.16 {@code settings.structureStarts = list}: every structure in the list joins the biome of these settings. */
    public static void setStructureStarts(BiomeGenerationSettings settings, List<? extends Supplier<?>> starts) {
        if (starts == null) return;
        Identifier biome = biomeOf(settings);
        for (Supplier<?> s : starts) {
            Object structure = s == null ? null : s.get();
            if (structure == null) continue;
            if (biome != null) {
                Structures1171.addToBiome(biome, structure);
            } else {
                Identifier vanilla = StructureFeatures1165.structureOf(structure);
                if (vanilla != null) BiomeTerrain1165.settingsStart(settings, vanilla);
            }
        }
    }

    /** 1.16 {@code settings.surfaceBuilder}. */
    public static Supplier<?> surfaceBuilder(BiomeGenerationSettings settings) {
        return SurfaceBuilder1165.surfaceBuilderOf(settings);
    }

    /** 1.16 {@code settings.surfaceBuilder = supplier}: the biome's 1.16 surface from now on. */
    public static void setSurfaceBuilder(BiomeGenerationSettings settings, Supplier<?> surface) {
        Object value = surface == null ? null : surface.get();
        if (value == null) return;
        BiomeTerrain1165.settingsSurface(settings, value);
        Identifier biome = biomeOf(settings);
        if (biome != null) BiomeTerrain1165.idSurface(biome.toString(), value);
    }

    /** 1.16 {@code settings.flowerFeatures}: the biome's flower features (a mutable copy). */
    public static List<Supplier<?>> flowerFeatures(BiomeGenerationSettings settings) {
        List<Supplier<?>> out = new ArrayList<>();
        for (var f : settings.getBoneMealFeatures()) out.add(() -> f);
        return out;
    }

    /** 1.16 {@code settings.flowerFeatures = list}: nothing to change (1.21.1 takes a biome's flowers from its features). */
    public static void setFlowerFeatures(BiomeGenerationSettings settings, List<?> flowers) {
    }

    /** The id of the running world's biome with these settings, or null (no server, or settings of no biome there). */
    static Identifier biomeOf(BiomeGenerationSettings settings) {
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server == null) return null;
        for (Holder.Reference<Biome> b : server.registryAccess().lookupOrThrow(Registries.BIOME).listElements().toList()) {
            if (b.value().getGenerationSettings() == settings) return b.key().identifier();
        }
        return null;
    }
}
