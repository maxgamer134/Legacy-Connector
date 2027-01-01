package org.kylebeep.legacyconnector.core.worldgen;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.IntFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.GenRegionForTests;
import org.kylebeep.legacyconnector.TagsForTests;

/**
 * The old game's plant generators, called by a mod, leave the plants the original classes leave: the same places, the same answers and the same random numbers
 * afterwards. What the originals did is in {@code legacyconnector/plant-generators}.
 */
class PlantGeneratorsTest {
    private static TagsForTests tags;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        tags = OldGenerators.tags();
    }

    @AfterAll
    static void untag() {
        tags.close();
    }

    private interface Reader {
        int block(int x, int y, int z);
    }

    private static final class Ours implements PlantGenerators.Game {
        final GenRegionForTests region;
        final Map<BlockPos, BlockState> start;
        final OldGenerators.Call call;
        final Reader reader;
        final int plant;

        Ours(String name, Map<BlockPos, BlockState> start, java.util.function.Function<GenRegionForTests, OldGenerators.Call> generator, java.util.function.Function<GenRegionForTests, Reader> reader) {
            this.start = start;
            plant = PlantGenerators.id(name) << 4;
            region = OldGenerators.region(start);
            // the originals were asked in a land without light, where a mushroom stands on every full block; GroundRulesTest asks in the light too
            if (plant == 39 << 4 || plant == 40 << 4) region.unlit();
            call = generator.apply(region);
            this.reader = reader.apply(region);
        }

        @Override
        public boolean generate(Random random, int x, int y, int z) {
            return call.generate(random, x, y, z);
        }

        @Override
        public List<int[]> changed() {
            var changed = new ArrayList<int[]>();
            region.blocks.forEach((p, state) -> {
                if (start.getOrDefault(p, Blocks.AIR.defaultBlockState()) != state) changed.add(new int[] {p.getX(), p.getY(), p.getZ(), block(p, state)});
            });
            return changed;
        }

        /** The old shrub (31:0) and the old dead bush (32) are one block today, which is the one that was to be placed. */
        private int block(BlockPos p, BlockState state) {
            if (state.is(Blocks.DEAD_BUSH) && (plant == 31 << 4 || plant == 32 << 4)) return plant;
            return reader.block(p.getX(), p.getY(), p.getZ());
        }
    }

    private static Map<BlockPos, BlockState> land(IntFunction<BlockState> modern) {
        var land = new HashMap<BlockPos, BlockState>();
        for (int x = PlantGenerators.FROM; x < PlantGenerators.TO; x++) for (int z = PlantGenerators.FROM; z < PlantGenerators.TO; z++) for (int y = PlantGenerators.LOW; y < PlantGenerators.HIGH; y++) {
            int block = PlantGenerators.land(x, y, z);
            if (block != 0) land.put(new BlockPos(x, y, z), modern.apply(block));
        }
        return land;
    }

    private static void compare(String version, Map<BlockPos, BlockState> land, java.util.function.Function<String, java.util.function.Function<GenRegionForTests, OldGenerators.Call>> make,
            java.util.function.Function<GenRegionForTests, Reader> reader) throws IOException {
        Map<String, List<PlantGenerators.Call>> then;
        try (var in = PlantGeneratorsTest.class.getResourceAsStream("/legacyconnector/plant-generators/" + version + ".txt")) {
            then = PlantGenerators.read(new String(in.readAllBytes(), StandardCharsets.UTF_8).lines().toList());
        }
        assertEquals(PlantGenerators.names(), List.copyOf(then.keySet()));
        var probe = new Ours("grass 31:1", land, make.apply("grass 31:1"), reader);
        land.keySet().forEach(p -> assertEquals(PlantGenerators.land(p.getX(), p.getY(), p.getZ()), probe.reader.block(p.getX(), p.getY(), p.getZ()), "the land is the original's at " + p));
        var wrong = new ArrayList<String>();
        for (String name : then.keySet()) {
            var original = then.get(name);
            List<PlantGenerators.Call> now;
            String error = "";
            try {
                now = PlantGenerators.run(new Ours(name, land, make.apply(name), reader));
            } catch (RuntimeException e) {
                now = List.of();
                error = " " + e + " " + List.of(e.getStackTrace()).subList(0, 4);
            }
            int lands = 0, numbers = 0, first = -1;
            for (int i = 0; i < original.size(); i++) {
                var o = original.get(i);
                var n = i < now.size() ? now.get(i) : null;
                boolean land1 = n == null || o.yes() != n.yes() || o.blocks() != n.blocks() || o.sum() != n.sum(), number = n == null || o.next() != n.next();
                if (land1) lands++;
                if (number) numbers++;
                if ((land1 || number) && first < 0) first = i;
            }
            System.out.println("PLANTS " + version + " " + name + ": original " + original.getLast().blocks() + " blocks, now " + (now.isEmpty() ? "none" : now.getLast().blocks()) + "; of " + original.size()
                    + " calls land or answer other in " + lands + ", next number other in " + numbers + (first < 0 ? "" : ", first with seed " + PlantGenerators.seed(first) + ": original "
                    + original.get(first).blocks() + ", now " + (now.isEmpty() ? "none" : now.get(first).blocks())) + error);
            if (first >= 0) wrong.add(name);
        }
        assertEquals(List.of(), wrong);
    }

    @Test
    void asTheOriginal1710() throws IOException {
        compare("1.7.10", land(b -> org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge.toModern(legacyconnector.v1_7_10.net.minecraft.block.Block.getBlockById(b >> 4), b & 15)),
                name -> OldGenerators.old1710(old1710(PlantGenerators.id(name), PlantGenerators.meta(name))), region -> {
                    var world = legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(region);
                    return (x, y, z) -> legacyconnector.v1_7_10.net.minecraft.block.Block.getIdFromBlock(world.getBlock(x, y, z)) << 4 | world.getBlockMetadata(x, y, z);
                });
    }

    @Test
    void asTheOriginal1122() throws IOException {
        compare("1.12.2", land(b -> org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122.toModern(legacyconnector.v1_12_2.net.minecraft.block.Block.getBlockById(b >> 4).getStateFromMeta(b & 15))),
                name -> OldGenerators.old1122(old1122(PlantGenerators.id(name), PlantGenerators.meta(name))), region -> {
                    var world = org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(region);
                    return (x, y, z) -> {
                        var state = world.getBlockState(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(x, y, z));
                        return legacyconnector.v1_12_2.net.minecraft.block.Block.getIdFromBlock(state.getBlock()) << 4 | state.getBlock().getMetaFromState(state);
                    };
                });
    }

    private static legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenerator old1710(int id, int meta) {
        var block = legacyconnector.v1_7_10.net.minecraft.block.Block.getBlockById(id);
        switch (id) {
            case 37, 38, 39, 40 -> {
                var flowers = new legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenFlowers(block);
                flowers.func_150550_a(block, meta);
                return flowers;
            }
            case 31 -> { return new legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenTallGrass(block, meta); }
            case 32 -> { return new legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenDeadBush(block); }
            case 111 -> { return new legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenWaterlily(); }
            case 83 -> { return new legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenReed(); }
            case 81 -> { return new legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenCactus(); }
            case 86 -> { return new legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenPumpkin(); }
            case 103 -> { return new legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenMelon(); }
            case 106 -> { return new legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenVines(); }
            default -> {
                var plants = new legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenDoublePlant();
                plants.func_150548_a(meta);
                return plants;
            }
        }
    }

    private static legacyconnector.v1_12_2.net.minecraft.world.gen.feature.WorldGenerator old1122(int id, int meta) {
        switch (id) {
            case 37 -> { return new legacyconnector.v1_12_2.net.minecraft.world.gen.feature.WorldGenFlowers(legacyconnector.v1_12_2.net.minecraft.init.Blocks.YELLOW_FLOWER,
                    legacyconnector.v1_12_2.net.minecraft.block.BlockFlower.EnumFlowerType.DANDELION); }
            case 38 -> { return new legacyconnector.v1_12_2.net.minecraft.world.gen.feature.WorldGenFlowers(legacyconnector.v1_12_2.net.minecraft.init.Blocks.RED_FLOWER,
                    legacyconnector.v1_12_2.net.minecraft.block.BlockFlower.EnumFlowerType.getType(legacyconnector.v1_12_2.net.minecraft.block.BlockFlower.EnumFlowerColor.RED, meta)); }
            case 39 -> { return new legacyconnector.v1_12_2.net.minecraft.world.gen.feature.WorldGenBush(legacyconnector.v1_12_2.net.minecraft.init.Blocks.BROWN_MUSHROOM); }
            case 40 -> { return new legacyconnector.v1_12_2.net.minecraft.world.gen.feature.WorldGenBush(legacyconnector.v1_12_2.net.minecraft.init.Blocks.RED_MUSHROOM); }
            case 31 -> { return new legacyconnector.v1_12_2.net.minecraft.world.gen.feature.WorldGenTallGrass(legacyconnector.v1_12_2.net.minecraft.block.BlockTallGrass.EnumType.byMetadata(meta)); }
            case 32 -> { return new legacyconnector.v1_12_2.net.minecraft.world.gen.feature.WorldGenDeadBush(); }
            case 111 -> { return new legacyconnector.v1_12_2.net.minecraft.world.gen.feature.WorldGenWaterlily(); }
            case 83 -> { return new legacyconnector.v1_12_2.net.minecraft.world.gen.feature.WorldGenReed(); }
            case 81 -> { return new legacyconnector.v1_12_2.net.minecraft.world.gen.feature.WorldGenCactus(); }
            case 86 -> { return new legacyconnector.v1_12_2.net.minecraft.world.gen.feature.WorldGenPumpkin(); }
            case 103 -> { return new legacyconnector.v1_12_2.net.minecraft.world.gen.feature.WorldGenMelon(); }
            case 106 -> { return new legacyconnector.v1_12_2.net.minecraft.world.gen.feature.WorldGenVines(); }
            default -> {
                var plants = new legacyconnector.v1_12_2.net.minecraft.world.gen.feature.WorldGenDoublePlant();
                plants.setPlantType(legacyconnector.v1_12_2.net.minecraft.block.BlockDoublePlant.EnumPlantType.byMetadata(meta));
                return plants;
            }
        }
    }
}
