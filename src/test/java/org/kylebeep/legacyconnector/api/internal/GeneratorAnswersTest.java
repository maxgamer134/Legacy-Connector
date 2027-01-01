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

    /** What the old generators left behind before an addon could be asked: recorded with {@link OldGenerators#run} on the commit before;
     * the dead bushes once more when they followed the original's ground again (until then c5f46ed3f7fe6739 in 1.7.10 and b97916c223f68cdc in 1.12.2). */
    private static final Map<String, String> BEFORE = new HashMap<>();

    static {
        BEFORE.put("1.7.10 ore 9", "df28e0d0be51e75 a2f7264500a5e7fe 1");
        BEFORE.put("1.7.10 ore 33 with metadata", "9a72645977887cfc 87fb6f821519837e 1");
        BEFORE.put("1.7.10 ore 20 in dirt", "57528b2636cf74ea 1011e8dacba8ac80 1");
        BEFORE.put("1.7.10 flowers", "e8a9962a853399f7 e5010e92d29288ed 1");
        BEFORE.put("1.7.10 mushrooms", "e8a9962a853399f7 b17ba867c9399373 1");
        BEFORE.put("1.7.10 dead bushes", "d049ab75e44e67e3 ed225d0682918009 1");
        BEFORE.put("1.7.10 grass", "617078f78699867 9cec58b030d90db6 1");
        BEFORE.put("1.7.10 ferns", "617078f78699867 e563e819ee5af248 1");
        BEFORE.put("1.7.10 lake of water", "2a7a7de8fd59045e 216b6a0ac0e6c3ce 32727555");
        BEFORE.put("1.7.10 lake of lava", "d2d8b1659bc4abdc 9a223f3fe2d7e4f 6aca9d75");
        BEFORE.put("1.7.10 spring of water", "94cb06d9447ae79a 9058a0f565f9b766 5416e5d1");
        BEFORE.put("1.7.10 spring of lava", "94cb06d9447ae79a 6ad55b69cf13fb7c 66463b6f");
        BEFORE.put("1.7.10 double plants", "92d24b376fe00d8 c9f1439dca1e3bad 1");
        BEFORE.put("1.7.10 pumpkins", "d6dd2fac862d918 62d00733ada53a77 1");
        BEFORE.put("1.7.10 well", "5bec82d1569b06dd e7979e9c1ff59db8 1");
        BEFORE.put("1.7.10 big oak", "2a9b8f440f91f4b5 2d1a30dbf6cb943 1");
        BEFORE.put("1.12.2 ore 9", "13222029abc64989 c5230d5f0d2250c9 1");
        BEFORE.put("1.12.2 ore 33", "cbb6be9265e4fe65 b2db4457720af6dd 1");
        BEFORE.put("1.12.2 ore 20 in dirt", "7b042a21047684b0 c32f96fe437089e1 1");
        BEFORE.put("1.12.2 flowers", "e8a9962a853399f7 4f43eae031631ad9 1");
        BEFORE.put("1.12.2 mushrooms", "e8a9962a853399f7 b17ba867c9399373 1");
        BEFORE.put("1.12.2 dead bushes", "d049ab75e44e67e3 ed225d0682918009 1");
        BEFORE.put("1.12.2 grass", "617078f78699867 9cec58b030d90db6 1");
        BEFORE.put("1.12.2 ferns", "617078f78699867 e563e819ee5af248 1");
        BEFORE.put("1.12.2 lake of water", "2a7a7de8fd59045e 216b6a0ac0e6c3ce 32727555");
        BEFORE.put("1.12.2 lake of lava", "d2d8b1659bc4abdc 9a223f3fe2d7e4f 6aca9d75");
        BEFORE.put("1.12.2 spring of water", "cf72049f06ab61b9 9058a0f565f9b766 fdaabc4f");
        BEFORE.put("1.12.2 spring of lava", "cf72049f06ab61b9 6ad55b69cf13fb7c d8b8ea1");
        BEFORE.put("1.12.2 double plants", "92d24b376fe00d8 c9f1439dca1e3bad 1");
        BEFORE.put("1.12.2 pumpkins", "d6dd2fac862d918 ae9f0e0235178827 1");
        BEFORE.put("1.12.2 well", "5bec82d1569b06dd e7979e9c1ff59db8 de225ee6");
        BEFORE.put("1.12.2 big oak", "7d6b61a3dc843f3d a40cf6711f2bac12 1");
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
            if (made.changed() == 0 || made.failed() > 0) other.add(name + " did nothing");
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
        // a big oak is asked for only where the ground holds a tree
        int others = 600 * (OldGenerators.all().size() - 2);
        assertTrue(calls[0] > others + 100 && calls[0] < others + 1200, calls[0] + " calls");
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
            if (name.endsWith("big oak")) region.setBlock(new BlockPos(4, 29, 4), Blocks.GRASS_BLOCK.defaultBlockState(), 2);
            var before = changed(region);
            var call = generator.apply(region);
            for (var one : new Result[] {Result.YES, Result.NO}) {
                result[0] = one;
                var random = new Random(5);
                assertEquals(one == Result.YES, call.generate(random, 4, 30, 4), name);
                assertEquals(new Random(5).nextLong(), random.nextLong(), name);
            }
            assertEquals(before, changed(region), name);
        });
    }

    /** The old rules of a big oak: ground that holds a tree, wood through dirt, leaves only into air and leaves; one that a mod stretched stays the mod's. */
    @Test
    void aBigOak() {
        var said = new ArrayList<Object>();
        LegacyGenerators.answerWith((generator, land, random, x, y, z) -> {
            said.add(land.kind());
            assertSame(Blocks.OAK_LOG.defaultBlockState(), land.block());
            var leaves = Blocks.OAK_LEAVES.defaultBlockState().setValue(net.minecraft.world.level.block.LeavesBlock.DISTANCE, 3);
            var lying = land.block().setValue(net.minecraft.world.level.block.RotatedPillarBlock.AXIS, net.minecraft.core.Direction.Axis.X);
            for (int i = 1; i <= 3; i++) said.addAll(List.of(land.takes(x + i, y, z), land.put(x + i, y, z, leaves)));
            assertTrue(land.place(x, y, z));
            assertTrue(land.put(x, y + 1, z, lying));
            assertSame(land.block(), land.at(x, y, z));
            assertSame(lying, land.at(x, y + 1, z));
            assertSame(leaves, land.at(x + 1, y, z));
            return Result.YES;
        });
        for (String version : List.of("1.7.10 ", "1.12.2 ")) {
            var region = OldGenerators.region();
            region.setBlock(new BlockPos(4, 89, 4), Blocks.GRASS_BLOCK.defaultBlockState(), 2);
            region.setBlock(new BlockPos(4, 89, 9), Blocks.MYCELIUM.defaultBlockState(), 2);
            region.setBlock(new BlockPos(6, 90, 4), Blocks.DIRT.defaultBlockState(), 2);
            region.setBlock(new BlockPos(7, 90, 4), Blocks.STONE.defaultBlockState(), 2);
            said.clear();
            var tree = OldGenerators.all().get(version + "big oak").apply(region);
            assertTrue(tree.generate(new Random(1), 4, 90, 4));
            assertEquals(List.of(Kind.BIG_OAK, true, true, true, false, false, false), said, version);
            said.clear();
            assertFalse(tree.generate(new Random(1), 4, 90, 9), version);
            assertFalse(tree.generate(new Random(1), 4, 95, 9), version);
            assertEquals(List.of(), said, version);
        }
        var stretched = new legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenBigTree(false);
        stretched.setScale(2, 1, 1);
        var region = OldGenerators.region();
        region.setBlock(new BlockPos(4, 89, 4), Blocks.GRASS_BLOCK.defaultBlockState(), 2);
        stretched.generate(legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(region), new Random(1), 4, 90, 4);
        assertEquals(List.of(), said);
    }

    /** A well's ground: 1.7.10 asked for the block sand, red or not, 1.12.2 for the yellow one. Today's suspicious sand gets a place for its loot. */
    @Test
    void aDesertWell() {
        var said = new ArrayList<Object>();
        LegacyGenerators.answerWith((generator, land, random, x, y, z) -> {
            said.add(land.kind());
            assertSame(Blocks.SANDSTONE.defaultBlockState(), land.block());
            for (int i = 0; i < 4; i++) said.add(land.takes(x + i, y, z));
            assertTrue(land.put(x, y, z, Blocks.SUSPICIOUS_SAND.defaultBlockState()));
            return Result.YES;
        });
        for (String version : List.of("1.7.10 ", "1.12.2 ")) {
            var region = OldGenerators.region();
            region.withTiles(0, 0);
            var ground = List.of(Blocks.SAND, Blocks.RED_SAND, Blocks.SANDSTONE, Blocks.AIR);
            for (int i = 0; i < 4; i++) region.setBlock(new BlockPos(4 + i, 90, 4), ground.get(i).defaultBlockState(), 2);
            said.clear();
            assertTrue(OldGenerators.all().get(version + "well").apply(region).generate(new Random(1), 4, 90, 4));
            assertEquals(List.of(Kind.DESERT_WELL, true, version.startsWith("1.7"), false, false), said, version);
            assertSame(Blocks.SUSPICIOUS_SAND.defaultBlockState(), region.getBlockState(new BlockPos(4, 90, 4)), version);
            assertTrue(region.getBlockEntity(new BlockPos(4, 90, 4)) instanceof net.minecraft.world.level.block.entity.BrushableBlockEntity, version);
        }
    }

    /** A tall plant is placed whole. */
    @Test
    void bothHalvesOfADoublePlant() {
        LegacyGenerators.answerWith((generator, land, random, x, y, z) -> land.takes(x, y, z) && land.place(x, y, z) ? Result.YES : Result.NO);
        for (String version : List.of("1.7.10 ", "1.12.2 ")) {
            var region = OldGenerators.region();
            region.setBlock(new BlockPos(4, 89, 4), Blocks.GRASS_BLOCK.defaultBlockState(), 2);
            region.setBlock(new BlockPos(5, 89, 4), Blocks.STONE.defaultBlockState(), 2);
            var plants = OldGenerators.all().get(version + "double plants").apply(region);
            assertTrue(plants.generate(new Random(1), 4, 90, 4), version);
            assertFalse(plants.generate(new Random(1), 5, 90, 4), version);
            var lower = Blocks.LILAC.defaultBlockState();
            assertSame(lower, region.getBlockState(new BlockPos(4, 90, 4)), version);
            assertSame(lower.setValue(net.minecraft.world.level.block.DoublePlantBlock.HALF, net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER),
                    region.getBlockState(new BlockPos(4, 91, 4)), version);
        }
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
            expected.put(version + "well", Blocks.SANDSTONE.defaultBlockState());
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
