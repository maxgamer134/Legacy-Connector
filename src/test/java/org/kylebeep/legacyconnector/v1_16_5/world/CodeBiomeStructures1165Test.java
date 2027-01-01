package org.kylebeep.legacyconnector.v1_16_5.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.List;
import java.util.function.Supplier;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_16_5.migrate.ConfiguredSurfaceBuilder1165;
import org.kylebeep.legacyconnector.v1_17_1.world.structure.ConfiguredStructureFeature1171;
import org.kylebeep.legacyconnector.v1_17_1.world.structure.Structures1171;
import org.kylebeep.legacyconnector.v1_18_2.world.GenerationSettingsBuilder1182;
import org.kylebeep.legacyconnector.v1_19_2.migrate.Worldgen1192;

/** A biome a mod makes in code: its builder's list of structures is one list that holds what it is given, and goes with the settings. */
class CodeBiomeStructures1165Test {
    @BeforeAll
    static void game() {
        GameForTests.boot();
    }

    private static final ConfiguredStructureFeature1171<?> SHAFT = StructureFeatures1165.field("MINESHAFT"), HOLD = StructureFeatures1165.field("STRONGHOLD");

    private static GenerationSettingsBuilder1182 builder() {
        return new GenerationSettingsBuilder1182(new BiomeGenerationSettings.PlainBuilder());
    }

    private static List<?> of(Iterable<? extends Supplier<?>> starts) {
        List<Object> out = new java.util.ArrayList<>();
        for (Supplier<?> s : starts) out.add(s.get());
        return out;
    }

    @Test
    void theListIsOneAndKeepsWhatItIsGiven() {
        var builder = builder();
        Structures1171.addStructureStart(builder, SHAFT);
        List<Supplier<?>> list = Structures1171.structures(builder);
        assertEquals(List.of(SHAFT), of(list));
        list.add(() -> HOLD);
        assertSame(list, Structures1171.structures(builder));
        for (var i = list.iterator(); i.hasNext();) if (i.next().get() == SHAFT) i.remove();
        BiomeGenerationSettings settings = Worldgen1192.build(builder);
        list.clear();
        assertEquals(List.of(HOLD), of(Structures1165.structures(settings)), "the settings keep what was there when they were built");
    }

    @Test
    void aBuilderMadeFromSettingsStartsWithTheirStructuresAndSurface() {
        var first = builder();
        Structures1171.addStructureStart(first, SHAFT);
        ConfiguredSurfaceBuilder1165 surface = ConfiguredSurfaceBuilder1165.named("DESERT");
        assertNotNull(surface);
        BiomeTerrain1165.surfaceBuilder(first, surface);
        var copy = new GenerationSettingsBuilder1182(Worldgen1192.build(first));
        assertEquals(List.of(SHAFT), of(Structures1171.structures(copy)));
        assertSame(surface, copy.getSurfaceBuilder().orElseThrow().get());
        Structures1171.addStructureStart(copy, HOLD);
        BiomeGenerationSettings settings = Worldgen1192.build(copy);
        assertEquals(List.of(SHAFT, HOLD), of(Structures1165.structures(settings)));
        assertSame(surface, BiomeTerrain1165.surfaceOfSettings(settings));
        // never asked for its list before it is built
        assertEquals(List.of(SHAFT, HOLD), of(Structures1165.structures(Worldgen1192.build(new GenerationSettingsBuilder1182(settings)))));
    }

    @Test
    void aListWrittenToSettingsReplacesTheirs() {
        var builder = builder();
        Structures1171.addStructureStart(builder, SHAFT);
        BiomeGenerationSettings settings = Worldgen1192.build(builder);
        BiomeFields1165.setStructureStarts(settings, List.<Supplier<?>>of(() -> HOLD));
        assertEquals(List.of(HOLD), of(Structures1165.structures(settings)));
    }
}
