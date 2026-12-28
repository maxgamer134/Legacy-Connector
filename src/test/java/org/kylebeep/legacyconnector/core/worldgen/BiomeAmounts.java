package org.kylebeep.legacyconnector.core.worldgen;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.world.level.biome.Climate;

/**
 * How much land the biomes of old mods get, without a game: the old version's own map against the same map laid over the modern overworld
 * ({@link OldBiomeMap}), on one seed, with the size of the patches (started like {@link WorldSim}, with its arguments file).
 */
public final class BiomeAmounts {
    /** An old version with mods' biomes in its climate lists. */
    public interface Side {
        OldBiomeMap.Source source();

        /** The version's own map of a seed, its climates and oceans too; {@code rivers} as well. */
        OldBiomeMap.Layers original(long seed, boolean rivers);

        /** What the river of the original's map is where a biome keeps rivers out. */
        boolean keepsRiversOut(int id);

        boolean ocean(int id);

        /** A name for a mod's biome, null for one of the game's own. */
        String name(int id);

        /** The mods' biomes that lie between another one and the sea. */
        default Map<Integer, net.minecraft.resources.ResourceKey<net.minecraft.world.level.biome.Biome>> shores() {
            return Map.of();
        }
    }

    private static final Set<String> SLOPES = Set.of("snowy_slopes", "meadow", "grove", "cherry_grove");
    private static final Set<String> STAY = Set.of("mushroom_fields", "lush_caves", "dripstone_caves", "deep_dark");

    /** {@code OldBiomeMap.kindOf} by names: no tags are bound without a server. */
    static OldBiomeMap.Kind kind(String biome) {
        if (biome.contains("river")) return OldBiomeMap.Kind.RIVER;
        if (biome.contains("beach") || biome.equals("stony_shore")) return OldBiomeMap.Kind.SHORE;
        if (biome.contains("ocean") || STAY.contains(biome)) return OldBiomeMap.Kind.STAYS;
        if (biome.endsWith("_peaks")) return OldBiomeMap.Kind.PEAK;
        if (biome.equals("swamp") || biome.equals("mangrove_swamp")) return OldBiomeMap.Kind.SWAMP;
        return SLOPES.contains(biome) ? OldBiomeMap.Kind.SLOPE : OldBiomeMap.Kind.LAND;
    }

    /** {@code <version> <seed> <blocks a side> <blocks a step> <file with the biomes' lists> <jar>...} */
    public static void main(String[] args) throws Exception {
        // mods ask for the game's folder when their classes load
        if (net.neoforged.fml.loading.FMLPaths.GAMEDIR.get() == null) {
            net.neoforged.fml.loading.FMLPaths.loadAbsolutePaths(Files.createDirectories(Path.of(args[4]).toAbsolutePath().resolveSibling("game")));
        }
        org.kylebeep.legacyconnector.GameForTests.entities();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        long seed = Long.parseLong(args[1]);
        int step = Integer.parseInt(args[3]), n = Integer.parseInt(args[2]) / step, from = -n / 2 * step >> 2, quarts = step >> 2;
        List<String> lists = Files.readAllLines(Path.of(args[4])).stream().filter(l -> !l.isBlank() && !l.startsWith("#")).toList();
        List<Path> jars = Arrays.stream(args).skip(5).map(Path::of).toList();
        Side side = args[0].equals("1.12.2") ? new org.kylebeep.legacyconnector.v1_12_2.bridge.BiomeAmounts1122(lists)
                : new org.kylebeep.legacyconnector.v1_7_10.bridge.BiomeAmounts1710(lists, jars);
        var sim = new WorldSim(seed);
        var source = side.source();
        List<String> names = new ArrayList<>();
        Map<Integer, Byte> numbers = new TreeMap<>();
        for (var d : source.biomes()) {
            numbers.put(d.id(), (byte) (names.size() + 2));
            names.add(side.name(d.id()));
            System.out.println("AMOUNT " + side.name(d.id()) + " id " + d.id() + " relief " + d.relief());
        }
        Map<net.minecraft.resources.ResourceKey<?>, Byte> keys = new java.util.HashMap<>();
        for (var d : source.biomes()) keys.put(d.biome(), numbers.get(d.id()));
        side.shores().forEach((id, key) -> {
            numbers.put(id, (byte) (names.size() + 2));
            keys.put(key, numbers.get(id));
            names.add(side.name(id));
        });
        // 0 the sea, 1 land of the game's own, 2 and up the mods' biomes; laid: what the map says before the modern terrain is asked
        net.minecraft.world.level.biome.BiomeSource game = sim.source;
        byte[] old = new byte[n * n], ours = new byte[n * n], laid = new byte[n * n];
        var next = new AtomicInteger();
        var fate = new java.util.concurrent.atomic.AtomicLongArray((names.size() + 2) * 8);
        int band = Math.max(8, 128 / quarts);
        long asked = System.nanoTime();
        Climate.Sampler points = sim.random.sampler();
        double[] climates = new double[5];
        boolean ownGround = !Boolean.getBoolean("ground.off");
        var shares = OldBiomeShares.measure(List.of(source), (x, z) -> {
            String own = game.getNoiseBiome(x, 64, z, points).unwrapKey().orElseThrow().identifier().getPath();
            return new OldBiomeShares.Ground(kind(own), points.sample(x, 16, z), !own.contains("ocean") && !own.equals("mushroom_fields"));
        }, (x, z) -> {
            int climate = OldBiomeMap.climate(points.sample(x, 16, z).temperature());
            climates[climate]++;
            return climate;
        }, ownGround);
        double sum = java.util.Arrays.stream(climates).sum();
        System.out.printf(java.util.Locale.ROOT, "AMOUNT measured in %.0f ms, land: hot %.3f, warm %.3f, cool %.3f, icy %.3f%n", (System.nanoTime() - asked) / 1e6, climates[1] / sum, climates[2] / sum, climates[3] / sum, climates[4] / sum);
        for (var d : source.biomes()) System.out.printf(java.util.Locale.ROOT, "AMOUNT needs %s: %.3f further maps, %.3f of its swamps%n", side.name(d.id()), shares.maps(d.biome()), shares.swamps(d.biome()));
        Runnable work = () -> {
            var withRivers = side.original(seed, true);
            var without = side.original(seed, false);
            int cell = source.cell();
            Climate.Sampler sampler = sim.random.sampler();
            var overlay = new OldBiomeMap.Overlay(List.of(source), seed, 1, sampler, shares, ownGround);
            var map = new OldBiomeMap.Laid(source, seed, (x, z) -> OldBiomeMap.climate(sampler.sample(x * cell + cell / 2, 16, z * cell + cell / 2).temperature()));
            for (int b; (b = next.getAndIncrement()) * band < n; ) {
                for (int bx = 0; bx < n; bx += band) {
                    int wide = (band - 1) * quarts + 1;
                    int[] rivers = withRivers.read(from + bx * quarts, from + b * band * quarts, wide, wide);
                    int[] none = without.read(from + bx * quarts, from + b * band * quarts, wide, wide);
                    for (int z = b * band; z < Math.min(n, (b + 1) * band); z++) for (int x = bx; x < Math.min(n, bx + band); x++) {
                        int qx = from + x * quarts, qz = from + z * quarts, i = z * n + x;
                        int in = (z - b * band) * quarts * wide + (x - bx) * quarts, id = side.keepsRiversOut(none[in]) ? none[in] : rivers[in];
                        old[i] = side.ocean(id) ? 0 : numbers.getOrDefault(id, (byte) 1);
                        String own = game.getNoiseBiome(qx, 64, qz, sampler).unwrapKey().orElseThrow().identifier().getPath();
                        var kind = kind(own);
                        var at = map.at(qx, qz);
                        laid[i] = own.contains("ocean") ? 0 : at == null ? 1 : numbers.get(at.id());
                        // an old biome is asked for at the height of the ground; without its height the climate at the sea's level is the same in all but depth
                        var climate = sampler.sample(qx, 16, qz);
                        var key = OldBiomeMap.choose(List.of(map), kind, climate, qx, qz, ownGround);
                        var first = key;
                        if (key == null) key = overlay.at(kind, true, qx, qz, () -> climate);
                        if (laid[i] > 1) {
                            boolean far = Math.abs(OldBiomeMap.climate(climate.temperature()) - map.climate(qx, qz)) > 1;
                            int why = first != null ? 0 : kind == OldBiomeMap.Kind.RIVER ? 1 : kind == OldBiomeMap.Kind.SHORE ? 2 : kind == OldBiomeMap.Kind.STAYS || kind == OldBiomeMap.Kind.PEAK ? 3
                                    : far ? 4 : kind == OldBiomeMap.Kind.SLOPE ? 5 : 6;
                            fate.incrementAndGet(laid[i] * 8 + why);
                        }
                        if (kind == OldBiomeMap.Kind.SWAMP) fate.incrementAndGet(at != null ? 0 : key != null ? 1 : 2);
                        ours[i] = own.contains("ocean") ? 0 : key == null ? 1 : keys.getOrDefault(key, (byte) 1);
                    }
                }
            }
        };
        long t = System.nanoTime();
        var threads = new ArrayList<Thread>();
        var failed = new java.util.concurrent.atomic.AtomicReference<Throwable>();
        for (int i = 0; i < Integer.getInteger("amounts.threads", 4); i++) {
            var thread = new Thread(work);
            thread.setUncaughtExceptionHandler((x, e) -> failed.set(e));
            threads.add(thread);
            thread.start();
        }
        for (var thread : threads) thread.join();
        if (failed.get() != null) throw new IllegalStateException(failed.get());
        System.out.printf("AMOUNT %s seed %d, %d blocks a side, a point every %d, %.0f s%n", args[0], seed, n * step, step, (System.nanoTime() - t) / 1e9);
        report("the original", old, n, step, names);
        report("laid over the modern land, the land not asked", laid, n, step, names);
        report("ours", ours, n, step, names);
        System.out.printf(java.util.Locale.ROOT, "AMOUNT the game's swamps, %% of the world: a mod's biome by the map %.3f, a mod's swamp by its share %.3f, left %.3f%n",
                100.0 * fate.get(0) / old.length, 100.0 * fate.get(1) / old.length, 100.0 * fate.get(2) / old.length);
        for (int b = 2; b < names.size() + 2; b++) {
            long all = 0;
            int near = -1;
            for (int i = 0; i < ours.length; i++) if (ours[i] == b && (near < 0 || off(i, n) < off(near, n))) near = i;
            if (near >= 0) System.out.println("AMOUNT nearest " + names.get(b - 2) + " at " + (from * 4 + near % n * step) + " " + (from * 4 + near / n * step));
            for (int w = 0; w < 7; w++) all += fate.get(b * 8 + w);
            var line = new StringBuilder("AMOUNT fate " + names.get(b - 2) + ":");
            String[] what = {"placed", "river", "shore", "peak or cave", "other climate", "slope", "not flat enough"};
            for (int w = 0; w < 7; w++) line.append(String.format(java.util.Locale.ROOT, " %s %.1f %%,", what[w], 100.0 * fate.get(b * 8 + w) / Math.max(1, all)));
            if (all > 0) System.out.println(line);
        }
        System.exit(0);
    }

    /** How far a point is from the middle. */
    private static int off(int i, int n) {
        return Math.max(Math.abs(i % n - n / 2), Math.abs(i / n - n / 2));
    }

    private static void report(String title, byte[] map, int n, int step, List<String> names) {
        long[] count = new long[names.size() + 2];
        for (byte b : map) count[b]++;
        long land = map.length - count[0];
        System.out.printf("AMOUNT == %s: %.1f %% land%n", title, 100.0 * land / map.length);
        for (int b = 2; b < count.length; b++) {
            var sizes = patches(map, n, (byte) b);
            // the patch a place of the biome is in: big ones count by their area
            double weighted = sizes.stream().mapToDouble(s -> (double) s * s).sum() / Math.max(1, count[b]);
            long half = sizes.stream().filter(s -> across(s, step) >= 200).count();
            System.out.printf(java.util.Locale.ROOT, "AMOUNT %-28s %.3f %% of the world, %.3f %% of the land, %d patches of 200 blocks or more (%d in all), across: mean by area %.0f, largest %.0f%n",
                    names.get(b - 2), 100.0 * count[b] / map.length, 100.0 * count[b] / land, half, sizes.size(), across((long) weighted, step),
                    across(sizes.isEmpty() ? 0 : sizes.getLast(), step));
        }
    }

    /** The width of a round patch of that many points. */
    private static double across(long points, int step) {
        return 2 * Math.sqrt(points / Math.PI) * step;
    }

    /** The sizes of the connected patches of a biome, smallest first. */
    private static List<Long> patches(byte[] map, int n, byte biome) {
        var seen = new java.util.BitSet(map.length);
        var out = new ArrayList<Long>();
        var open = new ArrayDeque<Integer>();
        for (int i = 0; i < map.length; i++) {
            if (map[i] != biome || seen.get(i)) continue;
            seen.set(i);
            open.add(i);
            long size = 0;
            while (!open.isEmpty()) {
                int p = open.poll(), x = p % n, z = p / n;
                size++;
                for (int k = 0; k < 4; k++) {
                    int a = x + (k == 0 ? 1 : k == 1 ? -1 : 0), c = z + (k == 2 ? 1 : k == 3 ? -1 : 0), q = c * n + a;
                    if (a < 0 || c < 0 || a >= n || c >= n || map[q] != biome || seen.get(q)) continue;
                    seen.set(q);
                    open.add(q);
                }
            }
            out.add(size);
        }
        out.sort(null);
        return out;
    }
}
