package org.kylebeep.legacyconnector.v1_19_2.migrate;

import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.mojang.serialization.Lifecycle;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.server.FakeRunningServer1122;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.RegistryLayer;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime;

/** 1.16.5's {@code WorldGenRegistries.CONFIGURED_FEATURE} in a running world: the object a mod registered, not the one the world read from data. */
class RegisteredFeature1165Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static ConfiguredFeature<?, ?> made() {
        return new ConfiguredFeature<>(Feature.NO_OP, NoneFeatureConfiguration.INSTANCE);
    }

    private static ResourceKey<ConfiguredFeature<?, ?>> key(String id) {
        return ResourceKey.create(Registries.CONFIGURED_FEATURE, ResourceLocation.parse(id));
    }

    @Test
    void anOldModGetsTheFeatureItRegistered() throws Exception {
        Registry<ConfiguredFeature<?, ?>> builtin = BuiltinRegistries1192.standIn(Registries.CONFIGURED_FEATURE);
        var old = key("builtinold:tree");
        var later = key("builtinlater:tree");
        var own = made();
        BuiltinRegistries1192.register(builtin, old, own);
        BuiltinRegistries1192.register(builtin, later, made());
        MappedRegistry<ConfiguredFeature<?, ?>> world = new MappedRegistry<>(Registries.CONFIGURED_FEATURE, Lifecycle.stable());
        var decoded = Registry.register(world, old, made());
        var decodedLater = Registry.register(world, later, made());
        var onlyData = Registry.register(world, key("builtinold:data"), made());
        var field = Forge1201Runtime.class.getDeclaredField("sources");
        field.setAccessible(true);
        Object before = field.get(null);
        field.set(null, java.util.Map.of("builtinold", "1.16.5", "builtinlater", "1.19.2"));
        try (var running = new FakeRunningServer1122()) {
            // without the game's own registries: taking them along freezes them, and another test may have left a block there unregistered
            running.set("registries", new net.minecraft.core.LayeredRegistryAccess<>(List.of(RegistryLayer.values())).replaceFrom(RegistryLayer.WORLDGEN,
                    new RegistryAccess.ImmutableRegistryAccess(List.of(world)).freeze()));
            assertNotSame(own, decoded);
            assertSame(own, builtin.get(old));
            assertSame(own, builtin.get(old.location()));
            assertSame(own, builtin.getOptional(old).orElseThrow());
            assertSame(own, builtin.getOrThrow(old));
            assertSame(onlyData, builtin.get(key("builtinold:data")), "a feature of the data alone");
            assertSame(decodedLater, builtin.get(later), "1.19.2's may name what only the world has");
            assertNull(builtin.get(key("builtinold:none")));
        } finally {
            field.set(null, before);
        }
    }
}
