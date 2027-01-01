package org.kylebeep.legacyconnector.v1_16_5.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.tags.TagLoader;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Forge 36's optional tag defaults: the tag holds them only when no data pack defines it. */
class OptionalTagDefaults1165Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @AfterEach
    void reset() {
        OptionalTagDefaults1165.clear();
    }

    private static final ResourceLocation TAG = ResourceLocation.parse("mymod:fuels");

    @Test
    void anUndefinedOptionalTagTakesItsDefaults() {
        Supplier<Object> stick = () -> Items.STICK;
        OptionalTagDefaults1165.add(Registries.ITEM, TAG, Set.of(stick));
        Map<ResourceLocation, List<TagLoader.EntryWithSource>> loaded = new HashMap<>();
        OptionalTagDefaults1165.addMissing(Registries.tagsDirPath(Registries.ITEM), loaded, ArrayList::new);
        List<TagLoader.EntryWithSource> entries = loaded.get(TAG);
        assertEquals(1, entries.size());
        assertEquals("minecraft:stick", entries.get(0).entry().toString());
        assertEquals(OptionalTagDefaults1165.SOURCE, entries.get(0).source());
    }

    @Test
    void aTagTheDataDefinesKeepsTheData() {
        OptionalTagDefaults1165.add(Registries.ITEM, TAG, Set.of((Supplier<Object>) () -> Items.STICK));
        Map<ResourceLocation, List<TagLoader.EntryWithSource>> loaded = new HashMap<>();
        loaded.put(TAG, new ArrayList<>());
        OptionalTagDefaults1165.addMissing(Registries.tagsDirPath(Registries.ITEM), loaded, ArrayList::new);
        assertTrue(loaded.get(TAG).isEmpty(), "an empty data tag stays empty");
    }

    @Test
    void otherRegistriesAreUntouched() {
        OptionalTagDefaults1165.add(Registries.ITEM, TAG, Set.of((Supplier<Object>) () -> Items.STICK));
        Map<ResourceLocation, List<TagLoader.EntryWithSource>> loaded = new HashMap<>();
        OptionalTagDefaults1165.addMissing(Registries.tagsDirPath(Registries.BLOCK), loaded, ArrayList::new);
        assertTrue(loaded.isEmpty());
    }

    /** {@code isDefaulted()}: no data pack defined the tag, although it holds its mod's values now; a later load with a file ends that. */
    @Test
    void aTagOfDefaultsSaysSo() {
        var tag = org.kylebeep.legacyconnector.v1_17_1.migrate.NamedTag1171.of(Registries.ITEM, TAG);
        OptionalTagDefaults1165.add(Registries.ITEM, TAG, Set.of((Supplier<Object>) () -> Items.STICK));
        Map<ResourceLocation, List<TagLoader.EntryWithSource>> loaded = new HashMap<>();
        OptionalTagDefaults1165.addMissing(Registries.tagsDirPath(Registries.ITEM), loaded, ArrayList::new);
        try (var bound = new org.kylebeep.legacyconnector.BoundItemTags(Map.of(tag.key().location(), List.of(Items.STICK)))) {
            assertTrue(tag.isDefaulted(), "bound, with the defaults");
            OptionalTagDefaults1165.addMissing(Registries.tagsDirPath(Registries.ITEM), loaded, ArrayList::new);
            org.junit.jupiter.api.Assertions.assertFalse(tag.isDefaulted(), "a data pack's file now");
        }
    }

    /** Forge's dirt is the tag the mods' own dirt files fill, with Forge's five blocks in it. */
    @Test
    void forgesDirtIsWhereTheModsDirtIs() throws Exception {
        var dirt = (org.kylebeep.legacyconnector.v1_17_1.migrate.NamedTag1171<?>) org.kylebeep.legacyconnector.v1_17_1.migrate.Tags1171.forgeBlockField("DIRT");
        ResourceLocation id = dirt.key().location();
        assertEquals(org.kylebeep.legacyconnector.v1_20_1.migrate.ConventionTags1201.map(ResourceLocation.parse("forge:dirt")), id);
        try (var in = getClass().getClassLoader().getResourceAsStream("data/" + id.getNamespace() + "/tags/block/" + id.getPath() + ".json")) {
            var names = new java.util.TreeSet<String>();
            com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(in)).getAsJsonObject().getAsJsonArray("values").forEach(v -> names.add(v.getAsString()));
            assertEquals(Set.of("minecraft:dirt", "minecraft:grass_block", "minecraft:coarse_dirt", "minecraft:podzol", "minecraft:mycelium"), names);
        }
    }
}
