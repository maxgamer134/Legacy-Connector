package org.kylebeep.legacyconnector.api.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.GenRegionForTests;
import org.kylebeep.legacyconnector.TagsForTests;
import org.kylebeep.legacyconnector.api.LegacyGenerators;
import org.kylebeep.legacyconnector.api.LegacyGenerators.Kind;
import org.kylebeep.legacyconnector.api.LegacyGenerators.Land;
import org.kylebeep.legacyconnector.api.LegacyGenerators.Result;
import org.kylebeep.legacyconnector.core.worldgen.OldGenerators;

/** An addon in the place of the old generators. That nothing changes without one, or where it has no answer, is tested block by block. */
class GeneratorAnswersTest {
    private static TagsForTests tags;

    /** What the old generators left behind before an addon could be asked: recorded with {@link OldGenerators#run} on the commit before. */
    private static final Map<String, String> BEFORE = new HashMap<>();

    static {
        BEFORE.put("1.7.10 ore 9", "df28e0d0be51e75 a2f7264500a5e7fe 1");
        BEFORE.put("1.7.10 ore 33 with metadata", "9a72645977887cfc 87fb6f821519837e 1");
        BEFORE.put("1.7.10 ore 20 in dirt", "57528b2636cf74ea 1011e8dacba8ac80 1");
        BEFORE.put("1.7.10 flowers", "e8a9962a853399f7 e5010e92d29288ed 1");
        BEFORE.put("1.7.10 mushrooms", "e8a9962a853399f7 b17ba867c9399373 1");
        BEFORE.put("1.7.10 dead bushes", "d049ab75e44e67e3 c5f46ed3f7fe6739 1");
        BEFORE.put("1.7.10 grass", "617078f78699867 9cec58b030d90db6 1");
        BEFORE.put("1.7.10 ferns", "617078f78699867 e563e819ee5af248 1");
        BEFORE.put("1.7.10 lake of water", "2a7a7de8fd59045e 216b6a0ac0e6c3ce 32727555");
        BEFORE.put("1.7.10 lake of lava", "d2d8b1659bc4abdc 9a223f3fe2d7e4f 6aca9d75");
        BEFORE.put("1.7.10 spring of water", "94cb06d9447ae79a 9058a0f565f9b766 5416e5d1");
        BEFORE.put("1.7.10 spring of lava", "94cb06d9447ae79a 6ad55b69cf13fb7c 66463b6f");
        BEFORE.put("1.12.2 ore 9", "13222029abc64989 c5230d5f0d2250c9 1");
        BEFORE.put("1.12.2 ore 33", "cbb6be9265e4fe65 b2db4457720af6dd 1");
        BEFORE.put("1.12.2 ore 20 in dirt", "7b042a21047684b0 c32f96fe437089e1 1");
        BEFORE.put("1.12.2 flowers", "e8a9962a853399f7 4f43eae031631ad9 1");
        BEFORE.put("1.12.2 mushrooms", "e8a9962a853399f7 b17ba867c9399373 1");
        BEFORE.put("1.12.2 dead bushes", "51b5cb8222e9fbc0 b97916c223f68cdc 1");
        BEFORE.put("1.12.2 grass", "617078f78699867 9cec58b030d90db6 1");
        BEFORE.put("1.12.2 ferns", "617078f78699867 e563e819ee5af248 1");
        BEFORE.put("1.12.2 lake of water", "2a7a7de8fd59045e 216b6a0ac0e6c3ce 32727555");
        BEFORE.put("1.12.2 lake of lava", "d2d8b1659bc4abdc 9a223f3fe2d7e4f 6aca9d75");
        BEFORE.put("1.12.2 spring of water", "cf72049f06ab61b9 9058a0f565f9b766 fdaabc4f");
        BEFORE.put("1.12.2 spring of lava", "cf72049f06ab61b9 6ad55b69cf13fb7c d8b8ea1");
    }

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        tags = OldGenerators.tags();
    }

    @AfterAll
    static void noTags() {
        tags.close();
    }

    @AfterEach
    void nobodyAnswers() throws ReflectiveOperationException {
        var answer = GeneratorAnswers.class.getDeclaredField("answer");
        answer.setAccessible(true);
        answer.set(null, null);
    }

    private static void asRecorded() {
        var generators = OldGenerators.all();
        var other = new ArrayList<String>();
        generators.forEach((name, generator) -> {
            var made = OldGenerators.run(generator);
            System.out.println("NOWGEN " + name + " = " + made.digest() + " | changed " + made.changed() + " failed " + made.failed());
            if (!made.digest().equals(BEFORE.get(name))) other.add(name);
            // 1.12.2's dead bushes are a feature of the game's registry, which no unit test has: only its answer and its numbers are compared
            if (made.changed() == 0 && !name.equals("1.12.2 dead bushes") || made.failed() > 0) other.add(name + " did nothing");
        });
        assertEquals(List.of(), other);
    }

    @Test
    void withoutAnAnswerNothingChanges() {
        asRecorded();
    }

    /** The answer looks at everything it can look at and leaves the call to the old code. */
    @Test
    void whereItIsNotTheAddonsNothingChanges() {
        Set<Kind> asked = EnumSet.noneOf(Kind.class);
        int[] calls = new int[1];
        LegacyGenerators.answerWith((generator, land, random, x, y, z) -> {
            asked.add(land.kind());
            calls[0]++;
            land.block();
            land.size();
            land.level();
            land.oresOnly();
            land.ground(x, y, z);
            land.at(x, y, z);
            land.takes(x, y, z);
            return Result.NOT_MINE;
        });
        asRecorded();
        assertEquals(EnumSet.allOf(Kind.class), asked);
        assertEquals(600 * OldGenerators.all().size(), calls[0]);
    }

    private static Map<BlockPos, BlockState> changed(GenRegionForTests region) {
        var changed = new HashMap<BlockPos, BlockState>();
        region.blocks.forEach((p, s) -> {
            if (OldGenerators.land().getOrDefault(p, Blocks.AIR.defaultBlockState()) != s) changed.put(p, s);
        });
        return changed;
    }

    /** Its yes and no are what the mod hears, and nothing else is placed or drawn. */
    @Test
    void theAddonsAnswerStands() {
        var result = new Result[1];
        LegacyGenerators.answerWith((generator, land, random, x, y, z) -> result[0]);
        OldGenerators.all().forEach((name, generator) -> {
            var region = OldGenerators.region();
            var call = generator.apply(region);
            for (var one : new Result[] {Result.YES, Result.NO}) {
                result[0] = one;
                var random = new Random(5);
                assertEquals(one == Result.YES, call.generate(random, 4, 30, 4), name);
                assertEquals(new Random(5).nextLong(), random.nextLong(), name);
            }
            assertEquals(Map.of(), changed(region), name);
        });
    }

    /** What stands in the region is the generator's own block with its metadata, where the addon put it. */
    @Test
    void itPlacesTheModsBlock() {
        var expected = new HashMap<String, BlockState>();
        for (String version : List.of("1.7.10 ", "1.12.2 ")) {
            expected.put(version + "ore 9", Blocks.IRON_ORE.defaultBlockState());
            expected.put(version + "ferns", Blocks.FERN.defaultBlockState());
            expected.put(version + "mushrooms", Blocks.BROWN_MUSHROOM.defaultBlockState());
            expected.put(version + "dead bushes", Blocks.DEAD_BUSH.defaultBlockState());
            expected.put(version + "lake of lava", Blocks.LAVA.defaultBlockState());
            expected.put(version + "spring of water", Blocks.WATER.defaultBlockState());
        }
        expected.put("1.7.10 ore 33 with metadata", Blocks.LIME_WOOL.defaultBlockState());
        var sizes = new HashMap<String, Integer>();
        var name = new String[1];
        LegacyGenerators.answerWith((generator, land, random, x, y, z) -> {
            sizes.put(name[0], land.size());
            assertSame(expected.get(name[0]), land.block(), name[0]);
            assertTrue(land.place(x, y, z));
            assertSame(expected.get(name[0]), land.at(x, y, z), name[0]);
            assertTrue(land.put(x, y + 1, z, Blocks.CAVE_AIR.defaultBlockState()));
            return Result.YES;
        });
        var generators = OldGenerators.all();
        for (var one : expected.entrySet()) {
            name[0] = one.getKey();
            var region = OldGenerators.region();
            assertTrue(generators.get(one.getKey()).apply(region).generate(new Random(1), 4, 30, 5));
            var changed = changed(region);
            assertSame(one.getValue(), region.getBlockState(new BlockPos(4, 30, 5)), one.getKey());
            assertSame(Blocks.CAVE_AIR, region.getBlockState(new BlockPos(4, 31, 5)).getBlock(), one.getKey());
            assertTrue(changed.size() <= 2, one.getKey() + ": " + changed);
            if (one.getKey().contains("spring")) assertFalse(region.ticks.isEmpty(), one.getKey());
            else if (!one.getKey().contains("lake")) assertEquals(List.of(), region.ticks, one.getKey());
        }
        assertEquals(9, sizes.get("1.7.10 ore 9"));
        assertEquals(33, sizes.get("1.7.10 ore 33 with metadata"));
        assertEquals(9, sizes.get("1.12.2 ore 9"));
        assertEquals(0, sizes.get("1.12.2 ferns"));
    }

    /** The old rules: an ore goes into what the mod named, a plant where it can stay. */
    @Test
    void theModsRuleForThePlace() {
        var said = new ArrayList<Boolean>();
        var places = new ArrayList<BlockPos>();
        LegacyGenerators.answerWith((generator, land, random, x, y, z) -> {
            for (var p : places) said.add(land.takes(p.getX(), p.getY(), p.getZ()));
            return Result.YES;
        });
        var generators = OldGenerators.all();
        for (String version : List.of("1.7.10 ", "1.12.2 ")) {
            var region = OldGenerators.region();
            region.setBlock(new BlockPos(1, 90, 1), Blocks.STONE.defaultBlockState(), 2);
            region.setBlock(new BlockPos(2, 90, 1), Blocks.DIRT.defaultBlockState(), 2);
            region.setBlock(new BlockPos(3, 90, 1), Blocks.SAND.defaultBlockState(), 2);
            region.setBlock(new BlockPos(4, 90, 1), Blocks.GRASS_BLOCK.defaultBlockState(), 2);
            for (var one : Map.of("ore 9", List.of(true, false, false, false, false), "ore 20 in dirt", List.of(false, true, false, false, false)).entrySet()) {
                places.clear();
                said.clear();
                for (int x = 1; x <= 5; x++) places.add(new BlockPos(x, 90, 1));
                generators.get(version + one.getKey()).apply(region).generate(new Random(1), 0, 90, 0);
                assertEquals(one.getValue(), said, version + one.getKey());
            }
            for (var one : Map.of("dead bushes", List.of(false, true), "grass", List.of(false, true)).entrySet()) {
                places.clear();
                said.clear();
                for (int x : new int[] {1, one.getKey().equals("grass") ? 4 : 3}) places.add(new BlockPos(x, 91, 1));
                generators.get(version + one.getKey()).apply(region).generate(new Random(1), 0, 90, 0);
                assertEquals(one.getValue(), said, version + one.getKey());
            }
        }
    }

    @Test
    void aFailureBeforeAnythingIsPlacedRunsTheOldGenerator() {
        LegacyGenerators.answerWith((generator, land, random, x, y, z) -> {
            throw new IllegalStateException("a test's failure");
        });
        asRecorded();
    }

    @Test
    void aFailureAfterSomethingIsPlacedEndsTheCall() {
        LegacyGenerators.answerWith((generator, land, random, x, y, z) -> {
            assertTrue(land.place(x, y, z));
            throw new IllegalStateException("a test's failure");
        });
        for (String name : List.of("1.7.10 ore 33 with metadata", "1.12.2 ore 33")) {
            var region = OldGenerators.region();
            var random = new Random(3);
            assertTrue(OldGenerators.all().get(name).apply(region).generate(random, 4, 30, 4));
            assertEquals(Set.of(new BlockPos(4, 30, 4)), changed(region).keySet(), name);
            assertEquals(new Random(3).nextLong(), random.nextLong(), name);
        }
    }

    /** It must not say so once it has placed something: the call would run twice. */
    @Test
    void notMineAfterPlacingEndsTheCall() {
        LegacyGenerators.answerWith((generator, land, random, x, y, z) -> {
            land.place(x, y, z);
            return Result.NOT_MINE;
        });
        var region = OldGenerators.region();
        assertTrue(OldGenerators.all().get("1.12.2 ore 33").apply(region).generate(new Random(3), 4, 30, 4));
        assertEquals(Set.of(new BlockPos(4, 30, 4)), changed(region).keySet());
    }

    @Test
    void theLandLivesForOneCall() {
        var kept = new Land[1];
        LegacyGenerators.answerWith((generator, land, random, x, y, z) -> {
            kept[0] = land;
            return Result.YES;
        });
        for (String name : List.of("1.7.10 ore 9", "1.12.2 grass")) {
            var region = OldGenerators.region();
            OldGenerators.all().get(name).apply(region).generate(new Random(3), 4, 30, 4);
            assertThrows(IllegalStateException.class, () -> kept[0].at(0, 0, 0));
            assertThrows(IllegalStateException.class, () -> kept[0].takes(0, 0, 0));
            assertThrows(IllegalStateException.class, () -> kept[0].place(0, 0, 0));
            assertThrows(IllegalStateException.class, () -> kept[0].put(0, 0, 0, Blocks.STONE.defaultBlockState()));
            assertThrows(IllegalStateException.class, () -> kept[0].level());
            assertEquals(Map.of(), changed(region));
        }
    }

    @Test
    void oneAnswerForTheWholeGame() {
        LegacyGenerators.answerWith((generator, land, random, x, y, z) -> Result.NOT_MINE);
        assertThrows(IllegalStateException.class, () -> LegacyGenerators.answerWith((generator, land, random, x, y, z) -> Result.YES));
    }

    /** A pass of the deep layer keeps ores only: a plant can not be placed there, and it sees the land at its real height. */
    @Test
    void aPassThatKeepsOresOnly() {
        var seen = new ArrayList<Object>();
        LegacyGenerators.answerWith((generator, land, random, x, y, z) -> {
            seen.add(land.oresOnly());
            seen.add(land.at(x, y, z).getBlock());
            seen.add(land.takes(x, y + 1, z));
            seen.add(land.place(x, y + 1, z));
            return Result.YES;
        });
        var region = OldGenerators.region();
        region.setBlock(new BlockPos(4, 90, 4), Blocks.GRASS_BLOCK.defaultBlockState(), 2);
        var generators = OldGenerators.all();
        var before = new HashMap<>(region.blocks);
        legacyconnector.v1_7_10.net.minecraft.world.World.mcc$enterShiftedPass(-64);
        try {
            generators.get("1.7.10 grass").apply(region).generate(new Random(1), 4, 90, 4);
        } finally {
            legacyconnector.v1_7_10.net.minecraft.world.World.mcc$leaveDeepPass();
        }
        legacyconnector.v1_12_2.net.minecraft.world.World.mcc$enterShifted(-64);
        try {
            generators.get("1.12.2 grass").apply(region).generate(new Random(1), 4, 90, 4);
        } finally {
            legacyconnector.v1_12_2.net.minecraft.world.World.mcc$leaveShifted();
        }
        assertEquals(List.of(true, Blocks.GRASS_BLOCK, false, false, true, Blocks.GRASS_BLOCK, false, false), seen);
        assertEquals(before, region.blocks);
    }

    /** The mod's own subclass runs its code; only its call of super asks the addon, with the mod's object. */
    @Test
    void aSubclassThatCallsSuper() {
        var asked = new ArrayList<Object>();
        LegacyGenerators.answerWith((generator, land, random, x, y, z) -> {
            asked.add(generator);
            asked.add(new BlockPos(x, y, z));
            return Result.YES;
        });
        class Own extends legacyconnector.v1_12_2.net.minecraft.world.gen.feature.WorldGenMinable {
            Own() {
                super(legacyconnector.v1_12_2.net.minecraft.init.Blocks.IRON_ORE.getDefaultState(), 5);
            }

            @Override
            public boolean generate(legacyconnector.v1_12_2.net.minecraft.world.World world, Random random, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos) {
                return super.generate(world, random, pos.up(7));
            }
        }
        var region = OldGenerators.region();
        var own = new Own();
        assertTrue(own.generate(org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(region), new Random(1), new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(1, 2, 3)));
        assertEquals(List.of(own, new BlockPos(1, 9, 3)), asked);
    }
}
