package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

/** The ids of a failed registry freeze, which the containment's retry leaves out together with every legacy entry that names them. */
class DataContainment1201Test {
    @Test
    void unboundValuesAsListedByTheRegistry() {
        String message = "Unbound values in registry ResourceKey[minecraft:root / minecraft:worldgen/placed_feature]: "
                + "[productivebees:crimson_fungus_bees, productivebees:warped_fungus_bees]";
        assertEquals(List.of("productivebees:crimson_fungus_bees", "productivebees:warped_fungus_bees"),
                List.copyOf(DataContainment1201.unboundIds(message)));
        assertEquals(List.of("tetra:forged_ruins/up_cap"), List.copyOf(DataContainment1201.unboundIds(
                "Unbound values in registry ResourceKey[minecraft:root / minecraft:worldgen/template_pool]: [tetra:forged_ruins/up_cap]")));
    }

    @Test
    void unboundValuesWrittenAsKeys() {
        assertEquals(List.of("a:b", "c:d"), List.copyOf(DataContainment1201.unboundIds(
                "Unbound values in registry ResourceKey[minecraft:root / minecraft:worldgen/biome]: [ResourceKey[minecraft:worldgen/biome / a:b], "
                        + "ResourceKey[minecraft:worldgen/biome / c:d]]")));
    }

    @Test
    void otherMessagesNameNothing() {
        assertTrue(DataContainment1201.unboundIds("Failed to parse either").isEmpty());
        assertTrue(DataContainment1201.unboundIds("Unbound values in registry ResourceKey[minecraft:root / minecraft:worldgen/biome]").isEmpty());
    }

    /** A mod's feature type and its configured feature share an id; the entry is missing, and the six entries of that type are not. */
    @Test
    void anEntryOfATypeDoesNotNameTheMissingEntryOfTheSameId() {
        var missing = java.util.Set.of("m:scarecrow");
        assertNull(DataContainment1201.names("{\"type\":\"m:scarecrow\",\"config\":{\"body\":{\"Name\":\"m:scarecrow\"}}}", missing));
        assertNull(DataContainment1201.names("{\"type\":\"legacyconnector:decorated_1171\",\"config\":{\"feature\":{\"type\":\"m:scarecrow\",\"config\":{}},\"placement\":[]}}",
                missing));
        assertNull(DataContainment1201.names("{\"elements\":[{\"element_type\":\"m:scarecrow\",\"processors\":[{\"processor_type\":\"m:scarecrow\"}]}]}", missing));
        assertEquals("m:scarecrow", DataContainment1201.names("{\"feature\":\"m:scarecrow\",\"placement\":[]}", missing));
        assertEquals("m:scarecrow", DataContainment1201.names("{\"features\":[[],[\"m:scarecrow\"]]}", missing));
    }

    @Test
    void aDimensionNamesItsTypeAndVanillaIdsGoUnprefixed() {
        assertEquals("m:deep", DataContainment1201.names("{\"type\":\"m:deep\",\"generator\":{\"type\":\"minecraft:noise\"}}", java.util.Set.of("m:deep")));
        assertNull(DataContainment1201.names("{\"type\":\"m:own\",\"generator\":{\"type\":\"m:deep\"}}", java.util.Set.of("m:deep")));
        assertEquals("minecraft:plains", DataContainment1201.names("{\"biome\":\"plains\"}", java.util.Set.of("minecraft:plains")));
        assertNull(DataContainment1201.names("not json {", java.util.Set.of("m:deep")));
    }

    /** A 1.17 mod's copy of a vanilla biome does not decode: the versions below it are offered, the nearest first, and none above it. */
    @Test
    void theVersionsBelowABrokenOneAreOffered() {
        var file = net.minecraft.resources.ResourceLocation.withDefaultNamespace("worldgen/biome/ocean.json");
        var vanilla = resource("vanilla");
        var lower = resource("mod/lower");
        var ships = resource("mod/ships");
        var user = resource("file/user");
        var rm = (net.minecraft.server.packs.resources.ResourceManager) proxy(net.minecraft.server.packs.resources.ResourceManager.class,
                (p, m, a) -> m.getName().equals("getResourceStack") && file.equals(a[0]) ? List.of(vanilla, lower, ships, user) : List.of());
        var key = net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.BIOME,
                net.minecraft.resources.ResourceLocation.withDefaultNamespace("ocean"));
        assertEquals(List.of(lower, vanilla), DataContainment1201.below(rm, key, ships));
        assertTrue(DataContainment1201.below(rm, key, vanilla).isEmpty());
    }

    private static net.minecraft.server.packs.resources.Resource resource(String pack) {
        var source = (net.minecraft.server.packs.PackResources) proxy(net.minecraft.server.packs.PackResources.class,
                (p, m, a) -> m.getName().equals("packId") ? pack : null);
        return new net.minecraft.server.packs.resources.Resource(source, () -> java.io.InputStream.nullInputStream());
    }

    private static Object proxy(Class<?> type, java.lang.reflect.InvocationHandler handler) {
        return java.lang.reflect.Proxy.newProxyInstance(DataContainment1201Test.class.getClassLoader(), new Class<?>[] {type}, handler);
    }

    @Test
    void theGeneratedDataPackIsLegacyContent() {
        assertTrue(DataContainment1201.legacyPack("legacyconnector_legacy_data"));
        assertTrue(!DataContainment1201.legacyPack("vanilla"));
        assertTrue(!DataContainment1201.legacyPack(null));
    }

    /** A mod's own data pack (#774: builtin/..._overrides) counts as legacy whatever namespace its files have; the player's and other mods' packs do not. */
    @Test
    void aPackAModAddsItselfIsContained() {
        assertFalse(DataContainment1201.legacyPack("builtin/test_overrides"));
        var pack = org.kylebeep.legacyconnector.v1_19_2.migrate.Packs1192.newPack("builtin/test_overrides", true, () -> null,
                net.minecraft.network.chat.Component.literal("t"), net.minecraft.network.chat.Component.literal("d"),
                net.minecraft.server.packs.repository.PackCompatibility.COMPATIBLE, net.minecraft.server.packs.repository.Pack.Position.TOP, false,
                net.minecraft.server.packs.repository.PackSource.BUILT_IN);
        assertEquals("builtin/test_overrides", pack.getId());
        assertTrue(DataContainment1201.legacyPack("builtin/test_overrides"));
        assertFalse(DataContainment1201.legacyPack("builtin/of_another"));
        for (String notOwn : List.of("vanilla", "mod/native", "file/players.zip")) {
            assertEquals(notOwn, DataContainment1201.ownPack(notOwn));
            assertFalse(DataContainment1201.legacyPack(notOwn), notOwn);
        }
    }
}
