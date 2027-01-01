package legacyconnector.v1_12_2.net.minecraft.world;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.SoundCategory;
import legacyconnector.v1_12_2.net.minecraft.util.SoundEvent;
import legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d;
import legacyconnector.v1_12_2.net.minecraft.world.biome.Biome;
import legacyconnector.v1_12_2.net.minecraft.world.chunk.Chunk;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.SignalGetter;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122;

/**
 * The 1.12.2 World API as a view over a modern {@link LevelAccessor}: a live {@link Level} during play, or a generation region
 * while legacy world generators run (blocks are then read and written through the region only, and nothing reaches the live
 * level: no neighbour updates, sounds or entity searches). Coordinates are absolute, so legacy code sees the modern height range.
 */
public class World implements IBlockAccess, legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.ICapabilityProvider,
        org.kylebeep.legacyconnector.core.StoppedServerViews.View {
    private static final int LOADED_ENTITY_CAPACITY_LIMIT = 16_384;
    private final org.kylebeep.legacyconnector.core.worldgen.RegionRef mcc$accessRef;
    private Level level;

    public final boolean isRemote;
    /** 1.12's {@code World.advancementManager} (a mod reads it reflectively, or puts its own there): the one manager of the server. */
    protected legacyconnector.v1_12_2.net.minecraft.advancements.AdvancementManager advancementManager =
            legacyconnector.v1_12_2.net.minecraft.advancements.AdvancementManager.INSTANCE;
    /** True while the world looks for a player's spawn point (1.12 sets it around its own search; mods read it to skip work). */
    public boolean findingSpawnPoint;
    public final Random rand = new org.kylebeep.legacyconnector.core.worldgen.StepRandom();
    /** 1.12's linear congruential generator state for random block ticks (mods step it: {@code updateLCG * 3 + 1013904223}). */
    protected int updateLCG = new Random().nextInt();
    public final legacyconnector.v1_12_2.net.minecraft.profiler.Profiler profiler = new legacyconnector.v1_12_2.net.minecraft.profiler.Profiler();
    /** Forge: how far an entity's box may reach past its chunk. */
    public static double MAX_ENTITY_RADIUS = 2.0D;
    /** Phantom: Forge's block-snapshot capture of the live level (placement events undo through it); kept here for a world without one. */
    @Deprecated
    public boolean captureBlockSnapshots;
    /** Phantom: true while the live level puts captured snapshots back (mods skip their own placement logic then). */
    @Deprecated
    public boolean restoringBlockSnapshots;
    private boolean mcc$captureSnapshots, mcc$restoringSnapshots;

    public static boolean mcc$get$captureBlockSnapshots(World w) {
        Level live = w.mcc$liveLevel();
        if (live != null) return live.captureBlockSnapshots;
        var step = org.kylebeep.legacyconnector.core.worldgen.StepRandom.switches();
        return step != null ? step.capturingSnapshots : w.mcc$captureSnapshots;
    }

    public static void mcc$set$captureBlockSnapshots(World w, boolean value) {
        var step = org.kylebeep.legacyconnector.core.worldgen.StepRandom.switches();
        if (step != null) step.capturingSnapshots = value;
        else w.mcc$captureSnapshots = value;
        Level live = w.mcc$liveLevel();
        if (live != null) live.captureBlockSnapshots = value;
    }

    public static boolean mcc$get$restoringBlockSnapshots(World w) {
        Level live = w.mcc$liveLevel();
        if (live != null) return live.restoringBlockSnapshots;
        var step = org.kylebeep.legacyconnector.core.worldgen.StepRandom.switches();
        return step != null ? step.restoringSnapshots : w.mcc$restoringSnapshots;
    }

    public static void mcc$set$restoringBlockSnapshots(World w, boolean value) {
        var step = org.kylebeep.legacyconnector.core.worldgen.StepRandom.switches();
        if (step != null) step.restoringSnapshots = value;
        else w.mcc$restoringSnapshots = value;
        Level live = w.mcc$liveLevel();
        if (live != null) live.restoringBlockSnapshots = value;
    }
    public java.util.ArrayList<Object> capturedBlockSnapshots = new java.util.ArrayList<>();
    public final List<Object> eventListeners = new ArrayList<>();
    public final List<Entity> weatherEffects = new org.kylebeep.legacyconnector.v1_12_2.bridge.WeatherEffects1122.Effects(this);

    /** Phantom: redirected to {@link #mcc$get$worldBorder}. */
    @Deprecated
    public legacyconnector.v1_12_2.net.minecraft.world.border.WorldBorder worldBorder;

    public static legacyconnector.v1_12_2.net.minecraft.world.border.WorldBorder mcc$get$worldBorder(World w) {
        return w.getWorldBorder();
    }

    /** Phantom: redirected to {@link #mcc$get$provider} (created on first use). */
    @Deprecated
    public WorldProvider provider;
    private volatile WorldProvider mcc$provider;
    /** Phantom: redirected to {@link #mcc$get$playerEntities}. */
    @Deprecated
    public List<EntityPlayer> playerEntities;
    /** Phantom, 1.8: the chunks the world ticked; redirected to {@link #mcc$get$activeChunkSet}. */
    @Deprecated
    public java.util.Set<legacyconnector.v1_12_2.net.minecraft.util.math.ChunkPos> activeChunkSet;
    /** Phantom: redirected to {@link #mcc$get$loadedEntityList}. */
    @Deprecated
    public List<Entity> loadedEntityList;
    /** 1.12's queue of tile entities added during a tick; the game adds them at once, so it stays empty. */
    protected final List<TileEntity> addedTileEntityList = new ArrayList<>();
    /**
     * 1.12: a tick of the tile entities runs, so new ones wait in {@link #addedTileEntityList}. The lists mods walk here are copies, and the game adds at
     * once, so nothing asks for it; mods that tick tile entities themselves set it around their loop.
     */
    private boolean processingLoadedTiles;
    /** Phantom: redirected to {@link #mcc$get$loadedTileEntityList}. */
    @Deprecated
    public List<TileEntity> loadedTileEntityList;
    /** Phantom: redirected to {@link #mcc$get$tickableTileEntities}. */
    @Deprecated
    public List<TileEntity> tickableTileEntities;
    /** Phantom: redirected to {@link #mcc$get$worldInfo}. */
    @Deprecated
    public legacyconnector.v1_12_2.net.minecraft.world.storage.WorldInfo worldInfo;
    /** Phantom: redirected to {@link #mcc$get$saveHandler}. */
    @Deprecated
    public legacyconnector.v1_12_2.net.minecraft.world.storage.ISaveHandler saveHandler;
    /** Phantom: redirected to {@link #mcc$get$chunkProvider}. */
    @Deprecated
    public legacyconnector.v1_12_2.net.minecraft.world.chunk.IChunkProvider chunkProvider;
    /** Phantom: redirected to {@link #mcc$get$mapStorage}. */
    @Deprecated
    public legacyconnector.v1_12_2.net.minecraft.world.storage.MapStorage mapStorage;
    /** Phantom: redirected to {@link #mcc$get$perWorldStorage}. */
    @Deprecated
    protected legacyconnector.v1_12_2.net.minecraft.world.storage.MapStorage perWorldStorage;
    /** Phantom: redirected to {@link #mcc$get$worldScoreboard}. */
    @Deprecated
    protected legacyconnector.v1_12_2.net.minecraft.scoreboard.Scoreboard worldScoreboard;
    /** Phantom: redirected to {@link #mcc$get$spawnHostileMobs}. */
    @Deprecated
    protected boolean spawnHostileMobs;
    /** Phantom: redirected to {@link #mcc$get$spawnPeacefulMobs}. */
    @Deprecated
    protected boolean spawnPeacefulMobs;
    /** Phantom: redirected to {@link #mcc$get$rainingStrength}. */
    @Deprecated
    public float rainingStrength;
    /** Phantom: redirected to {@link #mcc$get$prevRainingStrength}. */
    @Deprecated
    public float prevRainingStrength;
    /** Phantom: redirected to {@link #mcc$get$thunderingStrength}. */
    @Deprecated
    public float thunderingStrength;
    /** Phantom: redirected to {@link #mcc$get$prevThunderingStrength}. */
    @Deprecated
    public float prevThunderingStrength;

    private int seaLevel = 63;
    private int lastLightningBolt;
    private legacyconnector.v1_12_2.net.minecraft.world.gen.ChunkProviderServer mcc$chunkProvider;
    private legacyconnector.v1_12_2.net.minecraft.world.storage.WorldInfo mcc$ownInfo;
    private volatile int mcc$loadedEntityCapacityHint;

    protected World(Level level) {
        this((LevelAccessor) level);
    }

    protected World(LevelAccessor access) {
        this.mcc$accessRef = access == null ? null : new org.kylebeep.legacyconnector.core.worldgen.RegionRef(access, this);
        Level level = acc() instanceof Level l ? l : acc() instanceof WorldGenLevel g ? g.getLevel() : null;
        this.level = mcc$accessRef != null && mcc$accessRef.isRegion() ? null : level;
        this.isRemote = acc() != null && acc().isClientSide();
        if (level != null) this.seaLevel = mcc$seaLevelOf(level);
        org.kylebeep.legacyconnector.core.StoppedServerViews.track(this, access);
    }

    /** The full level, or null for a detached world. The view of a generation region has it from {@link #mcc$accessRef} (see RegionRef). */
    private Level mcc$full() {
        Level own = level;
        return own != null || mcc$accessRef == null ? own : mcc$accessRef.fullLevel();
    }

    /** The server has stopped: what a mod still keeps of this world must not keep the server (see StoppedServerViews). */
    @Override
    public void mcc$letGo() {
        if (mcc$accessRef != null) mcc$accessRef.letGo();
        level = null;
        if (mcc$border != null) mcc$border.mcc$left();
        mcc$chunkProvider = null;
        mcc$villages = null;
        mcc$removals = null;
        mcc$entityList = null;
        mcc$tileList = null;
        if (mcc$entityView != null) mcc$entityView.letGo();
        if (mcc$playerView != null) mcc$playerView.letGo();
        mcc$entityView = null;
        mcc$playerView = null;
        mcc$generatorList = null;
        mcc$spawned = null;
        mcc$liveByChunk = java.util.Map.of();
        mcc$removedBlocks.clear();
        mcc$invalidateLists();
    }

    @Override
    public LevelAccessor mcc$standsOn() {
        return mcc$full();
    }

    /** A world a mod builds itself (a fake world for rendering or simulation): no level behind it, every query sees empty space. */
    protected World(legacyconnector.v1_12_2.net.minecraft.world.storage.ISaveHandler saveHandler, legacyconnector.v1_12_2.net.minecraft.world.storage.WorldInfo info,
            WorldProvider provider, legacyconnector.v1_12_2.net.minecraft.profiler.Profiler profiler, boolean client) {
        this.mcc$accessRef = null;
        this.level = null;
        this.isRemote = client;
        this.mcc$provider = provider;
        this.mcc$ownInfo = info;
    }

    // ------------------------------------------------------------------ the modern level

    /** The full level (also for a generation region's view), or null for a detached world. */
    public Level mcc$level() {
        if (org.kylebeep.legacyconnector.core.worldgen.RealLevelGuard.enabled() && acc() != null && !(acc() instanceof Level)) {
            org.kylebeep.legacyconnector.core.worldgen.RealLevelGuard.reached("mcc$level()");
        }
        return mcc$full();
    }

    /**
     * The dimension's {@code Level} as an object, also for a generation region's view: for what needs the level itself and never
     * reads or writes its blocks, heights, biomes, chunks or light (entity construction, the generator, registries, the save folder).
     * RealLevelGuard does not report it; block access goes through {@link #mcc$access()}.
     */
    public Level mcc$levelObject() {
        return mcc$full();
    }

    /** What block reads and writes go through: the level, or the generation region. */
    public LevelAccessor mcc$access() {
        return acc();
    }

    private static final ThreadLocal<net.minecraft.world.level.WorldGenLevel> REGION = new ThreadLocal<>();
    private static final java.util.concurrent.atomic.AtomicInteger REGIONS = new java.util.concurrent.atomic.AtomicInteger();

    /**
     * The accessor block reads and writes go through: the level, or, on a thread that is generating a mod dimension's chunk
     * ({@link #mcc$enterRegion}), the generation region of that level (a mod's chunk generator keeps the level's world and must
     * write into the region, never wait on the real level).
     */
    private LevelAccessor acc() {
        if (mcc$accessRef == null) return null;
        LevelAccessor own = mcc$accessRef.get();
        if (REGIONS.get() != 0 && own instanceof Level full) {
            var region = REGION.get();
            if (region != null && region.getLevel() == full) return region;
        }
        if (own instanceof net.minecraft.server.level.WorldGenRegion gen && mcc$regionOver(gen)) {
            mcc$accessRef.outlived();
            return gen.getLevel();
        }
        return own;
    }

    /**
     * A mod kept the world its generator was handed and works on it from a tick: on the server thread a region that is not the one this thread
     * generates with is over, and the live level answers (as in the 1.7.10 shim). On a thread of the mod's own the region's centre tells
     * ({@code RegionRef.overElsewhere}). Generation threads pay two thread checks.
     */
    private boolean mcc$regionOver(net.minecraft.server.level.WorldGenRegion region) {
        ServerLevel full = region.getLevel();
        if (full == null || full.getServer() == null) return false;
        if (!full.getServer().isSameThread() && !mcc$accessRef.overElsewhere(region)) return false;
        return REGION.get() != region && org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.mcc$currentRegion() != region;
    }

    /** Whether this thread is outside a mod dimension's chunk generation (where a synchronous chunk load must not happen). */
    public static boolean mcc$notGenerating() {
        return REGION.get() == null;
    }

    /** The region this thread's access to the level's world goes to now, or null. */
    public static LevelAccessor mcc$regionIn(Level full) {
        var region = REGION.get();
        return full != null && region != null && !(region instanceof Level) && region.getLevel() == full ? region : null;
    }

    /** Whether this thread's access to the level's world goes to that region now ({@link #mcc$enterRegion}). */
    public static boolean mcc$inRegion(LevelAccessor region) {
        return region != null && REGIONS.get() != 0 && REGION.get() == region;
    }

    /** Routes this thread's access to the level's world through a generation region until {@link #mcc$leaveRegion}; returns the previous one. */
    public static net.minecraft.world.level.WorldGenLevel mcc$enterRegion(net.minecraft.world.level.WorldGenLevel region) {
        org.kylebeep.legacyconnector.core.ServerWork.enter(); // a legacy chunk generator on this thread (see ServerWork)
        var previous = REGION.get();
        REGION.set(region);
        if (previous == null) REGIONS.incrementAndGet();
        org.kylebeep.legacyconnector.core.worldgen.StepRandom.enter(region);
        return previous;
    }

    public static void mcc$leaveRegion(net.minecraft.world.level.WorldGenLevel previous) {
        org.kylebeep.legacyconnector.core.ServerWork.exit();
        org.kylebeep.legacyconnector.core.worldgen.StepRandom.leave();
        if (previous == null) {
            if (REGION.get() != null) REGIONS.decrementAndGet();
            REGION.remove();
        } else {
            REGION.set(previous);
        }
    }

    /** The level for updates, sounds and entities; null while this world is a generation region (those calls would deadlock). */
    public Level mcc$liveLevel() {
        return acc() instanceof Level l ? l : null;
    }

    private ServerLevel serverLevel() {
        return acc() instanceof ServerLevel s ? s : null;
    }

    private static net.minecraft.core.BlockPos modern(BlockPos p) {
        int shift = SHIFT.get()[0];
        return new net.minecraft.core.BlockPos(p.getX(), p.getY() + shift, p.getZ());
    }

    /**
     * Shifted pass ({@code deepLayer.mode = shifted}, see LegacyGenerators.DeepRunner): while a legacy generator runs its shifted pass on
     * this thread, legacy y=0 is modern {@code shift} (-64), so a generator keyed to the old world bottom fills the real one; deepslate
     * reads as stone and only ore writes (natural stone replaced by another block) are kept. The normal pass of the same generator
     * refuses exactly those writes ({@link #mcc$setRefuseOres}), so every ore comes from the one shifted pass and no vein is cut.
     * Slot 0: shift (0 outside the pass); slot 1: the normal pass refuses ore writes.
     */
    private static final ThreadLocal<int[]> SHIFT = ThreadLocal.withInitial(() -> new int[2]);

    public static void mcc$enterShifted(int shift) {
        org.kylebeep.legacyconnector.core.worldgen.OreSpread.reset();
        SHIFT.get()[0] = shift;
        SHIFTED_WRITES.remove();
        SHIFTED_TILES.remove();
    }

    public static void mcc$leaveShifted() {
        SHIFT.get()[0] = 0;
        SHIFTED_WRITES.remove();
        SHIFTED_TILES.remove();
    }

    /**
     * The non-ore writes the shifted pass refuses, kept for that pass only so the generator reads back what it wrote (a structure that sets a
     * spawner and then fills its tile entity, ebwizardry's obelisks, logged a missing spawner on every rerun). Never placed in the world.
     */
    private static final ThreadLocal<java.util.HashMap<Long, BlockState>> SHIFTED_WRITES = new ThreadLocal<>();
    /** Scratch tile entities of those writes (made by their block, discarded with the pass). */
    private static final ThreadLocal<java.util.HashMap<Long, TileEntity>> SHIFTED_TILES = new ThreadLocal<>();
    private static final int SHIFTED_WRITES_MAX = 1 << 16;

    private static void recordShiftedWrite(net.minecraft.core.BlockPos p, BlockState state) {
        var map = SHIFTED_WRITES.get();
        if (map == null) SHIFTED_WRITES.set(map = new java.util.HashMap<>());
        if (map.size() < SHIFTED_WRITES_MAX || map.containsKey(p.asLong())) map.put(p.asLong(), state);
        var tiles = SHIFTED_TILES.get();
        if (tiles != null) tiles.remove(p.asLong());
    }

    public static void mcc$setRefuseOres(boolean on) {
        org.kylebeep.legacyconnector.core.worldgen.OreSpread.reset();
        SHIFT.get()[1] = on ? 1 : 0;
    }

    /** Chunk views must use the world's translated reads and ore partition during a generator pass. */
    public static boolean mcc$oreViewActive() {
        int[] s = SHIFT.get();
        return s[0] != 0 || s[1] != 0;
    }

    private static boolean shifted() {
        return SHIFT.get()[0] != 0;
    }

    /**
     * Whether a write is refused by the ore partition: the shifted pass keeps only ore writes, the normal pass of a generator with a
     * shifted pass keeps all but them. An ore write replaces natural overworld stone with a block that is not.
     */
    private boolean refusedByOrePartition(net.minecraft.core.BlockPos p, BlockState state) {
        int[] s = SHIFT.get();
        if (s[0] == 0 && s[1] == 0) return false;
        if (!(acc() instanceof net.minecraft.server.level.WorldGenRegion region)) return false;
        int min = region.getMinBuildHeight();
        int passes = org.kylebeep.legacyconnector.core.worldgen.OreSpread.deepPasses(min);
        int pass = org.kylebeep.legacyconnector.core.worldgen.OreSpread.passIndex(s[0], min, passes);
        return mcc$refuseOrePartition(region.getBlockState(p), state, pass, s[0] != 0 && s[0] == min, passes, p.getX(), p.getY() - s[0], p.getZ(), min,
                (x, z) -> org.kylebeep.legacyconnector.core.worldgen.RegionChunks.ground(region, x, z));
    }

    /** Two passes (the normal one and the one at the bottom), {@code shiftedPass} telling which: for tests of the plain partition. */
    static boolean mcc$refuseOrePartition(BlockState current, BlockState state, boolean shiftedPass) {
        return mcc$refuseOrePartition(current, state, shiftedPass ? 1 : 0, shiftedPass, 1, 0, Integer.MIN_VALUE, 0, 0, null);
    }

    /** The write's legacy position (the generator's own coordinates) decides which pass keeps an ore, see {@code OreSpread}. */
    static boolean mcc$refuseOrePartition(BlockState current, BlockState state, int pass, boolean bottomPass, int deepPasses, int x, int legacyY, int z, int min,
            org.kylebeep.legacyconnector.core.worldgen.OreSpread.Ground ground) {
        // a block with a block entity is never an ore: a dungeon's chest or spawner, a mod's marker block that a later tick reads back where
        // the generator put it (ApocalypseCraft's city grid on the bedrock layer, #339)
        boolean entity = state != null && org.kylebeep.legacyconnector.core.worldgen.InPlaceStructureGuard.holdsBlockEntity(state);
        if (state != null && org.kylebeep.legacyconnector.core.worldgen.OreSpread.swapsOre(current, state)) {
            return org.kylebeep.legacyconnector.core.worldgen.OreSpread.refuseSwap(x, legacyY, z, pass, min);
        }
        boolean ore = !entity && state != null && !state.isAir() && current.is(net.minecraft.tags.BlockTags.BASE_STONE_OVERWORLD)
                && !state.is(net.minecraft.tags.BlockTags.BASE_STONE_OVERWORLD);
        // a bedrock ore (bedrock replaced by a solid block) belongs to the floor only the bottom pass reaches (#380)
        boolean bedrockOre = !entity && state != null && !state.isAir() && current.is(net.minecraft.world.level.block.Blocks.BEDROCK)
                && !state.is(net.minecraft.world.level.block.Blocks.BEDROCK);
        int vein = ore ? (legacyY == Integer.MIN_VALUE ? deepPasses : org.kylebeep.legacyconnector.core.worldgen.OreSpread.veinPass(x, legacyY, z, deepPasses, ground)) : 0;
        return org.kylebeep.legacyconnector.core.worldgen.OreSpread.refuse(ore, bedrockOre, pass, bottomPass, vein);
    }

    /** The walls of what the running generator builds ({@link org.kylebeep.legacyconnector.core.worldgen.StructureWalls}); null outside a shifted pass and the normal pass beside it. */
    private static final ThreadLocal<org.kylebeep.legacyconnector.core.worldgen.StructureWalls> WALLS = new ThreadLocal<>();

    /** A wall the normal pass left out as an ore: the generator's write, made again. */
    private record LeftOut(Runnable write) {}

    /** A block the shifted pass placed: what stood there before, and what it wrote. */
    private record PlacedDeep(BlockState before, BlockState written) {}

    /**
     * Runs a generator's own code. Many set {@link #scheduledUpdatesAreImmediate} while they let a liquid flow and clear it afterwards, which one that is
     * stopped ({@link org.kylebeep.legacyconnector.core.worldgen.StoppedRun}) or fails does not come to: this view goes on to the next generator of the chunk.
     * So it is with {@link #restoringBlockSnapshots}, which keeps the drops back.
     */
    public boolean mcc$untilStopped(java.util.function.BooleanSupplier generate) {
        boolean immediate = mcc$get$scheduledUpdatesAreImmediate(this), restoring = mcc$get$restoringBlockSnapshots(this), ended = false;
        try {
            boolean result = generate.getAsBoolean();
            ended = true;
            return result;
        } finally {
            if (!ended) {
                mcc$set$scheduledUpdatesAreImmediate(this, immediate);
                mcc$set$restoringBlockSnapshots(this, restoring);
            }
        }
    }

    /**
     * Runs a generator and then settles which of its untagged blocks were walls: the normal pass places those it left out, the shifted pass takes back
     * those it kept (the normal pass builds the structure, at its own height). As the 1.7.10 world does.
     */
    public void mcc$building(String owner, Runnable generate) {
        mcc$untilStopped(() -> {
            mcc$buildingWalls(owner, generate);
            return true;
        });
    }

    private void mcc$buildingWalls(String owner, Runnable generate) {
        int[] s = SHIFT.get();
        if (s[0] == 0 && s[1] == 0 || !(acc() instanceof net.minecraft.server.level.WorldGenRegion)) {
            generate.run();
            return;
        }
        var outer = WALLS.get();
        var walls = new org.kylebeep.legacyconnector.core.worldgen.StructureWalls(owner);
        WALLS.set(walls);
        try {
            generate.run();
        } finally {
            if (outer == null) WALLS.remove();
            else WALLS.set(outer);
            // what is placed now is placed as written: no partition
            int refuses = s[1];
            s[1] = 0;
            try {
                org.kylebeep.legacyconnector.core.worldgen.InPlaceStructureGuard.settling(() -> walls.decide(k -> mcc$solidFar(net.minecraft.core.BlockPos.of(k)), false, (p, what, wall) -> {
                    BlockState now = acc().getBlockState(p);
                    if (what instanceof LeftOut o) {
                        if (now.is(net.minecraft.tags.BlockTags.BASE_STONE_OVERWORLD)) o.write().run();
                    } else if (what instanceof PlacedDeep d && now.is(d.written().getBlock())) { // the kind of block: a neighbour written since may have connected to it
                        acc().setBlock(p, d.before(), net.minecraft.world.level.block.Block.UPDATE_CLIENTS | net.minecraft.world.level.block.Block.UPDATE_KNOWN_SHAPE);
                    }
                }));
            } finally {
                s[1] = refuses;
            }
        }
    }

    /**
     * Notes what the running generator writes, before it is written and whether it is kept or not. Answers what stands there when the block may be a
     * vein or a wall, which is decided when the run is over; else null.
     */
    private BlockState mcc$builds(net.minecraft.core.BlockPos p, BlockState state) {
        var walls = WALLS.get();
        if (walls == null || state == null) return null;
        boolean air = state.isAir(), entity = org.kylebeep.legacyconnector.core.worldgen.InPlaceStructureGuard.holdsBlockEntity(state);
        if (!air && !entity && state.is(net.neoforged.neoforge.common.Tags.Blocks.ORES)) { // a tagged ore is always a vein
            if (!shifted()) walls.forget(p);
            return null;
        }
        BlockState there = acc().getBlockState(p);
        if (air) walls.air(p, there);
        else if (!entity) walls.block(p);
        // a block with a tile entity in the floor of the world is one of its ores, and makes no room
        else if (!there.is(net.minecraft.world.level.block.Blocks.BEDROCK) || p.getY() >= acc().getMinBuildHeight() + 5) walls.opened(p);
        if (org.kylebeep.legacyconnector.core.worldgen.StructureWalls.veinOrWall(state, there)) return there;
        // a shifted pass keeps its record: what it wrote stands until it is taken back, whatever was refused there since
        if (!shifted()) walls.forget(p);
        return null;
    }

    /** {@link #mcc$builds} for a write past the generation region. */
    private void mcc$buildsOutside(net.minecraft.core.BlockPos p, BlockState state) {
        var walls = WALLS.get();
        if (walls == null || state == null) return;
        if (state.isAir()) walls.maybeOpened(p); // what stood there is predicted, so asked at the end, if it matters
        else if (org.kylebeep.legacyconnector.core.worldgen.InPlaceStructureGuard.holdsBlockEntity(state)) walls.opened(p);
        else if (!state.is(net.neoforged.neoforge.common.Tags.Blocks.ORES)) walls.block(p);
    }

    private boolean mcc$solidFar(net.minecraft.core.BlockPos p) {
        BlockState there = acc() instanceof net.minecraft.server.level.WorldGenRegion r ? org.kylebeep.legacyconnector.v1_7_10.bridge.GenerationFarReads.state(r, p) : null;
        return there != null && there.blocksMotion();
    }

    /**
     * Whether an ore written into this block takes its deepslate form: in deepslate and, as the game's own ores, in tuff. A patch of tuff that a neighbour chunk
     * brings lies there before the ore or after it, as the chunks happen to be made: with the stone form for tuff one seed gave other blocks in every world.
     */
    static boolean mcc$deepslateHost(BlockState there) {
        return there.is(net.minecraft.world.level.block.Blocks.DEEPSLATE) || there.is(net.minecraft.world.level.block.Blocks.TUFF)
                || there.is(net.minecraft.tags.BlockTags.DEEPSLATE_ORE_REPLACEABLES);
    }

    /** An ore a legacy generator put into deepslate, or in the place of a deepslate ore, becomes its deepslate variant (vanilla's, or the one made for the mod's ore). */
    private BlockState deepslateVariant(net.minecraft.core.BlockPos p, BlockState state) {
        if (!(acc() instanceof net.minecraft.server.level.WorldGenRegion region)) return state;
        BlockState there = region.getBlockState(p);
        if (!mcc$deepslateHost(there) && org.kylebeep.legacyconnector.core.worldgen.StoneOres.of(there) == there) return state;
        if (state.getBlock() instanceof org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Block) {
            return org.kylebeep.legacyconnector.v1_12_2.bridge.TwinOres1122.inDeepslate(state);
        }
        var key = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock());
        if (!"minecraft".equals(key.getNamespace()) || !key.getPath().endsWith("_ore") || key.getPath().startsWith("deepslate_")) return state;
        var twin = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getOptional(
                net.minecraft.resources.ResourceLocation.withDefaultNamespace("deepslate_" + key.getPath()));
        return twin.isPresent() ? twin.get().defaultBlockState() : state;
    }

    private static net.minecraft.world.level.block.Block modernBlock(Block block) {
        return block != null && block.mcc$modern instanceof net.minecraft.world.level.block.Block b ? b : net.minecraft.world.level.block.Blocks.AIR;
    }

    /**
     * Views of one level are the same world (1.12 had one World per dimension): generation hands out a view per region, and mods
     * keep per-world data in hash maps.
     */
    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        return o instanceof World other && mcc$full() != null && mcc$full() == other.mcc$full();
    }

    @Override
    public int hashCode() {
        return mcc$full() != null ? System.identityHashCode(mcc$full()) : System.identityHashCode(this);
    }

    // ------------------------------------------------------------------ virtual fields

    /** The provider whose {@code setWorld} is running on the thread holding this world's lock (see {@link #mcc$get$provider}). */
    WorldProvider mcc$building;

    public static WorldProvider mcc$get$provider(World w) {
        WorldProvider p = w.mcc$provider;
        if (p != null) return p;
        synchronized (w) {
            // the provider being built (same thread, the lock is held): a mod's init() and a world type's getBiomeProvider(world) read world.provider
            if (w.mcc$provider == null && w.mcc$building != null) return w.mcc$building;
            if (w.mcc$provider == null) {
                if (w.mcc$full() == null) {
                    WorldProviderSurface surface = new WorldProviderSurface();
                    w.mcc$provider = surface;
                    try {
                        surface.setWorld(w);
                    } catch (RuntimeException | LinkageError e) {
                        // a detached world's provider stays bare
                    }
                } else {
                    w.mcc$provider = WorldProvider.mcc$forLevel(w.mcc$full(), w);
                }
            }
            return w.mcc$provider;
        }
    }

    public static void mcc$set$provider(World w, WorldProvider provider) {
        w.mcc$provider = provider;
    }

    // Per-tick snapshots of the entity, tile entity and player lists. Mods read these fields on every step of a loop or for every mob
    // (Scape and Run Parasites scan loadedEntityList in each mob's AI), so building them per read cost entities squared per tick.
    // A snapshot is a plain list, so a mob spawned while iterating cannot throw ConcurrentModificationException.
    private volatile List<Entity> mcc$entityList;

    /** What generators spawned through one view. */
    private static final class Spawned {
        /** Entities generators spawned into generation regions that the live level does not hold yet (see mcc$get$loadedEntityList). */
        final java.util.concurrent.ConcurrentLinkedQueue<Entity> all = new java.util.concurrent.ConcurrentLinkedQueue<>();
        /**
         * The same entities by chunk (the entity's chunk position as a long), for the entity queries of generators running in generation regions
         * (all generator threads share it: a spawner that caps its groups by what stands around must hear of what the other threads spawned).
         */
        final java.util.concurrent.ConcurrentHashMap<Long, java.util.concurrent.CopyOnWriteArrayList<net.minecraft.world.entity.Entity>> byChunk =
                new java.util.concurrent.ConcurrentHashMap<>();
        /** The server tick each was added at (see mcc$pruneGenerated). */
        final java.util.concurrent.ConcurrentHashMap<net.minecraft.world.entity.Entity, Long> at = new java.util.concurrent.ConcurrentHashMap<>();
        /** What {@link #mcc$entitiesNow} made of these: here and not in the view, which would hold the entities, and with them the level, for ever. */
        volatile GeneratorList listed;
    }

    /** Stands for "nothing spawned"; never written to. */
    private static final Spawned NOTHING = new Spawned();

    /**
     * A {@link Spawned}, or null. The view of a generation region has a WeakReference to it, and the {@link Pending} entries of its entities hold it: they
     * lead to the level, and nobody tells such a view that the server has stopped (StoppedServerViews), but it is over long before the entries go.
     */
    private volatile Object mcc$spawned;

    private Spawned mcc$spawned() {
        Object own = mcc$spawned;
        Spawned now = own instanceof java.lang.ref.WeakReference<?> ref ? (Spawned) ref.get() : (Spawned) own;
        return now == null ? NOTHING : now;
    }

    /** For writing. What a region's view has lives as long as the caller holds it or an entry does. */
    private synchronized Spawned mcc$spawnedForMore() {
        Spawned now = mcc$spawned();
        if (now == NOTHING) {
            now = new Spawned();
            mcc$spawned = mcc$accessRef != null && mcc$accessRef.isRegion() ? new java.lang.ref.WeakReference<>(now) : now;
        }
        return now;
    }

    /** The live level's entities by chunk as of the last snapshot the server thread built (see mcc$get$loadedEntityList). */
    private volatile java.util.Map<Long, List<net.minecraft.world.entity.Entity>> mcc$liveByChunk = java.util.Map.of();

    /** A generator-spawned entity the level has not added yet: the proto chunk keeps a saved copy of it (same UUID) that joins later. */
    private record Pending(World world, Spawned spawned, Entity legacy, net.minecraft.world.entity.Entity modern, long at) {
        void forget() {
            spawned.all.remove(legacy);
            var list = spawned.byChunk.get(modern.chunkPosition().toLong());
            if (list != null) list.remove(modern);
            spawned.at.remove(modern);
        }
    }

    private static final java.util.concurrent.ConcurrentHashMap<java.util.UUID, Pending> PENDING = new java.util.concurrent.ConcurrentHashMap<>();

    static {
        // chunks that were still being generated when their level closed: their entities are in its save, and an entry holds the level and the region
        org.kylebeep.legacyconnector.core.LevelReleases.onLevelUnload(level -> PENDING.values().removeIf(p -> p.modern.level() == level));
        org.kylebeep.legacyconnector.core.WorldStateReset.onServerStopped(PENDING::clear);
    }

    /**
     * Called when an entity joins a level (server thread). The proto chunk stored a COPY of a generator-spawned entity as saved data (so the
     * object a mod holds never joins itself): when the copy arrives the pending entry goes, so it is never listed twice, and when a legacy
     * caller removed the entry meanwhile (setDead on an entity of the list) the copy is refused, else it would reappear.
     * Returns true when the joining entity must not be added.
     */
    public static boolean mcc$joined(java.util.UUID id) {
        if (PENDING.isEmpty()) return false;
        Pending p = PENDING.remove(id);
        if (p == null) return false;
        p.forget();
        p.world.mcc$entityListKey = Long.MIN_VALUE;
        return p.modern.isRemoved();
    }

    /** Server thread: forgets generator-spawned entities that joined the level (they are in the list now) or were removed. */
    private void mcc$pruneGenerated() {
        Spawned spawned = mcc$spawned();
        if (spawned == NOTHING) return;
        long now = mcc$liveLevel() instanceof ServerLevel s ? s.getServer().getTickCount() : 0L;
        // an entity whose chunk never joined the level (the proto chunk was dropped or regenerated: its entities are lost without being removed)
        // would stand in the list for ever and fill the caps of mods that count by it: forgotten after a minute
        java.util.function.Predicate<net.minecraft.world.entity.Entity> gone = e -> e.isRemoved() || e.isAddedToLevel() || now - spawned.at.getOrDefault(e, now) > 1200L;
        if (!spawned.byChunk.isEmpty()) {
            spawned.byChunk.values().removeIf(list -> {
                list.removeIf(gone::test);
                return list.isEmpty();
            });
        }
        if (spawned.all.isEmpty()) {
            spawned.at.clear();
            return;
        }
        spawned.all.removeIf(e -> {
            var m = e.mcc$modern();
            return m == null || gone.test(m);
        });
        spawned.at.keySet().removeIf(gone::test);
        mcc$expirePending(System.currentTimeMillis());
    }

    private static volatile long mcc$pendingSwept;

    /**
     * Entries of any world: an entity whose chunk never loaded goes after ten minutes, from the list of its world too ({@link #mcc$pruneGenerated} runs only
     * where a mod reads the entity list).
     */
    private static void mcc$expirePending(long now) {
        if (now - mcc$pendingSwept < 60_000L) return;
        mcc$pendingSwept = now;
        PENDING.values().removeIf(p -> {
            if (p.at >= now - 600_000L) return false;
            p.forget();
            return true;
        });
    }

    private long mcc$entityListKey = Long.MIN_VALUE;
    /** The tick {@link #mcc$entityList} was built in, also when it is to be built again. */
    private long mcc$entityListBuilt = Long.MIN_VALUE;
    private List<TileEntity> mcc$tileList;
    private long mcc$tileListKey = Long.MIN_VALUE;
    /** The one list object of each field, which mods keep (see {@link org.kylebeep.legacyconnector.core.GameList}). */
    private volatile org.kylebeep.legacyconnector.core.GameList<EntityPlayer> mcc$playerView;
    private volatile org.kylebeep.legacyconnector.core.GameList<Entity> mcc$entityView;
    /** Held while a world gets its lists: threads that ask first together must get the same ones. */
    private static final Object mcc$LISTS = new Object();

    /** Changes once per server tick (client: per game tick), identifying the snapshot generation; Long.MIN_VALUE when there is no level. */
    private static long mcc$tickKey(Level level) {
        if (level instanceof ServerLevel s) return s.getServer().getTickCount();
        return level == null ? Long.MIN_VALUE : level.getGameTime();
    }

    /** Drops the cached lists so the next read rebuilds them (an entity was added or removed through this world). */
    public void mcc$invalidateLists() {
        mcc$entityListKey = Long.MIN_VALUE;
        mcc$tileListKey = Long.MIN_VALUE;
    }

    /** The chunks 1.8 ticked: those mods keep loaded, and those within the view distance of a player (loaded or not). Worked out once a tick, as then. */
    public static java.util.Set<legacyconnector.v1_12_2.net.minecraft.util.math.ChunkPos> mcc$get$activeChunkSet(World w) {
        return w.mcc$full() == null ? new java.util.HashSet<>(w.getPersistentChunks().keySet()) : org.kylebeep.legacyconnector.core.TakenThisTick.kept(w.mcc$full(), () -> mcc$activeChunks(w));
    }

    private static java.util.Set<legacyconnector.v1_12_2.net.minecraft.util.math.ChunkPos> mcc$activeChunks(World w) {
        java.util.Set<legacyconnector.v1_12_2.net.minecraft.util.math.ChunkPos> out = new java.util.HashSet<>(w.getPersistentChunks().keySet());
        int radius = w.mcc$full() instanceof ServerLevel server ? server.getServer().getPlayerList().getViewDistance()
                : org.kylebeep.legacyconnector.v1_12_2.bridge.WorldClient1122.viewDistance();
        for (var player : w.mcc$full().players()) {
            int x = net.minecraft.util.Mth.floor(player.getX() / 16.0D);
            int z = net.minecraft.util.Mth.floor(player.getZ() / 16.0D);
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) out.add(new legacyconnector.v1_12_2.net.minecraft.util.math.ChunkPos(x + dx, z + dz));
            }
        }
        return out;
    }

    public static List<EntityPlayer> mcc$get$playerEntities(World w) {
        if (w.mcc$ownChunks != null) return w.mcc$ownPlayers == null ? w.mcc$ownPlayers = new ArrayList<>() : w.mcc$ownPlayers;
        var kept = w.mcc$playerView;
        if (kept == null) {
            synchronized (mcc$LISTS) {
                kept = w.mcc$playerView;
                if (kept == null) w.mcc$playerView = kept = org.kylebeep.legacyconnector.v1_12_2.bridge.WorldLists1122.players(w);
            }
        }
        return kept;
    }

    /** The lists of a world of a mod's own ({@link #mcc$ownChunks}), plain ones as in 1.12.2; the last one holds what leaves with the next tick. */
    private List<EntityPlayer> mcc$ownPlayers;
    private List<Entity> mcc$ownEntities, mcc$ownUnloaded;

    private List<Entity> mcc$ownUnloaded() {
        return mcc$ownUnloaded == null ? mcc$ownUnloaded = new ArrayList<>() : mcc$ownUnloaded;
    }

    /** {@link #isChunkLoaded} for the layer: a mod's world answers it itself. */
    public final boolean mcc$chunkThere(int x, int z, boolean allowEmpty) {
        return isChunkLoaded(x, z, allowEmpty);
    }

    public static List<Entity> mcc$get$loadedEntityList(World w) {
        if (w.mcc$ownChunks != null) return w.mcc$ownEntities == null ? w.mcc$ownEntities = new ArrayList<>() : w.mcc$ownEntities;
        var kept = w.mcc$entityView;
        if (kept == null) {
            synchronized (mcc$LISTS) {
                kept = w.mcc$entityView;
                if (kept == null) w.mcc$entityView = kept = org.kylebeep.legacyconnector.v1_12_2.bridge.WorldLists1122.entities(w);
            }
        }
        return kept;
    }

    /** Phantom: redirected to {@link #mcc$get$entitiesById} (entity ids to the world's entities; lookups answer from the live world). */
    @Deprecated
    public legacyconnector.v1_12_2.net.minecraft.util.IntHashMap<Entity> entitiesById;

    public static legacyconnector.v1_12_2.net.minecraft.util.IntHashMap<Entity> mcc$get$entitiesById(World w) {
        return new legacyconnector.v1_12_2.net.minecraft.util.IntHashMap<Entity>() {
            @Override
            public Entity lookup(int id) {
                return w.getEntityByID(id);
            }

            @Override
            public boolean containsItem(int id) {
                return w.getEntityByID(id) != null;
            }
        };
    }

    private record GeneratorList(List<Entity> published, int spawned, List<Entity> all) {}

    /** While no generator has spawned anything here; then {@link Spawned#listed}. */
    private volatile GeneratorList mcc$generatorList;

    /** The entities of the moment: what {@code loadedEntityList} shows. */
    public static List<Entity> mcc$entitiesNow(World w) {
        Level live = w.mcc$liveLevel();
        if (live == null && w.mcc$full() instanceof ServerLevel) {
            // a generator thread (the world is a generation region here, which must not reach the live level's entity sections): 1.12 generated
            // and decorated on the server thread with the live list in hand, and mods cap what they spawn while generating by its size (The
            // Betweenlands' chunk-time mob spawning stops at its hard entity limit). The list the server thread built last stands for it.
            // plus what generators spawned since: those sit in proto chunks the live level does not hold yet (1.12 listed them at once)
            List<Entity> published = w.mcc$entityList;
            Spawned more = w.mcc$spawned();
            int spawned = more.all.size();
            // one copy until either grows: every call on the kept list comes here
            GeneratorList last = more == NOTHING ? w.mcc$generatorList : more.listed;
            if (last != null && last.published == published && last.spawned == spawned) return last.all;
            List<Entity> out = published != null ? new ArrayList<>(published) : new ArrayList<>();
            out.addAll(more.all);
            var made = new GeneratorList(published, spawned, out);
            if (more == NOTHING) w.mcc$generatorList = made;
            else {
                more.listed = made;
                w.mcc$generatorList = null; // of the time before the first spawn, with its copy of the world's entities
            }
            return out;
        }
        long key = mcc$tickKey(live);
        if (key != Long.MIN_VALUE && w.mcc$entityList != null && w.mcc$entityListKey == key) return w.mcc$entityList;
        w.mcc$pruneGenerated();
        List<Entity> out = new ArrayList<>();
        if (live instanceof ServerLevel s) {
            // only the server thread may walk the entity storage (a mod's worker or a generation thread on the live view raced its adds and removes)
            if (!s.getServer().isSameThread()) return out;
            java.util.Map<Long, List<net.minecraft.world.entity.Entity>> byChunk = new java.util.HashMap<>();
            for (var e : s.getAllEntities()) {
                out.add(EntityBridge1122.wrap(e));
                byChunk.computeIfAbsent(e.chunkPosition().toLong(), k -> new ArrayList<>()).add(e);
            }
            w.mcc$liveByChunk = byChunk;
            // entities generators spawned into chunks the level has not added yet (pruned above: none of these is in the level): 1.12 listed them
            // at once, and mods count by this list (The Betweenlands' spawner re-counts its mobs from it every tick, so without them its caps
            // read a fraction of what stands in the generated area and let it spawn several times over)
            for (Entity pending : w.mcc$spawned().all) out.add(pending);
        } else if (live != null && live.isClientSide()) {
            for (var e : org.kylebeep.legacyconnector.v1_12_2.bridge.WorldClient1122.entities(live)) out.add(EntityBridge1122.wrap(e));
        } else {
            return out;
        }
        if (w.mcc$entityList != null && w.mcc$entityListBuilt == key) out = org.kylebeep.legacyconnector.core.GameList.again(w.mcc$entityList, out);
        w.mcc$entityList = out;
        w.mcc$entityListKey = w.mcc$entityListBuilt = key;
        return out;
    }

    /** The legacy tile entities of the loaded chunks (a snapshot, built once per tick). */
    public static List<TileEntity> mcc$get$loadedTileEntityList(World w) {
        if (w.mcc$accessRef == null) { // a mod's own world keeps what is put into its list
            if (w.mcc$tileList == null) w.mcc$tileList = new ArrayList<>();
            return w.mcc$tileList;
        }
        if (w.mcc$full() != null && w.mcc$full().isClientSide()) {
            if (!org.kylebeep.legacyconnector.core.EntityUpdates.onOwnThread(w.mcc$full())) return new ArrayList<>();
            long clientKey = mcc$tickKey(w.mcc$full());
            if (w.mcc$tileList == null || w.mcc$tileListKey != clientKey) {
                w.mcc$tileList = org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockEntity.mcc$loadedOnClient(w.mcc$full());
                if (w.mcc$tileList != null) w.mcc$tileList.removeIf(te -> te.mcc$unlisted);
                w.mcc$tileListKey = clientKey;
            }
            return w.mcc$tileList;
        }
        // the chunk map is the server thread's: another thread walking it raced chunk loads and unloads
        if (w.serverLevel() == null || !w.serverLevel().getServer().isSameThread()) return new ArrayList<>();
        long key = mcc$tickKey(w.serverLevel());
        if (w.mcc$tileList != null && w.mcc$tileListKey == key) return w.mcc$tileList;
        List<TileEntity> out = new ArrayList<>();
        java.util.function.Consumer<net.minecraft.world.level.chunk.LevelChunk> add = chunk -> {
            for (var be : chunk.getBlockEntities().values()) {
                if (be instanceof org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockEntity l && l.legacy() != null && !l.legacy().mcc$unlisted) out.add(l.legacy());
            }
        };
        for (var holder : w.serverLevel().getChunkSource().chunkMap.getChunks()) {
            var chunk = holder.getTickingChunk();
            if (chunk != null) add.accept(chunk);
        }
        org.kylebeep.legacyconnector.core.ExtraChunks.forEach(w.serverLevel(), add); // chunks kept outside the chunk map (ship plots)
        w.mcc$tileList = out;
        w.mcc$tileListKey = key;
        return out;
    }

    public static List<TileEntity> mcc$get$tickableTileEntities(World w) {
        List<TileEntity> out = new ArrayList<>();
        for (TileEntity te : mcc$get$loadedTileEntityList(w)) {
            if (te instanceof legacyconnector.v1_12_2.net.minecraft.util.ITickable && !te.mcc$untickable) out.add(te);
        }
        return new TickableList(out);
    }

    /**
     * The ticked tile entities as a list: the hosts tick them, so taking one out (or putting it back) is what stops (or restarts) its
     * ticking; a removal of one the list does not show counts too.
     */
    private static final class TickableList extends org.kylebeep.legacyconnector.core.TakingList<TileEntity> {
        TickableList(List<TileEntity> content) {
            super(content, te -> {
                if (te != null) te.mcc$untickable = true;
            }, te -> {
                if (te == null) return;
                // one of the game's own that was marked for removal has no ticker any more
                if (te.mcc$untickable && te.mcc$unlisted) org.kylebeep.legacyconnector.v1_12_2.bridge.StoppedTiles1122.ticks(te);
                te.mcc$untickable = false;
            });
        }

        @Override
        public boolean remove(Object o) {
            if (o instanceof TileEntity te) te.mcc$untickable = true;
            super.remove(o);
            return o instanceof TileEntity;
        }

        @Override
        public boolean removeAll(java.util.Collection<?> c) {
            if (c != null) for (Object o : c) if (o instanceof TileEntity te) te.mcc$untickable = true;
            return super.removeAll(c);
        }
    }

    public static legacyconnector.v1_12_2.net.minecraft.world.storage.WorldInfo mcc$get$worldInfo(World w) {
        if (w.mcc$full() != null) return legacyconnector.v1_12_2.net.minecraft.world.storage.WorldInfo.mcc$of(w.mcc$full());
        if (w.mcc$ownInfo == null) w.mcc$ownInfo = legacyconnector.v1_12_2.net.minecraft.world.storage.WorldInfo.mcc$of(null);
        return w.mcc$ownInfo;
    }

    public static void mcc$set$worldInfo(World w, legacyconnector.v1_12_2.net.minecraft.world.storage.WorldInfo info) {
        if (w.mcc$full() == null) w.mcc$ownInfo = info;
    }

    public static legacyconnector.v1_12_2.net.minecraft.world.storage.ISaveHandler mcc$get$saveHandler(World w) {
        return legacyconnector.v1_12_2.net.minecraft.world.storage.SaveHandler.mcc$of(w.mcc$full());
    }

    private legacyconnector.v1_12_2.net.minecraft.world.chunk.IChunkProvider mcc$givenProvider;
    /** The same where it is a mod's own and so keeps the world's blocks; null for one of the layer's, which only looks at a level. */
    private legacyconnector.v1_12_2.net.minecraft.world.chunk.IChunkProvider mcc$ownChunks;
    private legacyconnector.v1_12_2.net.minecraft.world.storage.MapStorage mcc$givenStorage;

    /** A mod's write, which counts for a world of its own behind no level of the game. */
    public static void mcc$set$chunkProvider(World w, legacyconnector.v1_12_2.net.minecraft.world.chunk.IChunkProvider provider) {
        w.mcc$givenProvider = provider;
        w.mcc$ownChunks = w.mcc$accessRef != null || provider == null || provider.getClass().getName().startsWith("legacyconnector.") ? null : provider;
    }

    /** Whether a mod made this world itself: no level of the game is behind it. */
    public final boolean mcc$ownWorld() {
        return mcc$accessRef == null;
    }

    /** The mod's provider that keeps the blocks of this world of its own, or null. */
    public final legacyconnector.v1_12_2.net.minecraft.world.chunk.IChunkProvider mcc$ownChunks() {
        return mcc$ownChunks;
    }

    /** What a world of a mod's own was given as its provider, or null. */
    protected final legacyconnector.v1_12_2.net.minecraft.world.chunk.IChunkProvider mcc$givenProvider() {
        return mcc$accessRef == null ? mcc$givenProvider : null;
    }

    /** The provider of the world's chunks. Asked only of a world with no level of the game behind it; a level's chunks are the game's. */
    protected legacyconnector.v1_12_2.net.minecraft.world.chunk.IChunkProvider createChunkProvider() {
        return mcc$serverChunkProvider();
    }

    /** The end of the constructors 1.12.2's server and client worlds made their provider in. */
    protected final void mcc$makeChunkProvider() {
        if (mcc$accessRef != null) return;
        try {
            mcc$set$chunkProvider(this, createChunkProvider());
        } catch (RuntimeException | LinkageError e) {
            // the world itself stays usable, with no chunks: every block reads as air
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/World").warn("{} could not make its chunk provider", getClass().getName(), e);
        }
    }

    public static void mcc$set$mapStorage(World w, legacyconnector.v1_12_2.net.minecraft.world.storage.MapStorage storage) {
        w.mcc$givenStorage = storage;
    }

    public static legacyconnector.v1_12_2.net.minecraft.world.chunk.IChunkProvider mcc$get$chunkProvider(World w) {
        var given = w.mcc$givenProvider();
        return given != null ? given : w.getChunkProvider();
    }

    public static legacyconnector.v1_12_2.net.minecraft.world.storage.MapStorage mcc$get$mapStorage(World w) {
        return w.getMapStorage();
    }

    /** What a mod put into {@link #perWorldStorage} or {@link #worldScoreboard} of this world object; the level's own stay the game's. */
    private legacyconnector.v1_12_2.net.minecraft.world.storage.MapStorage mcc$ownPerWorldStorage;
    private legacyconnector.v1_12_2.net.minecraft.scoreboard.Scoreboard mcc$ownScoreboard;

    public static legacyconnector.v1_12_2.net.minecraft.world.storage.MapStorage mcc$get$perWorldStorage(World w) {
        return w.mcc$ownPerWorldStorage != null ? w.mcc$ownPerWorldStorage
                : legacyconnector.v1_12_2.net.minecraft.world.storage.MapStorage.mcc$of(w.mcc$full() instanceof ServerLevel s ? s : null);
    }

    public static void mcc$set$perWorldStorage(World w, legacyconnector.v1_12_2.net.minecraft.world.storage.MapStorage storage) {
        w.mcc$ownPerWorldStorage = storage;
    }

    public static legacyconnector.v1_12_2.net.minecraft.scoreboard.Scoreboard mcc$get$worldScoreboard(World w) {
        if (w.mcc$ownScoreboard != null) return w.mcc$ownScoreboard;
        if (w.mcc$full() == null) return null;
        var modern = w.mcc$full().getScoreboard();
        if (w.mcc$scoreboard == null || w.mcc$scoreboard.mcc$modern() != modern) {
            w.mcc$scoreboard = legacyconnector.v1_12_2.net.minecraft.scoreboard.Scoreboard.mcc$of(modern);
        }
        return w.mcc$scoreboard;
    }

    /** The one view of the level's scoreboard: mods compare the object and keep it. */
    private legacyconnector.v1_12_2.net.minecraft.scoreboard.Scoreboard mcc$scoreboard;

    public static void mcc$set$worldScoreboard(World w, legacyconnector.v1_12_2.net.minecraft.scoreboard.Scoreboard scoreboard) {
        w.mcc$ownScoreboard = scoreboard;
    }

    public static float mcc$get$rainingStrength(World w) {
        return w.mcc$full() == null ? 0.0F : w.mcc$full().getRainLevel(1.0F);
    }

    public static void mcc$set$rainingStrength(World w, float value) {
        w.setRainStrength(value);
    }

    public static float mcc$get$prevRainingStrength(World w) {
        return w.mcc$full() == null ? 0.0F : w.mcc$full().getRainLevel(0.0F);
    }

    public static float mcc$get$thunderingStrength(World w) {
        return w.mcc$full() == null ? 0.0F : w.mcc$full().getThunderLevel(1.0F);
    }

    public static void mcc$set$thunderingStrength(World w, float value) {
        w.setThunderStrength(value);
    }

    public static float mcc$get$prevThunderingStrength(World w) {
        return w.mcc$full() == null ? 0.0F : w.mcc$full().getThunderLevel(0.0F);
    }

    // ------------------------------------------------------------------ blocks

    /**
     * A server level that has not loaded the chunk: 1.12 read such blocks as air, while the modern level would load the chunk and
     * wait for it (a deadlock when asked from another thread or while the chunk unloads). Inside one explicit action the chunk is loaded.
     * {@code hasChunk} is also true for a chunk still being made, which the level waits for: the server thread does not while it has a monitor that the
     * chunk's generation may need ({@code GenerationMonitors}).
     */
    private boolean unloaded(net.minecraft.core.BlockPos p) {
        if (!(acc() instanceof ServerLevel sl)) return false;
        int cx = p.getX() >> 4, cz = p.getZ() >> 4;
        mcc$loadForAction(sl, cx, cz);
        return !sl.getChunkSource().hasChunk(cx, cz) || mcc$mustNotWait(sl, cx, cz);
    }

    /** For a read the level waits for a chunk with: whether that chunk cannot come while this thread waits ({@code LegacyModLocks.waitForRead}); else it is there now. */
    private boolean mcc$neverArrives(int x, int z) {
        return acc() instanceof ServerLevel sl && sl.getServer().isSameThread() && sl.getServer().isRunning()
                && !org.kylebeep.legacyconnector.core.LegacyChunkRead.ready(sl, x, z);
    }

    /** Whether the chunk is not ready and the server thread must not wait for it now. */
    private static boolean mcc$mustNotWait(ServerLevel sl, int cx, int cz) {
        return sl.getServer().isSameThread() && !org.kylebeep.legacyconnector.core.ReadyChunks.ready(sl, cx, cz)
                && org.kylebeep.legacyconnector.core.worldgen.GenerationMonitors.heldHere();
    }

    /**
     * Loads the chunk when legacy code runs for one explicit action (a command, a player's packet or click, a teleporter: {@code LegacySearches.action}),
     * where 1.12 loaded what it read; never on a thread that generates. What runs every tick reads without waiting, but for a tile entity in its own tick,
     * which waits for the chunks {@link org.kylebeep.legacyconnector.core.TileTickReads} names.
     */
    public static void mcc$loadForAction(ServerLevel sl, int cx, int cz) {
        if (sl.getChunkSource().getChunkNow(cx, cz) != null) return; // nearly every read: the thread's action is asked only for a chunk that is missing
        if (!mcc$notGenerating()) return;
        if (org.kylebeep.legacyconnector.core.worldgen.LegacySearches.inAction() && org.kylebeep.legacyconnector.core.worldgen.LegacySearches.loadForAction(sl, cx, cz)) return;
        if (org.kylebeep.legacyconnector.core.TileTickReads.waits(sl, cx, cz)) {
            org.kylebeep.legacyconnector.core.TileTickReads.await(sl, cx, cz, () -> org.kylebeep.legacyconnector.core.worldgen.LegacySearches.waitFor(sl, cx, cz));
        }
    }

    /** {@link #mcc$loadForAction} for a read the level answers without the chunk, where 1.12 loaded it. */
    private void mcc$loadForAction(net.minecraft.core.BlockPos p) {
        if (acc() instanceof ServerLevel sl && sl.getServer().isSameThread()) mcc$loadForAction(sl, p.getX() >> 4, p.getZ() >> 4);
    }

    /** The chunk that a write goes into, inside one explicit action ({@code LegacySearches.loadForWrite}). */
    private void mcc$loadForWrite(net.minecraft.core.BlockPos p) {
        if (org.kylebeep.legacyconnector.core.worldgen.LegacySearches.inAction() && acc() instanceof ServerLevel sl && mcc$notGenerating()) {
            org.kylebeep.legacyconnector.core.worldgen.LegacySearches.loadForWrite(sl, p.getX() >> 4, p.getZ() >> 4);
        }
    }

    /** A block read off the server thread: only a chunk that is fully loaded right now is read. Null on the server thread. */
    private BlockState offThreadState(net.minecraft.core.BlockPos p) {
        if (!(acc() instanceof ServerLevel sl) || sl.getServer().isSameThread()) return null;
        var chunk = org.kylebeep.legacyconnector.core.ReadyChunks.now(sl, p.getX() >> 4, p.getZ() >> 4);
        return chunk == null ? net.minecraft.world.level.block.Blocks.AIR.defaultBlockState() : chunk.getBlockState(p);
    }

    /** A legacy removal and harvest are separate calls; flattening cannot recover the original native variant after removal. */
    public record RemovedBlock(Block block, EntityPlayer player, BlockState state, net.minecraft.world.level.block.entity.BlockEntity tile) {}

    private final java.util.LinkedHashMap<Long, RemovedBlock> mcc$removedBlocks = new java.util.LinkedHashMap<>();
    private long mcc$removedBlocksTick = Long.MIN_VALUE;

    private boolean prepareRemovedBlocks() {
        if (!(mcc$liveLevel() instanceof ServerLevel sl) || !sl.getServer().isSameThread() || shifted()) return false;
        long tick = mcc$tickKey(sl);
        if (mcc$removedBlocksTick != tick) {
            mcc$removedBlocks.clear();
            mcc$removedBlocksTick = tick;
        }
        return true;
    }

    /** The modern state at a position as legacy code may read it (air where it is not available). */
    /** Reads the native state at a legacy coordinate, including any active generation shift. */
    public BlockState mcc$stateAtLegacy(BlockPos pos) {
        return mcc$state(modern(pos));
    }

    /** What a mod took away from there in this tick, where it read an older block than stood there; or null. */
    public BlockState mcc$takenAway(BlockPos pos) {
        return org.kylebeep.legacyconnector.core.TakenAway.at(acc(), modern(pos));
    }

    public BlockState mcc$state(net.minecraft.core.BlockPos p) {
        return mcc$stateInternal(p);
    }

    private BlockState mcc$stateInternal(net.minecraft.core.BlockPos p) {
        LevelAccessor acc = acc();
        boolean shifted = shifted();
        if (acc instanceof ServerLevel live && !shifted && live.getServer().isSameThread()) {
            // the live level read on its own thread, as mods do all the time: the chunk is looked up once
            int cx = p.getX() >> 4, cz = p.getZ() >> 4;
            var chunk = live.getChunkSource().getChunkNow(cx, cz); // never waits for a chunk, see below
            if (chunk == null) {
                mcc$loadForAction(live, cx, cz);
                chunk = live.getChunkSource().getChunkNow(cx, cz);
                if (chunk == null) chunk = org.kylebeep.legacyconnector.core.ReadyChunks.atHand(live, cx, cz);
            }
            return chunk == null ? net.minecraft.world.level.block.Blocks.AIR.defaultBlockState() : chunk.getBlockState(p);
        }
        var shiftedWrites = shifted ? SHIFTED_WRITES.get() : null;
        if (shiftedWrites != null) {
            BlockState written = shiftedWrites.get(p.asLong());
            if (written != null) return written;
        }
        // a populator reads back what it wrote past its generation region (placed later, see {@link #deferOutsideRegion}): a flood fill that stops at
        // the blocks it placed (The Betweenlands' Fungus.generate) otherwise never ends
        if (acc() instanceof net.minecraft.server.level.WorldGenRegion r && !shifted()) {
            // past the region the chunk may have its terrain already or not, depending on the other worker threads: 1.12 made it for the read
            if (outsideRegion(p)) return org.kylebeep.legacyconnector.v1_7_10.bridge.GenerationFarReads.state(r, p);
            BlockState written = org.kylebeep.legacyconnector.v1_7_10.bridge.DeferredGenWrites.waitingInReach(r.getLevel(), p);
            if (written != null) return written;
        }
        if (acc() == null || unloaded(p)) return net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
        if (acc() instanceof net.minecraft.server.level.WorldGenRegion r && !org.kylebeep.legacyconnector.core.worldgen.RegionChunks.readable(r, p.getX() >> 4, p.getZ() >> 4)) {
            var live = org.kylebeep.legacyconnector.core.worldgen.RegionChunks.letGo(r, p.getX() >> 4, p.getZ() >> 4); // a region a mod kept: 1.12 had the live world there
            return live == null ? net.minecraft.world.level.block.Blocks.AIR.defaultBlockState() : live.getBlockState(p);
        }
        BlockState off = offThreadState(p);
        if (off != null) return off;
        if (acc() instanceof ServerLevel sl) {
            // never wait for a chunk here: a known chunk that is still being finished made Level.getBlockState block the server thread
            // for good (SRParasites' spawner reads blocks around players every tick)
            var chunk = sl.getChunkSource().getChunkNow(p.getX() >> 4, p.getZ() >> 4);
            return chunk == null ? net.minecraft.world.level.block.Blocks.AIR.defaultBlockState() : chunk.getBlockState(p);
        }
        return acc().getBlockState(p);
    }

    /** Saves the native state before a 1.12 block's {@code removedByPlayer} replaces it with air. */
    public boolean mcc$rememberRemovedBlock(BlockPos pos, Block block, EntityPlayer player) {
        if (pos == null || !prepareRemovedBlocks()) return false;
        mcc$removedBlocks.remove(pos.toLong());
        BlockState state = mcc$state(pos.mcc$modern());
        if (state.isAir() || StatesBridge1122.legacyBlock(state) != block) return false;
        // Bound abandoned removals, even if a mod removes many blocks without ever harvesting them.
        if (mcc$removedBlocks.size() >= 256) mcc$removedBlocks.pollFirstEntry();
        var tile = state.hasBlockEntity() ? mcc$liveLevel().getBlockEntity(pos.mcc$modern()) : null;
        mcc$removedBlocks.put(pos.toLong(), new RemovedBlock(block, player, state, tile));
        return true;
    }

    /** Only the same block and player may consume a removal, once and during the same server tick. */
    public RemovedBlock mcc$takeRemovedBlock(BlockPos pos, Block block, EntityPlayer player) {
        if (pos == null || !prepareRemovedBlocks()) return null;
        RemovedBlock removed = mcc$removedBlocks.remove(pos.toLong());
        return removed != null && removed.block() == block && removed.player() == player && mcc$state(pos.mcc$modern()).isAir() ? removed : null;
    }

    /** Legacy generators spill past the chunk being decorated; a generation region only accepts writes within one chunk of its centre. */
    /** What a read at the place may ask: this world's level, the live land where a mod kept a finished generation region, or null where nothing can be read. */
    private net.minecraft.world.level.LevelReader mcc$land(net.minecraft.core.BlockPos p) {
        if (acc() == null) return null;
        var leaving = org.kylebeep.legacyconnector.core.worldgen.KeptLand.leaving(acc(), p.getX() >> 4, p.getZ() >> 4);
        return leaving != null ? leaving : org.kylebeep.legacyconnector.core.worldgen.KeptLand.or(acc(), p.getX() >> 4, p.getZ() >> 4);
    }

    private boolean outsideRegion(net.minecraft.core.BlockPos p) {
        if (acc() instanceof net.minecraft.server.level.WorldGenRegion r) {
            return !org.kylebeep.legacyconnector.core.worldgen.RegionChunks.writable(r, p.getX() >> 4, p.getZ() >> 4);
        }
        return acc() == null;
    }

    /** Whether the block here is one of an earlier generator run that is not placed yet (see {@code DeferredGenWrites.waitingInReach}). */
    private boolean waitsInRegion(net.minecraft.core.BlockPos p) {
        return acc() instanceof net.minecraft.server.level.WorldGenRegion r && !shifted()
                && org.kylebeep.legacyconnector.v1_7_10.bridge.DeferredGenWrites.waitingInReach(r.getLevel(), p) != null;
    }

    @Override
    public IBlockState getBlockState(BlockPos pos) {
        if (mcc$ownChunks != null) return org.kylebeep.legacyconnector.v1_12_2.bridge.OwnWorlds1122.state(this, pos);
        return mcc$readState(pos, false);
    }

    /** Internal chunk-view access; does not call mod overrides that can route back to the chunk. */
    public final IBlockState mcc$chunkReadState(BlockPos pos) {
        return mcc$readState(pos, true);
    }

    /**
     * Below the world, as 1.12 had it: a bedrock layer at the bottom and air under it. Legacy code scans down with no lower bound, ended
     * only by that layer or by the air under it; a world without a floor (void or sky worlds, a moving contraption's sub-level) never
     * ended a "while air" scan and froze the game. 0 = inside, 1 = the floor layer (legacy y -1, or one under the modern bottom with the
     * deep world on), 2 = below it. In a generation view the layer is far deeper: a generator must see the air 1.12 had under the End's
     * void, not ground (WorldFloor, #307).
     */
    private int mcc$underWorld(BlockPos pos) {
        var a = acc();
        boolean generating = a != null && !(a instanceof Level);
        if (!org.kylebeep.legacyconnector.core.LegacyConfig.deepWorld1122()) return org.kylebeep.legacyconnector.core.worldgen.WorldFloor.at(pos.getY(), 0, generating);
        if (a == null) return 0;
        return org.kylebeep.legacyconnector.core.worldgen.WorldFloor.at(modern(pos).getY(), a.getMinBuildHeight(), generating);
    }

    /**
     * The bedrock layer at legacy y=0, as generators saw it: a 1.12 overworld always had bedrock at y=0, and generators rely on it
     * (ApocalypseCraft lays its city grid on that layer: a cell is free while it still reads bedrock, #339). A modern overworld goes on below 0,
     * so while a legacy generator runs its normal pass in a generation region whose real floor (the lowest build height) is bedrock, natural
     * stone at y=0 reads as bedrock. Whatever a generator writes there reads back as written; outside generation y=0 is what it is.
     */
    private boolean mcc$generatedBedrockLayer(BlockPos pos, BlockState read) {
        if (!read.is(net.minecraft.tags.BlockTags.BASE_STONE_OVERWORLD)) return false;
        if (!(acc() instanceof net.minecraft.server.level.WorldGenRegion region)) return false;
        int min = region.getMinBuildHeight();
        if (min >= 0) return false;
        var floor = new net.minecraft.core.BlockPos(pos.getX(), min, pos.getZ());
        return region.hasChunkAt(floor) && region.getBlockState(floor).is(net.minecraft.world.level.block.Blocks.BEDROCK);
    }

    private IBlockState mcc$readState(BlockPos pos, boolean internal) {
        int under = mcc$underWorld(pos);
        if (under == 2) return org.kylebeep.legacyconnector.v1_12_2.bridge.Vanilla1122.airState();
        if (under == 1) {
            IBlockState floor = StatesBridge1122.toLegacy(net.minecraft.world.level.block.Blocks.BEDROCK.defaultBlockState());
            return floor != null ? floor : org.kylebeep.legacyconnector.v1_12_2.bridge.Vanilla1122.airState();
        }
        BlockState read = internal ? mcc$stateInternal(modern(pos)) : mcc$state(modern(pos));
        if (pos.getY() == 0 && !shifted() && mcc$generatedBedrockLayer(pos, read)) read = net.minecraft.world.level.block.Blocks.BEDROCK.defaultBlockState();
        if (shifted()) read = mcc$deepslateHost(read) ? net.minecraft.world.level.block.Blocks.STONE.defaultBlockState()
                : org.kylebeep.legacyconnector.core.worldgen.StoneOres.of(read);
        IBlockState state = org.kylebeep.legacyconnector.v1_12_2.bridge.HandedState1122.any()
                ? org.kylebeep.legacyconnector.v1_12_2.bridge.HandedState1122.at(acc(), modern(pos), read) : null;
        if (state == null) {
            state = StatesBridge1122.toLegacy(read);
            if (state != null && read.getBlock() instanceof net.minecraft.world.level.block.LiquidBlock) {
                state = org.kylebeep.legacyconnector.v1_12_2.bridge.MovingLiquids1122.at(acc(), modern(pos), read, state);
            }
        }
        if (state == null) state = org.kylebeep.legacyconnector.v1_12_2.bridge.Vanilla1122.airState();
        return state;
    }

    public boolean setBlockState(BlockPos pos, IBlockState state) {
        return setBlockState(pos, state, 3);
    }

    /** Set while a {@code ChunkEvent.Load} handler runs: block changes there send no neighbour updates (see WorldEvents1122). */
    public static final ThreadLocal<Boolean> mcc$inChunkLoad = new ThreadLocal<>();

    /** Whether block changes send no neighbour updates now: also in the events of a chunk that goes ({@link org.kylebeep.legacyconnector.core.UnloadingChunk}). */
    private static boolean mcc$quiet() {
        return mcc$inChunkLoad.get() != null || org.kylebeep.legacyconnector.core.UnloadingChunk.inEvent();
    }

    public boolean setBlockState(BlockPos pos, IBlockState state, int flags) {
        if (mcc$ownChunks != null) return org.kylebeep.legacyconnector.v1_12_2.bridge.OwnWorlds1122.setState(this, pos, state, flags);
        if (mcc$aboveOrBelow(pos)) return false;
        if (org.kylebeep.legacyconnector.api.internal.LegacyPlacements.any1122() && !isOutsideBuildHeight(pos)) {
            // an addon's replacement of this block's placement (LegacyBlocks.onLegacyPlace); null placed nothing
            BlockState asked = StatesBridge1122.toModern(state);
            BlockState placed = org.kylebeep.legacyconnector.api.internal.LegacyPlacements.placed1122(acc(), modern(pos), asked);
            if (placed == null) return false;
            if (placed != asked) return mcc$setModernState(pos, placed, mcc$quiet() ? (flags & ~1) | 16 : flags);
        }
        return mcc$writeState(pos, state, flags, false);
    }

    /** Internal chunk-view write, bypassing virtual legacy entry points. */
    public final boolean mcc$chunkWriteState(BlockPos pos, IBlockState state, int flags) {
        return mcc$writeState(pos, state, flags, true);
    }

    private boolean mcc$writeState(BlockPos pos, IBlockState state, int flags, boolean internal) {
        if (mcc$quiet()) flags = (flags & ~1) | 16; // no neighbour updates, no shape updates (both read the neighbouring chunks)
        var p = modern(pos);
        if (internal ? mcc$outsideBuildHeight(pos) : isOutsideBuildHeight(pos)) return false;
        if (outsideRegion(p)) {
            org.kylebeep.legacyconnector.core.worldgen.GenAudit.write(org.kylebeep.legacyconnector.core.worldgen.GenAudit.Outcome.DEFERRED);
            if (WALLS.get() != null) mcc$buildsOutside(p, StatesBridge1122.toModern(state));
            deferOutsideRegion(p, state);
            return false;
        }
        if (org.kylebeep.legacyconnector.core.TileTickReads.refuses(acc(), p)) return false;
        mcc$loadForWrite(p);
        BlockState modernState = StatesBridge1122.toModern(state);
        if (acc() instanceof ServerLevel late) {
            var read = org.kylebeep.legacyconnector.core.LateWrites.chunk(late, p, modernState); // a late generator in a chunk that is only read yet
            if (read != null) return org.kylebeep.legacyconnector.core.LateWrites.put(late, read, p, modernState);
        }
        BlockState rock = mcc$builds(p, modernState);
        if (refusedByOrePartition(p, modernState)) {
            if (rock != null && !shifted()) {
                int as = flags;
                BlockPos at = pos.toImmutable();
                WALLS.get().ask(p, new LeftOut(() -> mcc$writeState(at, state, as, internal)));
            }
            org.kylebeep.legacyconnector.core.worldgen.GenAudit.write(org.kylebeep.legacyconnector.core.worldgen.GenAudit.Outcome.DROPPED_ORE_SPLIT);
            if (shifted()) recordShiftedWrite(p, modernState);
            return false;
        }
        modernState = deepslateVariant(p, modernState);
        modernState = mcc$outOfWall(p, modernState);
        modernState = joinChest(p, modernState, flags);
        modernState = joinDoor(p, modernState, flags);
        modernState = joinPlant(p, modernState);
        if (org.kylebeep.legacyconnector.core.flatten.ToldByTile.several(modernState)) {
            modernState = org.kylebeep.legacyconnector.core.flatten.ToldByTile.stays(acc().getBlockState(p), modernState);
        }
        if (!org.kylebeep.legacyconnector.core.worldgen.InPlaceStructureGuard.allowWrite(acc(), p, modernState)) {
            org.kylebeep.legacyconnector.core.worldgen.GenAudit.write(org.kylebeep.legacyconnector.core.worldgen.GenAudit.Outcome.DROPPED_STRUCTURE_GUARD);
            return false; // into a modern structure / observed as a build
        }
        if (acc() instanceof net.minecraft.server.level.WorldGenRegion region) {
            org.kylebeep.legacyconnector.v1_7_10.bridge.DeferredGenWrites.overwritten(region.getLevel(), p);
            BlockState beforeState = region.getBlockState(p);
            net.minecraft.world.level.block.Block before = beforeState.getBlock();
            boolean placed = region.setBlock(p, modernState, flags & ~1);
            if (placed && rock != null && shifted()) WALLS.get().ask(p, new PlacedDeep(rock, modernState));
            if (placed) {
                mcc$shapeWhenFinished(region, p, modernState);
                // 1.12's liquids scheduled their first flow tick in onBlockAdded, which a generation region does not run
                legacyconnector.v1_7_10.net.minecraft.world.World.mcc$tickGeneratedFluid(region, p, modernState);
                ensureGeneratedBlockEntity(region, p, modernState);
                if (org.kylebeep.legacyconnector.core.PlacedSpawner.made(beforeState, modernState)) org.kylebeep.legacyconnector.core.PlacedSpawner.pig(region.getChunk(p), p);
                // 1.12's Chunk.setBlockState ran onBlockAdded when the block changed, in population too
                if (before != modernState.getBlock()) {
                    org.kylebeep.legacyconnector.core.worldgen.LegacyRailShapes.connect(region, p, modernState);
                    mcc$generatedBlockAdded(pos, state);
                }
            }
            mcc$lookForWood(p, state, modernState);
            org.kylebeep.legacyconnector.core.worldgen.GenAudit.write(placed ? (modernState.isAir() ? org.kylebeep.legacyconnector.core.worldgen.GenAudit.Outcome.APPLIED_AIR : org.kylebeep.legacyconnector.core.worldgen.GenAudit.Outcome.APPLIED) : org.kylebeep.legacyconnector.core.worldgen.GenAudit.Outcome.DROPPED_UNCHANGED);
            return placed;
        }
        if (org.kylebeep.legacyconnector.core.PlacementBudget.refuses(acc(), p)) return false;
        // what stood there, read only for a recorded placement and a spawner
        BlockState stood = acc() instanceof ServerLevel recording && recording.captureBlockSnapshots || modernState.is(net.minecraft.world.level.block.Blocks.SPAWNER) ? acc().getBlockState(p) : null;
        org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockEntity.mcc$placing(state);
        boolean moving = org.kylebeep.legacyconnector.v1_12_2.bridge.MovingLiquids1122.placing(p, state);
        try {
            boolean placed = mcc$writeLevel(p, modernState, flags);
            if (placed && stood != null) {
                org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockCore.addedWhileRecorded(acc(), p, stood);
                if (org.kylebeep.legacyconnector.core.PlacedSpawner.made(stood, modernState)) org.kylebeep.legacyconnector.core.PlacedSpawner.pig(acc(), p);
            }
            mcc$lookForWood(p, state, modernState);
            return placed;
        } finally {
            if (moving) org.kylebeep.legacyconnector.v1_12_2.bridge.MovingLiquids1122.placed();
            org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockEntity.mcc$placing(null);
        }
    }

    /** A mod's furnace, dispenser or chest. The game's own (the same classes here) were turned and paired by the write; a second pass would split a chest pair. */
    private static boolean mcc$modFrontBlock(Block block, IBlockState state) {
        if (!(block instanceof legacyconnector.v1_12_2.net.minecraft.block.BlockFurnace || block instanceof legacyconnector.v1_12_2.net.minecraft.block.BlockDispenser
                || block instanceof legacyconnector.v1_12_2.net.minecraft.block.BlockChest)) return false;
        BlockState modern = StatesBridge1122.toModern(state);
        return modern != null && !net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(modern.getBlock()).getNamespace().equals("minecraft");
    }

    /** A new furnace or dispenser whose front points into a wall turns round ({@link org.kylebeep.legacyconnector.core.LegacyFrontFacing}). */
    private BlockState mcc$outOfWall(net.minecraft.core.BlockPos p, BlockState state) {
        if (state == null || isRemote || !state.hasBlockEntity()) return state;
        var level = acc();
        if (level.getBlockState(p).is(state.getBlock())) return state; // onBlockAdded ran only when the block changed
        return org.kylebeep.legacyconnector.core.LegacyFrontFacing.keepingWritten(state, side -> {
            var at = p.relative(side);
            return !outsideRegion(at) && org.kylebeep.legacyconnector.core.LegacyFrontFacing.solidAt(level, at);
        });
    }

    private static final java.util.Map<Class<?>, Boolean> GENERATED_ON_ADDED = new java.util.concurrent.ConcurrentHashMap<>();
    private static final java.util.Set<Class<?>> FAILED_GENERATED_ADDED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /**
     * 1.12 ran {@code onBlockAdded} for every block a generator wrote (Chunk.setBlockState, when the block changed): a Forge fluid schedules
     * its first flow tick there, a mod's marker block schedules the tick that builds what it marks (ApocalypseCraft's city slots, #339), a
     * placeholder replaces itself. A generation region calls nothing, so it runs here for blocks whose class has its own, with this world
     * still routed through the region (what it reads, writes and schedules lands in the chunk being generated).
     */
    private void mcc$generatedBlockAdded(BlockPos pos, IBlockState state) {
        if (state == null) return;
        Block block = state.getBlock();
        if (block == null || !mcc$addedInGeneration(block, state) || mcc$besideUnknown(block, pos)) return;
        try {
            block.onBlockAdded(this, pos, state);
        } catch (RuntimeException | LinkageError e) {
            if (FAILED_GENERATED_ADDED.add(block.getClass())) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/WorldGen").warn("onBlockAdded of the generated block {} failed (logged once)",
                        block.getClass().getName(), e);
            }
        }
    }

    /** Whether a generated block of this class runs its {@code onBlockAdded}: it has its own, or inherits one that turns or connects it. */
    public static boolean mcc$addedInGeneration(Block block, IBlockState state) {
        boolean own = GENERATED_ON_ADDED.computeIfAbsent(block.getClass(), c -> org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockCore.overrides(block,
                "onBlockAdded", World.class, BlockPos.class, IBlockState.class));
        // a mod's rail inherits the method that connects it to its neighbours, a furnace, dispenser or chest the one that turns it
        // a mod's falling block the one that schedules its fall; the game's own sand gets that tick from the shape update of the finished chunk
        return own || block instanceof legacyconnector.v1_12_2.net.minecraft.block.BlockRailBase || mcc$modFrontBlock(block, state)
                || block instanceof legacyconnector.v1_12_2.net.minecraft.block.BlockFalling && !(block.mcc$modern instanceof net.minecraft.world.level.block.FallingBlock);
    }

    /**
     * A torch or fire takes itself away in the game's {@code onBlockAdded} when nothing holds it. Beside a place past the generation region nobody knows
     * yet what will stand there, so it stays; 1.12 populated eight blocks away from the unknown. A mod's own method is asked everywhere.
     */
    private boolean mcc$besideUnknown(Block block, BlockPos pos) {
        if (!(block instanceof legacyconnector.v1_12_2.net.minecraft.block.BlockTorch || block instanceof legacyconnector.v1_12_2.net.minecraft.block.BlockFire)) return false;
        if (org.kylebeep.legacyconnector.v1_12_2.adapter.LegacyOverrideLookup1122.overridesBeforeConnectorBase(block.getClass(), "onBlockAdded",
                World.class, BlockPos.class, IBlockState.class)) return false;
        for (EnumFacing side : EnumFacing.Plane.HORIZONTAL) if (outsideRegion(modern(pos.offset(side)))) return true;
        return false;
    }

    /** The {@code onBlockAdded} of a mod block whose write waited for its chunk and was placed through that chunk's generation region. */
    public static void mcc$deferredAdded(net.minecraft.server.level.WorldGenRegion region, net.minecraft.core.BlockPos p, BlockState placed) {
        IBlockState state = StatesBridge1122.toLegacy(placed);
        if (state == null || state.getBlock() == null || !mcc$addedInGeneration(state.getBlock(), state)) return;
        ensureGeneratedBlockEntity(region, p, placed);
        org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(region).mcc$generatedBlockAdded(new BlockPos(p.getX(), p.getY(), p.getZ()), state);
    }

    /**
     * A 1.12 door half stores only half of the door's state (lower: facing and open, upper: hinge and powered) and each half's
     * {@code getActualState} reads the rest from its partner; the modern door keeps all four on both halves. A half set next to its partner
     * (a generator or an item placing a vanilla door block by block, or from the legacy meta) takes facing/open from the lower and
     * hinge/powered from the upper, and the partner is brought to the same combination, so the two halves never disagree (#339).
     */
    private BlockState joinDoor(net.minecraft.core.BlockPos p, BlockState state, int flags) {
        if (state == null || !(state.getBlock() instanceof net.minecraft.world.level.block.DoorBlock)
                || !state.hasProperty(net.minecraft.world.level.block.DoorBlock.HALF)) return state;
        var half = state.getValue(net.minecraft.world.level.block.DoorBlock.HALF);
        boolean lower = half == net.minecraft.world.level.block.state.properties.DoubleBlockHalf.LOWER;
        // two lower halves generated on each other are one door, as in the 1.7.10 shim
        if (lower && acc() instanceof net.minecraft.server.level.WorldGenRegion && !outsideRegion(p.below())) {
            BlockState under = acc().getBlockState(p.below());
            if (under.getBlock() == state.getBlock() && under.getValue(net.minecraft.world.level.block.DoorBlock.HALF) == half) {
                return under.setValue(net.minecraft.world.level.block.DoorBlock.HALF, net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER);
            }
        }
        var np = lower ? p.above() : p.below();
        if (outsideRegion(np)) return state;
        BlockState n = acc().getBlockState(np);
        if (n.getBlock() != state.getBlock() || !n.hasProperty(net.minecraft.world.level.block.DoorBlock.HALF)
                || n.getValue(net.minecraft.world.level.block.DoorBlock.HALF) == half) return state;
        var lo = lower ? state : n;
        var up = lower ? n : state;
        var facing = net.minecraft.world.level.block.DoorBlock.FACING;
        var open = net.minecraft.world.level.block.DoorBlock.OPEN;
        var hinge = net.minecraft.world.level.block.DoorBlock.HINGE;
        var powered = net.minecraft.world.level.block.DoorBlock.POWERED;
        BlockState lo2 = lo.setValue(hinge, up.getValue(hinge)).setValue(powered, up.getValue(powered));
        BlockState up2 = up.setValue(facing, lo.getValue(facing)).setValue(open, lo.getValue(open));
        BlockState partner = lower ? up2 : lo2;
        if (partner != n) {
            if (acc() instanceof net.minecraft.server.level.WorldGenRegion region) region.setBlock(np, partner, 2);
            else acc().setBlock(np, partner, (flags & ~1) | 16);
        }
        return lower ? lo2 : up2;
    }

    /**
     * 1.12 joined two chests standing side by side on its own (BlockChest checked its neighbours); a modern chest stores the pairing in its
     * state (type left/right), so a lone chest set next to another lone one of the same block is paired with it here, the neighbour turned
     * to the same facing as 1.12 did. Structures that place double chests block by block get one double chest, not two single ones.
     */
    private BlockState joinChest(net.minecraft.core.BlockPos p, BlockState state, int flags) {
        if (state == null || !(state.getBlock() instanceof net.minecraft.world.level.block.ChestBlock)) return state;
        var joined = org.kylebeep.legacyconnector.core.LegacyChestJoin.join(p, state, q -> outsideRegion(q) ? null : org.kylebeep.legacyconnector.core.LegacyChunkRead.asked(acc(), q, () -> acc().getBlockState(q), null),
                q -> !outsideRegion(q) && org.kylebeep.legacyconnector.core.LegacyFrontFacing.solidAt(acc(), q));
        if (joined == null) return state;
        if (acc() instanceof net.minecraft.server.level.WorldGenRegion region) region.setBlock(joined.partnerPos(), joined.partner(), 2);
        else acc().setBlock(joined.partnerPos(), joined.partner(), (flags & ~1) | 2 | 16);
        return joined.self();
    }

    /**
     * A write of a populator past its generation region is placed once that chunk is loaded: 1.12 generated the chunk on the spot
     * (Aether's bronze dungeon spans several chunks; overworld generators place templates of cities and ruins wider than the three
     * chunks a region holds, #339). Never applied with neighbour updates, so it cannot wait on another chunk. The shifted deep-layer
     * pass defers nothing: it reruns the whole generator lower down and keeps only its ore writes, which cannot be judged here.
     */
    private void deferOutsideRegion(net.minecraft.core.BlockPos p, IBlockState state) {
        if (state == null) return;
        deferOutsideRegion(p, StatesBridge1122.toModern(state));
    }

    private void deferOutsideRegion(net.minecraft.core.BlockPos p, BlockState modernState) {
        if (!(acc() instanceof net.minecraft.server.level.WorldGenRegion r) || shifted()) return;
        if (r instanceof org.kylebeep.legacyconnector.core.worldgen.StructurePreviews.Land land) land.goOn();
        if (org.kylebeep.legacyconnector.core.worldgen.RegionChunks.oldLand(r, p)) return; // refused inside the region too
        // air too: the corridors a maze generator carves into rock it spilled past the region (Erebus' antlion maze) are air writes
        if (modernState == null) return;
        // an ore goes where rock is once the chunk is there: what its generator found was the predicted terrain
        if (modernState.is(net.neoforged.neoforge.common.Tags.Blocks.ORES) && !org.kylebeep.legacyconnector.core.worldgen.InPlaceStructureGuard.holdsBlockEntity(modernState))
            org.kylebeep.legacyconnector.v1_7_10.bridge.DeferredGenWrites.ore(r.getLevel(), p, modernState,
                    org.kylebeep.legacyconnector.v1_7_10.bridge.GenerationFarReads.state(r, p));
        else org.kylebeep.legacyconnector.v1_7_10.bridge.DeferredGenWrites.block(r.getLevel(), p, modernState);
    }

    /**
     * A vanilla leaf written with 1.12.2's "check decay" mark (the default state of {@code Blocks.LEAVES} has it, and {@code beginLeavesDecay} sets it) counts its
     * distance to wood at once and decays without any. One written without the mark stays until something beside it changes. The mark is no part of the modern
     * state, so setting it on a leaf changes no block: asked after every write, whatever that answered.
     */
    private void mcc$lookForWood(net.minecraft.core.BlockPos p, IBlockState written, BlockState placed) {
        if (isRemote || !org.kylebeep.legacyconnector.core.flatten.OldLeaves.decays(placed)) return;
        var check = legacyconnector.v1_12_2.net.minecraft.block.BlockLeaves.CHECK_DECAY;
        if (written.getPropertyKeys().contains(check) && written.getValue(check) && acc().getBlockState(p) == placed) acc().scheduleTick(p, placed.getBlock(), 1);
    }

    /** A leaf of a template, placed as its modern state: see {@link #mcc$lookForWood}. */
    public void mcc$templateLeaf(BlockPos pos, IBlockState written, BlockState placed) {
        if (written != null) mcc$lookForWood(modern(pos), written, placed);
    }

    /** Has a generated block shaped by its neighbours when its chunk is finished, if {@link #mcc$shapedByNeighbours it needs that}. */
    private static void mcc$shapeWhenFinished(net.minecraft.server.level.WorldGenRegion region, net.minecraft.core.BlockPos p, BlockState state) {
        if (mcc$shapedByNeighbours(state)) region.getChunk(p).markPosForPostprocessing(p);
    }

    /**
     * What 1.12.2 worked out from the neighbours while drawing, or did by itself after a write, and the modern game does in the shape update of a finished chunk:
     * connections (fences, panes, walls, stairs, gates in walls, redstone, tripwire, chorus, fire), snow on grass, a note block's sound, sand that falls, water that flows.
     * Nothing else: the update also takes away what it finds unsupported, which 1.12.2 left alone until something beside it changed, and it goes from the lowest
     * section up, so it cut long vines at the section borders. Blocks of mods have no such update.
     */
    static boolean mcc$shapedByNeighbours(BlockState state) {
        var b = state.getBlock();
        return legacyconnector.v1_7_10.net.minecraft.world.World.mcc$connectsToNeighbours(state) || !state.getFluidState().isEmpty()
                || b instanceof net.minecraft.world.level.block.FenceGateBlock || b instanceof net.minecraft.world.level.block.RedStoneWireBlock
                || b instanceof net.minecraft.world.level.block.TripWireBlock || b instanceof net.minecraft.world.level.block.ChorusPlantBlock
                || b instanceof net.minecraft.world.level.block.SnowyDirtBlock || b instanceof net.minecraft.world.level.block.NoteBlock
                || b instanceof net.minecraft.world.level.block.FireBlock || b instanceof net.minecraft.world.level.block.FallingBlock;
    }

    /** Places a modern state (vanilla template blocks keep their properties this way), with the same rules as {@link #setBlockState}. */
    public boolean mcc$setModernState(BlockPos pos, BlockState modernState, int flags) {
        var p = modern(pos);
        if (isOutsideBuildHeight(pos)) return false;
        if (outsideRegion(p)) {
            mcc$buildsOutside(p, modernState);
            deferOutsideRegion(p, modernState); // vanilla blocks of a template spill past the region like mod blocks
            return false;
        }
        if (org.kylebeep.legacyconnector.core.TileTickReads.refuses(acc(), p)) return false;
        mcc$loadForWrite(p);
        if (acc() instanceof ServerLevel late) {
            var read = org.kylebeep.legacyconnector.core.LateWrites.chunk(late, p, modernState);
            if (read != null) return org.kylebeep.legacyconnector.core.LateWrites.put(late, read, p, modernState);
        }
        BlockState rock = mcc$builds(p, modernState);
        if (refusedByOrePartition(p, modernState)) {
            if (shifted()) {
                recordShiftedWrite(p, modernState);
            } else if (rock != null) {
                BlockState written = modernState;
                BlockPos at = pos.toImmutable();
                WALLS.get().ask(p, new LeftOut(() -> mcc$setModernState(at, written, flags)));
            }
            return false;
        }
        modernState = mcc$outOfWall(p, modernState);
        modernState = joinPlant(p, modernState);
        if (!org.kylebeep.legacyconnector.core.worldgen.InPlaceStructureGuard.allowWrite(acc(), p, modernState)) return false;
        if (acc() instanceof net.minecraft.server.level.WorldGenRegion region) {
            org.kylebeep.legacyconnector.v1_7_10.bridge.DeferredGenWrites.overwritten(region.getLevel(), p);
            boolean placed = region.setBlock(p, modernState, flags & ~1);
            if (placed && rock != null && shifted()) WALLS.get().ask(p, new PlacedDeep(rock, modernState));
            if (placed) {
                mcc$shapeWhenFinished(region, p, modernState);
                ensureGeneratedBlockEntity(region, p, modernState);
            }
            return placed;
        }
        return mcc$writeLevel(p, modernState, flags);
    }

    /** The upper half of a tall plant names no plant in 1.12 (its metadata, and a template's state, say sunflower): the lower half decides. */
    private BlockState joinPlant(net.minecraft.core.BlockPos p, BlockState state) {
        return org.kylebeep.legacyconnector.core.PlantHalves.join(p, state, q -> outsideRegion(q) ? null : acc().getBlockState(q),
                (q, half) -> acc().setBlock(q, half, 2 | 16));
    }

    /**
     * The doors of the game at, over and under a block that was just written hear of it, as 1.12's notification told them ({@link
     * org.kylebeep.legacyconnector.core.DoorHalves}): on a level and in a generation region, which has no notifications. A door outside the region stays.
     */
    public void mcc$tellDoors(BlockPos pos) {
        var level = acc();
        if (level == null) return;
        boolean region = level instanceof net.minecraft.server.level.WorldGenRegion;
        var p = modern(pos);
        for (int dy = -1; dy <= 1; dy++) {
            org.kylebeep.legacyconnector.core.DoorHalves.neighbourChanged(p.above(dy), q -> level.isOutsideBuildHeight(q) || outsideRegion(q) ? null : level.getBlockState(q),
                    q -> level.getBlockState(q).isFaceSturdy(level, q, net.minecraft.core.Direction.UP),
                    q -> level.setBlock(q, org.kylebeep.legacyconnector.core.DoorHalves.gone(), region ? 2 : 3 | 16),
                    (q, state) -> {
                        if (level instanceof net.minecraft.server.level.ServerLevel server) net.minecraft.world.level.block.Block.dropResources(state, server, q);
                    });
        }
    }

    private boolean mcc$writeLevel(net.minecraft.core.BlockPos p, BlockState modernState, int flags) {
        var level = acc();
        modernState = org.kylebeep.legacyconnector.core.NeighbourUpdates.drawn(modernState, level, p);
        legacyconnector.v1_12_2.net.minecraft.block.BlockFalling.mcc$wrote(level, p);
        boolean placed = org.kylebeep.legacyconnector.core.NeighbourUpdates.setBlock(level, p, modernState, flags, 0);
        if (placed) org.kylebeep.legacyconnector.core.ClickAim.wrote(level, p, flags);
        return placed;
    }

    /** Generation only records a stub for a placed block entity, but legacy generators fill theirs right away (chest loot, spawners). */
    private static void ensureGeneratedBlockEntity(net.minecraft.server.level.WorldGenRegion region, net.minecraft.core.BlockPos p, BlockState state) {
        var chunk = region.getChunk(p);
        // A proto chunk keeps the block entity of the block that stood here before (a structure block of a template that a generator turns into a
        // chest or spawner, Twilight Forest's data markers): it must go, or getTileEntity answers a structure block's view for the new block.
        var stale = chunk.getBlockEntity(p);
        // Also when another block took the place: all legacy tile entities share one type, and 1.12 made a new one for a new block
        // (TileEntity.shouldRefresh), so a generator that casts the tile entity got the old block's.
        if (stale != null && (!stale.getType().isValid(state) || !stale.getBlockState().is(state.getBlock()))) {
            chunk.removeBlockEntity(p);
        } else if (stale instanceof org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockEntity host && host.getBlockState() != state) {
            // the same block in another state: 1.12 asked the tile entity whether it goes, and the block made the one of the new state
            host.mcc$setBlockState(state, org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(region));
        }
        if (!state.hasBlockEntity() || chunk.getBlockEntity(p) != null) return;
        var be = org.kylebeep.legacyconnector.core.SwappedTiles.make(p, state);
        if (be != null) chunk.setBlockEntity(be);
    }

    public boolean setBlockToAir(BlockPos pos) {
        return setBlockState(pos, org.kylebeep.legacyconnector.v1_12_2.bridge.Vanilla1122.airState(), 3);
    }

    public boolean destroyBlock(BlockPos pos, boolean dropBlock) {
        var p = modern(pos);
        if (outsideRegion(p) || mcc$aboveOrBelow(pos) || org.kylebeep.legacyconnector.core.TileTickReads.refuses(acc(), p)) return false;
        return org.kylebeep.legacyconnector.core.BreakExperience.destroyWithout(acc(), p, dropBlock);
    }

    /** Above or below the running level: 1.12.2 wrote nothing there and did not take the chunk, which Lithium's Level.getBlockState does first. */
    private boolean mcc$aboveOrBelow(BlockPos pos) {
        return acc() instanceof net.minecraft.world.level.Level level && level.isOutsideBuildHeight(modern(pos));
    }

    @Override
    public boolean isAirBlock(BlockPos pos) {
        if (mcc$accessRef == null) {
            IBlockState state = getBlockState(pos); // the subclass may be what answers it
            return state == null || state.getBlock().isAir(state, this, pos);
        }
        int under = mcc$underWorld(pos);
        if (under != 0) return under == 2;
        BlockState there = mcc$state(modern(pos));
        if (!(there.getBlock() instanceof org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Block)) return there.isAir();
        IBlockState state = getBlockState(pos); // a mod's block says itself whether it is air
        return state.getBlock().isAir(state, this, pos);
    }

    public boolean isBlockLoaded(BlockPos pos) {
        return isBlockLoaded(pos, true);
    }

    public boolean isBlockLoaded(BlockPos pos, boolean allowEmpty) {
        if (acc() != null && isOutsideBuildHeight(pos)) return false;
        return isChunkLoaded(pos.getX() >> 4, pos.getZ() >> 4, allowEmpty);
    }

    /** Asked for every chunk by the methods around it. Abstract in 1.12.2: a mod's own world (one behind no level of the game) answers itself. */
    protected boolean isChunkLoaded(int x, int z, boolean allowEmpty) {
        if (mcc$ownChunks != null) return mcc$ownChunks.getLoadedChunk(x, z) != null;
        if (acc() == null) return false;
        if (acc() instanceof ServerLevel sl) return org.kylebeep.legacyconnector.core.ReadyChunks.whole(sl, x, z) != null;
        // (a finished region a mod kept: the live world has it)
        return org.kylebeep.legacyconnector.core.worldgen.RegionChunks.hasTerrain(acc(), x, z) || org.kylebeep.legacyconnector.core.worldgen.RegionChunks.letGo(acc(), x, z) != null;
    }

    public boolean isAreaLoaded(BlockPos center, int radius) {
        return isAreaLoaded(center, radius, true);
    }

    public boolean isAreaLoaded(BlockPos center, int radius, boolean allowEmpty) {
        return isAreaLoaded(center.getX() - radius, center.getY() - radius, center.getZ() - radius, center.getX() + radius, center.getY() + radius,
                center.getZ() + radius, allowEmpty);
    }

    public boolean isAreaLoaded(BlockPos from, BlockPos to) {
        return isAreaLoaded(from, to, true);
    }

    public boolean isAreaLoaded(BlockPos from, BlockPos to, boolean allowEmpty) {
        return isAreaLoaded(from.getX(), from.getY(), from.getZ(), to.getX(), to.getY(), to.getZ(), allowEmpty);
    }

    public boolean isAreaLoaded(legacyconnector.v1_12_2.net.minecraft.world.gen.structure.StructureBoundingBox box) {
        return isAreaLoaded(box, true);
    }

    public boolean isAreaLoaded(legacyconnector.v1_12_2.net.minecraft.world.gen.structure.StructureBoundingBox box, boolean allowEmpty) {
        return isAreaLoaded(box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ, allowEmpty);
    }

    public boolean isAreaLoaded(int x1, int y1, int z1, int x2, int y2, int z2, boolean allowEmpty) {
        if (y2 < (acc() == null ? 0 : acc().getMinBuildHeight()) || y1 >= (acc() == null ? 256 : acc().getMaxBuildHeight())) return false;
        for (int cx = x1 >> 4; cx <= x2 >> 4; cx++) {
            for (int cz = z1 >> 4; cz <= z2 >> 4; cz++) {
                if (!isChunkLoaded(cx, cz, allowEmpty)) return false;
            }
        }
        return true;
    }

    public boolean isOutsideBuildHeight(BlockPos pos) {
        return mcc$outsideBuildHeight(pos);
    }

    /**
     * The lowest y a mod's hard-coded {@code pos.getY() < 0} means (loader PosHeightChecks): the running level's bottom, 1.12's 0 in generation
     * views, in a shifted generation pass and with legacy.deepWorld1122 off.
     */
    public int mcc$buildBottom() {
        LevelAccessor a = acc();
        return a instanceof Level && SHIFT.get()[0] == 0 && org.kylebeep.legacyconnector.core.LegacyConfig.deepWorld1122() ? a.getMinBuildHeight() : 0;
    }

    /** One above the highest y (see {@link #mcc$buildBottom}); 256 in generation views. */
    public int mcc$buildTop() {
        LevelAccessor a = acc();
        return a instanceof Level && SHIFT.get()[0] == 0 ? a.getMaxBuildHeight() : 256;
    }

    /** Bound a legacy feature's directional air scan without changing normal out-of-world reads. */
    public static boolean mcc$boundedAirScan(boolean air, World world, BlockPos pos, int direction) {
        if (!air || world == null || pos == null) return air;
        LevelAccessor view = world.acc();
        if (view == null) return true;
        long y = (long) pos.getY() + SHIFT.get()[0];
        return direction < 0 ? y >= view.getMinBuildHeight() : y < view.getMaxBuildHeight();
    }

    private boolean mcc$outsideBuildHeight(BlockPos pos) {
        // 1.12's world started at y=0: the modern overworld goes down to -64, but mods index chunk section arrays with y>>4 (AbyssalCraft's explosions threw on -2)
        // (legacy.deepWorld1122, on by default: machines such as quarries reach the deepslate layers; off keeps 1.12's floor at y=0)
        return (pos.getY() < 0 && !org.kylebeep.legacyconnector.core.LegacyConfig.deepWorld1122()) || (acc() == null ? pos.getY() >= 256 : acc().isOutsideBuildHeight(pos.getY() + SHIFT.get()[0]));
    }

    public boolean isValid(BlockPos pos) {
        return !isOutsideBuildHeight(pos) && pos.getX() >= -30000000 && pos.getZ() >= -30000000 && pos.getX() < 30000000 && pos.getZ() < 30000000;
    }

    public boolean isBlockNormalCube(BlockPos pos, boolean _default) {
        if (mcc$ownChunks != null) {
            if (isOutsideBuildHeight(pos)) return false;
            Chunk own = mcc$ownChunks.getLoadedChunk(pos.getX() >> 4, pos.getZ() >> 4);
            if (own == null || own.isEmpty()) return _default;
            IBlockState there = getBlockState(pos);
            return there.getBlock().isNormalCube(there, this, pos);
        }
        int under = mcc$underWorld(pos);
        if (under != 0) return under == 1;
        var p = modern(pos);
        var land = mcc$land(p);
        if (land == null || !isBlockLoaded(pos) && mcc$atHand(p.getX(), p.getZ()) == null) return _default;
        return org.kylebeep.legacyconnector.v1_12_2.bridge.BlockBridge1122.normalCube(land, p, mcc$state(p));
    }

    public boolean isBlockFullCube(BlockPos pos) {
        if (mcc$ownChunks != null) {
            var box = getBlockState(pos).getCollisionBoundingBox(this, pos);
            return box != null && box.getAverageEdgeLength() >= 1.0D;
        }
        int under = mcc$underWorld(pos);
        if (under != 0) return under == 1;
        var p = modern(pos);
        var land = mcc$land(p);
        return acc() != null && mcc$state(p).isCollisionShapeFullBlock(land == null ? acc() : land, p);
    }

    public boolean isSideSolid(BlockPos pos, EnumFacing side) {
        return isSideSolid(pos, side, false);
    }

    @Override
    public boolean isSideSolid(BlockPos pos, EnumFacing side, boolean _default) {
        if (mcc$ownChunks != null) {
            if (!isValid(pos)) return _default;
            Chunk own = getChunk(pos);
            if (own == null || own.isEmpty()) return _default;
            IBlockState there = getBlockState(pos);
            return there.getBlock().isSideSolid(there, this, pos, side);
        }
        int under = mcc$underWorld(pos);
        if (under != 0) return under == 1;
        var p = modern(pos);
        mcc$loadForAction(p); // Forge took the chunk, isBlockNormalCube only looked
        var land = mcc$land(p);
        if (land == null || !isBlockLoaded(pos) && mcc$atHand(p.getX(), p.getZ()) == null) return _default;
        Boolean game = org.kylebeep.legacyconnector.v1_12_2.bridge.BlockFaces1122.gameSideSolid(getBlockState(pos), this, pos, side);
        if (game != null) return game;
        return org.kylebeep.legacyconnector.core.SolidFaces.isSideSolid(mcc$state(p), land, p, side.mcc$modern());
    }

    public boolean isBlockModifiable(EntityPlayer player, BlockPos pos) {
        return mcc$get$provider(this).canMineBlock(player, pos);
    }

    /** Vanilla's check: spawn protection and the world border. */
    public boolean canMineBlockBody(EntityPlayer player, BlockPos pos) {
        ServerLevel sl = serverLevel();
        var modernPlayer = player == null ? null : player.mcc$player();
        if (sl == null || modernPlayer == null) return true;
        return !sl.getServer().isUnderSpawnProtection(sl, modern(pos), modernPlayer) && sl.getWorldBorder().isWithinBounds(modern(pos));
    }

    /**
     * Height of the first block that stops motion or holds fluid, scanning down. In a generation region only the generation
     * heightmaps exist, so the surface is found from the blocks themselves.
     *
     * <p>A shifted pass of the deep layer is told the height the normal pass sees, here and wherever the height of a column is asked: generators draw the
     * height of a vein from it (Thaumcraft's amber and crystals), and with another answer in every pass the passes made different veins, of which none
     * kept most of those that came out above y=64. The passes keep ores only, so nothing is built on that surface.
     */
    private int surface(int x, int z, Heightmap.Types type) {
        return surfaceModern(x, z, type);
    }

    private int surfaceModern(int x, int z, Heightmap.Types type) {
        if (acc() == null) return 0;
        if (acc() instanceof net.minecraft.server.level.WorldGenRegion region) {
            net.minecraft.core.BlockPos.MutableBlockPos p = new net.minecraft.core.BlockPos.MutableBlockPos(x, 0, z);
            boolean far = outsideRegion(p) && !shifted();
            if (!far && !org.kylebeep.legacyconnector.core.worldgen.RegionChunks.readable(region, x >> 4, z >> 4)) {
                var land = mcc$land(p);
                return land == null ? region.getSeaLevel() : land.getHeight(type, x, z);
            }
            boolean noLeaves = type == Heightmap.Types.MOTION_BLOCKING_NO_LEAVES;
            boolean noFluid = type == Heightmap.Types.OCEAN_FLOOR || type == Heightmap.Types.OCEAN_FLOOR_WG;
            // nothing but air above the chunk's highest filled section (past the region the prediction answers instead of a chunk)
            int from = far ? region.getMaxBuildHeight() : Chunk.mcc$aboveFilled(region.getChunk(x >> 4, z >> 4));
            for (int y = from - 1; y >= region.getMinBuildHeight(); y--) {
                var state = far ? org.kylebeep.legacyconnector.v1_7_10.bridge.GenerationFarReads.state(region, p.set(x, y, z)) : region.getBlockState(p.set(x, y, z));
                if (state.isAir()) continue;
                if (noLeaves && org.kylebeep.legacyconnector.v1_7_10.bridge.SurfaceBlocks.leaves(state)) continue;
                if (type == Heightmap.Types.WORLD_SURFACE || state.blocksMotion() || !noFluid && !state.getFluidState().isEmpty()) return y + 1;
            }
            return region.getMinBuildHeight();
        }
        if (unloaded(new net.minecraft.core.BlockPos(x, 0, z)) || mcc$neverArrives(x, z)) {
            var kept = mcc$atHand(x, z);
            return kept == null ? 0 : kept.getHeight(type, x & 15, z & 15) + 1;
        }
        return acc().getHeight(type, x, z);
    }

    public BlockPos getHeight(BlockPos pos) {
        return new BlockPos(pos.getX(), getHeight(pos.getX(), pos.getZ()), pos.getZ());
    }

    public int getHeight(int x, int z) {
        if (x < -30000000 || z < -30000000 || x >= 30000000 || z >= 30000000) return seaLevel + 1;
        if (mcc$ownChunks != null) return isChunkLoaded(x >> 4, z >> 4, true) ? getChunk(x >> 4, z >> 4).getHeightValue(x & 15, z & 15) : 0;
        if (acc() instanceof net.minecraft.server.level.WorldGenRegion region && (shifted() || !outsideRegion(new net.minecraft.core.BlockPos(x, 0, z)))
                && org.kylebeep.legacyconnector.core.worldgen.RegionChunks.readable(region, x >> 4, z >> 4)) {
            return Chunk.mcc$lightHeight(this, region.getChunk(x >> 4, z >> 4), x, z);
        }
        var kept = org.kylebeep.legacyconnector.core.worldgen.KeptLand.over(acc(), x >> 4, z >> 4);
        if (kept != null) return Chunk.mcc$lightHeight(this, kept.getChunk(x >> 4, z >> 4), x, z);
        // 1.12 answered 0 here for a chunk that was not loaded, and loaded none
        if (acc() instanceof ServerLevel sl && org.kylebeep.legacyconnector.core.TileTickReads.nobodyAsked(sl, x >> 4, z >> 4) && mcc$atHand(x, z) == null) return 0;
        // the chunk's height map of 1.12: above the topmost block that takes light away; grass, flowers, torches, snow layers and glass do not count.
        // The top block of any kind bounds it from above, so mostly one block is read; the modern maps by motion miss cobwebs and count glass and fences
        return mcc$walkDown(x, z, surfaceModern(x, z, Heightmap.Types.WORLD_SURFACE), (land, below, p) -> mcc$dimsLight(this, land, below, p));
    }

    /**
     * Whether a block counts in 1.12's height map: its 1.12.2 light opacity there (a mod's block is asked with the world, as a loaded chunk did), or
     * the modern one of a block 1.12.2 never had.
     */
    public static boolean mcc$dimsLight(World world, net.minecraft.world.level.BlockGetter blocks, BlockState state, net.minecraft.core.BlockPos p) {
        return StatesBridge1122.dimsLight(world, blocks, state, p, mcc$shift());
    }

    /** How far legacy heights lie above the modern ones while a populator runs a second time for the deep layer, else 0. */
    public static int mcc$shift() {
        return SHIFT.get()[0];
    }

    /** Whether {@link #mcc$walkDown} stops at a block; {@code land} is what the walk reads, which a region a mod kept may have let go of meanwhile. */
    private interface SurfaceBlock {
        boolean counts(net.minecraft.world.level.BlockGetter land, BlockState state, net.minecraft.core.BlockPos p);
    }

    /** From a modern height of the column down to the first free y above a block that counts; the height itself where the column cannot be read. */
    private int mcc$walkDown(int x, int z, int y, SurfaceBlock wanted) {
        var farRegion = acc() instanceof net.minecraft.server.level.WorldGenRegion g && !shifted() && outsideRegion(new net.minecraft.core.BlockPos(x, 0, z)) ? g : null;
        boolean readable = farRegion != null || (acc() instanceof net.minecraft.server.level.WorldGenRegion region ? org.kylebeep.legacyconnector.core.worldgen.RegionChunks.readable(region, x >> 4, z >> 4)
                : acc() != null && !unloaded(new net.minecraft.core.BlockPos(x, 0, z)) && !mcc$neverArrives(x, z));
        // a finished generation region a mod kept: the live land, whose height came from there too
        net.minecraft.world.level.BlockGetter land = readable ? acc() : acc() instanceof net.minecraft.server.level.WorldGenRegion ? mcc$land(new net.minecraft.core.BlockPos(x, 0, z)) : mcc$atHand(x, z);
        if (land == null) return y;
        int min = land.getMinBuildHeight();
        net.minecraft.core.BlockPos.MutableBlockPos p = new net.minecraft.core.BlockPos.MutableBlockPos();
        while (y > min) {
            p.set(x, y - 1, z);
            var below = farRegion != null ? org.kylebeep.legacyconnector.v1_7_10.bridge.GenerationFarReads.state(farRegion, p) : land.getBlockState(p);
            if (wanted.counts(land, below, p)) break;
            y--;
        }
        return y;
    }

    public int getChunksLowestHorizon(int x, int z) {
        if (mcc$ownChunks != null && !isChunkLoaded(x >> 4, z >> 4, true)) return 0;
        Chunk c = getChunk(x >> 4, z >> 4);
        return c == null ? 0 : c.getLowestHeight();
    }

    public BlockPos getTopSolidOrLiquidBlock(BlockPos pos) {
        if (mcc$ownChunks != null) return org.kylebeep.legacyconnector.v1_12_2.bridge.OwnWorldReads1122.ground(this, pos);
        // 1.12 loaded (or generated) the chunk it asked: a teleporter placing a player in another dimension reads the surface of a chunk nobody has loaded yet
        if (REGIONS.get() == 0 && acc() instanceof ServerLevel sl && sl.getServer().isSameThread()
                && org.kylebeep.legacyconnector.core.worldgen.LegacySearches.mayLoad(sl, pos.getX() >> 4, pos.getZ() >> 4)) org.kylebeep.legacyconnector.core.LegacyChunkRead.ready(sl, pos.getX(), pos.getZ());
        // 1.12 went down to the first block whose material blocks movement and that is neither leaves nor foliage: through water and lava, so under the sea the answer is
        // the water just above the floor (mods test that for liquid to keep structures off the sea, Techguns among them)
        int x = pos.getX(), z = pos.getZ();
        int y = mcc$walkDown(x, z, surfaceModern(x, z, Heightmap.Types.WORLD_SURFACE), (land, below, p) -> StatesBridge1122.isGround(this, below, p, mcc$shift()));
        return new BlockPos(x, mcc$topOrNone(y), z);
    }

    public BlockPos getPrecipitationHeight(BlockPos pos) {
        if (mcc$ownChunks != null) return getChunk(pos).getPrecipitationHeight(pos);
        return new BlockPos(pos.getX(), mcc$topOrNone(surfaceModern(pos.getX(), pos.getZ(), Heightmap.Types.MOTION_BLOCKING)), pos.getZ());
    }

    /** A modern surface height as legacy code sees it, or 1.12's -1 for a column without such a block (the End's void); getHeight answers 0 there. */
    private int mcc$topOrNone(int modern) {
        return acc() != null && modern <= acc().getMinBuildHeight() ? org.kylebeep.legacyconnector.core.worldgen.WorldFloor.NO_BLOCK : modern;
    }

    public IBlockState getGroundAboveSeaLevel(BlockPos pos) {
        BlockPos p = new BlockPos(pos.getX(), getSeaLevel(), pos.getZ());
        while (!isAirBlock(p.up()) && p.getY() < 320) p = p.up();
        return getBlockState(p);
    }

    public boolean canSeeSky(BlockPos pos) {
        if (mcc$ownChunks != null) return getChunk(pos).canSeeSky(pos);
        if (acc() == null) return false;
        var p = modern(pos);
        // a chunk being generated has no light yet and canSeeSky reads the sky light: the heightmap answers, as 1.12's did (#326)
        if (acc() instanceof net.minecraft.server.level.WorldGenRegion) {
            // past the region the terrain is read as it will be, as for blocks; a chunk nobody has sees no sky (1.12.2's EmptyChunk)
            // (the map by light, as in Chunk.canSeeSky: glass, fences and torches hide no sky, cobwebs do)
            if (!outsideRegion(p) || shifted()) {
                var land = mcc$land(p);
                if (land != acc()) return land != null && land.canSeeSky(p);
            }
            return p.getY() >= getHeight(p.getX(), p.getZ());
        }
        return !unloaded(p) && acc().canSeeSky(p);
    }

    /** As {@link #canSeeSky}, but below the sea level water (any liquid) does not hide the sky. */
    public boolean canBlockSeeSky(BlockPos pos) {
        if (acc() == null && mcc$ownChunks == null) return false;
        if (pos.getY() >= getSeaLevel()) return canSeeSky(pos);
        BlockPos top = new BlockPos(pos.getX(), getSeaLevel(), pos.getZ());
        if (!canSeeSky(top)) return false;
        for (BlockPos p = top.down(); p.getY() > pos.getY(); p = p.down()) {
            IBlockState state = getBlockState(p);
            if (state.getBlock().getLightOpacity(state, this, top) > 0 && !state.getMaterial().isLiquid()) return false;
        }
        return true;
    }

    public boolean containsAnyLiquid(AxisAlignedBB bb) {
        if (acc() == null) return false;
        var box = bb.mcc$modern();
        var p = new net.minecraft.core.BlockPos.MutableBlockPos();
        for (int x = (int) Math.floor(box.minX); x < Math.ceil(box.maxX); x++) {
            for (int y = (int) Math.floor(box.minY); y < Math.ceil(box.maxY); y++) {
                for (int z = (int) Math.floor(box.minZ); z < Math.ceil(box.maxZ); z++) {
                    p.set(x, y, z);
                    IBlockState s = StatesBridge1122.toLegacy(mcc$state(p));
                    // Forge: the block may answer for itself (one that holds water in a part of its space)
                    Boolean own = s == null ? null : s.getBlock().isAABBInsideLiquid(this, new BlockPos(x, y, z), bb);
                    if (own != null ? own : s != null && s.getMaterial().isLiquid() || !mcc$state(p).getFluidState().isEmpty()) return true;
                }
            }
        }
        return false;
    }

    public boolean isMaterialInBB(AxisAlignedBB bb, Material material) {
        if (acc() == null) return false;
        var box = bb.mcc$modern();
        var p = new net.minecraft.core.BlockPos.MutableBlockPos();
        for (int x = (int) Math.floor(box.minX); x < Math.ceil(box.maxX); x++) {
            for (int y = (int) Math.floor(box.minY); y < Math.ceil(box.maxY); y++) {
                for (int z = (int) Math.floor(box.minZ); z < Math.ceil(box.maxZ); z++) {
                    p.set(x, y, z);
                    IBlockState s = StatesBridge1122.toLegacy(mcc$state(p));
                    if (s == null) continue;
                    // Forge: the block may answer for itself (a carved block holds water in a part of its space), yes or no for the whole box
                    Boolean own = s.getBlock().isAABBInsideMaterial(this, new BlockPos(x, y, z), bb, material);
                    if (own != null) return own;
                    if (s.getMaterial() == material) return true;
                }
            }
        }
        return false;
    }

    public boolean isFlammableWithin(AxisAlignedBB bb) {
        if (acc() == null) return false;
        var box = bb.mcc$modern();
        var p = new net.minecraft.core.BlockPos.MutableBlockPos();
        for (int x = (int) Math.floor(box.minX); x < Math.ceil(box.maxX); x++) {
            for (int y = (int) Math.floor(box.minY); y < Math.ceil(box.maxY); y++) {
                for (int z = (int) Math.floor(box.minZ); z < Math.ceil(box.maxZ); z++) {
                    var s = mcc$state(p.set(x, y, z));
                    if (s.is(net.minecraft.tags.BlockTags.FIRE) || s.is(net.minecraft.world.level.block.Blocks.LAVA)) return true;
                    if (s.isAir()) continue;
                    BlockPos at = new BlockPos(x, y, z);
                    if (getBlockState(at).getBlock().isBurning(this, at)) return true; // Forge: a mod's block may burn too
                }
            }
        }
        return false;
    }

    /** Whether the box touches a block of the material (1.12 also pushed the entity along the flow; the modern entity does that itself). */
    public boolean handleMaterialAcceleration(AxisAlignedBB bb, Material material, Entity entity) {
        return isMaterialInBB(bb, material);
    }

    public boolean collidesWithAnyBlock(AxisAlignedBB bb) {
        return acc() != null && acc().getBlockCollisions(null, bb.mcc$modern()).iterator().hasNext();
    }

    public boolean checkBlockCollision(AxisAlignedBB bb) {
        if (acc() == null) return false;
        var box = bb.mcc$modern();
        var p = new net.minecraft.core.BlockPos.MutableBlockPos();
        for (int x = (int) Math.floor(box.minX); x < Math.ceil(box.maxX); x++) {
            for (int y = (int) Math.floor(box.minY); y < Math.ceil(box.maxY); y++) {
                for (int z = (int) Math.floor(box.minZ); z < Math.ceil(box.maxZ); z++) {
                    if (!mcc$state(p.set(x, y, z)).isAir()) return true;
                }
            }
        }
        return false;
    }

    /** Boxes of the blocks colliding with {@code bb} (and the world border, as 1.12 added it), and for an entity those of the solid entities there. */
    public List<AxisAlignedBB> getCollisionBoxes(Entity entity, AxisAlignedBB bb) {
        // one exit at the end, as in 1.12 (coremods patch the code before its single "return list")
        List<AxisAlignedBB> out = new ArrayList<>();
        mcc$collectCollisionBoxes(entity, bb, out);
        var bus = legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS;
        if (bus.mcc$hasListeners(legacyconnector.v1_12_2.net.minecraftforge.event.world.GetCollisionBoxesEvent.class)) {
            try {
                bus.post(new legacyconnector.v1_12_2.net.minecraftforge.event.world.GetCollisionBoxesEvent(this, entity, bb, out));
            } catch (RuntimeException | LinkageError e) {
                // the boxes as they are
            }
        }
        return out;
    }

    private void mcc$collectCollisionBoxes(Entity entity, AxisAlignedBB bb, List<AxisAlignedBB> out) {
        if (acc() == null) {
            org.kylebeep.legacyconnector.v1_12_2.bridge.OwnWorldReads1122.boxes(this, entity, bb, out);
            return;
        }
        var box = bb.mcc$modern();
        // a NaN or absurdly large box (a projectile with a broken velocity) would make the block iterator run effectively forever and hang the tick
        if (!(box.getXsize() < 512.0D && box.getYsize() < 512.0D && box.getZsize() < 512.0D)
                || Double.isNaN(box.minX) || Double.isNaN(box.minY) || Double.isNaN(box.minZ)) return;
        var modernEntity = entity == null ? null : entity.mcc$modern();
        for (var shape : acc().getBlockCollisions(modernEntity, box)) {
            for (var part : shape.toAabbs()) out.add(AxisAlignedBB.mcc$of(part));
        }
        if (entity == null) return;
        for (Object o : getEntitiesWithinAABBExcludingEntity(entity, bb.grow(0.25D))) {
            Entity other = (Entity) o;
            if (entity.isRidingSameEntity(other)) continue;
            AxisAlignedBB own = other.getCollisionBoundingBox();
            // a solid entity the game got later, or another mod's
            if (own == null && !other.mcc$hosted() && other.mcc$entity != null && other.mcc$entity.canBeCollidedWith()) own = other.getEntityBoundingBox();
            if (own != null && own.intersects(bb)) out.add(own);
            AxisAlignedBB met = entity.getCollisionBox(other);
            if (met != null && met.intersects(bb)) out.add(met);
        }
    }

    /**
     * Whether the block may be placed, in 1.12.2's order: Forge's place event unless a player places it, nobody in the way of the block's own box (the placer
     * counts) unless skipped, an anvil on redstone parts and the like, and else what the block there and the new one say themselves.
     */
    public boolean mayPlace(Block block, BlockPos pos, boolean skipCollisionCheck, EnumFacing sidePlacedOn, Entity placer) {
        if (acc() == null) return false;
        IBlockState here = getBlockState(pos);
        IBlockState placing = block.getDefaultState();
        AxisAlignedBB box = skipCollisionCheck ? null : placing.getCollisionBoundingBox(this, pos);
        if (!(placer instanceof EntityPlayer) && legacyconnector.v1_12_2.net.minecraftforge.event.ForgeEventFactory.onBlockPlace(placer,
                new legacyconnector.v1_12_2.net.minecraftforge.common.util.BlockSnapshot(this, pos, placing), sidePlacedOn).isCanceled()) return false;
        if (box != Block.NULL_AABB && !checkNoEntityCollision(box.offset(pos))) return false;
        if (here.getMaterial() == legacyconnector.v1_12_2.net.minecraft.block.material.Material.CIRCUITS
                && block == legacyconnector.v1_12_2.net.minecraft.init.Blocks.ANVIL) return true;
        return here.getBlock().isReplaceable(this, pos) && block.canPlaceBlockOnSide(this, pos, sidePlacedOn);
    }

    public boolean extinguishFire(EntityPlayer player, BlockPos pos, EnumFacing side) {
        BlockPos fire = pos.offset(side);
        var p = modern(fire);
        if (acc() != null && mcc$state(p).is(net.minecraft.tags.BlockTags.FIRE)) {
            playEvent(player, 1009, fire, 0);
            setBlockToAir(fire);
            return true;
        }
        return false;
    }

    public float getBlockDensity(Vec3d vec, AxisAlignedBB bb) {
        if (acc() == null) return 0.0F;
        double dx = 1.0D / ((bb.maxX - bb.minX) * 2.0D + 1.0D);
        double dy = 1.0D / ((bb.maxY - bb.minY) * 2.0D + 1.0D);
        double dz = 1.0D / ((bb.maxZ - bb.minZ) * 2.0D + 1.0D);
        double ox = (1.0D - Math.floor(1.0D / dx) * dx) / 2.0D;
        double oz = (1.0D - Math.floor(1.0D / dz) * dz) / 2.0D;
        if (dx < 0.0D || dy < 0.0D || dz < 0.0D) return 0.0F;
        int clear = 0;
        int total = 0;
        var to = vec.mcc$modern();
        for (float fx = 0.0F; fx <= 1.0F; fx = (float) (fx + dx)) {
            for (float fy = 0.0F; fy <= 1.0F; fy = (float) (fy + dy)) {
                for (float fz = 0.0F; fz <= 1.0F; fz = (float) (fz + dz)) {
                    var from = new net.minecraft.world.phys.Vec3(bb.minX + (bb.maxX - bb.minX) * fx + ox, bb.minY + (bb.maxY - bb.minY) * fy,
                            bb.minZ + (bb.maxZ - bb.minZ) * fz + oz);
                    var hit = acc().clip(new net.minecraft.world.level.ClipContext(from, to, net.minecraft.world.level.ClipContext.Block.COLLIDER,
                            net.minecraft.world.level.ClipContext.Fluid.NONE, net.minecraft.world.phys.shapes.CollisionContext.empty()));
                    if (hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS) clear++;
                    total++;
                }
            }
        }
        return total == 0 ? 0.0F : (float) clear / total;
    }

    // ------------------------------------------------------------------ IBlockAccess

    /** Whether a mod's block stands here that is drawn in its neighbours' light. */
    final boolean mcc$neighborLit(BlockPos pos) {
        return acc() != null && !isOutsideBuildHeight(pos) && isBlockLoaded(pos) && org.kylebeep.legacyconnector.v1_12_2.bridge.NeighborLight1122.asks(mcc$state(modern(pos)));
    }

    @Override
    public int getCombinedLight(BlockPos pos, int lightValue) {
        if (acc() == null) {
            // 1.12's rule through the method a mod's own world answers light with
            int sky = getLightFromNeighborsFor(legacyconnector.v1_12_2.net.minecraft.world.EnumSkyBlock.SKY, pos);
            int block = Math.max(lightValue, getLightFromNeighborsFor(legacyconnector.v1_12_2.net.minecraft.world.EnumSkyBlock.BLOCK, pos));
            return sky << 20 | block << 4;
        }
        if (mcc$full() == null || acc() instanceof net.minecraft.server.level.WorldGenRegion) return 15 << 20 | lightValue << 4;
        var p = modern(pos);
        if (mcc$neighborLit(pos)) return org.kylebeep.legacyconnector.v1_12_2.bridge.NeighborLight1122.packed(mcc$full(), lightValue, p, false);
        int sky = mcc$full().getBrightness(net.minecraft.world.level.LightLayer.SKY, p);
        int block = Math.max(lightValue, mcc$full().getBrightness(net.minecraft.world.level.LightLayer.BLOCK, p));
        return sky << 20 | block << 4;
    }

    @Override
    public Biome getBiome(BlockPos pos) {
        if (acc() != null) {
            var provider = mcc$get$provider(this);
            if (provider != null && org.kylebeep.legacyconnector.v1_12_2.entity.Hosts1122.overrides(provider.getClass(), "getBiomeForCoords", POSITION)) {
                Biome biome = provider.getBiomeForCoords(pos);
                if (biome != null) return biome;
            }
        }
        return getBiomeForCoordsBody(pos);
    }

    private static final Class<?>[] POSITION = {BlockPos.class};

    /** What the world itself says; {@link #getBiome} asks the world provider first (Forge): a mod's provider may name the biome of a place itself. */
    public Biome getBiomeForCoordsBody(BlockPos pos) {
        if (acc() == null) return legacyconnector.v1_12_2.net.minecraft.init.Biomes.PLAINS;
        var p = modern(pos);
        var kept = org.kylebeep.legacyconnector.core.worldgen.KeptLand.over(acc(), p.getX() >> 4, p.getZ() >> 4);
        if (kept != null) {
            if (!kept.dimensionType().hasCeiling()) p = p.atY(kept.getHeight(Heightmap.Types.WORLD_SURFACE, p.getX(), p.getZ()));
            return org.kylebeep.legacyconnector.v1_12_2.bridge.BiomeBridge1122.legacy(kept.getNoiseBiome(p.getX() >> 2, p.getY() >> 2, p.getZ() >> 2));
        }
        boolean shaping = org.kylebeep.legacyconnector.core.worldgen.OldLand.shaping(); // the generator names the biomes then, on every thread
        if (!shaping && acc() instanceof ServerLevel live && live.getServer().isSameThread()
                && org.kylebeep.legacyconnector.v1_12_2.dimension.LegacyBiomeSource1122.of(live) == null) {
            var chunk = live.getChunkSource().getChunkNow(p.getX() >> 4, p.getZ() >> 4);
            if (chunk != null) {
                var written = org.kylebeep.legacyconnector.v1_12_2.bridge.ChunkBiomes1122.written(chunk, p.getX(), p.getZ());
                if (written != null) return written;
                // a column has one biome, except under a ceiling (ColumnBiome)
                int top = live.dimensionType().hasCeiling() ? p.getY() : chunk.getHeight(Heightmap.Types.WORLD_SURFACE, p.getX() & 15, p.getZ() & 15) + 1;
                return org.kylebeep.legacyconnector.v1_12_2.bridge.BiomeBridge1122.legacy(mcc$biomeIn(live, chunk, p.atY(top)));
            }
        }
        boolean loaded = acc() instanceof net.minecraft.server.level.WorldGenRegion r ? r.getCenter().x == p.getX() >> 4 && r.getCenter().z == p.getZ() >> 4
                : acc() instanceof ServerLevel sl ? sl.getChunkSource().getChunkNow(p.getX() >> 4, p.getZ() >> 4) != null : acc().hasChunk(p.getX() >> 4, p.getZ() >> 4);
        if (!loaded || acc() instanceof ServerLevel sl2 && (shaping || !sl2.getServer().isSameThread())) {
            Biome generated = mcc$generatorBiome(pos.getX(), pos.getY(), pos.getZ());
            if (generated != null) return generated;
        }
        Biome exact = mcc$exactBiome(p);
        if (exact != null) return exact;
        try {
            boolean region = acc() instanceof net.minecraft.server.level.WorldGenRegion;
            if (!acc().dimensionType().hasCeiling() && (region || acc().hasChunk(p.getX() >> 4, p.getZ() >> 4) && !mcc$neverArrives(p.getX(), p.getZ()))) {
                p = p.atY(acc().getHeight(region ? Heightmap.Types.WORLD_SURFACE_WG : Heightmap.Types.WORLD_SURFACE, p.getX(), p.getZ()));
            }
            if (region) {
                return org.kylebeep.legacyconnector.v1_12_2.bridge.BiomeBridge1122.legacy(acc().getNoiseBiome(p.getX() >> 2, p.getY() >> 2, p.getZ() >> 2));
            }
            return org.kylebeep.legacyconnector.v1_12_2.bridge.BiomeBridge1122.legacy(mcc$biomeAt(p));
        } catch (RuntimeException e) {
            Biome generated = mcc$generatorBiome(pos.getX(), pos.getY(), pos.getZ());
            return generated != null ? generated : legacyconnector.v1_12_2.net.minecraft.init.Biomes.PLAINS;
        }
    }

    /** {@code Level.getBiome} with the chunk at hand: the biome cell it picks is nearly always in that chunk, which the level would look up again. */
    static net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome> mcc$biomeIn(ServerLevel level, net.minecraft.world.level.chunk.LevelChunk chunk,
            net.minecraft.core.BlockPos p) {
        int cx = p.getX() >> 4, cz = p.getZ() >> 4;
        return level.getBiomeManager().withDifferentSource((x, y, z) -> x >> 2 == cx && z >> 2 == cz ? chunk.getNoiseBiome(x, y, z)
                : mcc$biomeCell(level, x, y, z)).getBiome(p);
    }

    /** One cell for the server thread: the chunk's, or the generator's where that chunk is still being made and cannot come while this thread waits. */
    private static net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome> mcc$biomeCell(ServerLevel level, int x, int y, int z) {
        var cell = mcc$mustNotWait(level, x >> 2, z >> 2) ? null : org.kylebeep.legacyconnector.core.LegacyChunkRead.biome(level, x, y, z);
        return cell != null ? cell : level.getUncachedNoiseBiome(x, y, z);
    }

    /** {@code Level.getBiome}, which on the server thread never stands still ({@link #mcc$biomeCell}). */
    private net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome> mcc$biomeAt(net.minecraft.core.BlockPos p) {
        return acc() instanceof ServerLevel sl && sl.getServer().isSameThread()
                ? sl.getBiomeManager().withDifferentSource((x, y, z) -> mcc$biomeCell(sl, x, y, z)).getBiome(p) : acc().getBiome(p);
    }

    /** The biome in what {@link #mcc$land} answered: this world's own, or the live land's where a mod kept a finished generation region. */
    private net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome> mcc$biomeAt(net.minecraft.world.level.LevelReader land, net.minecraft.core.BlockPos p) {
        return land == acc() ? mcc$biomeAt(p) : land.getBiome(p);
    }

    /** The biome of a column of a chunk that is here ({@code LegacyBiomeSource1122.exact}), or null when the modern chunk says it. */
    private Biome mcc$exactBiome(net.minecraft.core.BlockPos p) {
        var level = acc() instanceof net.minecraft.server.level.WorldGenRegion r ? r.getLevel() : acc() instanceof ServerLevel sl ? sl : null;
        if (level == null || org.kylebeep.legacyconnector.v1_12_2.dimension.LegacyBiomeSource1122.of(level) == null) return null;
        try {
            int qx = p.getX() >> 2, qy = p.getY() >> 2, qz = p.getZ() >> 2;
            var chunk = acc() instanceof ServerLevel sl ? sl.getChunkSource().getChunkNow(p.getX() >> 4, p.getZ() >> 4) : null;
            if (chunk == null && acc() instanceof ServerLevel) return null; // not here: the caller asked the provider
            if (chunk != null && level.getServer().isSameThread()) {
                var written = org.kylebeep.legacyconnector.v1_12_2.bridge.ChunkBiomes1122.written(chunk, p.getX(), p.getZ());
                if (written != null) return written;
            }
            var cell = chunk != null ? chunk.getNoiseBiome(qx, qy, qz) : acc().getNoiseBiome(qx, qy, qz);
            return org.kylebeep.legacyconnector.v1_12_2.dimension.LegacyBiomeSource1122.exact(level, chunk, cell, p.getX(), p.getZ());
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static final class BiomeCells {
        /**
         * A weak reference to the level the cells belong to: generation threads are pooled and outlive a world, so a strong reference kept the
         * stopped server's level and its cells (typed Object: the field's shape is part of the shim's member list).
         */
        Object level = new java.lang.ref.WeakReference<>(null);
        final java.util.HashMap<Long, Biome> map = new java.util.HashMap<>();
    }

    private static final ThreadLocal<BiomeCells> GENERATOR_BIOMES = new org.kylebeep.legacyconnector.core.WorldLocal<>(BiomeCells::new);

    /** The biome the dimension's generator places in a column (any coordinate, no chunk needed; {@code y} counts under a ceiling only), or null. */
    public Biome mcc$generatorBiome(int x, int y, int z) {
        try {
            if (mcc$full() instanceof ServerLevel sl) {
                var source = org.kylebeep.legacyconnector.v1_12_2.dimension.LegacyBiomeSource1122.of(sl);
                Biome exact = source == null ? null : source.exactLegacy(x, z);
                if (exact != null) return exact;
                // the generator's multi-noise sampler is costly and legacy generators ask per block or per vein point (CustomOreGen was a third
                // of its generation time here): the answer is per 4x4x4 cell, kept per thread and level
                y = org.kylebeep.legacyconnector.core.worldgen.ColumnBiome.height(sl, y);
                var cells = GENERATOR_BIOMES.get();
                if (((java.lang.ref.WeakReference<?>) cells.level).get() != sl) {
                    cells.level = new java.lang.ref.WeakReference<>(sl);
                    cells.map.clear();
                }
                long key = ((long) (x >> 2) & 0x3FFFFFFL) << 38 | ((long) (z >> 2) & 0x3FFFFFFL) << 12 | ((y >> 2) & 0xFFFL);
                Biome known = cells.map.get(key);
                if (known != null) return known;
                var cache = sl.getChunkSource();
                Biome biome = org.kylebeep.legacyconnector.v1_12_2.bridge.BiomeBridge1122.legacy(
                        cache.getGenerator().getBiomeSource().getNoiseBiome(x >> 2, y >> 2, z >> 2, cache.randomState().sampler()));
                if (biome != null) {
                    if (cells.map.size() > 32768) cells.map.clear();
                    cells.map.put(key, biome);
                }
                return biome;
            }
            if (mcc$full() != null && mcc$full().hasChunk(x >> 4, z >> 4)) {
                return org.kylebeep.legacyconnector.v1_12_2.bridge.BiomeBridge1122.legacy(mcc$full().getBiome(new net.minecraft.core.BlockPos(x, y, z)));
            }
        } catch (RuntimeException e) {
            // no biome
        }
        return null;
    }

    @Override
    public int getStrongPower(BlockPos pos, EnumFacing direction) {
        if (acc() == null) return 0;
        var p = modern(pos);
        var land = mcc$land(p);
        return mcc$state(p).getDirectSignal(land == null ? acc() : land, p, direction.mcc$modern());
    }

    public int getStrongPower(BlockPos pos) {
        var land = mcc$land(modern(pos));
        return land == null ? 0 : org.kylebeep.legacyconnector.core.LegacyChunkRead.asked(land, modern(pos), () -> land.getDirectSignalTo(modern(pos)), 0);
    }

    @Override
    public WorldType getWorldType() {
        return WorldType.mcc$of(acc());
    }

    // ------------------------------------------------------------------ light

    /** 1.12's {@code getLight(pos)} is {@code getLightSubtracted(pos, 0)}: no night darkening (plants test it, #326); the neighbour form is darkened. */
    public int getLight(BlockPos pos) {
        if (mcc$ownChunks != null) return org.kylebeep.legacyconnector.v1_12_2.bridge.OwnLight1122.plain(this, pos);
        if (acc() instanceof net.minecraft.server.level.WorldGenRegion) return mcc$unlit(modern(pos), null);
        mcc$loadForAction(modern(pos));
        return mcc$full() == null ? 15 : mcc$full().getRawBrightness(modern(pos), 0);
    }

    /** The light in a chunk being generated, all of it or one kind; what no chunk was answered (EmptyChunk) where none can be read. */
    private int mcc$unlit(net.minecraft.core.BlockPos p, EnumSkyBlock kind) {
        if (kind != null && kind != EnumSkyBlock.SKY) return acc().getBrightness(kind.mcc$modern(), p);
        if (outsideRegion(p) && !shifted()) return p.getY() >= getHeight(p.getX(), p.getZ()) ? 15 : 0; // (as canSeeSky)
        var land = mcc$land(p);
        if (land == null) return kind == null ? 0 : kind.defaultLightValue;
        if (land != acc()) return kind == null ? land.getRawBrightness(p, 0) : land.getBrightness(kind.mcc$modern(), p);
        return kind == null ? org.kylebeep.legacyconnector.core.worldgen.GenerationLight.at(acc(), p) : org.kylebeep.legacyconnector.core.worldgen.GenerationLight.sky(acc(), p);
    }

    public int getLight(BlockPos pos, boolean checkNeighbors) {
        if (mcc$ownChunks != null) return org.kylebeep.legacyconnector.v1_12_2.bridge.OwnLight1122.seen(this, pos, checkNeighbors);
        if (!checkNeighbors) return getLight(pos);
        return getLightFromNeighbors(pos);
    }

    /** The highest light of the block and (for slabs, stairs, farmland: blocks that use neighbour brightness) its neighbours. */
    public int getLightFromNeighbors(BlockPos pos) {
        if (mcc$ownChunks != null) return getLight(pos, true);
        var p = modern(pos);
        boolean unlit = acc() instanceof net.minecraft.server.level.WorldGenRegion;
        if ((unlit || mcc$full() != null) && org.kylebeep.legacyconnector.v1_12_2.bridge.NeighborLight1122.asks(mcc$state(p))) {
            return org.kylebeep.legacyconnector.v1_12_2.bridge.NeighborLight1122.brightest(p, unlit ? q -> mcc$unlit(q, null) : q -> mcc$full().getMaxLocalRawBrightness(q));
        }
        if (acc() instanceof net.minecraft.server.level.WorldGenRegion) {
            int best = mcc$unlit(p, null);
            if (mcc$state(p).useShapeForLightOcclusion()) for (Direction d : Direction.values()) best = Math.max(best, mcc$unlit(p.relative(d), null));
            return best;
        }
        if (mcc$full() == null) return 15;
        int best = mcc$full().getMaxLocalRawBrightness(p);
        if (mcc$state(p).useShapeForLightOcclusion()) {
            for (Direction d : Direction.values()) best = Math.max(best, mcc$full().getMaxLocalRawBrightness(p.relative(d)));
        }
        return best;
    }

    public int getLightFor(EnumSkyBlock type, BlockPos pos) {
        if (mcc$ownChunks != null) return org.kylebeep.legacyconnector.v1_12_2.bridge.OwnLight1122.light(this, type, pos);
        // a kind added through EnumHelper.addSkyBlock is not stored: 1.12.2's chunks answered its default level
        if (!type.mcc$stored()) return type.defaultLightValue;
        if (acc() instanceof net.minecraft.server.level.WorldGenRegion) return mcc$unlit(modern(pos), type);
        return mcc$full() == null ? type.defaultLightValue : mcc$full().getBrightness(type.mcc$modern(), modern(pos));
    }

    public int getLightFromNeighborsFor(EnumSkyBlock type, BlockPos pos) {
        if (mcc$ownChunks != null) return org.kylebeep.legacyconnector.v1_12_2.bridge.OwnLight1122.lightBeside(this, type, pos);
        if (!type.mcc$stored()) return type.defaultLightValue;
        var p = modern(pos);
        boolean unlit = acc() instanceof net.minecraft.server.level.WorldGenRegion;
        if ((unlit || mcc$full() != null) && org.kylebeep.legacyconnector.v1_12_2.bridge.NeighborLight1122.asks(mcc$state(p))) {
            return org.kylebeep.legacyconnector.v1_12_2.bridge.NeighborLight1122.brightest(p, unlit ? q -> mcc$unlit(q, type) : q -> mcc$full().getBrightness(type.mcc$modern(), q));
        }
        if (acc() instanceof net.minecraft.server.level.WorldGenRegion) {
            int best = mcc$unlit(p, type);
            if (mcc$state(p).useShapeForLightOcclusion()) for (Direction d : Direction.values()) best = Math.max(best, mcc$unlit(p.relative(d), type));
            return best;
        }
        if (mcc$full() == null) return type.defaultLightValue;
        int best = mcc$full().getBrightness(type.mcc$modern(), p);
        if (mcc$state(p).useShapeForLightOcclusion()) {
            for (Direction d : Direction.values()) best = Math.max(best, mcc$full().getBrightness(type.mcc$modern(), p.relative(d)));
        }
        return best;
    }

    /** The modern light engine computes light itself; a written block light has it look at the block again ({@code LightRecheck.written}). */
    public void setLightFor(EnumSkyBlock type, BlockPos pos, int lightValue) {
        if (mcc$ownChunks != null) org.kylebeep.legacyconnector.v1_12_2.bridge.OwnLight1122.put(this, type, pos, lightValue);
        else         if (type == EnumSkyBlock.BLOCK && pos != null && acc() instanceof Level live) org.kylebeep.legacyconnector.core.network.LightRecheck.written(live, modern(pos), lightValue);
    }

    public void notifyLightSet(BlockPos pos) {
        for (IWorldEventListener l : mcc$listeners()) l.notifyLightSet(pos);
    }

    /** Re-checks the light at a block (mods call it after a block or tile entity changes the light it gives): the modern light engine's check. */
    public boolean checkLight(BlockPos pos) {
        if (mcc$ownChunks != null) return org.kylebeep.legacyconnector.v1_12_2.bridge.OwnLight1122.check(this, pos);
        return checkLightFor(EnumSkyBlock.BLOCK, pos);
    }

    public boolean checkLightFor(EnumSkyBlock type, BlockPos pos) {
        if (mcc$ownChunks != null) return org.kylebeep.legacyconnector.v1_12_2.bridge.OwnLight1122.spread(this, type, pos);
        if (pos == null || acc() == null || !isAreaLoaded(pos, 16, false)) return false;
        var p = modern(pos);
        if (outsideRegion(p)) return false;
        LevelAccessor a = acc();
        // the modern engine checks both light kinds of a block at once
        if (a instanceof Level live) org.kylebeep.legacyconnector.core.network.LightRecheck.check(live, p);
        else if (a.getLightEngine() != null) a.getLightEngine().checkBlock(p);
        return true;
    }

    public float getLightBrightness(BlockPos pos) {
        if (mcc$full() == null) return mcc$get$provider(this).getLightBrightnessTable()[getLightFromNeighbors(pos)]; // a mod's own world may answer the light itself
        return mcc$full().getLightLevelDependentMagicValue(modern(pos));
    }

    public int getBlockLightOpacity(BlockPos pos) {
        if (acc() == null) return 0;
        var p = modern(pos);
        return mcc$state(p).getLightBlock(acc(), p);
    }

    /** Phantom: how much the sky is darkened (0 by day, up to 11 at night); the modern level owns it. */
    @Deprecated
    public int skylightSubtracted;

    public static int mcc$get$skylightSubtracted(World w) {
        return w.getSkylightSubtracted();
    }

    public static void mcc$set$skylightSubtracted(World w, int value) {
        w.setSkylightSubtracted(value);
    }

    /** {@code skylightSubtracted} of a world no level of the game is behind. */
    private int mcc$ownDarkness;

    public int getSkylightSubtracted() {
        return mcc$full() == null ? mcc$ownDarkness : mcc$full().getSkyDarken();
    }

    /** Until the level works it out again next tick, as 1.12's did. */
    public void setSkylightSubtracted(int value) {
        if (mcc$ownChunks != null) mcc$ownDarkness = value;
        org.kylebeep.legacyconnector.core.SkyDarken.set(mcc$full(), value);
    }

    public int calculateSkylightSubtracted(float partialTicks) {
        return mcc$full() == null ? 0 : (int) ((1.0F - mcc$get$provider(this).getSunBrightnessFactor(partialTicks)) * 11.0F); // Forge asks the provider
    }

    public void calculateInitialSkylight() {
    }

    // ------------------------------------------------------------------ updates and redstone

    public void notifyBlockUpdate(BlockPos pos, IBlockState oldState, IBlockState newState, int flags) {
        for (IWorldEventListener l : mcc$listeners()) l.notifyBlockUpdate(this, pos, oldState, newState, flags);
        Level live = mcc$liveLevel();
        if (live == null) return;
        if (live.isOutsideBuildHeight(modern(pos))) return; // 1.12.2 ignored it, modern chunk holders throw
        if (live instanceof ServerLevel sl && !sl.getServer().isSameThread()) return;
        if (live.isOutsideBuildHeight(modern(pos))) return; // 1.12.2 had nothing to send there; modern chunk holders throw
        org.kylebeep.legacyconnector.core.BlockChangeTells.told(MCC_BLOCK_CHANGES, () -> live.sendBlockUpdated(modern(pos), StatesBridge1122.toModern(oldState), StatesBridge1122.toModern(newState), flags));
        mcc$saveTileChunk(live, pos);
    }

    /**
     * 1.12 saved every chunk that held entities on save-all ({@code Chunk.needsSaving}), so a tile entity changed without markDirty still
     * reached the disk when the mod told clients about it. 1.21 saves only chunks marked unsaved: a notification at a tile entity marks its chunk.
     */
    private static void mcc$saveTileChunk(Level live, BlockPos pos) {
        if (!(live instanceof ServerLevel sl)) return;
        net.minecraft.core.BlockPos mp = modern(pos);
        var chunk = org.kylebeep.legacyconnector.core.ReadyChunks.whole(sl, mp.getX() >> 4, mp.getZ() >> 4);
        if (chunk != null && chunk.getBlockEntity(mp) != null) chunk.setUnsaved(true);
    }

    /**
     * 1.12's notification after a block change: listeners and clients (flag 2), neighbours and comparators (flag 1), observers. It notified
     * under its flags alone. The modern method does nothing unless the level holds exactly {@code newState}, and a mod that syncs its tile
     * entity by passing the block's state twice ({@code markAndNotifyBlock(pos, null, state, state, 3)}) does not always get that state
     * back as the modern one: a block whose stored meta is not the one its state maps back to (placed by /setblock or a structure file,
     * meta 0 of a block whose default facing is meta 2) never matched, so the server sent no update and the client never redrew the block
     * (the books a player put in a shelf stayed invisible).
     */
    public void markAndNotifyBlock(BlockPos pos, Chunk chunk, IBlockState oldState, IBlockState newState, int flags) {
        if ((mcc$liveLevel() == null && mcc$accessRef != null) || newState == null) return;
        if (oldState == null) oldState = newState;
        if ((flags & 2) != 0 && (!isRemote || (flags & 4) == 0) && (chunk == null || chunk.isPopulated())) {
            notifyBlockUpdate(pos, oldState, newState, flags);
        }
        if (!isRemote && (flags & 1) != 0) {
            notifyNeighborsRespectDebug(pos, oldState.getBlock(), true);
            if (newState.hasComparatorInputOverride()) updateComparatorOutputLevel(pos, newState.getBlock());
        } else if (!isRemote && (flags & 16) == 0) {
            updateObservingBlocksAt(pos, newState.getBlock());
        }
    }

    public void markBlockRangeForRenderUpdate(BlockPos from, BlockPos to) {
        markBlockRangeForRenderUpdate(from.getX(), from.getY(), from.getZ(), to.getX(), to.getY(), to.getZ());
    }

    /** Client: the sections in the range are rebuilt. The server has nothing to redraw. */
    public void markBlockRangeForRenderUpdate(int x1, int y1, int z1, int x2, int y2, int z2) {
        for (IWorldEventListener l : mcc$listeners()) l.markBlockRangeForRenderUpdate(x1, y1, z1, x2, y2, z2);
        if (!isRemote || mcc$full() == null) return;
        org.kylebeep.legacyconnector.v1_12_2.bridge.WorldClient1122.markRenderRange( x1, y1, z1, x2, y2, z2);
    }

    public void markBlocksDirtyVertical(int x, int z, int y1, int y2) {
        if (mcc$ownChunks != null && mcc$get$provider(this) != null && mcc$get$provider(this).hasSkyLight()) {
            for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++) checkLightFor(EnumSkyBlock.SKY, new BlockPos(x, y, z));
        }
        markBlockRangeForRenderUpdate(x, Math.min(y1, y2), z, x, Math.max(y1, y2), z);
    }

    public void markChunkDirty(BlockPos pos, TileEntity te) {
        Level live = mcc$liveLevel();
        if (live != null) org.kylebeep.legacyconnector.core.ChunkSaveMarks.markIfLoaded(live, modern(pos)); // 1.12.2: loaded chunks only, never waits
    }

    public void notifyNeighborsOfStateChange(BlockPos pos, Block blockType, boolean updateObservers) {
        if (mcc$ownChunks != null) {
            if (org.kylebeep.legacyconnector.v1_12_2.bridge.OwnWorlds1122.tellNeighbours(this, pos, blockType, null, updateObservers) && updateObservers) updateObservingBlocksAt(pos, blockType);
            return;
        }
        Level live = mcc$liveLevel();
        if (live != null) {
            try (var call = org.kylebeep.legacyconnector.v1_12_2.bridge.NeighbourNotices1122.calling(modern(pos), updateObservers)) {
                org.kylebeep.legacyconnector.core.NeighbourUpdates.notifying(live, modern(pos), () -> {
                    live.updateNeighborsAt(modern(pos), modernBlock(blockType));
                    if (!call.refused()) org.kylebeep.legacyconnector.core.NeighbourUpdates.dropUnsupported(live, modern(pos), null);
                });
                if (call.refused()) return;
            }
        }
        if (updateObservers) updateObservingBlocksAt(pos, blockType);
    }

    public void notifyNeighborsRespectDebug(BlockPos pos, Block blockType, boolean updateObservers) {
        notifyNeighborsOfStateChange(pos, blockType, updateObservers);
    }

    public void notifyNeighborsOfStateExcept(BlockPos pos, Block blockType, EnumFacing skipSide) {
        if (mcc$ownChunks != null) {
            org.kylebeep.legacyconnector.v1_12_2.bridge.OwnWorlds1122.tellNeighbours(this, pos, blockType, skipSide, false);
            return;
        }
        Level live = mcc$liveLevel();
        if (live != null) org.kylebeep.legacyconnector.core.NeighbourUpdates.notifying(live, modern(pos), () -> {
            var skip = skipSide == null ? null : skipSide.mcc$modern();
            try (var call = org.kylebeep.legacyconnector.v1_12_2.bridge.NeighbourNotices1122.calling(modern(pos), false)) {
                live.updateNeighborsAtExceptFromFacing(modern(pos), modernBlock(blockType), skip);
                if (!call.refused()) org.kylebeep.legacyconnector.core.NeighbourUpdates.dropUnsupported(live, modern(pos), skip);
            }
        });
    }

    public void neighborChanged(BlockPos pos, Block blockIn, BlockPos fromPos) {
        if (mcc$ownChunks != null) {
            org.kylebeep.legacyconnector.v1_12_2.bridge.OwnWorlds1122.neighbourChanged(this, pos, blockIn, fromPos);
            return;
        }
        Level live = mcc$liveLevel();
        if (live != null) org.kylebeep.legacyconnector.core.NeighbourUpdates.notifying(live, modern(fromPos), () -> {
            live.neighborChanged(modern(pos), modernBlock(blockIn), modern(fromPos));
            org.kylebeep.legacyconnector.core.NeighbourUpdates.dropIfUnsupported(live, modern(pos));
        });
    }

    /** The block of the game at {@code pos}, seen as {@code seen}, hears from a mod that {@code neighbor} beside it changed. False when it cannot from here. */
    public boolean mcc$tellGame(BlockPos pos, Block seen, Block neighbor, BlockPos from) {
        if (!(mcc$liveLevel() instanceof ServerLevel level) || !level.getServer().isSameThread() || getBlockState(pos).getBlock() != seen) return false;
        var at = modern(pos);
        var state = level.getBlockState(at);
        if (state.isAir()) return false;
        org.kylebeep.legacyconnector.core.NeighbourUpdates.tell(level, at, state, neighbor == null ? state.getBlock() : modernBlock(neighbor), from == null ? at : modern(from));
        return true;
    }

    /**
     * Tells the block at {@code pos}, if it watches others, that the one at {@code changedBlockPos} changed. The game's own observer listens to
     * changed states only, so it is started here as 1.12's was (one pulse, however often it is told).
     */
    public void observedNeighborChanged(BlockPos pos, Block changedBlock, BlockPos changedBlockPos) {
        Level live = mcc$liveLevel();
        if (live == null || live.isClientSide()) return;
        var at = modern(pos);
        var state = org.kylebeep.legacyconnector.core.worldgen.KeptLand.at(live, at).getBlockState(at);
        if (state.isAir()) return;
        if (state.getBlock() instanceof net.minecraft.world.level.block.ObserverBlock observer) {
            if (!state.getValue(net.minecraft.world.level.block.ObserverBlock.POWERED)
                    && at.relative(state.getValue(net.minecraft.world.level.block.ObserverBlock.FACING)).equals(modern(changedBlockPos))
                    && !live.getBlockTicks().hasScheduledTick(at, observer)) live.scheduleTick(at, observer, 2);
            return;
        }
        Block block = StatesBridge1122.legacyBlock(state);
        if (block == null) return;
        org.kylebeep.legacyconnector.v1_12_2.bridge.ObservedChanges1122.tell(() -> live.getServer().getMaxChainedNeighborUpdates(), () -> {
            var now = org.kylebeep.legacyconnector.core.worldgen.KeptLand.at(live, at).getBlockState(at); // an earlier change of the chain may have put another block here
            if (StatesBridge1122.legacyBlock(now) == block) block.observedNeighborChange(StatesBridge1122.toLegacy(now), this, pos, changedBlock, changedBlockPos);
        });
    }

    public void updateObservingBlocksAt(BlockPos pos, Block blockType) {
        Level live = mcc$liveLevel();
        if (live == null) return;
        var p = modern(pos);
        for (Direction d : Direction.values()) {
            var other = p.relative(d);
            if (live instanceof net.minecraft.server.level.ServerLevel server && !org.kylebeep.legacyconnector.core.ReadyChunks.ready(server, other.getX() >> 4, other.getZ() >> 4)) continue; // never waits for one
            if (live.isOutsideBuildHeight(other)) continue;
            observedNeighborChanged(new BlockPos(other.getX(), other.getY(), other.getZ()), blockType, pos);
        }
    }

    public void updateComparatorOutputLevel(BlockPos pos, Block blockIn) {
        Level live = mcc$liveLevel();
        if (live != null) org.kylebeep.legacyconnector.core.NeighbourUpdates.notifying(live, modern(pos), () -> live.updateNeighbourForOutputSignal(modern(pos), modernBlock(blockIn)));
    }

    public void scheduleUpdate(BlockPos pos, Block blockIn, int delay) {
        updateBlockTick(pos, blockIn, delay, 0);
    }

    public void scheduleBlockUpdate(BlockPos pos, Block blockIn, int delay, int priority) {
        if (acc() == null) return;
        if (acc() instanceof ServerLevel sl && org.kylebeep.legacyconnector.v1_12_2.bridge.ScheduledTicks1122.schedule(sl, modern(pos), modernBlock(blockIn), delay)) return;
        org.kylebeep.legacyconnector.v1_7_10.bridge.DeferredGenWrites.schedule(acc(), modern(pos), modernBlock(blockIn), delay,
                net.minecraft.world.ticks.TickPriority.byValue(Math.max(-3, Math.min(3, priority))));
    }

    /** While {@link #scheduledUpdatesAreImmediate} is set, the update runs at once, or a tick later for a block that does not want that ({@code requiresUpdates}). */
    public void updateBlockTick(BlockPos pos, Block blockIn, int delay, int priority) {
        if (blockIn != null && acc() instanceof net.minecraft.world.level.WorldGenLevel && mcc$get$scheduledUpdatesAreImmediate(this)
                && blockIn.getDefaultState().getMaterial() != legacyconnector.v1_12_2.net.minecraft.block.material.Material.AIR) {
            if (blockIn.requiresUpdates()) {
                mcc$updateNow(pos, blockIn);
                return;
            }
            delay = 1;
        }
        scheduleBlockUpdate(pos, blockIn, delay, priority);
    }

    /** With {@link #scheduledUpdatesAreImmediate} on: the update runs now when the land around it is there and the block still stands, or never. */
    private void mcc$updateNow(BlockPos pos, Block block) {
        var region = acc() instanceof net.minecraft.server.level.WorldGenRegion r ? r : null;
        // a chunk Forge keeps loaded counted by itself; a generation step does not ask for that, its land comes from the seed alone
        boolean there = region != null ? org.kylebeep.legacyconnector.core.ImmediateUpdates.reaches(region, pos.getX(), pos.getZ(), 8)
                : isAreaLoaded(pos, getPersistentChunks().containsKey(new legacyconnector.v1_12_2.net.minecraft.util.math.ChunkPos(pos)) ? 0 : 8);
        IBlockState state = there ? getBlockState(pos) : null;
        if (state == null || state.getBlock() != block && !org.kylebeep.legacyconnector.core.ImmediateUpdates.liquid(acc(), modern(pos), modernBlock(block))) return;
        if (block.mcc$ownCode()) {
            block.updateTick(this, pos, state, rand);
        } else if (region != null) {
            org.kylebeep.legacyconnector.core.ImmediateUpdates.whenThere(region, modern(pos), modernBlock(block));
        } else if (!(acc() instanceof ServerLevel level && org.kylebeep.legacyconnector.core.ImmediateUpdates.flow(level, modern(pos)))) {
            immediateBlockTick(pos, state, rand);
        }
    }

    public boolean isUpdateScheduled(BlockPos pos, Block blockType) {
        return acc() != null && (acc().getBlockTicks().hasScheduledTick(modern(pos), modernBlock(blockType))
                || acc() instanceof ServerLevel sl && org.kylebeep.legacyconnector.v1_12_2.bridge.ScheduledTicks1122.pending(sl, modern(pos), modernBlock(blockType)));
    }

    public boolean isBlockTickPending(BlockPos pos, Block blockType) {
        return acc() != null && acc().getBlockTicks().willTickThisTick(modern(pos), modernBlock(blockType));
    }

    /**
     * Runs the block's tick now (a mod's own call), and at once too what a mod's block schedules meanwhile: a generator lets its liquid flow this way. A block
     * of the game gets its modern scheduled tick, in a generation step as soon as the chunk is there.
     */
    public void immediateBlockTick(BlockPos pos, IBlockState state, Random random) {
        if (state == null || !(acc() instanceof net.minecraft.world.level.WorldGenLevel)) return;
        var p = modern(pos);
        if (state.getBlock().mcc$ownCode()) {
            mcc$set$scheduledUpdatesAreImmediate(this, true);
            try {
                state.getBlock().updateTick(this, pos, state, random);
            } finally {
                mcc$set$scheduledUpdatesAreImmediate(this, false); // the original left it on when the update failed
            }
            return;
        }
        if (!(acc() instanceof ServerLevel sl)) {
            org.kylebeep.legacyconnector.core.ImmediateUpdates.whenThere(acc(), p, modernBlock(state.getBlock()));
            return;
        }
        if (org.kylebeep.legacyconnector.core.ImmediateUpdates.flow(sl, p)) return;
        BlockState s = StatesBridge1122.toModern(state);
        // 1.12's updateTick of a crop or sapling is the modern random tick (ScheduledTicks1122)
        if (org.kylebeep.legacyconnector.v1_12_2.bridge.ScheduledTicks1122.runsAsRandomTick(s)) s.randomTick(sl, p, sl.getRandom());
        else s.tick(sl, p, sl.getRandom());
    }

    /** 1.8: runs the block's own update at once; updates it schedules meanwhile run at once too. */
    public void forceBlockUpdateTick(Block blockType, BlockPos pos, Random random) {
        mcc$set$scheduledUpdatesAreImmediate(this, true);
        try {
            blockType.updateTick(this, pos, getBlockState(pos), random);
        } finally {
            mcc$set$scheduledUpdatesAreImmediate(this, false); // the original left it on when the update failed
        }
    }

    public void addBlockEvent(BlockPos pos, Block blockIn, int eventID, int eventParam) {
        Level live = mcc$liveLevel();
        if (live != null) live.blockEvent(modern(pos), modernBlock(blockIn), eventID, eventParam);
    }

    public void sendBlockBreakProgress(int breakerId, BlockPos pos, int progress) {
        for (IWorldEventListener l : mcc$listeners()) l.sendBlockBreakProgress(breakerId, pos, progress);
        Level live = mcc$liveLevel();
        if (live != null) org.kylebeep.legacyconnector.core.LevelTells.told(org.kylebeep.legacyconnector.v1_12_2.entity.LevelTells1122.LISTENERS,
                () -> live.destroyBlockProgress(breakerId, modern(pos), progress));
    }

    public boolean isBlockPowered(BlockPos pos) {
        return acc() instanceof SignalGetter s && org.kylebeep.legacyconnector.core.LegacyChunkRead.asked(s, modern(pos), () -> s.hasNeighborSignal(modern(pos)), false);
    }

    public int isBlockIndirectlyGettingPowered(BlockPos pos) {
        return acc() instanceof SignalGetter s ? org.kylebeep.legacyconnector.core.LegacyChunkRead.asked(s, modern(pos), () -> s.getBestNeighborSignal(modern(pos)), 0) : 0;
    }

    public int getRedstonePowerFromNeighbors(BlockPos pos) {
        return isBlockIndirectlyGettingPowered(pos);
    }

    public int getRedstonePower(BlockPos pos, EnumFacing facing) {
        var land = mcc$land(modern(pos));
        return land == null ? 0 : org.kylebeep.legacyconnector.core.LegacyChunkRead.asked(land, modern(pos), () -> land.getSignal(modern(pos), facing.mcc$modern()), 0);
    }

    public boolean isSidePowered(BlockPos pos, EnumFacing side) {
        return getRedstonePower(pos, side) > 0;
    }

    // ------------------------------------------------------------------ tile entities

    @Override
    public TileEntity getTileEntity(BlockPos pos) {
        if (mcc$ownChunks != null) return org.kylebeep.legacyconnector.v1_12_2.bridge.OwnWorlds1122.tile(this, pos);
        var p = modern(pos);
        TileEntity scratch = shiftedTile(p, pos);
        if (scratch != null) return scratch;
        if (acc() != null && (outsideRegion(p) || waitsInRegion(p))) {
            return deferredTile(p, pos);
        }
        if (acc() == null || unloaded(p) || mcc$neverArrives(p.getX(), p.getZ())) return mcc$keptTile(p);
        var land = mcc$land(p);
        if (land != acc()) { // a region a mod kept: 1.12 had the live world there
            var kept = land == null ? null : land.getBlockEntity(p);
            if (kept == null) return land == null ? null : org.kylebeep.legacyconnector.v1_12_2.bridge.TileViews1122.blockView(this, acc(), p); // a note block, a flower pot
            return kept instanceof org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockEntity l ? l.legacy()
                    : org.kylebeep.legacyconnector.v1_12_2.bridge.TileViews1122.view(this, kept);
        }
        if (acc() instanceof ServerLevel sl && !sl.getServer().isSameThread()) {
            var chunk = org.kylebeep.legacyconnector.core.ReadyChunks.now(sl, p.getX() >> 4, p.getZ() >> 4);
            if (chunk == null) return null;
            var be = chunk.getBlockEntities().get(p); // what is there: getBlockEntity also finishes waiting ones
            if (be == null) return org.kylebeep.legacyconnector.v1_12_2.bridge.TileViews1122.blockView(this, sl, p);
            return be instanceof org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockEntity
                    ? org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockEntity.mcc$seenFromElsewhere(chunk, p) : org.kylebeep.legacyconnector.v1_12_2.bridge.TileViews1122.view(this, be);
        }
        var be = acc().getBlockEntity(p);
        if (be instanceof org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockEntity l) {
            // in a generation region the block entity has no level yet: the generator's world makes the tile entity it fills
            return acc() instanceof net.minecraft.server.level.WorldGenRegion ? l.mcc$legacyForGeneration(this) : l.legacy();
        }
        if (be == null) return org.kylebeep.legacyconnector.v1_12_2.bridge.TileViews1122.blockView(this, acc(), p); // a note block, a flower pot
        return org.kylebeep.legacyconnector.v1_12_2.bridge.TileViews1122.view(this, be); // the game's own block entities
    }

    /** The chunk of a column that is on its way out and still whole ({@link org.kylebeep.legacyconnector.core.ReadyChunks#kept}), else null. */
    private net.minecraft.world.level.chunk.LevelChunk mcc$kept(int x, int z) {
        return acc() instanceof ServerLevel sl ? org.kylebeep.legacyconnector.core.ReadyChunks.kept(sl, x >> 4, z >> 4) : null;
    }

    /** What a read of blocks and heights finds in a chunk that is not ready ({@link org.kylebeep.legacyconnector.core.ReadyChunks#atHand}), else null. */
    private net.minecraft.world.level.chunk.LevelChunk mcc$atHand(int x, int z) {
        return acc() instanceof ServerLevel sl ? org.kylebeep.legacyconnector.core.ReadyChunks.atHand(sl, x >> 4, z >> 4) : null;
    }

    /** What is there: nothing is made in such a chunk. */
    private TileEntity mcc$keptTile(net.minecraft.core.BlockPos p) {
        var be = org.kylebeep.legacyconnector.core.LateWrites.tile(acc(), p); // of a block a late generator has just set
        if (be == null) {
            var chunk = mcc$kept(p.getX(), p.getZ());
            if (chunk == null) return org.kylebeep.legacyconnector.core.LateWrites.known(acc(), p) ? org.kylebeep.legacyconnector.v1_12_2.bridge.TileViews1122.blockView(this, acc(), p) : null;
            // its data still wait, or it was taken away: made as 1.12.2's Chunk does for this question, and nobody waits
            be = chunk.getBlockEntity(p, net.minecraft.world.level.chunk.LevelChunk.EntityCreationType.IMMEDIATE);
            if (be == null) return org.kylebeep.legacyconnector.v1_12_2.bridge.TileViews1122.blockView(this, acc(), p); // a note block, a flower pot
            // the game marks a chunk for a change of its block entity only while it hands it out: what a mod puts in now has to reach the disk too
            chunk.setUnsaved(true);
        }
        return be instanceof org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockEntity l ? l.legacy() : org.kylebeep.legacyconnector.v1_12_2.bridge.TileViews1122.view(this, be);
    }

    /** The scratch tile entity of a block the shifted pass wrote (and refused) at {@code p}, or null. */
    private TileEntity shiftedTile(net.minecraft.core.BlockPos p, BlockPos pos) {
        var writes = SHIFTED_WRITES.get();
        if (writes == null || !shifted()) return null;
        BlockState written = writes.get(p.asLong());
        if (written == null) return null;
        var tiles = SHIFTED_TILES.get();
        if (tiles == null) SHIFTED_TILES.set(tiles = new java.util.HashMap<>());
        TileEntity known = tiles.get(p.asLong());
        if (known != null) return known;
        try {
            IBlockState state = StatesBridge1122.toLegacy(written);
            var block = StatesBridge1122.legacyBlock(written);
            if (state == null || block == null || !block.hasTileEntity(state)) return null;
            TileEntity te = block.createTileEntity(this, state);
            if (te == null) return null;
            te.setWorld(this);
            te.setPos(pos);
            tiles.put(p.asLong(), te);
            return te;
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    /**
     * A populator that placed a block past its generation region (deferred, see {@link #deferOutsideRegion}) and
     * then fills its tile entity (Aether's bronze dungeon chests) gets a stand-in made by the block; when the block is placed, the
     * stand-in's data is loaded into the real tile entity.
     */
    private TileEntity deferredTile(net.minecraft.core.BlockPos p, BlockPos pos) {
        if (!(acc() instanceof net.minecraft.server.level.WorldGenRegion r) || shifted()) return null;
        Object tile = org.kylebeep.legacyconnector.v1_7_10.bridge.DeferredGenWrites.tile(r.getLevel(), p, modernState -> {
            try {
                IBlockState state = StatesBridge1122.toLegacy(modernState);
                var block = StatesBridge1122.legacyBlock(modernState);
                if (state == null || block == null || !block.hasTileEntity(state)) return null;
                TileEntity te = block.createTileEntity(this, state);
                if (te instanceof org.kylebeep.legacyconnector.core.flatten.ToldByTile.OfBlock says) says.mcc$from(modernState);
                if (te != null) {
                    te.setWorld(this);
                    te.setPos(pos);
                }
                return te;
            } catch (RuntimeException | LinkageError e) {
                return null;
            }
        }, be -> {
            // the stand-in is looked up again: the populator may have replaced it by setTileEntity
            Object stand = org.kylebeep.legacyconnector.v1_7_10.bridge.DeferredGenWrites.standIn(r.getLevel(), p);
            if (stand instanceof TileEntity te && attachStandIn(be, te, r.getLevel().registryAccess())) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/WorldGen").info("Deferred tile entity {} attached to the block entity at {}", te.getClass().getName(), be.getBlockPos());
            }
        }, modernState -> {
            // the server saves while the block waits: the same contents, through a block entity of its own that is in no world
            if (!(org.kylebeep.legacyconnector.v1_7_10.bridge.DeferredGenWrites.standIn(r.getLevel(), p) instanceof TileEntity te)
                    || !modernState.hasBlockEntity()) return null;
            var detached = org.kylebeep.legacyconnector.core.SwappedTiles.make(p.immutable(), modernState);
            return detached != null && attachStandIn(detached, te, r.getLevel().registryAccess()) ? detached.saveCustomOnly(r.getLevel().registryAccess()) : null;
        });
        return tile instanceof TileEntity te ? te : null;
    }

    /** Whether the block entity took what the stand-in holds. */
    private static boolean attachStandIn(net.minecraft.world.level.block.entity.BlockEntity be, TileEntity stand, net.minecraft.core.HolderLookup.Provider registries) {
        if (be instanceof org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockEntity host) {
            host.mcc$loadFrom(stand);
        } else if (stand instanceof legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityLockableLoot loot) {
            // a game container (the vanilla chest of Aether's dungeons): the loot table or the items the populator stored
            var view = org.kylebeep.legacyconnector.v1_12_2.bridge.TileViews1122.view(org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(be.getLevel()), be);
            if (view instanceof legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityLockableLoot target) {
                if (loot.getLootTable() != null) {
                    long seed = loot.writeToNBT(new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound()).getLong("LootTableSeed");
                    target.setLootTable(loot.getLootTable(), seed);
                } else {
                    int n = Math.min(loot.getSizeInventory(), target.getSizeInventory());
                    for (int i = 0; i < n; i++) {
                        var stack = loot.getStackInSlot(i);
                        if (stack != null && !stack.isEmpty()) target.setInventorySlotContents(i, stack);
                    }
                }
            }
        } else {
            // a head, a sign, a spawner, a bed: whatever its tag says
            var level = be.getLevel();
            return org.kylebeep.legacyconnector.v1_12_2.bridge.TileViews1122.fill(level == null ? null
                    : org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(level), be, stand, registries);
        }
        return true;
    }

    /** Puts a legacy tile entity at a position whose block hosts legacy tile entities (others have their own modern block entity). */
    public void setTileEntity(BlockPos pos, TileEntity tileEntity) {
        if (mcc$ownChunks != null) {
            org.kylebeep.legacyconnector.v1_12_2.bridge.OwnWorlds1122.setTile(this, pos, tileEntity);
            return;
        }
        var p = modern(pos);
        if (acc() == null || tileEntity == null) return;
        if (outsideRegion(p) || waitsInRegion(p)) {
            if (acc() instanceof net.minecraft.server.level.WorldGenRegion r) {
                if (org.kylebeep.legacyconnector.v1_7_10.bridge.DeferredGenWrites.replaceStandIn(r.getLevel(), p, tileEntity)) {
                    tileEntity.setWorld(this);
                    tileEntity.setPos(pos);
                    org.kylebeep.legacyconnector.core.worldgen.GenAudit.write(org.kylebeep.legacyconnector.core.worldgen.GenAudit.Outcome.TILE_DEFERRED);
                } else if (org.kylebeep.legacyconnector.v1_7_10.bridge.DeferredGenWrites.pendingState(r.getLevel(), p) != null) {
                    deferredTile(p, pos); // makes the stand-in, then replaces it
                    org.kylebeep.legacyconnector.v1_7_10.bridge.DeferredGenWrites.replaceStandIn(r.getLevel(), p, tileEntity);
                    tileEntity.setWorld(this);
                    tileEntity.setPos(pos);
                    org.kylebeep.legacyconnector.core.worldgen.GenAudit.write(org.kylebeep.legacyconnector.core.worldgen.GenAudit.Outcome.TILE_DEFERRED);
                } else {
                    org.kylebeep.legacyconnector.core.worldgen.GenAudit.write(org.kylebeep.legacyconnector.core.worldgen.GenAudit.Outcome.TILE_LOST);
                }
            }
            return;
        }
        if (org.kylebeep.legacyconnector.v1_12_2.bridge.LegacyMovingPiston1122.put(this, p, tileEntity)) {
            mcc$tileListKey = Long.MIN_VALUE;
            return;
        }
        if (org.kylebeep.legacyconnector.core.TileTickReads.refuses(acc(), p)) return;
        var be = org.kylebeep.legacyconnector.core.LateWrites.tile(acc(), p);
        if (be == null && !org.kylebeep.legacyconnector.core.LateWrites.known(acc(), p)) be = acc().getBlockEntity(p);
        if (be == null && org.kylebeep.legacyconnector.core.flatten.ToldByTile.alone(org.kylebeep.legacyconnector.core.worldgen.KeptLand.at(acc(), p).getBlockState(p))) {
            var view = org.kylebeep.legacyconnector.v1_12_2.bridge.TileViews1122.blockView(this, acc(), p);
            if (view != null && view != tileEntity && view.getClass() == tileEntity.getClass()) {
                // a pot's plant, a note: the block takes it over
                tileEntity.setWorld(this);
                tileEntity.setPos(pos);
                view.readFromNBT(tileEntity.writeToNBT(new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound()));
                if (tileEntity instanceof org.kylebeep.legacyconnector.v1_12_2.bridge.TileViews1122.Refreshable moved) moved.mcc$refresh(); // it is this block's from here on
                org.kylebeep.legacyconnector.core.worldgen.GenAudit.write(org.kylebeep.legacyconnector.core.worldgen.GenAudit.Outcome.TILE_ATTACHED);
                return;
            }
        }
        if (be instanceof org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockEntity host) {
            tileEntity.setPos(pos);
            mcc$listed(tileEntity); // also the one that stands there already
            var game = org.kylebeep.legacyconnector.v1_12_2.bridge.GuestTiles1122.back(acc(), p, host, tileEntity);
            if (game == null) host.mcc$setLegacy(tileEntity);
            else org.kylebeep.legacyconnector.v1_12_2.bridge.TileViews1122.fill(this, game, tileEntity, acc().registryAccess());
            if (org.kylebeep.legacyconnector.core.UnloadingChunk.writing()) org.kylebeep.legacyconnector.core.UnloadingChunk.tileSet(acc(), p);
            org.kylebeep.legacyconnector.core.worldgen.GenAudit.write(org.kylebeep.legacyconnector.core.worldgen.GenAudit.Outcome.TILE_ATTACHED);
        } else if (be != null && org.kylebeep.legacyconnector.v1_12_2.bridge.TileViews1122.fill(this, be, tileEntity, acc().registryAccess())) {
            if (org.kylebeep.legacyconnector.core.UnloadingChunk.writing()) org.kylebeep.legacyconnector.core.UnloadingChunk.tileSet(acc(), p);
            org.kylebeep.legacyconnector.core.worldgen.GenAudit.write(org.kylebeep.legacyconnector.core.worldgen.GenAudit.Outcome.TILE_ATTACHED);
        } else if (be != null && org.kylebeep.legacyconnector.v1_12_2.bridge.GuestTiles1122.put(this, acc(), p, tileEntity)) {
            org.kylebeep.legacyconnector.core.worldgen.GenAudit.write(org.kylebeep.legacyconnector.core.worldgen.GenAudit.Outcome.TILE_ATTACHED);
        } else {
            org.kylebeep.legacyconnector.core.worldgen.GenAudit.write(org.kylebeep.legacyconnector.core.worldgen.GenAudit.Outcome.TILE_LOST);
        }
    }

    public boolean addTileEntity(TileEntity tile) {
        if (tile == null || tile.getPos() == null) return false;
        mcc$listed(tile); // before it is told onLoad, where some take themselves off the ticked ones
        if (mcc$accessRef == null) return org.kylebeep.legacyconnector.v1_12_2.bridge.OwnWorlds1122.addTile(this, tile);
        setTileEntity(tile.getPos(), tile);
        mcc$tileListKey = Long.MIN_VALUE;
        return true;
    }

    /** 1.12.2's addTileEntity put it on the lists of the loaded and of the ticked ones, a marked and dropped one ({@link #mcc$dropMarked}) again. */
    private void mcc$listed(TileEntity tile) {
        if (!tile.mcc$unlisted && !tile.mcc$untickable) return;
        boolean dropped = tile.mcc$unlisted;
        tile.mcc$unlisted = tile.mcc$untickable = false;
        if (dropped) org.kylebeep.legacyconnector.v1_12_2.bridge.StoppedTiles1122.ticks(tile);
        mcc$tileListKey = Long.MIN_VALUE;
    }

    public void addTileEntities(java.util.Collection<TileEntity> tiles) {
        for (TileEntity te : tiles) addTileEntity(te);
    }

    public void removeTileEntity(BlockPos pos) {
        if (mcc$ownChunks != null) {
            org.kylebeep.legacyconnector.v1_12_2.bridge.OwnWorlds1122.removeTile(this, pos);
            return;
        }
        var p = modern(pos);
        if (acc() == null || outsideRegion(p) || org.kylebeep.legacyconnector.core.TileTickReads.refuses(acc(), p)) return;
        mcc$tileListKey = Long.MIN_VALUE;
        if (org.kylebeep.legacyconnector.core.LateWrites.removeTile(acc(), p)) return;
        Level live = mcc$liveLevel();
        if (live != null) live.removeBlockEntity(p);
        else acc().getChunk(p).removeBlockEntity(p);
    }

    /** The tile entity ticks no more and leaves the world's lists after this tick, told {@code onChunkUnload}; its chunk keeps and saves it, as in 1.12.2. */
    public void markTileEntityForRemoval(TileEntity tile) {
        if (tile != null) mcc$get$tileEntitiesToBeRemoved(this).add(tile);
    }

    /** What {@link #updateEntities} did with the marked tile entities; the level's tick asks for it. */
    public final void mcc$dropMarked() {
        if (mcc$removals == null || mcc$removals.isEmpty()) return;
        var marked = new ArrayList<>(mcc$removals);
        for (TileEntity tile : marked) if (tile != null) org.kylebeep.legacyconnector.v1_12_2.bridge.StoppedTiles1122.unloads(tile);
        for (TileEntity tile : marked) {
            if (tile == null) continue;
            tile.mcc$unlisted = tile.mcc$untickable = true;
            org.kylebeep.legacyconnector.v1_12_2.bridge.StoppedTiles1122.stops(tile);
        }
        if (mcc$accessRef == null && mcc$tileList != null) mcc$tileList.removeAll(marked); // a mod's own world keeps its list
        mcc$removals.clear();
        mcc$tileListKey = Long.MIN_VALUE;
    }

    /** Forge: every tile entity of the chunk is marked, see {@link #markTileEntityForRemoval}. */
    @Deprecated
    public void markTileEntitiesInChunkForRemoval(legacyconnector.v1_12_2.net.minecraft.world.chunk.Chunk chunk) {
        for (TileEntity tile : new ArrayList<>(chunk.getTileEntityMap().values())) markTileEntityForRemoval(tile);
    }

    // ------------------------------------------------------------------ entities

    private static net.minecraft.world.entity.Entity modernOf(Entity e) {
        return e == null ? null : e.mcc$modern();
    }

    private static int spawnFailures;

    /**
     * {@code Chunk.addEntity}: the entity is in the world from here on, without the join event {@link #spawnEntity} posts. Mods call it from inside that
     * event to swap one entity for another (Flux Networks' fireproof item, Lootr's cart), where a second event would run them again.
     */
    public void mcc$addWithoutEvent(Entity entity) {
        if (entity == null || shifted()) return;
        if (!(mcc$liveLevel() instanceof ServerLevel sl)) {
            if (!(entity instanceof EntityPlayer)) spawnEntity(entity); // a generation region or a client level has no event to leave out
            return;
        }
        var modern = modernOf(entity);
        if (modern == null) modern = org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.hostEntity(this, entity);
        org.kylebeep.legacyconnector.core.LevelMoves.arrive(sl, modern);
        if (modern == null || modern instanceof net.minecraft.world.entity.player.Player || modern.isAddedToLevel() || modern.isRemoved() || modern.level() != sl) return;
        if (Entity.mcc$get$world(entity) == null) Entity.mcc$set$world(entity, this);
        mcc$entityListKey = Long.MIN_VALUE;
        if (!sl.entityManager.addNewEntityWithoutEvent(modern)) return;
        modern.onAddedToLevel();
        org.kylebeep.legacyconnector.v1_12_2.bridge.DimensionPhysics1122.joined(modern, sl);
    }

    /**
     * Adds the entity to the world. A legacy entity is added through its modern counterpart; one the layer cannot host yet is not
     * added (logged, throttled).
     */
    public boolean spawnEntity(Entity entity) {
        if (entity != null && mcc$ownChunks != null) return org.kylebeep.legacyconnector.v1_12_2.bridge.OwnWorldEntities1122.spawn(this, entity);
        if (entity == null || acc() == null) return false;
        if (shifted()) {
            // a shifted deep pass keeps ores only and does not shift entity positions: a structure generator run again there would add a second
            // copy of each mob it places, 32 or 64 blocks above its building (as the 1.7.10 world does). Not a refusal to report: the normal pass, with
            // the same seed, is the one that spawns it
            return false;
        }
        entity.mcc$ownPlace(null); // it may come from a world of a mod's own
        var modern = modernOf(entity);
        if (modern == null) {
            entity.mcc$hostIn(this);
            modern = org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.hostEntity(this, entity);
            if (modern == null) {
                if (spawnFailures++ < 5 || spawnFailures % 500 == 0) {
                    org.slf4j.LoggerFactory.getLogger("LegacyConnector/1.12.2").warn("Cannot spawn legacy entity {} yet ({} so far)", entity.getClass().getName(), spawnFailures);
                }
                return false;
            }
        }
        org.kylebeep.legacyconnector.core.LevelMoves.arrive(mcc$full(), modern);
        if (modern.isAddedToLevel() || modern.level() != mcc$full() && modern.level() != null && modern.isAlive() && mcc$full() != null && modern.level().getEntity(modern.getId()) == modern) {
            return false;
        }
        if (legacyconnector.v1_12_2.net.minecraft.entity.Entity.mcc$get$world(entity) == null) legacyconnector.v1_12_2.net.minecraft.entity.Entity.mcc$set$world(entity, this);
        mcc$entityListKey = Long.MIN_VALUE;
        // a client level refuses addFreshEntity (the server sends entities), but 1.12's WorldClient.spawnEntity added client-side entities
        // (Techguns' flying gibs of its gore death effect)
        if (acc() instanceof Level l && l.isClientSide()) return org.kylebeep.legacyconnector.v1_12_2.bridge.WorldClient1122.spawnClientEntity(l, modern);
        if (modern instanceof net.minecraft.world.entity.projectile.AbstractArrow arrow) {
            // a mod's own bow code: the enchantments it does not know
            org.kylebeep.legacyconnector.core.entity.BowEnchantments.fromBowInUse(arrow, s -> s.getItem() instanceof org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Item i
                    && i.legacy() instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemBow);
        }
        if (modern instanceof net.minecraft.world.entity.item.FallingBlockEntity falling) {
            // 1.12's EntityFallingBlock took the block at its place on its first tick, or died when there was another one, and died at once when its
            // state was air; the modern entity does none of it (it turns air into sand)
            if (falling.getBlockState().isAir()) return false;
            org.kylebeep.legacyconnector.core.FallingStart.takesItsBlock(falling);
        }
        org.kylebeep.legacyconnector.core.worldgen.GenerationTraders.deferTrades(acc(), modern);
        if (org.kylebeep.legacyconnector.core.worldgen.RegionChunks.spawnedInPreview(acc(), modern)) return true;
        boolean waits = org.kylebeep.legacyconnector.v1_7_10.bridge.DeferredGenWrites.beyond(acc(), modern);
        boolean added = waits
                ? org.kylebeep.legacyconnector.v1_7_10.bridge.DeferredGenWrites.entity((net.minecraft.server.level.WorldGenRegion) acc(), modern)
                : acc().addFreshEntity(modern);
        org.kylebeep.legacyconnector.core.worldgen.GenAudit.write(added ? org.kylebeep.legacyconnector.core.worldgen.GenAudit.Outcome.ENTITY_SPAWNED : org.kylebeep.legacyconnector.core.worldgen.GenAudit.Outcome.ENTITY_REJECTED);
        if (added && acc() instanceof net.minecraft.server.level.WorldGenRegion region) {
            if (!waits) org.kylebeep.legacyconnector.v1_7_10.bridge.DeferredGenWrites.entityAdded(region, modern);
            Spawned spawned = mcc$spawnedForMore();
            if (spawned.all.size() < LOADED_ENTITY_CAPACITY_LIMIT) {
                spawned.all.add(entity);
                if (acc() instanceof net.minecraft.server.level.WorldGenRegion gr) spawned.at.put(modern, (long) gr.getServer().getTickCount());
                spawned.byChunk.computeIfAbsent(modern.chunkPosition().toLong(), k -> new java.util.concurrent.CopyOnWriteArrayList<>()).add(modern);
                long now = System.currentTimeMillis();
                PENDING.put(modern.getUUID(), new Pending(this, spawned, entity, modern, now));
                mcc$expirePending(now);
            }
        }
        return added;
    }

    /**
     * The entities a generation-region query sees in a box (the region keeps the ones spawned into it as saved data only, but 1.12 generators ask for them
     * afterwards: Twilight Forest's tower wings test a new painting against the ones placed before it): those the level held at the last server tick and those any generator thread
     * spawned since that the level does not hold yet, by chunk (no walk over every entity).
     */
    private List<net.minecraft.world.entity.Entity> mcc$near(net.minecraft.world.phys.AABB box) {
        List<net.minecraft.world.entity.Entity> out = new ArrayList<>();
        java.util.Set<net.minecraft.world.entity.Entity> seen = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        var live = mcc$liveByChunk;
        var spawned = mcc$spawned().byChunk;
        int x0 = net.minecraft.util.Mth.floor(box.minX) >> 4, x1 = net.minecraft.util.Mth.floor(box.maxX) >> 4;
        int z0 = net.minecraft.util.Mth.floor(box.minZ) >> 4, z1 = net.minecraft.util.Mth.floor(box.maxZ) >> 4;
        if ((long) (x1 - x0 + 1) * (z1 - z0 + 1) > 4096) return out;
        for (int cx = x0; cx <= x1; cx++) {
            for (int cz = z0; cz <= z1; cz++) {
                long key = net.minecraft.world.level.ChunkPos.asLong(cx, cz);
                var l = live.get(key);
                if (l != null) for (var e : l) if (!e.isRemoved() && e.getBoundingBox().intersects(box) && seen.add(e)) out.add(e);
                var g = spawned.get(key);
                if (g != null) for (var e : g) if (!e.isRemoved() && e.getBoundingBox().intersects(box) && seen.add(e)) out.add(e);
            }
        }
        return out;
    }

    public boolean addWeatherEffect(Entity entity) {
        if (entity instanceof legacyconnector.v1_12_2.net.minecraft.entity.effect.EntityLightningBolt && entity.mcc$hosted() && mcc$liveLevel() != null) {
            // a mod's own kind of bolt was never an entity of the world, only ticked from this list; every client was shown a plain bolt for it
            if (legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new legacyconnector.v1_12_2.net.minecraftforge.event.entity.EntityJoinWorldEvent(entity, this))) return false;
            weatherEffects.add(entity);
            org.kylebeep.legacyconnector.v1_12_2.bridge.WeatherEffects1122.draw(mcc$liveLevel(), entity);
            return true;
        }
        boolean added = spawnEntity(entity);
        if (added) ((org.kylebeep.legacyconnector.v1_12_2.bridge.WeatherEffects1122.Effects) weatherEffects).keep(entity);
        return added;
    }

    public void joinEntityInSurroundings(Entity entity) {
        spawnEntity(entity);
    }

    public void loadEntities(java.util.Collection<Entity> entities) {
        if (mcc$ownChunks != null) org.kylebeep.legacyconnector.v1_12_2.bridge.OwnWorldEntities1122.load(this, new ArrayList<>(entities));
        else for (Entity e : entities) spawnEntity(e);
    }

    public void unloadEntities(java.util.Collection<Entity> entities) {
        if (mcc$ownChunks != null) mcc$ownUnloaded().addAll(entities);
        else for (Entity e : entities) removeEntity(e); // out of the list on the next tick, as 1.12 did
    }

    public void removeEntity(Entity entity) {
        if (entity != null && mcc$ownChunks != null) {
            org.kylebeep.legacyconnector.v1_12_2.bridge.OwnWorldEntities1122.remove(this, entity);
            return;
        }
        var modern = modernOf(entity);
        // a player is never discarded: legacy code removes it from one world to put it into another (Galacticraft planet travel), see mcc$moveToWorld
        if (modern instanceof net.minecraft.server.level.ServerPlayer) return;
        if (modern != null) modern.discard();
        // 1.12 left it in loadedEntityList until the world's next tick: a loop by index that removes on its way skips nobody
        if (entity != null) legacyconnector.v1_12_2.net.minecraft.entity.Entity.mcc$set$isDead(entity, true);
    }

    /** Unlike {@link #removeEntity} this one takes the entity out of {@code loadedEntityList} at once. */
    public void removeEntityDangerously(Entity entity) {
        if (entity != null && mcc$ownChunks != null) {
            org.kylebeep.legacyconnector.v1_12_2.bridge.OwnWorldEntities1122.removeNow(this, entity);
            return;
        }
        var modern = modernOf(entity);
        if (modern instanceof net.minecraft.server.level.ServerPlayer) return;
        if (entity != null) entity.setDropItemsWhenDead(false);
        if (modern != null) modern.discard();
        List<Entity> held = mcc$entityList;
        if (held != null && entity != null) mcc$entityList = org.kylebeep.legacyconnector.core.GameList.without(held, entity);
        if (entity != null) legacyconnector.v1_12_2.net.minecraft.entity.Entity.mcc$set$isDead(entity, true);
    }

    /** The world's listeners hear of every entity that joins (boss bar and tracking mods keep their lists with it). */
    public void onEntityAdded(Entity entity) {
        for (IWorldEventListener l : mcc$listeners()) l.onEntityAdded(entity);
        if (entity != null && mcc$ownChunks != null) entity.onAddedToWorld(); // a level's entities hear of it from their hosts
    }

    public void onEntityRemoved(Entity entity) {
        org.kylebeep.legacyconnector.v1_12_2.bridge.WorldLists1122.removed(this, mcc$entityView, entity);
        for (IWorldEventListener l : mcc$listeners()) l.onEntityRemoved(entity);
        if (entity != null && mcc$ownChunks != null) entity.onRemovedFromWorld();
    }

    /** Whether any mod added a world listener (until then joining entities are not reported). */
    public static volatile boolean mcc$anyListener;

    /** The legacy entity update (vanilla: updateEntityWithOptionalForce(entity, true)); see {@link org.kylebeep.legacyconnector.core.EntityUpdates}. */
    public void updateEntity(Entity entity) {
        updateEntityWithOptionalForce(entity, true);
    }

    public void updateEntityWithOptionalForce(Entity entity, boolean forceUpdate) {
        if (entity != null && mcc$ownChunks != null) org.kylebeep.legacyconnector.v1_12_2.bridge.OwnWorldEntities1122.update(this, entity, forceUpdate);
        else if (entity != null) org.kylebeep.legacyconnector.core.EntityUpdates.tick(entity.mcc$entity, forceUpdate, Entity.mcc$get$updateBlocked(entity));
    }

    /** The level ticks its entities and tile entities itself; only the marked ones are left to do. */
    public void updateEntities() {
        if (mcc$ownChunks != null) org.kylebeep.legacyconnector.v1_12_2.bridge.OwnWorldEntities1122.tick(this, mcc$ownUnloaded());
        mcc$dropMarked();
    }

    public void setEntityState(Entity entity, byte state) {
        Level live = mcc$liveLevel();
        var modern = modernOf(entity);
        if (live == null || modern == null) return;
        // 1.12's hurt bytes (2 hurt, 33 thorns, 36 drowned, 37 burnt) made the client flash the entity red (hurtTime) and swing its limbs; 1.19.4
        // replaced them with the damage event packet, so a modern entity ignores them. Mods that deal damage their own way (Techguns' damage system
        // after cancelling LivingAttackEvent) send the byte themselves: it goes out as the damage event, unless a hosted legacy entity handles the
        // byte in its own handleStatusUpdate (it then reaches EntityLivingBase.handleStatusUpdate through super).
        if (modern instanceof net.minecraft.world.entity.LivingEntity living && legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase.mcc$hurtSource(living, state) != null && !mcc$ownStatusHandler(modern)) {
            live.broadcastDamageEvent(modern, legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase.mcc$hurtSource(living, state));
            return;
        }
        live.broadcastEntityEvent(modern, state);
    }

    private static boolean mcc$ownStatusHandler(net.minecraft.world.entity.Entity modern) {
        return modern instanceof org.kylebeep.legacyconnector.v1_12_2.entity.Host1122 h && h.mcc$legacy() != null
                && org.kylebeep.legacyconnector.v1_12_2.entity.Hosts1122.overrides(h.mcc$legacy().getClass(), "handleStatusUpdate", byte.class);
    }

    public Entity getEntityByID(int id) {
        Level live = mcc$liveLevel();
        if (live == null) return null;
        var e = live.getEntity(id);
        // a server of the old game found the parts of an entity by their numbers as well
        if (e == null && id < 0 && live instanceof net.minecraft.server.level.ServerLevel server) e = server.getEntityOrPart(id);
        return e == null ? null : EntityBridge1122.wrap(e);
    }

    private List<net.minecraft.world.entity.Entity> modernEntities(net.minecraft.world.entity.Entity except, AxisAlignedBB bb) {
        if (bb != null && acc() instanceof net.minecraft.server.level.WorldGenRegion) {
            var box = bb.mcc$modern();
            List<net.minecraft.world.entity.Entity> found = new ArrayList<>();
            for (var e : mcc$near(box)) if (e != except && visibleToLegacy(e)) found.add(e);
            return found;
        }
        Level live = mcc$liveLevel();
        if (live == null || bb == null) return List.of();
        if (live instanceof ServerLevel sl && !sl.getServer().isSameThread()) return List.of();
        var box = bb.mcc$modern();
        var search = org.kylebeep.legacyconnector.core.EntityReach.search(box, MAX_ENTITY_RADIUS);
        return live.getEntities(except, search, e -> visibleToLegacy(e) && org.kylebeep.legacyconnector.core.EntityReach.touches(e, box, search));
    }

    /** Item entities whose stack is empty (merged, removed next tick) are not reported: 1.12 never had empty item entities. A mod's own always is. */
    private static boolean visibleToLegacy(net.minecraft.world.entity.Entity e) {
        return e instanceof org.kylebeep.legacyconnector.v1_12_2.entity.Host1122 || !(e instanceof net.minecraft.world.entity.item.ItemEntity item) || !item.getItem().isEmpty();
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private List collectLegacyEntities(Class type, Entity except, net.minecraft.world.entity.Entity modernExcept, AxisAlignedBB bb,
            com.google.common.base.Predicate filter, boolean withParts) {
        if (mcc$ownChunks != null && bb != null) return withParts ? org.kylebeep.legacyconnector.v1_12_2.bridge.OwnWorldEntities1122.excluding(this, except, bb, filter) : org.kylebeep.legacyconnector.v1_12_2.bridge.OwnWorldEntities1122.ofType(this, type, bb, filter);
        List<Object> out = new ArrayList<>();
        Level live = mcc$liveLevel();
        if (live == null && bb != null && acc() instanceof net.minecraft.server.level.WorldGenRegion) {
            // a generator on this thread asking for entities (a mob spawner that caps its groups by what stands in the chunk, Betweenlands'): the region
            // holds none, so it hears of the ones this thread's generators spawned into it, as the live world listed the ones just spawned
            var box = bb.mcc$modern();
            for (var e : mcc$near(box)) {
                if (e == modernExcept || !visibleToLegacy(e)) continue;
                if (e instanceof org.kylebeep.legacyconnector.core.host.LegacyPartEntity && !withParts) continue;
                out.add(e);
            }
            org.kylebeep.legacyconnector.core.EntityViewSearch.keep(out, type, EntityBridge1122.wanted(type), EntityBridge1122.SEARCH, except, filter);
            return out;
        }
        if (live == null || bb == null) return out;
        if (live instanceof ServerLevel sl && !sl.getServer().isSameThread()) return out;

        var asked = bb.mcc$modern();
        var search = org.kylebeep.legacyconnector.core.EntityReach.search(asked, MAX_ENTITY_RADIUS);
        // Keep a snapshot in the result list, but leave Level's own filtered result empty.
        java.util.function.Predicate<net.minecraft.world.entity.Entity> collect = e -> {
            // only the "every entity but this one" query knew the parts of multi-part entities, not those of the excluded one
            if (e instanceof org.kylebeep.legacyconnector.core.host.LegacyPartEntity part && (!withParts || part.getParent() == modernExcept || !part.stands())) return false;
            if (visibleToLegacy(e) && org.kylebeep.legacyconnector.core.EntityReach.touches(e, asked, search)) out.add(e);
            return false;
        };
        var base = EntityBridge1122.modernBase(type);
        if (base == net.minecraft.world.entity.Entity.class) live.getEntities(modernExcept, search, collect);
        else live.getEntities(net.minecraft.world.level.entity.EntityTypeTest.forClass(base), search, e -> e != modernExcept && collect.test(e));
        org.kylebeep.legacyconnector.core.EntityViewSearch.keep(out, type, EntityBridge1122.wanted(type), EntityBridge1122.SEARCH, except, filter);
        return out;
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    public List getEntitiesWithinAABB(Class type, AxisAlignedBB bb) {
        return getEntitiesWithinAABB(type, bb, legacyconnector.v1_12_2.net.minecraft.util.EntitySelectors.NOT_SPECTATING);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    public List getEntitiesWithinAABB(Class type, AxisAlignedBB bb, com.google.common.base.Predicate filter) {
        return collectLegacyEntities(type, null, null, bb, filter, false);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    public List getEntitiesWithinAABBExcludingEntity(Entity except, AxisAlignedBB bb) {
        return getEntitiesInAABBexcluding(except, bb, legacyconnector.v1_12_2.net.minecraft.util.EntitySelectors.NOT_SPECTATING);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    public List getEntitiesInAABBexcluding(Entity except, AxisAlignedBB bb, com.google.common.base.Predicate filter) {
        return collectLegacyEntities(Entity.class, except, modernOf(except), bb, filter, true);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    public List getEntities(Class type, com.google.common.base.Predicate filter) {
        List out = new ArrayList<>();
        for (Entity e : mcc$get$loadedEntityList(this)) {
            if (e != null && type.isInstance(e) && (filter == null || filter.apply(e))) out.add(e);
        }
        return out;
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    public List getPlayers(Class type, com.google.common.base.Predicate filter) {
        List out = new ArrayList<>();
        for (EntityPlayer p : mcc$get$playerEntities(this)) {
            if (type.isInstance(p) && (filter == null || filter.apply(p))) out.add(p);
        }
        return out;
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    public Entity findNearestEntityWithinAABB(Class type, AxisAlignedBB bb, Entity closestTo) {
        Entity best = null;
        double bestDist = Double.MAX_VALUE;
        var center = modernOf(closestTo);
        for (Object o : getEntitiesWithinAABB(type, bb)) {
            Entity e = (Entity) o;
            if (e == closestTo) continue;
            var m = modernOf(e);
            double d = center == null || m == null ? 0.0D : m.distanceToSqr(center);
            if (d <= bestDist) {
                best = e;
                bestDist = d;
            }
        }
        return best;
    }

    public int countEntities(Class<?> type) {
        return mcc$count(mcc$get$loadedEntityList(this), type);
    }

    /** Those of the class; a mob that never despawns does not count. */
    public static int mcc$count(Iterable<?> entities, Class<?> type) {
        int n = 0;
        for (Object o : entities) if (type.isInstance(o) && !(o instanceof legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving l && l.isNoDespawnRequired())) n++;
        return n;
    }

    /** Those that say they are of the type, as Forge asked each entity: a mod's may count as something else than its class says. */
    public static int mcc$count(Iterable<?> entities, legacyconnector.v1_12_2.net.minecraft.entity.EnumCreatureType type, boolean forSpawnCount) {
        int n = 0;
        for (Object o : entities) if (o instanceof Entity e && e.isCreatureType(type, forSpawnCount)) n++;
        return n;
    }

    public int countEntities(legacyconnector.v1_12_2.net.minecraft.entity.EnumCreatureType type, boolean forSpawnCount) {
        if (!(mcc$liveLevel() instanceof ServerLevel sl) || !sl.getServer().isSameThread()) return 0;
        return mcc$count(mcc$get$loadedEntityList(this), type, forSpawnCount);
    }

    public boolean checkNoEntityCollision(AxisAlignedBB bb) {
        return checkNoEntityCollision(bb, null);
    }

    public boolean checkNoEntityCollision(AxisAlignedBB bb, Entity except) {
        Level live = mcc$liveLevel();
        if (live == null) return true;
        return live.isUnobstructed(modernOf(except), net.minecraft.world.phys.shapes.Shapes.create(bb.mcc$modern()));
    }

    private EntityPlayer legacyPlayer(net.minecraft.world.entity.player.Player p) {
        return p != null && EntityBridge1122.wrap(p) instanceof EntityPlayer legacy ? legacy : null;
    }

    public EntityPlayer getClosestPlayer(double x, double y, double z, double distance, boolean spectator) {
        if (acc() == null) return null;
        // from where the point shows in the world (a block of a ship's plot: see WorldPositions)
        var at = org.kylebeep.legacyconnector.core.WorldPositions.project(mcc$levelObject(), x, y, z);
        return legacyPlayer(acc().getNearestPlayer(at.x, at.y, at.z, distance, spectator));
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    public EntityPlayer getClosestPlayer(double x, double y, double z, double distance, com.google.common.base.Predicate predicate) {
        EntityPlayer best = null;
        double bestDist = -1.0D;
        var at = org.kylebeep.legacyconnector.core.WorldPositions.project(mcc$levelObject(), x, y, z);
        for (EntityPlayer p : mcc$get$playerEntities(this)) {
            if (predicate != null && !predicate.apply(p)) continue;
            var m = p.mcc$player();
            double d = m.distanceToSqr(at.x, at.y, at.z);
            if ((distance < 0.0D || d < distance * distance) && (bestDist == -1.0D || d < bestDist)) {
                bestDist = d;
                best = p;
            }
        }
        return best;
    }

    public EntityPlayer getClosestPlayerToEntity(Entity entity, double distance) {
        var m = modernOf(entity);
        return m == null ? null : getClosestPlayer(m.getX(), m.getY(), m.getZ(), distance, false);
    }

    public EntityPlayer getNearestPlayerNotCreative(Entity entity, double distance) {
        var m = modernOf(entity);
        return m == null ? null : getClosestPlayer(m.getX(), m.getY(), m.getZ(), distance, true);
    }

    public boolean isAnyPlayerWithinRangeAt(double x, double y, double z, double range) {
        return acc() != null && acc().hasNearbyAlivePlayer(x, y, z, range);
    }

    public EntityPlayer getNearestAttackablePlayer(Entity entity, double maxXZDistance, double maxYDistance) {
        var m = modernOf(entity);
        return m == null ? null : mcc$nearestAttackablePlayer(m, m.getX(), m.getY(), m.getZ(), maxXZDistance, maxYDistance, null, null);
    }

    public EntityPlayer getNearestAttackablePlayer(BlockPos pos, double maxXZDistance, double maxYDistance) {
        return getNearestAttackablePlayer(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D, maxXZDistance, maxYDistance, null, null);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    public EntityPlayer getNearestAttackablePlayer(double x, double y, double z, double maxXZDistance, double maxYDistance,
            com.google.common.base.Function playerToDouble, com.google.common.base.Predicate predicate) {
        return mcc$nearestAttackablePlayer(null, x, y, z, maxXZDistance, maxYDistance, playerToDouble, predicate);
    }

    /** The search with the mob that looks, if it is known: a modern mod may hide its player from some mobs only. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public EntityPlayer mcc$nearestAttackablePlayer(net.minecraft.world.entity.Entity hunter, double x, double y, double z, double maxXZDistance, double maxYDistance,
            com.google.common.base.Function playerToDouble, com.google.common.base.Predicate predicate) {
        EntityPlayer best = null;
        double bestDist = -1.0D;
        for (EntityPlayer p : mcc$get$playerEntities(this)) {
            var m = p.mcc$player();
            if (m.getAbilities().invulnerable || !m.isAlive() || m.isSpectator()) continue;
            if (predicate != null && !predicate.apply(p)) continue;
            double d = m.distanceToSqr(x, m.getY(), z);
            double range = maxXZDistance;
            if (m.isShiftKeyDown()) range = maxXZDistance * 0.800000011920929D;
            if (m.isInvisible()) range *= 0.7F * Math.max(m.getArmorCoverPercentage(), 0.1F);
            if (playerToDouble != null) {
                Object factor = playerToDouble.apply(p);
                if (factor instanceof Number n) range *= n.doubleValue();
            }
            range = legacyconnector.v1_12_2.net.minecraftforge.common.ForgeHooks.mcc$visibilityDistance(hunter, p, range, maxYDistance);
            if ((maxYDistance < 0.0D || Math.abs(m.getY() - y) < maxYDistance * maxYDistance) && (maxXZDistance < 0.0D || d < range * range)
                    && (bestDist == -1.0D || d < bestDist)) {
                bestDist = d;
                best = p;
            }
        }
        return best;
    }

    public EntityPlayer getPlayerEntityByName(String name) {
        if (mcc$full() == null) return null;
        for (var p : mcc$full().players()) {
            if (p.getGameProfile().getName().equals(name)) return legacyPlayer(p);
        }
        return null;
    }

    public EntityPlayer getPlayerEntityByUUID(java.util.UUID uuid) {
        return mcc$full() == null || uuid == null ? null : legacyPlayer(mcc$full().getPlayerByUUID(uuid));
    }

    public boolean isInsideWorldBorder(Entity entity) {
        var m = modernOf(entity);
        return mcc$full() == null || m == null || mcc$full().getWorldBorder().isWithinBounds(m.getBoundingBox());
    }

    // ------------------------------------------------------------------ sounds and effects

    /** The modern sound of a legacy one: a vanilla event, or a mod sound by its name (the client resolves it from sounds.json). */
    private static net.minecraft.sounds.SoundEvent modernSound(SoundEvent sound) {
        return sound == null ? null : sound.mcc$event();
    }

    private static net.minecraft.sounds.SoundSource source(SoundCategory category) {
        if (category == null) return net.minecraft.sounds.SoundSource.MASTER;
        return category.mcc$modern();
    }

    public void playSound(EntityPlayer player, BlockPos pos, SoundEvent sound, SoundCategory category, float volume, float pitch) {
        playSound(player, pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D, sound, category, volume, pitch);
    }

    public void playSound(EntityPlayer player, double x, double y, double z, SoundEvent sound, SoundCategory category, float volume, float pitch) {
        mcc$playSound(player, player, x, y, z, sound, category, volume, pitch);
    }

    /** @param of the entity Forge's event names: the player who is left out, and in 1.8 the one that makes the sound */
    public void mcc$playSound(Entity of, EntityPlayer player, double x, double y, double z, SoundEvent played, SoundCategory in, float loud, float high) {
        var asked = org.kylebeep.legacyconnector.v1_12_2.entity.EntitySounds1122.asked(of, played, in, loud, high);
        if (asked == null) return;
        SoundEvent sound = asked.getSound();
        SoundCategory category = asked.getCategory();
        float volume = asked.getVolume(), pitch = asked.getPitch();
        Level live = mcc$liveLevel();
        var s = modernSound(sound);
        net.minecraft.world.entity.player.Player except = player == null ? null : player.mcc$player();
        // the event was asked above; the level tells the listeners, what it does not play they hear at once
        boolean told = live != null && s != null
                && org.kylebeep.legacyconnector.core.LevelTells.playing(null, () -> org.kylebeep.legacyconnector.core.EntitySounds.told(
                        org.kylebeep.legacyconnector.v1_12_2.entity.EntitySounds1122.LANE, () -> live.playSound(except, x, y, z, s, source(category), volume, pitch)));
        if (!told) for (IWorldEventListener l : mcc$listeners()) l.playSoundToAllNearExcept(player, sound, category, x, y, z, volume, pitch);
    }

    /** Client only: plays the sound locally. */
    public void playSound(double x, double y, double z, SoundEvent sound, SoundCategory category, float volume, float pitch, boolean distanceDelay) {
        Level live = mcc$liveLevel();
        var s = modernSound(sound);
        if (live == null || s == null) return;
        live.playLocalSound(x, y, z, s, source(category), volume, pitch, distanceDelay);
    }

    public void playRecord(BlockPos pos, SoundEvent sound) {
        for (IWorldEventListener l : mcc$listeners()) l.playRecord(sound, pos);
        // 1.12's client renderer was one of the listeners and played it; the server's listener did nothing
        if (isRemote && pos != null) org.kylebeep.legacyconnector.v1_12_2.bridge.WorldClient1122.playRecord(sound, pos);
    }

    /** 1.8's form, the sound by name (null stops the record). */
    public void playRecord(BlockPos pos, String name) {
        playRecord(pos, name == null ? null : org.kylebeep.legacyconnector.v1_8_9.bridge.Redirects189.sound(name));
    }

    /** Level event ids are the same as 1.12's; the block-break event's data is a block state id, translated. */
    public void playEvent(int type, BlockPos pos, int data) {
        playEvent(null, type, pos, data);
    }

    public void playEvent(EntityPlayer player, int type, BlockPos pos, int data) {
        mcc$dispatch(l -> l.playEvent(player, type, pos, data));
        Level live = mcc$liveLevel();
        if (live == null) return;
        int[] modern = org.kylebeep.legacyconnector.v1_12_2.bridge.LevelEvents1122.toModern(live, type, data);
        if (modern != null) org.kylebeep.legacyconnector.core.LevelTells.told(org.kylebeep.legacyconnector.v1_12_2.entity.LevelTells1122.LISTENERS,
                () -> live.levelEvent(player == null ? null : player.mcc$player(), modern[0], modern(pos), modern[1]));
    }

    public void playBroadcastSound(int id, BlockPos pos, int data) {
        mcc$dispatch(l -> l.broadcastSound(id, pos, data));
        Level live = mcc$liveLevel();
        if (live != null) org.kylebeep.legacyconnector.core.LevelTells.told(org.kylebeep.legacyconnector.v1_12_2.entity.LevelTells1122.LISTENERS, () -> live.globalLevelEvent(id, modern(pos), data));
    }

    public Explosion createExplosion(Entity entity, double x, double y, double z, float strength, boolean damagesTerrain) {
        return newExplosion(entity, x, y, z, strength, false, damagesTerrain);
    }

    public Explosion newExplosion(Entity entity, double x, double y, double z, float strength, boolean causesFire, boolean damagesTerrain) {
        Level live = mcc$liveLevel();
        if (live == null) return new Explosion(this, entity, x, y, z, strength, causesFire, damagesTerrain);
        var modern = live.explode(modernOf(entity), x, y, z, strength, causesFire,
                damagesTerrain ? Level.ExplosionInteraction.TNT : Level.ExplosionInteraction.NONE);
        Explosion done = Explosion.mcc$of(this, entity, modern);
        if (modern != null) done.mcc$takeBlocks();
        return done;
    }

    public void makeFireworks(double x, double y, double z, double motionX, double motionY, double motionZ,
            legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound compound) {
        // 1.12's WorldClient starts the burst (World itself does nothing); mods call it for their own firework effects, e.g. attack visuals
        if (!isRemote || compound == null) return;
        legacyconnector.v1_12_2.net.minecraft.client.Minecraft mc = legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft();
        new legacyconnector.v1_12_2.net.minecraft.client.particle.ParticleFirework.Starter(this, x, y, z, motionX, motionY, motionZ,
                mc == null ? null : mc.effectRenderer, compound);
    }

    // ------------------------------------------------------------------ time and weather

    /** Forge: {@code provider.getSeed()}, as the time below: a mod dimension's provider answers for its world (Twilight Forest, RFTools Dimensions). */
    public long getSeed() {
        var provider = mcc$answering("getSeed");
        return provider != null ? provider.getSeed() : mcc$levelSeed();
    }

    /** The seed of the level itself: does not make the provider, which a world that is still being built must not do. */
    public long mcc$levelSeed() {
        if (acc() instanceof WorldGenLevel g) return g.getSeed();
        return mcc$full() instanceof ServerLevel sl ? sl.getSeed() : mcc$get$worldInfo(this).getSeed();
    }

    public long getTotalWorldTime() {
        return mcc$full() == null ? 0L : mcc$full().getGameTime();
    }

    public long getWorldTime() {
        var provider = mcc$answering("getWorldTime");
        if (provider != null) return provider.getWorldTime();
        return mcc$full() == null ? 0L : mcc$full().getDayTime();
    }

    public void setWorldTime(long time) {
        var provider = mcc$answering("setWorldTime", long.class);
        if (provider != null) provider.setWorldTime(time);
        else if (mcc$full() instanceof ServerLevel sl) sl.setDayTime(time);
    }

    /** The world's provider when a mod's class of it has its own version of the method, else null. */
    private WorldProvider mcc$answering(String name, Class<?>... params) {
        var provider = mcc$full() == null ? null : mcc$get$provider(this);
        return provider != null && org.kylebeep.legacyconnector.v1_12_2.entity.Hosts1122.overrides(provider.getClass(), name, params) ? provider : null;
    }

    public void setTotalWorldTime(long time) {
        mcc$get$worldInfo(this).setWorldTotalTime(time);
    }

    /** Asked of the world provider: a dimension of eternal night or day answers for itself. */
    public boolean isDaytime() {
        var provider = mcc$full() == null ? null : mcc$get$provider(this);
        return provider != null && org.kylebeep.legacyconnector.v1_12_2.entity.Hosts1122.overrides(provider.getClass(), "isDaytime") ? provider.isDaytime() : mcc$isDaytime();
    }

    /** What the level says, whatever the provider answers. */
    public final boolean mcc$isDaytime() {
        return mcc$full() != null && mcc$full().isDay();
    }

    public boolean isDaytimeNow() {
        return isDaytime();
    }

    public float getCelestialAngle(float partialTicks) {
        return mcc$full() == null ? 0.0F : mcc$full().getTimeOfDay(partialTicks);
    }

    public float getCelestialAngleRadians(float partialTicks) {
        return getCelestialAngle(partialTicks) * (float) (Math.PI * 2D);
    }

    public int getMoonPhase() {
        return mcc$full() == null ? 0 : mcc$get$provider(this).getMoonPhase(getWorldTime());
    }

    public float getCurrentMoonPhaseFactor() {
        return mcc$get$provider(this).getCurrentMoonPhaseFactor();
    }

    public float getCurrentMoonPhaseFactorBody() {
        return WorldProvider.MOON_PHASE_FACTORS[getMoonPhase()];
    }

    public float getSunBrightnessFactor(float partialTicks) {
        float f = getCelestialAngle(partialTicks);
        float f1 = 1.0F - ((float) Math.cos(f * (Math.PI * 2D)) * 2.0F + 0.5F);
        f1 = Math.max(0.0F, Math.min(1.0F, f1));
        f1 = 1.0F - f1;
        f1 = (float) (f1 * (1.0D - getRainStrength(partialTicks) * 5.0F / 16.0D));
        f1 = (float) (f1 * (1.0D - getThunderStrength(partialTicks) * 5.0F / 16.0D));
        return f1;
    }

    public float getSunBrightness(float partialTicks) {
        return mcc$get$provider(this).getSunBrightness(partialTicks);
    }

    public float getSunBrightnessBody(float partialTicks) {
        return getSunBrightnessFactor(partialTicks) * 0.8F + 0.2F;
    }

    public float getStarBrightness(float partialTicks) {
        return mcc$get$provider(this).getStarBrightness(partialTicks);
    }

    public float getStarBrightnessBody(float partialTicks) {
        float f = getCelestialAngle(partialTicks);
        float f1 = 1.0F - ((float) Math.cos(f * (Math.PI * 2D)) * 2.0F + 0.25F);
        f1 = Math.max(0.0F, Math.min(1.0F, f1));
        return f1 * f1 * 0.5F;
    }

    public Vec3d getSkyColor(Entity camera, float partialTicks) {
        return mcc$get$provider(this).getSkyColor(camera, partialTicks);
    }

    public Vec3d getSkyColorBody(Entity camera, float partialTicks) {
        if (mcc$full() != null && mcc$full().isClientSide()) {
            var m = modernOf(camera);
            var at = m != null ? m.position() : net.minecraft.world.phys.Vec3.ZERO;
            return Vec3d.mcc$of(org.kylebeep.legacyconnector.v1_12_2.bridge.WorldClient1122.skyColor(mcc$full(), at, partialTicks));
        }
        return new Vec3d(0.47D, 0.65D, 1.0D);
    }

    /** 1.8's colour of the clouds before time of day and weather, 0xRRGGBB; private and white there, mods change it by name. */
    public long cloudColour = 16777215L;

    /** 1.8's own mixing of {@link #cloudColour}, used when a mod changed the colour (white is the game's own). */
    private Vec3d mcc$clouds18(float partialTicks) {
        float light = legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.clamp(
                legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.cos(getCelestialAngle(partialTicks) * (float) Math.PI * 2.0F) * 2.0F + 0.5F, 0.0F, 1.0F);
        float[] rgb = {(cloudColour >> 16 & 255L) / 255.0F, (cloudColour >> 8 & 255L) / 255.0F, (cloudColour & 255L) / 255.0F};
        mcc$grey(rgb, getRainStrength(partialTicks), 0.6F);
        rgb[0] *= light * 0.9F + 0.1F;
        rgb[1] *= light * 0.9F + 0.1F;
        rgb[2] *= light * 0.85F + 0.15F;
        mcc$grey(rgb, getThunderStrength(partialTicks), 0.2F);
        return new Vec3d(rgb[0], rgb[1], rgb[2]);
    }

    /** Pulls a colour towards a grey of its brightness, as far as the weather is strong. */
    private static void mcc$grey(float[] rgb, float strength, float brightness) {
        if (strength <= 0.0F) return;
        float grey = (rgb[0] * 0.3F + rgb[1] * 0.59F + rgb[2] * 0.11F) * brightness;
        float keep = 1.0F - strength * 0.95F;
        for (int i = 0; i < 3; i++) rgb[i] = rgb[i] * keep + grey * (1.0F - keep);
    }

    public Vec3d getCloudColour(float partialTicks) {
        return mcc$get$provider(this).getCloudColor(partialTicks);
    }

    public Vec3d getCloudColorBody(float partialTicks) {
        if (cloudColour != 16777215L) return mcc$clouds18(partialTicks);
        if (mcc$full() != null && mcc$full().isClientSide()) return Vec3d.mcc$of(org.kylebeep.legacyconnector.v1_12_2.bridge.WorldClient1122.cloudColor(mcc$full(), partialTicks));
        return new Vec3d(1.0D, 1.0D, 1.0D);
    }

    public Vec3d getFogColor(float partialTicks) {
        return mcc$get$provider(this).getFogColor(getCelestialAngle(partialTicks), partialTicks);
    }

    public double getHorizon() {
        return mcc$get$provider(this).getHorizon();
    }

    public boolean isRaining() {
        return mcc$full() != null && mcc$full().isRaining();
    }

    public boolean isThundering() {
        return mcc$full() != null && mcc$full().isThundering();
    }

    public boolean isRainingAt(BlockPos pos) {
        return mcc$full() != null && !(acc() instanceof net.minecraft.server.level.WorldGenRegion) && mcc$full().isRainingAt(modern(pos));
    }

    public float getRainStrength(float delta) {
        return mcc$full() == null ? 0.0F : mcc$full().getRainLevel(delta);
    }

    public void setRainStrength(float strength) {
        if (mcc$full() != null) mcc$full().setRainLevel(strength);
    }

    public float getThunderStrength(float delta) {
        return mcc$full() == null ? 0.0F : mcc$full().getThunderLevel(delta);
    }

    public void setThunderStrength(float strength) {
        if (mcc$full() != null) mcc$full().setThunderLevel(strength);
    }

    public boolean isBlockinHighHumidity(BlockPos pos) {
        return mcc$get$provider(this).isBlockHighHumidity(pos);
    }

    public boolean canBlockFreezeWater(BlockPos pos) {
        return canBlockFreeze(pos, false);
    }

    public boolean canBlockFreezeNoWater(BlockPos pos) {
        return canBlockFreeze(pos, true);
    }

    public boolean canBlockFreeze(BlockPos pos, boolean noWaterAdj) {
        return mcc$get$provider(this).canBlockFreeze(pos, noWaterAdj);
    }

    public boolean canBlockFreezeBody(BlockPos pos, boolean noWaterAdj) {
        if (mcc$full() == null) return false;
        var p = modern(pos);
        var land = mcc$land(p);
        return land != null && org.kylebeep.legacyconnector.core.LegacyChunkRead.asked(land, p, () -> mcc$biomeAt(land, p).value().shouldFreeze(land, p, !noWaterAdj), false);
    }

    public boolean canSnowAt(BlockPos pos, boolean checkLight) {
        return mcc$get$provider(this).canSnowAt(pos, checkLight);
    }

    public boolean canSnowAtBody(BlockPos pos, boolean checkLight) {
        if (mcc$full() == null) return false;
        var p = modern(pos);
        var land = mcc$land(p);
        if (land == null) return false;
        return org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSites1122.worldAnswer(
                org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSites1122.SNOW_AT, this, pos,
                checkLight ? mcc$biomeAt(land, p).value().shouldSnow(land, p) : mcc$biomeAt(land, p).value().coldEnoughToSnow(p)); // without the light: the cold alone
    }

    /** One step of the game's own weather. */
    public void updateWeatherBody() {
        org.kylebeep.legacyconnector.core.WeatherStep.run(mcc$level());
    }

    /** The rain and thunder strength start at the saved weather. */
    public void calculateInitialWeatherBody() {
        org.kylebeep.legacyconnector.core.WeatherStep.startFromData(mcc$level());
    }

    protected void updateWeather() {
        mcc$get$provider(this).updateWeather();
    }

    public int getLastLightningBolt() {
        return lastLightningBolt;
    }

    public void setLastLightningBolt(int ticks) {
        lastLightningBolt = ticks;
    }

    public java.util.Calendar getCurrentDate() {
        java.util.Calendar c = java.util.Calendar.getInstance();
        if (getTotalWorldTime() % 600L == 0L) c.setTimeInMillis(System.currentTimeMillis());
        return c;
    }

    // ------------------------------------------------------------------ world properties

    public int getDifficultyId() {
        return mcc$full() == null ? 2 : mcc$full().getDifficulty().getId();
    }

    public EnumDifficulty getDifficulty() {
        return mcc$full() == null ? EnumDifficulty.NORMAL : EnumDifficulty.mcc$of(mcc$full().getDifficulty());
    }

    public DifficultyInstance getDifficultyForLocation(BlockPos pos) {
        if (acc() == null) return new DifficultyInstance(EnumDifficulty.NORMAL, 0L, 0L, 0.0F);
        return DifficultyInstance.mcc$of(org.kylebeep.legacyconnector.core.LocalDifficulty.at(acc(), modern(pos)));
    }

    public GameRules getGameRules() {
        return mcc$full() == null ? new GameRules() : GameRules.mcc$of(mcc$full().getGameRules(), mcc$full().getServer());
    }

    public legacyconnector.v1_12_2.net.minecraft.world.storage.WorldInfo getWorldInfo() {
        return mcc$get$worldInfo(this);
    }

    public WorldProvider getProvider() {
        return mcc$get$provider(this);
    }

    public String getProviderName() {
        return getChunkProvider().makeString();
    }

    public legacyconnector.v1_12_2.net.minecraft.server.MinecraftServer getMinecraftServer() {
        return mcc$full() != null && mcc$full().getServer() != null ? legacyconnector.v1_12_2.net.minecraft.server.MinecraftServer.mcc$instance() : null;
    }

    public legacyconnector.v1_12_2.net.minecraft.world.storage.ISaveHandler getSaveHandler() {
        return mcc$get$saveHandler(this);
    }

    /** The border's view, found once: spawners ask for it for every position they try. */
    private legacyconnector.v1_12_2.net.minecraft.world.border.WorldBorder mcc$border;

    public legacyconnector.v1_12_2.net.minecraft.world.border.WorldBorder getWorldBorder() {
        var modern = mcc$full() == null ? null : mcc$full().getWorldBorder();
        var known = mcc$border;
        if (known != null && (modern == null || known.mcc$modern() == modern)) return known;
        return mcc$border = legacyconnector.v1_12_2.net.minecraft.world.border.WorldBorder.mcc$of(modern);
    }

    public int getSeaLevel() {
        return seaLevel;
    }

    /**
     * 1.12's sea level was 63 in the Nether (whose lava stood at half of it) and in the End as well. The modern generators of those two answer
     * 32 and 0: a generator that builds at the sea level built at the bottom of the End's void (#307).
     */
    private static int mcc$seaLevelOf(Level level) {
        return level.dimension() == Level.NETHER || level.dimension() == Level.END ? 63 : level.getSeaLevel();
    }

    public void setSeaLevel(int seaLevel) {
        this.seaLevel = seaLevel;
    }

    public int getHeight() {
        // While the world generates it is 1.12.2's 256: generators draw heights with nextInt(world.getHeight()), and every pass of one has to draw the same.
        // A generator that is not spread sees the column moved down by its shift (legacy y 0 = modern -64): its top is the modern top minus the shift
        // (384, not 320: veins stopped at modern 256, CustomOreGen #295)
        if (shifted() && !org.kylebeep.legacyconnector.core.worldgen.OreSpread.enabled()) return acc() == null ? 256 : acc().getMaxBuildHeight() - SHIFT.get()[0];
        return acc() instanceof Level && !shifted() ? acc().getMaxBuildHeight() : 256;
    }

    /** Whether this thread runs a shifted pass (the provider reports the shifted height only then). */
    public static boolean mcc$inShiftedPass() {
        return shifted();
    }

    /**
     * What the provider says, as in 1.12.2 (256, 128 in the Nether), while the world generates: a mod scales the heights of
     * its ores by it (Forestry), and with another answer in every pass of the deep layer the passes made different veins. The limit of the column that
     * is generated is {@link #getHeight()}. Where players act, the modern top.
     */
    public int getActualHeight() {
        int provided = mcc$get$provider(this).getActualHeight();
        if (shifted() || !(acc() instanceof Level)) return provided;
        return provided >= 256 ? getHeight() : provided;
    }

    /** The world whose provider this thread is asking for the spawn point: what the provider asks the world then is the level's own. */
    private static final ThreadLocal<World> ASKING_SPAWN = new ThreadLocal<>();

    /** 1.12.2 asked the world provider; a mod's may keep a spawn point of its own for its dimension. */
    public BlockPos getSpawnPoint() {
        if (mcc$full() == null) return new BlockPos(0, 64, 0);
        World asking = ASKING_SPAWN.get();
        if (asking != this) {
            WorldProvider p = mcc$get$provider(this);
            if (p != null && p.world != null && org.kylebeep.legacyconnector.v1_12_2.entity.Hosts1122.overrides(p.getClass(), "getSpawnPoint")) {
                ASKING_SPAWN.set(this);
                try {
                    BlockPos own = p.getSpawnPoint();
                    if (own != null) return own;
                } finally {
                    mcc$askedSpawn(asking);
                }
            }
        }
        return BlockPos.mcc$of(mcc$full().getSharedSpawnPos());
    }

    public void setSpawnPoint(BlockPos pos) {
        World asking = ASKING_SPAWN.get();
        WorldProvider p = mcc$full() == null || asking == this ? null : mcc$get$provider(this);
        if (p != null && p.world != null && org.kylebeep.legacyconnector.v1_12_2.entity.Hosts1122.overrides(p.getClass(), "setSpawnPoint", BlockPos.class)) {
            ASKING_SPAWN.set(this);
            try {
                p.setSpawnPoint(pos); // a mod's provider keeps the spawn point of its dimension itself
            } finally {
                mcc$askedSpawn(asking);
            }
            return;
        }
        // it went to the world's info, and another dimension's (DerivedWorldInfo) does nothing with it
        if (mcc$full() instanceof ServerLevel sl && sl.dimension() == net.minecraft.world.level.Level.OVERWORLD) sl.setDefaultSpawnPos(modern(pos), 0.0F);
    }

    private static void mcc$askedSpawn(World before) {
        if (before == null) ASKING_SPAWN.remove();
        else ASKING_SPAWN.set(before);
    }

    public boolean isSpawnChunk(int x, int z) {
        BlockPos spawn = getSpawnPoint();
        int dx = x * 16 + 8 - spawn.getX();
        int dz = z * 16 + 8 - spawn.getZ();
        return dx >= -128 && dx <= 128 && dz >= -128 && dz <= 128;
    }

    public java.util.Random setRandomSeed(int seedX, int seedY, int seedZ) {
        long seed = seedX * 341873128712L + seedY * 132897987541L + getSeed() + seedZ;
        rand.setSeed(seed);
        // the old game had one thread: whoever seeded this random drew the next numbers. Terrain is made by worker threads here, and the server thread draws
        // from the same random between the seed and the draw: a worker gets the same numbers from a random of its own (in a generation step rand is that)
        return mcc$ownThread() || org.kylebeep.legacyconnector.core.worldgen.StepRandom.inStep() ? rand : new java.util.Random(seed);
    }

    /** Whether this thread is the one that ticks the world (always, for a world without a server). */
    private boolean mcc$ownThread() {
        return !(mcc$full() instanceof ServerLevel s) || s.getServer() == null || s.getServer().isSameThread();
    }

    public legacyconnector.v1_12_2.net.minecraft.world.biome.BiomeProvider getBiomeProvider() {
        var provided = mcc$get$provider(this).getBiomeProvider();
        return provided != null ? provided : legacyconnector.v1_12_2.net.minecraft.world.biome.BiomeProvider.mcc$of(this);
    }

    // ------------------------------------------------------------------ chunks and storage

    public Chunk getChunk(BlockPos pos) {
        return getChunk(pos.getX() >> 4, pos.getZ() >> 4);
    }

    /** A view of the chunk, loaded if needed on the server thread; elsewhere only an available chunk (an empty one otherwise). */
    public Chunk getChunk(int chunkX, int chunkZ) {
        if (mcc$ownChunks != null) {
            Chunk made = mcc$ownChunks.provideChunk(chunkX, chunkZ);
            return made != null ? made : mcc$serverChunkProvider().provideChunk(chunkX, chunkZ);
        }
        return getChunkProvider().provideChunk(chunkX, chunkZ);
    }

    public legacyconnector.v1_12_2.net.minecraft.world.chunk.IChunkProvider getChunkProvider() {
        // a mod's own world behind no level of the game (a dummy it draws from) has the provider it gave itself
        if (acc() == null && mcc$givenProvider != null) return mcc$givenProvider;
        return mcc$serverChunkProvider();
    }

    /** One provider per world, as in 1.12 (mods keep it and read its fields). */
    public legacyconnector.v1_12_2.net.minecraft.world.gen.ChunkProviderServer mcc$serverChunkProvider() {
        var provider = mcc$chunkProvider;
        if (provider == null) mcc$chunkProvider = provider = new legacyconnector.v1_12_2.net.minecraft.world.gen.ChunkProviderServer(this);
        return provider;
    }

    public boolean isChunkGeneratedAt(int x, int z) {
        return getChunkProvider().isChunkGeneratedAt(x, z);
    }

    public legacyconnector.v1_12_2.net.minecraft.world.storage.MapStorage getMapStorage() {
        if (acc() == null && mcc$givenStorage != null) return mcc$givenStorage;
        return legacyconnector.v1_12_2.net.minecraft.world.storage.MapStorage.mcc$of(mcc$full() instanceof ServerLevel s ? s.getServer().overworld() : null);
    }

    public legacyconnector.v1_12_2.net.minecraft.world.storage.MapStorage getPerWorldStorage() {
        return mcc$get$perWorldStorage(this);
    }

    public void setData(String dataID, legacyconnector.v1_12_2.net.minecraft.world.storage.WorldSavedData worldSavedDataIn) {
        getMapStorage().setData(dataID, worldSavedDataIn);
    }

    public legacyconnector.v1_12_2.net.minecraft.world.storage.WorldSavedData loadData(Class<? extends legacyconnector.v1_12_2.net.minecraft.world.storage.WorldSavedData> clazz,
            String dataID) {
        var found = getMapStorage().getOrLoadData(clazz, dataID);
        if (found != null) return found;
        // on the client: the game's map of that name, which 1.12.2 kept in the same store
        int number = clazz.isAssignableFrom(legacyconnector.v1_12_2.net.minecraft.world.storage.MapData.class) ? org.kylebeep.legacyconnector.core.StoredMaps.number(dataID) : -1;
        var level = number < 0 ? null : mcc$full();
        var map = level == null || !level.isClientSide() ? null : level.getMapData(new net.minecraft.world.level.saveddata.maps.MapId(number));
        return map == null ? null : legacyconnector.v1_12_2.net.minecraft.world.storage.MapData.mcc$of(dataID, map, true);
    }

    public int getUniqueDataId(String key) {
        return getMapStorage().getUniqueDataId(key);
    }

    public com.google.common.collect.ImmutableSetMultimap<legacyconnector.v1_12_2.net.minecraft.util.math.ChunkPos, legacyconnector.v1_12_2.net.minecraftforge.common.ForgeChunkManager.Ticket> getPersistentChunks() {
        return legacyconnector.v1_12_2.net.minecraftforge.common.ForgeChunkManager.getPersistentChunksFor(this);
    }

    public java.util.Iterator<Chunk> getPersistentChunkIterable(java.util.Iterator<Chunk> chunkIterator) {
        return chunkIterator;
    }

    /** The nearest structure of a name: the mod's chunk generator answers for its own dimension (any name it knows), else the modern game for 1.12's names. */
    public BlockPos findNearestStructure(String structureName, BlockPos position, boolean findUnexplored) {
        if (!(mcc$liveLevel() instanceof ServerLevel sl) || !sl.getServer().isSameThread()) return null;
        // a mod's own structure name: its generator alone knows it (for the names below the generator is asked on the way, LegacyChunkGenerator1122.findNearestMapStructure)
        if (!org.kylebeep.legacyconnector.v1_12_2.bridge.Structures1122.known(structureName)) {
            return sl.getChunkSource().getGenerator() instanceof org.kylebeep.legacyconnector.v1_12_2.dimension.LegacyChunkGenerator1122 hosted
                    ? hosted.mcc$nearestStructure(this, structureName, position, findUnexplored) : null;
        }
        return org.kylebeep.legacyconnector.v1_12_2.bridge.Structures1122.nearest(this, structureName, position, findUnexplored);
    }

    private volatile legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.CapabilityDispatcher mcc$worldCaps;
    private volatile boolean mcc$worldCapsAsked;
    private boolean mcc$worldCapsGathering;
    /** Constructor-time provider calls hide capabilities only on the thread asking, without locking the world across mod code. */
    private static final ThreadLocal<java.util.Set<World>> MCC_BEFORE_WORLD_CAPS = new ThreadLocal<>();

    /** The view that owns the capabilities of this world: the level's own view (a generation region's view shares it). */
    private World mcc$capsOwner() {
        if (mcc$full() == null) return this;
        World w = org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(mcc$full());
        return w == null ? this : w;
    }

    /** The world's capabilities (mods keep per-world data in them, e.g. The Midnight's biome layers), or null when it has none. */
    private legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.CapabilityDispatcher mcc$worldCaps() {
        var before = MCC_BEFORE_WORLD_CAPS.get();
        if (before != null && before.contains(this)) return null;
        if (mcc$worldCapsAsked) return mcc$worldCaps;
        if (Thread.holdsLock(this) && mcc$worldCapsGathering) return mcc$worldCaps; // a handler that asks its own world finds none yet, as in Forge
        // Another thread that asks meanwhile waits for them. So a handler must not wait for a chunk whose generator asks the same world for a capability
        // on a worker thread: both would wait for ever. The layer asks before the level's first terrain, when no such thread has the world yet.
        synchronized (this) {
            if (mcc$worldCapsAsked) return mcc$worldCaps;
            mcc$worldCapsGathering = true;
            try {
                var storage = org.kylebeep.legacyconnector.v1_12_2.bridge.WorldCapabilities1122.storage(mcc$full());
                var caps = org.kylebeep.legacyconnector.v1_12_2.bridge.WorldCapabilities1122.live(storage);
                if (caps != null) return mcc$worldCaps = caps;
                caps = org.kylebeep.legacyconnector.v1_12_2.bridge.WorldCapabilities1122.gather(this);
                mcc$worldCaps = caps; // before the saved data is read, as in Forge
                org.kylebeep.legacyconnector.v1_12_2.bridge.WorldCapabilities1122.restore(storage, caps);
                return caps;
            } finally {
                mcc$worldCapsGathering = false;
                mcc$worldCapsAsked = true;
            }
        }
    }

    /** Forge: gathers the world's capabilities. The layer calls it when a level loads, before {@code WorldEvent.Load}; a question asked earlier does it too. */
    protected void initCapabilities() {
        mcc$capsOwner().mcc$worldCaps();
    }

    public final void mcc$initCapabilities() {
        initCapabilities();
    }

    /**
     * Asks something while the world is still being made. {@code WorldClient}'s constructor worked out the sky's darkness and the weather before it gathered the
     * world's capabilities, so a provider that looks for its mod's data then finds none. Once they were gathered they are there as always.
     */
    public final <T> T mcc$beforeCapabilities(java.util.function.Supplier<T> question) {
        World owner = mcc$capsOwner();
        if (owner.mcc$worldCapsAsked || Thread.holdsLock(owner) && owner.mcc$worldCapsGathering) return question.get();
        var before = MCC_BEFORE_WORLD_CAPS.get();
        if (before == null) {
            before = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
            MCC_BEFORE_WORLD_CAPS.set(before);
        }
        if (!before.add(owner)) return question.get();
        try {
            return question.get();
        } finally {
            before.remove(owner);
            if (before.isEmpty()) MCC_BEFORE_WORLD_CAPS.remove();
        }
    }

    public boolean hasCapability(legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.Capability<?> capability, EnumFacing facing) {
        World owner = mcc$capsOwner();
        if (owner != this) return owner.hasCapability(capability, facing);
        var caps = mcc$worldCaps();
        return caps != null && caps.hasCapability(capability, facing);
    }

    public <T> T getCapability(legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.Capability<T> capability, EnumFacing facing) {
        World owner = mcc$capsOwner();
        if (owner != this) return owner.getCapability(capability, facing);
        var caps = mcc$worldCaps();
        return caps == null ? null : caps.getCapability(capability, facing);
    }

    // ------------------------------------------------------------------ the server loop (run by the modern game)

    public World init() {
        return this;
    }

    public void initialize(WorldSettings settings) {
    }

    public void tick() {
    }

    public boolean tickUpdates(boolean runAllPending) {
        return false;
    }

    public void checkSessionLock() {
    }

    public void sendQuittingDisconnectingPacket() {
    }

    public void setInitialSpawnLocation() {
    }

    /** Whether monsters and animals spawn in this world (the server sets both again when the difficulty changes, as in 1.12); the provider decides, as in Forge. */
    public void setAllowedSpawnTypes(boolean hostile, boolean peaceful) {
        WorldProvider p = mcc$get$provider(this);
        if (p != null) p.setAllowedSpawnTypes(hostile, peaceful);
        else mcc$applySpawnTypes(hostile, peaceful);
    }

    public void mcc$applySpawnTypes(boolean hostile, boolean peaceful) {
        mcc$spawnsHostile = hostile;
        mcc$spawnsPeaceful = peaceful;
        if (mcc$liveLevel() instanceof ServerLevel sl) sl.setSpawnSettings(hostile, peaceful);
    }

    private static final org.kylebeep.legacyconnector.v1_12_2.entity.ModernField1122 MCC$SPAWN_ENEMIES =
            new org.kylebeep.legacyconnector.v1_12_2.entity.ModernField1122(net.minecraft.server.level.ServerChunkCache.class, "spawnEnemies");
    private static final org.kylebeep.legacyconnector.v1_12_2.entity.ModernField1122 MCC$SPAWN_FRIENDLIES =
            new org.kylebeep.legacyconnector.v1_12_2.entity.ModernField1122(net.minecraft.server.level.ServerChunkCache.class, "spawnFriendlies");
    /** The switches of a world without a server level (both on in a new world, as in 1.12). */
    private boolean mcc$spawnsHostile = true;
    private boolean mcc$spawnsPeaceful = true;

    /** Whether monsters spawn: the server level's own switch; a client's world says whether the game is not on peaceful, as 1.12 set it each tick. */
    public static boolean mcc$get$spawnHostileMobs(World w) {
        if (w.mcc$levelObject() instanceof ServerLevel s) return MCC$SPAWN_ENEMIES.getBoolean(s.getChunkSource());
        return w.mcc$full() != null ? w.mcc$full().getDifficulty() != net.minecraft.world.Difficulty.PEACEFUL : w.mcc$spawnsHostile;
    }

    public static void mcc$set$spawnHostileMobs(World w, boolean value) {
        w.mcc$spawnsHostile = value;
        if (w.mcc$levelObject() instanceof ServerLevel s) MCC$SPAWN_ENEMIES.setBoolean(s.getChunkSource(), value);
    }

    /** Whether animals spawn (always on a client, as 1.12 set it each tick). */
    public static boolean mcc$get$spawnPeacefulMobs(World w) {
        if (w.mcc$levelObject() instanceof ServerLevel s) return MCC$SPAWN_FRIENDLIES.getBoolean(s.getChunkSource());
        return w.mcc$full() != null || w.mcc$spawnsPeaceful;
    }

    public static void mcc$set$spawnPeacefulMobs(World w, boolean value) {
        w.mcc$spawnsPeaceful = value;
        if (w.mcc$levelObject() instanceof ServerLevel s) MCC$SPAWN_FRIENDLIES.setBoolean(s.getChunkSource(), value);
    }

    /** Counts the sleeping players again (a mod put one to sleep or woke one itself). */
    public void updateAllPlayersSleepingFlag() {
        if (mcc$liveLevel() instanceof ServerLevel sl && sl.getServer().isSameThread()) sl.updateSleepingPlayerList();
    }

    public String getDebugLoadedEntities() {
        return "All: " + mcc$get$loadedEntityList(this).size();
    }

    public List<Entity> getLoadedEntityList() {
        return mcc$get$loadedEntityList(this);
    }

    public legacyconnector.v1_12_2.net.minecraft.crash.CrashReportCategory addWorldInfoToCrashReport(legacyconnector.v1_12_2.net.minecraft.crash.CrashReport report) {
        return report.makeCategoryDepth("Affected level", 1);
    }

    // ------------------------------------------------------------------ area W: listeners, particles, ray traces

    /** The registered {@link IWorldEventListener}s (a snapshot: listeners may remove themselves while called). */
    public List<IWorldEventListener> mcc$listeners() {
        if (eventListeners.isEmpty()) return java.util.Collections.emptyList();
        List<IWorldEventListener> out = new ArrayList<>();
        synchronized (eventListeners) {
            for (Object o : eventListeners) if (o instanceof IWorldEventListener l) out.add(l);
        }
        return out;
    }

    /** How deep this thread is in telling the listeners of an event this world plays itself ({@link #mcc$dispatch}). */
    private static final ThreadLocal<int[]> MCC_DISPATCH = ThreadLocal.withInitial(() -> new int[1]);

    /**
     * Tells every listener of an event (a level event, a global sound, a particle) the world plays itself on the modern level. 1.12's
     * RenderGlobal played them as one of the listeners; the shim's {@code RenderGlobal} is none, and a listener that hands the event on to
     * it (Dynamic Trees wraps the renderer that way) must not play it a second time: it asks {@link #mcc$dispatching}.
     */
    private void mcc$dispatch(java.util.function.Consumer<IWorldEventListener> event) {
        var listeners = mcc$listeners();
        if (listeners.isEmpty()) return;
        int[] depth = MCC_DISPATCH.get();
        depth[0]++;
        try {
            for (IWorldEventListener l : listeners) event.accept(l);
        } finally {
            depth[0]--;
        }
    }

    /** Tells the listeners of something the game did; one that fails does not end what the game is doing. */
    public void mcc$tellGame(java.util.function.Consumer<IWorldEventListener> event) {
        mcc$dispatch(l -> {
            try {
                event.accept(l);
            } catch (RuntimeException | LinkageError e) {
                org.kylebeep.legacyconnector.core.degraded.Ledgers.swallowed("1.12.2 IWorldEventListener", l, e);
            }
        });
    }

    /** The world worked out the light of these blocks anew; the game redraws them itself. */
    public void mcc$lightSet(Iterable<BlockPos> positions) {
        mcc$dispatch(l -> {
            for (BlockPos pos : positions) l.notifyLightSet(pos);
        });
    }

    /** Whether this thread is telling listeners of an event a world already plays (see {@link #mcc$dispatch}). */
    public static boolean mcc$dispatching() {
        return MCC_DISPATCH.get()[0] > 0;
    }

    public void addEventListener(IWorldEventListener listener) {
        if (listener == null) return;
        mcc$anyListener = true;
        org.kylebeep.legacyconnector.v1_12_2.client.LightSets1122.listening = true;
        org.kylebeep.legacyconnector.core.BlockChangeTells.listen(MCC_BLOCK_CHANGES);
        org.kylebeep.legacyconnector.core.LevelTells.listen(org.kylebeep.legacyconnector.v1_12_2.entity.LevelTells1122.LISTENERS);
        synchronized (eventListeners) {
            eventListeners.add(listener);
        }
    }

    /** 1.12.2's {@code markAndNotifyBlock}: a change with flag 2 is told to every listener. */
    private static final org.kylebeep.legacyconnector.core.BlockChangeTells.Teller MCC_BLOCK_CHANGES = (level, pos, before, after, flags) -> {
        World world = org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap((net.minecraft.world.level.LevelAccessor) level);
        if (world == null || world.eventListeners.isEmpty()) return;
        BlockPos at = BlockPos.mcc$of(pos).toImmutable();
        IBlockState old = mcc$stateOf(before), now = mcc$stateOf(after);
        world.mcc$dispatch(l -> {
            try {
                l.notifyBlockUpdate(world, at, old, now, flags);
            } catch (RuntimeException | LinkageError e) {
                org.kylebeep.legacyconnector.core.degraded.Ledgers.swallowed("1.12.2 IWorldEventListener", l, e);
            }
        });
    };

    private static IBlockState mcc$stateOf(BlockState state) {
        IBlockState legacy = StatesBridge1122.toLegacy(state);
        return legacy != null ? legacy : org.kylebeep.legacyconnector.v1_12_2.bridge.Vanilla1122.airState();
    }

    public void removeEventListener(IWorldEventListener listener) {
        synchronized (eventListeners) {
            eventListeners.remove(listener);
        }
    }

    /**
     * A particle effect. As in 1.12 it is only drawn by a client world (a server world's call reaches its listeners and nothing
     * else; servers send particles with {@code WorldServer.spawnParticle(type, x, y, z, count, ...)}).
     */
    public void spawnParticle(legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes type, double x, double y, double z, double xSpeed, double ySpeed,
            double zSpeed, int... parameters) {
        mcc$particle(type, type != null && type.getShouldIgnoreRange(), false, x, y, z, xSpeed, ySpeed, zSpeed, parameters);
    }

    public void spawnParticle(legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes type, boolean ignoreRange, double x, double y, double z, double xSpeed,
            double ySpeed, double zSpeed, int... parameters) {
        mcc$particle(type, type != null && type.getShouldIgnoreRange() || ignoreRange, false, x, y, z, xSpeed, ySpeed, zSpeed, parameters);
    }

    /** The particle of a number, told to every listener (private in 1.12.2; mods open it). */
    public void spawnParticle(int id, boolean ignoreRange, double x, double y, double z, double xSpeed, double ySpeed, double zSpeed, int... parameters) {
        mcc$particle(legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes.getParticleFromId(id), ignoreRange, false, x, y, z, xSpeed, ySpeed, zSpeed,
                parameters);
    }

    public void spawnAlwaysVisibleParticle(int id, double x, double y, double z, double xSpeed, double ySpeed, double zSpeed, int... parameters) {
        mcc$particle(legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes.getParticleFromId(id), false, true, x, y, z, xSpeed, ySpeed, zSpeed,
                parameters);
    }

    private void mcc$particle(legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes type, boolean ignoreRange, boolean always, double x, double y,
            double z, double xSpeed, double ySpeed, double zSpeed, int... parameters) {
        if (type == null) return;
        // renderers that spawn particles while they draw run a second time in Iris's shadow pass (client only: the flag is global)
        if (isRemote && org.kylebeep.legacyconnector.compat.IrisState.compatShadowPass()) return;
        mcc$dispatch(l -> {
            if (always) l.spawnParticle(type.getParticleID(), ignoreRange, true, x, y, z, xSpeed, ySpeed, zSpeed, parameters);
            else l.spawnParticle(type.getParticleID(), ignoreRange, x, y, z, xSpeed, ySpeed, zSpeed, parameters);
        });
        // coremod hook site (no-op unless listed): the tail of 1.12.2's ServerWorldEventHandler.spawnParticle, the server world's own listener
        if (!always && !isRemote) org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesModern1122b.serverParticle(this, type.getParticleID(), ignoreRange, x, y, z,
                xSpeed, ySpeed, zSpeed, parameters);
        Level live = mcc$liveLevel();
        if (live == null || !live.isClientSide()) return;
        try {
            var options = type.mcc$modern(xSpeed, ySpeed, zSpeed, parameters == null ? new int[0] : parameters);
            if (options == null) return;
            boolean color = type.mcc$speedIsColor();
            double vx = color ? 0 : xSpeed, vy = color ? 0 : ySpeed, vz = color ? 0 : zSpeed;
            if (always) live.addAlwaysVisibleParticle(options, ignoreRange, x, y, z, vx, vy, vz);
            else live.addParticle(options, ignoreRange, x, y, z, vx, vy, vz);
        } catch (RuntimeException | LinkageError e) {
            // a particle the modern game cannot build (unknown block state): nothing is drawn
        }
    }

    public legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult rayTraceBlocks(Vec3d start, Vec3d end) {
        return rayTraceBlocks(start, end, false, false, false);
    }

    public legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult rayTraceBlocks(Vec3d start, Vec3d end, boolean stopOnLiquid) {
        return rayTraceBlocks(start, end, stopOnLiquid, false, false);
    }

    /**
     * The first block a line hits. {@code stopOnLiquid} also hits still liquid (1.12 stopped on source blocks only);
     * {@code ignoreBlockWithoutBoundingBox} skips blocks without a collision box; the others are hit at their selection outline. With
     * {@code returnLastUncollidableBlock} a miss reports the end of the line as a MISS result, else a miss is null.
     */
    public legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult rayTraceBlocks(Vec3d start, Vec3d end, boolean stopOnLiquid,
            boolean ignoreBlockWithoutBoundingBox, boolean returnLastUncollidableBlock) {
        if (start == null || end == null) return null;
        if (acc() == null) return org.kylebeep.legacyconnector.v1_12_2.bridge.OwnWorldTrace1122.trace(this, start, end, stopOnLiquid, ignoreBlockWithoutBoundingBox, returnLastUncollidableBlock);
        if (Double.isNaN(start.x) || Double.isNaN(start.y) || Double.isNaN(start.z) || Double.isNaN(end.x) || Double.isNaN(end.y) || Double.isNaN(end.z)) {
            return null;
        }
        var fluid = stopOnLiquid ? net.minecraft.world.level.ClipContext.Fluid.SOURCE_ONLY : net.minecraft.world.level.ClipContext.Fluid.NONE;
        var trace = new org.kylebeep.legacyconnector.v1_12_2.adapter.RayContext1122(this, acc() instanceof net.minecraft.world.level.Level l ? l : null,
                start.mcc$modern(), end.mcc$modern());
        var context = ignoreBlockWithoutBoundingBox ? new org.kylebeep.legacyconnector.core.BodiedClip(start.mcc$modern(), end.mcc$modern(), fluid, trace)
                : new net.minecraft.world.level.ClipContext(start.mcc$modern(), end.mcc$modern(), net.minecraft.world.level.ClipContext.Block.OUTLINE, fluid, trace);
        net.minecraft.world.phys.BlockHitResult hit;
        try {
            hit = acc().clip(context);
        } catch (RuntimeException e) {
            return null;
        }
        Vec3d at = new Vec3d(hit.getLocation().x, hit.getLocation().y, hit.getLocation().z);
        EnumFacing side = EnumFacing.byIndex(hit.getDirection().get3DDataValue());
        BlockPos pos = new BlockPos(hit.getBlockPos().getX(), hit.getBlockPos().getY(), hit.getBlockPos().getZ());
        if (hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS) {
            return returnLastUncollidableBlock
                    ? new legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult(legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult.Type.MISS, at, side, pos)
                    : null;
        }
        // 1.12 asked each block's collisionRayTrace: a block with a ray tracer of its own (Thermal Dynamics' ducts pick their arms, servos and covers
        // through it) hands back its own hit with the sub-hit index its code reads afterwards; the ray went on where it answered null
        var own = trace.at(hit.getBlockPos());
        if (own != null) return own;
        return new legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult(at, side, pos);
    }

    /** Not read any more (RayContext1122 keeps its own state). It stays because the build widens it, so mods can link to it. */
    private static final ThreadLocal<Boolean> OWN_RAY_TRACE = ThreadLocal.withInitial(() -> Boolean.FALSE);

    /** The server's loot tables (one manager for all worlds, as in 1.12); null on a client or detached world. */
    public legacyconnector.v1_12_2.net.minecraft.world.storage.loot.LootTableManager getLootTableManager() {
        return mcc$full() == null || mcc$full().getServer() == null ? null
                : legacyconnector.v1_12_2.net.minecraft.world.storage.loot.LootTableManager.mcc$of(mcc$full().getServer());
    }

    /** The world's scoreboard (area F; the server's on a server, the client's on a client). */
    public legacyconnector.v1_12_2.net.minecraft.scoreboard.Scoreboard getScoreboard() {
        return mcc$get$worldScoreboard(this);
    }

    // ------------------------------------------------------------------ villages (area E, 1.12.2)

    @Deprecated
    public legacyconnector.v1_12_2.net.minecraft.village.VillageCollection villageCollection;
    private volatile legacyconnector.v1_12_2.net.minecraft.village.VillageCollection mcc$villages;

    /** The world's villages (the modern villages found through their meeting points). */
    public legacyconnector.v1_12_2.net.minecraft.village.VillageCollection getVillageCollection() {
        var known = mcc$villages;
        if (known != null) return known;
        var villages = mcc$loadVillages();
        // another thread is given empty ones: kept, they would hide the saved ones for as long as this world lives
        if (mcc$ownThread()) mcc$villages = villages;
        return villages;
    }

    /** The world's villages as saved with it, or new ones that will be; a client keeps its own in memory. */
    private legacyconnector.v1_12_2.net.minecraft.village.VillageCollection mcc$loadVillages() {
        if (mcc$full() instanceof ServerLevel s && s.getServer().isSameThread()) {
            var storage = getPerWorldStorage();
            String name = legacyconnector.v1_12_2.net.minecraft.village.VillageCollection.fileNameForProvider(mcc$get$provider(this));
            if (storage.getOrLoadData(legacyconnector.v1_12_2.net.minecraft.village.VillageCollection.class, name) instanceof legacyconnector.v1_12_2.net.minecraft.village.VillageCollection saved) {
                saved.setWorldsForAll(this);
                return saved;
            }
            var villages = new legacyconnector.v1_12_2.net.minecraft.village.VillageCollection(this);
            storage.setData(name, villages);
            return villages;
        }
        return new legacyconnector.v1_12_2.net.minecraft.village.VillageCollection(this);
    }

    /** One tick of the world's villages, once something asked for them. */
    public void mcc$tickVillages() {
        if (mcc$villages != null) mcc$villages.tick();
    }

    public static legacyconnector.v1_12_2.net.minecraft.village.VillageCollection mcc$get$villageCollection(World w) {
        return w.getVillageCollection();
    }

    public static void mcc$set$villageCollection(World w, legacyconnector.v1_12_2.net.minecraft.village.VillageCollection v) {
        if (v != null) {
            v.setWorldsForAll(w);
            w.mcc$villages = v;
        }
    }

    /** The client's world sends it; the server's refuses, as in 1.12.2. */
    public void sendPacketToServer(legacyconnector.v1_12_2.net.minecraft.network.Packet<?> packet) {
        var live = mcc$liveLevel();
        var modern = packet == null ? null : packet.mcc$modern();
        if (live != null && modern != null) live.sendPacketToServer(modern);
    }

    public Chunk getChunkFromBlockCoords(BlockPos pos) {
        return getChunk(pos);
    }

    public Chunk getChunkFromChunkCoords(int chunkX, int chunkZ) {
        return getChunk(chunkX, chunkZ);
    }

    /** Whether the block at the position is water (Forge). */
    public boolean isWater(BlockPos pos) {
        // as blocks are read: Forge's method asked getBlockState too
        return acc() != null && mcc$state(modern(pos)).getFluidState().is(net.minecraft.tags.FluidTags.WATER);
    }

    /** The scheduled block ticks of a chunk (removed from the schedule when {@code remove}), as legacy tick entries. */
    public List<NextTickListEntry> getPendingBlockUpdates(Chunk chunk, boolean remove) {
        if (chunk == null) return null;
        int x = chunk.x << 4, z = chunk.z << 4;
        return getPendingBlockUpdates(new legacyconnector.v1_12_2.net.minecraft.world.gen.structure.StructureBoundingBox(x, 0, z, x + 16, 256, z + 16), remove);
    }

    public List<NextTickListEntry> getPendingBlockUpdates(legacyconnector.v1_12_2.net.minecraft.world.gen.structure.StructureBoundingBox box, boolean remove) {
        if (!(mcc$liveLevel() instanceof ServerLevel s) || box == null) return null;
        var area = net.minecraft.world.level.levelgen.structure.BoundingBox.fromCorners(new net.minecraft.core.Vec3i(box.minX, box.minY, box.minZ),
                new net.minecraft.core.Vec3i(box.maxX - 1, box.maxY - 1, box.maxZ - 1));
        List<NextTickListEntry> out = new ArrayList<>();
        long now = s.getGameTime();
        try {
            var field = net.minecraft.world.ticks.LevelTicks.class.getDeclaredField("allContainers");
            field.setAccessible(true);
            @SuppressWarnings("unchecked")
            var containers = (it.unimi.dsi.fastutil.longs.Long2ObjectMap<net.minecraft.world.ticks.LevelChunkTicks<net.minecraft.world.level.block.Block>>) field.get(s.getBlockTicks());
            for (var e : containers.long2ObjectEntrySet()) {
                var cp = new net.minecraft.world.level.ChunkPos(e.getLongKey());
                if (cp.getMaxBlockX() < box.minX || cp.getMinBlockX() >= box.maxX || cp.getMaxBlockZ() < box.minZ || cp.getMinBlockZ() >= box.maxZ) continue;
                var ticks = e.getValue();
                List<net.minecraft.world.ticks.ScheduledTick<net.minecraft.world.level.block.Block>> matched = new ArrayList<>();
                ticks.getAll().forEach(t -> {
                    if (area.isInside(t.pos())) matched.add(t);
                });
                for (var t : matched) {
                    var legacyBlock = StatesBridge1122.legacyBlock(t.type().defaultBlockState());
                    NextTickListEntry entry = new NextTickListEntry(BlockPos.mcc$of(t.pos()), legacyBlock);
                    entry.setScheduledTime(t.triggerTick());
                    entry.setPriority(t.priority().getValue());
                    out.add(entry);
                }
                if (remove && !matched.isEmpty()) ticks.removeIf(t -> area.isInside(t.pos()));
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            return out;
        }
        return out;
    }

    /** Phantom: scheduled block updates run at once instead of after their delay. World generation sets it, so in a generation step it is the step's own. */
    @Deprecated
    public boolean scheduledUpdatesAreImmediate;
    private boolean mcc$immediateUpdates;

    public static boolean mcc$get$scheduledUpdatesAreImmediate(World w) {
        var step = org.kylebeep.legacyconnector.core.worldgen.StepRandom.switches();
        return step != null ? step.immediateUpdates : w.mcc$immediateUpdates;
    }

    public static void mcc$set$scheduledUpdatesAreImmediate(World w, boolean value) {
        var step = org.kylebeep.legacyconnector.core.worldgen.StepRandom.switches();
        if (step != null) step.immediateUpdates = value;
        else w.mcc$immediateUpdates = value;
    }

    // ---- gap batch: members mods reach that only linked to a placeholder (kept together at the end)

    /** The provider decides; its own answer is {@link #calculateInitialWeatherBody}, the strengths of the saved weather. */
    public void calculateInitialWeather() {
        mcc$get$provider(this).calculateInitialWeather();
    }

    /** Phantom: redirected to {@code mcc$get$unloadedEntityList}: entities a mod adds are taken out of the world. */
    @Deprecated
    public List<Entity> unloadedEntityList;

    public static List<Entity> mcc$get$unloadedEntityList(World w) {
        if (w.mcc$ownChunks != null) return w.mcc$ownUnloaded();
        return new ArrayList<>() {
            @Override
            public boolean add(Entity entity) {
                if (entity != null) w.removeEntity(entity);
                return entity != null;
            }

            @Override
            public boolean addAll(java.util.Collection<? extends Entity> entities) {
                for (Entity e : entities) add(e);
                return !entities.isEmpty();
            }
        };
    }

    /** Phantom: redirected to {@link #mcc$get$tileEntitiesToBeRemoved}: the tile entities to drop after this tick. */
    @Deprecated
    public List<TileEntity> tileEntitiesToBeRemoved;
    private List<TileEntity> mcc$removals;

    public static List<TileEntity> mcc$get$tileEntitiesToBeRemoved(World w) {
        if (w.mcc$removals == null) w.mcc$removals = new ArrayList<>();
        return w.mcc$removals;
    }

    // ------------------------------------------------------------------ 1.8 forms

    /** 1.8, client only: a sound by its name. */
    public void playSound(double x, double y, double z, String name, float volume, float pitch, boolean distanceDelay) {
        SoundEvent sound = org.kylebeep.legacyconnector.v1_8_9.bridge.Redirects189.sound(name);
        if (sound != null) playSound(x, y, z, sound, SoundCategory.BLOCKS, volume, pitch, distanceDelay);
    }

    /** 1.8: a sound by its name at the player, for everyone near but the player: the server sends it, a client plays nothing. The loader's event comes from the game's own call. */
    public void playSoundToNearExcept(EntityPlayer player, String name, float volume, float pitch) {
        if (mcc$full() != null && mcc$full().isClientSide()) return;
        SoundEvent sound = org.kylebeep.legacyconnector.v1_8_9.bridge.Redirects189.sound(name);
        if (sound != null) playSound(player, player.mcc$x(), player.mcc$y(), player.mcc$z(), sound, player.getSoundCategory(), volume, pitch);
    }

    /** 1.8: whether the block there has a solid top face. */
    public static boolean doesBlockHaveSolidTopSurface(IBlockAccess access, BlockPos pos) {
        var state = access.getBlockState(pos);
        return state.getBlock().isSideSolid(state, access, pos, legacyconnector.v1_12_2.net.minecraft.util.EnumFacing.UP);
    }

    public EntityPlayer getClosestPlayer(double x, double y, double z, double distance) {
        return getClosestPlayer(x, y, z, distance, false);
    }

    public void notifyNeighborsRespectDebug(BlockPos pos, Block blockType) {
        notifyNeighborsRespectDebug(pos, blockType, true);
    }

    /** 1.8: whether the box reaches below the surface of that liquid. */
    public boolean isAABBInMaterial(AxisAlignedBB bb, Material material) {
        for (BlockPos pos : BlockPos.getAllInBox(new BlockPos(bb.minX, bb.minY, bb.minZ), new BlockPos(Math.ceil(bb.maxX) - 1, Math.ceil(bb.maxY) - 1, Math.ceil(bb.maxZ) - 1))) {
            IBlockState state = getBlockState(pos);
            if (state.getMaterial() != material) continue;
            int level = state.getBlock().getMetaFromState(state);
            double surface = pos.getY() + 1 - (level < 8 ? level / 8.0 : 0.0);
            if (surface >= bb.minY) return true;
        }
        return false;
    }
}
