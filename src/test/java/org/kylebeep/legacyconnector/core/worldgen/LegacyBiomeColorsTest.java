package org.kylebeep.legacyconnector.core.worldgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.resources.Identifier;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.WorldStateReset;
import org.kylebeep.legacyconnector.core.worldgen.LegacyBiomeColors.Kind;

class LegacyBiomeColorsTest {
    private static final Identifier PLAINS = Identifier.withDefaultNamespace("plains"), DESERT = Identifier.withDefaultNamespace("desert");

    @AfterEach
    void clear() {
        LegacyBiomeColors.clear();
    }

    @Test
    void worldExitDropsTheBiomeIndexButKeepsListeners() {
        GameForTests.boot();
        var biome = net.minecraft.data.registries.VanillaRegistries.createLookup()
                .lookupOrThrow(Registries.BIOME).getOrThrow(Biomes.PLAINS).value();
        var first = new MappedRegistry<Biome>(Registries.BIOME, com.mojang.serialization.Lifecycle.stable());
        first.register(ResourceKey.create(Registries.BIOME, PLAINS), biome, RegistrationInfo.BUILT_IN);
        var next = new MappedRegistry<Biome>(Registries.BIOME, com.mojang.serialization.Lifecycle.stable());
        next.register(ResourceKey.create(Registries.BIOME, DESERT), biome, RegistrationInfo.BUILT_IN);
        LegacyBiomeColors.add(Kind.GRASS, (kind, id, color) -> color);
        try {
            assertEquals(PLAINS, LegacyBiomeColors.Ids.read(biome, first, null));
            WorldStateReset.serverStopped();
            assertNull(LegacyBiomeColors.Ids.cached(biome));
            assertEquals(DESERT, LegacyBiomeColors.Ids.read(biome, null, next));
            WorldStateReset.clientLoggedOut();
            assertNull(LegacyBiomeColors.Ids.cached(biome));
            assertTrue(LegacyBiomeColors.listened(Kind.GRASS));
        } finally {
            WorldStateReset.clientLoggedOut();
        }
    }

    @Test
    void withoutAListenerNothingIsAsked() {
        for (Kind kind : Kind.values()) assertFalse(LegacyBiomeColors.listened(kind));
        assertEquals(0x123456, LegacyBiomeColors.color(Kind.GRASS, PLAINS, 0x123456));
    }

    @Test
    void onlyTheListenedKindAndTheChangedBiomeDiffer() {
        LegacyBiomeColors.Lane lane = (kind, biome, color) -> biome.equals(PLAINS) ? color ^ 0xFF : color;
        LegacyBiomeColors.add(Kind.GRASS, lane);
        LegacyBiomeColors.add(Kind.GRASS, lane);
        assertTrue(LegacyBiomeColors.listened(Kind.GRASS));
        assertFalse(LegacyBiomeColors.listened(Kind.WATER));
        assertEquals(0x1234A9, LegacyBiomeColors.color(Kind.GRASS, PLAINS, 0x123456));
        assertEquals(0x123456, LegacyBiomeColors.color(Kind.GRASS, DESERT, 0x123456));
    }

    @Test
    void theAnswerMayDifferPerCallAndLanesChain() {
        int[] season = {0};
        LegacyBiomeColors.add(Kind.FOLIAGE, (kind, biome, color) -> color + season[0]);
        LegacyBiomeColors.add(Kind.FOLIAGE, (kind, biome, color) -> color * 2);
        assertEquals(20, LegacyBiomeColors.color(Kind.FOLIAGE, PLAINS, 10));
        season[0] = 5;
        assertEquals(30, LegacyBiomeColors.color(Kind.FOLIAGE, PLAINS, 10));
    }

    @Test
    void aFailingLaneKeepsTheColour() {
        LegacyBiomeColors.add(Kind.WATER, (kind, biome, color) -> { throw new IllegalStateException(); });
        assertEquals(7, LegacyBiomeColors.color(Kind.WATER, PLAINS, 7));
    }

    @Test
    void aProbeNotesTheEventWithoutPostingIt() {
        assertFalse(LegacyBiomeColors.probing());
        assertTrue(LegacyBiomeColors.probe(() -> LegacyBiomeColors.probing() ? 1 : 2).posts());
        assertFalse(LegacyBiomeColors.probe(() -> 3).posts());
        assertFalse(LegacyBiomeColors.probing());
    }
}
