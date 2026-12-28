package org.kylebeep.legacyconnector.v1_19_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * A 1.19.2 mod's deferred register on a built-in world generation registry, read back by key through {@code BuiltinRegistries} before anything asked
 * its holder (a mod reads its own placed feature while it builds a biome at the biome event): Forge filled the register at its registry's event, so the
 * entry is there.
 */
class DataRegisters1192Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.DEDICATED_SERVER);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void aPendingDeferredEntryIsMadeWhenTheStandInIsAskedForItsKey() {
        DeferredRegister<PlacedFeature> register = DeferredRegister.create(Registries.PLACED_FEATURE, "dr1192test");
        int[] calls = {0};
        PlacedFeature feature = new PlacedFeature(Holder.direct(new ConfiguredFeature<>(Feature.NO_OP, NoneFeatureConfiguration.INSTANCE)), List.of());
        DataRegisters1192.register(register, "placed_disk", () -> {
            calls[0]++;
            return feature;
        });
        assertEquals(0, calls[0], "the entry waits for its first read");
        Registry<PlacedFeature> standIn = (Registry<PlacedFeature>) BuiltinRegistries1192.registry("PLACED_FEATURE");
        ResourceKey<PlacedFeature> key = ResourceKey.create(Registries.PLACED_FEATURE, Identifier.fromNamespaceAndPath("dr1192test", "placed_disk"));
        Holder.Reference<PlacedFeature> holder = standIn.getHolderOrThrow(key);
        assertSame(feature, holder.value());
        assertTrue(standIn.containsKey(Identifier.fromNamespaceAndPath("dr1192test", "placed_disk")));
        assertEquals(1, calls[0]);
        DataRegisters1192.flush();
        assertEquals(1, calls[0], "made once");
    }

    /** A mod walks {@code getEntries()} of such a register (to pick a random biome): the entries are there. */
    @Test
    void getEntriesHoldsTheEntriesTheRegisterNeverGot() {
        DeferredRegister<PlacedFeature> register = DeferredRegister.create(Registries.PLACED_FEATURE, "dr1192test");
        PlacedFeature feature = new PlacedFeature(Holder.direct(new ConfiguredFeature<>(Feature.NO_OP, NoneFeatureConfiguration.INSTANCE)), List.of());
        var holder = DataRegisters1192.register(register, "walked", () -> feature);
        assertEquals(List.of(holder), List.copyOf(DataRegisters1192.entries(register)));
        DataRegisters1192.flush();
        assertEquals(List.of(holder), List.copyOf(DataRegisters1192.entries(register)), "still there once made");
    }

    /** A supplier that reads its own entry by key through the stand-in (directly or through another lookup) does not recurse. */
    @Test
    @SuppressWarnings({"unchecked"})
    void aSupplierReadingItsOwnKeyDoesNotRecurse() {
        DeferredRegister<PlacedFeature> register = DeferredRegister.create(Registries.PLACED_FEATURE, "dr1192test");
        Registry<PlacedFeature> standIn = (Registry<PlacedFeature>) BuiltinRegistries1192.registry("PLACED_FEATURE");
        ResourceKey<PlacedFeature> key = ResourceKey.create(Registries.PLACED_FEATURE, Identifier.fromNamespaceAndPath("dr1192test", "self"));
        PlacedFeature feature = new PlacedFeature(Holder.direct(new ConfiguredFeature<>(Feature.NO_OP, NoneFeatureConfiguration.INSTANCE)), List.of());
        boolean[] sawItself = {true};
        DataRegisters1192.register(register, "self", () -> {
            sawItself[0] = standIn.containsKey(key);
            return feature;
        });
        assertSame(feature, standIn.getHolderOrThrow(key).value());
        assertEquals(false, sawItself[0]);
    }

    /**
     * A mod whose class registers its placed feature (or biome) before the configured feature it reads by key: at common setup the entries are made
     * registry by registry in 1.19.2's event order, as Forge filled each register at its own registry's event, so the configured feature is there.
     */
    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void pendingEntriesAreMadeInTheRegistryEventOrder() {
        DeferredRegister<PlacedFeature> placed = DeferredRegister.create(Registries.PLACED_FEATURE, "dr1192order");
        DeferredRegister<ConfiguredFeature<?, ?>> configured = DeferredRegister.create(Registries.CONFIGURED_FEATURE, "dr1192order");
        Registry<ConfiguredFeature<?, ?>> configuredStandIn = (Registry<ConfiguredFeature<?, ?>>) BuiltinRegistries1192.registry("CONFIGURED_FEATURE");
        ResourceKey<ConfiguredFeature<?, ?>> treeKey = ResourceKey.create(Registries.CONFIGURED_FEATURE,
                Identifier.fromNamespaceAndPath("dr1192order", "tree"));
        ConfiguredFeature<?, ?> tree = new ConfiguredFeature<>(Feature.NO_OP, NoneFeatureConfiguration.INSTANCE);
        Holder[] seen = {null};
        DeferredHolder trees = DataRegisters1192.register(placed, "trees", () -> {
            Holder<ConfiguredFeature<?, ?>> h = configuredStandIn.getHolderOrThrow(treeKey);
            seen[0] = h;
            return new PlacedFeature(h, List.of());
        });
        DataRegisters1192.register(configured, "tree", () -> tree);
        DataRegisters1192.flush();
        assertTrue(seen[0].isBound(), "the configured feature was made before the placed feature that reads it");
        assertSame(tree, seen[0].value());
        assertSame(tree, ((PlacedFeature) trees.value()).feature().value());
    }

    /** A deferred register on Forge's biome modifier registry (data pack registry, no RegisterEvent on NeoForge): the entry is still made. */
    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void aBiomeModifierDeferredEntryIsMade() {
        DeferredRegister<net.neoforged.neoforge.common.world.BiomeModifier> register =
                DeferredRegister.create(net.neoforged.neoforge.registries.NeoForgeRegistries.Keys.BIOME_MODIFIERS, "dr1192mod");
        var none = net.neoforged.neoforge.common.world.NoneBiomeModifier.INSTANCE;
        DeferredHolder holder = DataRegisters1192.register(register, "ores", () -> none);
        DataRegisters1192.flush();
        assertTrue(holder.isBound());
        assertSame(none, holder.value());
    }

    /**
     * {@code BuiltinRegistries.ACCESS.registryOrThrow(CONFIGURED_FEATURE_REGISTRY)} before a world exists (a placed feature's supplier that reads its
     * configured feature through the access): the stand-in, not "Missing registry".
     */
    @Test
    void theBuiltinAccessAnswersTheStandInsThroughItsDefaultMethods() {
        var access = BuiltinRegistries1192.access();
        assertSame(BuiltinRegistries1192.registry("CONFIGURED_FEATURE"), access.registryOrThrow(Registries.CONFIGURED_FEATURE));
        assertTrue(access.lookup(Registries.PLACED_FEATURE).isPresent());
        assertSame(net.minecraft.core.registries.BuiltInRegistries.BLOCK, access.registryOrThrow(Registries.BLOCK));
    }

    /**
     * 1.19.2's {@code getOrCreateHolderOrThrow} (now {@code getHolderOrThrow}) of a key nobody registered in code, before a world exists (vanilla's
     * {@code minecraft:overworld} noise settings, which are data): a reference written by id, not "Missing key".
     */
    @Test
    @SuppressWarnings("unchecked")
    void anUnregisteredKeyReadBeforeAWorldIsAReferenceById() {
        Registry<net.minecraft.world.level.levelgen.NoiseGeneratorSettings> standIn =
                (Registry<net.minecraft.world.level.levelgen.NoiseGeneratorSettings>) BuiltinRegistries1192.registry("NOISE_GENERATOR_SETTINGS");
        Holder.Reference<net.minecraft.world.level.levelgen.NoiseGeneratorSettings> overworld =
                standIn.getHolderOrThrow(net.minecraft.world.level.levelgen.NoiseGeneratorSettings.OVERWORLD);
        assertEquals(net.minecraft.world.level.levelgen.NoiseGeneratorSettings.OVERWORLD, overworld.key());
        var json = net.minecraft.world.level.levelgen.NoiseGeneratorSettings.CODEC.encodeStart(BuiltinRegistries1192.dataOps(com.mojang.serialization.JsonOps.INSTANCE), overworld);
        assertEquals("\"minecraft:overworld\"", json.getOrThrow().toString());
    }
}
