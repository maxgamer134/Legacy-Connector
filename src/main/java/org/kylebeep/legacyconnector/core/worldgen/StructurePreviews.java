package org.kylebeep.legacyconnector.core.worldgen;

import com.google.common.collect.ImmutableList;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.GenerationChunkHolder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.StaticCache2D;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.status.ChunkDependencies;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.chunk.status.ChunkStep;
import org.kylebeep.legacyconnector.core.LegacyConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Builds each structure an old mod makes in code once on throwaway ground, so that it has a structure file ({@link LegacyStructureFiles}) before
 * anyone comes near one: a tower that stands only in the mod's own dimension had none, and a viewer showed other mods' files of that name instead.
 *
 * <p>The ground is a flat piece of land of its own that never belongs to the world, far from where anyone plays: a preview region
 * ({@link RegionChunks#preview}), from which nothing reaches the level. Its top block is that of the mod's biomes first (many a structure stands on
 * nothing else), then the game's own. A structure that stands on none of them gets its file when one is built in the world, as before.
 * One thread works them off, one after the other, while the game has memory and time to spare ({@link #waitForRoom}), and rests longer than it works.
 * It has the mod's lock meanwhile, so it ends a building at its next block when the server thread wants that lock ({@link LegacyModLocks#inSpareTime}),
 * and tries it again later, {@value #TRIES} times in all; and it ends one that has become too big for a file. Land no structure touched is used again ({@link PreviewGround}). Which ones stood on no ground is kept in the world
 * ({@link #NONE_FILE}): with the same mods and settings they do so again, and trying them at every start took half a minute of a processor core in a large pack.
 * Switch: {@code structures.previews}, off by default: the job builds under the mod's lock, and a server tick that needs the mod waits until a building
 * is done. Without {@code structures.files} it does nothing.
 */
public final class StructurePreviews {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Structures");
    /** Chunks around the middle one that a structure may use. */
    static final int REACH = 4;
    /** The first block of air above the ground. */
    static final int SURFACE = 64;
    private static final int FAR = 60_000;
    /** In the world's data folder: a mark of the mods and settings it was written with, then the structures that stood on no ground, one per line. */
    static final String NONE_FILE = "legacyconnector_structures_without_file.txt";
    private static final long WAIT_MS = 30_000, PAUSE_MS = 50;
    /** Nothing is built while a player has been in the game or a dimension for less than these ticks: the land around them is still being made. */
    static final int ARRIVING_TICKS = 2400;
    static final int TRIES = 3;
    /** It rests this many times as long as the last structure took: at most a quarter of a processor core. */
    private static final int REST = 3;
    /** Percent of the heap in use after a collection from which nothing is built: the game needs the rest itself. */
    static final int FULL = 60;
    /** A server whose ticks take longer than this has no time to spare. */
    static final long BUSY_NANOS = 40_000_000L;
    /** The server is watched this long before each structure; one that keeps up ticks {@value #TICKS} times at least. */
    private static final long WATCH_MS = 250;
    static final int TICKS = 3;
    /** Pieces of land kept for the next structure, the last used ones: a mod's structures are tried on the same few. */
    private static final int GROUNDS = 16;

    private StructurePreviews() {}

    /** The top block of a piece of land and its biome. */
    public record Ground(BlockState top, ResourceKey<Biome> biome) {}

    /** Called when the server has started. */
    public static void start(MinecraftServer server) {
        if (!LegacyConfig.structureFiles() || !LegacyConfig.structurePreviews() || LegacyStructureClasses.placeable().isEmpty()) return;
        Thread thread = new Thread(() -> work(server), "Legacy structure files");
        thread.setDaemon(true);
        thread.setPriority(Thread.MIN_PRIORITY);
        thread.setContextClassLoader(Thread.currentThread().getContextClassLoader());
        thread.start();
    }

    private static void work(MinecraftServer server) {
        int made = 0;
        List<String> none = new ArrayList<>(), big = new ArrayList<>(), stopped = new ArrayList<>();
        java.nio.file.Path file = server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).resolve("data").resolve(NONE_FILE);
        String mods = mark(modFiles(), net.neoforged.fml.loading.FMLPaths.CONFIGDIR.get());
        Set<String> before = read(file, mods), tried = new LinkedHashSet<>(before);
        Map<GroundKey, PreviewGround> land = new java.util.LinkedHashMap<>(16, 0.75F, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<GroundKey, PreviewGround> eldest) {
                return size() > GROUNDS;
            }
        };
        long worked = 0, allocated = allocated();
        try {
            if (!rest(() -> org.kylebeep.legacyconnector.core.Servers.live(server), WAIT_MS)) return;
            var todo = new java.util.ArrayDeque<>(LegacyStructureClasses.placeable().entrySet());
            Map<ResourceLocation, Integer> tries = new java.util.HashMap<>();
            for (Map.Entry<ResourceLocation, String> e; (e = todo.poll()) != null; ) {
                if (!org.kylebeep.legacyconnector.core.Servers.live(server)) return;
                ResourceLocation id = e.getKey();
                if (before.contains(id.toString()) || LegacyStructureFiles.present(server, id)) continue;
                if (!waitForRoom(server)) return;
                long begun = System.nanoTime();
                Result result = Result.NOTHING;
                boolean[] failed = {false};
                for (ServerLevel level : levels(server, id.getNamespace())) {
                    for (Ground ground : grounds(id.getNamespace())) {
                        if (!org.kylebeep.legacyconnector.core.Servers.live(server)) return;
                        result = build(land.computeIfAbsent(new GroundKey(level, ground), StructurePreviews::groundOf), level, id, e.getValue(), failed);
                        if (result != Result.NOTHING) break;
                    }
                    if (result != Result.NOTHING) break;
                }
                if (result == Result.BUILT) made++;
                else if (result == Result.STOPPED) {
                    if (tries.merge(id, 1, Integer::sum) < TRIES) todo.add(e);
                    else stopped.add(id.toString());
                }
                else if (result == Result.TOO_BIG) big.add(id.toString()); // as big on any other ground
                else none.add(id.toString());
                if (result == Result.TOO_BIG || result == Result.NOTHING && !failed[0]) tried.add(id.toString()); // after an error it is tried again
                long took = System.nanoTime() - begun;
                worked += took;
                if (!rest(server::isRunning, Math.max(PAUSE_MS, REST * took / 1_000_000))) return;
            }
        } catch (InterruptedException e) {
            return;
        } catch (RuntimeException | LinkageError e) {
            org.kylebeep.legacyconnector.core.degraded.Ledgers.swallowed("building structures for their files", null, e);
        } finally {
            if (!tried.equals(before)) write(file, mods, tried);
        }
        if (!big.isEmpty()) LOG.info("Structure files: {} too big for a file: {}", big.size(), big);
        if (!stopped.isEmpty()) LOG.info("Structure files: {} given up, the game needed their mods' turn each time; they get theirs when one is built in the world: {}", stopped.size(), stopped);
        if (worked > 0) LOG.info("Structure files: {} ms of work, {} MB of memory asked for", worked / 1_000_000, allocated() - allocated >> 20);
        if (made > 0 || !none.isEmpty()) {
            LOG.info("Structure files: {} built on throwaway ground; {} stand on none of it and get theirs when one is built in the world: {}", made, none.size(), none);
        }
    }

    /** Waits that long, or until a second after the server stopped (this thread holds its levels); false when it stopped. */
    static boolean rest(java.util.function.BooleanSupplier running, long ms) throws InterruptedException {
        long end = System.nanoTime() + ms * 1_000_000;
        for (long left; running.getAsBoolean() && (left = (end - System.nanoTime()) / 1_000_000) > 0; ) Thread.sleep(Math.min(left, 1000));
        return running.getAsBoolean();
    }

    /**
     * Returns once the game has room for a structure: memory left after its collections, a server that keeps up, and nobody who just arrived. False when the
     * server stops meanwhile.
     */
    private static boolean waitForRoom(MinecraftServer server) throws InterruptedException {
        boolean told = false;
        while (org.kylebeep.legacyconnector.core.Servers.live(server)) {
            int before = server.getTickCount();
            Thread.sleep(WATCH_MS);
            int left = org.kylebeep.legacyconnector.core.HeapWatch.livePercent();
            if (room(left, server.getAverageTickTimeNanos(), server.getTickCount() - before, youngest(server))) return true;
            if (left >= FULL && !told) {
                told = true;
                LOG.info("Structure files: waiting, {}% of the game's memory is in use", left);
            }
            Thread.sleep(1000);
        }
        return false;
    }

    /** {@code left}: percent of the heap in use after a collection; {@code ticks}: made while it was watched; {@code youngest}: see {@link #youngest}. */
    static boolean room(int left, long tickNanos, int ticks, int youngest) {
        return left < FULL && tickNanos < BUSY_NANOS && ticks >= TICKS && youngest >= ARRIVING_TICKS;
    }

    /** The ticks the player who came last has been where they are; without a player, those of the server. */
    private static int youngest(MinecraftServer server) {
        int out = server.getTickCount();
        // the list is changed by the server thread only and read by index: a player who leaves meanwhile is no reason to fail
        var players = server.getPlayerList().getPlayers();
        for (int i = players.size() - 1; i >= 0; i--) {
            try {
                out = Math.min(out, players.get(i).tickCount);
            } catch (IndexOutOfBoundsException e) {
                return 0;
            }
        }
        return out;
    }

    /** What this thread allocated so far, in bytes; 0 where Java does not count it. */
    private static long allocated() {
        return java.lang.management.ManagementFactory.getThreadMXBean() instanceof com.sun.management.ThreadMXBean threads
                && threads.isThreadAllocatedMemorySupported() ? threads.getThreadAllocatedBytes(Thread.currentThread().threadId()) : 0;
    }

    /** The mod files of this start with their sizes and dates: another set, or another build of one, may build what this one did not. */
    private static List<String> modFiles() {
        List<String> out = new ArrayList<>();
        for (var info : net.neoforged.fml.ModList.get().getModFiles()) {
            java.nio.file.Path path = info.getFile().getFilePath();
            String mark = "";
            try {
                mark = java.nio.file.Files.size(path) + "@" + java.nio.file.Files.getLastModifiedTime(path).toMillis();
            } catch (java.io.IOException | RuntimeException e) {
                // a jar inside another one: its name and version do
            }
            out.add(info.getFile().getFileName() + ":" + info.versionString() + ":" + mark);
        }
        java.util.Collections.sort(out);
        return out;
    }

    /**
     * The mods with the settings old mods keep in {@code .cfg}, {@code .conf} and {@code .properties} files: a mod told to use other blocks may build what
     * it did not. By their text without comments, since such files are written anew at every start, often with the date in a comment.
     */
    static String mark(List<String> mods, java.nio.file.Path config) {
        List<String> out = new ArrayList<>(mods);
        try (var files = java.nio.file.Files.walk(config)) {
            for (var file : files.filter(f -> f.toString().matches("(?i).*\\.(cfg|conf|properties)")).filter(java.nio.file.Files::isRegularFile).sorted().toList()) {
                out.add(config.relativize(file).toString());
                try {
                    for (String line : java.nio.file.Files.readString(file, java.nio.charset.StandardCharsets.ISO_8859_1).split("\\R")) {
                        if (!line.isBlank() && !line.stripLeading().startsWith("#")) out.add(line.strip());
                    }
                } catch (java.io.IOException e) {
                    // unreadable now: only its name counts
                }
            }
        } catch (java.io.IOException | java.io.UncheckedIOException e) {
            // no settings
        }
        return java.util.UUID.nameUUIDFromBytes(String.join("\n", out).getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString();
    }

    /** The structures an earlier start with the same mod files found no ground for; none when the mods changed. */
    static Set<String> read(java.nio.file.Path file, String mods) {
        try {
            if (!java.nio.file.Files.isRegularFile(file)) return Set.of();
            List<String> lines = java.nio.file.Files.readAllLines(file);
            return lines.isEmpty() || !lines.get(0).equals(mods) ? Set.of() : new LinkedHashSet<>(lines.subList(1, lines.size()));
        } catch (java.io.IOException | RuntimeException e) {
            return Set.of(); // tried again
        }
    }

    static void write(java.nio.file.Path file, String mods, Set<String> ids) {
        if (!java.nio.file.Files.isDirectory(file.getParent().getParent())) return; // the world was deleted meanwhile
        List<String> lines = new ArrayList<>();
        lines.add(mods);
        lines.addAll(ids);
        try {
            java.nio.file.Files.createDirectories(file.getParent());
            java.nio.file.Files.write(file, lines);
        } catch (java.io.IOException e) {
            LOG.debug("The structures without a file were not noted: {}", e.toString());
        }
    }

    /** The mod's own dimensions first: a structure may ask which one it is in. */
    private static List<ServerLevel> levels(MinecraftServer server, String namespace) {
        List<ServerLevel> out = new ArrayList<>();
        for (ServerLevel level : server.getAllLevels()) if (level.dimension().location().getNamespace().equals(namespace)) out.add(level);
        out.add(server.overworld());
        return out;
    }

    static Set<Ground> grounds(String namespace) {
        Set<Ground> out = new LinkedHashSet<>(LegacyStructureClasses.grounds(namespace));
        out.add(new Ground(Blocks.GRASS_BLOCK.defaultBlockState(), Biomes.PLAINS));
        out.add(new Ground(Blocks.SAND.defaultBlockState(), Biomes.DESERT));
        out.add(new Ground(Blocks.STONE.defaultBlockState(), Biomes.PLAINS));
        out.add(new Ground(Blocks.NETHERRACK.defaultBlockState(), Biomes.NETHER_WASTES));
        out.add(new Ground(Blocks.END_STONE.defaultBlockState(), Biomes.THE_END));
        return out;
    }

    enum Result { NOTHING, BUILT, TOO_BIG, STOPPED }

    private record GroundKey(ServerLevel level, Ground ground) {}

    private static PreviewGround groundOf(GroundKey key) {
        ServerLevel level = key.level();
        Registry<Biome> biomes = level.registryAccess().registryOrThrow(Registries.BIOME);
        Holder<Biome> biome = biomes.getHolder(key.ground().biome()).map(h -> (Holder<Biome>) h).orElseGet(() -> biomes.getHolderOrThrow(Biomes.PLAINS));
        // the mod's ground from y 48 up to the surface, stone under it, air above
        BlockState air = Blocks.AIR.defaultBlockState(), stone = Blocks.STONE.defaultBlockState(), top = key.ground().top();
        return new PreviewGround(level, y -> y >= SURFACE ? air : y >= SURFACE - 16 ? top : stone, biome, biomes);
    }

    private static Result build(PreviewGround ground, ServerLevel level, ResourceLocation id, String className, boolean[] failed) {
        BlockPos at = Land.CENTER.getBlockAt(8, SURFACE, 8);
        return build(new Land(level, ground), id, land -> LegacyStructureClasses.place(land, className, at, id.hashCode(), failed), failed);
    }

    /** {@code place}: the mod's own call. */
    static Result build(Land land, ResourceLocation id, java.util.function.Consumer<Land> place, boolean[] failed) {
        Result[] result = {Result.NOTHING};
        try {
            RegionChunks.previewing(land, () -> {
                LegacyStructureFiles.Run run = LegacyStructureFiles.beginPreview(land);
                land.run = run;
                try {
                    org.kylebeep.legacyconnector.core.LegacyModLocks.inSpareTime(() -> place.accept(land));
                } catch (StoppedRun stop) {
                    if (!stop.ends(land)) throw stop;
                    result[0] = LegacyStructureFiles.tooBig(run) ? Result.TOO_BIG : Result.STOPPED;
                    return;
                } finally {
                    land.run = null;
                    LegacyStructureFiles.end(run);
                }
                if (LegacyStructureFiles.isStructure(run)) {
                    LegacyStructureFiles.keep(run, id, null);
                    result[0] = Result.BUILT;
                } else if (LegacyStructureFiles.tooBig(run)) {
                    result[0] = Result.TOO_BIG;
                }
            });
        } catch (RuntimeException | LinkageError e) {
            failed[0] = true;
            LOG.debug("Preview of {} failed: {}", id, e.toString());
        } finally {
            land.giveBack();
        }
        return result[0];
    }

    /** The throwaway land: chunks of its own over holders without any, which is what makes it a preview. */
    public static final class Land extends WorldGenRegion {
        private static final ChunkPos CENTER = new ChunkPos(FAR, FAR);
        /** None of them ever has a chunk, so all lands share them. */
        private static final StaticCache2D<GenerationChunkHolder> HOLDERS = StaticCache2D.create(FAR, FAR, REACH, (x, z) -> new NoChunk(new ChunkPos(x, z)));
        private static final ChunkStep STEP = step();
        private final PreviewGround ground;
        /** The chunks this structure asked for; most ask for a few of them only. */
        private final Map<ChunkPos, ProtoChunk> chunks = new java.util.concurrent.ConcurrentHashMap<>();

        /** What is noted of the building while the mod's code runs. */
        private LegacyStructureFiles.Run run;
        private int steps;

        Land(ServerLevel level, PreviewGround ground) {
            this(level, ground, ground.take(CENTER));
        }

        private Land(ServerLevel level, PreviewGround ground, ProtoChunk center) {
            super(level, HOLDERS, STEP, center);
            this.ground = ground;
            chunks.put(CENTER, center);
        }

        private static ChunkStep step() {
            ImmutableList.Builder<ChunkStatus> near = ImmutableList.builder();
            for (int i = 0; i <= REACH; i++) near.add(ChunkStatus.CARVERS);
            ChunkDependencies all = new ChunkDependencies(near.build());
            return new ChunkStep(ChunkStatus.FEATURES, all, all, REACH, (context, s, cache, chunk) -> java.util.concurrent.CompletableFuture.completedFuture(chunk));
        }

        /** The block at that height past the chunks a generator may write in: the ground goes on. */
        public BlockState beyond(int y) {
            return ground.at(y);
        }

        /** Ends the mod's code when nothing comes of this building, or not now. Every block it reads or sets goes through here, those past the chunks too. */
        public void goOn() {
            if (run == null) return;
            if (LegacyStructureFiles.tooBig(run) || (++steps & 15) == 0 && org.kylebeep.legacyconnector.core.LegacyModLocks.spareTimeOver()) throw new StoppedRun(this);
        }

        /** The structure is done: the land it left alone is there for the next one. */
        void giveBack() {
            chunks.values().forEach(ground::giveBack);
        }

        @Override
        public ChunkAccess getChunk(int x, int z, ChunkStatus status, boolean must) {
            goOn();
            if (Math.abs(x - FAR) <= REACH && Math.abs(z - FAR) <= REACH) return chunks.computeIfAbsent(new ChunkPos(x, z), ground::take);
            return must ? super.getChunk(x, z, status, true) : null;
        }

        @Override
        public Holder<Biome> getUncachedNoiseBiome(int x, int y, int z) {
            return chunks.get(getCenter()).getNoiseBiome(x, y, z);
        }

        /** As the game's, but the level is not told: it keeps the beds, workstations and portals it hears of for its villages. */
        @Override
        public boolean setBlock(BlockPos pos, BlockState state, int flags, int limit) {
            if (!ensureCanWrite(pos)) return false;
            ChunkAccess chunk = getChunk(pos);
            chunk.setBlockState(pos, state, false);
            if (state.hasBlockEntity()) {
                var tile = org.kylebeep.legacyconnector.core.SwappedTiles.make(pos, state);
                if (tile != null) chunk.setBlockEntity(tile);
                else chunk.removeBlockEntity(pos);
            } else {
                chunk.removeBlockEntity(pos);
            }
            return true;
        }

        /** Mobs a structure comes with are not part of its file, and there is no world for them. */
        @Override
        public boolean addFreshEntity(net.minecraft.world.entity.Entity entity) {
            return true;
        }
    }

    private static final class NoChunk extends GenerationChunkHolder {
        NoChunk(ChunkPos pos) {
            super(pos);
        }

        @Override
        public int getTicketLevel() {
            return 0;
        }

        @Override
        public int getQueueLevel() {
            return 0;
        }
    }
}
