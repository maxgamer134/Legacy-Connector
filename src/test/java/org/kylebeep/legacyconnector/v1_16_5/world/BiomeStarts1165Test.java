package org.kylebeep.legacyconnector.v1_16_5.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.biome.Biome;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_17_1.world.structure.ConfiguredStructureFeature1171;
import org.kylebeep.legacyconnector.v1_17_1.world.structure.StructureFeature1171;

/** A 1.16 mod that puts its own mineshafts in a biome takes the game's out of the biome's list; the game's structure must lose the biome. */
class BiomeStarts1165Test {
    private static final ResourceLocation SHAFT = ResourceLocation.withDefaultNamespace("mineshaft");
    private static final Map<ResourceLocation, Holder<Biome>> KNOWN = new HashMap<>();

    @BeforeAll
    static void bootstrap() {
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    /** The changes are kept for the whole run of the game: a test sees only the biomes it made itself. */
    @BeforeEach
    void onlyThisTestsBiomes() {
        KNOWN.clear();
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("startstest", path);
    }

    private static Holder<Biome> biome(ResourceLocation id) {
        return KNOWN.computeIfAbsent(id, k -> Holder.Reference.createStandAlone(new net.minecraft.core.HolderOwner<>() {}, ResourceKey.create(Registries.BIOME, k)));
    }

    private static List<Holder<Biome>> after(ResourceLocation structure, ResourceLocation... had) {
        HolderSet<Biome> set = BiomeStarts1165.changed(structure, HolderSet.direct(java.util.Arrays.stream(had).map(BiomeStarts1165Test::biome).toList()),
                (Function<ResourceLocation, Holder<Biome>>) KNOWN::get);
        return set == null ? null : set.stream().toList();
    }

    private static List<Supplier<?>> loading(ResourceLocation biome) {
        ConfiguredStructureFeature1171<?> shaft = StructureFeatures1165.field("MINESHAFT"), hold = StructureFeatures1165.field("STRONGHOLD");
        biome(biome);
        return new BiomeStarts1165.Starts(biome, List.<Supplier<?>>of(() -> shaft, () -> hold));
    }

    @Test
    void takingTheGamesMineshaftOutTakesTheBiomeFromIt() {
        ResourceLocation here = id("birch"), other = id("other");
        List<Supplier<?>> list = loading(here);
        list.removeIf(s -> ((ConfiguredStructureFeature1171<?>) s.get()).feature == StructureFeature1171.MINESHAFT);
        assertEquals(1, list.size());
        assertEquals(List.of(biome(other)), after(SHAFT, here, other));
        assertNull(after(ResourceLocation.withDefaultNamespace("stronghold"), here, other), "the other structure of the biome stays");
    }

    @Test
    void everyWayToTakeOneOutCounts() {
        ResourceLocation a = id("iterator"), b = id("clear"), c = id("set"), other = id("other");
        var it = loading(a).iterator();
        it.next();
        it.remove();
        loading(b).clear();
        List<Supplier<?>> list = loading(c);
        ConfiguredStructureFeature1171<?> igloo = StructureFeatures1165.field("IGLOO");
        list.set(0, () -> igloo);
        assertSame(igloo, list.get(0).get());
        assertEquals(List.of(biome(other)), after(SHAFT, a, b, c, other));
        assertEquals(List.of(biome(other), biome(c)), after(ResourceLocation.withDefaultNamespace("igloo"), other));
    }

    @Test
    void whatIsPutBackStays() {
        ResourceLocation here = id("back");
        List<Supplier<?>> list = loading(here);
        Supplier<?> shaft = list.remove(0);
        list.add(shaft);
        assertNull(after(SHAFT, here));
    }

    @Test
    void anAdditionReachesTheGamesStructure() {
        ResourceLocation here = id("added");
        ConfiguredStructureFeature1171<?> village = StructureFeatures1165.field("VILLAGE_PLAINS");
        loading(here).add(() -> village);
        assertEquals(List.of(biome(here)), after(ResourceLocation.withDefaultNamespace("village_plains")));
    }

    @Test
    void theGroundAboveACaveBiomeSaysWhatAModChanged() {
        ResourceLocation cleared = id("cleared"), untouched = id("untouched"), given = id("given");
        ConfiguredStructureFeature1171<?> village = StructureFeatures1165.field("VILLAGE_PLAINS");
        ResourceLocation plains = ResourceLocation.withDefaultNamespace("village_plains");
        loading(cleared).remove(0);
        loading(given).add(() -> village);
        Holder<Biome> cave = biome(ResourceLocation.withDefaultNamespace("lush_caves"));
        assertEquals(false, BiomeStarts1165.starts(SHAFT, true, h -> false, cave, () -> biome(cleared)), "a mod took the mineshaft out of the land above");
        assertEquals(true, BiomeStarts1165.starts(SHAFT, true, h -> true, cave, () -> biome(cleared)), "/place structure takes any biome");
        assertEquals(true, BiomeStarts1165.starts(SHAFT, true, h -> false, cave, () -> biome(untouched)));
        assertEquals(false, BiomeStarts1165.starts(SHAFT, false, h -> true, cave, () -> biome(untouched)));
        assertEquals(true, BiomeStarts1165.starts(plains, false, h -> true, cave, () -> biome(given)), "a mod gave it to the land above");
        assertEquals(true, BiomeStarts1165.starts(plains, true, h -> false, cave, () -> biome(cleared)), "another structure than the one taken out");
        assertEquals(true, BiomeStarts1165.starts(SHAFT, true, h -> false, biome(ResourceLocation.withDefaultNamespace("plains")), () -> {
            throw new AssertionError("no cave biome: the ground above is not asked");
        }));
    }
}
