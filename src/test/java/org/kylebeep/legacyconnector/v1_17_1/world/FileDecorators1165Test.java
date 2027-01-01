package org.kylebeep.legacyconnector.v1_17_1.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.MapCodec;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.placement.PlacementModifier;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.loader.resource.DataConverter1201;
import org.kylebeep.legacyconnector.v1_15_2.migrate.Placements1152;

/**
 * 1.16.5's decorators as a data pack writes them and as code makes them, both against the formulas of 1.16.5's classes (written from their bytecode):
 * all three draw from the same random numbers, so every position has to be the same.
 */
class FileDecorators1165Test {
    private static final BlockPos CHUNK = new BlockPos(-48, 70, 160);
    private static final int SEEDS = 400;

    @BeforeAll
    static void boot() {
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private interface Old {
        void place(Random r, List<BlockPos> out);
    }

    /**
     * The layer's own modifiers by type name (they are registered when the game starts, which a unit test does not). Made on first use: a static field of
     * the test class itself is filled before {@link #boot}, and the game's registries refuse to load then.
     */
    private static final class Own {
        static final Map<String, MapCodec<? extends PlacementModifier>> BY_TYPE = Map.of(
                "legacyconnector:count_extra_1165", Placements1171.CountExtra.CODEC,
                "legacyconnector:nested_count_1165", Placements1171.NestedCount.CODEC,
                "legacyconnector:probability_1171", Placements1171.ProbabilityFilter.CODEC,
                "legacyconnector:dark_oak_spots_1152", MapCodec.unit(() -> Placements1152.DarkOakSpots.INSTANCE));
    }

    private static List<PlacementModifier> file(String type, String config) {
        List<PlacementModifier> out = new ArrayList<>();
        String json = DataConverter1201.configuredDecorator1165("{\"type\": \"minecraft:" + type + "\", \"config\": " + config + "}");
        for (JsonElement e : JsonParser.parseString(json).getAsJsonArray()) {
            MapCodec<? extends PlacementModifier> own = Own.BY_TYPE.get(((JsonObject) e).get("type").getAsString());
            out.add(own != null ? own.codec().parse(JsonOps.INSTANCE, e).getOrThrow() : PlacementModifier.CODEC.parse(JsonOps.INSTANCE, e).getOrThrow());
        }
        return out;
    }

    private static void same(String what, List<PlacementModifier> modifiers, Old old) {
        int found = 0;
        for (long n = 0; n < SEEDS; n++) {
            long seed = n * 0x9E3779B97F4A7C15L; // the first number of small seeds is always about 0.73
            List<BlockPos> then = new ArrayList<>();
            old.place(new Random(seed), then);
            RandomSource random = new LegacyRandomSource(seed);
            Stream<BlockPos> ours = Stream.of(CHUNK);
            // one modifier after the other for each position, as a placed feature runs them
            for (PlacementModifier m : modifiers) ours = ours.flatMap(p -> m.getPositions(null, random, p));
            assertEquals(then, ours.toList(), what + ", seed " + seed);
            found += then.size();
        }
        assertTrue(found > 0, what);
    }

    private static <C extends DecoratorConfiguration1171> void same(String type, String config, FeatureDecorator1171<C> decorator, C made, Old old) {
        same(type + " of a file", file(type, config), old);
        same(type + " of code", decorator.configured(made).modifiers(), old);
    }

    private static BlockPos at(int y) {
        return new BlockPos(CHUNK.getX(), y, CHUNK.getZ());
    }

    private static BlockPos in(Random r, int height, int from) {
        int x = r.nextInt(16) + CHUNK.getX(), z = r.nextInt(16) + CHUNK.getZ();
        return new BlockPos(x, r.nextInt(height) + from, z);
    }

    @Test
    void rangesPlaceAs1165() {
        String file = "{\"bottom_offset\": 10, \"top_offset\": 20, \"maximum\": 128}";
        var config = new RangeDecoratorConfiguration1171(10, 20, 128);
        same("range", file, FeatureDecorator1171.RANGE, config, (r, out) -> out.add(at(r.nextInt(128 - 20) + 10)));
        same("range_biased", file, FeatureDecorator1171.RANGE_BIASED, config, (r, out) -> out.add(at(r.nextInt(r.nextInt(128 - 20) + 10))));
        same("range_very_biased", file, FeatureDecorator1171.RANGE_VERY_BIASED, config,
                (r, out) -> out.add(at(r.nextInt(r.nextInt(r.nextInt(128 - 20) + 10) + 10))));
    }

    @Test
    void anAverageDepthPlacesAs1165() {
        same("depth_average", "{\"baseline\": 30, \"spread\": 12}", FeatureDecorator1171.DEPTH_AVERAGE,
                new org.kylebeep.legacyconnector.v1_16_5.migrate.DepthAverageConfiguration1165(30, 12), (r, out) -> out.add(at(r.nextInt(12) + r.nextInt(12) - 12 + 30)));
    }

    @Test
    void anExtraIsDrawnAs1165() {
        for (float chance : new float[] {0, 0.004F, 0.125F, 0.7F, 1}) {
            same("count_extra", "{\"count\": 1, \"extra_chance\": " + chance + ", \"extra_count\": 2}", FeatureDecorator1171.COUNT_EXTRA,
                    new FrequencyWithExtraChanceDecoratorConfiguration1171(1, chance, 2), (r, out) -> {
                        int n = 1 + (r.nextFloat() < chance ? 2 : 0);
                        for (int i = 0; i < n; i++) out.add(CHUNK);
                    });
        }
    }

    @Test
    void glowstoneAndOresPlaceAs1165() {
        same("glowstone of a file", file("glowstone", "{\"count\": 10}"), (r, out) -> {
            int n = r.nextInt(r.nextInt(10) + 1);
            for (int i = 0; i < n; i++) out.add(in(r, 120, 4));
        });
        same("emerald_ore", "{}", FeatureDecorator1171.EMERALD_ORE, NoneDecoratorConfiguration1171.INSTANCE, (r, out) -> {
            int n = 3 + r.nextInt(6);
            for (int i = 0; i < n; i++) out.add(in(r, 28, 4));
        });
        same("iceberg", "{}", FeatureDecorator1171.ICEBERG, NoneDecoratorConfiguration1171.INSTANCE,
                (r, out) -> out.add(CHUNK.offset(r.nextInt(8) + 4, 0, r.nextInt(8) + 4)));
    }

    /** The layer draws the number first and the positions after it, 1.16.5 each position before the next turn: only the number is compared. */
    @Test
    void firesAreAskedForEveryTurn() {
        Old fires = (r, out) -> {
            for (int i = 0; i < r.nextInt(r.nextInt(10) + 1) + 1; i++) out.add(CHUNK);
        };
        same("fire of a file", file("fire", "{\"count\": 10}").subList(0, 1), fires);
    }

    @Test
    void darkOaksStandInSixteenSquares() {
        Old spots = (r, out) -> {
            for (int i = 0; i < 16; i++) {
                int x = i / 4 * 4 + 1 + r.nextInt(3), z = i % 4 * 4 + 1 + r.nextInt(3);
                out.add(CHUNK.offset(x, 0, z));
            }
        };
        var file = file("dark_oak_tree", "{}");
        assertEquals(2, file.size(), "the spots and the ground");
        same("dark_oak_tree of a file", file.subList(0, 1), spots);
    }

    @Test
    void aCarvedBlockIsKeptWithItsProbability() {
        same("carving_mask", file("carving_mask", "{\"step\": \"air\", \"probability\": 0.4}").subList(1, 2), (r, out) -> {
            if (r.nextFloat() < 0.4F) out.add(CHUNK);
        });
    }

    /** A context in a dimension whose generator has this sea level; its level answers 63, as every level of 1.21.1 does. */
    private static net.minecraft.world.level.levelgen.placement.PlacementContext dimension(int seaLevel) throws Exception {
        var d = net.minecraft.world.level.levelgen.NoiseGeneratorSettings.dummy();
        var generator = Allocated.of(net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator.class);
        Allocated.set(generator, net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator.class, "settings",
                net.minecraft.core.Holder.direct(new net.minecraft.world.level.levelgen.NoiseGeneratorSettings(d.noiseSettings(), d.defaultBlock(), d.defaultFluid(),
                        d.noiseRouter(), d.surfaceRule(), d.spawnTarget(), seaLevel, false, false, false, false)));
        var level = (net.minecraft.world.level.WorldGenLevel) java.lang.reflect.Proxy.newProxyInstance(FileDecorators1165Test.class.getClassLoader(),
                new Class<?>[] {net.minecraft.world.level.WorldGenLevel.class}, (proxy, m, args) -> {
                    if (m.getName().equals("getSeaLevel")) return 63;
                    throw new UnsupportedOperationException(m.toString());
                });
        var context = Allocated.of(net.minecraft.world.level.levelgen.placement.PlacementContext.class);
        Allocated.set(context, net.minecraft.world.level.levelgen.placement.PlacementContext.class, "generator", generator);
        Allocated.set(context, net.minecraft.world.level.levelgen.placement.PlacementContext.class, "level", level);
        return context;
    }

    /** The nether's sea level is 32, a dimension of a mod may have another. */
    @Test
    void magmaLiesAroundTheSeaLevelOfItsDimension() throws Exception {
        for (int sea : new int[] {32, 63}) {
            var context = dimension(sea);
            int least = 999, most = 0;
            RandomSource random = RandomSource.create(4);
            for (int i = 0; i < 1000; i++) {
                int y = Placements1171.AroundSeaLevel.INSTANCE.getPositions(context, random, CHUNK).findFirst().orElseThrow().getY();
                least = Math.min(least, y);
                most = Math.max(most, y);
            }
            assertEquals(sea - 5, least);
            assertEquals(sea + 4, most);
        }
        assertEquals(List.of(Placements1171.AroundSeaLevel.INSTANCE), FeatureDecorator1171.MAGMA.configured(NoneDecoratorConfiguration1171.INSTANCE).modifiers());
    }

    /** A mod's own decorator asks its context, the lava lakes' rule the same: both had the generator's answer in 1.16.5. */
    @Test
    void aDecoratorIsToldTheGeneratorsSeaLevel() throws Exception {
        var nether = dimension(32);
        assertEquals(32, new DecorationContext1171(nether).getSeaLevel());
        var lakes = new Placements1171.BelowSeaLevelOr(1_000_000, Optional.empty());
        assertEquals(1, lakes.getPositions(nether, RandomSource.create(1), CHUNK.atY(31)).count());
        assertEquals(0, lakes.getPositions(nether, RandomSource.create(1), CHUNK.atY(40)).count(), "above the nether's sea");
    }
}
