package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.stream.Stream;
import net.minecraft.SharedConstants;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** A legacy mod's structure piece type registered through vanilla's helper after the registries closed. */
class LateRegistration1201Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.DEDICATED_SERVER);
        if (net.neoforged.fml.loading.LoadingModList.get() == null) {
            net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        }
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static ResourceKey<StructurePieceType> key(String name) {
        return ResourceKey.create(Registries.STRUCTURE_PIECE, Identifier.withDefaultNamespace(name));
    }

    private static MappedRegistry<StructurePieceType> closed() {
        var registry = new MappedRegistry<>(Registries.STRUCTURE_PIECE, com.mojang.serialization.Lifecycle.stable());
        registry.register(key("first"), StructurePieceType.IGLOO, RegistrationInfo.BUILT_IN);
        registry.freeze();
        return registry;
    }

    @Test
    void aClosedRegistryOpensForTheOneEntry() {
        var registry = closed();
        var late = LateRegistration1201.open(registry, key("late"),
                () -> registry.register(key("late"), StructurePieceType.JIGSAW, RegistrationInfo.BUILT_IN));
        assertSame(StructurePieceType.JIGSAW, late.value());
        assertSame(StructurePieceType.JIGSAW, registry.getValue(key("late")));
        assertTrue(registry.frozen);
        assertThrows(IllegalStateException.class, () -> registry.register(key("other"), StructurePieceType.SWAMPLAND_HUT, RegistrationInfo.BUILT_IN));
    }

    @Test
    void aSecondRegistrationKeepsTheFirstEntry() {
        var registry = closed();
        var held = LateRegistration1201.open(registry, key("first"), () -> {
            throw new AssertionError("registered twice");
        });
        assertSame(StructurePieceType.IGLOO, held.value());
        assertEquals(1, registry.size());
    }

    @Test
    void aFailingRegistrationClosesTheRegistry() {
        var registry = closed();
        assertThrows(IllegalArgumentException.class, () -> LateRegistration1201.open(registry, key("late"), () -> {
            throw new IllegalArgumentException();
        }));
        assertTrue(registry.frozen);
    }

    @Test
    void onlyTheModThatCalledVanillasHelperCounts() {
        assertTrue(LateRegistration1201.registeredBy(Stream.of(LateRegistration1201.class, MappedRegistry.class, StructurePieceType.class, getClass(), List.class,
                org.junit.jupiter.api.Test.class), c -> true));
        // a native mod registering from inside something a legacy mod called
        assertFalse(LateRegistration1201.registeredBy(Stream.of(MappedRegistry.class, BuiltInRegistries.class, com.google.gson.Gson.class, Test.class), c -> c == Test.class));
        assertFalse(LateRegistration1201.registeredBy(Stream.of(MappedRegistry.class, StructurePieceType.class), c -> true));
    }

    @Test
    void aNativeCallerIsLeftToVanilla() {
        var registry = closed();
        assertThrows(IllegalStateException.class, () -> LateRegistration1201.register(registry, key("late"),
                () -> registry.register(key("late"), StructurePieceType.JIGSAW, RegistrationInfo.BUILT_IN)));
    }
}
