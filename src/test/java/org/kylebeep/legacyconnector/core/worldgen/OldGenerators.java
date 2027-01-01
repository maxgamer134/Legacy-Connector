package org.kylebeep.legacyconnector.core.worldgen;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Random;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GenRegionForTests;

/** The old game's generators that mods use, of both versions, in a land with everything they look for: for tests that compare what they make of the same calls. */
public final class OldGenerators {
    private OldGenerators() {}

    /** One call of {@code generate}. */
    public interface Call {
        boolean generate(Random random, int x, int y, int z);
    }

    /** The tags the generators ask for, bound until it is closed. */
    public static org.kylebeep.legacyconnector.TagsForTests tags() {
        return org.kylebeep.legacyconnector.TagsForTests.bind(BlockTags.STONE_ORE_REPLACEABLES, BlockTags.DEEPSLATE_ORE_REPLACEABLES, BlockTags.BASE_STONE_OVERWORLD, BlockTags.DIRT,
                BlockTags.SAND, BlockTags.LEAVES, BlockTags.DEAD_BUSH_MAY_PLACE_ON, BlockTags.FEATURES_CANNOT_REPLACE, BlockTags.LAVA_POOL_STONE_CANNOT_REPLACE,
                BlockTags.MUSHROOM_GROW_BLOCK, BlockTags.TERRACOTTA);
    }

    /** What a row of calls left behind. */
    public record Made(String digest, int changed, int yes, int failed) {}

    private static Map<BlockPos, BlockState> land;

    /** Stone with ores, dirt and holes in it, grass and sand on top, trees' leaves over it; from y -64 to about 70. */
    public static synchronized Map<BlockPos, BlockState> land() {
        if (land != null) return land;
        var made = new HashMap<BlockPos, BlockState>();
        var random = new Random(3);
        for (int x = -16; x < 32; x++) {
            for (int z = -16; z < 32; z++) {
                int top = 60 + (x + z) / 8;
                boolean sand = x + z > 24;
                for (int y = -64; y <= top; y++) {
                    int n = random.nextInt(30);
                    var rock = y == top ? sand ? Blocks.SAND : Blocks.GRASS_BLOCK : y > top - 3 ? sand ? Blocks.SAND : Blocks.DIRT : y < -62 ? Blocks.BEDROCK
                            : n == 0 ? Blocks.AIR : n == 1 ? Blocks.DIRT : n == 2 ? Blocks.GRANITE : n == 3 && y < 0 ? Blocks.TUFF : n == 4 ? Blocks.COAL_ORE
                            : n == 5 ? Blocks.GRAVEL : y < 0 ? Blocks.DEEPSLATE : Blocks.STONE;
                    made.put(new BlockPos(x, y, z), rock.defaultBlockState());
                }
                if (random.nextInt(12) == 0) made.put(new BlockPos(x, top + 5, z), Blocks.OAK_LEAVES.defaultBlockState());
            }
        }
        return land = made;
    }

    public static GenRegionForTests region() {
        return region(land());
    }

    /** A region in the middle of being made, with these blocks. */
    public static GenRegionForTests region(Map<BlockPos, BlockState> land) {
        try {
            var mild = net.minecraft.core.Holder.direct(new net.minecraft.world.level.biome.Biome.BiomeBuilder().hasPrecipitation(true).temperature(.8F).downfall(.5F)
                    .specialEffects(new net.minecraft.world.level.biome.BiomeSpecialEffects.Builder().fogColor(0).waterColor(0).waterFogColor(0).skyColor(0).build())
                    .mobSpawnSettings(net.minecraft.world.level.biome.MobSpawnSettings.EMPTY).generationSettings(net.minecraft.world.level.biome.BiomeGenerationSettings.EMPTY).build());
            var live = org.kylebeep.legacyconnector.BlocksLevel.of(Map.of()).withServer().dark(mild);
            // a worker's thread, not the server's: on that one a region counts as over, and its view writes into the live level
            Allocated.set(live.getServer(), net.minecraft.server.MinecraftServer.class, "serverThread", new Thread("a server that is not this thread"));
            // for the biome beside the chunk in the making
            live.generator = new net.minecraft.world.level.levelgen.FlatLevelSource(new net.minecraft.world.level.levelgen.flat.FlatLevelGeneratorSettings(
                    java.util.Optional.empty(), mild, java.util.List.of()));
            var region = GenRegionForTests.modernHeights().in(live);
            region.biome = mild;
            Allocated.set(region, net.minecraft.server.level.WorldGenRegion.class, "dimensionType", live.dimensionType());
            land.forEach((p, s) -> region.setBlock(p, s, 2));
            Allocated.set(region, net.minecraft.server.level.WorldGenRegion.class, "center", region.getChunk(0, 0));
            Allocated.set(region, net.minecraft.server.level.WorldGenRegion.class, "generatingStep",
                    net.minecraft.world.level.chunk.status.ChunkPyramid.GENERATION_PYRAMID.getStepTo(net.minecraft.world.level.chunk.status.ChunkStatus.FEATURES));
            return region;
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    static Function<GenRegionForTests, Call> old1710(legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenerator generator) {
        return region -> {
            var world = legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(region);
            return (random, x, y, z) -> generator.generate(world, random, x, y, z);
        };
    }

    static Function<GenRegionForTests, Call> old1122(legacyconnector.v1_12_2.net.minecraft.world.gen.feature.WorldGenerator generator) {
        return region -> {
            var world = org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(region);
            return (random, x, y, z) -> generator.generate(world, random, new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(x, y, z));
        };
    }

    /** Each generator by a name that tells the version, the class and what it was made with. */
    public static Map<String, Function<GenRegionForTests, Call>> all() {
        var all = new LinkedHashMap<String, Function<GenRegionForTests, Call>>();
        {
            var ores = legacyconnector.v1_7_10.net.minecraft.init.Blocks.iron_ore;
            all.put("1.7.10 ore 9", old1710(new legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenMinable(ores, 9)));
            all.put("1.7.10 ore 33 with metadata", old1710(new legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenMinable(
                    legacyconnector.v1_7_10.net.minecraft.init.Blocks.wool, 5, 33, legacyconnector.v1_7_10.net.minecraft.init.Blocks.stone)));
            all.put("1.7.10 ore 20 in dirt", old1710(new legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenMinable(
                    legacyconnector.v1_7_10.net.minecraft.init.Blocks.gold_block, 20, legacyconnector.v1_7_10.net.minecraft.init.Blocks.dirt)));
            var flowers = new legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenFlowers(legacyconnector.v1_7_10.net.minecraft.init.Blocks.yellow_flower);
            flowers.func_150550_a(legacyconnector.v1_7_10.net.minecraft.init.Blocks.red_flower, 3);
            all.put("1.7.10 flowers", old1710(flowers));
            all.put("1.7.10 mushrooms", old1710(new legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenFlowers(legacyconnector.v1_7_10.net.minecraft.init.Blocks.brown_mushroom)));
            all.put("1.7.10 dead bushes", old1710(new legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenDeadBush(legacyconnector.v1_7_10.net.minecraft.init.Blocks.deadbush)));
            all.put("1.7.10 grass", old1710(new legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenTallGrass(legacyconnector.v1_7_10.net.minecraft.init.Blocks.tallgrass, 1)));
            all.put("1.7.10 ferns", old1710(new legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenTallGrass(legacyconnector.v1_7_10.net.minecraft.init.Blocks.tallgrass, 2)));
            all.put("1.7.10 lake of water", old1710(new legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenLakes(legacyconnector.v1_7_10.net.minecraft.init.Blocks.water)));
            all.put("1.7.10 lake of lava", old1710(new legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenLakes(legacyconnector.v1_7_10.net.minecraft.init.Blocks.lava)));
            all.put("1.7.10 spring of water", old1710(new legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenLiquids(legacyconnector.v1_7_10.net.minecraft.init.Blocks.flowing_water)));
            all.put("1.7.10 spring of lava", old1710(new legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenLiquids(legacyconnector.v1_7_10.net.minecraft.init.Blocks.flowing_lava)));
            var lilacs = new legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenDoublePlant();
            lilacs.func_150548_a(1);
            all.put("1.7.10 double plants", old1710(lilacs));
            all.put("1.7.10 pumpkins", old1710(new legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenPumpkin()));
            all.put("1.7.10 well", old1710(new legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenDesertWells()));
            all.put("1.7.10 big oak", old1710(new legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenBigTree(false)));
        }
        all.put("1.12.2 ore 9", old1122(new legacyconnector.v1_12_2.net.minecraft.world.gen.feature.WorldGenMinable(
                legacyconnector.v1_12_2.net.minecraft.init.Blocks.IRON_ORE.getDefaultState(), 9)));
        all.put("1.12.2 ore 33", old1122(new legacyconnector.v1_12_2.net.minecraft.world.gen.feature.WorldGenMinable(
                legacyconnector.v1_12_2.net.minecraft.init.Blocks.GOLD_BLOCK.getDefaultState(), 33)));
        all.put("1.12.2 ore 20 in dirt", old1122(new legacyconnector.v1_12_2.net.minecraft.world.gen.feature.WorldGenMinable(
                legacyconnector.v1_12_2.net.minecraft.init.Blocks.GOLD_BLOCK.getDefaultState(), 20, state -> state.getBlock() == legacyconnector.v1_12_2.net.minecraft.init.Blocks.DIRT)));
        all.put("1.12.2 flowers", old1122(new legacyconnector.v1_12_2.net.minecraft.world.gen.feature.WorldGenFlowers(
                (legacyconnector.v1_12_2.net.minecraft.block.BlockFlower) legacyconnector.v1_12_2.net.minecraft.init.Blocks.YELLOW_FLOWER,
                legacyconnector.v1_12_2.net.minecraft.block.BlockFlower.EnumFlowerType.DANDELION)));
        all.put("1.12.2 mushrooms", old1122(new legacyconnector.v1_12_2.net.minecraft.world.gen.feature.WorldGenBush(
                (legacyconnector.v1_12_2.net.minecraft.block.BlockBush) legacyconnector.v1_12_2.net.minecraft.init.Blocks.BROWN_MUSHROOM)));
        all.put("1.12.2 dead bushes", old1122(new legacyconnector.v1_12_2.net.minecraft.world.gen.feature.WorldGenDeadBush()));
        all.put("1.12.2 grass", old1122(new legacyconnector.v1_12_2.net.minecraft.world.gen.feature.WorldGenTallGrass()));
        all.put("1.12.2 ferns", old1122(new legacyconnector.v1_12_2.net.minecraft.world.gen.feature.WorldGenTallGrass().mcc$setType("FERN")));
        all.put("1.12.2 lake of water", old1122(new legacyconnector.v1_12_2.net.minecraft.world.gen.feature.WorldGenLakes(legacyconnector.v1_12_2.net.minecraft.init.Blocks.WATER)));
        all.put("1.12.2 lake of lava", old1122(new legacyconnector.v1_12_2.net.minecraft.world.gen.feature.WorldGenLakes(legacyconnector.v1_12_2.net.minecraft.init.Blocks.LAVA)));
        all.put("1.12.2 spring of water", old1122(new legacyconnector.v1_12_2.net.minecraft.world.gen.feature.WorldGenLiquids(legacyconnector.v1_12_2.net.minecraft.init.Blocks.FLOWING_WATER)));
        all.put("1.12.2 spring of lava", old1122(new legacyconnector.v1_12_2.net.minecraft.world.gen.feature.WorldGenLiquids(legacyconnector.v1_12_2.net.minecraft.init.Blocks.FLOWING_LAVA)));
        var lilacs = new legacyconnector.v1_12_2.net.minecraft.world.gen.feature.WorldGenDoublePlant();
        lilacs.setPlantType(legacyconnector.v1_12_2.net.minecraft.block.BlockDoublePlant.EnumPlantType.SYRINGA);
        all.put("1.12.2 double plants", old1122(lilacs));
        all.put("1.12.2 pumpkins", old1122(new legacyconnector.v1_12_2.net.minecraft.world.gen.feature.WorldGenPumpkin()));
        all.put("1.12.2 well", old1122(new legacyconnector.v1_12_2.net.minecraft.world.gen.feature.WorldGenDesertWells()));
        all.put("1.12.2 big oak", old1122(new legacyconnector.v1_12_2.net.minecraft.world.gen.feature.WorldGenBigTree(false)));
        return all;
    }

    /** The words the ticks of fluids had when the digests were recorded. */
    private static java.util.List<String> asRecorded(java.util.List<String> ticks) {
        return ticks.stream().map(t -> t.replaceFirst("^(\\S+ \\S+ \\S+) ((?:flowing_)?(?:water|lava)) ", "$1 fluid minecraft:$2 ")).toList();
    }

    /** 600 calls all over the land, one after the other in the same region: every answer, every next random number, every block and every tick asked for goes into the digest. */
    public static Made run(Function<GenRegionForTests, Call> generator) {
        OreSpread.reset();
        var region = region();
        var call = generator.apply(region);
        long hash = 17;
        int yes = 0, failed = 0;
        for (int seed = 0; seed < 600; seed++) {
            var random = new Random(seed * 7919L);
            int x = random.nextInt(16), z = random.nextInt(16), y = seed % 2 == 0 ? 56 + random.nextInt(24) : random.nextInt(56);
            int said;
            try {
                said = call.generate(random, x, y, z) ? 1 : 0;
                yes += said;
            } catch (RuntimeException e) {
                said = 2;
                if (failed++ == 0) System.out.println("OLDGEN failure " + e + " " + java.util.Arrays.stream(e.getStackTrace()).limit(7).toList());
            }
            hash = hash * 31 + said;
            hash = hash * 31 + random.nextLong();
        }
        long blocks = 0;
        int changed = 0;
        for (var e : region.blocks.entrySet()) {
            var p = e.getKey();
            blocks += (p.asLong() * 0x9E3779B97F4A7C15L ^ e.getValue().toString().hashCode()) * 0xC2B2AE3D27D4EB4FL;
            if (land().getOrDefault(p, Blocks.AIR.defaultBlockState()) != e.getValue()) changed++;
        }
        return new Made(Long.toHexString(hash) + " " + Long.toHexString(blocks) + " " + Integer.toHexString(asRecorded(region.ticks).hashCode()), changed, yes, failed);
    }
}
