package org.kylebeep.legacyconnector.v1_15_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.serialization.JsonOps;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import net.minecraft.world.level.levelgen.placement.PlacementModifier;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_17_1.world.ChanceDecoratorConfiguration1171;
import org.kylebeep.legacyconnector.v1_17_1.world.DecoratorConfiguration1171;
import org.kylebeep.legacyconnector.v1_17_1.world.NoiseDependantDecoratorConfiguration1171;

/**
 * 1.15's decorators against their formulas (written from the bytecode of 1.13.2, 1.14.4 and 1.15.2): both draw from the same random numbers, so every
 * position has to be the same, not only the share of tries that hit the surface.
 */
class OldDecoratorHeights1152Test {
    private static final BlockPos CHUNK = new BlockPos(-48, 0, 160);
    private static final int SEEDS = 400;

    @BeforeAll
    static void boot() {
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    /** A column's ground: uneven, the sea floor 20 below the surface. */
    private static int ground(int base, Heightmap.Types type, int x, int z) {
        return base + Math.floorMod(x * 7 + z * 3, 5) - (type == Heightmap.Types.OCEAN_FLOOR_WG ? 20 : 0);
    }

    /** A placement context without a world: made without its constructor, which asks a chunk generator. */
    private static final class Ground extends PlacementContext {
        private int base, bottom;
        private boolean even;
        private Set<Heightmap.Types> asked;

        private Ground() {
            super(null, null, null);
        }

        static Ground of(int base, int bottom, boolean even) {
            try {
                var f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
                f.setAccessible(true);
                Ground g = (Ground) ((sun.misc.Unsafe) f.get(null)).allocateInstance(Ground.class);
                g.base = base;
                g.bottom = bottom;
                g.even = even;
                g.asked = EnumSet.noneOf(Heightmap.Types.class);
                return g;
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        }

        @Override
        public int getHeight(Heightmap.Types type, int x, int z) {
            asked.add(type);
            return even ? base : ground(base, type, x, z);
        }

        @Override
        public int getMinY() {
            return bottom;
        }

        @Override
        public WorldGenLevel getLevel() {
            InvocationHandler h = (proxy, m, args) -> switch (m.getName()) {
                case "getMinBuildHeight" -> bottom;
                default -> throw new UnsupportedOperationException(m.toString());
            };
            return (WorldGenLevel) Proxy.newProxyInstance(WorldGenLevel.class.getClassLoader(), new Class<?>[] {WorldGenLevel.class}, h);
        }
    }

    private interface Old {
        void place(Random r, List<BlockPos> out);
    }

    private static List<BlockPos> ours(String kind, DecoratorConfiguration1171 config, PlacementContext context, long seed) {
        RandomSource random = new LegacyRandomSource(seed);
        Stream<BlockPos> at = Stream.of(CHUNK);
        for (PlacementModifier m : LegacyDecorator1152.field(kind).configured(config).modifiers()) at = at.flatMap(p -> m.getPositions(context, random, p));
        return at.toList();
    }

    private static void same(String kind, DecoratorConfiguration1171 config, Old old) {
        int found = 0;
        for (long n = 0; n < SEEDS; n++) {
            long seed = n * 0x9E3779B97F4A7C15L; // the first number of small seeds is always about 0.73
            List<BlockPos> then = new ArrayList<>();
            old.place(new Random(seed), then);
            assertEquals(then, ours(kind, config, Ground.of(63, -64, false), seed), kind + ", seed " + seed);
            found += then.size();
        }
        assertTrue(found > 0, kind);
    }

    private static int x(Random r) {
        return CHUNK.getX() + r.nextInt(16);
    }

    private static int z(Random r) {
        return CHUNK.getZ() + r.nextInt(16);
    }

    private static int land(int x, int z) {
        return ground(63, Heightmap.Types.MOTION_BLOCKING, x, z);
    }

    private static int seaFloor(int x, int z) {
        return ground(63, Heightmap.Types.OCEAN_FLOOR_WG, x, z);
    }

    private static void twice(Random r, List<BlockPos> out) {
        int x = x(r), z = z(r);
        out.add(new BlockPos(x, r.nextInt(land(x, z) * 2), z));
    }

    private static void plus32(Random r, List<BlockPos> out) {
        int x = x(r), z = z(r);
        out.add(new BlockPos(x, r.nextInt(land(x, z) + 32), z));
    }

    private static void onLand(Random r, List<BlockPos> out) {
        int x = x(r), z = z(r);
        out.add(new BlockPos(x, land(x, z), z));
    }

    private static void onSeaFloor(Random r, List<BlockPos> out) {
        int x = x(r), z = z(r);
        out.add(new BlockPos(x, seaFloor(x, z), z));
    }

    @Test
    void headroomIsDrawnAsItWas() {
        var ten = new LegacyFrequency1152(10);
        same("COUNT_HEIGHTMAP_DOUBLE", ten, (r, out) -> { for (int i = 0; i < 10; i++) twice(r, out); });
        same("COUNT_HEIGHTMAP_32", ten, (r, out) -> { for (int i = 0; i < 10; i++) plus32(r, out); });
        same("CHANCE_HEIGHTMAP_DOUBLE", new ChanceDecoratorConfiguration1171(4), (r, out) -> { if (r.nextFloat() < 1.0F / 4) twice(r, out); });
        same("COUNT_CHANCE_HEIGHTMAP_DOUBLE", new LegacyFrequencyChance1152(6, 0.7F), (r, out) -> { for (int i = 0; i < 6; i++) if (r.nextFloat() < 0.7F) twice(r, out); });
        double noise = Biome.BIOME_INFO_NOISE.getValue(CHUNK.getX() / 200.0, CHUNK.getZ() / 200.0, false);
        for (double level : new double[] {noise - 0.1, noise + 0.1}) {
            int count = noise < level ? 5 : 9;
            var config = new NoiseDependantDecoratorConfiguration1171(level, 5, 9);
            same("NOISE_HEIGHTMAP_DOUBLE", config, (r, out) -> { for (int i = 0; i < count; i++) twice(r, out); });
            same("NOISE_HEIGHTMAP_32", config, (r, out) -> { for (int i = 0; i < count; i++) plus32(r, out); });
        }
    }

    @Test
    void theSurfaceKindsStayOnTheirSurface() {
        same("COUNT_HEIGHTMAP", new LegacyFrequency1152(3), (r, out) -> { for (int i = 0; i < 3; i++) onLand(r, out); });
        same("COUNT_TOP_SOLID", new LegacyFrequency1152(3), (r, out) -> { for (int i = 0; i < 3; i++) onSeaFloor(r, out); });
        same("CHANCE_HEIGHTMAP", new ChanceDecoratorConfiguration1171(4), (r, out) -> { if (r.nextFloat() < 1.0F / 4) onLand(r, out); });
        same("CHANCE_TOP_SOLID_HEIGHTMAP", new ChanceDecoratorConfiguration1171(4), (r, out) -> { if (r.nextFloat() < 1.0F / 4) onSeaFloor(r, out); });
        same("COUNT_CHANCE_HEIGHTMAP", new LegacyFrequencyChance1152(6, 0.3F), (r, out) -> { for (int i = 0; i < 6; i++) if (r.nextFloat() < 0.3F) onLand(r, out); });
        same("TOP_SOLID_HEIGHTMAP", null, (r, out) -> onSeaFloor(r, out));
        same("TOP_SOLID_HEIGHTMAP_RANGE", new LegacyRange1152(2, 7), (r, out) -> { for (int i = r.nextInt(7 - 2) + 2; i > 0; i--) onSeaFloor(r, out); });
        same("FOREST_ROCK", new LegacyFrequency1152(3), (r, out) -> { for (int i = r.nextInt(3); i > 0; i--) onLand(r, out); });
        same("CHORUS_PLANT", null, (r, out) -> { for (int i = r.nextInt(5); i > 0; i--) onLand(r, out); }); // the free block, see LegacyDecorator1152
    }

    @Test
    void theKindsWithASpreadOfTheirOwn() {
        same("DARK_OAK_TREE", null, (r, out) -> {
            for (int i = 0; i < 16; i++) {
                int x = i / 4 * 4 + 1 + r.nextInt(3) + CHUNK.getX(), z = i % 4 * 4 + 1 + r.nextInt(3) + CHUNK.getZ();
                out.add(new BlockPos(x, land(x, z), z));
            }
        });
        same("ICEBERG", new ChanceDecoratorConfiguration1171(3), (r, out) -> {
            if (r.nextFloat() >= 1.0F / 3) return;
            int x = r.nextInt(8) + 4 + CHUNK.getX(), z = r.nextInt(8) + 4 + CHUNK.getZ();
            out.add(new BlockPos(x, land(x, z), z));
        });
        same("COUNT_DEPTH_AVERAGE", new LegacyDepthAverage1152(4, 16, 9), (r, out) -> {
            for (int i = 0; i < 4; i++) {
                int x = x(r), z = z(r);
                out.add(new BlockPos(x, r.nextInt(9) + r.nextInt(9) - 9 + 16, z));
            }
        });
    }

    /** One chunk in 700, 3 to 9 above the ground (the chance is drawn from another number, so only its share is compared). */
    @Test
    void gatewaysFloatAboveTheGround() {
        int found = 0;
        Set<Integer> above = new java.util.TreeSet<>();
        for (long seed = 0; seed < 140_000; seed++) {
            for (BlockPos p : ours("END_GATEWAY", null, Ground.of(63, 0, false), seed * 0x9E3779B97F4A7C15L)) {
                found++;
                above.add(p.getY() - land(p.getX(), p.getZ()));
            }
        }
        assertTrue(found > 130 && found < 270, "of 200 expected: " + found);
        assertEquals(Set.of(3, 4, 5, 6, 7, 8, 9), above);
    }

    /** The share of tries that hit the surface, which mods chose their counts for. */
    @Test
    void mostTriesMissTheSurface() {
        assertEquals(1.0 / 128, share("COUNT_HEIGHTMAP_DOUBLE", 64, -64), 0.0006);
        assertEquals(1.0 / 96, share("COUNT_HEIGHTMAP_32", 64, -64), 0.0007);
        // a flat world of today (ground at -60) as the old flat world (ground at 4)
        assertEquals(1.0 / 8, share("COUNT_HEIGHTMAP_DOUBLE", -60, -64), 0.003);
        assertEquals(1.0 / 36, share("COUNT_HEIGHTMAP_32", -60, -64), 0.0015);
    }

    private static double share(String kind, int height, int bottom) {
        int hits = 0, tries = 0;
        for (long seed = 0; seed < 4000; seed++) {
            for (BlockPos p : ours(kind, new LegacyFrequency1152(100), Ground.of(height, bottom, true), seed)) {
                tries++;
                if (p.getY() == height) hits++;
                assertTrue(p.getY() >= bottom, "below the world: " + p);
            }
        }
        assertEquals(400_000, tries);
        return hits / (double) tries;
    }

    /** Ground at 0 or below, which the old game never had: no nextInt of 0, nothing below the world, nothing over a hole. */
    @Test
    void lowGroundAndHoles() {
        for (int bottom : new int[] {-64, 0, 16}) for (int height = bottom; height < bottom + 90; height++) {
            for (long seed = 0; seed < 20; seed++) {
                List<BlockPos> twice = ours("COUNT_HEIGHTMAP_DOUBLE", new LegacyFrequency1152(4), Ground.of(height, bottom, true), seed);
                List<BlockPos> plus = ours("COUNT_HEIGHTMAP_32", new LegacyFrequency1152(4), Ground.of(height, bottom, true), seed);
                assertEquals(height == bottom ? 0 : 4, twice.size(), "ground " + height + " over " + bottom);
                assertEquals(4, plus.size());
                Stream.concat(twice.stream(), plus.stream()).forEach(p -> assertTrue(p.getY() >= bottom));
            }
        }
    }

    /** Every kind of the three versions has its case: none goes to the default, which places once on the surface. */
    @Test
    void everyKindHasACase() {
        for (String kind : List.of("COUNT_HEIGHTMAP", "COUNT_TOP_SOLID", "COUNT_HEIGHTMAP_32", "COUNT_HEIGHTMAP_DOUBLE", "COUNT_HEIGHT_64", "NOISE_HEIGHTMAP_32",
                "NOISE_HEIGHTMAP_DOUBLE", "CHANCE_HEIGHTMAP", "CHANCE_HEIGHTMAP_DOUBLE", "CHANCE_PASSTHROUGH", "CHANCE_TOP_SOLID_HEIGHTMAP", "COUNT_EXTRA_HEIGHTMAP",
                "COUNT_RANGE", "COUNT_BIASED_RANGE", "COUNT_VERY_BIASED_RANGE", "RANDOM_COUNT_RANGE", "CHANCE_RANGE", "COUNT_CHANCE_HEIGHTMAP",
                "COUNT_CHANCE_HEIGHTMAP_DOUBLE", "COUNT_DEPTH_AVERAGE", "TOP_SOLID_HEIGHTMAP", "TOP_SOLID_HEIGHTMAP_RANGE", "TOP_SOLID_HEIGHTMAP_NOISE_BIASED",
                "FOREST_ROCK", "HELL_FIRE", "DUNGEONS", "DARK_OAK_TREE", "ICEBERG", "LIGHT_GEM_CHANCE", "END_ISLAND", "CHORUS_PLANT", "END_GATEWAY")) {
            LegacyDecorator1152.modifiers(kind, null);
            assertTrue(!LegacyDecorator1152.WARNED.contains(kind), kind);
        }
        assertEquals(3, LegacyDecorator1152.modifiers("NOT_A_KIND", null).size());
        assertTrue(LegacyDecorator1152.WARNED.contains("NOT_A_KIND"));
    }

    @Test
    void theNewPlacementsAreWrittenAndRead() {
        var headroom = new Placements1152.Headroom(Heightmap.Types.MOTION_BLOCKING, 1, 32);
        var json = Placements1152.Headroom.CODEC.codec().encodeStart(JsonOps.INSTANCE, headroom).getOrThrow();
        assertEquals("{\"heightmap\":\"MOTION_BLOCKING\",\"factor\":1,\"above\":32}", json.toString());
        var read = Placements1152.Headroom.CODEC.codec().parse(JsonOps.INSTANCE, json).getOrThrow();
        assertEquals(96, read.bound(64, 0));
    }

    // --- 1.16.5 and 1.17.1 (their own decorators, read from their bytecode)

    private static final org.kylebeep.legacyconnector.v1_17_1.world.NoneDecoratorConfiguration1171 NONE =
            org.kylebeep.legacyconnector.v1_17_1.world.NoneDecoratorConfiguration1171.INSTANCE;

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void same1165(org.kylebeep.legacyconnector.v1_17_1.world.FeatureDecorator1171 decorator, DecoratorConfiguration1171 config, BlockPos at, Old old) {
        List<PlacementModifier> modifiers = decorator.configured(config).modifiers();
        int found = 0;
        for (long n = 0; n < SEEDS; n++) {
            long seed = n * 0x9E3779B97F4A7C15L;
            RandomSource random = new LegacyRandomSource(seed);
            PlacementContext context = Ground.of(63, -64, false);
            Stream<BlockPos> ours = Stream.of(at);
            for (PlacementModifier m : modifiers) ours = ours.flatMap(p -> m.getPositions(context, random, p));
            List<BlockPos> then = new ArrayList<>();
            old.place(new Random(seed), then);
            assertEquals(then, ours.toList(), "seed " + seed);
            found += then.size();
        }
        assertTrue(found > 0);
    }

    private static void darkOaks(Random r, java.util.function.IntBinaryOperator y, List<BlockPos> out) {
        for (int i = 0; i < 16; i++) {
            int x = i / 4 * 4 + 1 + r.nextInt(3) + CHUNK.getX(), z = i % 4 * 4 + 1 + r.nextInt(3) + CHUNK.getZ();
            out.add(new BlockPos(x, y.applyAsInt(x, z), z));
        }
    }

    @Test
    void whatTheOlderVersionsKeptOfTheirOwn() {
        var at = CHUNK.atY(70);
        same1165(org.kylebeep.legacyconnector.v1_17_1.world.FeatureDecorator1171.DARK_OAK_TREE, NONE, at, (r, out) -> darkOaks(r, (x, z) -> 70, out));
        same1165(org.kylebeep.legacyconnector.v1_17_1.world.FeatureDecorator1171.ICEBERG, NONE, at,
                (r, out) -> out.add(new BlockPos(r.nextInt(8) + 4 + CHUNK.getX(), 70, r.nextInt(8) + 4 + CHUNK.getZ())));
        same1165(org.kylebeep.legacyconnector.v1_17_1.world.FeatureDecorator1171.END_GATEWAY, NONE, at, (r, out) -> out.add(CHUNK.atY(70 + 3 + r.nextInt(7))));
        same1165(org.kylebeep.legacyconnector.v1_17_1.world.FeatureDecorator1171.DEPTH_AVERAGE, new org.kylebeep.legacyconnector.v1_16_5.migrate.DepthAverageConfiguration1165(16, 9),
                CHUNK, (r, out) -> out.add(CHUNK.atY(r.nextInt(9) + r.nextInt(9) - 9 + 16)));
        same1165(org.kylebeep.legacyconnector.v1_17_1.world.FeatureDecorator1171.HEIGHTMAP_SPREAD_DOUBLE, NONE, CHUNK,
                (r, out) -> out.add(CHUNK.atY(r.nextInt(land(CHUNK.getX(), CHUNK.getZ()) * 2))));
    }

    @Test
    void until116TheGroundWasTheirsToFind() {
        same1165(org.kylebeep.legacyconnector.v1_17_1.world.FeatureDecorator1171.DARK_OAK_TREE_1165, NONE, CHUNK,
                (r, out) -> darkOaks(r, OldDecoratorHeights1152Test::land, out));
        // one chunk in 700: the layer's rarity filter asks a float where the original asked nextInt(700), so the share is compared
        var gateway = org.kylebeep.legacyconnector.v1_17_1.world.FeatureDecorator1171.END_GATEWAY_1165.configured(NONE).modifiers();
        RandomSource random = RandomSource.create(1165);
        PlacementContext context = Ground.of(63, -64, false);
        int hits = 0, tries = 700_000;
        for (int i = 0; i < tries; i++) {
            Stream<BlockPos> ours = Stream.of(CHUNK);
            for (PlacementModifier m : gateway) ours = ours.flatMap(p -> m.getPositions(context, random, p));
            for (BlockPos p : ours.toList()) {
                hits++;
                int over = p.getY() - land(p.getX(), p.getZ());
                assertTrue(over >= 3 && over <= 9, p + " is " + over + " above the ground");
            }
        }
        assertEquals(1000, hits, 130);
    }

    @Test
    void aFireDrawsItsBoundEveryTurn() {
        var fires = org.kylebeep.legacyconnector.v1_17_1.world.FeatureDecorator1171.fires(net.minecraft.util.valueproviders.ConstantInt.of(10));
        RandomSource ours = RandomSource.create(3);
        Random old = new Random(4);
        int n = 400_000;
        int[] a = new int[11], b = new int[11];
        for (int t = 0; t < n; t++) {
            a[fires.sample(ours)]++;
            int i = 0;
            while (i < old.nextInt(old.nextInt(10) + 1) + 1) i++;
            b[i]++;
        }
        for (int i = 0; i <= 10; i++) assertEquals(b[i], a[i], 5 * Math.sqrt(n) / 2, i + " fires");
        assertEquals(1, org.kylebeep.legacyconnector.v1_17_1.world.FeatureDecorator1171.fires(net.minecraft.util.valueproviders.ConstantInt.of(1)).sample(ours));
    }

    @Test
    void anExtraWithAnyChance() {
        RandomSource random = RandomSource.create(8);
        for (float chance : new float[] {0, 0.05F, 0.3F, 0.7F, 1}) {
            var counts = org.kylebeep.legacyconnector.v1_17_1.world.FeatureDecorator1171.extra(
                    new org.kylebeep.legacyconnector.v1_17_1.world.FrequencyWithExtraChanceDecoratorConfiguration1171(2, chance, 3));
            int more = 0;
            for (int i = 0; i < 100_000; i++) if (counts.sample(random) == 5) more++;
            assertEquals(chance * 100_000, more, 800, "chance " + chance);
        }
    }
}
