package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_7_10.net.minecraftforge.event.terraingen.DecorateBiomeEvent;
import legacyconnector.v1_7_10.net.minecraftforge.event.terraingen.OreGenEvent;
import legacyconnector.v1_7_10.net.minecraftforge.event.terraingen.PopulateChunkEvent;
import legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.SubscribeEvent;
import net.minecraft.world.level.LevelAccessor;
import org.kylebeep.legacyconnector.core.worldgen.LegacyBiomeFeature;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The population events of the vanilla dimensions are the ones Forge's generators posted, in their order. */
class PopulationEvents1710Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    public static final class Recorder {
        final List<String> seen = new ArrayList<>();

        @SubscribeEvent
        public void populate(PopulateChunkEvent e) {
            seen.add(e instanceof PopulateChunkEvent.Populate p ? "populate " + p.type : "populate " + e.getClass().getSimpleName());
        }

        @SubscribeEvent
        public void decorate(DecorateBiomeEvent e) {
            seen.add(e instanceof DecorateBiomeEvent.Decorate d ? "decorate " + d.type : "decorate " + e.getClass().getSimpleName());
        }

        @SubscribeEvent
        public void ore(OreGenEvent e) {
            if (e instanceof OreGenEvent.GenerateMinable) return; // the kinds: EventOrder1710Test
            seen.add("ore " + e.getClass().getSimpleName());
        }
    }

    private static List<String> seen(java.util.function.Consumer<World> population) {
        World world = new World((LevelAccessor) Proxy.newProxyInstance(LevelAccessor.class.getClassLoader(), new Class<?>[] {LevelAccessor.class},
                (proxy, method, args) -> method.getReturnType() == boolean.class ? (Object) false : method.getReturnType() == int.class ? (Object) 0
                        : method.getReturnType() == long.class ? (Object) 0L : null)) {};
        var recorder = new Recorder();
        MinecraftForge.EVENT_BUS.register(recorder);
        MinecraftForge.TERRAIN_GEN_BUS.register(recorder);
        MinecraftForge.ORE_GEN_BUS.register(recorder);
        try {
            population.accept(world);
        } finally {
            MinecraftForge.EVENT_BUS.unregister(recorder);
            MinecraftForge.TERRAIN_GEN_BUS.unregister(recorder);
            MinecraftForge.ORE_GEN_BUS.unregister(recorder);
        }
        return recorder.seen;
    }

    @Test
    void theNetherIsForges() {
        assertEquals(List.of("populate Pre", "populate NETHER_LAVA", "populate FIRE", "populate GLOWSTONE", "decorate Pre", "decorate SHROOM", "decorate Post", "populate Post"),
                seen(world -> TerrainEvents1710.nether(null, world, new Random(1), 2, 3, true, new org.kylebeep.legacyconnector.core.worldgen.EventOrder())));
    }

    /** Lakes are asked for by chance, so they are left out of the comparison. */
    private static List<String> withoutLakes(List<String> seen) {
        return seen.stream().filter(s -> !s.equals("populate LAKE") && !s.equals("populate LAVA")).toList();
    }

    @Test
    void theOverworldPostsEveryKindInForgesOrder() {
        var plains = withoutLakes(seen(world -> TerrainEvents1710.overworld(null, world, new Random(1), 2, 3, true, false, new org.kylebeep.legacyconnector.core.worldgen.EventOrder())));
        assertEquals(List.of("populate Pre", "populate DUNGEON", "decorate Pre", "ore Pre", "ore Post", "decorate SAND", "decorate CLAY", "decorate SAND_PASS2", "decorate TREE", "decorate BIG_SHROOM", "decorate FLOWERS", "decorate GRASS", "decorate DEAD_BUSH", "decorate LILYPAD", "decorate SHROOM", "decorate REED", "decorate PUMPKIN", "decorate CACTUS", "decorate LAKE", "decorate Post",
                "populate ANIMALS", "populate ICE", "populate Post"), plains);
    }

    @Test
    void aDesertIsNeverAskedForAWaterLake() {
        for (int i = 0; i < 20; i++) {
            int seed = i;
            var desert = seen(world -> TerrainEvents1710.overworld(null, world, new Random(seed), 2, 3, true, true, new org.kylebeep.legacyconnector.core.worldgen.EventOrder()));
            assertEquals(false, desert.contains("populate LAKE"));
            assertEquals(false, desert.contains("decorate DESERT_WELL"));
        }
    }

    /** A legacy biome's own decorator posts these. */
    @Test
    void aLegacyBiomesChunkGetsNoDecorationEventsHere() {
        assertEquals(List.of("populate Pre", "populate DUNGEON", "populate ANIMALS", "populate ICE", "populate Post"),
                withoutLakes(seen(world -> TerrainEvents1710.overworld(null, world, new Random(1), 2, 3, false, false, new org.kylebeep.legacyconnector.core.worldgen.EventOrder()))));
    }

    @Test
    void theEndGetsNoDecorateEvent() {
        assertEquals(List.of("populate Pre", "ore Pre", "ore Post", "populate Post"), seen(world -> TerrainEvents1710.end(null, world, new Random(1), 2, 3, true, new org.kylebeep.legacyconnector.core.worldgen.EventOrder())));
    }

    /** Denies every kind, so that nothing asks the world for its ground. */
    public static final class Denier {
        @SubscribeEvent
        public void decorate(DecorateBiomeEvent.Decorate e) {
            e.setResult(legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.Event.Result.DENY);
        }
    }

    /** Forge asked for trees and grass in every chunk, also of a biome that has none. */
    @Test
    void aBiomeWithoutTreesAndGrassIsAskedForThem() {
        var biome = new legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase(238, false) {};
        biome.theBiomeDecorator.treesPerChunk = biome.theBiomeDecorator.grassPerChunk = 0;
        var denier = new Denier();
        MinecraftForge.TERRAIN_GEN_BUS.register(denier);
        try {
            for (int i = 0; i < 5; i++) {
                int seed = i;
                var seen = seen(world -> LegacyBiomeFeature.decorating(() -> {
                    biome.theBiomeDecorator.decorateChunk(world, new Random(seed), biome, 32, 48);
                    return true;
                }));
                assertEquals(List.of("decorate TREE", "decorate BIG_SHROOM", "decorate FLOWERS", "decorate GRASS", "decorate DEAD_BUSH"),
                        seen.stream().filter(s -> s.startsWith("decorate ")).skip(4).limit(5).toList());
            }
        } finally {
            MinecraftForge.TERRAIN_GEN_BUS.unregister(denier);
        }
    }

    /** Lets the trees through and nothing else. */
    public static final class OnlyTrees {
        @SubscribeEvent
        public void decorate(DecorateBiomeEvent.Decorate e) {
            if (e.type != DecorateBiomeEvent.Decorate.EventType.TREE) e.setResult(legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.Event.Result.DENY);
        }

        @SubscribeEvent
        public void ore(legacyconnector.v1_7_10.net.minecraftforge.event.terraingen.OreGenEvent.GenerateMinable e) {
            e.setResult(legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.Event.Result.DENY);
        }
    }

    /** The modern biome's trees stand for the decoration of a chunk being made; a mod that has a biome decorate gets the biome's own. */
    @Test
    void aBiomeAModHasDecoratedGrowsItsTrees() {
        int[] asked = {0};
        var biome = new legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase(238, false) {
            @Override
            public legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenAbstractTree func_150567_a(Random random) {
                asked[0]++;
                return null;
            }
        };
        biome.theBiomeDecorator.treesPerChunk = 3;
        var only = new OnlyTrees();
        MinecraftForge.TERRAIN_GEN_BUS.register(only);
        MinecraftForge.ORE_GEN_BUS.register(only);
        try {
            seen(world -> LegacyBiomeFeature.decorating(() -> {
                biome.decorate(world, new Random(1), 32, 48);
                return true;
            }));
            assertEquals(0, asked[0], "a chunk being made has the modern trees");
            seen(world -> biome.decorate(world, new Random(1), 32, 48));
            assertEquals(true, asked[0] >= 3, "asked " + asked[0]);
        } finally {
            MinecraftForge.TERRAIN_GEN_BUS.unregister(only);
            MinecraftForge.ORE_GEN_BUS.unregister(only);
        }
    }

    /** A kind that went out with its modern feature is not posted a second time, and only that one is left out. */
    @Test
    void aKindAskedByItsFeatureIsNotPostedAgain() {
        var seen = seen(world -> TerrainEvents1710.overworld(null, world, new Random(1), 2, 3, true, false, org.kylebeep.legacyconnector.core.worldgen.EventOrder.without(event -> event == legacyconnector.v1_7_10.net.minecraftforge.event.terraingen.PopulateChunkEvent.Populate.EventType.DUNGEON)));
        assertEquals(false, seen.contains("populate DUNGEON"));
        assertEquals(1, seen.stream().filter("populate ICE"::equals).count());
    }

    /** Refuses the animals of the chunks at x = 2, and the ice everywhere. */
    public static final class NoAnimals {
        @SubscribeEvent
        public void populate(PopulateChunkEvent.Populate e) {
            if (e.type == PopulateChunkEvent.Populate.EventType.ICE || e.type == PopulateChunkEvent.Populate.EventType.ANIMALS && e.chunkX == 2)
                e.setResult(legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.Event.Result.DENY);
        }
    }

    /** Forge put a new chunk's animals there itself, unless a mod refused; the game does it in a later step, which finds the refusal once. */
    @Test
    void refusedAnimalsStayAwayFromThatChunkOnly() throws Exception {
        var region = org.kylebeep.legacyconnector.GenRegionForTests.empty();
        World world = new World(region) {};
        var mod = new NoAnimals();
        MinecraftForge.TERRAIN_GEN_BUS.register(mod);
        try (var kept = org.kylebeep.legacyconnector.core.worldgen.RefusedAnimalsTest.keep()) {
            for (int at : new int[] {2, 5}) TerrainEvents1710.overworld(null, world, new Random(1), at, 3, true, false, new org.kylebeep.legacyconnector.core.worldgen.EventOrder());
            assertEquals(true, org.kylebeep.legacyconnector.core.worldgen.RefusedAnimals.take(region.getChunk(2, 3)));
            assertEquals(false, org.kylebeep.legacyconnector.core.worldgen.RefusedAnimals.take(region.getChunk(2, 3)), "used up");
            assertEquals(false, org.kylebeep.legacyconnector.core.worldgen.RefusedAnimals.take(region.getChunk(5, 3)));
            assertEquals(false, org.kylebeep.legacyconnector.core.worldgen.RefusedAnimals.take(region.getChunk(3, 3)));
        } finally {
            MinecraftForge.TERRAIN_GEN_BUS.unregister(mod);
        }
    }
}
