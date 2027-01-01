package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_12_2.net.minecraftforge.event.terraingen.DecorateBiomeEvent;
import legacyconnector.v1_12_2.net.minecraftforge.event.terraingen.OreGenEvent;
import legacyconnector.v1_12_2.net.minecraftforge.event.terraingen.PopulateChunkEvent;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraft.world.level.LevelAccessor;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The population events of the vanilla dimensions are the ones Forge's generators posted, in their order. */
class PopulationEvents1122Test {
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
            seen.add(e instanceof PopulateChunkEvent.Populate p ? "populate " + p.getType() : "populate " + e.getClass().getSimpleName());
        }

        @SubscribeEvent
        public void decorate(DecorateBiomeEvent e) {
            seen.add(e instanceof DecorateBiomeEvent.Decorate d ? "decorate " + d.getType() : "decorate " + e.getClass().getSimpleName());
        }

        @SubscribeEvent
        public void ore(OreGenEvent e) {
            if (e instanceof OreGenEvent.GenerateMinable) return; // the kinds: EventOrder1122Test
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
        assertEquals(List.of("populate Pre", "populate NETHER_LAVA", "populate FIRE", "populate GLOWSTONE", "populate Post", "decorate Pre", "decorate SHROOM", "populate NETHER_MAGMA", "populate NETHER_LAVA2", "decorate Post"),
                seen(world -> TerrainEvents1122.nether(world, new Random(1), 2, 3, null, new org.kylebeep.legacyconnector.core.worldgen.EventOrder())));
    }

    /** Lakes are asked for by chance, so they are left out of the comparison. */
    private static List<String> withoutLakes(List<String> seen) {
        return seen.stream().filter(s -> !s.equals("populate LAKE") && !s.equals("populate LAVA")).toList();
    }

    @Test
    void theOverworldPostsEveryKindInForgesOrder() {
        var plains = withoutLakes(seen(world -> TerrainEvents1122.overworld(world, new Random(1), 2, 3, null, legacyconnector.v1_12_2.net.minecraft.init.Biomes.PLAINS, true, new org.kylebeep.legacyconnector.core.worldgen.EventOrder())));
        assertEquals(List.of("populate Pre", "populate DUNGEON", "decorate GRASS", "decorate Pre", "ore Pre", "ore Post", "decorate SAND", "decorate CLAY", "decorate SAND_PASS2", "decorate TREE", "decorate BIG_SHROOM", "decorate FLOWERS", "decorate GRASS", "decorate DEAD_BUSH", "decorate LILYPAD", "decorate SHROOM", "decorate REED", "decorate PUMPKIN", "decorate CACTUS", "decorate LAKE_WATER", "decorate LAKE_LAVA", "decorate Post",
                "populate ANIMALS", "populate ICE", "populate Post"), plains);
    }

    /** Forge's {@code BiomeForest.addMushrooms}: one question for each of sixteen squares, before the decorator's own. */
    @Test
    void aRoofedForestAsksForATreeInEachOfItsSixteenSquares() {
        int mushrooms = 0;
        for (var biome : List.of(legacyconnector.v1_12_2.net.minecraft.init.Biomes.ROOFED_FOREST, legacyconnector.v1_12_2.net.minecraft.init.Biomes.MUTATED_ROOFED_FOREST)) {
            for (int i = 0; i < 20; i++) {
                int seed = i;
                var seen = seen(world -> TerrainEvents1122.overworld(world, new Random(seed), 2, 3, null, biome, true, new org.kylebeep.legacyconnector.core.worldgen.EventOrder()));
                var roof = seen.subList(0, seen.indexOf("decorate Pre") - 1).stream().filter(s -> s.startsWith("decorate")).toList();
                assertEquals(16, roof.size());
                assertEquals(16, roof.stream().filter(s -> s.equals("decorate TREE") || s.equals("decorate BIG_SHROOM")).count());
                mushrooms += (int) roof.stream().filter("decorate BIG_SHROOM"::equals).count();
            }
        }
        assertEquals(true, mushrooms > 10 && mushrooms < 60, "one in twenty of 640: " + mushrooms);
    }

    /** The Forge classes of these biomes asked for their tall plants (a jungle for its melon and vines) with an event of its own. */
    @Test
    void theKindsABiomesClassAskedForItselfGoOutTwice() {
        var expected = new java.util.LinkedHashMap<legacyconnector.v1_12_2.net.minecraft.world.biome.Biome, List<String>>();
        expected.put(legacyconnector.v1_12_2.net.minecraft.init.Biomes.DESERT, List.of());
        expected.put(legacyconnector.v1_12_2.net.minecraft.init.Biomes.EXTREME_HILLS, List.of());
        expected.put(legacyconnector.v1_12_2.net.minecraft.init.Biomes.FOREST, List.of("decorate FLOWERS"));
        expected.put(legacyconnector.v1_12_2.net.minecraft.init.Biomes.TAIGA, List.of("decorate FLOWERS"));
        expected.put(legacyconnector.v1_12_2.net.minecraft.init.Biomes.SAVANNA, List.of("decorate GRASS"));
        expected.put(legacyconnector.v1_12_2.net.minecraft.init.Biomes.MUTATED_PLAINS, List.of("decorate GRASS", "decorate FLOWERS"));
        expected.put(legacyconnector.v1_12_2.net.minecraft.init.Biomes.JUNGLE, List.of("decorate GRASS", "decorate PUMPKIN"));
        expected.forEach((biome, twice) -> {
            var seen = seen(world -> TerrainEvents1122.overworld(world, new Random(1), 2, 3, null, biome, true, new org.kylebeep.legacyconnector.core.worldgen.EventOrder()));
            for (String kind : List.of("decorate FLOWERS", "decorate GRASS", "decorate PUMPKIN")) assertEquals(twice.contains(kind) ? 2 : 1, seen.stream().filter(kind::equals).count(), biome + " " + kind);
        });
    }

    @Test
    void aDesertIsNeverAskedForAWaterLake() {
        for (int i = 0; i < 20; i++) {
            int seed = i;
            var desert = seen(world -> TerrainEvents1122.overworld(world, new Random(seed), 2, 3, null, legacyconnector.v1_12_2.net.minecraft.init.Biomes.DESERT, true, new org.kylebeep.legacyconnector.core.worldgen.EventOrder()));
            assertEquals(false, desert.contains("populate LAKE"));
            assertEquals(true, desert.contains("decorate DESERT_WELL"));
        }
    }

    /** A legacy biome's own decorator posts these. */
    @Test
    void aLegacyBiomesChunkGetsNoDecorationEventsHere() {
        assertEquals(List.of("populate Pre", "populate DUNGEON", "populate ANIMALS", "populate ICE", "populate Post"),
                withoutLakes(seen(world -> TerrainEvents1122.overworld(world, new Random(1), 2, 3, null, legacyconnector.v1_12_2.net.minecraft.init.Biomes.PLAINS, false, new org.kylebeep.legacyconnector.core.worldgen.EventOrder()))));
    }

    /** {@code BiomeHills.decorate}: its emeralds and silverfish stood between an ore Pre and Post of their own, after its decorator. */
    @Test
    void hillsAskForOresASecondTime() {
        for (var biome : List.of(legacyconnector.v1_12_2.net.minecraft.init.Biomes.EXTREME_HILLS, legacyconnector.v1_12_2.net.minecraft.init.Biomes.MUTATED_EXTREME_HILLS)) {
            var seen = seen(world -> TerrainEvents1122.overworld(world, new Random(1), 2, 3, null, biome, true, new org.kylebeep.legacyconnector.core.worldgen.EventOrder()));
            assertEquals(List.of("ore Pre", "ore Post", "decorate Post", "ore Pre", "ore Post"),
                    seen.stream().filter(s -> s.startsWith("ore ") || s.equals("decorate Post")).toList());
        }
    }

    @Test
    void theEndGetsNoDecorateEvent() {
        assertEquals(List.of("populate Pre", "ore Pre", "ore Post", "populate Post"), seen(world -> TerrainEvents1122.end(world, new Random(1), 2, 3, null, true, new org.kylebeep.legacyconnector.core.worldgen.EventOrder())));
        assertEquals(List.of("populate Pre", "populate Post"), seen(world -> TerrainEvents1122.end(world, new Random(1), 2, 3, null, false, new org.kylebeep.legacyconnector.core.worldgen.EventOrder())), "a mod's biome posts them itself");
    }

    /** Denies every kind, so that nothing asks the world for its ground. */
    public static final class Denier {
        @SubscribeEvent
        public void decorate(DecorateBiomeEvent.Decorate e) {
            e.setResult(legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Event.Result.DENY);
        }
    }

    /** Forge asks for each kind in every chunk, also for those the biome has none of, and for the pumpkins before their one chance in 32. */
    @Test
    void aBiomesDecoratorAsksForEveryKindInEveryChunk() {
        var decorator = new testmod1122.OreDecorator1122();
        decorator.treesPerChunk = decorator.grassPerChunk = decorator.sandPatchesPerChunk = decorator.clayPerChunk = decorator.gravelPatchesPerChunk = 0;
        var denier = new Denier();
        MinecraftForge.TERRAIN_GEN_BUS.register(denier);
        try {
            for (int i = 0; i < 5; i++) {
                int seed = i;
                assertEquals(List.of("decorate Pre", "ore Pre", "ore Post", "decorate SAND", "decorate CLAY", "decorate SAND_PASS2", "decorate TREE", "decorate BIG_SHROOM",
                        "decorate FLOWERS", "decorate GRASS", "decorate DEAD_BUSH", "decorate LILYPAD", "decorate SHROOM", "decorate REED", "decorate PUMPKIN",
                        "decorate CACTUS", "decorate LAKE_WATER", "decorate LAKE_LAVA", "decorate Post"), seen(world -> decorator.all(world, new Random(seed))).stream()
                                .filter(s -> !s.equals("ore GenerateMinable")).toList());
            }
        } finally {
            MinecraftForge.TERRAIN_GEN_BUS.unregister(denier);
        }
    }

    /** A kind that went out with its modern feature is not posted a second time, and only that one is left out. */
    @Test
    void aKindAskedByItsFeatureIsNotPostedAgain() {
        var seen = seen(world -> TerrainEvents1122.overworld(world, new Random(1), 2, 3, null, legacyconnector.v1_12_2.net.minecraft.init.Biomes.PLAINS, true, org.kylebeep.legacyconnector.core.worldgen.EventOrder.without(event -> event == legacyconnector.v1_12_2.net.minecraftforge.event.terraingen.PopulateChunkEvent.Populate.EventType.DUNGEON)));
        assertEquals(false, seen.contains("populate DUNGEON"));
        assertEquals(1, seen.stream().filter("populate ICE"::equals).count());
    }

    /** Refuses the animals of the chunks at x = 2, and the ice everywhere. */
    public static final class NoAnimals {
        @SubscribeEvent
        public void populate(PopulateChunkEvent.Populate e) {
            if (e.getType() == PopulateChunkEvent.Populate.EventType.ICE || e.getType() == PopulateChunkEvent.Populate.EventType.ANIMALS && e.getChunkX() == 2)
                e.setResult(legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Event.Result.DENY);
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
            for (int at : new int[] {2, 5}) TerrainEvents1122.overworld(world, new Random(1), at, 3, null, legacyconnector.v1_12_2.net.minecraft.init.Biomes.PLAINS, true, new org.kylebeep.legacyconnector.core.worldgen.EventOrder());
            assertEquals(true, org.kylebeep.legacyconnector.core.worldgen.RefusedAnimals.take(region.getChunk(2, 3)));
            assertEquals(false, org.kylebeep.legacyconnector.core.worldgen.RefusedAnimals.take(region.getChunk(2, 3)), "used up");
            assertEquals(false, org.kylebeep.legacyconnector.core.worldgen.RefusedAnimals.take(region.getChunk(5, 3)));
            assertEquals(false, org.kylebeep.legacyconnector.core.worldgen.RefusedAnimals.take(region.getChunk(3, 3)));
        } finally {
            MinecraftForge.TERRAIN_GEN_BUS.unregister(mod);
        }
    }
}
