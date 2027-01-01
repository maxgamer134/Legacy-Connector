package org.kylebeep.legacyconnector.core.worldgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.Tags;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.GenRegionForTests;
import org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122;

/** One call of a generator leaves the ore where the calls for each height left it, a vein stays whole, and what it builds stays where it was built. */
class OneCallTest {
    private static final Map<Block, List<TagKey<Block>>> TAGS = new HashMap<>();
    private static final int[] DEEP = {-64, -48, -32, -16};

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        for (Block rock : List.of(Blocks.STONE, Blocks.DEEPSLATE, Blocks.TUFF)) tag(rock, BlockTags.BASE_STONE_OVERWORLD);
        for (Block ore : List.of(Blocks.IRON_ORE, Blocks.DEEPSLATE_IRON_ORE)) tag(ore, Tags.Blocks.ORES);
    }

    private static void tag(Block block, TagKey<Block> tag) {
        TAGS.put(block, block.builtInRegistryHolder().tags().toList());
        bind(block, List.of(tag));
    }

    private static void bind(Block block, List<TagKey<Block>> tags) {
        try {
            var m = Holder.Reference.class.getDeclaredMethod("bindTags", java.util.Collection.class);
            m.setAccessible(true);
            m.invoke(block.builtInRegistryHolder(), tags);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    @AfterAll
    static void tagsAsBefore() {
        TAGS.forEach(OneCallTest::bind);
    }

    @AfterEach
    void nothingLeft() {
        assertFalse(OneCall.inVein());
        OreSpread.reset();
    }

    /** What a generator does with the world it is given. */
    private interface View {
        void vein(Random random, boolean tagged, int size, int x, int y, int z);

        boolean stone(int x, int y, int z);

        void iron(int x, int y, int z);

        /** A block without the ore tag. */
        void gold(int x, int y, int z);

        void air(int x, int y, int z);
    }

    /** A hosted version: the three ways to call a generator. */
    private interface Version {
        void normal(GenRegionForTests region, Consumer<View> generator);

        void deep(GenRegionForTests region, int shift, Consumer<View> generator);

        void once(GenRegionForTests region, Consumer<View> generator);
    }

    private static final Version V1710 = new Version() {
        private View view(legacyconnector.v1_7_10.net.minecraft.world.World world) {
            return new View() {
                public void vein(Random random, boolean tagged, int size, int x, int y, int z) {
                    new legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenMinable(tagged ? legacyconnector.v1_7_10.net.minecraft.init.Blocks.iron_ore
                            : legacyconnector.v1_7_10.net.minecraft.init.Blocks.gold_block, size).generate(world, random, x, y, z);
                }

                public boolean stone(int x, int y, int z) {
                    return world.getBlock(x, y, z) == legacyconnector.v1_7_10.net.minecraft.init.Blocks.stone;
                }

                public void iron(int x, int y, int z) {
                    world.setBlock(x, y, z, legacyconnector.v1_7_10.net.minecraft.init.Blocks.iron_ore, 0, 2);
                }

                public void gold(int x, int y, int z) {
                    world.setBlock(x, y, z, legacyconnector.v1_7_10.net.minecraft.init.Blocks.gold_block, 0, 2);
                }

                public void air(int x, int y, int z) {
                    world.setBlock(x, y, z, legacyconnector.v1_7_10.net.minecraft.init.Blocks.air, 0, 2);
                }
            };
        }

        public void normal(GenRegionForTests region, Consumer<View> generator) {
            var world = legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(region);
            legacyconnector.v1_7_10.net.minecraft.world.World.mcc$setOreMode(2);
            try {
                world.mcc$building("test", () -> generator.accept(view(world)));
            } finally {
                legacyconnector.v1_7_10.net.minecraft.world.World.mcc$setOreMode(0);
            }
        }

        public void deep(GenRegionForTests region, int shift, Consumer<View> generator) {
            var world = legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(region);
            legacyconnector.v1_7_10.net.minecraft.world.World.mcc$enterShiftedPass(shift);
            try {
                world.mcc$building("test", () -> generator.accept(view(world)));
            } finally {
                legacyconnector.v1_7_10.net.minecraft.world.World.mcc$leaveDeepPass();
                legacyconnector.v1_7_10.net.minecraft.world.World.mcc$takeDeepKept();
                legacyconnector.v1_7_10.net.minecraft.world.World.mcc$takeDeepStructure();
            }
        }

        public void once(GenRegionForTests region, Consumer<View> generator) {
            var world = legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(region);
            try {
                world.mcc$building("test", () -> world.mcc$oneCall("test 1.7.10", () -> generator.accept(view(world))));
            } finally {
                legacyconnector.v1_7_10.net.minecraft.world.World.mcc$takeDeepKept();
            }
        }
    };

    private static final Version V1122 = new Version() {
        private View view(legacyconnector.v1_12_2.net.minecraft.world.World world) {
            return new View() {
                private void set(int x, int y, int z, legacyconnector.v1_12_2.net.minecraft.block.Block block) {
                    world.setBlockState(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(x, y, z), block.getDefaultState(), 2);
                }

                public void vein(Random random, boolean tagged, int size, int x, int y, int z) {
                    new legacyconnector.v1_12_2.net.minecraft.world.gen.feature.WorldGenMinable((tagged ? legacyconnector.v1_12_2.net.minecraft.init.Blocks.IRON_ORE
                            : legacyconnector.v1_12_2.net.minecraft.init.Blocks.GOLD_BLOCK).getDefaultState(), size)
                            .generate(world, random, new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(x, y, z));
                }

                public boolean stone(int x, int y, int z) {
                    return world.getBlockState(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(x, y, z)).getBlock()
                            == legacyconnector.v1_12_2.net.minecraft.init.Blocks.STONE;
                }

                public void iron(int x, int y, int z) {
                    set(x, y, z, legacyconnector.v1_12_2.net.minecraft.init.Blocks.IRON_ORE);
                }

                public void gold(int x, int y, int z) {
                    set(x, y, z, legacyconnector.v1_12_2.net.minecraft.init.Blocks.GOLD_BLOCK);
                }

                public void air(int x, int y, int z) {
                    set(x, y, z, legacyconnector.v1_12_2.net.minecraft.init.Blocks.AIR);
                }
            };
        }

        public void normal(GenRegionForTests region, Consumer<View> generator) {
            var world = WorldBridge1122.wrap(region);
            legacyconnector.v1_12_2.net.minecraft.world.World.mcc$setRefuseOres(true);
            try {
                world.mcc$building("test", () -> generator.accept(view(world)));
            } finally {
                legacyconnector.v1_12_2.net.minecraft.world.World.mcc$setRefuseOres(false);
            }
        }

        public void deep(GenRegionForTests region, int shift, Consumer<View> generator) {
            var world = WorldBridge1122.wrap(region);
            legacyconnector.v1_12_2.net.minecraft.world.World.mcc$enterShifted(shift);
            try {
                world.mcc$building("test", () -> generator.accept(view(world)));
            } finally {
                legacyconnector.v1_12_2.net.minecraft.world.World.mcc$leaveShifted();
            }
        }

        public void once(GenRegionForTests region, Consumer<View> generator) {
            var world = WorldBridge1122.wrap(region);
            world.mcc$building("test", () -> world.mcc$oneCall("test 1.12.2", () -> generator.accept(view(world))));
        }
    };

    /** Rock from -64 to 79, deepslate below 0: no caves, so an ore finds stone at every height. */
    private static GenRegionForTests rock() throws ReflectiveOperationException {
        var region = GenRegionForTests.modernHeights();
        region.blocks = new HashMap<>();
        for (int x = -8; x < 32; x++) {
            for (int z = -8; z < 32; z++) {
                for (int y = -64; y < 80; y++) region.blocks.put(new BlockPos(x, y, z), rockAt(y));
            }
        }
        return region;
    }

    private static BlockState rockAt(int y) {
        return (y < 0 ? Blocks.DEEPSLATE : Blocks.STONE).defaultBlockState();
    }

    /** What is not the rock that was there, by place. */
    private static Map<String, String> changed(GenRegionForTests region) {
        var out = new TreeMap<String, String>();
        region.blocks.forEach((p, s) -> {
            if (p.getY() < 80 && s != rockAt(p.getY())) out.put(p.toShortString(), s.toString());
        });
        return out;
    }

    private static Map<String, String> byHeights(Version version, Consumer<View> generator) throws ReflectiveOperationException {
        var region = rock();
        for (int shift : DEEP) version.deep(region, shift, generator);
        version.normal(region, generator);
        return changed(region);
    }

    private static Map<String, String> once(Version version, Consumer<View> generator) throws ReflectiveOperationException {
        var region = rock();
        version.once(region, generator);
        return changed(region);
    }

    private static void sameAsByHeights(Version version, java.util.function.IntFunction<Consumer<View>> generators) throws ReflectiveOperationException {
        int below = 0, above = 0;
        for (int seed = 0; seed < 24; seed++) {
            var expected = byHeights(version, generators.apply(seed));
            assertEquals(expected, once(version, generators.apply(seed)), "seed " + seed);
            assertFalse(expected.isEmpty());
            if (expected.toString().contains("deepslate") || expected.keySet().stream().anyMatch(k -> k.contains(", -"))) below++;
            else above++;
        }
        assertTrue(below > 5 && above > 2, below + " veins went down, " + above + " stayed");
    }

    private static void theGamesVeins(Version version, boolean tagged) throws ReflectiveOperationException {
        sameAsByHeights(version, seed -> view -> {
            var random = new Random(seed);
            view.vein(random, tagged, 8 + random.nextInt(20), random.nextInt(8), 8 + random.nextInt(50), random.nextInt(8));
        });
    }

    @Test
    void theGamesVeinsFor1710() throws ReflectiveOperationException {
        theGamesVeins(V1710, true);
        theGamesVeins(V1710, false);
    }

    @Test
    void theGamesVeinsFor1122() throws ReflectiveOperationException {
        theGamesVeins(V1122, true);
        theGamesVeins(V1122, false);
    }

    /** A vein of the game beside one the mod writes by itself: each has its own height, as when it is alone. */
    @Test
    void theGamesVeinBesideAnOwnOne() throws ReflectiveOperationException {
        for (Version version : List.of(V1710, V1122)) {
            int stays = 0;
            for (int seed = 0; seed < 24; seed++) {
                int y = 20 + seed, s = seed;
                Consumer<View> own = view -> ownVein(view, new Random(s), true, 2, y, 2);
                Consumer<View> games = view -> view.vein(new Random(s), true, 9, 2, y, 9);
                var ownAlone = once(version, own);
                var gamesAlone = once(version, games);
                if (java.util.Collections.disjoint(ownAlone.keySet(), gamesAlone.keySet())) {
                    var both = new TreeMap<>(ownAlone);
                    both.putAll(gamesAlone);
                    assertEquals(both, once(version, own.andThen(games)), "own first, seed " + seed);
                    assertEquals(both, once(version, games.andThen(own)), "the game's first, seed " + seed);
                    if (gamesAlone.equals(once(version, games)) && gamesAlone.keySet().stream().noneMatch(k -> k.contains(", -"))) stays++;
                }
            }
            assertTrue(stays > 2, stays + " veins of the game stayed");
        }
    }

    /** A mod's own code for a vein: it looks at each place and sets the ore there. */
    private static void ownVein(View view, Random random, boolean tagged, int x, int y, int z) {
        for (int i = 0; i < 30; i++) {
            int ax = x + random.nextInt(5), ay = y + random.nextInt(5), az = z + random.nextInt(5);
            if (!view.stone(ax, ay, az)) continue;
            if (tagged) view.iron(ax, ay, az);
            else view.gold(ax, ay, az);
        }
    }

    private static void ownVeins(Version version, boolean tagged) throws ReflectiveOperationException {
        sameAsByHeights(version, seed -> view -> {
            var random = new Random(seed * 31L);
            ownVein(view, random, tagged, random.nextInt(20), 8 + random.nextInt(50), random.nextInt(20));
        });
    }

    @Test
    void aModsOwnVeinsFor1710() throws ReflectiveOperationException {
        ownVeins(V1710, true);
        ownVeins(V1710, false);
    }

    @Test
    void aModsOwnVeinsFor1122() throws ReflectiveOperationException {
        ownVeins(V1122, true);
        ownVeins(V1122, false);
    }

    /** A room with walls of an untagged block, and the same block as a vein beside it. */
    private static void rooms(Version version) throws ReflectiveOperationException {
        int moved = 0;
        for (int seed = 0; seed < 12; seed++) {
            int y = 10 + seed * 4;
            Consumer<View> room = view -> {
                for (int x = 0; x < 5; x++) {
                    for (int z = 0; z < 5; z++) {
                        for (int h = 0; h < 5; h++) {
                            boolean wall = x == 0 || z == 0 || h == 0 || x == 4 || z == 4 || h == 4;
                            if (wall) view.gold(x, y + h, z);
                            else view.air(x, y + h, z);
                        }
                    }
                }
            };
            var alone = once(version, room);
            assertEquals(125, alone.size());
            for (int x = 0; x < 5; x++) assertEquals(Blocks.GOLD_BLOCK.defaultBlockState().toString(), alone.get(x + ", " + y + ", 0"), "the wall stays");
            var both = once(version, view -> {
                room.accept(view);
                view.gold(20, y, 20);
                view.gold(21, y, 20);
            });
            assertEquals(127, both.size());
            both.keySet().removeAll(alone.keySet());
            var vein = List.copyOf(both.keySet());
            assertEquals(vein.get(0).replaceFirst("20", "21"), vein.get(1), "the vein is whole");
            if (!both.containsKey("20, " + y + ", 20")) moved++;
        }
        assertTrue(moved > 4, "veins beside a room still move: " + moved);
    }

    @Test
    void whatItBuildsStaysFor1710() throws ReflectiveOperationException {
        rooms(V1710);
    }

    @Test
    void whatItBuildsStaysFor1122() throws ReflectiveOperationException {
        rooms(V1122);
    }

    /** What the mod wrote before it failed is settled like the rest, and the next call starts clean. */
    private static void aFailure(Version version) throws ReflectiveOperationException {
        var region = rock();
        assertThrows(IllegalStateException.class, () -> version.once(region, view -> {
            ownVein(view, new Random(5), true, 4, 20, 4);
            throw new IllegalStateException("the mod failed");
        }));
        assertEquals(byHeights(version, view -> ownVein(view, new Random(5), true, 4, 20, 4)), changed(region));
        assertFalse(OneCall.inVein());
    }

    @Test
    void aFailureFor1710() throws ReflectiveOperationException {
        aFailure(V1710);
    }

    @Test
    void aFailureFor1122() throws ReflectiveOperationException {
        aFailure(V1122);
    }

    /** How far below its own height an ore that begins a vein here goes, 0 when it stays. */
    private static int down(int x, int y, int z) {
        OreSpread.reset();
        int passes = OreSpread.deepPasses(-64), pass = OreSpread.veinPass(x, y, z, passes);
        OreSpread.reset();
        return pass == 0 ? 0 : -OreSpread.bottomOfPass(-64, passes - pass);
    }

    /** The places of a mod's own vein in solid rock, in the order it writes them. */
    private static List<BlockPos> places(int seed, int x, int y, int z) {
        var out = new java.util.LinkedHashSet<BlockPos>();
        var random = new Random(seed);
        for (int i = 0; i < 30; i++) out.add(new BlockPos(x + random.nextInt(5), y + random.nextInt(5), z + random.nextInt(5)));
        return List.copyOf(out);
    }

    private static long iron(GenRegionForTests region) {
        return region.blocks.values().stream().filter(s -> s.is(Tags.Blocks.ORES)).count();
    }

    /** A mod's own vein is fitted to the rock where it goes: a cave at its old height takes nothing from it, one at the new height takes what stands in it. */
    @Test
    void anOwnVeinAsksTheStoneOnce() throws ReflectiveOperationException {
        for (Version version : List.of(V1710, V1122)) {
            int went = 0;
            for (int seed = 0; seed < 24; seed++) {
                int y = 12 + seed, s = seed;
                var places = places(seed, 3, y, 3);
                BlockPos first = places.get(0);
                int down = down(first.getX(), first.getY(), first.getZ());
                if (down == 0) continue;
                went++;
                var caveAbove = rock();
                for (BlockPos p : places) if (!p.equals(first)) caveAbove.blocks.put(p, Blocks.AIR.defaultBlockState());
                version.once(caveAbove, view -> ownVein(view, new Random(s), true, 3, y, 3));
                for (BlockPos p : places) assertTrue(caveAbove.blocks.get(p.below(down)).is(Tags.Blocks.ORES), "seed " + seed + ", down " + down + ": " + p);
                assertEquals(places.size(), iron(caveAbove));
                assertEquals(rockAt(first.getY()), caveAbove.blocks.get(first));
                var caveBelow = rock();
                for (BlockPos p : places) if (p.getX() % 2 == 0) caveBelow.blocks.put(p.below(down), Blocks.AIR.defaultBlockState());
                version.once(caveBelow, view -> ownVein(view, new Random(s), true, 3, y, 3));
                for (BlockPos p : places) {
                    BlockState there = caveBelow.blocks.get(p.below(down));
                    assertTrue(p.getX() % 2 == 0 ? there.isAir() : there.is(Tags.Blocks.ORES), "seed " + seed + ": " + there + " for " + p);
                    assertEquals(rockAt(p.getY()), caveBelow.blocks.get(p));
                }
            }
            assertTrue(went > 5, went + " veins went down");
        }
    }

    /** The mod sees the vein where it wrote it, and the world as it is as soon as it writes something else, or asks farther away. */
    @Test
    void theAnswersEndWithTheVein() throws ReflectiveOperationException {
        for (Version version : List.of(V1710, V1122)) {
            int y = 12;
            while (down(3, y, 3) == 0) y++;
            int at = y, down = down(3, y, 3);
            var region = rock();
            for (int x = 3; x < 8; x++) region.blocks.put(new BlockPos(x, at, 3), Blocks.AIR.defaultBlockState());
            region.blocks.put(new BlockPos(3, at, 3), rockAt(at));
            version.once(region, view -> {
                assertFalse(view.stone(4, at, 3), "no vein yet");
                view.iron(3, at, 3);
                assertFalse(view.stone(3, at, 3), "its own ore");
                assertTrue(view.stone(4, at, 3), "rock where the ore goes");
                view.iron(4, at, 3);
                assertFalse(view.stone(4, at, 3), "its own ore, which waits");
                assertTrue(view.stone(5, at, 3), "the vein goes on");
                assertTrue(view.stone(3, at + 11, 3));
                view.gold(3, at + 1, 3);
                assertFalse(view.stone(5, at, 3), "the vein is over");
                assertFalse(view.stone(4, at, 3), "its ore still waits");
            });
            assertTrue(region.blocks.get(new BlockPos(3, at - down, 3)).is(Tags.Blocks.ORES));
            assertTrue(region.blocks.get(new BlockPos(4, at - down, 3)).is(Tags.Blocks.ORES));
            assertTrue(region.blocks.get(new BlockPos(4, at, 3)).isAir());
            assertEquals(2, iron(region));
        }
    }

    /** Where the new place is a cave there is no ore and the old place has its rock again; one block alone stays where the mod put it. */
    @Test
    void aCaveAtTheNewHeight() throws ReflectiveOperationException {
        for (Version version : List.of(V1710, V1122)) {
            int gone = 0;
            for (int y = 5; y < 17; y++) {
                int at = y;
                var region = rock();
                region.blocks.replaceAll((p, s) -> p.getY() < 0 ? Blocks.AIR.defaultBlockState() : s);
                version.once(region, view -> view.iron(3, at, 3));
                assertTrue(region.blocks.get(new BlockPos(3, at, 3)).is(Blocks.IRON_ORE), "one block alone, y " + y);
                assertEquals(1, iron(region));
                region.blocks.put(new BlockPos(3, at, 3), rockAt(at));
                version.once(region, view -> {
                    view.iron(3, at, 3);
                    view.iron(4, at, 3);
                });
                region.blocks.forEach((p, s) -> assertTrue(p.getY() >= 0 || s.isAir(), "no ore in the air at " + p));
                if (iron(region) == 0) gone++;
                else assertEquals(2, iron(region), "a vein is not torn");
            }
            assertTrue(gone > 0 && gone < 12, gone + " veins found a cave");
        }
    }

    /** Tuff lies in the deep layer as deepslate does: a mod that looks for stone finds it, in the calls for each height too. */
    @Test
    void tuffIsStoneDownThere() throws ReflectiveOperationException {
        for (Version version : List.of(V1710, V1122)) {
            for (Block rock : List.of(Blocks.DEEPSLATE, Blocks.TUFF)) {
                var region = rock();
                region.blocks.replaceAll((p, s) -> p.getY() < 0 ? rock.defaultBlockState() : s);
                boolean[] stone = new boolean[1];
                version.deep(region, -64, view -> stone[0] = view.stone(3, 20, 3));
                assertTrue(stone[0], rock + " in " + (version == V1710 ? "1.7.10" : "1.12.2"));
            }
        }
    }

    /** Only the setting turns it on, for the mods it names. */
    @Test
    void theSettingIsOff() {
        assertEquals(org.kylebeep.legacyconnector.core.LegacyConfig.DeepMode.SHIFTED, org.kylebeep.legacyconnector.core.LegacyConfig.deepLayerMode("somemod", "some.mod.Generator"));
    }
}
