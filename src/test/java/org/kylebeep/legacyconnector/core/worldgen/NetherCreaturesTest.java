package org.kylebeep.legacyconnector.core.worldgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.MobSpawnSettings.SpawnerData;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.GenRegionForTests;
import org.kylebeep.legacyconnector.v1_12_2.dimension.LegacyBiomeSource1122;
import org.kylebeep.legacyconnector.v1_12_2.dimension.LegacyChunkGenerator1122;
import org.kylebeep.legacyconnector.v1_7_10.dimension.LegacyBiomeSource;
import org.kylebeep.legacyconnector.v1_7_10.dimension.LegacyChunkGenerator;

/** A new chunk of a mod's Nether starts with the creatures a new chunk of the game's starts with, once. */
class NetherCreaturesTest {
    @BeforeAll
    static void boot() {
        GameForTests.entities();
        OwnLandForTests.register();
    }

    /** Both versions' generators of a replaced Nether; {@code nether} null: the setting is off. */
    private static List<ChunkGenerator> generators(Holder<Biome> nether) throws Exception {
        var own = HolderSet.direct(List.of(OwnLandForTests.biome()));
        return List.of(new LegacyChunkGenerator(-1, new LegacyBiomeSource(-1, own)).mcc$adding(nether == null ? null : new NetherAdditions(nether, false)),
                new LegacyChunkGenerator1122(-1, new LegacyBiomeSource1122(-1, own)).mcc$adding(nether == null ? null : new NetherAdditions(nether, true)));
    }

    private static Holder<Biome> nether() throws Exception {
        return OwnLandForTests.netherMobs(new SpawnerData(EntityType.HOGLIN, 7, 1, 1));
    }

    private static GenRegionForTests region(ChunkGenerator generator) throws Exception {
        var level = BlocksLevel.of(Map.of()).withServer().withWorldData();
        level.generator = generator;
        return GenRegionForTests.empty().in(level);
    }

    private static String creatures(Holder<Biome> biome) {
        var mobs = biome.value().getMobSettings();
        return mobs.getCreatureProbability() + " " + mobs.getMobs(MobCategory.CREATURE).unwrap().stream()
                .map(d -> EntityType.getKey(d.type).getPath() + " " + d.getWeight().asInt() + " " + d.minCount + "-" + d.maxCount).toList();
    }

    /** The game is asked once for the chunk, with its own chance, its own group and the random numbers its own generator would have. */
    @Test
    void aNewChunkIsGivenTheGamesCreatures() throws Exception {
        var nether = nether();
        var before = NetherAdditions.placing;
        try {
            for (var generator : generators(nether)) {
                var asked = new ArrayList<String>();
                NetherAdditions.placing = (level, biome, chunk, random) -> asked.add(chunk + " " + creatures(biome) + " " + random.nextLong());
                var region = region(generator);
                generator.spawnOriginalMobs(region);
                var games = new WorldgenRandom(new LegacyRandomSource(5L));
                games.setDecorationSeed(region.getSeed(), 0, 0);
                assertEquals(List.of(new ChunkPos(0, 0) + " " + nether.value().getMobSettings().getCreatureProbability() + " [strider 60 1-2] " + games.nextLong()), asked,
                        generator.getClass().getSimpleName());
            }
            for (var generator : generators(null)) {
                NetherAdditions.placing = (level, biome, chunk, random) -> {
                    throw new AssertionError("the setting is off");
                };
                generator.spawnOriginalMobs(region(generator));
            }
        } finally {
            NetherAdditions.placing = before;
        }
    }

    /** As in the game: land is made off the server thread, where a view of a region that is done stands for the level. */
    private static void onAWorker(Runnable what) throws Exception {
        var failed = new java.util.concurrent.atomic.AtomicReference<Throwable>();
        var worker = new Thread(what, "land");
        worker.setDaemon(true);
        worker.setUncaughtExceptionHandler((t, e) -> failed.set(e));
        worker.start();
        worker.join(60_000);
        assertTrue(!worker.isAlive(), "it does not end");
        if (failed.get() != null) throw new AssertionError(failed.get());
    }

    /** Counts what is drawn from it. */
    private static final class Counted extends Random {
        int drawn;

        Counted() {
            super(3L);
        }

        @Override
        protected int next(int bits) {
            drawn++;
            return super.next(bits);
        }
    }

    /** Where the mod's generator asks for the animals of the game's Nether biome itself, that biome has none, as in the old game: nothing is drawn, nothing comes twice. */
    @Test
    void anOldGeneratorsOwnCallDoesNotPlaceThemAgain() throws Exception {
        var nether = nether();
        for (boolean on : new boolean[] {false, true}) {
            var generators = generators(on ? nether : null);
            for (int i = 0; i < 2; i++) {
                var region = region(generators.get(i));
                region.biome = nether;
                var random = new Counted();
                boolean older = i == 0;
                onAWorker(() -> {
                    if (older) {
                        legacyconnector.v1_7_10.net.minecraft.world.SpawnerAnimals.performWorldGenSpawning(
                                legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(region), null, 8, 8, 16, 16, random);
                    } else {
                        legacyconnector.v1_12_2.net.minecraft.world.WorldEntitySpawner.performWorldGenSpawning(
                                org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(region), null, 0, 0, 16, 16, random);
                    }
                });
                String what = (i == 0 ? "1.7.10" : "1.12.2") + (on ? " on" : " off");
                if (on) assertEquals(0, random.drawn, what);
                else assertTrue(random.drawn > 0, what);
            }
        }
    }

    /** Only the creatures that come anyway are left out of the call: those that old mods put into the biome stay, and so does every other biome. */
    @Test
    void theRestOfTheBiomeStaysAsItIs() throws Exception {
        var nether = nether();
        var other = nether();
        for (var generator : generators(nether)) {
            var region = region(generator);
            assertEquals(nether.value().getMobSettings().getCreatureProbability() + " []", creatures(NetherAdditions.asOldCallsKnowIt(region, nether)));
            assertSame(other, NetherAdditions.asOldCallsKnowIt(region, other));
        }
        for (var generator : generators(null)) assertSame(nether, NetherAdditions.asOldCallsKnowIt(region(generator), nether));
    }
}
