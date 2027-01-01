package org.kylebeep.legacyconnector.core.worldgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.core.worldgen.DeniedKinds.Kind;

/** The generators of a chunk run once, when the last of the four chunks they build in has its features. */
class LatePopulationTest {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test
    void eachChunkRunsOnceWhenItsLandIsPlanted() {
        for (int seed = 0; seed < 50; seed++) {
            List<ChunkPos> order = new ArrayList<>();
            for (int x = -3; x <= 4; x++) for (int z = -3; z <= 4; z++) order.add(new ChunkPos(x, z));
            Collections.shuffle(order, new Random(seed));
            Set<ChunkPos> planted = new HashSet<>();
            Map<ChunkPos, Integer> runs = new HashMap<>();
            for (ChunkPos at : order) {
                planted.add(at);
                for (ChunkPos p : LatePopulation.due(at.x, at.z, (x, z) -> planted.contains(new ChunkPos(x, z)))) {
                    for (int k = 0; k < 4; k++) assertTrue(planted.contains(new ChunkPos(p.x + (k & 1), p.z + (k >> 1))), p + " ran before its land was planted");
                    // the step that runs it holds every chunk of that land
                    assertTrue(p.x >= at.x - 1 && p.x <= at.x && p.z >= at.z - 1 && p.z <= at.z);
                    runs.merge(p, 1, Integer::sum);
                }
            }
            assertEquals(7 * 7, runs.size()); // the last row and column wait for land that is not there yet
            assertTrue(runs.values().stream().allMatch(n -> n == 1), "a chunk ran twice: " + runs);
        }
    }

    @Test
    void theArrivedChunkGoesFirst() {
        assertEquals(List.of(new ChunkPos(0, 0), new ChunkPos(-1, 0), new ChunkPos(0, -1), new ChunkPos(-1, -1)), LatePopulation.due(0, 0, (x, z) -> true));
    }

    @Test
    void whatWaitsIsSavedWithTheChunk() {
        var waiting = LatePopulation.Waiting.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE, com.google.gson.JsonParser.parseString(
                "{\"features\":[\"legacyconnector:legacy_worldgen\",\"a:legacy_worldgen/b\"],\"asked\":[\"TREE\",\"NOT_A_KIND\"],\"stood\":8,\"sent\":[\"1.12.2/Step.PRE\"]}")).getOrThrow();
        var saved = LatePopulation.Waiting.CODEC.encodeStart(NbtOps.INSTANCE, waiting).getOrThrow();
        var back = LatePopulation.Waiting.CODEC.parse(NbtOps.INSTANCE, saved).getOrThrow();
        assertEquals(List.of(LegacyWorldGenFeature.ID, ResourceLocation.parse("a:legacy_worldgen/b")), back.features);
        assertEquals(EnumSet.of(Kind.TREE), back.asked());
        assertEquals(LatePopulation.beside(-1, 0), back.stood);
        assertEquals(List.of("1.12.2/Step.PRE"), back.sent());
    }

    @Test
    void theLandThatStoodBeforeIsNotedByItsSide() {
        assertEquals(0, LatePopulation.stood(5, -7, (x, z) -> x == 5 && z == -7), "not the chunk itself");
        assertEquals(LatePopulation.beside(-1, 1) | LatePopulation.beside(1, -1), LatePopulation.stood(5, -7, (x, z) -> x == 4 && z == -6 || x == 6 && z == -8));
    }

    /** An event that went out during the chunk's features does not go out again with the later population, after a restart neither. */
    @Test
    void eventsThatWentOutStayOut() {
        List<Object> posts = new ArrayList<>();
        DeniedKinds.Source mod = new DeniedKinds.Source() {
            @Override
            public boolean listens() {
                return true;
            }

            @Override
            public Object event(WorldGenLevel level, int chunkX, int chunkZ, Kind kind) {
                return kind;
            }

            @Override
            public boolean denies(WorldGenLevel level, int chunkX, int chunkZ, Object event) {
                posts.add(event);
                return true;
            }
        };
        WorldGenLevel level = (WorldGenLevel) java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {WorldGenLevel.class}, (p, m, a) -> null);
        DeniedKinds.addSource(mod);
        try {
            DeniedKinds.Answers[] kept = new DeniedKinds.Answers[1];
            DeniedKinds.decorating(level, 2, 3, () -> {
                assertFalse(DeniedKinds.allow(Kind.TREE, level, 2, 3));
                kept[0] = DeniedKinds.answers(level, 2, 3);
            });
            for (DeniedKinds.Answers answers : new DeniedKinds.Answers[] {kept[0], null}) {
                DeniedKinds.answered(level, 2, 3, answers, EnumSet.of(Kind.TREE), () -> {
                    assertTrue(DeniedKinds.asked(mod, level, 2, 3, Kind.TREE));
                    assertFalse(DeniedKinds.asked(mod, level, 2, 3, Kind.ICE));
                });
                assertFalse(DeniedKinds.holdsAnswers());
            }
            assertEquals(List.of(Kind.TREE), posts);
            // after a restart the names tell, for one version each
            assertEquals(List.of(mod.id() + "/DeniedKinds.TREE"), kept[0].sent());
            DeniedKinds.answered(level, 2, 3, null, EnumSet.noneOf(Kind.class), kept[0].sent(), () -> {
                assertTrue(DeniedKinds.asked(mod, level, 2, 3, Kind.TREE));
                assertFalse(DeniedKinds.asked(mod, level, 2, 3, Kind.ICE));
            });
        } finally {
            DeniedKinds.removeSource(mod);
        }
    }
}
