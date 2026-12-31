package org.kylebeep.legacyconnector.core.worldgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.util.MathHelper;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenMinable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.Tags;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.GenRegionForTests;
import org.kylebeep.legacyconnector.v1_7_10.bridge.OresGivingWay1710;

/**
 * A deep pass does not look at the places of a vein another pass keeps. After every pass the blocks of the region and the generator's random have to be the same
 * as with a generator that looks at each of them.
 */
class VeinOfAnotherPassTest {
    private static final Map<net.minecraft.world.level.block.Block, List<TagKey<net.minecraft.world.level.block.Block>>> TAGS = new HashMap<>();

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        for (var rock : List.of(net.minecraft.world.level.block.Blocks.STONE, net.minecraft.world.level.block.Blocks.DEEPSLATE, net.minecraft.world.level.block.Blocks.TUFF,
                net.minecraft.world.level.block.Blocks.GRANITE)) tag(rock, BlockTags.BASE_STONE_OVERWORLD);
        for (var ore : List.of(net.minecraft.world.level.block.Blocks.IRON_ORE, net.minecraft.world.level.block.Blocks.DEEPSLATE_IRON_ORE)) tag(ore, Tags.Blocks.ORES);
        OresGivingWay1710.forget();
    }

    private static void tag(net.minecraft.world.level.block.Block block, TagKey<net.minecraft.world.level.block.Block> tag) {
        TAGS.put(block, block.builtInRegistryHolder().tags().toList());
        bind(block, List.of(tag));
    }

    private static void bind(net.minecraft.world.level.block.Block block, List<TagKey<net.minecraft.world.level.block.Block>> tags) {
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
        TAGS.forEach(VeinOfAnotherPassTest::bind);
        OresGivingWay1710.forget();
    }

    @AfterEach
    void noPassLeft() {
        World.mcc$setOreMode(0);
        forgetTheLastPass();
    }

    /** What a pass kept and refused stays with the thread until it is asked for; a deep pass asks before it starts, too (DeepLayer1710). */
    private static void forgetTheLastPass() {
        World.mcc$takeDeepKept();
        World.mcc$takeDeepStructure();
    }

    /** Counts the blocks it is asked for. */
    private static final class Asked extends World {
        int asked;

        Asked(GenRegionForTests region) {
            super(region);
        }

        @Override
        public Block getBlock(int x, int y, int z) {
            asked++;
            return super.getBlock(x, y, z);
        }
    }

    private interface Vein {
        void make(World world, Random rand, int x, int y, int z);
    }

    /** Makes the vein generators of a run. */
    private interface Veins {
        Vein of(Block ore, int count, Block target);
    }

    private interface Generator {
        void generate(World world, Random rand, Veins veins);
    }

    private static Vein now(Block ore, int count, Block target) {
        return new WorldGenMinable(ore, count, target)::generate;
    }

    /** 1.7.10's WorldGenMinable, which looks at every place of a vein in every pass. */
    private static Vein looking(Block ore, int count, Block target) {
        return (world, rand, x, y, z) -> OreSpread.vein(x, y, z, () -> {
            float f = rand.nextFloat() * (float) Math.PI;
            double d0 = x + 8 + MathHelper.sin(f) * count / 8.0F;
            double d1 = x + 8 - MathHelper.sin(f) * count / 8.0F;
            double d2 = z + 8 + MathHelper.cos(f) * count / 8.0F;
            double d3 = z + 8 - MathHelper.cos(f) * count / 8.0F;
            double d4 = y + rand.nextInt(3) - 2;
            double d5 = y + rand.nextInt(3) - 2;
            for (int l = 0; l <= count; ++l) {
                double d6 = d0 + (d1 - d0) * l / count;
                double d7 = d4 + (d5 - d4) * l / count;
                double d8 = d2 + (d3 - d2) * l / count;
                double d9 = rand.nextDouble() * count / 16.0D;
                double d10 = (MathHelper.sin(l * (float) Math.PI / count) + 1.0F) * d9 + 1.0D;
                double d11 = (MathHelper.sin(l * (float) Math.PI / count) + 1.0F) * d9 + 1.0D;
                for (int i = MathHelper.floor_double(d6 - d10 / 2.0D); i <= MathHelper.floor_double(d6 + d10 / 2.0D); ++i) {
                    double d12 = (i + 0.5D - d6) / (d10 / 2.0D);
                    if (d12 * d12 >= 1.0D) continue;
                    for (int j = MathHelper.floor_double(d7 - d11 / 2.0D); j <= MathHelper.floor_double(d7 + d11 / 2.0D); ++j) {
                        double d13 = (j + 0.5D - d7) / (d11 / 2.0D);
                        if (d12 * d12 + d13 * d13 >= 1.0D) continue;
                        for (int k = MathHelper.floor_double(d8 - d10 / 2.0D); k <= MathHelper.floor_double(d8 + d10 / 2.0D); ++k) {
                            double d14 = (k + 0.5D - d8) / (d10 / 2.0D);
                            if (d12 * d12 + d13 * d13 + d14 * d14 >= 1.0D) continue;
                            Block there = world.getBlock(i, j, k);
                            if (there != null && there.isReplaceableOreGen(world, i, j, k, target)) world.setBlock(i, j, k, ore, 0, 2);
                        }
                    }
                }
            }
            return true;
        });
    }

    /** Bedrock, deepslate, stone up to y 63 with granite, dirt and caves in it, air. */
    private static GenRegionForTests land(long seed) throws ReflectiveOperationException {
        var region = GenRegionForTests.modernHeights();
        var rand = new Random(seed);
        var at = new BlockPos.MutableBlockPos();
        for (int x = -16; x < 32; x++) {
            for (int z = -16; z < 32; z++) {
                for (int y = -64; y < 64; y++) {
                    int n = rand.nextInt(40);
                    var block = y < -64 + 1 + rand.nextInt(4) ? net.minecraft.world.level.block.Blocks.BEDROCK
                            : n == 0 ? net.minecraft.world.level.block.Blocks.AIR
                            : n == 1 ? net.minecraft.world.level.block.Blocks.DIRT
                            : n < 5 ? net.minecraft.world.level.block.Blocks.GRANITE
                            : y < 0 ? net.minecraft.world.level.block.Blocks.DEEPSLATE : net.minecraft.world.level.block.Blocks.STONE;
                    region.setBlock(at.set(x, y, z), block.defaultBlockState(), 2);
                }
            }
        }
        return region;
    }

    private record Result(List<Map<BlockPos, BlockState>> changed, List<Object> said, int asked) {
        int blocks() {
            Set<BlockPos> all = new HashSet<>();
            for (var one : changed) all.addAll(one.keySet());
            return all.size();
        }
    }

    /** The deep passes from the bottom up, then the normal pass, as in a chunk: what each changed and how it left the random. */
    private static Result run(long seed, Generator generator, Veins veins) throws ReflectiveOperationException {
        var region = land(seed);
        var world = new Asked(region);
        var changed = new ArrayList<Map<BlockPos, BlockState>>();
        var said = new ArrayList<Object>();
        int askedDeep = 0;
        for (int shift : new int[] {-64, -48, -32, -16, 0}) {
            var before = new HashMap<>(region.blocks);
            var rand = new Random(seed);
            if (shift != 0) World.mcc$enterShiftedPass(shift);
            else World.mcc$setOreMode(2);
            world.asked = 0;
            try {
                world.mcc$building("test", () -> generator.generate(world, rand, veins));
                said.add(World.mcc$takeDeepKept());
                said.add(World.mcc$takeDeepStructure());
            } finally {
                if (shift != 0) World.mcc$leaveDeepPass(); // the passes under way are counted
                World.mcc$setOreMode(0);
            }
            if (shift != 0) askedDeep += world.asked;
            said.add(rand.nextLong());
            var now = new HashMap<BlockPos, BlockState>();
            region.blocks.forEach((p, s) -> {
                if (before.get(p) != s) now.put(p, s);
            });
            changed.add(now);
        }
        return new Result(changed, said, askedDeep);
    }

    private static Result same(long seed, Generator generator) throws ReflectiveOperationException {
        Result old = run(seed, generator, VeinOfAnotherPassTest::looking), now = run(seed, generator, VeinOfAnotherPassTest::now);
        assertEquals(old.said(), now.said(), "random state and what the pass kept, seed " + seed);
        for (int i = 0; i < old.changed().size(); i++) assertEquals(old.changed().get(i), now.changed().get(i), "pass " + i + " of seed " + seed);
        assertTrue(old.blocks() > 0, "seed " + seed + " places something");
        assertTrue(now.asked() <= old.asked());
        return new Result(now.changed(), now.said(), old.asked() - now.asked());
    }

    /** Tagged and untagged ore, starting at any height, also at the floor and above the sea. */
    @Test
    void ordinaryVeins() throws ReflectiveOperationException {
        Set<Integer> passes = new HashSet<>();
        for (long seed = 1; seed <= 4; seed++) {
            var result = same(seed, (world, rand, veins) -> {
                Vein iron = veins.of(Blocks.iron_ore, 9, Blocks.stone), brick = veins.of(Blocks.brick_block, 14, Blocks.stone), gold = veins.of(Blocks.gold_block, 8, Blocks.dirt);
                for (int i = 0; i < 30; i++) {
                    iron.make(world, rand, rand.nextInt(16), rand.nextInt(72), rand.nextInt(16));
                    brick.make(world, rand, rand.nextInt(16), rand.nextInt(64), rand.nextInt(16));
                    gold.make(world, rand, rand.nextInt(16), rand.nextInt(64), rand.nextInt(16));
                }
            });
            assertTrue(result.asked() > 5000, "places left alone: " + result.asked());
            for (int i = 0; i < 5; i++) if (!result.changed().get(i).isEmpty()) passes.add(i);
        }
        assertEquals(Set.of(0, 1, 2, 3, 4), passes);
    }

    /** Large veins that lie in two and four chunks, and past the middle chunk's neighbours by the reach that is allowed for. */
    @Test
    void veinsAcrossChunkBorders() throws ReflectiveOperationException {
        for (long seed = 11; seed <= 13; seed++) {
            var result = same(seed, (world, rand, veins) -> {
                Vein iron = veins.of(Blocks.iron_ore, 33, Blocks.stone), brick = veins.of(Blocks.brick_block, 33, Blocks.stone);
                for (int i = 0; i < 24; i++) {
                    iron.make(world, rand, i % 2 == 0 ? 8 : 15, rand.nextInt(60), i % 3 == 0 ? 8 : rand.nextInt(16));
                    brick.make(world, rand, i % 2 == 0 ? -9 : -8, rand.nextInt(60), i % 3 == 0 ? -8 : rand.nextInt(16));
                }
            });
            assertTrue(result.asked() > 5000, "places left alone: " + result.asked());
            boolean east = false, west = false;
            for (var one : result.changed()) {
                for (var p : one.keySet()) {
                    east |= p.getX() >= 16;
                    west |= p.getX() < 0;
                }
            }
            assertTrue(east && west);
        }
    }

    private static final Generator MIXED = (world, rand, veins) -> {
        Vein iron = veins.of(Blocks.iron_ore, 9, Blocks.stone), brick = veins.of(Blocks.brick_block, 16, Blocks.stone);
        for (int i = 0; i < 40; i++) {
            int x = rand.nextInt(12), y = 6 + rand.nextInt(50), z = rand.nextInt(12);
            brick.make(world, rand, x, y, z);
            if (world.getBlock(x + 8, y, z + 8) == Blocks.stone) rand.nextInt(7);
            iron.make(world, rand, x + rand.nextInt(3), y, z);
            brick.make(world, rand, x + 1, y + 1, z + 1);
            if (i % 4 != 0) continue;
            int w = 1 + rand.nextInt(2);
            for (int dx = 0; dx <= w; dx++) {
                for (int dy = 0; dy <= w; dy++) {
                    for (int dz = 0; dz <= w; dz++) world.setBlock(x + 8 + dx, y + dy, z + 8 + dz, Blocks.air, 0, 2);
                }
            }
            if (world.isAirBlock(x + 8, y, z + 8)) rand.nextInt(3);
        }
    };

    /** Between its veins it reads the world, draws by what it finds and opens rooms, whose walls no deep pass may keep. */
    @Test
    void aGeneratorThatMixesVeinsWithOtherCode() throws ReflectiveOperationException {
        for (long seed = 21; seed <= 28; seed++) {
            var result = same(seed, MIXED);
            assertTrue(result.asked() > 0, "places left alone: " + result.asked());
        }
    }

    /** Whether the running pass makes the vein without asking for one block. */
    private static boolean left(Asked world, Block ore, int x, int y, int z) {
        world.asked = 0;
        assertTrue(new WorldGenMinable(ore, 9, Blocks.stone).generate(world, new Random(y), x, y, z));
        return world.asked == 0;
    }

    @Test
    void aVeinAtTheFloorOrPastTheRegionIsLookedAt() throws ReflectiveOperationException {
        var region = land(1); // a view does not hold its region
        var world = new Asked(region);
        World.mcc$enterShiftedPass(-64);
        boolean left = false;
        for (int y = 0; y < 60; y++) {
            assertFalse(left(world, Blocks.iron_ore, 20, y, 0), "it may reach past the region");
            boolean one = left(world, Blocks.iron_ore, 0, y, 0);
            if (y < 5) assertFalse(one, "bedrock at " + y);
            if (y > 9) assertFalse(left(world, Blocks.chest, 0, y, 0), "a tile entity");
            assertFalse(left(world, Blocks.air, 0, y, 0), "a cave");
            left |= one;
        }
        assertTrue(left);
        World.mcc$leaveDeepPass();
        World.mcc$setOreMode(2);
        for (int y = 0; y < 60; y++) assertFalse(left(world, Blocks.iron_ore, 0, y, 0), "the normal pass keeps what is no ore");
        java.lang.ref.Reference.reachabilityFence(region);
    }

    /** Untagged blocks may be the wall of a room: their places are asked for when the run is over, and only if it opened one. */
    @Test
    void veinsWithoutTheTagAreLookedAtOnlyForARoom() throws ReflectiveOperationException {
        for (boolean room : new boolean[] {false, true}) {
            var region = land(2);
            var world = new Asked(region);
            int[] left = new int[1];
            World.mcc$enterShiftedPass(-64);
            world.mcc$building("test", () -> {
                for (int y = 10; y < 60; y++) if (left(world, Blocks.brick_block, 0, y, 0)) left[0]++;
                if (room) {
                    for (int y = 30; y < 40; y++) world.setBlock(0, y, 0, Blocks.air, 0, 2);
                }
                world.asked = 0;
            });
            int atTheEnd = world.asked;
            World.mcc$leaveDeepPass();
            assertTrue(left[0] > 20, "veins of other passes: " + left[0]);
            assertEquals(room, atTheEnd > 0, "asked for at the end: " + atTheEnd);
            java.lang.ref.Reference.reachabilityFence(region);
        }
    }
}
