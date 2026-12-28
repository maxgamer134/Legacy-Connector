package org.kylebeep.legacyconnector.core.worldgen;

import com.mojang.serialization.Lifecycle;
import com.mojang.serialization.MapCodec;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterLists;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.WorldGenerationContext;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import org.kylebeep.legacyconnector.GameForTests;

/**
 * World generation without a game: the vanilla overworld generator with its real settings (biomes, noise, aquifers, surface) and the terrain code of legacy mods on
 * it, for an area of chunks. Writes a height map, a cut through the land and the counts that matter (did the old code run, what did it change, does the generator
 * know the height the land got). No level, no server, no structures or features; seconds instead of a game start ({@code ./gradlew worldSim}, wiki Development).
 */
public final class WorldSim {
    static final LevelHeightAccessor HEIGHT = LevelHeightAccessor.create(-64, 384);

    /** A legacy version's side of the simulation. */
    public interface Old {
        /** The mod's biome classes that can be laid into the land. */
        List<String> biomes();

        /** Makes {@code biome} the one of the patch; false (and says why) when its class cannot be made outside the game. */
        boolean use(String biome, Area area);

        /** The version's surface event, before the game paints the surface; true when a handler refused the game's own surface. */
        boolean before(ProtoChunk chunk, Area area);

        /** The biome's own surface pass, after the game's. */
        void after(ProtoChunk chunk, Area area);

        /** The mods' registered generators whose class name contains {@code which}, for one chunk of the finished land; their names. */
        default List<String> generate(LevelAccessor land, int chunkX, int chunkZ, Area area, String which) {
            return List.of();
        }
    }

    /** The finished land as a level: reads and writes its chunks, air past them. */
    static LevelAccessor level(ProtoChunk[] land, int chunks, int x0, int z0, java.util.function.BiConsumer<BlockPos, net.minecraft.world.level.block.state.BlockState> wrote) {
        var random = net.minecraft.util.RandomSource.create(0);
        return (LevelAccessor) java.lang.reflect.Proxy.newProxyInstance(LevelAccessor.class.getClassLoader(), new Class<?>[] {LevelAccessor.class}, (proxy, method, args) -> {
            String name = method.getName();
            if (args != null && args.length > 0 && args[0] instanceof BlockPos p && (name.equals("getBlockState") || name.equals("getFluidState") || name.equals("setBlock"))) {
                int cx = p.getX() - x0 >> 4, cz = p.getZ() - z0 >> 4;
                var chunk = cx < 0 || cz < 0 || cx >= chunks || cz >= chunks || HEIGHT.isOutsideBuildHeight(p) ? null : land[cz * chunks + cx];
                if (!name.equals("setBlock")) {
                    var state = chunk == null ? Blocks.AIR.defaultBlockState() : chunk.getBlockState(p);
                    return name.equals("getBlockState") ? state : state.getFluidState();
                }
                if (chunk == null) return false;
                chunk.setBlockState(p, (net.minecraft.world.level.block.state.BlockState) args[1], false ? 64 : 0);
                wrote.accept(p, (net.minecraft.world.level.block.state.BlockState) args[1]);
                return true;
            }
            if (name.equals("getHeight") && args != null && args.length == 3) {
                int x = (int) args[1], z = (int) args[2], cx = x - x0 >> 4, cz = z - z0 >> 4;
                return cx < 0 || cz < 0 || cx >= chunks || cz >= chunks ? HEIGHT.getMinY()
                        : land[cz * chunks + cx].getHeight((Heightmap.Types) args[0], x & 15, z & 15) + 1;
            }
            if (name.equals("getHeight") && (args == null || args.length == 0)) return HEIGHT.getHeight();
            if (name.equals("getMinBuildHeight")) return HEIGHT.getMinY();
            if (name.equals("getRandom")) return random;
            if (name.equals("hasChunk") || name.equals("hasChunkAt") || name.equals("isAreaLoaded")) return true;
            if (method.isDefault()) return java.lang.reflect.InvocationHandler.invokeDefault(proxy, method, args);
            return method.getReturnType() == boolean.class ? (Object) false : method.getReturnType() == int.class ? (Object) 0
                    : method.getReturnType() == long.class ? (Object) 0L : null;
        });
    }

    /** The land under simulation: which columns are in the patch of the old biome. */
    public static final class Area {
        public final long seed;
        final int cx, cz;
        final double radius;
        final BiomeSource biomes;
        final Climate.Sampler sampler;
        /** Mods ask for the biomes far around every column. */
        private final java.util.Map<Long, Holder<Biome>> known = new java.util.concurrent.ConcurrentHashMap<>();

        Area(long seed, int cx, int cz, double radius, BiomeSource biomes, Climate.Sampler sampler) {
            this.seed = seed;
            this.cx = cx;
            this.cz = cz;
            this.radius = radius;
            this.biomes = biomes;
            this.sampler = sampler;
        }

        /** The patch: a round one with a ragged edge, in the 4 block steps biomes have. */
        public boolean mine(int x, int z) {
            double dx = (x >> 2 << 2) + 2 - cx, dz = (z >> 2 << 2) + 2 - cz, angle = Math.atan2(dz, dx);
            return Math.hypot(dx, dz) < radius * (1 + 0.18 * Math.sin(3 * angle + 1) + 0.1 * Math.sin(7 * angle));
        }

        /** The game's own biome of a column at sea level. */
        public Holder<Biome> vanilla(int x, int z) {
            return known.computeIfAbsent(ChunkPos.pack(x >> 2, z >> 2), k -> biomes.getNoiseBiome(x >> 2, 15, z >> 2, sampler));
        }
    }

    /** The game's biomes; the patch counts as plains for the game's own surface rules. */
    private static final class Source extends BiomeSource {
        final BiomeSource game;
        final MappedRegistry<Biome> registry;

        Source(BiomeSource game, MappedRegistry<Biome> registry) {
            this.game = game;
            this.registry = registry;
        }

        @Override
        protected MapCodec<? extends BiomeSource> codec() {
            throw new UnsupportedOperationException();
        }

        @Override
        protected Stream<Holder<Biome>> collectPossibleBiomes() {
            return registry.listElements().map(h -> h);
        }

        @Override
        public Holder<Biome> getNoiseBiome(int x, int y, int z, Climate.Sampler sampler) {
            return registry.getOrThrow(game.getNoiseBiome(x, y, z, sampler).unwrapKey().orElseThrow());
        }
    }

    private static final class NoStructures extends StructureManager {
        NoStructures() {
            super(null, null, null);
        }

        @Override
        public List<StructureStart> startsForStructure(ChunkPos pos, Predicate<Structure> which) {
            return List.of();
        }
    }

    final long seed;
    final MappedRegistry<Biome> registry = new MappedRegistry<>(Registries.BIOME, Lifecycle.stable());
    final NoiseBasedChunkGenerator generator;
    final RandomState random;
    final Source source;
    final HolderLookup.Provider game;
    private final StructureManager structures = new NoStructures();

    public WorldSim(long seed) {
        this.seed = seed;
        game = VanillaRegistries.createLookup();
        game.lookupOrThrow(Registries.BIOME).listElements().forEach(b -> registry.register(b.key(), b.value(), RegistrationInfo.BUILT_IN));
        registry.freeze();
        var preset = game.lookupOrThrow(Registries.MULTI_NOISE_BIOME_SOURCE_PARAMETER_LIST).getOrThrow(MultiNoiseBiomeSourceParameterLists.OVERWORLD);
        source = new Source(MultiNoiseBiomeSource.createFromPreset(preset), registry);
        var settings = game.lookupOrThrow(Registries.NOISE_SETTINGS).getOrThrow(NoiseGeneratorSettings.OVERWORLD);
        generator = new NoiseBasedChunkGenerator(source, settings);
        random = RandomState.create(settings.value(), game.lookupOrThrow(Registries.NOISE), seed);
    }

    /** A chunk with the game's biomes and its bare stone, water and air. */
    ProtoChunk noise(int cx, int cz) {
        var chunk = new ProtoChunk(new ChunkPos(cx, cz), UpgradeData.EMPTY, HEIGHT, registry, null);
        chunk.fillBiomesFromNoise(source, random.sampler());
        chunk.setPersistedStatus(ChunkStatus.BIOMES);
        generator.fillFromNoise(Blender.empty(), random, structures, chunk).join();
        chunk.setPersistedStatus(ChunkStatus.NOISE);
        return chunk;
    }

    void surface(ProtoChunk chunk) {
        generator.buildSurface(chunk, new WorldGenerationContext(generator, HEIGHT), random, structures,
                new BiomeManager((x, y, z) -> source.getNoiseBiome(x, y, z, random.sampler()), BiomeManager.obfuscateSeed(seed)), registry, Blender.empty());
    }

    static int top(ProtoChunk chunk, int x, int z) {
        return chunk.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x & 15, z & 15);
    }

    private static boolean solid(BlockState s) {
        return !s.isAir() && s.getFluidState().isEmpty();
    }

    /** One bit a place: whether something solid is there. */
    private static long[] solids(ProtoChunk chunk) {
        var out = new long[256 * 6];
        var pos = new BlockPos.MutableBlockPos();
        int bx = chunk.getPos().getMinBlockX(), bz = chunk.getPos().getMinBlockZ();
        for (int i = 0; i < 256; i++) {
            for (int y = 0; y < 384; y++) if (solid(chunk.getBlockState(pos.set(bx + (i & 15), y - 64, bz + (i >> 4))))) out[i * 6 + (y >> 6)] |= 1L << y;
        }
        return out;
    }

    /**
     * What the old code did in one area, in columns. {@code wrong}: columns (one in 25 is asked) whose top the generator answers more than a block away from the
     * land's; {@code wrongAhead}: the same with the old land known ahead ({@link OldLand}), as a world asks.
     */
    public record Result(int columns, int mine, int eventShaped, int eventOutside, int passShaped, int maxChange, int wrong, int maxWrong, int wrongAhead,
            int maxWrongAhead, double noiseMs, double oldMs) {}

    Result run(Old old, Area area, int chunks, Path out, String name) throws Exception {
        int n = chunks * 16, x0 = (area.cx >> 4) - chunks / 2 << 4, z0 = (area.cz >> 4) - chunks / 2 << 4;
        var land = new ProtoChunk[chunks * chunks];
        long start = System.nanoTime();
        IntStream.range(0, land.length).parallel().forEach(i -> land[i] = noise((x0 >> 4) + i % chunks, (z0 >> 4) + i / chunks));
        double noiseMs = (System.nanoTime() - start) / 1e6 / land.length;
        int mine = 0, event = 0, outside = 0, pass = 0, change = 0, wrong = 0, maxWrong = 0;
        long oldNanos = 0;
        var plain = new int[n * n];
        var tops = new int[n * n];
        for (int i = 0; i < land.length; i++) {
            var chunk = land[i];
            int bx = chunk.getPos().getMinBlockX(), bz = chunk.getPos().getMinBlockZ();
            for (int c = 0; c < 256; c++) plain[(bz - z0 + (c >> 4)) * n + bx - x0 + (c & 15)] = top(chunk, c & 15, c >> 4);
            long[] was = solids(chunk);
            long t = System.nanoTime();
            boolean denied = old.before(chunk, area);
            oldNanos += System.nanoTime() - t;
            long[] shaped = solids(chunk);
            if (!denied) surface(chunk);
            long[] painted = solids(chunk);
            t = System.nanoTime();
            old.after(chunk, area);
            oldNanos += System.nanoTime() - t;
            long[] end = solids(chunk);
            for (int c = 0; c < 256; c++) {
                boolean in = area.mine(bx + (c & 15), bz + (c >> 4)), byEvent = false, byPass = false;
                for (int w = 0; w < 6; w++) {
                    byEvent |= was[c * 6 + w] != shaped[c * 6 + w];
                    byPass |= painted[c * 6 + w] != end[c * 6 + w];
                }
                if (in) mine++;
                if (byEvent) event++;
                if (byEvent && !in) outside++;
                if (byPass) pass++;
                int at = (bz - z0 + (c >> 4)) * n + bx - x0 + (c & 15);
                tops[at] = top(chunk, c & 15, c >> 4);
                if (byEvent || byPass) change = Math.max(change, Math.abs(tops[at] - plain[at]));
            }
        }
        int columns = n * n;
        System.out.println("SIM   steps of 8 blocks or more, 4 blocks on: " + steep(tops, n, x0, z0, area) + ", the same land without the old code " + steep(plain, n, x0, z0, area));
        // the height a structure, a map or distant terrain is told before the land exists
        var ahead = new OldLand.Land(new OldLand.Maker() {
            @Override
            public net.minecraft.world.level.chunk.ChunkAccess bare(int cx, int cz) {
                return noise(cx, cz);
            }

            @Override
            public void shape(net.minecraft.world.level.chunk.ChunkAccess chunk) {
                old.before((ProtoChunk) chunk, area);
            }
        });
        int wrongAhead = 0, maxWrongAhead = 0;
        for (int z = 2; z < n; z += 5) for (int x = 2; x < n; x += 5) {
            int told = generator.getBaseHeight(x0 + x, z0 + z, Heightmap.Types.WORLD_SURFACE_WG, HEIGHT, random) - 1, off = Math.abs(told - tops[z * n + x]);
            if (off > 1) wrong++;
            maxWrong = Math.max(maxWrong, off);
            var shaped = ahead.answer(HEIGHT, x0 + x, z0 + z, null, Heightmap.Types.WORLD_SURFACE_WG.isOpaque());
            off = Math.abs((shaped == null ? told : shaped.orElse(HEIGHT.getMinY()) - 1) - tops[z * n + x]);
            if (off > 1) wrongAhead++;
            if (off > 1 && wrongAhead <= 24) System.out.println("SIM   " + (x0 + x) + " " + (z0 + z) + " in chunk " + (x0 + x & 15) + " " + (z0 + z & 15) + ": land " + tops[z * n + x] + ", ahead "
                    + (shaped == null ? "the game's own " + told : "" + (shaped.orElse(HEIGHT.getMinY()) - 1)));
            maxWrongAhead = Math.max(maxWrongAhead, off);
        }
        if (out != null) {
            Files.createDirectories(out);
            map(tops, n, x0, z0, area, out.resolve(name + "-map.png").toFile());
            cut(land, chunks, n, x0, z0, area.cz, area, out.resolve(name + "-cut.png").toFile());
        }
        String which = System.getProperty("sim.generators", "");
        if (!which.isEmpty()) populate(old, area, land, chunks, x0, z0, which, tops, out, name);
        return new Result(columns, mine, event, outside, pass, change, wrong, maxWrong, wrongAhead, maxWrongAhead, noiseMs, oldNanos / 1e6 / land.length);
    }

    /** The registered generators over the finished land, chunk by chunk as a world makes them; pictures of the land with what they built. */
    private void populate(Old old, Area area, ProtoChunk[] land, int chunks, int x0, int z0, String which, int[] tops, Path out, String name) throws Exception {
        int n = chunks * 16;
        var rows = new int[n];
        var floating = new java.util.HashSet<BlockPos>();
        int[] written = {0};
        var level = level(land, chunks, x0, z0, (p, state) -> {
            written[0]++;
            if (state.isAir() || p.getY() <= tops[(p.getZ() - z0) * n + p.getX() - x0] + 3) return;
            rows[p.getZ() - z0]++;
            floating.add(p.immutable());
        });
        long t = System.nanoTime();
        List<String> ran = List.of();
        for (int cz = 1; cz < chunks - 1; cz++) for (int cx = 1; cx < chunks - 1; cx++) ran = old.generate(level, (x0 >> 4) + cx, (z0 >> 4) + cz, area, which);
        int best = 0;
        for (int i = 0; i < n; i++) if (rows[i] > rows[best]) best = i;
        var after = new int[n * n];
        for (int i = 0; i < after.length; i++) after[i] = top(land[(i / n >> 4) * chunks + (i % n >> 4)], i % n & 15, i / n & 15);
        int high = floating.stream().mapToInt(BlockPos::getY).max().orElse(0);
        System.out.printf("SIM   generators %s: %d blocks written, %d over the land in %d groups, up to y %d, %.1f ms a chunk%n", ran, written[0], floating.size(), groups(floating), high,
                (System.nanoTime() - t) / 1e6 / ((chunks - 2) * (chunks - 2)));
        if (out == null) return;
        map(after, n, x0, z0, area, out.resolve(name + "-built-map.png").toFile());
        cut(land, chunks, n, x0, z0, z0 + best, area, out.resolve(name + "-built-cut.png").toFile());
    }

    /** Of the patch's places in a grid of 4 blocks, those with a neighbour east or south 8 blocks or more higher or lower; and the lowest and highest top. */
    private static String steep(int[] tops, int n, int x0, int z0, Area area) {
        int places = 0, steep = 0, low = Integer.MAX_VALUE, high = Integer.MIN_VALUE;
        for (int z = 0; z + 4 < n; z += 4) for (int x = 0; x + 4 < n; x += 4) {
            if (!area.mine(x0 + x, z0 + z)) continue;
            int h = tops[z * n + x];
            places++;
            if (Math.abs(tops[z * n + x + 4] - h) >= 8 || Math.abs(tops[(z + 4) * n + x] - h) >= 8) steep++;
            low = Math.min(low, h);
            high = Math.max(high, h);
        }
        return String.format(java.util.Locale.ROOT, "%d of %d places (%.1f %%), tops %d to %d", steep, places, 100.0 * steep / Math.max(1, places), low, high);
    }

    /** How many separate things the blocks make. */
    private static int groups(java.util.Set<BlockPos> blocks) {
        var left = new java.util.HashSet<>(blocks);
        int groups = 0;
        while (!left.isEmpty()) {
            var open = new java.util.ArrayDeque<BlockPos>();
            var first = left.iterator().next();
            left.remove(first);
            open.add(first);
            groups++;
            while (!open.isEmpty()) {
                var p = open.poll();
                for (BlockPos q : BlockPos.betweenClosed(p.offset(-1, -1, -1), p.offset(1, 1, 1))) if (left.remove(q)) open.add(q.immutable());
            }
        }
        return groups;
    }

    /** The land from above: brighter is higher, shaded from the north west, water blue, the patch's edge red. */
    private static void map(int[] tops, int n, int x0, int z0, Area area, File file) throws Exception {
        var img = new BufferedImage(n * 2, n * 2, BufferedImage.TYPE_INT_RGB);
        for (int z = 0; z < n; z++) for (int x = 0; x < n; x++) {
            int h = tops[z * n + x], nw = tops[Math.max(0, z - 1) * n + Math.max(0, x - 1)];
            double light = Math.max(0.35, Math.min(1.25, 0.95 + (h - nw) * 0.06));
            int v = (int) Math.max(40, Math.min(230, 60 + (h - 55) * 1.5));
            int r = (int) (v * light), g = (int) (Math.min(255, v + 18) * light), b = (int) (v * 0.8 * light);
            if (h <= 62) { r = 40; g = 80; b = 190; }
            boolean in = area.mine(x0 + x, z0 + z);
            if (in != area.mine(x0 + x + 1, z0 + z) || in != area.mine(x0 + x, z0 + z + 1)) { r = 230; g = 40; b = 40; }
            int rgb = Math.min(255, r) << 16 | Math.min(255, g) << 8 | Math.min(255, b);
            img.setRGB(x * 2, z * 2, rgb); img.setRGB(x * 2 + 1, z * 2, rgb); img.setRGB(x * 2, z * 2 + 1, rgb); img.setRGB(x * 2 + 1, z * 2 + 1, rgb);
        }
        javax.imageio.ImageIO.write(img, "png", file);
    }

    /** The land cut open from west to east at {@code z}, y 20 to 256. */
    private static void cut(ProtoChunk[] land, int chunks, int n, int x0, int z0, int z, Area area, File file) throws Exception {
        var img = new BufferedImage(n * 3, 236 * 3, BufferedImage.TYPE_INT_RGB);
        var pos = new BlockPos.MutableBlockPos();
        for (int x = 0; x < n; x++) for (int y = 20; y < 256; y++) {
            var s = land[(z - z0 >> 4) * chunks + (x >> 4)].getBlockState(pos.set(x0 + x, y, z));
            int rgb = s.isAir() ? 0xBFD9F2 : s.is(Blocks.WATER) ? 0x2B55C4 : s.is(Blocks.GRASS_BLOCK) ? 0x4CA33A : s.is(Blocks.DIRT) ? 0x80562F
                    : s.is(Blocks.STONE) || s.is(Blocks.DEEPSLATE) ? 0x7D7D7D : s.is(Blocks.SAND) ? 0xE0D59A : s.is(Blocks.LAVA) ? 0xE8641B : 0xB060C0;
            if (area.mine(x0 + x, z) != area.mine(x0 + x + 1, z) && s.isAir()) rgb = 0xE02828;
            for (int a = 0; a < 3; a++) for (int b = 0; b < 3; b++) img.setRGB(x * 3 + a, (255 - y) * 3 + b, rgb);
        }
        javax.imageio.ImageIO.write(img, "png", file);
    }

    /** A place for the patch: ordinary land near the start, with the sea beside it when {@code coast}. */
    int[] place(Area any, boolean coast) {
        for (int ring = 0; ring < 40; ring++) for (int i = 0; i < 8; i++) {
            int x = (int) (Math.cos(i * Math.PI / 4) * ring * 200), z = (int) (Math.sin(i * Math.PI / 4) * ring * 200), sea = 0, land = 0;
            for (int dx = -160; dx <= 160; dx += 40) for (int dz = -160; dz <= 160; dz += 40) {
                if (any.vanilla(x + dx, z + dz).unwrapKey().orElseThrow().identifier().getPath().contains("ocean")) sea++;
                else land++;
            }
            if (coast ? sea >= 12 && land >= 45 : sea == 0) return new int[] {x, z};
        }
        return new int[] {0, 0};
    }

    /** A place in the middle of a river with land on both sides ({@code -Dsim.river=true}). */
    int[] river(Area any) {
        for (int ring = 1; ring < 200; ring++) for (int i = 0; i < 16; i++) {
            int x = (int) (Math.cos(i * Math.PI / 8) * ring * 100), z = (int) (Math.sin(i * Math.PI / 8) * ring * 100), river = 0, sea = 0;
            if (!any.vanilla(x, z).unwrapKey().orElseThrow().identifier().getPath().equals("river")) continue;
            for (int dx = -160; dx <= 160; dx += 20) for (int dz = -160; dz <= 160; dz += 20) {
                String there = any.vanilla(x + dx, z + dz).unwrapKey().orElseThrow().identifier().getPath();
                if (there.contains("ocean")) sea++;
                else if (there.equals("river")) river++;
            }
            if (sea == 0 && river >= 25 && river < 80) return new int[] {x, z};
        }
        return new int[] {0, 0};
    }

    /** {@code <version> <out folder> <seed> <chunks> <radius> <biome class part or "all"> <jar>...} */
    public static void main(String[] args) throws Exception {
        long t = System.nanoTime();
        var out = Path.of(args[1]);
        // mods ask for the game's folder when their classes load
        if (net.neoforged.fml.loading.FMLPaths.GAMEDIR.get() == null) {
            net.neoforged.fml.loading.FMLPaths.loadAbsolutePaths(java.nio.file.Files.createDirectories(out.toAbsolutePath().resolve("game")));
        }
        GameForTests.entities();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        var sim = new WorldSim(Long.parseLong(args[2]));
        int chunks = Integer.parseInt(args[3]);
        double radius = Double.parseDouble(args[4]);
        var jars = new ArrayList<Path>();
        for (int i = 6; i < args.length; i++) jars.add(Path.of(args[i]));
        String side = args[0].equals("1.12.2") ? "org.kylebeep.legacyconnector.v1_12_2.bridge.SimOld1122" : "org.kylebeep.legacyconnector.v1_7_10.bridge.SimOld1710";
        var old = (Old) Class.forName(side).getConstructor(List.class).newInstance(jars);
        System.out.printf("SIM ready in %.1f s; biomes with terrain code: %s%n", (System.nanoTime() - t) / 1e9, old.biomes());
        var any = new Area(sim.seed, 0, 0, 0, sim.source, sim.random.sampler());
        int[] at = Boolean.getBoolean("sim.river") ? sim.river(any) : sim.place(any, true);
        for (String biome : old.biomes()) {
            if (!args[5].equals("all") && !biome.contains(args[5])) continue;
            var area = new Area(sim.seed, at[0], at[1], radius, sim.source, sim.random.sampler());
            if (!old.use(biome, area)) continue;
            String name = biome.substring(biome.lastIndexOf('.') + 1);
            System.out.println("SIM " + name + " at " + at[0] + " " + at[1] + ": " + sim.run(old, area, chunks, out, name));
        }
        System.out.printf("SIM done in %.1f s%n", (System.nanoTime() - t) / 1e9);
        System.exit(0);
    }
}
