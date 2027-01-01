package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeSet;
import legacyconnector.v1_7_10.net.minecraft.util.MathHelper;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenMinable;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.Tags;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.GenRegionForTests;
import org.kylebeep.legacyconnector.core.worldgen.OreSpread;

/** A vein that belongs to another height is settled as a whole, and the land, the notes and the numbers drawn are those of the block by block way. */
class VeinOfOtherHeight1710Test {
    private static final int[] SHIFTS = {-64, -48, -32, -16};
    private static final Map<Block, List<net.minecraft.tags.TagKey<Block>>> BEFORE = new HashMap<>();
    private static Map<BlockPos, BlockState> land;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        land = new HashMap<>();
        var random = new Random(11);
        for (int x = -16; x < 32; x++) {
            for (int z = -16; z < 32; z++) {
                for (int y = -64; y < 70; y++) {
                    int n = random.nextInt(40);
                    Block b = y < -64 + random.nextInt(5) + 1 ? Blocks.BEDROCK : n == 0 ? Blocks.AIR : n == 1 ? Blocks.DIRT : n == 2 ? Blocks.GRANITE : n < 6 ? Blocks.COAL_ORE : y < 0 ? Blocks.DEEPSLATE : Blocks.STONE;
                    land.put(new BlockPos(x, y, z), b.defaultBlockState());
                }
            }
        }
        for (Block rock : new Block[] {Blocks.STONE, Blocks.DEEPSLATE, Blocks.GRANITE}) bind(rock, List.of(BlockTags.BASE_STONE_OVERWORLD));
        bind(Blocks.IRON_ORE, List.of(Tags.Blocks.ORES));
        bind(Blocks.COAL_ORE, List.of(Tags.Blocks.ORES));
        OresGivingWay1710.forget();
    }

    @org.junit.jupiter.api.AfterAll
    static void unbind() {
        BEFORE.forEach((block, tags) -> bindNow(block, tags));
        land = null;
    }

    @AfterEach
    void leave() {
        OreSpread.reset();
        OresGivingWay1710.forget();
    }

    private static void bind(Block block, List<net.minecraft.tags.TagKey<Block>> tags) {
        BEFORE.putIfAbsent(block, block.builtInRegistryHolder().tags().toList());
        bindNow(block, tags);
    }

    private static void bindNow(Block block, List<net.minecraft.tags.TagKey<Block>> tags) {
        try {
            var m = net.minecraft.core.Holder.Reference.class.getDeclaredMethod("bindTags", java.util.Collection.class);
            m.setAccessible(true);
            m.invoke(block.builtInRegistryHolder(), tags);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private interface Vein {
        void make(World world, Random random, int x, int y, int z);
    }

    /** 1.7.10's WorldGenMinable.generate, every block through World.getBlock and World.setBlock. */
    private static Vein plain(legacyconnector.v1_7_10.net.minecraft.block.Block ore, int size, legacyconnector.v1_7_10.net.minecraft.block.Block stone) {
        return (world, rand, x, y, z) -> OreSpread.vein(x, y, z, () -> {
            float f = rand.nextFloat() * (float) Math.PI;
            double d0 = x + 8 + MathHelper.sin(f) * size / 8.0F, d1 = x + 8 - MathHelper.sin(f) * size / 8.0F;
            double d2 = z + 8 + MathHelper.cos(f) * size / 8.0F, d3 = z + 8 - MathHelper.cos(f) * size / 8.0F;
            double d4 = y + rand.nextInt(3) - 2, d5 = y + rand.nextInt(3) - 2;
            for (int l = 0; l <= size; ++l) {
                double mx = d0 + (d1 - d0) * l / size, my = d4 + (d5 - d4) * l / size, mz = d2 + (d3 - d2) * l / size;
                double w = (MathHelper.sin(l * (float) Math.PI / size) + 1.0F) * (rand.nextDouble() * size / 16.0D) + 1.0D;
                for (int i = MathHelper.floor_double(mx - w / 2); i <= MathHelper.floor_double(mx + w / 2); ++i) {
                    double a = (i + 0.5D - mx) / (w / 2);
                    for (int j = MathHelper.floor_double(my - w / 2); j <= MathHelper.floor_double(my + w / 2); ++j) {
                        double b = (j + 0.5D - my) / (w / 2);
                        for (int k = MathHelper.floor_double(mz - w / 2); k <= MathHelper.floor_double(mz + w / 2); ++k) {
                            double c = (k + 0.5D - mz) / (w / 2);
                            if (a * a + b * b + c * c < 1.0D && world.getBlock(i, j, k).isReplaceableOreGen(world, i, j, k, stone)) world.setBlock(i, j, k, ore, 0, 2);
                        }
                    }
                }
            }
            return true;
        });
    }

    /** One generator run of a deep pass: what it changed, what it kept and the number the next generator would draw. */
    private static List<Object> run(Vein vein, int shift, long seed, boolean rooms) throws ReflectiveOperationException {
        var region = GenRegionForTests.modernHeights();
        region.blocks = new HashMap<>(land);
        World world = World.mcc$wrap(region);
        var random = new Random(seed);
        World.mcc$takeDeepKept();
        World.mcc$enterShiftedPass(shift);
        try {
            world.mcc$building("test", () -> {
                for (int i = 0; i < 60; i++) {
                    int x = random.nextInt(16), y = random.nextInt(80), z = random.nextInt(16);
                    vein.make(world, random, x, y, z);
                    if (rooms && i % 4 == 0) world.setBlock(x + 8, y, z + 8, legacyconnector.v1_7_10.net.minecraft.init.Blocks.air, 0, 2);
                }
            });
        } finally {
            World.mcc$leaveDeepPass();
        }
        var changed = new TreeSet<String>();
        region.blocks.forEach((p, s) -> {
            if (land.get(p) != s) changed.add(p.toShortString() + " " + s);
        });
        List<Object> out = new ArrayList<>();
        out.add(changed);
        out.add(String.valueOf(World.mcc$takeDeepKept()));
        out.add(random.nextLong());
        return out;
    }

    private static void sameLand(legacyconnector.v1_7_10.net.minecraft.block.Block ore) throws ReflectiveOperationException {
        sameLand(ore, legacyconnector.v1_7_10.net.minecraft.init.Blocks.stone, 1000);
    }

    private static void sameLand(legacyconnector.v1_7_10.net.minecraft.block.Block ore, legacyconnector.v1_7_10.net.minecraft.block.Block target, int least) throws ReflectiveOperationException {
        int kept = 0;
        for (int size : new int[] {1, 8, 33}) {
            var game = new WorldGenMinable(ore, size, target);
            for (int shift : SHIFTS) {
                for (boolean rooms : new boolean[] {false, true}) {
                    var expected = run(plain(ore, size, target), shift, size * 31L + shift, rooms);
                    assertEquals(expected, run(game::generate, shift, size * 31L + shift, rooms), "size " + size + ", pass at " + shift + ", rooms " + rooms);
                    kept += ((TreeSet<?>) expected.get(0)).size();
                }
            }
        }
        assertTrue(kept > least, "the passes keep ores at all: " + kept);
    }

    @Test
    void aTaggedOre() throws ReflectiveOperationException {
        sameLand(legacyconnector.v1_7_10.net.minecraft.init.Blocks.iron_ore);
    }

    /** It may be the wall of a room the same run opens: what is refused counts for that too. */
    @Test
    void aBlockWithoutTheTag() throws ReflectiveOperationException {
        sameLand(legacyconnector.v1_7_10.net.minecraft.init.Blocks.gold_block);
    }

    /** An ore of a class with tile entities (1.7.10's BlockContainer) that has one from metadata 8 on. */
    private static legacyconnector.v1_7_10.net.minecraft.block.Block oreOfATileClass() {
        var ore = new legacyconnector.v1_7_10.net.minecraft.block.BlockContainer(legacyconnector.v1_7_10.net.minecraft.block.material.Material.rock) {
            @Override
            public boolean hasTileEntity(int metadata) {
                return metadata >= 8;
            }

            @Override
            public legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity createNewTileEntity(World world, int metadata) {
                return null;
            }
        };
        ((net.minecraft.core.MappedRegistry<?>) net.minecraft.core.registries.BuiltInRegistries.BLOCK).unfreeze();
        ore.mcc$modern = org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter.create(ore).block();
        assertTrue(BlockBridge.toModern(ore, 0).hasBlockEntity(), "its class has tile entities");
        return ore;
    }

    @Test
    void anOreWhoseClassHasTileEntities() throws ReflectiveOperationException {
        var ore = oreOfATileClass();
        sameLand(ore);
        bind(ore.mcc$modern, List.of(Tags.Blocks.ORES));
        sameLand(ore);
    }

    @Test
    void onlyTheMetadataWithATileEntityIsABuildingsPiece() {
        var ore = oreOfATileClass();
        BlockState without = BlockBridge.toModern(ore, 0), with = BlockBridge.toModern(ore, 8), stone = Blocks.STONE.defaultBlockState();
        assertTrue(org.kylebeep.legacyconnector.core.worldgen.StructureWalls.veinOrWall(without, stone));
        assertEquals(false, org.kylebeep.legacyconnector.core.worldgen.StructureWalls.veinOrWall(with, stone));
        bind(ore.mcc$modern, List.of(Tags.Blocks.ORES));
        assertTrue(OreSpread.swapsOre(Blocks.COAL_ORE.defaultBlockState(), without));
        assertEquals(false, OreSpread.swapsOre(Blocks.COAL_ORE.defaultBlockState(), with));
    }

    /** A mod's ore whose class lets a vein take its place; the passes that refuse the vein may keep such a swap. */
    @Test
    @SuppressWarnings("unchecked")
    void anOreThatGivesWay() throws ReflectiveOperationException {
        var f = BlockBridge.class.getDeclaredField("MODERN_WRAPPERS");
        f.setAccessible(true);
        var wrappers = (Map<Block, legacyconnector.v1_7_10.net.minecraft.block.Block>) f.get(null);
        var coal = BlockBridge.legacyBlock(Blocks.COAL_ORE.defaultBlockState());
        wrappers.put(Blocks.COAL_ORE, new legacyconnector.v1_7_10.net.minecraft.block.Block(legacyconnector.v1_7_10.net.minecraft.block.material.Material.rock) {
            @Override
            public boolean isReplaceableOreGen(World world, int x, int y, int z, legacyconnector.v1_7_10.net.minecraft.block.Block target) {
                return true;
            }
        });
        OresGivingWay1710.forget();
        try {
            assertTrue(OresGivingWay1710.any());
            var iron = legacyconnector.v1_7_10.net.minecraft.init.Blocks.iron_ore;
            sameLand(iron);
            int swapped = 0;
            for (Object at : (TreeSet<?>) run(plain(iron, 8, legacyconnector.v1_7_10.net.minecraft.init.Blocks.stone), -64, 5, false).get(0)) {
                String[] p = at.toString().substring(0, at.toString().indexOf(" Block{")).split(", ");
                if (land.get(new BlockPos(Integer.parseInt(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2]))).is(Blocks.COAL_ORE)) swapped++;
            }
            assertTrue(swapped > 0, "veins take the place of the other ore");
        } finally {
            wrappers.put(Blocks.COAL_ORE, coal);
            OresGivingWay1710.forget();
        }
        org.junit.jupiter.api.Assertions.assertFalse(OresGivingWay1710.any());
    }

    /** A generator that only looks for one ore and puts another in its place lays no vein: each of its blocks is asked for itself. */
    @Test
    void oreInThePlaceOfOre() throws ReflectiveOperationException {
        sameLand(legacyconnector.v1_7_10.net.minecraft.init.Blocks.iron_ore, legacyconnector.v1_7_10.net.minecraft.init.Blocks.coal_ore, 100);
    }

    /** One that a data pack lists with the rock. */
    @Test
    void anOreOfTheRocksTag() {
        bindNow(Blocks.COAL_ORE, List.of(Tags.Blocks.ORES, BlockTags.STONE_ORE_REPLACEABLES));
        OresGivingWay1710.forget();
        try {
            assertTrue(OresGivingWay1710.any());
        } finally {
            bindNow(Blocks.COAL_ORE, List.of(Tags.Blocks.ORES));
        }
    }

    /** With the land: a vein above the ground belongs to no deep pass. */
    private static World overLand() throws ReflectiveOperationException {
        var region = GenRegionForTests.modernHeights();
        region.blocks = new HashMap<>(land);
        return World.mcc$wrap(region);
    }

    /** Above the ground a vein stays at its own height, so every deep pass leaves it out. */
    @Test
    void aVeinAboveTheGroundIsInNoDeepPass() throws ReflectiveOperationException {
        World world = World.mcc$wrap(GenRegionForTests.modernHeights());
        var ore = legacyconnector.v1_7_10.net.minecraft.init.Blocks.iron_ore;
        for (int shift : SHIFTS) {
            World.mcc$enterShiftedPass(shift);
            try {
                assertEquals(World.MCC_NOTHING, (int) OreSpread.vein(3, 30, 3, () -> world.mcc$vein(ore, 0, legacyconnector.v1_7_10.net.minecraft.init.Blocks.stone, 7, 26, 7, 15, 15)));
            } finally {
                World.mcc$leaveDeepPass();
            }
        }
    }

    @Test
    void onlyTheVeinsOfThisHeightAreWritten() throws ReflectiveOperationException {
        World world = overLand();
        var ore = legacyconnector.v1_7_10.net.minecraft.init.Blocks.iron_ore;
        int written = 0, veins = 0;
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                int y = 12 + (x + z) % 30, at = x, along = z;
                veins++;
                int here = 0;
                for (int shift : SHIFTS) {
                    World.mcc$enterShiftedPass(shift);
                    try {
                        if (OreSpread.vein(at, y, along, () -> world.mcc$vein(ore, 0, legacyconnector.v1_7_10.net.minecraft.init.Blocks.stone, at + 4, y - 4, along + 4, at + 12, along + 12)) == World.MCC_WRITES) here++;
                    } finally {
                        World.mcc$leaveDeepPass();
                    }
                }
                assertTrue(here <= 1, "one height at most, not " + here);
                written += here;
                assertEquals(World.MCC_WRITES, OreSpread.vein(at, y, along, () -> world.mcc$vein(ore, 0, legacyconnector.v1_7_10.net.minecraft.init.Blocks.stone, at + 4, y - 4, along + 4, at + 12, along + 12)), "the normal pass writes");
            }
        }
        assertTrue(written > veins / 2 && written < veins, written + " of " + veins);
    }

    /** At the floor of the world and past the region every block is asked for itself. */
    @Test
    void theEdgesAreWrittenBlockByBlock() throws ReflectiveOperationException {
        World world = overLand();
        var ore = legacyconnector.v1_7_10.net.minecraft.init.Blocks.iron_ore;
        World.mcc$enterShiftedPass(-64);
        try {
            int x = 0;
            while (OreSpread.decide(x, 9, 0, 4) == 4) x++;
            int at = x;
            assertEquals(World.MCC_NOTHING, (int) OreSpread.vein(at, 9, 0, () -> world.mcc$vein(ore, 0, legacyconnector.v1_7_10.net.minecraft.init.Blocks.stone, 4, 5, 4, 12, 12)));
            assertEquals(World.MCC_WRITES, (int) OreSpread.vein(at, 9, 0, () -> world.mcc$vein(ore, 0, legacyconnector.v1_7_10.net.minecraft.init.Blocks.stone, 4, 4, 4, 12, 12)), "over the bedrock");
            assertEquals(World.MCC_NOTHING, (int) OreSpread.vein(at, 9, 0, () -> world.mcc$vein(ore, 0, legacyconnector.v1_7_10.net.minecraft.init.Blocks.stone, -16, 5, -16, 31, 31)));
            assertEquals(World.MCC_WRITES, (int) OreSpread.vein(at, 9, 0, () -> world.mcc$vein(ore, 0, legacyconnector.v1_7_10.net.minecraft.init.Blocks.stone, -17, 5, 4, 12, 12)), "west of the region");
            assertEquals(World.MCC_WRITES, (int) OreSpread.vein(at, 9, 0, () -> world.mcc$vein(ore, 0, legacyconnector.v1_7_10.net.minecraft.init.Blocks.stone, 4, 5, 4, 12, 32)), "south of the region");
        } finally {
            World.mcc$leaveDeepPass();
        }
    }
}
