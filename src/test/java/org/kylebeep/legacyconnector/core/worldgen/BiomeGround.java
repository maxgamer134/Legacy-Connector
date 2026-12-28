package org.kylebeep.legacyconnector.core.worldgen;

import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import java.util.stream.IntStream;
import legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase;
import legacyconnector.v1_7_10.net.minecraft.world.gen.ChunkProviderGenerate;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.levelgen.Heightmap;
import org.kylebeep.legacyconnector.v1_7_10.bridge.BiomeAmounts1710;

/**
 * The bare ground of old mods' biomes, without a game: height, water and slope in 1.7.10's own land, in ours, and in each of the game's biomes (arguments as
 * {@link BiomeAmounts}, without the two sizes: {@code <seed> <chunks a biome> <file with the biomes' lists> <jar>...}).
 */
public final class BiomeGround {
    /** The ground of one biome: {@code floors} is the highest solid y of its columns, {@code steps} the difference 8 blocks on. */
    private static final class Ground {
        final List<Integer> floors = new ArrayList<>(), steps = new ArrayList<>();
        int chunks;

        void add(int[] four) {
            chunks++;
            for (int f : four) floors.add(f);
            steps.add(Math.abs(four[0] - four[1]));
            steps.add(Math.abs(four[0] - four[2]));
        }

        @Override
        public String toString() {
            floors.sort(null);
            steps.sort(null);
            int n = floors.size();
            return String.format(Locale.ROOT, "y %d %d %d %d %d (5, 25, 50, 75, 95 %%), under water %.1f %%, at the water %.1f %%, step over 8 blocks %.1f (90 %%: %d), %d chunks", floors.get(n / 20),
                    floors.get(n / 4), floors.get(n / 2), floors.get(n * 3 / 4), floors.get(n * 19 / 20), 100.0 * floors.stream().filter(f -> f < 62).count() / n,
                    100.0 * floors.stream().filter(f -> f == 62).count() / n, steps.stream().mapToInt(i -> i).average().orElse(0), steps.get(steps.size() * 9 / 10), chunks);
        }
    }

    /** 1.7.10's density at the corners of a chunk's cells, made by its own generator from a map of biomes. */
    private static final class Old {
        final ChunkProviderGenerate generator;
        final Field biomes, noise;

        Old(long seed) throws Exception {
            generator = new ChunkProviderGenerate(null, seed, false);
            biomes = ChunkProviderGenerate.class.getDeclaredField("biomesForGeneration");
            noise = ChunkProviderGenerate.class.getDeclaredField("field_147434_q");
            biomes.setAccessible(true);
            noise.setAccessible(true);
        }

        /** The highest solid y at the chunk's corner and 8 blocks on in x, z and both. */
        int[] four(BiomeGenBase[] map, int cx, int cz) throws Exception {
            biomes.set(generator, map);
            generator.func_147423_a(cx * 4, 0, cz * 4);
            var field = (double[]) noise.get(generator);
            int[] out = new int[4];
            for (int i = 0; i < 4; i++) {
                int at = ((i & 1) * 2 * 5 + (i >> 1) * 2) * 33;
                for (int y = 255; y >= 0 && out[i] == 0; y--) if (field[at + (y >> 3)] + (field[at + (y >> 3) + 1] - field[at + (y >> 3)]) * (y & 7) / 8 > 0) out[i] = y;
            }
            return out;
        }
    }

    private static final int REGION = 256;

    public static void main(String[] args) throws Exception {
        if (net.neoforged.fml.loading.FMLPaths.GAMEDIR.get() == null) {
            net.neoforged.fml.loading.FMLPaths.loadAbsolutePaths(Files.createDirectories(Path.of(args[2]).toAbsolutePath().resolveSibling("game")));
        }
        org.kylebeep.legacyconnector.GameForTests.entities();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        long seed = Long.parseLong(args[0]);
        int wanted = Integer.parseInt(args[1]);
        List<String> lists = Files.readAllLines(Path.of(args[2])).stream().filter(l -> !l.isBlank() && !l.startsWith("#")).toList();
        var side = new BiomeAmounts1710(lists, Arrays.stream(args).skip(3).map(Path::of).toList());
        var source = side.source();
        var sim = new WorldSim(seed);
        Climate.Sampler points = sim.random.sampler();
        boolean ownGround = !Boolean.getBoolean("ground.off");
        var shares = OldBiomeShares.measure(List.of(source), (x, z) -> {
            String own = own(sim, x, z);
            return new OldBiomeShares.Ground(BiomeAmounts.kind(own), points.sample(x, 16, z), !own.contains("ocean") && !own.equals("mushroom_fields"));
        }, (x, z) -> OldBiomeMap.climate(points.sample(x, 16, z).temperature()), ownGround);
        Map<Object, OldGround.Place> places = new java.util.HashMap<>();
        for (var d : source.biomes()) places.put(d.biome(), new OldGround.Place(d.height(), d.variation()));
        var surface = new Climate.Sampler(points.temperature(), points.humidity(), points.continentalness(), points.erosion(), net.minecraft.world.level.levelgen.DensityFunctions.zero(),
                points.weirdness(), points.spawnTarget());
        var laid = new OldBiomeMap.Overlay(List.of(source), seed, 1, points, shares, ownGround);
        OldGround.Places there = (x, z) -> {
            var kind = BiomeAmounts.kind(((net.minecraft.world.level.biome.BiomeSource) sim.source).getNoiseBiome(x, 16, z, surface).unwrapKey().orElseThrow().identifier().getPath());
            var place = places.get(laid.at(kind, true, x, z, () -> points.sample(x, 16, z)));
            return place != null ? place : OldGround.Place.LAND;
        };
        for (int round = 0; round < 3; round++) { // what a chunk costs: 64 x 64 chunks beside each other, asked for the first time
            var cold = new OldGround(seed, false, there);
            long start = System.nanoTime();
            for (int z = 0; z < 256; z++) for (int x = 0; x < 256; x++) cold.at(x + round * 5000, z);
            System.out.printf("GROUND costs %.1f microseconds a chunk%n", (System.nanoTime() - start) / 1000.0 / 4096);
        }
        var settings = OldGround.wire(sim.generator.generatorSettings().value(), sim.game.lookupOrThrow(net.minecraft.core.registries.Registries.DENSITY_FUNCTION), new OldGround(seed, false, there));
        var random2 = net.minecraft.world.level.levelgen.RandomState.create(settings, sim.game.lookupOrThrow(net.minecraft.core.registries.Registries.NOISE), seed);
        // what a biome lookup far from others costs (/locate, structures): the game's own, with the old maps, and with the ground under them, each on land of its own
        var plain = sim.random.sampler();
        var shapedSampler = random2.sampler();
        var quick = new Climate.Sampler(shapedSampler.temperature(), shapedSampler.humidity(), shapedSampler.continentalness(), shapedSampler.erosion(),
                OldGround.forLookups(shapedSampler.depth()), shapedSampler.weirdness(), shapedSampler.spawnTarget());
        for (int step : new int[] {8, 128}) for (int round = 0; round < 3; round++) for (int kind = 0; kind < 3; kind++) {
            int from = 100_000 * (round * 3 + kind + 1), n = 0;
            long t0 = System.nanoTime(), end = t0 + 2_000_000_000L;
            for (int z = 0; z < 64 && System.nanoTime() < end; z++) for (int x = 0; x < 64; x++, n++) {
                ((net.minecraft.world.level.biome.BiomeSource) sim.source).getNoiseBiome(from + x * step, 16, from + z * step, kind == 2 ? quick : plain);
                if (kind > 0) there.at(from + x * step, from + z * step);
            }
            System.out.printf(Locale.ROOT, "GROUND lookups %d quarts apart, %s: %.1f microseconds each%n", step, new String[] {"the game's own", "with the old maps", "with maps and ground"}[kind],
                    (System.nanoTime() - t0) / 1000.0 / n);
        }
        if (Boolean.getBoolean("ground.costs")) System.exit(0);
        Map<String, Ground> shaped = new TreeMap<>(), near = new TreeMap<>();
        Map<String, Ground> original = new TreeMap<>(), ours = new TreeMap<>(), game = new TreeMap<>();
        Map<Object, String> names = new java.util.HashMap<>();
        for (var d : source.biomes()) names.put(d.biome(), side.name(d.id()));
        long start = System.nanoTime(), stop = start + Long.getLong("ground.seconds", 45) * 1_000_000_000L;
        IntStream.range(0, Integer.getInteger("ground.threads", 4)).parallel().forEach(t -> {
            try {
                var random = new Random(seed * 31 + t);
                var layers = side.original(seed, true);
                var old = new Old(seed);
                var overlay = new OldBiomeMap.Overlay(List.of(source), seed, 1, points, shares, ownGround);
                while (System.nanoTime() < stop) {
                    int rx = random.nextInt(-50000, 50000) & -4, rz = random.nextInt(-50000, 50000) & -4;
                    int[] map = layers.read(rx - 2, rz - 2, REGION + 10, REGION + 10);
                    var had = new java.util.HashMap<String, Integer>();
                    for (int k = 0; k < 400; k++) {
                        int dx = random.nextInt(REGION / 4) * 4, dz = random.nextInt(REGION / 4) * 4;
                        int id = map[(dz + 3) * (REGION + 10) + dx + 3];
                        String name = side.name(id);
                        if (name == null) name = "(1.7.10) " + BiomeGenBase.getBiomeGenArray()[id].biomeName;
                        if (!wants(original, name, wanted) || had.merge(name, 1, Integer::sum) > 4) continue;
                        var ten = new BiomeGenBase[100];
                        for (int i = 0; i < 100; i++) ten[i] = BiomeGenBase.getBiomeGenArray()[map[(dz + i / 10) * (REGION + 10) + dx + i % 10]];
                        add(original, name, old.four(ten, rx + dx >> 2, rz + dz >> 2));
                    }
                    had.clear();
                    for (int k = 0; k < 400; k++) {
                        int qx = rx + random.nextInt(REGION / 4) * 4, qz = rz + random.nextInt(REGION / 4) * 4;
                        String own = own(sim, qx + 1, qz + 1);
                        var key = overlay.at(BiomeAmounts.kind(own), true, qx + 1, qz + 1, () -> points.sample(qx + 1, 16, qz + 1));
                        String name = key == null ? own : names.getOrDefault(key, own);
                        var into = key == null ? game : ours;
                        if (!wants(into, name, wanted) || had.merge(name, 1, Integer::sum) > 4) continue;
                        int[] four = new int[4];
                        for (int i = 0; i < 4; i++) four[i] = sim.generator.getBaseHeight(qx * 4 + (i & 1) * 8, qz * 4 + (i >> 1) * 8, Heightmap.Types.OCEAN_FLOOR_WG, WorldSim.HEIGHT, sim.random) - 1;
                        add(into, name, four);
                        int[] now = new int[4];
                        for (int i = 0; i < 4; i++) now[i] = sim.generator.getBaseHeight(qx * 4 + (i & 1) * 8, qz * 4 + (i >> 1) * 8, Heightmap.Types.OCEAN_FLOOR_WG, WorldSim.HEIGHT, random2) - 1;
                        add(key == null ? near : shaped, name, now);
                    }
                }
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        });
        System.out.printf("GROUND seed %d, %.0f s%n", seed, (System.nanoTime() - start) / 1e9);
        for (var d : source.biomes()) {
            var b = BiomeGenBase.getBiomeGenArray()[d.id()];
            String name = side.name(d.id());
            System.out.println("GROUND == " + name + " height " + b.rootHeight + " variation " + b.heightVariation);
            System.out.println("GROUND    original " + original.get(name));
            System.out.println("GROUND    the game's land there " + ours.get(name));
            System.out.println("GROUND    ours     " + shaped.get(name));
        }
        original.forEach((name, g) -> {
            if (name.startsWith("(1")) System.out.println("GROUND " + name + ": " + g);
        });
        game.forEach((name, g) -> System.out.println("GROUND (1.21.1) " + name + ": " + g + System.lineSeparator() + "GROUND   beside old ground: " + near.get(name)));
        System.exit(0);
    }

    private static String own(WorldSim sim, int x, int z) {
        return ((net.minecraft.world.level.biome.BiomeSource) sim.source).getNoiseBiome(x, 64, z, sim.random.sampler()).unwrapKey().orElseThrow().identifier().getPath();
    }

    private static boolean wants(Map<String, Ground> all, String name, int wanted) {
        synchronized (all) {
            var g = all.get(name);
            return g == null || g.chunks < wanted;
        }
    }

    private static void add(Map<String, Ground> all, String name, int[] four) {
        synchronized (all) {
            all.computeIfAbsent(name, n -> new Ground()).add(four);
        }
    }
}
