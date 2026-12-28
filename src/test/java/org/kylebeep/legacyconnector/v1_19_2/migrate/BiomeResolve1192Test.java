package org.kylebeep.legacyconnector.v1_19_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** A biome object a mod built in code is not the registry's (that one was read from the data the layer wrote): it resolves by its registered id. */
class BiomeResolve1192Test {
    @BeforeAll
    static void bootstrap() {
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static Biome plains() {
        return VanillaRegistries.createLookup().lookupOrThrow(Registries.BIOME).getOrThrow(Biomes.PLAINS).value();
    }

    /** BYG's biome sources hand an empty list to 1.16's constructor and fill the possibleBiomes field afterwards: the source answers what was added. */
    @Test
    void aSourceFillsTheListItMadeItselfWith() {
        Object source = new Object();
        List<?> kept = BiomeSources1192.biomes(new java.util.ArrayList<>());
        BiomeSources1192.made(source, kept);
        assertEquals(0, kept.size());
        Biome first = plains(), second = plains();
        List<Biome> field = BiomeSources1192.ownList(source);
        assertTrue(field.addAll(List.of(first, second)));
        assertEquals(List.of(first, second), BiomeSources1192.ownList(source));
        assertEquals(2, kept.size());
        assertTrue(((net.minecraft.core.Holder<?>) kept.get(1)).value() == second);
        assertTrue(field.remove(0) == first);
        assertEquals(1, BiomeSources1192.stream(kept).count());
        var holders = List.of(net.minecraft.core.Holder.direct(first));
        BiomeSources1192.made(holders, BiomeSources1192.biomes(holders));
        assertTrue(BiomeSources1192.ownList(holders) == null, "a 1.18 source's holders are not this list");
    }

    @Test
    void aCodeBiomeResolvesToTheEntryOfItsId() {
        ResourceKey<Biome> id = ResourceKey.create(Registries.BIOME, Identifier.fromNamespaceAndPath("resolvetest", "code_biome"));
        MappedRegistry<Biome> registry = new MappedRegistry<>(Registries.BIOME, com.mojang.serialization.Lifecycle.stable());
        Biome fromData = plains();
        net.minecraft.core.Registry.register(registry, id, fromData);
        Biome inCode = plains();
        WorldgenData1192.other(Registries.BIOME, id.identifier(), inCode);
        var holder = BiomeSources1192.resolve(registry, inCode);
        assertEquals(id, holder.unwrapKey().orElseThrow());
        assertTrue(holder.value() == fromData, "the registry's own object");
        assertTrue(BiomeSources1192.resolve(registry, plains()).unwrapKey().isEmpty(), "no registration names it: direct");
        // a search with the mod's own object (b == myBiome) matches the world's holder of that id
        assertTrue(BiomeSources1192.is(holder, inCode));
        assertTrue(BiomeSources1192.is(holder, fromData));
        assertTrue(!BiomeSources1192.is(holder, plains()), "another object of no registration");
        assertTrue(BiomeSources1192.legacyValue(holder) == inCode);
    }
}
