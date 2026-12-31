package org.kylebeep.legacyconnector.v1_12_2.dimension;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraft.world.chunk.Chunk;
import legacyconnector.v1_12_2.net.minecraft.world.chunk.ChunkPrimer;
import legacyconnector.v1_12_2.net.minecraft.world.gen.IChunkGenerator;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Chunk generator of a 1.12.2 mod dimension: runs the {@code IChunkGenerator} of the mod's {@code WorldProvider}. Terrain comes from
 * {@code generateChunk} (the primer's states converted into the proto chunk through the block bridge, on a worker thread), trees,
 * structures and ores from {@code populate} plus the mods' {@code IWorldGenerator}s, run on the generation region (the mod's world
 * object writes into the region on that thread, see {@code World.mcc$enterRegion}).
 */
public class LegacyChunkGenerator1122 extends ChunkGenerator implements org.kylebeep.legacyconnector.core.worldgen.LevelBoundGenerator, org.kylebeep.legacyconnector.core.worldgen.LegacyPopulation,
        org.kylebeep.legacyconnector.core.worldgen.OldStructures, org.kylebeep.legacyconnector.core.worldgen.NetherAdditions.Host {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Dimensions");
    public static final MapCodec<LegacyChunkGenerator1122> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.INT.fieldOf("dimension").forGetter(g -> g.dimension),
            BiomeSource.CODEC.fieldOf("biome_source").forGetter(g -> g.biomeSource),
            Codec.STRING.optionalFieldOf("world_type", "").forGetter(g -> g.worldType)).apply(i, LegacyChunkGenerator1122::new));

    private final int dimension;
    /** Name of the legacy world type this generator is the overworld of ("" for a mod dimension; then {@code dimension} is its id, else 0). */
    private final String worldType;
    private volatile IChunkGenerator legacy;
    private volatile net.minecraft.server.level.ServerLevel attached;
    /** The level whose world the mod's generator was made over. */
    private volatile net.minecraft.server.level.ServerLevel legacyLevel;
    private boolean failed;

    public LegacyChunkGenerator1122(int dimension, BiomeSource biomeSource) {
        this(dimension, biomeSource, "");
    }

    public LegacyChunkGenerator1122(int dimension, BiomeSource biomeSource, String worldType) {
        super(biomeSource);
        this.dimension = dimension;
        this.worldType = worldType;
    }

    /** What the land of a replaced Nether gets of the modern game (set as the level is built), or null. */
    private volatile org.kylebeep.legacyconnector.core.worldgen.NetherAdditions additions;

    public LegacyChunkGenerator1122 mcc$adding(org.kylebeep.legacyconnector.core.worldgen.NetherAdditions additions) {
        this.additions = additions;
        return this;
    }

    @Override
    public org.kylebeep.legacyconnector.core.worldgen.NetherAdditions mcc$netherAdditions() {
        return additions;
    }

    /** The world generators of old mods of other versions, around this version's own ({@code LegacyGenerators.ofOtherVersions}). */
    public void mcc$otherGenerators(WorldGenLevel level, int chunkX, int chunkZ, boolean before) {
        org.kylebeep.legacyconnector.core.worldgen.LegacyGenerators.ofOtherVersions(level, dimension, chunkX, chunkZ,
                legacyconnector.v1_12_2.net.minecraftforge.fml.common.IWorldGenerator.class, before);
    }

    /** All land of a replaced Nether counts as the game's plain Nether for the modern features and structures. */
    @Override
    public net.minecraft.world.level.biome.BiomeGenerationSettings getBiomeGenerationSettings(net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome> biome) {
        return additions != null ? additions.settings() : super.getBiomeGenerationSettings(biome);
    }

    @Override
    public void createStructures(net.minecraft.core.RegistryAccess registries, net.minecraft.world.level.chunk.ChunkGeneratorStructureState state, StructureManager structures,
            ChunkAccess chunk, net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager templates) {
        super.createStructures(registries, state, structures, chunk, templates);
        if (additions != null) org.kylebeep.legacyconnector.core.worldgen.NetherAdditions.withoutFortress(chunk);
    }

    /** What the game itself finds; the fortresses of a replaced Nether are the mod's. */
    private com.mojang.datafixers.util.Pair<BlockPos, net.minecraft.core.Holder<net.minecraft.world.level.levelgen.structure.Structure>> modernStructure(
            net.minecraft.server.level.ServerLevel level, net.minecraft.core.HolderSet<net.minecraft.world.level.levelgen.structure.Structure> structures, BlockPos pos,
            int radius, boolean skipKnown) {
        var asked = additions == null ? structures : org.kylebeep.legacyconnector.core.worldgen.NetherAdditions.locatable(structures);
        return asked.size() == 0 ? null : super.findNearestMapStructure(level, asked, pos, radius, skipKnown);
    }

    /** The legacy world type of a world preset whose overworld this generates ("" for a mod dimension). */
    public String mcc$worldType() {
        return worldType;
    }

    /**
     * Creates the mod's generator for the overworld of a world type with its own generator right when the level exists (before its
     * {@code WorldEvent.Load}: RTG reads {@code world.getChunkProvider().chunkGenerator} there). No-op for other levels.
     */
    public static void attach(net.minecraft.server.level.ServerLevel level) {
        if (level.getChunkSource().getGenerator() instanceof LegacyChunkGenerator1122 g) {
            if (!g.worldType.isEmpty()) g.attachTo(level);
            // a mod dimension's generator works on the level it was made for: two levels of one dimension id (the named key and the numeric
            // alias of an upgraded save) must not share the level the id resolves to, or a decoration reads the other level from a worker
            // thread and the server waits for itself (#526)
            else g.bind(level);
        } else if (level.getChunkSource().getGenerator() instanceof SwitchGenerator1122 s) {
            s.attach(level);
        }
    }

    /** The generators that belong to a level: registries that outlive a stopped server hold them, and they must not hold its levels. */
    private static final java.util.Set<LegacyChunkGenerator1122> ATTACHED =
            java.util.Collections.newSetFromMap(new com.google.common.collect.MapMaker().weakKeys().makeMap());

    static {
        org.kylebeep.legacyconnector.core.LevelReleases.onServerStopped(server -> {
            for (LegacyChunkGenerator1122 g : ATTACHED) {
                var level = g.attached != null ? g.attached : g.legacyLevel;
                if (level != null && level.getServer() != server) continue;
                g.attached = null;
                g.legacyLevel = null;
                g.laneCheck = null;
                ATTACHED.remove(g);
            }
        });
    }

    void attachTo(net.minecraft.server.level.ServerLevel level) {
        attached = level;
        ATTACHED.add(this);
        legacy();
    }

    /**
     * A mod dimension's generator belongs to the level that loads with it. Its id alone names one level, and an upgraded save can load
     * two levels of one id (the named key and the old {@code legacyconnector:dim_<id>}). Without this, the generator of the second level
     * built its terrain and decoration over the first level's world: decoration on a worker then waited on that other level, whose
     * chunk queue nothing ran while the server thread waited on this one, and the server froze. A mod generator already made over
     * another level is made again over this one.
     */
    synchronized void bind(net.minecraft.server.level.ServerLevel level) {
        if (attached != null) return;
        attached = level;
        ATTACHED.add(this);
        if (legacy != null && legacyLevel != level) {
            LOG.info("1.12.2 dimension {}: its generator is made again over its own level {} (it was made over {})", dimension,
                    level.dimension().location(), legacyLevel == null ? "another level" : legacyLevel.dimension().location());
            drop();
        }
    }

    /** Forgets the mod's generator and what was found out with it. */
    private void drop() {
        legacy = null;
        failed = false;
        LaneCheck running = laneCheck;
        if (running != null) running.cancelled = true;
        laneCheck = null;
        idleLanes.clear();
        lanesMade.set(0);
        lanesChecked = 0;
        lanesOff = false;
        synchronized (predictedChunks) {
            predictedChunks.clear();
        }
    }

    @Override
    public synchronized void releaseLevel(net.minecraft.server.level.ServerLevel level) {
        if (attached != null && attached != level) return;
        attached = null;
        legacyLevel = null;
        terrainRandom = null;
        terrainRandomOf = null;
        drop();
    }

    @Override
    protected MapCodec<? extends ChunkGenerator> codec() {
        return CODEC;
    }

    private volatile Object relief;

    /** The extra relief of this dimension ({@code worldgen.dimensionRelief}), or null; resolved once its level exists. */
    private org.kylebeep.legacyconnector.core.terrain.DimensionRelief relief() {
        Object r = relief;
        if (r == null) {
            var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
            var level = attached != null ? attached : server == null ? null : Dimensions1122.level(server, dimension);
            if (level == null) return null;
            var made = org.kylebeep.legacyconnector.core.terrain.DimensionRelief.of(level.dimension().location().toString(), level.getSeed());
            relief = r = made == null ? Boolean.FALSE : made;
            if (made != null) LOG.info("1.12.2 dimension {} ({}): extra terrain relief on (worldgen.dimensionRelief)", dimension, level.dimension().location());
        }
        return r instanceof org.kylebeep.legacyconnector.core.terrain.DimensionRelief d ? d : null;
    }

    /**
     * Terrain lanes: more instances of the mod's chunk generator (made like the first one, by the dimension's world provider), so chunks
     * build their terrain in parallel on the generation threads (C2ME's or the game's). A 1.12 generator keeps most of its working state
     * (random, noise buffers, carvers, structure maps) in its own fields, but mods also keep per-chunk state on shared objects (biomes
     * are singletons: the Betweenlands' biome generators hold their noise and the chunk's biome grid), and then two instances at once
     * build wrong terrain. So a dimension earns lanes: {@link LaneCheck} builds test chunks on one instance and again on several at once,
     * and lanes are used only when every chunk comes out the same. Until then the first instance builds everything. Lanes only ever run beside each other (the read side of
     * {@link #order}); the first instance's terrain, population and structure replay take the write side, so they never overlap a lane.
     * The first instance keeps population: it replays each lane chunk's structure starts through {@code recreateStructures}, the hook 1.12
     * itself runs for chunks loaded from disk, so its {@code populate} places the same structure pieces as when it built every chunk.
     */
    private final org.kylebeep.legacyconnector.core.GeneratorLock order = new org.kylebeep.legacyconnector.core.GeneratorLock();
    /** 0: not checked, 1: checking (the first instance builds everything), 2: lanes on, 3: lanes off. */
    private volatile int lanesChecked;
    private static final int LANES;
    static {
        int lanes;
        try {
            lanes = Integer.parseInt(String.valueOf(org.kylebeep.legacyconnector.core.flags.Flags.WORLDGEN_LANES_1122.get()).trim());
        } catch (RuntimeException e) {
            lanes = 0;
        }
        LANES = lanes > 0 ? lanes : Math.max(1, Math.min(8, Runtime.getRuntime().availableProcessors() / 2));
    }
    private final java.util.concurrent.ConcurrentLinkedQueue<IChunkGenerator> idleLanes = new java.util.concurrent.ConcurrentLinkedQueue<>();
    private final java.util.concurrent.atomic.AtomicInteger lanesMade = new java.util.concurrent.atomic.AtomicInteger();
    private volatile boolean lanesOff;

    /** An idle terrain lane, a new one while fewer than {@link #LANES} - 1 exist, or null (then the first instance builds the chunk). */
    private IChunkGenerator borrowLane(IChunkGenerator first) {
        if (lanesOff || LANES <= 1) return null;
        if (lanesChecked != 2) {
            if (lanesChecked == 0) startLaneCheck(first);
            return null;
        }
        IChunkGenerator lane = idleLanes.poll();
        if (lane != null) return lane;
        if (lanesMade.incrementAndGet() > LANES - 1) {
            lanesMade.decrementAndGet();
            return null;
        }
        IChunkGenerator made;
        order.lockWrite(); // never beside a slice of the lane check, or another instance at work
        try {
            made = create(false);
        } catch (RuntimeException | LinkageError e) {
            made = null;
        } finally {
            order.unlockWrite();
        }
        // a provider that hands out its one generator (or another kind) cannot have lanes: everything stays on the first instance
        if (made == null || made == first || made.getClass() != first.getClass()) {
            if (!lanesOff) LOG.info("1.12.2 dimension {}: its world provider gives no second chunk generator; terrain is built by one instance", dimension);
            lanesOff = true;
            return null;
        }
        return made;
    }

    /** Work the lane check may do in one session, in milliseconds: a generator too slow for it stays on one instance. */
    private static final long LANE_CHECK_LIMIT = 60_000;
    /** This long without a chunk wanted from this generator counts as a quiet moment, in nanoseconds. */
    private static final long QUIET = 250_000_000L;
    /** One slice of a lane check at a time over all dimensions: two dimensions of one mod may share state that lanes of one do not. */
    private static final java.util.concurrent.locks.ReentrantLock LANE_CHECKS = new java.util.concurrent.locks.ReentrantLock();
    /** Chunks being built or decorated now, or waiting for it. */
    private final java.util.concurrent.atomic.AtomicInteger wanted = new java.util.concurrent.atomic.AtomicInteger();
    private volatile long lastWanted = System.nanoTime();
    private volatile LaneCheck laneCheck;

    private void chunkDone() {
        lastWanted = System.nanoTime();
        wanted.decrementAndGet();
    }

    private boolean quiet() {
        return wanted.get() == 0 && System.nanoTime() - lastWanted > QUIET;
    }

    private synchronized void startLaneCheck(IChunkGenerator first) {
        if (lanesChecked != 0 || first != legacy || legacyLevel == null) return;
        lanesChecked = 1;
        LaneCheck check = laneCheck = new LaneCheck(first, legacyLevel);
        Thread t = new Thread(check, "Legacy Connector terrain lane check");
        t.setDaemon(true);
        t.setPriority(Thread.NORM_PRIORITY - 1);
        t.start();
    }

    /**
     * Finds out whether this dimension may use lanes, on its own thread, without keeping a chunk waiting: the answer of earlier sessions
     * when nothing it depends on has changed ({@code TerrainLaneKey}), and {@code TerrainLaneCheck} in moments when no chunk of this
     * generator is wanted, each slice alone under the write side of {@link #order}. A kept yes is checked again in the background until
     * enough sessions agree; a check that says no takes the lanes away.
     */
    private final class LaneCheck implements Runnable, org.kylebeep.legacyconnector.core.worldgen.TerrainLaneCheck.Gate {
        private final IChunkGenerator first;
        private final net.minecraft.server.level.ServerLevel level;
        volatile boolean cancelled;

        LaneCheck(IChunkGenerator first, net.minecraft.server.level.ServerLevel level) {
            this.first = first;
            this.level = level;
        }

        private boolean over() {
            var server = level.getServer();
            return cancelled || !server.isRunning() || net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer() != server
                    || server.getLevel(level.dimension()) != level;
        }

        @Override
        public boolean enter() throws InterruptedException {
            while (!over()) {
                if (quiet()) {
                    LANE_CHECKS.lock();
                    order.lockWrite();
                    if (quiet() && !over()) return true;
                    leave();
                }
                Thread.sleep(50);
            }
            return false;
        }

        @Override
        public void leave() {
            order.unlockWrite();
            LANE_CHECKS.unlock();
        }

        /** Null when something the answer depends on cannot be read: then nothing is kept and nothing kept is used. */
        private String key() {
            try {
                World world = WorldBridge1122.wrap(level);
                return org.kylebeep.legacyconnector.core.worldgen.TerrainLaneKey.ofWorld(level).add("dimension", dimension).add("world type", worldType)
                        .add("generator", first.getClass().getName()).add("provider", World.mcc$get$provider(world).getClass().getName())
                        .add("options", world.getWorldInfo().getGeneratorOptions()).add("lanes", LANES).hex();
            } catch (java.io.IOException | RuntimeException | LinkageError e) {
                LOG.debug("1.12.2 dimension {}: no key for a kept terrain lane answer", dimension, e);
                return null;
            }
        }

        /** Sets the state unless the generator was made again meanwhile. */
        private boolean set(boolean lanes) {
            synchronized (LegacyChunkGenerator1122.this) {
                if (cancelled) return false;
                if (!lanes) lanesOff = true;
                lanesChecked = lanes ? 2 : 3;
                return true;
            }
        }

        @Override
        public void run() {
            try {
                check();
            } catch (RuntimeException | LinkageError e) {
                if (set(false)) LOG.warn("1.12.2 dimension {}: terrain is built by one generator instance: the check failed", dimension, e);
            }
        }

        private void check() {
            var answers = new org.kylebeep.legacyconnector.core.worldgen.TerrainLaneAnswers(
                    net.neoforged.fml.loading.FMLPaths.GAMEDIR.get().resolve(".legacyconnector").resolve("terrain-lanes"),
                    level.getServer().getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).toAbsolutePath().normalize() + " " + level.dimension().location());
            String key = key();
            var kept = answers.read(key);
            if (kept != null) {
                if (!set(kept.yes())) return;
                if (kept.yes()) LOG.info("1.12.2 dimension {}: terrain is built by up to {} generator instances at once (checked in {} earlier session(s))", dimension, LANES, kept.sessions());
                else LOG.info("1.12.2 dimension {}: terrain is built by one generator instance: an earlier session found that its instances share state", dimension);
                if (kept.settled()) return;
            }
            var outcome = new org.kylebeep.legacyconnector.core.worldgen.TerrainLaneCheck<>(first,
                    new org.kylebeep.legacyconnector.core.worldgen.TerrainLaneCheck.Generators<IChunkGenerator>() {
                        @Override
                        public IChunkGenerator create() {
                            return LegacyChunkGenerator1122.this.create(false);
                        }

                        @Override
                        public int build(IChunkGenerator generator, int chunkX, int chunkZ) {
                            return terrainHash(generator.generateChunk(chunkX, chunkZ));
                        }
                    }, Math.min(LANES, 8), LANE_CHECK_LIMIT).run(this);
            var answer = outcome.answer();
            if (answer == org.kylebeep.legacyconnector.core.worldgen.TerrainLaneCheck.Answer.CANCELLED || over()) return;
            boolean same = answer == org.kylebeep.legacyconnector.core.worldgen.TerrainLaneCheck.Answer.SAME;
            // a kept yes outlives a check that ran out of time, nothing else
            if (kept != null && answer == org.kylebeep.legacyconnector.core.worldgen.TerrainLaneCheck.Answer.TOO_SLOW) return;
            if (!set(same)) return;
            if (same) {
                LOG.info("1.12.2 dimension {}: terrain is built by up to {} generator instances at once (checked in {} ms of quiet moments, at most {} ms at a time)",
                        dimension, LANES, outcome.workMillis(), outcome.longestMillis());
            } else {
                LOG.info("1.12.2 dimension {}: terrain is built by one generator instance: {} (after {} ms of quiet moments, at most {} ms at a time)",
                        dimension, outcome.why(), outcome.workMillis(), outcome.longestMillis());
            }
            try {
                if (same || answer == org.kylebeep.legacyconnector.core.worldgen.TerrainLaneCheck.Answer.DIFFERENT) {
                    // a config file changed while the check ran: it is not known which one the generators saw
                    if (key != null && key.equals(key())) {
                        answers.write(key, new org.kylebeep.legacyconnector.core.worldgen.TerrainLaneAnswers.Answer(same, same ? (kept == null ? 1 : kept.sessions() + 1) : 0));
                        return;
                    }
                }
                if (!same) answers.forget();
            } catch (java.io.IOException e) {
                LOG.warn("1.12.2 dimension {}: the terrain lane answer could not be kept in {}: {}", dimension, answers.file(), e.toString());
            }
        }
    }

    private static int terrainHash(Chunk chunk) {
        if (chunk == null) return 0;
        ChunkPrimer primer = chunk.mcc$primer();
        return primer == null ? 1 : primer.mcc$contentHash();
    }

    /** A new generator from the dimension's world provider, or null (no level yet). */
    private IChunkGenerator create(boolean first) {
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        var level = attached != null ? attached : server == null ? null : Dimensions1122.level(server, dimension);
        if (level == null) return null;
        World world = WorldBridge1122.wrap(level);
        IChunkGenerator made = World.mcc$get$provider(world).createChunkGenerator();
        if (first && made != null && !worldType.isEmpty()) {
            // 1.12: the overworld's ChunkProviderServer holds the generator of the world type (RTG, Lost Cities read it)
            legacyconnector.v1_12_2.net.minecraft.world.gen.ChunkProviderServer.mcc$set$chunkGenerator(world.mcc$serverChunkProvider(), made);
        }
        return made;
    }

    /** The mod's chunk generator, for legacy code that reads the dimension's chunk provider. */
    public IChunkGenerator legacyGenerator() {
        return legacy();
    }

    private static final ThreadLocal<Boolean> LOCATING = ThreadLocal.withInitial(() -> Boolean.FALSE);

    /** The mod generator's own answer to {@code getNearestStructurePos}; null when it has none, or asks the game itself while it answers. */
    public legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos mcc$nearestStructure(World world, String name,
            legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, boolean findUnexplored) {
        if (LOCATING.get() || name == null || pos == null) return null;
        IChunkGenerator generator = legacy();
        if (generator == null) return null;
        LOCATING.set(Boolean.TRUE);
        try {
            return org.kylebeep.legacyconnector.core.worldgen.LegacySearches.run(generator, name, pos.getX(), pos.getZ(), !findUnexplored,
                    () -> generator.getNearestStructurePos(world, name, pos, findUnexplored));
        } catch (RuntimeException | LinkageError e) {
            org.kylebeep.legacyconnector.core.degraded.Ledgers.swallowed("legacy getNearestStructurePos", generator, e);
            return null;
        } finally {
            LOCATING.set(Boolean.FALSE);
        }
    }

    /**
     * Eyes of ender, explorer maps and {@code /locate} for vanilla structures: 1.12.2 asked the dimension's generator by name ("Stronghold", "Village"...). What the mod's
     * generator does not find is looked for by the modern game, like every other structure.
     */
    @Override
    public com.mojang.datafixers.util.Pair<BlockPos, net.minecraft.core.Holder<net.minecraft.world.level.levelgen.structure.Structure>> findNearestMapStructure(
            net.minecraft.server.level.ServerLevel level, net.minecraft.core.HolderSet<net.minecraft.world.level.levelgen.structure.Structure> structures, BlockPos pos,
            int radius, boolean skipKnown) {
        if (LOCATING.get()) return modernStructure(level, structures, pos, radius, skipKnown);
        java.util.Map<String, net.minecraft.core.Holder<net.minecraft.world.level.levelgen.structure.Structure>> byName = new java.util.LinkedHashMap<>();
        for (var holder : structures) {
            String name = holder.unwrapKey().map(k -> org.kylebeep.legacyconnector.v1_12_2.bridge.Structures1122.nameOf(k.location())).orElse(null);
            if (name != null) byName.putIfAbsent(name, holder);
        }
        com.mojang.datafixers.util.Pair<BlockPos, net.minecraft.core.Holder<net.minecraft.world.level.levelgen.structure.Structure>> best = null;
        if (!byName.isEmpty()) {
            World world = WorldBridge1122.wrap(level);
            var from = legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.mcc$of(pos);
            for (var entry : byName.entrySet()) {
                var at = mcc$nearestStructure(world, entry.getKey(), from, skipKnown);
                if (at != null && (best == null || at.mcc$modern().distSqr(pos) < best.getFirst().distSqr(pos))) {
                    best = com.mojang.datafixers.util.Pair.of(at.mcc$modern(), entry.getValue());
                }
            }
        }
        if (best == null) return modernStructure(level, structures, pos, radius, skipKnown);
        var others = structures.stream().filter(h -> h.unwrapKey().map(k -> org.kylebeep.legacyconnector.v1_12_2.bridge.Structures1122.nameOf(k.location())).isEmpty()).toList();
        if (!others.isEmpty()) {
            var other = modernStructure(level, net.minecraft.core.HolderSet.direct(others), pos, radius, skipKnown);
            if (other != null && other.getFirst().distSqr(pos) < best.getFirst().distSqr(pos)) best = other;
        }
        return best;
    }

    /** The mod's chunk generator (created once, from the provider of the dimension's level). */
    private synchronized IChunkGenerator legacy() {
        if (legacy == null && !failed) {
            org.kylebeep.legacyconnector.core.worldgen.GenerationMonitors.add(this); // the mod's constructor runs under it, and a worker asks here too
            var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
            var level = attached != null ? attached : server == null ? null : Dimensions1122.level(server, dimension);
            if (level != null) {
                try {
                    World world = WorldBridge1122.wrap(level);
                    legacy = World.mcc$get$provider(world).createChunkGenerator();
                    if (legacy != null) org.kylebeep.legacyconnector.core.worldgen.GenerationMonitors.add(legacy);
                    legacyLevel = level;
                    ATTACHED.add(this);
                    if (legacy == null) {
                        LOG.warn("The world provider of 1.12.2 dimension {} has no chunk generator", dimension);
                        failed = true;
                    } else if (!worldType.isEmpty()) {
                        // 1.12: the overworld's ChunkProviderServer holds the generator of the world type (RTG, Lost Cities read it)
                        legacyconnector.v1_12_2.net.minecraft.world.gen.ChunkProviderServer.mcc$set$chunkGenerator(world.mcc$serverChunkProvider(), legacy);
                    }
                } catch (RuntimeException | LinkageError e) {
                    LOG.error("The chunk generator of 1.12.2 dimension {} could not be created", dimension, e);
                    failed = true;
                }
            }
        }
        return legacy;
    }

    @Override
    public CompletableFuture<ChunkAccess> fillFromNoise(Blender blender, RandomState random, StructureManager structures, ChunkAccess chunk) {
        org.kylebeep.legacyconnector.core.worldgen.OwnLand.made(chunk, dimension);
        wanted.incrementAndGet();
        try {
            return CompletableFuture.supplyAsync(() -> {
                try {
                    return org.kylebeep.legacyconnector.core.ServerWork.step(() -> terrain(chunk));
                } finally {
                    chunkDone();
                }
            }, Util.backgroundExecutor());
        } catch (RuntimeException e) { // the executor is shut down
            chunkDone();
            throw e;
        }
    }

    /** Chunks read from disk whose structure starts the mod's generator is to lay out again ({@code recreateStructures}), per level. */
    private static final java.util.Map<net.minecraft.server.level.ServerLevel, java.util.Queue<Long>> RECREATE = new java.util.WeakHashMap<>();
    private static final int RECREATE_PER_TICK = 8;
    private static final int RECREATE_QUEUE_MAX = 8192;

    /**
     * 1.12.2 called {@code recreateStructures} for a chunk read from disk ({@code ChunkProviderServer}, {@code ChunkIOProvider}), so the generator knew
     * the structures around it (the mobs of a fortress, chunks decorated later). The listener only queues; the server thread takes a few a tick.
     */
    public static void register() {
        var bus = net.neoforged.neoforge.common.NeoForge.EVENT_BUS;
        bus.addListener((net.neoforged.neoforge.event.level.ChunkEvent.Load e) -> {
            if (e.isNewChunk() || !(e.getLevel() instanceof net.minecraft.server.level.ServerLevel level) || of(level) == null) return;
            java.util.Queue<Long> queue;
            synchronized (RECREATE) {
                queue = RECREATE.computeIfAbsent(level, k -> new java.util.concurrent.ConcurrentLinkedQueue<>());
            }
            if (queue.size() < RECREATE_QUEUE_MAX) queue.add(e.getChunk().getPos().toLong());
        });
        bus.addListener((net.neoforged.neoforge.event.tick.LevelTickEvent.Post e) -> {
            if (!(e.getLevel() instanceof net.minecraft.server.level.ServerLevel level)) return;
            java.util.Queue<Long> queue;
            synchronized (RECREATE) {
                queue = RECREATE.get(level);
            }
            if (queue == null || queue.isEmpty()) return;
            LegacyChunkGenerator1122 generator = of(level);
            if (generator != null) generator.recreate(level, queue);
        });
    }

    /** The generator that runs a mod's in a level, or null. */
    public static LegacyChunkGenerator1122 of(net.minecraft.server.level.ServerLevel level) {
        var generator = level.getChunkSource().getGenerator();
        if (generator instanceof SwitchGenerator1122 s) return s.mcc$hosted();
        return generator instanceof LegacyChunkGenerator1122 g ? g : null;
    }

    private void recreate(net.minecraft.server.level.ServerLevel level, java.util.Queue<Long> queue) {
        IChunkGenerator generator = legacy();
        if (generator == null) {
            queue.clear();
            return;
        }
        for (int n = 0; n < RECREATE_PER_TICK && !queue.isEmpty(); n++) {
            // a chunk is being made: the server does not wait for it
            if (!order.tryWrite()) return;
            try {
                Long packed = queue.poll();
                if (packed == null) return;
                int cx = net.minecraft.world.level.ChunkPos.getX(packed), cz = net.minecraft.world.level.ChunkPos.getZ(packed);
                if (!level.hasChunk(cx, cz)) continue;
                synchronized (generator) {
                    generator.recreateStructures(WorldBridge1122.wrap(level).getChunk(cx, cz), cx, cz);
                }
            } catch (RuntimeException | LinkageError e) {
                org.kylebeep.legacyconnector.core.degraded.Ledgers.swallowed("legacy recreateStructures", generator, e);
            } finally {
                order.unlockWrite();
            }
        }
    }

    private volatile String emptyBecause;

    /** Why chunks of this dimension came out without the mod's terrain, or null when nothing went wrong (a void world is one on purpose then). */
    public String mcc$emptyBecause() {
        return emptyBecause;
    }

    private org.kylebeep.legacyconnector.core.worldgen.TerrainRandom terrainRandom;
    private IChunkGenerator terrainRandomOf;

    /** What is known of the generator's random numbers; under the generator's lock. (Generators with several instances at work seed themselves: LaneCheck.) */
    private org.kylebeep.legacyconnector.core.worldgen.TerrainRandom terrainRandom(IChunkGenerator generator) {
        if (terrainRandomOf != generator) {
            terrainRandomOf = generator;
            terrainRandom = new org.kylebeep.legacyconnector.core.worldgen.TerrainRandom();
        }
        return terrainRandom;
    }

    private long chunkSeed(int cx, int cz) {
        var level = legacyLevel;
        return org.kylebeep.legacyconnector.core.worldgen.TerrainRandom.seed(level == null ? 0L : level.getSeed(), cx, cz);
    }

    private ChunkAccess terrain(ChunkAccess chunk) {
        IChunkGenerator generator = legacy();
        if (generator == null) {
            emptyBecause = "no legacy chunk generator";
            return chunk;
        }
        int cx = chunk.getPos().x, cz = chunk.getPos().z;
        Chunk generated;
        try {
            long t0 = System.nanoTime();
            IChunkGenerator lane = borrowLane(generator);
            if (lane == null) {
                order.lockWrite();
                try {
                    synchronized (generator) {
                        generated = terrainRandom(generator).terrain(generator, chunkSeed(cx, cz), () -> org.kylebeep.legacyconnector.core.worldgen.GenerationCall.get(
                                org.kylebeep.legacyconnector.core.worldgen.GenerationCall.Kind.TERRAIN, () -> generator.generateChunk(cx, cz)));
                    }
                } finally {
                    order.unlockWrite();
                }
            } else {
                order.lockRead();
                try {
                    synchronized (lane) {
                        generated = org.kylebeep.legacyconnector.core.worldgen.GenerationCall.get(
                                org.kylebeep.legacyconnector.core.worldgen.GenerationCall.Kind.TERRAIN, () -> lane.generateChunk(cx, cz));
                    }
                } finally {
                    order.unlockRead();
                    idleLanes.add(lane);
                }
                // the first instance learns the chunk's structure starts, as for a chunk loaded from disk (its populate places them)
                if (generated != null) {
                    order.lockWrite();
                    try {
                        synchronized (generator) {
                            generator.recreateStructures(generated, cx, cz);
                        }
                    } finally {
                        order.unlockWrite();
                    }
                }
            }
            if (org.kylebeep.legacyconnector.v1_12_2.bridge.WorldGenBridge1122.timing()) {
                org.kylebeep.legacyconnector.v1_12_2.bridge.WorldGenBridge1122.time("dimension " + dimension + " generateChunk", System.nanoTime() - t0);
            }
        } catch (RuntimeException | LinkageError e) {
            emptyBecause = "terrain threw " + e;
            org.kylebeep.legacyconnector.core.worldgen.GenerationFailures.report(LOG, "terrain of 1.12.2 dimension " + dimension, generator, "chunk " + cx + "," + cz, e);
            return chunk;
        }
        org.kylebeep.legacyconnector.v1_12_2.bridge.ChunkCapabilities1122.adopt(generated, chunk);
        ChunkPrimer primer = generated == null ? null : generated.mcc$primer();
        if (primer == null) {
            if (generated == null) emptyBecause = "generateChunk returned null";
            return chunk;
        }
        long copyStart = System.nanoTime();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        // a legacy state converts to the same modern state every time (getMetaFromState is mod code): once per distinct state, not per block
        java.util.Map<Object, BlockState> converted = new java.util.IdentityHashMap<>();
        var relief = relief();
        BlockState[][] columns = relief == null ? null : new BlockState[256][256];
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                for (int y = 0; y < 256; y++) {
                    if (!primer.mcc$isSet(x, y, z)) continue;
                    BlockState state;
                    try {
                        var legacyState = primer.getBlockState(x, y, z);
                        state = converted.get(legacyState);
                        if (state == null) {
                            state = StatesBridge1122.toModern(legacyState);
                            if (legacyState != null && state != null) converted.put(legacyState, state);
                        }
                    } catch (RuntimeException | LinkageError e) {
                        continue;
                    }
                    if (state == null || state.isAir()) continue;
                    if (columns != null) columns[x * 16 + z][y] = state;
                    else chunk.setBlockState(pos.set((cx << 4) + x, y, (cz << 4) + z), state, false);
                }
            }
        }
        if (columns != null) {
            relief.apply(columns, cx << 4, cz << 4);
            for (int x = 0; x < 16; x++) {
                for (int z = 0; z < 16; z++) {
                    BlockState[] col = columns[x * 16 + z];
                    for (int y = 0; y < 256; y++) {
                        if (col[y] != null && !col[y].isAir()) chunk.setBlockState(pos.set((cx << 4) + x, y, (cz << 4) + z), col[y], false);
                    }
                }
            }
        }
        org.kylebeep.legacyconnector.v1_12_2.bridge.TileViews1122.intoChunk(chunk, generated);
        if (chunk instanceof net.minecraft.world.level.chunk.ProtoChunk proto) org.kylebeep.legacyconnector.v1_12_2.bridge.GeneratedEntities1122.intoChunk(proto, generated);
        // the overworld of a world type reaches down to -64 in 1.21.1, legacy terrain starts at y=0: deepslate and a bedrock floor under a solid column
        int min = chunk.getMinBuildHeight();
        if (!worldType.isEmpty() && min < 0) {
            BlockState deep = net.minecraft.world.level.block.Blocks.DEEPSLATE.defaultBlockState();
            for (int x = 0; x < 16; x++) {
                for (int z = 0; z < 16; z++) {
                    if (chunk.getBlockState(pos.set((cx << 4) + x, 0, (cz << 4) + z)).isAir()) continue;
                    for (int y = -1; y > min; y--) chunk.setBlockState(pos.set((cx << 4) + x, y, (cz << 4) + z), deep, false);
                    chunk.setBlockState(pos.set((cx << 4) + x, min, (cz << 4) + z), net.minecraft.world.level.block.Blocks.BEDROCK.defaultBlockState(), false);
                }
            }
        }
        if (org.kylebeep.legacyconnector.v1_12_2.bridge.WorldGenBridge1122.timing()) {
            org.kylebeep.legacyconnector.v1_12_2.bridge.WorldGenBridge1122.time("dimension " + dimension + " copy of the primer", System.nanoTime() - copyStart);
        }
        return chunk;
    }

    /** Diagnostics (env LC_POPULATE_AUDIT=1): the order the chunks are populated in, and how often each is; a count above one is logged. */
    private static final java.util.concurrent.ConcurrentHashMap<Long, Integer> POPULATE_AUDIT = System.getenv("LC_POPULATE_AUDIT") != null ? new java.util.concurrent.ConcurrentHashMap<>() : null;
    private static final java.util.concurrent.atomic.AtomicInteger POPULATE_CALLS = new java.util.concurrent.atomic.AtomicInteger();

    private void auditPopulate(int cx, int cz) {
        int n = POPULATE_AUDIT.merge(((long) cx << 32) ^ (cz & 0xFFFFFFFFL), 1, Integer::sum);
        int calls = POPULATE_CALLS.incrementAndGet();
        LOG.info("populate order: dimension {} number {} chunk {},{} (ahead {}, passed over {})", dimension, calls, cx, cz,
                org.kylebeep.legacyconnector.core.worldgen.PopulationOrder.AHEAD_COUNT, org.kylebeep.legacyconnector.core.worldgen.PopulationOrder.PASSED_OVER);
        if (n > 1) LOG.info("populate audit: dimension {} chunk {},{} populated {} times", dimension, cx, cz, n);
        if (calls % 250 == 0) {
            int minX = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, minZ = Integer.MAX_VALUE, maxZ = Integer.MIN_VALUE;
            for (long k : POPULATE_AUDIT.keySet()) {
                int kx = (int) (k >> 32) ^ 0, kz = (int) k;
                minX = Math.min(minX, kx); maxX = Math.max(maxX, kx); minZ = Math.min(minZ, kz); maxZ = Math.max(maxZ, kz);
            }
            LOG.info("populate audit: dimension {}: {} calls, {} distinct chunks, x {}..{}, z {}..{}", dimension, calls, POPULATE_AUDIT.size(), minX, maxX, minZ, maxZ);
        }
    }

    /** A population has sand fall at once and ends that itself, but not when it throws: then sand would never fall as an entity again. */
    static void falling(Runnable population) {
        try {
            population.run();
        } finally {
            legacyconnector.v1_12_2.net.minecraft.block.BlockFalling.mcc$set$fallInstantly(false);
        }
    }

    private void populate(IChunkGenerator generator, int cx, int cz) {
        order.lockWrite();
        try {
            synchronized (generator) {
                org.kylebeep.legacyconnector.core.worldgen.TerrainRandom.population(generator, chunkSeed(cx, cz), legacyLevel == null ? null : WorldBridge1122.wrap(legacyLevel).rand);
                // 1.8's populate is handed the world's chunk provider
                if (generator instanceof legacyconnector.v1_12_2.net.minecraft.world.gen.IChunkProvider189 old && legacyLevel != null) {
                    falling(() -> old.populate(WorldBridge1122.wrap(legacyLevel).mcc$serverChunkProvider(), cx, cz));
                } else {
                    falling(() -> generator.populate(cx, cz));
                }
            }
        } finally {
            order.unlockWrite();
        }
    }

    @Override
    public void applyBiomeDecoration(WorldGenLevel level, ChunkAccess chunk, StructureManager structures) {
        if (!org.kylebeep.legacyconnector.core.worldgen.RegionChunks.inPreview() && org.kylebeep.legacyconnector.core.worldgen.RegionChunks.preview(level)) {
            org.kylebeep.legacyconnector.core.worldgen.RegionChunks.previewing(level, () -> applyBiomeDecoration(level, chunk, structures));
            return;
        }
        // a preview has no neighbours of the level to be populated with
        if (!(level instanceof WorldGenRegion region) || org.kylebeep.legacyconnector.core.worldgen.RegionChunks.inPreview()) {
            decorate(level, chunk);
        } else {
            org.kylebeep.legacyconnector.core.worldgen.PopulationOrder.populate(this,
                    org.kylebeep.legacyconnector.core.worldgen.PopulationOrder.Game.V1_12_2, region, chunk, this::decorate, () -> {
                        // populated with a neighbour already; what other chunks have put into it since goes in now
                        WorldGenLevel previous = World.mcc$enterRegion(level);
                        try {
                            org.kylebeep.legacyconnector.v1_7_10.bridge.DeferredGenWrites.applyDuringGeneration(level, chunk.getPos().x, chunk.getPos().z);
                        } finally {
                            World.mcc$leaveRegion(previous);
                        }
                    }, populated -> {
                        if (additions != null) additions.step(region, this, structures, chunk, populated);
                    });
        }
    }

    /** What 1.12 did with one new chunk: its load events, the generator's {@code populate}, the mods' world generators. */
    void decorate(WorldGenLevel level, ChunkAccess chunk) {
        IChunkGenerator generator = legacy();
        int cx = chunk.getPos().x, cz = chunk.getPos().z;
        WorldGenLevel previous = World.mcc$enterRegion(level);
        wanted.incrementAndGet();
        try {
            try {
                org.kylebeep.legacyconnector.v1_12_2.bridge.WorldEvents1122.earlyLoad(level, cx, cz);
            } catch (RuntimeException | LinkageError e) {
                org.kylebeep.legacyconnector.core.worldgen.GenerationFailures.report(LOG, "chunk load events of 1.12.2 dimension " + dimension, null, "chunk " + chunk.getPos(), e);
            }
            if (POPULATE_AUDIT != null) auditPopulate(cx, cz);
            // blocks the populators of other chunks put into this one go in first, as 1.12 had them in the chunk already: placed at the chunk's load
            // they came after everything built here since and cut into it
            org.kylebeep.legacyconnector.v1_7_10.bridge.DeferredGenWrites.applyDuringGeneration(level, cx, cz);
            if (generator != null) {
                var buildings = org.kylebeep.legacyconnector.core.worldgen.LegacyDimensionStructures.begin(level, null); // for /locate
                try {
                    long t0 = System.nanoTime();
                    org.kylebeep.legacyconnector.core.LegacyModLocks.population(generator, legacyLevel, cx, cz, () -> populate(generator, cx, cz));
                    if (org.kylebeep.legacyconnector.v1_12_2.bridge.WorldGenBridge1122.timing()) {
                        org.kylebeep.legacyconnector.v1_12_2.bridge.WorldGenBridge1122.time("dimension " + dimension + " populate", System.nanoTime() - t0);
                    }
                } catch (RuntimeException | LinkageError e) {
                    org.kylebeep.legacyconnector.core.worldgen.GenerationFailures.report(LOG, "population of 1.12.2 dimension " + dimension, generator, "chunk " + chunk.getPos(), e);
                } finally {
                    org.kylebeep.legacyconnector.core.worldgen.LegacyDimensionStructures.end(buildings);
                }
            }
            mcc$otherGenerators(level, cx, cz, true);
            // GameRegistry.generateWorld ran the mods' IWorldGenerators right after the provider's populate, in every dimension
            try {
                org.kylebeep.legacyconnector.v1_12_2.bridge.WorldGenBridge1122.decorateModDimension(level, cx, cz);
            } catch (RuntimeException | LinkageError e) {
                org.kylebeep.legacyconnector.core.worldgen.GenerationFailures.report(LOG, "world generators in 1.12.2 dimension " + dimension, null, "chunk " + chunk.getPos(), e);
            }
            mcc$otherGenerators(level, cx, cz, false);
        } finally {
            World.mcc$leaveRegion(previous);
            chunkDone();
        }
    }

    /**
     * The structure sets of a mod dimension without the concentric-ring placements (the game's strongholds), as for 1.7.10. Their 128
     * ring positions per level are found by sampling the biome source far around each one, all through the legacy biome provider (one
     * lookup at a time); a pack's mod dimensions listing every legacy biome qualified for them, and their chunks waited behind the
     * search (over ten minutes of thread time in a pack with the Betweenlands and the Emptiness). 1.12 put no game strongholds into mod
     * dimensions; a mod generator that builds them still does from its own {@code populate}. The overworld of a legacy world type keeps them.
     */
    @Override
    public net.minecraft.world.level.chunk.ChunkGeneratorStructureState createState(net.minecraft.core.HolderLookup<net.minecraft.world.level.levelgen.structure.StructureSet> lookup,
            RandomState random, long seed) {
        if (!worldType.isEmpty() || dimension == 0) return super.createState(lookup, random, seed);
        // the Nether of a mod's provider: its generator builds the fortresses, the game's other structures come on top (NetherAdditions)
        if (additions != null) return additions.structures(lookup, random, seed);
        if (dimension == -1) return net.minecraft.world.level.chunk.ChunkGeneratorStructureState.createForFlat(random, seed, biomeSource, java.util.stream.Stream.empty());
        return net.minecraft.world.level.chunk.ChunkGeneratorStructureState.createForFlat(random, seed, biomeSource, lookup.listElements()
                .filter(set -> !(set.value().placement() instanceof net.minecraft.world.level.levelgen.structure.placement.ConcentricRingsStructurePlacement))
                .map(set -> (net.minecraft.core.Holder<net.minecraft.world.level.levelgen.structure.StructureSet>) set));
    }

    @Override
    public void applyCarvers(WorldGenRegion region, long seed, RandomState random, BiomeManager biomes, StructureManager structures,
            ChunkAccess chunk, GenerationStep.Carving step) {
    }

    @Override
    public void buildSurface(WorldGenRegion region, StructureManager structures, RandomState random, ChunkAccess chunk) {
    }

    @Override
    public void spawnOriginalMobs(WorldGenRegion region) {
    }

    @Override
    public int getGenDepth() {
        return additions != null ? 128 : 256; // the game's Nether: its features count their heights from the top of 128
    }

    @Override
    public int getSeaLevel() {
        return additions != null ? 32 : 63;
    }

    @Override
    public int getMinY() {
        return 0;
    }

    @Override
    public int getBaseHeight(int x, int z, Heightmap.Types type, LevelHeightAccessor level, RandomState random) {
        return 64;
    }

    /**
     * The terrain column the mod's generator makes at a position: a populator's read past its generation region ({@code GenerationFarReads}) generated
     * that chunk in 1.12. Taken from {@code generateChunk} of the chunk, kept for the last {@value #PREDICTED_CHUNKS} chunks; an empty column when the
     * generator fails, and {@code GenerationFarReads.UNKNOWN} when this thread cannot have the generator now.
     */
    @Override
    public NoiseColumn getBaseColumn(int x, int z, LevelHeightAccessor level, RandomState random) {
        int min = level.getMinBuildHeight();
        BlockState[][] predicted = predicted(x >> 4, z >> 4);
        if (predicted == NOT_NOW) return org.kylebeep.legacyconnector.v1_7_10.bridge.GenerationFarReads.UNKNOWN;
        if (predicted == null) return new NoiseColumn(min, new BlockState[0]);
        BlockState[] column = predicted[(x & 15) * 16 + (z & 15)];
        BlockState air = net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
        BlockState[] states = new BlockState[Math.max(0, Math.min(256, level.getMaxBuildHeight()) - min)];
        boolean ground = !worldType.isEmpty() && column[0] != null && !column[0].isAir(); // terrain() fills the depths under such a column
        for (int i = 0; i < states.length; i++) {
            int y = min + i;
            BlockState state = y >= 0 ? column[y] : !ground ? null
                    : (y == min ? net.minecraft.world.level.block.Blocks.BEDROCK : net.minecraft.world.level.block.Blocks.DEEPSLATE).defaultBlockState();
            states[i] = state == null ? air : state;
        }
        return new NoiseColumn(min, states);
    }

    private static final int PREDICTED_CHUNKS = 16;
    /**
     * How long the server thread waits for the generator (a search for a structure): the holder may want it for something else. A thread that makes land waits
     * as long as it takes: it builds by the answer.
     */
    private static final long SERVER_WAIT = java.util.concurrent.TimeUnit.SECONDS.toNanos(5);
    /** This thread could not have the generator; says nothing about the land. */
    private static final BlockState[][] NOT_NOW = new BlockState[0][];
    private final java.util.Map<Long, BlockState[][]> predictedChunks = new java.util.LinkedHashMap<>(32, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(java.util.Map.Entry<Long, BlockState[][]> eldest) {
            return size() > PREDICTED_CHUNKS;
        }
    };
    /** Set while this thread predicts a chunk: a generator that reads around itself while it generates gets empty columns. */
    private static final ThreadLocal<int[]> PREDICTING = ThreadLocal.withInitial(() -> new int[1]);

    /** The terrain of a chunk ([x * 16 + z][y], null or air where nothing is), {@link #NOT_NOW}, or null when there is none. */
    private BlockState[][] predicted(int cx, int cz) {
        long key = net.minecraft.world.level.ChunkPos.asLong(cx, cz);
        synchronized (predictedChunks) {
            BlockState[][] known = predictedChunks.get(key);
            if (known != null) return known;
        }
        int[] depth = PREDICTING.get();
        // a terrain lane holds the read side: it could never get the write side
        if (depth[0] > 0 || order.reading()) return NOT_NOW;
        IChunkGenerator generator = legacy();
        if (generator == null) return null;
        BlockState[][] columns;
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (!order.lockWriteUnlessStuck(server != null && server.isSameThread() ? SERVER_WAIT : Long.MAX_VALUE)) return NOT_NOW;
        depth[0]++;
        // terrain is made outside a generation region, as in terrain()
        boolean populating = !World.mcc$notGenerating();
        WorldGenLevel region = populating ? World.mcc$enterRegion(null) : null;
        try {
            synchronized (generator) {
                // in the middle of this generator's populate: its random goes on where it was
                Chunk generated = org.kylebeep.legacyconnector.core.worldgen.OwnRandoms.run(generator, chunkSeed(cx, cz), () -> generator.generateChunk(cx, cz));
                ChunkPrimer primer = generated == null ? null : generated.mcc$primer();
                if (primer == null) return null;
                columns = columns(primer);
            }
            var relief = relief();
            if (relief != null) relief.apply(columns, cx << 4, cz << 4);
        } catch (RuntimeException | LinkageError e) {
            return null; // the chunk's own turn reports it
        } finally {
            if (populating) World.mcc$leaveRegion(region);
            depth[0]--;
            order.unlockWrite();
        }
        synchronized (predictedChunks) {
            predictedChunks.put(key, columns);
        }
        return columns;
    }

    private static BlockState[][] columns(ChunkPrimer primer) {
        BlockState[][] columns = new BlockState[256][256];
        java.util.Map<Object, BlockState> converted = new java.util.IdentityHashMap<>();
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                for (int y = 0; y < 256; y++) {
                    if (!primer.mcc$isSet(x, y, z)) continue;
                    try {
                        var state = primer.getBlockState(x, y, z);
                        if (state != null) columns[x * 16 + z][y] = converted.computeIfAbsent(state, s -> StatesBridge1122.toModern(state));
                    } catch (RuntimeException | LinkageError e) {
                        // left empty, as terrain() does
                    }
                }
            }
        }
        return columns;
    }

    @Override
    public void addDebugScreenInfo(List<String> info, RandomState random, BlockPos pos) {
        info.add("Legacy 1.12.2 dimension " + dimension);
    }
}
