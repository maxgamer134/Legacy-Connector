package legacyconnector.v1_7_10.net.minecraft.world;

import java.util.ArrayList;
import org.kylebeep.legacyconnector.util.Declared;
import org.kylebeep.legacyconnector.v1_7_10.bridge.BlockAccessView;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.WeakHashMap;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB;
import legacyconnector.v1_7_10.net.minecraft.util.ChunkCoordinates;
import legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.SignalGetter;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;
import org.kylebeep.legacyconnector.v1_7_10.bridge.GenerationReads;
import org.kylebeep.legacyconnector.v1_7_10.bridge.SoundBridge;
import org.kylebeep.legacyconnector.v1_7_10.bridge.TileEntityBridge;

/**
 * The 1.7.10 World API as a view over a modern {@link LevelAccessor}: a live {@link Level} during gameplay, or a
 * {@code WorldGenRegion} while legacy world generators run. Coordinates are absolute in both versions, so legacy
 * code keeps working even though worlds now span y=-64..319.
 */
public class World implements IBlockAccess, org.kylebeep.legacyconnector.core.StoppedServerViews.View {
    private static final Map<LevelAccessor, World> VIEWS = Collections.synchronizedMap(new WeakHashMap<>());

    public final boolean isRemote;
    /** Phantom: redirected to {@link #mcc$get$difficultySetting}. */
    @Deprecated
    public EnumDifficulty difficultySetting;
    public Random rand = new Random();
    public final legacyconnector.v1_7_10.net.minecraft.profiler.Profiler theProfiler = legacyconnector.v1_7_10.net.minecraft.profiler.Profiler.INSTANCE;
    /** Phantom: redirected to {@link #mcc$get$provider} (created on first use: mod providers need a usable world). */
    @Deprecated
    public WorldProvider provider;
    private volatile WorldProvider mcc$provider;
    /** Phantom: redirected to {@link #mcc$get$scheduledUpdatesAreImmediate}. */
    @Deprecated
    public boolean scheduledUpdatesAreImmediate;
    private boolean mcc$immediateUpdates;
    /** Forge: how far an entity's box may reach past its chunk; collision and selection searches widen by it. */
    public static double MAX_ENTITY_RADIUS = 2.0D;
    /** The list collision searches fill (mods' hooks reuse it, as vanilla's own search did). */
    public java.util.ArrayList collidingBoundingBoxes = new java.util.ArrayList();
    /** Phantom: redirected to {@link #mcc$get$playerEntities}. */
    @Deprecated
    public List playerEntities;
    /** Phantom: redirected to {@link #mcc$get$loadedEntityList}. */
    @Deprecated
    public List loadedEntityList;
    /** Phantom: redirected to {@link #mcc$get$loadedTileEntityList}. */
    @Deprecated
    public List loadedTileEntityList;

    /** The save handler a mod gave this world: by its own constructor call or by a write to {@link #saveHandler}. */
    private legacyconnector.v1_7_10.net.minecraft.world.storage.ISaveHandler mcc$givenSaveHandler;
    /** Phantom: redirected to {@link #mcc$get$saveHandler} and {@link #mcc$set$saveHandler}. */
    @Deprecated
    public legacyconnector.v1_7_10.net.minecraft.world.storage.ISaveHandler saveHandler;

    /** Phantom: redirected to {@link #mcc$get$mapStorage}. Global (overworld) saved data. */
    @Deprecated
    public legacyconnector.v1_7_10.net.minecraft.world.storage.MapStorage mapStorage;
    /** Phantom: redirected to {@link #mcc$get$perWorldStorage}. Saved data of this dimension. */
    @Deprecated
    public legacyconnector.v1_7_10.net.minecraft.world.storage.MapStorage perWorldStorage;

    private static final Map<Object, legacyconnector.v1_7_10.net.minecraft.world.storage.MapStorage> STORAGES =
            Collections.synchronizedMap(new WeakHashMap<>());
    private static final legacyconnector.v1_7_10.net.minecraft.world.storage.MapStorage CLIENT_STORAGE =
            new legacyconnector.v1_7_10.net.minecraft.world.storage.MapStorage((net.minecraft.world.level.storage.DimensionDataStorage) null);

    static {
        org.kylebeep.legacyconnector.core.WorldStateReset.onClientLogout(CLIENT_STORAGE::mcc$forget);
    }

    private static legacyconnector.v1_7_10.net.minecraft.world.storage.MapStorage storage(ServerLevel level) {
        if (level == null) return CLIENT_STORAGE;
        return mcc$storage(level.getDataStorage());
    }

    public static legacyconnector.v1_7_10.net.minecraft.world.storage.MapStorage mcc$storage(net.minecraft.world.level.storage.DimensionDataStorage data) {
        return org.kylebeep.legacyconnector.core.LevelReleases.view(STORAGES, (Object) data, d -> new legacyconnector.v1_7_10.net.minecraft.world.storage.MapStorage(data));
    }

    public static legacyconnector.v1_7_10.net.minecraft.world.storage.MapStorage mcc$get$mapStorage(World w) {
        return storage(w.mcc$homeLevel() instanceof ServerLevel s ? s.getServer().overworld() : null);
    }

    public static legacyconnector.v1_7_10.net.minecraft.world.storage.MapStorage mcc$get$perWorldStorage(World w) {
        return storage(w.mcc$homeLevel() instanceof ServerLevel s ? s : null);
    }

    public WorldSavedData loadItemData(Class<?> type, String name) {
        WorldSavedData found = mcc$get$mapStorage(this).loadData(type, name);
        return found != null ? found : mcc$clientMap(type, name);
    }

    /** On the client: the game's map of that name, which 1.7.10 kept in the same store; null when the server has not sent it. */
    private WorldSavedData mcc$clientMap(Class<?> type, String name) {
        int number = type.isAssignableFrom(legacyconnector.v1_7_10.net.minecraft.world.storage.MapData.class) ? org.kylebeep.legacyconnector.core.StoredMaps.number(name) : -1;
        return number >= 0 && mcc$fullLevel() instanceof Level level && level.isClientSide()
                ? legacyconnector.v1_7_10.net.minecraft.item.ItemMap.mcc$view(number, level.getMapData(new net.minecraft.world.level.saveddata.maps.MapId(number))) : null;
    }

    public void setItemData(String name, WorldSavedData data) {
        mcc$get$mapStorage(this).setData(name, data);
    }

    public int getUniqueDataId(String key) {
        return mcc$get$mapStorage(this).getUniqueDataId(key);
    }

    private final org.kylebeep.legacyconnector.core.worldgen.RegionRef mcc$level;

    protected World(LevelAccessor level) {
        this.mcc$level = level == null ? null : new org.kylebeep.legacyconnector.core.worldgen.RegionRef(level, this);
        this.isRemote = level != null && level.isClientSide();
        org.kylebeep.legacyconnector.core.StoppedServerViews.track(this, level);
    }

    /** The server has stopped: what a mod still keeps of this world must not keep the server (see StoppedServerViews). */
    @Override
    public void mcc$letGo() {
        if (mcc$level != null) mcc$level.letGo();
        mcc$reads = null;
        mcc$villages = null;
        mcc$siege = null;
        mcc$entityList = null;
        if (mcc$entityView != null) mcc$entityView.letGo();
        if (mcc$playerView != null) mcc$playerView.letGo();
        mcc$entityView = null;
        mcc$playerView = null;
        mcc$tileList = null;
        mcc$chunkManager = null;
        mcc$lastView = null;
        mcc$chunkProvider = null;
        mcc$weatherEffects = null;
    }

    @Override
    public LevelAccessor mcc$standsOn() {
        return mcc$level == null ? null : mcc$level.get();
    }

    /** A world a mod builds itself (a fake world for rendering or simulation): it has no level behind it, so every query sees empty space. */
    public World(legacyconnector.v1_7_10.net.minecraft.world.storage.ISaveHandler saveHandler, String name, WorldSettings settings, WorldProvider provider,
            legacyconnector.v1_7_10.net.minecraft.profiler.Profiler profiler) {
        this((LevelAccessor) null);
        this.mcc$givenSaveHandler = saveHandler;
        var saved = saveHandler == null ? null : saveHandler.loadWorldInfo();
        if (saved != null) {
            // 1.7.10: the info the handler has comes before one made of the settings, under the new name
            saved.setWorldName(name);
            this.worldInfo = saved;
        }
        mcc$own(name, settings, provider);
        finishSetup(); // this constructor makes the chunk provider; the other one, of the client's worlds, leaves it to the subclass
    }

    /** 1.7.10's, of a world a mod builds itself: the provider its class answers ({@link #createChunkProvider}) keeps the chunks from here on. */
    protected void finishSetup() {
        if (mcc$level != null) return;
        try {
            mcc$set$chunkProvider(this, createChunkProvider());
        } catch (RuntimeException | LinkageError e) {
            // the world itself stays usable, with no chunks: every block reads as air
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/World").warn("{} could not make its chunk provider", getClass().getName(), e);
        }
    }

    /** The provider of the world's chunks. Asked only of a world with no level of the game behind it; a level's chunks are the game's. */
    protected legacyconnector.v1_7_10.net.minecraft.world.chunk.IChunkProvider createChunkProvider() {
        return mcc$levelProvider();
    }

    /** Phantom: redirected to {@link #mcc$get$chunkProvider}. */
    @Deprecated
    protected legacyconnector.v1_7_10.net.minecraft.world.chunk.IChunkProvider chunkProvider;

    /** What a mod's own world got as its provider, by {@link #createChunkProvider} or by a write to the field. */
    private legacyconnector.v1_7_10.net.minecraft.world.chunk.IChunkProvider mcc$givenProvider;
    /** The same where it is a mod's own and so keeps the blocks; null for one of the layer's, which only looks at a level. */
    private legacyconnector.v1_7_10.net.minecraft.world.chunk.IChunkProvider mcc$ownChunks;

    public static legacyconnector.v1_7_10.net.minecraft.world.chunk.IChunkProvider mcc$get$chunkProvider(World w) {
        return w.getChunkProvider();
    }

    /** Counts for a world of a mod's own; the provider of a level of the game stays. */
    public static void mcc$set$chunkProvider(World w, legacyconnector.v1_7_10.net.minecraft.world.chunk.IChunkProvider provider) {
        if (w.mcc$level != null) return;
        w.mcc$givenProvider = provider;
        w.mcc$ownChunks = provider == null || provider.getClass().getName().startsWith("legacyconnector.") ? null : provider;
    }

    /** Whether a mod made this world itself: no level of the game is behind it. */
    public final boolean mcc$ownWorld() {
        return mcc$level == null;
    }


    protected World(legacyconnector.v1_7_10.net.minecraft.world.storage.ISaveHandler saveHandler, String name, WorldProvider provider, WorldSettings settings,
            legacyconnector.v1_7_10.net.minecraft.profiler.Profiler profiler) {
        this((LevelAccessor) null);
        this.mcc$givenSaveHandler = saveHandler;
        mcc$own(name, settings, provider);
    }

    /** A view of a loaded level with a provider of the caller's choice (a mod's proxy of a server world). */
    protected World(LevelAccessor level, WorldProvider provider) {
        this(level);
        this.mcc$provider = provider;
    }

    /**
     * What a world a mod builds itself has of its own: the info made of its settings and name, and the provider it was given.
     *
     * <p>The original also registered the provider with the new world. Here that is done for a provider that belongs to no world yet; mods also pass the
     * provider of the real world they imitate, and registering that one would take it away from the dimension the game is running.
     */
    private void mcc$own(String name, WorldSettings settings, WorldProvider provider) {
        if (worldInfo == null && settings != null) this.worldInfo = new legacyconnector.v1_7_10.net.minecraft.world.storage.WorldInfo(settings, name == null ? "" : name);
        if (provider == null) return; // asked for later: the plain overworld provider, as the original falls back to dimension 0
        this.mcc$provider = provider;
        if (provider.worldObj != null) return;
        int dimension = provider.dimensionId;
        try {
            provider.registerWorld(this);
        } catch (RuntimeException | LinkageError e) {
            // 1.7.10's constructor for client worlds left the registering to a later step, so a provider that cannot do it must not end the mod here
            this.mcc$providerFailed = true;
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/World").warn("{} could not be attached to a mod's own world", provider.getClass().getName(), e);
        }
        provider.dimensionId = dimension; // as Forge: registering must not change it
    }

    /**
     * 1.0 to 1.2.5: another dimension of the same save, made by a mod to hand it to {@code Minecraft.setWorld}. It has no level behind it (the server
     * owns the dimensions); its provider says which dimension was meant.
     */
    public World(World other, WorldProvider provider) {
        this((LevelAccessor) null);
        mcc$own(null, null, provider);
        finishSetup();
    }

    /** 1.2.5's of a world of a client or a mod, before the profiler. There this one asks for the chunk provider too; Forge took that out later. */
    public World(legacyconnector.v1_7_10.net.minecraft.world.storage.ISaveHandler saveHandler, String name, WorldProvider provider, WorldSettings settings) {
        this((LevelAccessor) null);
        this.mcc$givenSaveHandler = saveHandler;
        mcc$own(name, settings, provider);
        finishSetup();
    }

    /** 1.2.5's of a saved world, before the profiler. */
    public World(legacyconnector.v1_7_10.net.minecraft.world.storage.ISaveHandler saveHandler, String name, WorldSettings settings, WorldProvider provider) {
        this(saveHandler, name, settings, provider, null);
    }

    /**
     * While set on a thread, this world's methods act on the given generation region instead of the full level
     * (legacy chunk providers keep the full world and run populate/decorate from world generation threads, where
     * touching the live level deadlocks).
     */
    private static final ThreadLocal<LevelAccessor> REGION = new ThreadLocal<>();
    /** Threads that have a {@link #REGION} right now: while none has, a read skips the thread-local lookup. */
    private static final java.util.concurrent.atomic.AtomicInteger REGIONS = new java.util.concurrent.atomic.AtomicInteger();

    private static void mcc$setRegion(LevelAccessor before, LevelAccessor now) {
        if (before == null && now != null) REGIONS.incrementAndGet();
        if (now == null) REGION.remove();
        else REGION.set(now);
        if (before != null && now == null) REGIONS.decrementAndGet();
    }

    /** Routes all legacy worlds of the region's level to the region on this thread; returns the previous value. */
    public static LevelAccessor mcc$enterRegion(LevelAccessor region) {
        org.kylebeep.legacyconnector.core.ServerWork.enter(); // a legacy chunk provider generating on this thread (see ServerWork)
        LevelAccessor previous = REGION.get();
        mcc$setRegion(previous, region);
        return previous;
    }

    public static void mcc$leaveRegion(LevelAccessor previous) {
        org.kylebeep.legacyconnector.core.ServerWork.exit();
        LevelAccessor over = REGION.get();
        if (over != previous) mcc$forgetSwitches(over);
        // sign text written during the step (structure generators set signText and never mark the sign changed)
        if (previous == null) legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntitySign.mcc$flushGenerated();
        mcc$setRegion(REGION.get(), previous);
    }

    /** What a generator switched on in the world that several threads share, for the step it runs in. */
    private static final class StepSwitches {
        boolean immediateUpdates, restoringSnapshots;
    }

    /**
     * By the region of the step. A mod dimension's provider and generators have the dimension's one World: a switch in it would hold for the server and for
     * the generators on other threads too, and stay on after one that failed.
     */
    private static final ThreadLocal<java.util.Map<LevelAccessor, StepSwitches>> SWITCHES = new ThreadLocal<>();

    private static void mcc$forgetSwitches(LevelAccessor region) {
        var steps = SWITCHES.get();
        if (steps == null) return;
        steps.remove(region);
        if (steps.isEmpty()) SWITCHES.remove();
    }

    /** The region this shared world stands for on this thread ({@link #mcc$enterRegion}), or null: then the switch is the world's (or region view's) own. */
    private LevelAccessor mcc$sharedStep() {
        LevelAccessor at = lvl();
        return at instanceof net.minecraft.server.level.WorldGenRegion && at != mcc$level.get() ? at : null;
    }

    /** The switches of this thread's step in {@code region}; null when it has set none and {@code make} is false. */
    private static StepSwitches mcc$switches(LevelAccessor region, boolean make) {
        var steps = SWITCHES.get();
        if (steps == null) {
            if (!make) return null;
            SWITCHES.set(steps = new java.util.IdentityHashMap<>(2));
        }
        return make ? steps.computeIfAbsent(region, r -> new StepSwitches()) : steps.get(region);
    }

    public static boolean mcc$get$scheduledUpdatesAreImmediate(World w) {
        LevelAccessor step = w.mcc$sharedStep();
        if (step == null) return w.mcc$immediateUpdates;
        StepSwitches own = mcc$switches(step, false);
        return own != null && own.immediateUpdates;
    }

    public static void mcc$set$scheduledUpdatesAreImmediate(World w, boolean on) {
        LevelAccessor step = w.mcc$sharedStep();
        if (step == null) {
            w.mcc$immediateUpdates = on;
            return;
        }
        StepSwitches own = mcc$switches(step, on);
        if (own != null) own.immediateUpdates = on;
    }

    /** True while a generation step runs on this thread ({@link #mcc$enterRegion}). */
    public static boolean mcc$inRegion() {
        return REGION.get() != null;
    }

    /** The level or generation region legacy code currently reads and writes through. */
    public LevelAccessor mcc$access() {
        return lvl();
    }

    private LevelAccessor lvl() {
        GenerationReads reads = mcc$reads;
        if (reads != null && reads.mine()) return reads.region();
        if (mcc$level == null) return null;
        LevelAccessor own = mcc$level.get();
        LevelAccessor region = REGIONS.get() == 0 ? null : REGION.get();
        if (region != null && region != own && own instanceof Level full && mcc$fullLevel(region) == full) return region;
        if (own instanceof net.minecraft.server.level.WorldGenRegion gen && mcc$regionOver(gen)) {
            mcc$level.outlived();
            return gen.getLevel();
        }
        if (isRemote && own instanceof Level client) return org.kylebeep.legacyconnector.v1_6_4.bridge.OneWorld125.here(client);
        return own;
    }

    /** The reads of the generator run in progress on this region view ({@code perf.generationReads}); only its own thread uses them. */
    private GenerationReads mcc$reads;
    /** The innermost run of this thread, whatever its view: a deep pass that begins or ends inside a run changes the heights it reads. */
    private static final ThreadLocal<GenerationReads> READS = new ThreadLocal<>();

    /**
     * Starts one generator run on this view: until {@link #mcc$endReads} its block and biome reads share what stays the same for the whole run (see
     * {@link GenerationReads}). Null, and nothing changes, for a view of a full level and on the server thread, where what a view stands on can change
     * from one call to the next ({@link #mcc$regionOver}). Call it after the pass (deep or normal) has been set.
     */
    public GenerationReads mcc$beginReads() {
        if (!org.kylebeep.legacyconnector.core.perf.Perf.GENERATION_READS || !(lvl() instanceof net.minecraft.server.level.WorldGenRegion region)) return null;
        ServerLevel full = region.getLevel();
        if (full.getServer().isSameThread()) return null;
        boolean deep = inDeepPass();
        int shift = deep ? deepShift() : 0;
        // from here up the ordinary path answers: the rock above a split deep pass, the air above the legacy world, the end of the modern one
        int top = region.getMaxBuildHeight() - shift;
        if (deep) top = Math.min(Math.min(top, legacyTop()), shiftedPass() ? Integer.MAX_VALUE : deepCross() - shift);
        var center = region.getCenter();
        GenerationReads reads = new GenerationReads(region, READS.get(), new GenerationReads.Source() {
            @Override
            public net.minecraft.world.level.chunk.ChunkAccess chunk(int cx, int cz) {
                return org.kylebeep.legacyconnector.core.worldgen.RegionChunks.writable(region, cx, cz) && org.kylebeep.legacyconnector.core.worldgen.RegionChunks.readable(region, cx, cz)
                        ? region.getChunk(cx, cz) : null;
            }

            @Override
            public boolean waiting(int cx, int cz) {
                return org.kylebeep.legacyconnector.v1_7_10.bridge.DeferredGenWrites.waitsFor(full, cx, cz);
            }

            @Override
            public boolean deepslateHost(BlockState state) {
                return mcc$isDeepslateHost(state);
            }
        }, org.kylebeep.legacyconnector.v1_7_10.bridge.DeferredGenWrites::version, center.x, center.z, region.getMinBuildHeight(), top, deep, shift);
        READS.set(reads);
        mcc$reads = reads;
        return reads;
    }

    /** Ends the run {@link #mcc$beginReads} started (null: it started none). The run around it, if any, goes on with its own. */
    public void mcc$endReads(GenerationReads reads) {
        if (reads == null) return;
        GenerationReads outer = reads.outer();
        if (outer == null) READS.remove();
        else READS.set(outer);
        // the outer run may be on another view, which kept its own
        mcc$reads = outer != null && outer.region() == reads.region() ? outer : null;
    }

    /** {@link #mcc$beginReads} and {@link #mcc$endReads} around {@code body}. */
    public void mcc$reading(Runnable body) {
        GenerationReads reads = mcc$beginReads();
        try {
            body.run();
        } finally {
            mcc$endReads(reads);
        }
    }

    private static void mcc$passChanged() {
        GenerationReads.close(READS.get());
    }

    /**
     * A generation region whose chunk has finished generating, used later on the server thread: a mod kept the world its generator was
     * handed and works on it from a tick (Artifice queues its rock clusters and places them at the end of the world tick). 1.7.10 had no
     * regions, so such deferred work reached the live world; the dead region threw "Requested chunk unavailable during world generation"
     * on every read. A region lives only while a generation step runs on it, and a step on the server thread binds it ({@link
     * #mcc$enterRegion}): on the server thread any other region is over and the full level answers (also while its chunk still waits
     * for a later step, which is when Artifice's queue usually runs). Generation threads pay one thread check.
     */
    private static boolean mcc$regionOver(net.minecraft.server.level.WorldGenRegion region) {
        ServerLevel full = region.getLevel();
        return full.getServer().isSameThread() && (REGION.get() != region || mcc$chunkReady(full, region.getCenter().x, region.getCenter().z));
    }

    /** Phantom: redirected to {@link #mcc$get$villageCollectionObj}. */
    @Deprecated
    public legacyconnector.v1_7_10.net.minecraft.village.VillageCollection villageCollectionObj;

    private legacyconnector.v1_7_10.net.minecraft.village.VillageCollection mcc$villages;

    public static legacyconnector.v1_7_10.net.minecraft.village.VillageCollection mcc$get$villageCollectionObj(World w) {
        if (w.mcc$villages == null) w.mcc$villages = mcc$loadVillages(w);
        return w.mcc$villages;
    }

    /** The world's villages as saved with it, or new ones that will be; clients and generation views keep theirs in memory. */
    private static legacyconnector.v1_7_10.net.minecraft.village.VillageCollection mcc$loadVillages(World w) {
        if (w.mcc$liveLevel() instanceof ServerLevel level && level.getServer().isSameThread()) {
            var storage = mcc$get$perWorldStorage(w);
            if (storage.loadData(legacyconnector.v1_7_10.net.minecraft.village.VillageCollection.class, "villages") instanceof legacyconnector.v1_7_10.net.minecraft.village.VillageCollection saved) {
                saved.func_82566_a(w);
                return saved;
            }
            var villages = new legacyconnector.v1_7_10.net.minecraft.village.VillageCollection(w);
            storage.setData("villages", villages);
            return villages;
        }
        return new legacyconnector.v1_7_10.net.minecraft.village.VillageCollection(w);
    }

    /** One tick of the world's villages, once something asked for them. */
    public void mcc$tickVillages() {
        if (mcc$villages != null) mcc$villages.tick();
    }

    /** Phantom: redirected to {@link #mcc$get$villageSiegeObj}. */
    @Deprecated
    public legacyconnector.v1_7_10.net.minecraft.village.VillageSiege villageSiegeObj;

    private legacyconnector.v1_7_10.net.minecraft.village.VillageSiege mcc$siege;

    /** The world's siege object (1.7.10 created it with the world); the modern game runs its own sieges, so nothing ticks this one. */
    public static legacyconnector.v1_7_10.net.minecraft.village.VillageSiege mcc$get$villageSiegeObj(World w) {
        if (w.mcc$siege == null) w.mcc$siege = new legacyconnector.v1_7_10.net.minecraft.village.VillageSiege(w);
        return w.mcc$siege;
    }

    public static void mcc$set$villageSiegeObj(World w, legacyconnector.v1_7_10.net.minecraft.village.VillageSiege siege) {
        w.mcc$siege = siege;
    }

    public legacyconnector.v1_7_10.net.minecraft.village.VillageCollection getVillageCollection() {
        return mcc$get$villageCollectionObj(this);
    }

    public static WorldProvider mcc$get$provider(World w) {
        WorldProvider p = w.mcc$provider;
        if (p != null && !mcc$registeredSince(w, p)) return p;
        synchronized (w) {
            p = w.mcc$provider;
            if (p != null) {
                if (!mcc$registeredSince(w, p)) return p;
                w.mcc$provider = null;
                w.mcc$placeholder = false;
                w.mcc$providerFailed = false;
            }
            // the provider being built, for the mod's own registerWorldChunkManager (same thread, the lock is held); other threads (world
            // generation workers, the level load event) wait for the lock instead of seeing a provider whose controller is not built yet
            if (w.mcc$building != null) return w.mcc$building;
            Level full = w.mcc$levelObject();
            WorldProvider created = full == null ? WorldProvider.mcc$forLevel(Level.OVERWORLD, true, false)
                    : org.kylebeep.legacyconnector.v1_7_10.dimension.LegacyDimensions.newProvider(full);
            if (full == null || created.worldObj != null) {
                w.mcc$provider = created;
                return created;
            }
            w.mcc$building = created;
            try {
                created.registerWorld(w);
                // Forge's server tells every provider which spawn types are allowed when the world is created (and again when the difficulty
                // changes); a mod provider that keeps the flags to run its own spawner (getCanSpawnHostiles) would otherwise report "none".
                if (created.getClass() != WorldProvider.class && !created.getClass().getName().startsWith("legacyconnector.v1_7_10.")) {
                    // without the world attached while it runs: the base method would reach for the real level, which a generation thread must not
                    var attached = created.worldObj;
                    try {
                        created.worldObj = null;
                        created.setAllowedSpawnTypes(true, true);
                    } catch (RuntimeException | LinkageError ignored) {
                        // a provider that cannot take the call keeps its defaults
                    } finally {
                        created.worldObj = attached;
                    }
                }
            } catch (RuntimeException | LinkageError e) {
                w.mcc$providerFailed = true;
                w.mcc$placeholder = org.kylebeep.legacyconnector.v1_7_10.dimension.LegacyDimensions.placeholderFailed(created.dimensionId, e);
                w.mcc$provider = created; // stays, half built
                if (!w.mcc$placeholder) throw e;
            } finally {
                w.mcc$building = null;
            }
            w.mcc$provider = created;
            return created;
        }
    }

    private WorldProvider mcc$building;

    /** The half-built provider belongs to a placeholder dimension (a provider type no mod had registered a dimension for). */
    private volatile boolean mcc$placeholder;

    /** A mod registered the placeholder's dimension after its provider failed: the provider is built again, now with the dimension's data. */
    private static boolean mcc$registeredSince(World w, WorldProvider p) {
        return w.mcc$placeholder && legacyconnector.v1_7_10.net.minecraftforge.common.DimensionManager.mcc$registered(p.dimensionId);
    }

    /** True if the mod's world provider threw while being attached to this world (it stays, half built, as {@code provider}). */
    public boolean mcc$providerFailed;

    /**
     * The view of a world generation region, per thread, with its region (the view holds it weakly). Regions live for one generation step; in {@link #VIEWS} (weak keys)
     * they would never be released, because the view holds its region strongly: every region a legacy generator touched,
     * with all its proto chunks, stayed in memory (gigabytes after a few minutes of exploring).
     */
    private static final org.kylebeep.legacyconnector.core.worldgen.ThreadRegion<World> REGION_VIEW = new org.kylebeep.legacyconnector.core.worldgen.ThreadRegion<>();

    public static World mcc$wrap(LevelAccessor level) {
        if (level == null) return null;
        // perf.worldViewCache: the view of a real level, kept on the level (every legacy block, tile and entity callback wraps its level;
        // the synchronized weak map below took a lock per call). Only ever set to the value VIEWS holds for that level.
        if (level instanceof Level full && org.kylebeep.legacyconnector.core.perf.Perf.WORLD_VIEW_CACHE) {
            Object known = ((org.kylebeep.legacyconnector.core.perf.LegacySlot) full).legacyconnector$slot1710();
            if (known != null) return (World) known;
            if (!org.kylebeep.legacyconnector.core.VirtualLevels.isVirtual(level)) {
                World view = mcc$wrapSlow(level);
                ((org.kylebeep.legacyconnector.core.perf.LegacySlot) full).legacyconnector$setSlot1710(view);
                return view;
            }
        }
        return mcc$wrapSlow(level);
    }

    private static World mcc$wrapSlow(LevelAccessor level) {
        if (level instanceof net.minecraft.world.level.WorldGenLevel && !(level instanceof Level)) {
            return REGION_VIEW.view(level, WorldServer::new);
        }
        if (org.kylebeep.legacyconnector.core.VirtualLevels.isVirtual(level)) {
            synchronized (VIRTUAL_VIEWS) {
                var ref = VIRTUAL_VIEWS.get(level);
                World view = ref == null ? null : ref.get();
                if (view == null) {
                    view = level.isClientSide() ? new legacyconnector.v1_7_10.net.minecraft.client.multiplayer.WorldClient(level) : new World(level);
                    VIRTUAL_VIEWS.put(level, new java.lang.ref.WeakReference<>(view));
                }
                return view;
            }
        }
        return org.kylebeep.legacyconnector.core.LevelReleases.view(VIEWS, level, l -> l instanceof net.minecraft.server.level.ServerLevel ? new WorldServer(l)
                : l.isClientSide() ? new legacyconnector.v1_7_10.net.minecraft.client.multiplayer.WorldClient(l) : new World(l));
    }

    static {
        // perf.releaseUnloadedLevels: the views (and saved data storages) of a level are dropped when it unloads
        org.kylebeep.legacyconnector.core.LevelReleases.onLevelUnload(level -> {
            org.kylebeep.legacyconnector.core.LevelReleases.release(VIEWS, level);
            if (level instanceof ServerLevel s) org.kylebeep.legacyconnector.core.LevelReleases.release(STORAGES, (Object) s.getDataStorage());
        });
    }

    /**
     * Views of levels other mods build as copies (Create's contraption render worlds, Ponder scenes; see VirtualLevels). Such a level
     * lives as long as its contraption; held strongly here (the view holds its level) every contraption ever assembled stayed in memory.
     * The view is held by the tile entities placed in it and goes away with them.
     */
    private static final Map<LevelAccessor, java.lang.ref.WeakReference<World>> VIRTUAL_VIEWS = new WeakHashMap<>();

    public LevelAccessor mcc$level() {
        return lvl();
    }

    /** The level's scoreboard (the server's, or the copy the server keeps a client in sync with). */
    public legacyconnector.v1_7_10.net.minecraft.scoreboard.Scoreboard getScoreboard() {
        Level full = mcc$levelObject();
        return full == null ? null : legacyconnector.v1_7_10.net.minecraft.scoreboard.Scoreboard.mcc$wrap(full.getScoreboard());
    }

    /** The full level, or null for a detached world-gen region without one. */
    public Level mcc$fullLevel() {
        if (org.kylebeep.legacyconnector.core.worldgen.RealLevelGuard.enabled() && !(lvl() instanceof Level)) {
            org.kylebeep.legacyconnector.core.worldgen.RealLevelGuard.reached("mcc$fullLevel()");
        }
        return mcc$fullLevel(lvl());
    }

    /**
     * The dimension's {@code Level} as an object, also while this world is a generation region: for what needs the level itself and
     * never reads or writes its blocks, heights, biomes, chunks or light (entity construction, the generator and registries, the
     * dimension key, world info constants, the save folder). RealLevelGuard does not report it; block access goes through
     * {@link #mcc$level()}.
     */
    public Level mcc$levelObject() {
        return mcc$fullLevel(lvl());
    }

    /**
     * The level what is made for this world belongs to, and whose saved data and seed it has: {@link #mcc$levelObject}, but the server's for the client's world while
     * client code of a 1.0 to 1.2.5 mod runs in single player. What such code reads (entities, players, blocks) stays the client's.
     */
    public Level mcc$homeLevel() {
        Level level = mcc$levelObject();
        return isRemote && level != null ? org.kylebeep.legacyconnector.v1_6_4.bridge.OneWorld125.object(level) : level;
    }

    /**
     * The level for block updates, neighbour notifications, sounds and entities: null while this world is a
     * generation region (calls would reach the live level from a world-gen thread and deadlock waiting for chunks).
     */
    public Level mcc$liveLevel() {
        return lvl() instanceof Level l ? l : null;
    }

    /**
     * Views of one level are the same world, as 1.7.10 had a single World object per dimension: generation hands out a
     * region view per chunk, and mods caching per world in a HashMap (CustomOreGen's configs) reloaded their data for every
     * chunk and kept every view.
     */
    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof World other)) return false;
        // the level's identity only (no blocks are read): a mod keying a map by world during chunk generation does not reach the real level
        Level mine = mcc$levelObject();
        return mine != null && mine == other.mcc$levelObject();
    }

    @Override
    public int hashCode() {
        Level level = mcc$levelObject();
        return level != null ? System.identityHashCode(level) : System.identityHashCode(this);
    }

    private static Level mcc$fullLevel(LevelAccessor level) {
        if (level instanceof Level l) return l;
        if (level instanceof WorldGenLevel g) return g.getLevel();
        return null;
    }

    protected static BlockPos pos(int x, int y, int z) {
        return DEEP_PASSES.get() == 0 ? new BlockPos(x, y, z) : new BlockPos(x, y + deepShift(), z);
    }

    private static final ThreadLocal<BlockPos.MutableBlockPos> MCC_READ_POS = ThreadLocal.withInitial(BlockPos.MutableBlockPos::new);

    /**
     * {@link #pos} for a position that does not escape the call it is passed to (a block state read): one mutable position per thread
     * ({@code perf.reuseBlockPos}), as vanilla's own loops pass a MutableBlockPos to getBlockState. Use it only for a single
     * {@code getBlockState} call and never across legacy code (a nested legacy read on the same thread reuses it).
     */
    protected static BlockPos mcc$readPos(int x, int y, int z) {
        if (!org.kylebeep.legacyconnector.core.perf.Perf.REUSE_BLOCK_POS) return pos(x, y, z);
        return MCC_READ_POS.get().set(x, DEEP_PASSES.get() == 0 ? y : y + deepShift(), z);
    }

    /**
     * Deep pass: 1.7.10 worlds ended at y=0 with bedrock, modern ones at -64. While a deep pass runs on a thread, legacy
     * generators see the world shifted up by {@code -shift} (legacy y=0 is modern -64), deepslate reads as stone, and
     * only writes below y=0 are accepted: ores, bedrock ores and underground structures land in the deep layer too.
     */
    private static final ThreadLocal<int[]> DEEP_SHIFT = new ThreadLocal<>();
    private static final java.util.concurrent.atomic.AtomicInteger DEEP_PASSES = new java.util.concurrent.atomic.AtomicInteger();

    public static void mcc$enterDeepPass(int shift) {
        mcc$passChanged();
        DEEP_PASSES.incrementAndGet();
        org.kylebeep.legacyconnector.core.worldgen.OreSpread.reset();
        DEEP_SHIFT.set(new int[] {shift, DEEP_CROSS});
    }

    /**
     * The shifted pass ({@code deepLayer.mode = shifted}): one full-height pass of an ore generator with legacy y=0 at modern {@code shift}
     * (-64), over the whole real column instead of only the deep layer; it keeps only the ore writes ({@link #mcc$splitDrops}), the
     * normal pass of the same generator keeps everything else. So a vein is never cut by a pass boundary.
     */
    public static void mcc$enterShiftedPass(int shift) {
        mcc$passChanged();
        DEEP_PASSES.incrementAndGet();
        org.kylebeep.legacyconnector.core.worldgen.OreSpread.reset();
        DEEP_SHIFT.set(new int[] {shift, Integer.MAX_VALUE});
    }

    private static int deepCross() {
        int[] s = DEEP_SHIFT.get();
        return s == null ? DEEP_CROSS : s[1];
    }

    private static boolean shiftedPass() {
        int[] s = DEEP_SHIFT.get();
        return DEEP_PASSES.get() != 0 && s != null && s[1] == Integer.MAX_VALUE;
    }

    /**
     * Blocks with a tile entity the current deep pass refused (it keeps ores only, see {@link #mcc$splitDrops}), each with the throwaway
     * tile entity handed out for it. A structure generator run again in the deep pass asks for the tile of the block it just placed:
     * ChromatiCraft's dungeon generator failed on the missing controller ("te" is null) for every dungeon the deep pass tried. It gets a
     * stand-in that is never placed, and the deep layer stops running a generator that builds such structures
     * ({@link #mcc$takeDeepStructure}).
     */
    private static final ThreadLocal<java.util.Map<BlockPos, Object[]>> DEEP_REFUSED = new ThreadLocal<>();

    private static void mcc$deepRefused(BlockPos p, BlockState state) {
        if (!inDeepPass() || !state.hasBlockEntity()) return;
        java.util.Map<BlockPos, Object[]> refused = DEEP_REFUSED.get();
        if (refused == null) DEEP_REFUSED.set(refused = new java.util.HashMap<>());
        if (refused.size() < 4096) refused.put(p.immutable(), new Object[] {state, null});
        if (!state.is(net.neoforged.neoforge.common.Tags.Blocks.ORES)) org.kylebeep.legacyconnector.v1_7_10.bridge.DeepLayer1710.structure();
    }

    /** Set when the current deep pass kept a write: true for a tagged ore (c:ores), false when only other blocks were kept. */
    private static final ThreadLocal<Boolean> DEEP_KEPT = new ThreadLocal<>();

    /** What the deep pass kept since the last call on this thread: null = nothing, true = a tagged ore, false = only blocks without the tag. */
    public static Boolean mcc$takeDeepKept() {
        Boolean kept = DEEP_KEPT.get();
        DEEP_KEPT.remove();
        return kept;
    }

    /** True once if the deep pass refused a block with a tile entity since the last call on this thread (the generator builds structures). */
    public static boolean mcc$takeDeepStructure() {
        java.util.Map<BlockPos, Object[]> refused = DEEP_REFUSED.get();
        DEEP_REFUSED.remove();
        return refused != null && !refused.isEmpty();
    }

    /** The walls of what the running generator builds ({@link org.kylebeep.legacyconnector.core.worldgen.StructureWalls}); null outside a deep pass and the normal pass that shares its ores with one. */
    private static final ThreadLocal<org.kylebeep.legacyconnector.core.worldgen.StructureWalls> WALLS = new ThreadLocal<>();

    /** A wall the normal pass left out as an ore, as the generator wrote it. */
    private record LeftOut(int x, int y, int z, Block block, int meta, int flags) {}

    /** A block the deep pass placed: what stood there before, and what it wrote. */
    private record PlacedDeep(BlockState before, BlockState written) {}

    /**
     * Runs a generator's own code. Many set {@link #scheduledUpdatesAreImmediate} while they let a liquid flow and clear it afterwards, which one that is
     * stopped ({@link org.kylebeep.legacyconnector.core.worldgen.StoppedRun}) or fails does not come to: this view goes on to the next generator of the chunk.
     * So it is with {@link #restoringBlockSnapshots}, which keeps the drops back.
     */
    public boolean mcc$untilStopped(java.util.function.BooleanSupplier generate) {
        boolean immediate = mcc$get$scheduledUpdatesAreImmediate(this), restoring = mcc$get$restoringBlockSnapshots(this), ended = false;
        try {
            boolean built = generate.getAsBoolean();
            ended = true;
            return built;
        } finally {
            if (!ended) {
                mcc$set$scheduledUpdatesAreImmediate(this, immediate);
                mcc$set$restoringBlockSnapshots(this, restoring);
            }
        }
    }

    /**
     * Runs a generator and then settles which of its untagged blocks were walls: the normal pass places those it left out, the deep pass takes back those it
     * kept (the normal pass builds the structure, at its own height). Before the call's end, so InPlaceStructureGuard and the deferred writes see it as the run's.
     */
    public void mcc$building(String owner, Runnable generate) {
        mcc$untilStopped(() -> {
            mcc$buildingWalls(owner, generate);
            return true;
        });
    }

    private void mcc$buildingWalls(String owner, Runnable generate) {
        boolean deep = inDeepPass();
        if (!(lvl() instanceof net.minecraft.server.level.WorldGenRegion) || !deep && MCC_ORE_SPLIT.get() == 0) {
            generate.run();
            return;
        }
        org.kylebeep.legacyconnector.core.worldgen.StructureWalls outer = WALLS.get();
        var walls = new org.kylebeep.legacyconnector.core.worldgen.StructureWalls(owner);
        WALLS.set(walls);
        try {
            generate.run();
        } finally {
            if (outer == null) WALLS.remove();
            else WALLS.set(outer);
            org.kylebeep.legacyconnector.core.worldgen.InPlaceStructureGuard.settling(() -> mcc$settleWalls(owner, walls, deep));
        }
    }

    private void mcc$settleWalls(String owner, org.kylebeep.legacyconnector.core.worldgen.StructureWalls walls, boolean deep) {
        int mode = MCC_ORE_SPLIT.get();
        // what is placed now is placed as written: no partition, and nothing more to decide on
        if (!deep) MCC_ORE_SPLIT.set(0);
        try {
            walls.decide(k -> mcc$solidFar(BlockPos.of(k)), deep, (p, what, wall) -> {
                if (what instanceof LeftOut o) {
                    if (wall && lvl().getBlockState(p).is(net.minecraft.tags.BlockTags.BASE_STONE_OVERWORLD)) {
                        setBlock(o.x(), o.y(), o.z(), o.block(), o.meta(), o.flags());
                        if (mode == 1) org.kylebeep.legacyconnector.core.worldgen.StructureWalls.splitWall(owner, lvl().getBlockState(p).getBlock(), p.getY());
                    }
                } else if (what instanceof PlacedDeep d) {
                    if (!wall) {
                        if (DEEP_KEPT.get() == null) DEEP_KEPT.set(Boolean.FALSE);
                    } else if (lvl().getBlockState(p).is(d.written().getBlock())) { // the same kind of block, not the same state: a neighbour written since may have connected to it
                        lvl().setBlock(p, d.before(), net.minecraft.world.level.block.Block.UPDATE_CLIENTS | net.minecraft.world.level.block.Block.UPDATE_KNOWN_SHAPE);
                        if (!shiftedPass()) org.kylebeep.legacyconnector.core.worldgen.StructureWalls.splitWall(owner, d.written().getBlock(), p.getY());
                    }
                } else if (what instanceof Runnable queue && !wall) {
                    queue.run();
                }
            });
        } finally {
            if (!deep) MCC_ORE_SPLIT.set(mode);
        }
    }

    /** Notes air the running generator writes, before it is written: it makes room only where something solid was. */
    private void mcc$opens(BlockPos p, boolean outside) {
        var walls = WALLS.get();
        if (walls == null) return;
        if (!outside) {
            walls.air(p, lvl().getBlockState(p));
        } else if (shiftedPass()) {
            walls.maybeOpened(p); // written by nobody: asked at the end, if it matters
        } else if (lvl() instanceof net.minecraft.server.level.WorldGenRegion r) {
            // the normal pass decides on blocks inside its region only, and the air waits for its chunk from here on
            int x = p.getX() - r.getCenter().getMinBlockX(), z = p.getZ() - r.getCenter().getMinBlockZ();
            if (x >= -18 && x < 34 && z >= -18 && z < 34 && mcc$solidFar(p)) walls.opened(p);
        }
    }

    /** Notes a block the running generator writes, whether it is kept or not. */
    private static void mcc$builds(org.kylebeep.legacyconnector.core.worldgen.StructureWalls walls, BlockPos p, BlockState state) {
        if (state.hasBlockEntity()) walls.opened(p);
        else if (!state.is(net.neoforged.neoforge.common.Tags.Blocks.ORES)) walls.block(p);
    }

    private boolean mcc$solidFar(BlockPos p) {
        BlockState there = mcc$farGenState(p.getX(), p.getY() - deepShift(), p.getZ());
        return there != null && there.blocksMotion();
    }

    private TileEntity mcc$deepStandIn(BlockPos p) {
        java.util.Map<BlockPos, Object[]> refused = DEEP_REFUSED.get();
        Object[] entry = refused == null ? null : refused.get(p);
        if (entry == null) return null;
        if (entry[1] == null) {
            try {
                BlockState state = (BlockState) entry[0];
                Block block = BlockBridge.legacyBlock(state);
                int meta = BlockBridge.legacyMeta(state);
                TileEntity te = block != null && block.hasTileEntity(meta) ? block.createTileEntity(this, meta) : null;
                if (te != null) {
                    te.worldObj = this;
                    te.xCoord = p.getX();
                    te.yCoord = p.getY() - deepShift();
                    te.zCoord = p.getZ();
                }
                entry[1] = te != null ? te : Boolean.FALSE;
            } catch (RuntimeException | LinkageError e) {
                entry[1] = Boolean.FALSE;
            }
        }
        return entry[1] instanceof TileEntity te ? te : null;
    }

    public static void mcc$leaveDeepPass() {
        mcc$passChanged();
        DEEP_SHIFT.remove();
        DEEP_PASSES.decrementAndGet();
    }

    /** The height legacy code of the running pass knows a modern height by (the passes of the deep layer read the ground lower down). */
    public static int mcc$legacyY(int y) {
        return DEEP_PASSES.get() == 0 ? y : y - deepShift();
    }

    private static int deepShift() {
        int[] s = DEEP_SHIFT.get();
        return s == null ? 0 : s[0];
    }

    private static boolean inDeepPass() {
        return DEEP_PASSES.get() != 0 && DEEP_SHIFT.get() != null;
    }

    /** Whether this thread runs a deep pass (legacy structures made modern are placed once, by the game: MapGenStructures1710). */
    /** Set while a legacy generator whose deep layer is active runs its normal pass (see {@link #mcc$splitDrops}). */
    private static final ThreadLocal<Integer> MCC_ORE_SPLIT = ThreadLocal.withInitial(() -> 0);

    public static void mcc$setOreSplit(boolean on) {
        MCC_ORE_SPLIT.set(on ? 1 : 0);
    }

    /** Normal pass of a generator whose ores come from the shifted pass: 0 = no split, 1 = split by cell (old), 2 = ores refused (shifted). */
    public static void mcc$setOreMode(int mode) {
        org.kylebeep.legacyconnector.core.worldgen.OreSpread.reset();
        MCC_ORE_SPLIT.set(mode);
    }

    /**
     * Bedrock of the world's floor: the five blocks above the lowest height of the level (overworld noise settings: a gradient up to 5 above the bottom). Bedrock higher up was set by a mod, and what it writes over
     * it is a building's (HBM's library dungeon sets bedrock and then a spawner in its place, which was refused as an ore of the floor).
     */
    private boolean mcc$worldFloor(BlockState there, BlockPos p) {
        return there.is(Blocks.BEDROCK) && p.getY() < lvl().getMinBuildHeight() + 5;
    }

    /**
     * Keeps legacy ores as common as in the original mod although the deep pass runs each generator a second time below y=0: an ore
     * write (natural overworld stone replaced by another solid block) in legacy y 0-63, the band both passes cover, is kept by exactly
     * one of them, chosen per legacy position; every other write of the deep pass is refused (no second copy of underground
     * structures). So a chunk gets the 1.7.10 number of ores, the bottom band spread over -64..63.
     */
    private boolean mcc$splitDrops(int x, int y, int z, BlockPos p, BlockState state, BlockState current) {
        boolean deep = inDeepPass();
        int mode = MCC_ORE_SPLIT.get();
        if (!deep && mode == 0) return false;
        if (!(lvl() instanceof net.minecraft.server.level.WorldGenRegion)) return deep && !shiftedPass() && p.getY() >= 0;
        boolean shifted = deep ? shiftedPass() : mode == 2;
        if (!deep && !shifted && (y < 0 || y > 63)) return false;
        if (current == null) current = lvl().getBlockState(p);
        // a block with a tile entity is a structure piece (a controller, chest or spawner set into rock), never an ore: refused as
        // one, its generator found no tile entity where it had just placed the block and gave up the structure
        boolean ore = !state.isAir() && current.is(net.minecraft.tags.BlockTags.BASE_STONE_OVERWORLD)
                && !state.is(net.minecraft.tags.BlockTags.BASE_STONE_OVERWORLD) && !state.hasBlockEntity();
        // A bedrock ore (bedrock replaced by a solid block: HBM's bedrock ore and the depth rock around it, #380) belongs to the floor of
        // the world, which only the deep pass reaches: it is kept there whole and refused by the normal pass (no cell split). It was
        // refused by both, and the generator then failed on the missing tile entity of the refused ore, losing the rest of its chunk.
        if (!state.isAir() && mcc$worldFloor(current, p) && !state.is(Blocks.BEDROCK)) return !deep;
        // shifted mode: the shifted pass keeps the ore writes only, the normal pass everything but them (no cell cut through a vein)
        // (an ore vein is kept by one of the two passes as a whole, see OreSpread)
        if (shifted) {
            int min = lvl().getMinBuildHeight();
            int passes = org.kylebeep.legacyconnector.core.worldgen.OreSpread.deepPasses(min);
            int pass = deep ? org.kylebeep.legacyconnector.core.worldgen.OreSpread.passIndex(deepShift(), min, passes) : 0;
            if (org.kylebeep.legacyconnector.core.worldgen.OreSpread.swapsOre(current, state)) return org.kylebeep.legacyconnector.core.worldgen.OreSpread.refuseSwap(x, y, z, pass, min);
            int vein = ore ? org.kylebeep.legacyconnector.core.worldgen.OreSpread.veinPass(x, y, z, passes, this::mcc$ground) : 0;
            return org.kylebeep.legacyconnector.core.worldgen.OreSpread.refuse(ore, false, pass, deep && deepShift() == min, vein);
        }
        if (deep && p.getY() < 0 && org.kylebeep.legacyconnector.core.worldgen.OreSpread.swapsOre(current, state)) return false;
        // The deep pass above modern 0 (the crossing band) shares the cells of the normal pass there, keyed by modern height.
        int ky = deep && p.getY() >= 0 ? p.getY() : y;
        boolean toDeep = (cellHash(x >> 3, ky >> 3, z >> 3) & 1) == 0;
        if (!ore) return deep;
        return org.kylebeep.legacyconnector.core.worldgen.OreSpread.refuseSplit(deep, y, p.getY(), deep ? org.kylebeep.legacyconnector.core.worldgen.OreSpread.startY(x, y, z) : y,
                -deepShift(), toDeep);
    }

    /** What a vein leaves behind in the running pass: its blocks as they are written, only the note that an untagged block was written, nothing. */
    public static final int MCC_WRITES = 0, MCC_NOTES = 1, MCC_NOTHING = 2;

    /**
     * What {@link #setBlock} would do with every block of the game's vein that is being made ({@code OreSpread.vein}), asked once for the whole vein. A
     * shifted pass refuses the veins of the other heights, four of five, and each of their blocks went through the whole write first. The box is what the
     * vein can reach, in legacy coordinates; wherever one block of it could be answered differently, the blocks are written one by one.
     */
    public final int mcc$vein(Block block, int meta, Block target, int x0, int y0, int z0, int x1, int z1) {
        if (!shiftedPass() || !(lvl() instanceof net.minecraft.server.level.WorldGenRegion region)) return MCC_WRITES;
        // an ore in the place of another may stay in a pass that refuses the vein (OreSpread.refuseSwap)
        if (target != legacyconnector.v1_7_10.net.minecraft.init.Blocks.stone || org.kylebeep.legacyconnector.v1_7_10.bridge.OresGivingWay1710.any()) return MCC_WRITES;
        int shift = deepShift(), min = region.getMinBuildHeight();
        int passes = org.kylebeep.legacyconnector.core.worldgen.OreSpread.deepPasses(min);
        if (passes <= 0 || y0 + shift < min + 5) return MCC_WRITES; // the floor of the world has a rule of its own (mcc$worldFloor)
        for (int cx = x0 >> 4; cx <= x1 >> 4; cx++) {
            for (int cz = z0 >> 4; cz <= z1 >> 4; cz++) {
                if (!org.kylebeep.legacyconnector.core.worldgen.RegionChunks.writable(region, cx, cz)) return MCC_WRITES; // put off until that chunk is there
            }
        }
        BlockState state = BlockBridge.toModern(block, meta);
        if (state == null || state.isAir() || state.hasBlockEntity() || org.kylebeep.legacyconnector.api.internal.LegacyPlacements.replaced(state)
                || org.kylebeep.legacyconnector.core.worldgen.GenAudit.active()) return MCC_WRITES;
        int pass = org.kylebeep.legacyconnector.core.worldgen.OreSpread.passIndex(shift, min, passes);
        if (org.kylebeep.legacyconnector.core.worldgen.OreSpread.veinPass(x0, y0, z0, passes, this::mcc$ground) == pass) return MCC_WRITES;
        return WALLS.get() == null || state.is(net.neoforged.neoforge.common.Tags.Blocks.ORES) ? MCC_NOTHING : MCC_NOTES;
    }

    /**
     * Leaves the places of such a vein ({@link #MCC_NOTES}) to be looked at when the run is over, which it only needs if it opened a room. {@code vein} names
     * them, in any order. False when too many wait already.
     */
    public final boolean mcc$leaveVein(Block target, java.util.function.Consumer<org.kylebeep.legacyconnector.core.worldgen.StructureWalls.Cells> vein) {
        var walls = WALLS.get();
        if (!walls.canLeave()) return false;
        walls.leave((stood, written) -> vein.accept((x, y, z) -> {
            BlockPos p = pos(x, y, z);
            BlockState then = stood.get(p.asLong());
            // what getBlock answers in a deep pass
            Block existing = then == null ? getBlock(x, y, z) : mcc$isDeepslateHost(then) ? legacyconnector.v1_7_10.net.minecraft.init.Blocks.stone
                    : BlockBridge.legacyBlock(org.kylebeep.legacyconnector.core.worldgen.StoneOres.of(then));
            if (existing != null && existing.isReplaceableOreGen(this, x, y, z, target)) written.accept(p);
        }));
        return true;
    }

    /** A block of a vein of which only the note is taken ({@link #MCC_NOTES}). */
    public final void mcc$veinNote(int x, int y, int z) {
        WALLS.get().block(pos(x, y, z));
    }

    /**
     * The ore split is decided per 8x8x8 cell, not per block: a per-block choice thinned every vein to a checkerboard (every other
     * block along z, shifting each 8 along y) instead of leaving whole veins and whole gaps. Veins stay as the mod shaped them
     * inside a cell; the share of ores per layer is the same on average.
     */
    private static int cellHash(int cx, int cy, int cz) {
        int h = cx * 73856093 ^ cy * 19349663 ^ cz * 83492791;
        h ^= h >>> 16;
        h *= 0x85ebca6b;
        h ^= h >>> 13;
        h *= 0xc2b2ae35;
        h ^= h >>> 16;
        return h;
    }

    /**
     * A generator whose deep layer is active reads the rock below y=0 as stone in its normal pass too, so a vein that starts above 0
     * and reaches below it continues into the deep layer (it was cut at y=0: the deep pass generates its own veins elsewhere, and
     * deepslate was not the stone a vein may replace). The ore split ({@link #mcc$splitDrops}) is untouched: it covers 0..63 only.
     */
    private boolean mcc$oreVeinBelowZero(int y) {
        return y < 0 && MCC_ORE_SPLIT.get() == 1 && lvl() instanceof net.minecraft.server.level.WorldGenRegion;
    }

    public static boolean mcc$inShiftedPass() {
        return shiftedPass();
    }

    public static boolean mcc$inDeepPass() {
        return inDeepPass();
    }

    private int mcc$ground(int x, int z) {
        return org.kylebeep.legacyconnector.core.worldgen.RegionChunks.ground(lvl(), x, z);
    }

    /**
     * The height of a column's surface as the legacy code of this thread sees it. In a shifted pass that is the height the normal pass sees and not the
     * shifted one: generators draw the height of a vein from it (Thaumcraft: amber at {@code height - nextInt(25)}, infused stone at
     * {@code nextInt(height - 5)}), and with another answer in every pass the passes made different veins, of which none kept most of those that came
     * out above y=64. The passes keep ores only, so nothing is built on that surface.
     */
    private int mcc$legacySurface(int modern) {
        if (shiftedPass()) return modern;
        return legacyY(inDeepPass() ? Math.min(modern, deepCross()) : modern); // the split pass's deep layer is buried: its top is y=0
    }

    /** A modern height as the legacy code of this thread sees it. */
    private static int legacyY(int modernY) {
        return DEEP_PASSES.get() == 0 ? modernY : modernY - deepShift();
    }

    /**
     * During a deep pass, everything from modern y=0 up is solid rock to the legacy code: writes there are refused, so a surface
     * generator must not find a surface to build on. It did: ChromatiCraft's PylonGenerator found the real surface (shifted up),
     * placed a pylon whose every block was refused and then failed on the missing tile entity ("te" is null).
     */
    private static boolean mcc$aboveDeepLayer(int legacyY) {
        return inDeepPass() && legacyY + deepShift() >= deepCross();
    }

    /**
     * How far above modern y=0 the deep pass still reads and writes (ores only, see {@link #mcc$splitDrops}): a vein of the deep
     * pass that reaches up to 0 continues into the band above instead of ending flat at the old 1.7.10 floor line (CustomOreGen veins
     * did not cross y=0, #82). Everything higher is solid rock to the legacy code, as before.
     */
    private static final int DEEP_CROSS = 16;

    /**
     * The rock above the deep layer ends where the 1.7.10 world did (y=256): above it is air, as there. Generators that walk
     * up until they reach air never stopped otherwise (Thaumcraft's WorldGenEldritchRing.LocationIsValidSpawn hung world
     * creation, every other generator thread waiting on the legacy generation lock).
     */
    private boolean mcc$aboveLegacyTop(int legacyY) {
        return inDeepPass() && legacyY >= legacyTop();
    }

    /**
     * One above the highest legacy y of this thread's deep pass: 256 (the 1.7.10 world) in the split pass, whose rock above y=0 is
     * buried; in the shifted pass the real column shifted down, so veins reach the modern top (320 - (-64) = 384; they stopped at
     * modern 192, CustomOreGen #82).
     */
    private int legacyTop() {
        if (!shiftedPass()) return 256;
        LevelAccessor level = lvl();
        return level == null ? 256 : Math.max(256, level.getMaxBuildHeight() - deepShift());
    }

    // ------------------------------------------------------------------ virtual fields

    public static EnumDifficulty mcc$get$difficultySetting(World w) {
        // a World without a level (mods build entities during init to read their settings): 1.7.10's default difficulty
        LevelAccessor level = w.lvl();
        return level == null ? EnumDifficulty.NORMAL : EnumDifficulty.mcc$of(level.getDifficulty());
    }

    public static void mcc$set$difficultySetting(World w, EnumDifficulty d) {
        // the difficulty is a server setting; legacy code that sets it directly changes nothing
    }

    /** The level's players, as one list that stays with the world (see {@link org.kylebeep.legacyconnector.core.GameList}). */
    private volatile org.kylebeep.legacyconnector.core.GameList<EntityPlayer> mcc$playerView;
    private volatile org.kylebeep.legacyconnector.core.GameList<Entity> mcc$entityView;
    /** Held while a world gets its lists: threads that ask first together must get the same ones. */
    private static final Object mcc$LISTS = new Object();

    public static List mcc$get$playerEntities(World w) {
        var kept = w.mcc$playerView;
        if (kept == null) {
            synchronized (mcc$LISTS) {
                kept = w.mcc$playerView;
                if (kept == null) w.mcc$playerView = kept = org.kylebeep.legacyconnector.v1_7_10.bridge.WorldLists1710.players(w);
            }
        }
        return kept;
    }

    public static List mcc$get$loadedEntityList(World w) {
        var kept = w.mcc$entityView;
        if (kept == null) {
            synchronized (mcc$LISTS) {
                kept = w.mcc$entityView;
                if (kept == null) w.mcc$entityView = kept = org.kylebeep.legacyconnector.v1_7_10.bridge.WorldLists1710.entities(w);
            }
        }
        mcc$entitiesNow(w); // at the read of the field, as before: it waits for the entities around the players
        return kept;
    }

    /** The list built this tick, without looking again: what each call on the kept list reads. */
    public static List<Entity> mcc$entitiesHeld(World w) {
        if (w.mcc$entityList != null && w.mcc$levelObject() instanceof ServerLevel s && s.getServer().isSameThread()
                && w.mcc$entityListTick == s.getServer().getTickCount()) return w.mcc$entityList;
        return mcc$entitiesNow(w);
    }

    /** Fake players of the server self tests that count as players of their level for {@code playerEntities} (see {@link #mcc$get$playerEntities}). */
    public static final java.util.Set<net.minecraft.server.level.ServerPlayer> MCC_TEST_PLAYERS = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** Phantom: redirected to {@link #mcc$get$activeChunkSet}. The loaded chunks around players (the ones that tick). */
    @Deprecated
    public java.util.Set activeChunkSet;

    /** The loaded chunks within 7 chunks of a player, as vanilla 1.7.10 ticked them (empty on the client and without players). */
    public static java.util.Set mcc$get$activeChunkSet(World w) {
        java.util.Set<ChunkCoordIntPair> out = new java.util.HashSet<>();
        if (!(w.mcc$fullLevel() instanceof ServerLevel s)) return out;
        for (var p : s.players()) {
            int cx = p.chunkPosition().x, cz = p.chunkPosition().z;
            for (int dx = -7; dx <= 7; dx++) {
                for (int dz = -7; dz <= 7; dz++) {
                    if (mcc$chunkReady(s, cx + dx, cz + dz)) out.add(new ChunkCoordIntPair(cx + dx, cz + dz));
                }
            }
        }
        return out;
    }

    /** The entity list of this server tick (see {@link #mcc$get$loadedEntityList}). */
    private List<Entity> mcc$entityList;
    private int mcc$entityListTick = -1;

    /**
     * The loaded entities, built once per server tick. Mods loop over it by index and read the field on every step
     * ({@code for (i < world.loadedEntityList.size()) world.loadedEntityList.get(i)}: Portal Gun every tick), so building it on each
     * read cost entities squared per tick. Entities legacy code spawns through this world are added at once.
     */
    public static List<Entity> mcc$entitiesNow(World w) {
        Level level = w.mcc$levelObject();
        if (!(level instanceof ServerLevel s)) {
            if (w.mcc$level == null) return w.mcc$entityList != null ? w.mcc$entityList : (w.mcc$entityList = new ArrayList<>()); // the mod's own world
            if (level == null || !level.isClientSide()) return new ArrayList<>();
            // the client's world held its entities too: Traincraft finds the train of its GUI (openGui x = entity id) in it
            int clientTick = (int) level.getGameTime();
            if (w.mcc$entityList != null && w.mcc$entityListTick == clientTick) return w.mcc$entityList;
            List<Entity> clientOut = org.kylebeep.legacyconnector.v1_7_10.client.ClientEntities.all(level);
            w.mcc$entityList = clientOut;
            w.mcc$entityListTick = clientTick;
            return clientOut;
        }
        // only the server thread may walk the level's entity storage: a generation thread (a region view on C2ME's or the game's workers) iterating
        // it raced the server's adds and removes; such a thread sees no loaded entities (its region's own come through getEntitiesWithinAABB)
        if (!s.getServer().isSameThread()) return new ArrayList<>();
        int tick = s.getServer().getTickCount();
        // entities of the chunks around players arrive a few ticks after the chunk (a player just moved here): wait for them
        boolean waited = s.getServer().isSameThread() && org.kylebeep.legacyconnector.v1_7_10.bridge.EntityLoading.awaitAround(s);
        if (!waited && w.mcc$entityList != null && w.mcc$entityListTick == tick) return w.mcc$entityList;
        List<Entity> out = new ArrayList<>();
        for (var e : s.getAllEntities()) out.add(EntityBridge.wrap(e));
        if (w.mcc$entityList != null && w.mcc$entityListTick == tick) out = org.kylebeep.legacyconnector.core.GameList.again(w.mcc$entityList, out);
        w.mcc$entityList = out;
        w.mcc$entityListTick = tick;
        return out;
    }

    private List mcc$tileList;

    /** The tile entities the world ticks: a live view that costs nothing until it is read (see LoadedTiles1710). */
    public static List mcc$get$loadedTileEntityList(World w) {
        LevelAccessor in = w.lvl();
        // a generation region holds no loaded tile entities; what a generator adds is still marked as ticked
        if (in != null && !(in instanceof Level)) return org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockEntity.mcc$listOf(null);
        if (w.mcc$tileList == null) {
            // a mod's own world without a level keeps what is put into its list
            w.mcc$tileList = in == null ? new ArrayList<>() : org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockEntity.mcc$listOf((Level) in);
        }
        return w.mcc$tileList;
    }

    // ------------------------------------------------------------------ blocks

    /**
     * A server level that has not loaded the chunk: legacy code read such blocks as air, while the modern level would load the
     * chunk and wait for it, which deadlocks when a tile entity reads its neighbours as its own chunk unloads (world save and exit hang).
     * Likewise a chunk outside the generation region a generator runs in (the region throws; Galacticraft's moon dungeons read
     * past the chunks being decorated).
     */
    private boolean unloaded(int x, int z) {
        if (lvl() instanceof net.minecraft.server.level.WorldGenRegion region) {
            return !org.kylebeep.legacyconnector.core.worldgen.RegionChunks.readable(region, x >> 4, z >> 4) && org.kylebeep.legacyconnector.core.worldgen.RegionChunks.letGo(region, x >> 4, z >> 4) == null;
        }
        if (!(lvl() instanceof net.minecraft.server.level.ServerLevel sl) || mcc$chunkReady(sl, x >> 4, z >> 4)) return false;
        if (MCC_LOAD_ON_READ.get() == Boolean.TRUE && sl.getServer().isSameThread() && org.kylebeep.legacyconnector.core.worldgen.LegacySearches.mayLoad(sl, x >> 4, z >> 4)) {
            // inside a teleporter's placeInPortal: 1.7.10 loaded (and generated) the chunk a block read touched, which is how a portal search
            // finds the portal of a dimension nobody has visited yet (Thaumcraft's Outer Lands entrance, found by scanning 128 blocks around)
            return mcc$loadNow(sl, x >> 4, z >> 4) == null;
        }
        return !mcc$tileWaits(sl, x >> 4, z >> 4);
    }

    /** The block in a chunk that is on its way out and still whole ({@link org.kylebeep.legacyconnector.core.ReadyChunks#kept}), null where there is none. */
    private BlockState mcc$keptState(int x, int y, int z) {
        var kept = lvl() instanceof ServerLevel sl ? org.kylebeep.legacyconnector.core.ReadyChunks.atHand(sl, x >> 4, z >> 4) : null;
        return kept == null ? null : kept.getBlockState(mcc$readPos(x, y, z));
    }

    private net.minecraft.world.level.chunk.LevelChunk mcc$kept(int cx, int cz) {
        return lvl() instanceof ServerLevel sl ? org.kylebeep.legacyconnector.core.ReadyChunks.kept(sl, cx, cz) : null;
    }

    /** Whether the old game had the chunk in its table: every question about that has to agree with what a read finds. */
    private static boolean mcc$isThere(ServerLevel sl, int cx, int cz) {
        return org.kylebeep.legacyconnector.core.ReadyChunks.whole(sl, cx, cz) != null;
    }

    /**
     * Waits for a chunk that a tile entity reads in its own tick, where {@link org.kylebeep.legacyconnector.core.TileTickReads} says so. False
     * when this read does not wait; the chunk is not ready then.
     */
    private static boolean mcc$tileWaits(ServerLevel sl, int cx, int cz) {
        if (!org.kylebeep.legacyconnector.core.TileTickReads.waits(sl, cx, cz)) return false;
        return org.kylebeep.legacyconnector.core.TileTickReads.await(sl, cx, cz, () -> mcc$loadNow(sl, cx, cz) != null);
    }

    /** Whether a chunk can be read, after waiting for it if this is a tile entity's own tick and the chunk is one it waits for. */
    public static boolean mcc$readyInTick(ServerLevel sl, int cx, int cz) {
        return mcc$chunkReady(sl, cx, cz) || mcc$tileWaits(sl, cx, cz);
    }

    /** What a read at the place may ask: this world's level, the live land where a mod kept a finished generation region, or null where nothing can be read. */
    private net.minecraft.world.level.LevelReader mcc$land(BlockPos p) {
        if (mcc$readable(p)) return lvl();
        return lvl() instanceof net.minecraft.server.level.WorldGenRegion region ? org.kylebeep.legacyconnector.core.worldgen.KeptLand.over(region, p.getX() >> 4, p.getZ() >> 4)
                : org.kylebeep.legacyconnector.core.worldgen.KeptLand.leaving(lvl(), p.getX() >> 4, p.getZ() >> 4);
    }

    /** {@link #mcc$hasChunkAt} for a read that loaded the chunk in 1.7.10; {@code blockExists} and its like only look. */
    private boolean mcc$readable(BlockPos p) {
        return lvl() instanceof ServerLevel sl ? mcc$readyInTick(sl, p.getX() >> 4, p.getZ() >> 4) : mcc$inReach(p);
    }

    /** For reads the level itself answers without the chunk (light, height): waits first where a tile entity's own tick waits. */
    private void mcc$awaitInTick(int x, int z) {
        if (lvl() instanceof ServerLevel sl) mcc$readyInTick(sl, x >> 4, z >> 4);
    }

    /**
     * A chunk of a server level that is fully loaded right now, so reading it does not wait. {@code ServerChunkCache.hasChunk} (and
     * {@code Level.hasChunkAt}) is also true for a chunk that is still being generated or promoted, its ticket level is enough, and a
     * read of it then waits on the server thread until generation has finished it: Gany's Surface's snow tick reads the height of
     * every chunk of {@code activeChunkSet}, and next to a moving player the server stood still for up to 25 s per tick. Legacy code
     * checks existence before it reads ({@code blockExists}, {@code chunkExists}, {@code activeChunkSet}), as 1.7.10 only had loaded
     * chunks there. Safe from any thread.
     */
    public static boolean mcc$chunkReady(ServerLevel level, int cx, int cz) {
        return org.kylebeep.legacyconnector.core.ReadyChunks.ready(level, cx, cz); // also chunks stored outside the chunk map (ship plots)
    }

    /** {@code Level.hasChunkAt}, for a server level only true for a chunk that is ready (see {@link #mcc$chunkReady}). */
    private boolean mcc$hasChunkAt(BlockPos p) {
        return lvl() instanceof ServerLevel sl ? mcc$chunkReady(sl, p.getX() >> 4, p.getZ() >> 4) : mcc$inReach(p);
    }

    /**
     * Whether a view that is no server level has the chunk to read from. A generation region names chunks it cannot give, and answers a read of one with a
     * whole crash report (seconds each): a mod's thread that reads a finished region block by block then keeps a save waiting for good.
     */
    private boolean mcc$inReach(BlockPos p) {
        LevelAccessor level = lvl();
        return level instanceof net.minecraft.server.level.WorldGenRegion region ? org.kylebeep.legacyconnector.core.worldgen.RegionChunks.readable(region, p.getX() >> 4, p.getZ() >> 4) : level.hasChunkAt(p);
    }

    /**
     * Set while legacy code runs for one explicit action on the server thread (a teleporter placing an arriving entity, a command, a
     * packet a player sent, a mod's handler for the server's start): block and height reads load the chunks they touch, as every read did in 1.7.10. Such an action happens once,
     * not every tick, and it may need the real ground far away: LOTR's map travel reads the surface height before it moves the player,
     * and stood it at sea level or y=0 otherwise. Per-tick legacy code (tile entities, entities, events) keeps reading without waiting.
     */
    public static final ThreadLocal<Boolean> MCC_LOAD_ON_READ = new ThreadLocal<>();

    /** Runs {@code action} with {@link #MCC_LOAD_ON_READ} set (restored afterwards: actions nest). */
    public static void mcc$loadingReads(Runnable action) {
        Boolean before = MCC_LOAD_ON_READ.get();
        MCC_LOAD_ON_READ.set(Boolean.TRUE);
        try {
            action.run();
        } finally {
            if (before == null) MCC_LOAD_ON_READ.remove();
            else MCC_LOAD_ON_READ.set(before);
        }
    }

    /** A packet or command of a player: reads load chunks as in {@link #mcc$loadingReads}, within what one player may have loaded in a while. */
    public static void mcc$request(net.minecraft.world.entity.player.Player player, Runnable work) {
        org.kylebeep.legacyconnector.core.worldgen.LegacySearches.request(player, () -> mcc$loadingReads(work));
    }

    /** A click of a real player on the server: reads load chunks as in {@link #mcc$loadingReads}, but only a few (a teleporting item's destination). */
    public static <T> T mcc$click(net.minecraft.world.entity.player.Player player, java.util.function.Supplier<T> work) {
        if (!org.kylebeep.legacyconnector.core.worldgen.LegacySearches.isClick(player)) return work.get();
        return org.kylebeep.legacyconnector.core.worldgen.LegacySearches.click(player, () -> {
            java.util.concurrent.atomic.AtomicReference<T> answer = new java.util.concurrent.atomic.AtomicReference<>();
            mcc$loadingReads(() -> answer.set(work.get()));
            return answer.get();
        });
    }

    /**
     * Loads a chunk a read of one explicit action asked for. The scope is lifted while the server thread waits for it: what runs in between (chunk
     * events, scheduled tasks) must not load chunks in turn. Null when the chunk cannot come while this thread waits ({@code LegacyChunkRead}).
     */
    private static net.minecraft.world.level.chunk.LevelChunk mcc$loadNow(ServerLevel sl, int cx, int cz) {
        Boolean before = MCC_LOAD_ON_READ.get();
        MCC_LOAD_ON_READ.remove();
        try {
            return org.kylebeep.legacyconnector.core.worldgen.LegacySearches.waitFor(sl, cx, cz) ? sl.getChunk(cx, cz) : null;
        } finally {
            if (before != null) MCC_LOAD_ON_READ.set(before);
        }
    }

    /**
     * The chunk a write into a stand-in goes into ({@code EmptyChunk}): loaded or made now, as 1.7.10's provider did for every chunk it was asked for, also
     * from a tick. False where that could not end: in the events of a chunk that comes or goes, under a lock generation takes, on a stopped server.
     */
    public static boolean mcc$loadForStandIn(ServerLevel sl, int cx, int cz) {
        if (!org.kylebeep.legacyconnector.core.Servers.live(sl.getServer()) || legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityChest.MCC_CHUNK_LOADING.get()
                || org.kylebeep.legacyconnector.core.UnloadingChunk.inEvent() || !org.kylebeep.legacyconnector.core.worldgen.LegacySearches.mayLoad(sl, cx, cz)
                || org.kylebeep.legacyconnector.core.worldgen.GenerationMonitors.heldHere()) return false;
        return org.kylebeep.legacyconnector.core.StandInLoads.load(sl, cx, cz, () -> mcc$loadNow(sl, cx, cz) != null);
    }

    /** The chunk that a write of one explicit action goes into: loaded with the scope lifted, where the level would load it for the write with the scope still on. */
    private static void mcc$loadForWrite(LevelAccessor level, int x, int z) {
        if (level instanceof ServerLevel sl && mcc$mayLoadChunks(sl) && !mcc$chunkReady(sl, x >> 4, z >> 4)
                && !org.kylebeep.legacyconnector.core.worldgen.GenerationMonitors.heldHere()) mcc$loadNow(sl, x >> 4, z >> 4);
    }

    /**
     * A block of a server level read from another thread (a world generator holding an entity of the real world, such as
     * Immersive Engineering's village item frames): only a chunk that is fully loaded right now is read. The level itself
     * would wait for the chunk on the server thread, which may be waiting for this very generation (the server hung).
     * Null when the read happens on the server thread or in a generation region that still has its chunk (see {@code RegionChunks.letGo}).
     */
    private BlockState mcc$offThreadState(int x, int y, int z) {
        if (lvl() instanceof net.minecraft.server.level.WorldGenRegion region) {
            var live = org.kylebeep.legacyconnector.core.worldgen.RegionChunks.letGo(region, x >> 4, z >> 4);
            return live == null ? null : live.getBlockState(pos(x, y, z));
        }
        if (!(lvl() instanceof net.minecraft.server.level.ServerLevel sl) || sl.getServer().isSameThread()) return null;
        var chunk = org.kylebeep.legacyconnector.core.ReadyChunks.now(sl, x >> 4, z >> 4);
        return chunk == null ? Blocks.AIR.defaultBlockState() : chunk.getBlockState(pos(x, y, z));
    }

    /** A read of a populator more than one chunk from the one it decorates ({@code GenerationFarReads}); null for any other read. */
    /**
     * The block a deferred write will put at {@code (x, y, z)} when this world is a generation region and the position lies past the chunks
     * it can write (the chunk views of radius 2 to 8 read the region's proto chunks, which do not hold those writes yet); null otherwise.
     */
    public BlockState mcc$pendingFarWrite(int x, int y, int z) {
        if (!(lvl() instanceof net.minecraft.server.level.WorldGenRegion region)) return null;
        if (org.kylebeep.legacyconnector.core.worldgen.RegionChunks.writable(region, x >> 4, z >> 4)) return mcc$waitingInReach(region, x, y, z);
        return org.kylebeep.legacyconnector.v1_7_10.bridge.DeferredGenWrites.pendingState(region.getLevel(), new BlockPos(x, y, z));
    }

    /**
     * The block an earlier generator run left waiting for a neighbour of the chunk being decorated: 1.7.10 had it in that chunk already, so a
     * generator sees it, and what it writes there replaces it ({@code DeferredGenWrites.overwritten}). Null when there is none, and in the deep
     * passes, whose heights are not the real ones and which place ores only.
     */
    private static BlockState mcc$waitingInReach(net.minecraft.server.level.WorldGenRegion region, int x, int y, int z) {
        return inDeepPass() ? null : org.kylebeep.legacyconnector.v1_7_10.bridge.DeferredGenWrites.waitingInReach(region.getLevel(), new BlockPos(x, y, z));
    }

    private boolean mcc$waitsInRegion(BlockPos p) {
        return lvl() instanceof net.minecraft.server.level.WorldGenRegion region && mcc$waitingInReach(region, p.getX(), p.getY(), p.getZ()) != null;
    }

    /** A direct write of a generator: an older block that still waits for the position must not be placed over it later. */
    private static void mcc$replacesWaiting(LevelAccessor level, BlockPos p) {
        if (level instanceof net.minecraft.server.level.WorldGenRegion region && !inDeepPass()) org.kylebeep.legacyconnector.v1_7_10.bridge.DeferredGenWrites.overwritten(region.getLevel(), p);
    }

    private BlockState mcc$farGenState(int x, int y, int z) {
        if (!(lvl() instanceof net.minecraft.server.level.WorldGenRegion region)) return null;
        if (org.kylebeep.legacyconnector.core.worldgen.RegionChunks.writable(region, x >> 4, z >> 4)) return mcc$waitingInReach(region, x, y, z);
        return org.kylebeep.legacyconnector.v1_7_10.bridge.GenerationFarReads.state(region, mcc$readPos(x, y, z));
    }

    @Override
    public Block getBlock(int x, int y, int z) {
        if (mcc$level == null) return org.kylebeep.legacyconnector.v1_7_10.bridge.OwnWorlds1710.block(this, x, y, z);
        GenerationReads reads = mcc$reads;
        if (reads != null && reads.mine() && MCC_OWN_ACTIVE.get() == 0) {
            BlockState read = reads.state(x, y, z);
            if (read != null) {
                boolean host = reads.deepslateHost(read);
                if (host && reads.deep()) return legacyconnector.v1_7_10.net.minecraft.init.Blocks.stone;
                if (reads.deep() || mcc$oreVeinBelowZero(y)) read = org.kylebeep.legacyconnector.core.worldgen.StoneOres.of(read);
                // rock below 0 in the normal pass and the origin have rules of their own, below
                if (!(host && y < 0) && (x != 0 || y != 0 || z != 0)) return BlockBridge.legacyBlock(read);
            }
        }
        BlockState plain = mcc$plainState(x, y, z);
        if (plain != null) return BlockBridge.legacyBlock(plain);
        BlockState own = ownState(x, y, z);
        if (own != null) return BlockBridge.legacyBlock(own);
        int under = mcc$underWorld(y);
        if (under != 0) return under == 1 ? legacyconnector.v1_7_10.net.minecraft.init.Blocks.bedrock : legacyconnector.v1_7_10.net.minecraft.init.Blocks.air;
        BlockState far = mcc$farGenState(x, y, z);
        if (mcc$aboveLegacyTop(y)) return legacyconnector.v1_7_10.net.minecraft.init.Blocks.air;
        if (far == null && unloaded(x, z) && (far = mcc$keptState(x, y, z)) == null) return legacyconnector.v1_7_10.net.minecraft.init.Blocks.air;
        if (mcc$aboveDeepLayer(y)) return legacyconnector.v1_7_10.net.minecraft.init.Blocks.stone;
        BlockState offThread = far != null ? far : mcc$offThreadState(x, y, z);
        BlockState state = offThread != null ? offThread : lvl().getBlockState(mcc$readPos(x, y, z));
        // Ore generators replace stone; the deep layer is deepslate and tuff.
        // (the tag question last: it is the slow one)
        if (inDeepPass() || mcc$oreVeinBelowZero(y)) {
            if (mcc$isDeepslateHost(state)) return legacyconnector.v1_7_10.net.minecraft.init.Blocks.stone;
            state = org.kylebeep.legacyconnector.core.worldgen.StoneOres.of(state);
        }
        if (mcc$bedrockFloor(x, y, z, state)) return legacyconnector.v1_7_10.net.minecraft.init.Blocks.bedrock;
        return BlockBridge.legacyBlock(state);
    }

    /**
     * 1.7.10's overworld always had bedrock at y=0, and mods rely on it: Traincraft's track pieces check their origin, which
     * is (0,0,0) until placement finishes, and break when it is air. Only that exact origin answers bedrock: every other y=0 position
     * shows its real air (the layer used to be bedrock everywhere, so BuildCraft's wells and quarries stopped digging at y=0 and no
     * block could be placed there, #329). Where a modern world extends below 0 and has air at
     * y=0 (superflat worlds, caves), the legacy view answers bedrock. Nether and End views (bottom 0) are unchanged.
     */
    /**
     * Below the world, as 1.7.10 had it: every 1.7.10 world had a bedrock layer at its bottom and air under it, and legacy code scans
     * down with no lower bound, ended only by that layer ("while air or see-through": ChromatiCraft's Artificial Sky, portal teleporters
     * looking for ground) or by the air under it ("while solid"). A world without a floor (a void or sky world, a moving contraption's
     * sub-level) never ended the first kind and froze the game. 0 = inside the world, 1 = the floor layer just under the lowest build
     * height (bedrock: solid, opaque, not air), 2 = below it (air). tools/dev/ScanUnboundedScans.java lists the mods' scans of this shape.
     * In a generation view the layer is far deeper: a generator must see the air 1.7.10 had under the End's void, not ground (WorldFloor, #307).
     */
    private int mcc$underWorld(int legacyY) {
        LevelAccessor level = lvl();
        return org.kylebeep.legacyconnector.core.worldgen.WorldFloor.at(inDeepPass() ? legacyY + deepShift() : legacyY, level.getMinBuildHeight(), !(level instanceof Level));
    }

    private boolean mcc$bedrockFloor(int x, int y, int z, BlockState state) {
        return x == 0 && y == 0 && z == 0 && state.isAir() && lvl().getMinBuildHeight() < 0;
    }

    /**
     * The state of the block entity being saved, read by its own legacy tile entity: a chunk that is saving or unloading is no longer
     * "loaded" for the level (or is saved from another thread), so reads of the tile's own block answered air and metadata 0 and
     * BuildCraft's engines wrote kind 0 (every engine came back a wooden one after a reload, #329). Set around writeToNBT.
     */
    private static final ThreadLocal<Object[]> MCC_OWN_STATE = new ThreadLocal<>();

    /** Threads inside {@link #mcc$enterOwnState} right now: while none is, block reads skip the thread-local lookup. */
    private static final java.util.concurrent.atomic.AtomicInteger MCC_OWN_ACTIVE = new java.util.concurrent.atomic.AtomicInteger();

    public static Object[] mcc$enterOwnState(BlockPos pos, BlockState state) {
        MCC_OWN_ACTIVE.incrementAndGet();
        Object[] previous = MCC_OWN_STATE.get();
        MCC_OWN_STATE.set(new Object[] {pos.immutable(), state});
        return previous;
    }

    public static void mcc$leaveOwnState(Object[] previous) {
        MCC_OWN_ACTIVE.decrementAndGet();
        if (previous == null) MCC_OWN_STATE.remove();
        else MCC_OWN_STATE.set(previous);
    }

    /**
     * The state of the plain read, by far the most frequent one: the server thread reads its level, outside any generation step and any save, inside the
     * world (air where the chunk is not loaded, unless this read may load it). None of the rules of the ordinary path below apply to it, and asking for each of them which level this thread
     * works on cost more than the read (a mod's own explosion makes billions of them). Null for every other read, and at the origin, which has a rule
     * of its own ({@link #mcc$bedrockFloor}).
     */
    private BlockState mcc$plainState(int x, int y, int z) {
        // the block itself is still asked of the level: other mods hook that read
        if (!(lvl() instanceof ServerLevel level) || MCC_OWN_ACTIVE.get() != 0 || inDeepPass() || x == 0 && y == 0 && z == 0) return null;
        if (y < level.getMinBuildHeight() || !level.getServer().isSameThread()) return null;
        var chunk = org.kylebeep.legacyconnector.core.ReadyChunks.now(level, x >> 4, z >> 4); // looked up once: the level's own read would ask for it again
        if (chunk == null) {
            if (MCC_LOAD_ON_READ.get() == Boolean.TRUE || org.kylebeep.legacyconnector.core.TileTickReads.waits(level, x >> 4, z >> 4)) return null;
            chunk = org.kylebeep.legacyconnector.core.ReadyChunks.atHand(level, x >> 4, z >> 4); // one that is on its way out, or only read yet, is read where it is
            if (chunk == null) return Blocks.AIR.defaultBlockState();
        }
        return y >= level.getMaxBuildHeight() ? Blocks.VOID_AIR.defaultBlockState() : chunk.getBlockState(mcc$readPos(x, y, z));
    }

    private static BlockState ownState(int x, int y, int z) {
        if (MCC_OWN_ACTIVE.get() == 0) return null;
        Object[] own = MCC_OWN_STATE.get();
        if (own == null) return null;
        BlockPos p = (BlockPos) own[0];
        return p.getX() == x && p.getY() == y && p.getZ() == z ? (BlockState) own[1] : null;
    }

    @Override
    public int getBlockMetadata(int x, int y, int z) {
        if (mcc$level == null) return org.kylebeep.legacyconnector.v1_7_10.bridge.OwnWorlds1710.metadata(this, x, y, z);
        GenerationReads reads = mcc$reads;
        if (reads != null && reads.mine() && MCC_OWN_ACTIVE.get() == 0) {
            BlockState read = reads.state(x, y, z);
            if (read != null) return BlockBridge.legacyMeta(read);
        }
        BlockState plain = mcc$plainState(x, y, z);
        if (plain != null) return BlockBridge.legacyMeta(plain);
        BlockState own = ownState(x, y, z);
        if (own != null) return BlockBridge.legacyMeta(own);
        if (mcc$underWorld(y) != 0) return 0;
        BlockState far = mcc$farGenState(x, y, z);
        if (mcc$aboveDeepLayer(y)) return 0;
        if (far == null && unloaded(x, z) && (far = mcc$keptState(x, y, z)) == null) return 0;
        BlockState offThread = far != null ? far : mcc$offThreadState(x, y, z);
        return BlockBridge.legacyMeta(offThread != null ? offThread : lvl().getBlockState(mcc$readPos(x, y, z)));
    }

    /**
     * Legacy generators spill structures and trees past the chunk being populated; a generation region only accepts writes
     * within one chunk of its centre (and logs an error with a stack trace for each refused one, which is slow and noisy).
     */
    private boolean outsideRegion(BlockPos p) {
        if (inDeepPass() && p.getY() >= deepCross()) return true;
        if (lvl() instanceof net.minecraft.server.level.WorldGenRegion r) {
            return !org.kylebeep.legacyconnector.core.worldgen.RegionChunks.writable(r, p.getX() >> 4, p.getZ() >> 4);
        }
        return false;
    }

    /**
     * A write of a populator past its generation region (not the deep pass, which writes below 0 only) is placed when that chunk
     * is loaded: 1.7.10 generated the chunk on the spot (Witchery's Torment mazes span four chunks from chunk 0, 0).
     */
    /** @param meta the metadata of a metadata write (state null); -2 for a torch written with a direction or as standing, which keeps it */
    private void deferOutsideRegion(BlockPos p, BlockState state, int meta) {
        if (!(lvl() instanceof net.minecraft.server.level.WorldGenRegion r) || inDeepPass() && p.getY() >= deepCross()) return;
        if (r instanceof org.kylebeep.legacyconnector.core.worldgen.StructurePreviews.Land land) land.goOn();
        if (org.kylebeep.legacyconnector.core.worldgen.RegionChunks.oldLand(r, p)) return; // refused inside the region too
        // The shifted pass keeps ore writes only ({@link #mcc$splitDrops}), but past the region the block it would replace is unknown, so that
        // filter cannot run: a structure generator's second (shifted) run queued its air, stairs, chest and tile entity again after the normal
        // run's, and the repeat replaced the filled chests by empty ones (Advanced Lightsabers' Sith tomb). Only plain full blocks that are
        // ores are queued by it: any other full block a generator spills past its region (a cloud in the sky) was queued again by every
        // shifted run, each copy a fixed distance lower and cut off at the region's edge.
        boolean ore = state != null && !state.isAir() && !(state.getBlock() instanceof net.minecraft.world.level.block.EntityBlock)
                && state.isCollisionShapeFullBlock(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO) && mcc$oreLike(state);
        // the split deep pass refuses the same past the region as inside it: a building's rooms and wooden parts went into the deep layer from here
        if ((shiftedPass() || inDeepPass() && state != null) && !ore) return;
        BlockState there = ore ? mcc$farGenState(p.getX(), p.getY() - deepShift(), p.getZ()) : null;
        // A vein is kept by one pass past the region too, as inside it ({@link #mcc$splitDrops}): every pass queued it, up to four more copies of each,
        // at heights where its generator had put nothing.
        if (there != null && mcc$farOreOfOtherPass(p, state, there)) return;
        // a wall of bricks is rock as well: it stands in a cave too, only an ore needs the rock its generator saw
        Runnable write = there != null && (shiftedPass() || state.is(net.neoforged.neoforge.common.Tags.Blocks.ORES)) ? () -> org.kylebeep.legacyconnector.v1_7_10.bridge.DeferredGenWrites.ore(r.getLevel(), p, state, there)
                : state != null ? () -> org.kylebeep.legacyconnector.v1_7_10.bridge.DeferredGenWrites.block(r.getLevel(), p, state, meta != -2)
                : () -> org.kylebeep.legacyconnector.v1_7_10.bridge.DeferredGenWrites.meta(r.getLevel(), p, meta);
        var walls = WALLS.get();
        if (walls != null && there != null && inDeepPass() && !state.is(net.neoforged.neoforge.common.Tags.Blocks.ORES)) {
            // a wall of the structure the normal pass builds, or a vein: queued when the run is over, if it is a vein
            Runnable queue = () -> {
                org.kylebeep.legacyconnector.core.worldgen.LegacyGeneratorStructures.observeDeferred(r, p, state);
                write.run();
            };
            if (walls.ask(p, queue)) return;
        }
        // part of what the generator run builds (a locatable legacy structure, LegacyGeneratorStructures)
        org.kylebeep.legacyconnector.core.worldgen.LegacyGeneratorStructures.observeDeferred(r, p, state);
        // held with the generator run until it returns (DeferredGenWrites.beginRun); a call InPlaceStructureGuard undoes drops them
        write.run();
    }

    /** Whether an ore written past the region belongs to another pass of its generator (shifted mode); a deep pass keeps it only where rock is. */
    private boolean mcc$farOreOfOtherPass(BlockPos p, BlockState state, BlockState there) {
        boolean deep = shiftedPass();
        // the normal pass is the only one that builds structures: a wall set into rock looks like an ore of a mod that tags none, so only a tagged ore is refused here
        if (!deep && (MCC_ORE_SPLIT.get() != 2 || !state.is(net.neoforged.neoforge.common.Tags.Blocks.ORES))) return false;
        if (org.kylebeep.legacyconnector.core.worldgen.OreSpread.swapsOre(there, state)) {
            int min = lvl().getMinBuildHeight(), shift = deep ? deepShift() : 0;
            return org.kylebeep.legacyconnector.core.worldgen.OreSpread.refuseSwap(p.getX(), p.getY() - deepShift(), p.getZ(),
                    org.kylebeep.legacyconnector.core.worldgen.OreSpread.passIndex(shift, min, org.kylebeep.legacyconnector.core.worldgen.OreSpread.deepPasses(min)), min);
        }
        if (!there.is(net.minecraft.tags.BlockTags.BASE_STONE_OVERWORLD) || state.is(net.minecraft.tags.BlockTags.BASE_STONE_OVERWORLD)) return deep;
        return org.kylebeep.legacyconnector.core.worldgen.OreSpread.farOreOfOtherPass(p.getX(), p.getY() - deepShift(), p.getZ(), deep ? deepShift() : 0, lvl().getMinBuildHeight(), this::mcc$ground);
    }

    /** An ore as the shifted pass keeps it: tagged as one ({@code c:ores}), or a legacy block of rock (1.7.10 ores are; mods do not all tag theirs). */
    private static boolean mcc$oreLike(BlockState state) {
        if (state.is(net.neoforged.neoforge.common.Tags.Blocks.ORES)) return true;
        Block legacy = BlockBridge.rawLegacyBlock(state);
        return legacy != null && legacy.getMaterial() == legacyconnector.v1_7_10.net.minecraft.block.material.Material.rock;
    }

    /** Whether {@code state} is a deep-layer rock host (deepslate, tuff, or any block in {@code deepslate_ore_replaceables}). */
    private static boolean mcc$isDeepslateHost(BlockState state) {
        return state.is(Blocks.DEEPSLATE) || state.is(Blocks.TUFF) || state.is(net.minecraft.tags.BlockTags.DEEPSLATE_ORE_REPLACEABLES);
    }

    /**
     * Whether the chunk of {@code p} has deepslate below {@code y = 0}, told by the sections' palettes. Tuff alone does not count: it lies in plain
     * stone as well. A level without chunks to ask counts as deepslate, as every place below {@code y = 0} did (#569).
     */
    private static boolean mcc$deepslateBelow(LevelAccessor level, BlockPos p) {
        var chunk = level.getChunk(p);
        if (chunk == null) return true;
        var sections = chunk.getSections();
        for (int i = 0; i < sections.length && chunk.getSectionYFromSectionIndex(i) < 0; i++) {
            var section = sections[i];
            if (!section.hasOnlyAir() && section.maybeHas(s -> !s.is(Blocks.TUFF) && mcc$isDeepslateHost(s))) return true;
        }
        return false;
    }

    /** Whether {@code state} is a deep-layer rock host or an already-placed deepslate ore (mod or vanilla). */
    private static boolean mcc$isDeepslateOrDeepOre(BlockState state) {
        if (mcc$isDeepslateHost(state)) return true;
        if (state.getBlock() instanceof org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter a && a.isDeepVariant()) return true;
        var key = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock());
        return "minecraft".equals(key.getNamespace()) && key.getPath().startsWith("deepslate_") && key.getPath().endsWith("_ore");
    }

    /**
     * An ore placed into deepslate/tuff (or over a deepslate ore) becomes the ore's deepslate variant, and so does one generated anywhere below
     * {@code y = 0} where the ground there is deepslate ({@link #mcc$deepslateBelow}): no stone ore among deepslate, no deepslate ore in a dimension
     * (or a flat world) that has none.
     */
    public static BlockState mcc$deepslateOre(LevelAccessor level, BlockState state, BlockPos p, boolean worldgen) {
        return mcc$deepslateOre(level, level, state, p, worldgen);
    }

    /** {@code land} is where the block at the place is read. */
    private static BlockState mcc$deepslateOre(net.minecraft.world.level.BlockGetter land, LevelAccessor level, BlockState state, BlockPos p, boolean worldgen) {
        if (state == null || level == null) return state;
        boolean belowZero = worldgen && p.getY() < 0;
        if (!(state.getBlock() instanceof org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter)) {
            // vanilla ores placed by legacy generators below y=0 or into deepslate/tuff use the deepslate variant
            var key = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock());
            if ("minecraft".equals(key.getNamespace()) && key.getPath().endsWith("_ore") && !key.getPath().startsWith("deepslate_")
                    && (mcc$isDeepslateOrDeepOre(land.getBlockState(p)) || belowZero && mcc$deepslateBelow(level, p))) {
                var twin = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getOptional(
                        net.minecraft.resources.ResourceLocation.withDefaultNamespace("deepslate_" + key.getPath()));
                if (twin.isPresent()) return twin.get().defaultBlockState();
            }
            return state;
        }
        if (!(state.getBlock() instanceof org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter a) || a.isDeepVariant()) return state;
        // a form another mod has for this ore (compat/backport) goes before the layer's own
        BlockState own = org.kylebeep.legacyconnector.compat.backport.BackportOres.deep(state);
        if (own != null) {
            BlockState there = land.getBlockState(p);
            return there == own || mcc$isDeepslateOrDeepOre(there) || belowZero && mcc$deepslateBelow(level, p) ? own : state;
        }
        var twin = a.familyBase().deepVariant(); // a flattened subtype block shares its base's twin
        if (twin == null) return state;
        int meta = org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter.metaOf(state);
        // an ore sharing its block with machines: only the values without a tile entity are rock
        if (a instanceof org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyEntityHost && ((Block) a.legacy()).hasTileEntity(meta)) return state;
        if (a.familyBase().inOwnRock(meta)) return state; // an ore drawn in limestone or marble stays in it at any depth (Artifice)
        BlockState current = land.getBlockState(p);
        boolean deep = mcc$isDeepslateOrDeepOre(current)
                || org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter.sameFamily(current.getBlock(), twin.block())
                || belowZero && mcc$deepslateBelow(level, p);
        return deep ? twin.stateForMeta(meta) : state;
    }

    private BlockState deepslateOre(BlockState state, BlockPos p) {
        LevelAccessor level = lvl();
        return mcc$deepslateOre(level, state, p, inDeepPass() || level instanceof net.minecraft.server.level.WorldGenRegion);
    }

    /**
     * Keeps grass, podzol and mycelium {@code snowy} as the block above says while legacy code generates: a generation region makes no
     * neighbour shape updates, so a plant a legacy decorator put where a snow layer lay (snow is replaceable) left snowy grass under
     * flowers, and a snow layer a legacy generator laid left plain grass under it. 1.7.10 drew the snowy grass from the block above.
     */
    private static void mcc$fixSnowy(net.minecraft.server.level.WorldGenRegion region, BlockPos p, BlockState before, BlockState state) {
        var snowy = net.minecraft.world.level.block.state.properties.BlockStateProperties.SNOWY;
        boolean snowNow = state.is(net.minecraft.tags.BlockTags.SNOW);
        if (before != null && before.is(net.minecraft.tags.BlockTags.SNOW) != snowNow && p.getY() > region.getMinBuildHeight()) {
            BlockPos below = p.below();
            BlockState under = region.getBlockState(below);
            if (under.hasProperty(snowy) && under.getValue(snowy) != snowNow) {
                region.setBlock(below, under.setValue(snowy, snowNow), net.minecraft.world.level.block.Block.UPDATE_CLIENTS | net.minecraft.world.level.block.Block.UPDATE_KNOWN_SHAPE);
            }
        }
        if (state.hasProperty(snowy) && p.getY() + 1 < region.getMaxBuildHeight()) {
            boolean above = region.getBlockState(p.above()).is(net.minecraft.tags.BlockTags.SNOW);
            if (state.getValue(snowy) != above) {
                region.setBlock(p, state.setValue(snowy, above), net.minecraft.world.level.block.Block.UPDATE_CLIENTS | net.minecraft.world.level.block.Block.UPDATE_KNOWN_SHAPE);
            }
        }
    }

    /** The flags of a block change; while {@link #editingBlocks} is set no neighbour hears of it (nor checks its own shape). */
    private int mcc$flags(int flags) {
        return mcc$flags(flags, editingBlocks || org.kylebeep.legacyconnector.core.UnloadingChunk.inEvent());
    }

    static int mcc$flags(int flags, boolean editing) {
        return editing ? flags & ~net.minecraft.world.level.block.Block.UPDATE_NEIGHBORS | net.minecraft.world.level.block.Block.UPDATE_KNOWN_SHAPE : flags;
    }

    public boolean setBlock(int x, int y, int z, Block block, int meta, int flags) {
        if (mcc$level == null) return org.kylebeep.legacyconnector.v1_7_10.bridge.OwnWorlds1710.setBlock(this, x, y, z, block, meta, flags);
        // this thread's level (or generation region) and deep pass, looked up once: every write asked for them again, a thread-local
        // lookup each, in legacy generators' tight loops
        LevelAccessor genLevel = lvl();
        // coremod hook site (no-op unless listed): a generator writing into chunks being made; a level asks in LevelSetBlockHookMixin
        if (!(genLevel instanceof Level) && org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesHeads.SET_BLOCK.active()) {
            Boolean hooked = org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesHeads.setBlock(this, x, y, z, block, meta, flags);
            if (hooked != null) return hooked;
        }
        flags = mcc$flags(flags);
        if (isRemote) org.kylebeep.legacyconnector.v1_6_4.bridge.OneWorld125.wrote(this, x, y, z, block, meta, flags);
        boolean genDeep = inDeepPass();
        if (mcc$pastTheEdge(genLevel, x, y, z)) return false;
        // (air with a metadata of its own was a change up to 1.7.10: that one goes the usual way)
        if (meta == 0 && block == legacyconnector.v1_7_10.net.minecraft.init.Blocks.air && genLevel instanceof ServerLevel stands
                && !org.kylebeep.legacyconnector.api.internal.LegacyPlacements.replaced(net.minecraft.world.level.block.Blocks.AIR.defaultBlockState())
                && !org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesWorld.SET_BLOCK_PRE.listed()) {
            Boolean answer = org.kylebeep.legacyconnector.core.AirOverAir.answer(stands, pos(x, y, z));
            if (answer != null) return answer;
        }
        mcc$loadForWrite(genLevel, x, z);
        BlockState asked = BlockBridge.toModern(block, meta);
        BlockPos p = pos(x, y, z);
        // an addon's replacement of this block's placement (LegacyBlocks.onLegacyPlace); null placed nothing
        BlockState state = org.kylebeep.legacyconnector.api.internal.LegacyPlacements.placed(genLevel, p, asked);
        if (state == null) return false;
        if (genLevel instanceof ServerLevel late) {
            var read = org.kylebeep.legacyconnector.core.LateWrites.chunk(late, p, state); // a late generator in a chunk that is only read yet
            if (read != null) return org.kylebeep.legacyconnector.core.LateWrites.put(late, read, p, mcc$deepslateOre(read, late, state, p, false));
        }
        // the block whose generation callback runs below: the replacement's when the addon placed another block
        Block placedBlock = state.getBlock() == asked.getBlock() ? block : BlockBridge.rawLegacyBlock(state);
        if (outsideRegion(p)) {
            // the deep pass drops what lies above its band (the normal pass built it); a generator asking for the tile entity of
            // the block it just placed there gets a stand-in, as for the deep pass's other refused writes
            if (genDeep) mcc$deepRefused(p, state);
            if (state.isAir()) mcc$opens(p, true);
            else if (WALLS.get() != null) mcc$builds(WALLS.get(), p, state);
            org.kylebeep.legacyconnector.core.worldgen.GenAudit.write(genDeep ? org.kylebeep.legacyconnector.core.worldgen.GenAudit.Outcome.DROPPED_DEEP_BAND : org.kylebeep.legacyconnector.core.worldgen.GenAudit.Outcome.DEFERRED);
            deferOutsideRegion(p, state, meta == 0 || !org.kylebeep.legacyconnector.core.LegacyTorchSupport.standing(state) ? -1 : -2);
            return false;
        }
        var walls = WALLS.get();
        // what stands here, read once for the rule and the partition; a tagged ore is no wall and asks nothing
        BlockState stood = null;
        boolean asks = false; // an untagged block in natural stone: a vein or a wall
        if (walls != null) {
            if (state.isAir()) {
                mcc$opens(p, false);
            } else if (state.hasBlockEntity() || !state.is(net.neoforged.neoforge.common.Tags.Blocks.ORES)) {
                stood = genLevel.getBlockState(p);
                // the floor of the world has a rule of its own (a bedrock ore may have a tile entity)
                if (!state.hasBlockEntity() || !mcc$worldFloor(stood, p)) mcc$builds(walls, p, state);
                asks = org.kylebeep.legacyconnector.core.worldgen.StructureWalls.veinOrWall(state, stood);
            }
            // a deep pass keeps its record: what it wrote stands until it is taken back, whatever was refused there since
            if (!asks && !genDeep) walls.forget(p);
        }
        if (mcc$splitDrops(x, y, z, p, state, stood)) { // ore split between the normal and the deep pass
            if (asks && !genDeep) walls.ask(p, new LeftOut(x, y, z, block, meta, flags));
            org.kylebeep.legacyconnector.core.worldgen.GenAudit.write(org.kylebeep.legacyconnector.core.worldgen.GenAudit.Outcome.DROPPED_ORE_SPLIT);
            mcc$deepRefused(p, state);
            return false;
        }
        asks &= genDeep;
        // whether an untagged block was an ore is known when the run is over (mcc$settleWalls)
        if (genDeep && !asks && DEEP_KEPT.get() != Boolean.TRUE) DEEP_KEPT.set(state.is(net.neoforged.neoforge.common.Tags.Blocks.ORES));
        state = deepslateOre(state, p);
        if (!org.kylebeep.legacyconnector.core.worldgen.InPlaceStructureGuard.allowWrite(genLevel, p, state)) {
            org.kylebeep.legacyconnector.core.worldgen.GenAudit.write(org.kylebeep.legacyconnector.core.worldgen.GenAudit.Outcome.DROPPED_STRUCTURE_GUARD);
            return false; // into a modern structure
        }
        mcc$replacesWaiting(genLevel, p);
        state = mcc$pairDoorHalves(p, state);
        state = mcc$turnFromWalls(p, state);
        state = mcc$pairChests(p, state, flags);
        // the same old block written again keeps its tile entity (Chunk.func_150807_a), and with it the plant, the head's kind, the pitch
        if (org.kylebeep.legacyconnector.core.flatten.ToldByTile.several(state)) {
            state = org.kylebeep.legacyconnector.core.flatten.ToldByTile.stays(genLevel.getBlockState(p), state);
        }
        if (meta == 0) state = mcc$attachTorch(p, state);
        // a waterloggable block written into water holds it (a generator's stairs in the sea, a mod's ladder placed underwater), as modern placement does
        state = org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyWaterlogging.inWater(state, genLevel, p);
        // 1.7.10 (Chunk.func_150807_a) did nothing and returned false for the block and metadata already there. The modern call would get the
        // same answer, but under NeoForge's block snapshot capture (bone meal, item use) it adds a snapshot and removes it again with a linear
        // search, so a generator rewriting its own blocks (a huge tree laying leaves over leaves) turned quadratic and stalled the server.
        if (!(genLevel instanceof net.minecraft.server.level.WorldGenRegion)) {
            state = org.kylebeep.legacyconnector.core.NeighbourUpdates.drawn(state, genLevel, p);
            if (genLevel.getBlockState(p) == state) {
                if (org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesWorld.SET_BLOCK_PRE.listed()) org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesWorld.sameAgain(genLevel, p, state);
                return false;
            }
        }
        // the block that stands here is asked when the write is done, not twice
        if (org.kylebeep.legacyconnector.core.UnloadingChunk.writing() && org.kylebeep.legacyconnector.core.UnloadingChunk.keeps(genLevel, p, state, flags)) return true;
        TileEntityBridge.beforeBlockChange(this, p);
        if (genLevel instanceof net.minecraft.server.level.WorldGenRegion region && mcc$connectsToNeighbours(state)) {
            // Neighbours may still be missing; the game fixes the shape when the chunk is finished, as for structures.
            BlockState replaced = region.getBlockState(p);
            TileEntityBridge.beforeSetBlock(this, p, state);
            boolean placed = region.setBlock(p, state, flags);
            if (placed) region.getChunk(p).markPosForPostprocessing(p);
            if (placed && genDeep && walls != null) walls.wrote(p, replaced);
            if (placed && asks && !walls.ask(p, new PlacedDeep(stood, state)) && DEEP_KEPT.get() == null) DEEP_KEPT.set(Boolean.FALSE);
            if (placed) mcc$fixSnowy(region, p, replaced, state);
            ensureGeneratedBlockEntity(region, p, state);
            if (placed) org.kylebeep.legacyconnector.v1_7_10.bridge.DeferredGenWrites.updateRedstoneWhenLoaded(region.getLevel(), p, state);
            org.kylebeep.legacyconnector.core.worldgen.GenAudit.write(placed ? (state.isAir() ? org.kylebeep.legacyconnector.core.worldgen.GenAudit.Outcome.APPLIED_AIR : org.kylebeep.legacyconnector.core.worldgen.GenAudit.Outcome.APPLIED) : org.kylebeep.legacyconnector.core.worldgen.GenAudit.Outcome.DROPPED_UNCHANGED);
            return placed;
        }
        BlockState before = genLevel instanceof net.minecraft.server.level.WorldGenRegion ? genLevel.getBlockState(p) : null;
        boolean spawner = state.is(net.minecraft.world.level.block.Blocks.SPAWNER) && org.kylebeep.legacyconnector.core.PlacedSpawner.made(before != null ? before : genLevel.getBlockState(p), state);
        // the block that stands here, set again with another metadata: it breaks and is added, and its tile entity is asked in between
        var again = org.kylebeep.legacyconnector.v1_7_10.adapter.SetAgain1710.begin(genLevel, p, state);
        boolean placed, liquid = org.kylebeep.legacyconnector.v1_7_10.bridge.StillLiquids1710.placing(p, block, state);
        try {
            if (again == null) TileEntityBridge.beforeSetBlock(this, p, state);
            placed = org.kylebeep.legacyconnector.core.NeighbourUpdates.setBlock(genLevel, p, state, flags);
        } finally {
            if (liquid) org.kylebeep.legacyconnector.v1_7_10.bridge.StillLiquids1710.placed();
            org.kylebeep.legacyconnector.v1_7_10.adapter.SetAgain1710.end(again);
        }
        if (placed) org.kylebeep.legacyconnector.core.ClickAim.wrote(genLevel, p, flags);
        if (placed && genDeep && walls != null && before != null) walls.wrote(p, before);
        if (placed && asks && !walls.ask(p, new PlacedDeep(stood, state)) && DEEP_KEPT.get() == null) DEEP_KEPT.set(Boolean.FALSE);
        if (placed && genLevel instanceof net.minecraft.server.level.WorldGenRegion region) {
            mcc$fixSnowy(region, p, before, state);
            mcc$tickGeneratedFluid(region, p, state);
            if (before != state) mcc$tickGeneratedFall(region, p, state);
            ensureGeneratedBlockEntity(region, p, state);
            org.kylebeep.legacyconnector.v1_7_10.bridge.DeferredGenWrites.updateRedstoneWhenLoaded(region.getLevel(), p, state);
            if (before != state) org.kylebeep.legacyconnector.core.worldgen.LegacyRailShapes.connect(region, p, state);
            // an unchanged block is no placement (1.7.10 returned false), and a callback writing itself again would not end
            if (before != state && placedBlock != null) mcc$generatedBlockAdded(placedBlock, x, y, z);
        }
        if (placed && spawner) org.kylebeep.legacyconnector.core.PlacedSpawner.pig(genLevel instanceof net.minecraft.server.level.WorldGenRegion region ? region.getChunk(p) : genLevel, p);
        org.kylebeep.legacyconnector.core.worldgen.GenAudit.write(placed ? (state.isAir() ? org.kylebeep.legacyconnector.core.worldgen.GenAudit.Outcome.APPLIED_AIR : org.kylebeep.legacyconnector.core.worldgen.GenAudit.Outcome.APPLIED) : org.kylebeep.legacyconnector.core.worldgen.GenAudit.Outcome.DROPPED_UNCHANGED);
        return placed;
    }

    /**
     * 1.7.10's liquids scheduled their first flow tick in {@code onBlockAdded}, which ran in world generation too; a generation region runs
     * no placement callbacks, so a source a generator set beside open air (a spring column on a cliff, a pit of lava) never flowed. Scheduled
     * only for a liquid with an open side, as a flow has nowhere to go otherwise.
     */
    public static void mcc$tickGeneratedFluid(net.minecraft.server.level.WorldGenRegion region, BlockPos p, BlockState state) {
        if (!(state.getBlock() instanceof net.minecraft.world.level.block.LiquidBlock)) return;
        var fluid = state.getFluidState();
        if (fluid.isEmpty()) return;
        boolean open = false;
        for (net.minecraft.core.Direction d : net.minecraft.core.Direction.values()) {
            if (d == net.minecraft.core.Direction.UP) continue;
            BlockPos n = p.relative(d);
            if (org.kylebeep.legacyconnector.core.worldgen.RegionChunks.readable(region, n.getX() >> 4, n.getZ() >> 4) && region.getBlockState(n).isAir()) {
                open = true;
                break;
            }
        }
        if (open) region.scheduleTick(p, fluid.getType(), fluid.getType().getTickDelay(region));
    }

    /**
     * The game's own sand, gravel and anvils scheduled their fall in {@code onBlockAdded}, in world generation too, so what a generator set
     * into the air came down. A generation region runs no {@code onPlace}; the tick waits in the chunk, with 1.7.10's delays (2, a dragon
     * egg 5). A mod's falling block does this through its own {@code onBlockAdded} ({@link #mcc$ownBlockAdded}).
     */
    public static void mcc$tickGeneratedFall(LevelAccessor region, BlockPos p, BlockState state) {
        if (state.getBlock() instanceof net.minecraft.world.level.block.FallingBlock falling) {
            region.scheduleTick(p, falling, falling instanceof net.minecraft.world.level.block.DragonEggBlock ? 5 : 2);
        }
    }

    private static final java.util.Map<Class<?>, Boolean> GENERATED_ON_ADDED = new java.util.concurrent.ConcurrentHashMap<>();
    private static final java.util.Set<Class<?>> FAILED_GENERATED_ADDED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** A mod's furnace, dispenser or chest whose write waited for its chunk and is placed while that chunk generates: turned as in {@code setBlock}. False for any other block. */
    public static boolean mcc$deferredFrontAdded(LevelAccessor region, BlockPos p, BlockState placed) {
        Block block = placed.hasBlockEntity() ? BlockBridge.rawLegacyBlock(placed) : null;
        if (block == null || block.mcc$vanilla != null || !(block instanceof legacyconnector.v1_7_10.net.minecraft.block.BlockFurnace
                || block instanceof legacyconnector.v1_7_10.net.minecraft.block.BlockDispenser || block instanceof legacyconnector.v1_7_10.net.minecraft.block.BlockChest)) return false;
        mcc$wrap(region).mcc$generatedBlockAdded(block, p.getX(), p.getY(), p.getZ());
        return true;
    }

    private static final java.util.Map<Class<?>, Boolean> GENERATED_INHERITED_ADDED = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * Whether a mod's block takes over an {@code onBlockAdded} that does something from the game's class it extends: sand schedules its fall, fire its
     * spreading, a torch falls off, TNT looks for power. {@code Block} and {@code BlockContainer} have an empty one.
     */
    private static boolean mcc$inheritsBlockAdded(Block block) {
        return block.mcc$vanilla == null && GENERATED_INHERITED_ADDED.computeIfAbsent(block.getClass(), c ->
                org.kylebeep.legacyconnector.v1_12_2.adapter.LegacyOverrideLookup1122.declaredBelow(c,
                        java.util.Set.of(Block.class, legacyconnector.v1_7_10.net.minecraft.block.BlockContainer.class), "onBlockAdded", World.class, int.class, int.class, int.class));
    }

    /**
     * Whether a write that waited runs the block's {@code onBlockAdded}: its own (a mod's, or a Forge fluid's) or one it inherits. Fronts and chests were
     * turned when the write was settled ({@link #mcc$deferredFrontAdded}).
     */
    public static boolean mcc$ownBlockAdded(Block block) {
        return mcc$declaresBlockAdded(block) || mcc$inheritsBlockAdded(block) && !(block instanceof legacyconnector.v1_7_10.net.minecraft.block.BlockFurnace
                || block instanceof legacyconnector.v1_7_10.net.minecraft.block.BlockDispenser || block instanceof legacyconnector.v1_7_10.net.minecraft.block.BlockChest);
    }

    private static boolean mcc$declaresBlockAdded(Block block) {
        return GENERATED_ON_ADDED.computeIfAbsent(block.getClass(), c -> block instanceof legacyconnector.v1_7_10.net.minecraftforge.fluids.BlockFluidBase
                || org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter.overrides(block, "onBlockAdded", World.class, int.class, int.class, int.class));
    }

    /** The own {@code onBlockAdded} of a mod block whose write waited for its chunk and was placed through that chunk's generation region. */
    public static void mcc$deferredAdded(LevelAccessor region, BlockPos p, Block block) {
        if (mcc$ownBlockAdded(block)) mcc$wrap(region).mcc$generatedBlockAdded(block, p.getX(), p.getY(), p.getZ());
    }

    /**
     * 1.7.10 ran {@code onBlockAdded} for every block written, in world generation too: a Forge fluid schedules its first flow
     * tick there, a mod's crystal takes the side it grows from, a mod's placeholder block replaces itself. A generation region
     * calls nothing, so it runs here for fluids and for mod blocks, whether the method is their own or the one of the game's class they extend.
     */
    private void mcc$generatedBlockAdded(Block block, int x, int y, int z) {
        if (!mcc$declaresBlockAdded(block)) {
            boolean torch = block instanceof legacyconnector.v1_7_10.net.minecraft.block.BlockTorch;
            boolean undirected = torch && getBlockMetadata(x, y, z) == 0; // finds its wall
            // the game's own (the write itself did the rest for them)
            boolean game = block instanceof legacyconnector.v1_7_10.net.minecraft.block.BlockRailBase || block instanceof legacyconnector.v1_7_10.net.minecraft.block.BlockFurnace
                    || block instanceof legacyconnector.v1_7_10.net.minecraft.block.BlockDispenser || block instanceof legacyconnector.v1_7_10.net.minecraft.block.BlockChest;
            if (!undirected && !game && !mcc$inheritsBlockAdded(block)) return;
            // these take themselves away when what holds them is missing; past the region nobody knows yet
            if (!undirected && (torch || block instanceof legacyconnector.v1_7_10.net.minecraft.block.BlockFire) && mcc$besideUnknown(pos(x, y, z))) return;
        }
        try {
            block.onBlockAdded(this, x, y, z);
        } catch (RuntimeException | LinkageError e) {
            if (FAILED_GENERATED_ADDED.add(block.getClass())) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/WorldGen").warn("onBlockAdded of the generated block {} failed (logged once)",
                        block.getClass().getName(), e);
            }
        }
    }


    /** Whether a neighbour of the place lies past the generation region: written by a later run, or waiting. */
    private boolean mcc$besideUnknown(BlockPos p) {
        for (net.minecraft.core.Direction d : net.minecraft.core.Direction.Plane.HORIZONTAL) if (outsideRegion(p.relative(d))) return true;
        return false;
    }

    /** A furnace, dispenser or lone chest faces away from the walls, whatever metadata came with the block ({@link org.kylebeep.legacyconnector.core.LegacyFrontFacing}). */
    private BlockState mcc$turnFromWalls(BlockPos p, BlockState state) {
        if (isRemote || !state.hasBlockEntity()) return state;
        LevelAccessor level = lvl();
        if (level.getBlockState(p) == state) return state; // the block and metadata already there: 1.7.10 did nothing
        return org.kylebeep.legacyconnector.core.LegacyFrontFacing.ignoringWritten(state, side -> {
            BlockPos at = p.relative(side);
            return !outsideRegion(at) && org.kylebeep.legacyconnector.core.LegacyFrontFacing.solidAt(level, at);
        });
    }

    /** A torch written without a direction hangs on the wall 1.7.10 picked for it ({@link org.kylebeep.legacyconnector.core.LegacyTorchSupport}). */
    private BlockState mcc$attachTorch(BlockPos p, BlockState state) {
        if (!org.kylebeep.legacyconnector.core.LegacyTorchSupport.standing(state)) return state;
        LevelAccessor level = lvl();
        return org.kylebeep.legacyconnector.core.LegacyTorchSupport.attach(state, p, (at, side) -> !outsideRegion(at) && org.kylebeep.legacyconnector.core.LegacyChunkRead.asked(level, at, () -> {
            var land = org.kylebeep.legacyconnector.core.worldgen.KeptLand.at(level, at);
            return land.hasChunkAt(at) && land.getBlockState(at).isFaceSturdy(land, at, side);
        }, false));
    }

    /**
     * 1.7.10 chests had no pairing state: two chests of one block side by side were one double chest (a generator's two {@code setBlock(..., chest, 0, 2)}
     * calls, Rubber Ducky Pond's chests). A modern chest holds the pairing as {@code type}, so the second lone chest placed next to a lone one is
     * written as the other half of a pair, both facing the way 1.7.10's {@code onBlockAdded} oriented them (see {@link org.kylebeep.legacyconnector.core.LegacyChestJoin}).
     * The partner is written first, without shape updates, in the world and in a generation region alike.
     */
    private BlockState mcc$pairChests(BlockPos p, BlockState state, int flags) {
        if (!(state.getBlock() instanceof net.minecraft.world.level.block.ChestBlock)) return state;
        try {
            var joined = org.kylebeep.legacyconnector.core.LegacyChestJoin.join(p, state, this::mcc$readForPairing,
                    at -> !outsideRegion(at) && org.kylebeep.legacyconnector.core.LegacyFrontFacing.solidAt(lvl(), at));
            if (joined == null) return state;
            mcc$writePartner(joined, flags);
            return joined.self();
        } catch (RuntimeException e) {
            return state;
        }
    }

    /** A legacy metadata write (a chest turned) must not split a pair: the halves turn together or stay. */
    private BlockState mcc$keepChestPair(BlockPos p, BlockState current, BlockState next, int flags) {
        if (!(current.getBlock() instanceof net.minecraft.world.level.block.ChestBlock) || next.getBlock() != current.getBlock()
                || !current.hasProperty(net.minecraft.world.level.block.ChestBlock.TYPE)
                || current.getValue(net.minecraft.world.level.block.ChestBlock.TYPE) == net.minecraft.world.level.block.state.properties.ChestType.SINGLE) {
            return next;
        }
        try {
            var joined = org.kylebeep.legacyconnector.core.LegacyChestJoin.reorient(p, current,
                    next.getValue(net.minecraft.world.level.block.ChestBlock.FACING), this::mcc$readForPairing);
            if (joined == null) return next;
            if (joined.partner() != mcc$readForPairing(joined.partnerPos())) mcc$writePartner(joined, flags);
            return joined.self();
        } catch (RuntimeException e) {
            return next;
        }
    }

    private BlockState mcc$readForPairing(BlockPos q) {
        return outsideRegion(q) ? null : org.kylebeep.legacyconnector.core.LegacyChunkRead.asked(lvl(), q, () -> lvl().getBlockState(q), null);
    }

    private void mcc$writePartner(org.kylebeep.legacyconnector.core.LegacyChestJoin.Joined joined, int flags) {
        int partnerFlags = (flags & ~net.minecraft.world.level.block.Block.UPDATE_NEIGHBORS) | net.minecraft.world.level.block.Block.UPDATE_CLIENTS
                | net.minecraft.world.level.block.Block.UPDATE_KNOWN_SHAPE;
        org.kylebeep.legacyconnector.core.NeighbourUpdates.setBlock(lvl(), joined.partnerPos(), joined.partner(), partnerFlags);
    }

    /**
     * A modern door keeps facing, open, hinge and powered in both halves; a 1.7.10 door kept facing and open in the lower half's
     * metadata and hinge and powered in the upper's (BlockDoor read the pair together). Legacy code writes the halves one at a
     * time (structures, ItemDoor.placeDoorBlock, mods' own doors), and a generation region runs no shape updates, so each half
     * would keep the defaults of what its metadata did not say (an upper half facing east, a lower half hinged left). When the
     * other half is already there, both are put together: facing and open from the lower half, hinge and powered from the upper.
     */
    private BlockState mcc$pairDoorHalves(BlockPos p, BlockState state) {
        if (state.getBlock() instanceof net.minecraft.world.level.block.DoublePlantBlock) return mcc$pairDoublePlant(p, state);
        if (!(state.getBlock() instanceof net.minecraft.world.level.block.DoorBlock)) return state;
        try {
            var halfProp = net.minecraft.world.level.block.DoorBlock.HALF;
            boolean upper = state.getValue(halfProp) == net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER;
            // Generators that leave out bit 8 write two lower halves on each other, which a modern door takes down at the first update
            if (!upper && lvl() instanceof net.minecraft.server.level.WorldGenRegion && !outsideRegion(p.below())) {
                BlockState under = lvl().getBlockState(p.below());
                if (under.getBlock() == state.getBlock() && under.getValue(halfProp) == net.minecraft.world.level.block.state.properties.DoubleBlockHalf.LOWER) {
                    return under.setValue(halfProp, net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER);
                }
            }
            BlockPos otherPos = upper ? p.below() : p.above();
            if (outsideRegion(otherPos)) return state;
            BlockState other = lvl().getBlockState(otherPos);
            if (other.getBlock() != state.getBlock() || other.getValue(halfProp) == state.getValue(halfProp)) return state;
            BlockState lower = upper ? other : state;
            BlockState top = upper ? state : other;
            BlockState pairedLower = lower.setValue(net.minecraft.world.level.block.DoorBlock.HINGE, top.getValue(net.minecraft.world.level.block.DoorBlock.HINGE))
                    .setValue(net.minecraft.world.level.block.DoorBlock.POWERED, top.getValue(net.minecraft.world.level.block.DoorBlock.POWERED));
            BlockState pairedUpper = pairedLower.setValue(halfProp, net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER);
            BlockState otherPaired = upper ? pairedLower : pairedUpper;
            // the partner first, without shape updates (they would copy the half not written yet)
            if (otherPaired != other) lvl().setBlock(otherPos, otherPaired, net.minecraft.world.level.block.Block.UPDATE_CLIENTS | net.minecraft.world.level.block.Block.UPDATE_KNOWN_SHAPE);
            return upper ? pairedUpper : pairedLower;
        } catch (RuntimeException e) {
            return state;
        }
    }

    /** See {@link org.kylebeep.legacyconnector.core.PlantHalves}. */
    private BlockState mcc$pairDoublePlant(BlockPos p, BlockState state) {
        try {
            return org.kylebeep.legacyconnector.core.PlantHalves.join(p, state, q -> outsideRegion(q) ? null : lvl().getBlockState(q),
                    (q, half) -> lvl().setBlock(q, half,
                            net.minecraft.world.level.block.Block.UPDATE_CLIENTS | net.minecraft.world.level.block.Block.UPDATE_KNOWN_SHAPE));
        } catch (RuntimeException e) {
            return state;
        }
    }

    /**
     * While a chunk is generated the game only records a stub for a placed block entity (it is created when the chunk is finished),
     * but legacy generators fetch the tile entity right after placing the block to fill it (chest loot, spawner mob).
     */
    private static void ensureGeneratedBlockEntity(net.minecraft.server.level.WorldGenRegion region, BlockPos p, BlockState state) {
        if (!state.hasBlockEntity()) return;
        var chunk = region.getChunk(p);
        // an unfinished chunk keeps the block entity of the block that stood here before; 1.7.10 made a new one for the new block: Chunk.func_150807_a
        // called breakBlock (a BlockContainer's takes the tile entity away) and then asked shouldRefresh, which says yes for another block
        var stale = chunk.getBlockEntity(p);
        if (stale != null && stale.getType().isValid(state) && !org.kylebeep.legacyconnector.core.LeftHost.replaced(stale, state)) {
            // the same block with another metadata: the tile entity made next is the one of the new metadata, and one that stays hears of it
            if (stale instanceof org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockEntity && stale.getBlockState() != state) stale.setBlockState(state);
            return;
        }
        if (stale != null) chunk.removeBlockEntity(p);
        var be = org.kylebeep.legacyconnector.core.SwappedTiles.make(p, state);
        if (be != null) chunk.setBlockEntity(be);
    }

    /**
     * Glass panes, iron bars, fences, walls and stairs keep their connections in the modern block state; 1.7.10 worked
     * them out while drawing, so legacy code (structure generators) only places the block and it would stand alone.
     * Doors are left out: their shape update removes a half placed before its partner.
     */
    public static boolean mcc$connectsToNeighbours(BlockState state) {
        var b = state.getBlock();
        return b instanceof net.minecraft.world.level.block.CrossCollisionBlock || b instanceof net.minecraft.world.level.block.WallBlock
                || b instanceof net.minecraft.world.level.block.StairBlock;
    }

    /**
     * This class's own {@code setBlock}, whatever a mod's world overrides. A chunk writes through these: 1.7.10's World called the chunk and the
     * chunk never the world, so a mod's stand-in world whose {@code setBlock} hands the block to its chunk must not be asked again by that chunk.
     */
    public static boolean mcc$ownSetBlock(World world, int x, int y, int z, Block block, int meta, int flags) {
        try {
            return (boolean) MCC$OWN_SET_BLOCK.invokeExact(world, x, y, z, block, meta, flags);
        } catch (RuntimeException | Error e) {
            throw e;
        } catch (Throwable t) {
            throw new IllegalStateException(t);
        }
    }

    /** This class's own {@code setBlockMetadataWithNotify}; see {@link #mcc$ownSetBlock}. */
    public static boolean mcc$ownSetMetadata(World world, int x, int y, int z, int meta, int flags) {
        try {
            return (boolean) MCC$OWN_SET_META.invokeExact(world, x, y, z, meta, flags);
        } catch (RuntimeException | Error e) {
            throw e;
        } catch (Throwable t) {
            throw new IllegalStateException(t);
        }
    }

    private static final java.lang.invoke.MethodHandle MCC$OWN_SET_BLOCK = mcc$own("setBlock", int.class, int.class, int.class, Block.class, int.class, int.class);
    private static final java.lang.invoke.MethodHandle MCC$OWN_SET_META = mcc$own("setBlockMetadataWithNotify", int.class, int.class, int.class, int.class, int.class);

    private static java.lang.invoke.MethodHandle mcc$own(String name, Class<?>... params) {
        try {
            return java.lang.invoke.MethodHandles.lookup().findSpecial(World.class, name, java.lang.invoke.MethodType.methodType(boolean.class, params), World.class);
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    public boolean setBlock(int x, int y, int z, Block block) {
        return setBlock(x, y, z, block, 0, 3);
    }

    /**
     * The block standing at a place, for shim code that needs its modern state. While this world is a generation region it is read there: a read of the
     * real level waits for a chunk that waits for this very generator, and the server stands still for good (Recurrent Complex turns the blocks of its
     * buildings, #770). A server level read from any other thread answers for loaded chunks only. Null where nothing can be read.
     */
    public BlockState mcc$standing(int x, int y, int z) {
        LevelAccessor here = lvl();
        if (here instanceof Level level && !(level instanceof ServerLevel s && !s.getServer().isSameThread())) return level.getBlockState(pos(x, y, z));
        BlockState far = mcc$farGenState(x, y, z);
        return far != null ? far : mcc$modernState(x, y, z);
    }

    /**
     * Puts another state of the block that stands at a place there (the block turned), by the same way {@link #mcc$standing} read it: into the generation
     * region while a chunk generates, and where the block itself still waits for its chunk, into what waits.
     */
    public void mcc$restate(int x, int y, int z, BlockState state) {
        LevelAccessor here = lvl();
        BlockPos p = pos(x, y, z);
        if (!(here instanceof net.minecraft.server.level.WorldGenRegion region)) {
            if (!(here instanceof Level level && level.isClientSide)) here.setBlock(p, state, net.minecraft.world.level.block.Block.UPDATE_ALL);
            return;
        }
        if (outsideRegion(p) || mcc$waitsInRegion(p)) {
            setBlockMetadataWithNotify(x, y, z, BlockBridge.legacyMeta(state), 2);
            return;
        }
        if (!org.kylebeep.legacyconnector.core.worldgen.InPlaceStructureGuard.allowWrite(region, p, state)) return;
        BlockState before = region.getBlockState(p);
        if (!region.setBlock(p, state, net.minecraft.world.level.block.Block.UPDATE_CLIENTS)) return;
        if (mcc$connectsToNeighbours(state)) region.getChunk(p).markPosForPostprocessing(p);
        if (WALLS.get() != null) WALLS.get().change(p, what -> what instanceof PlacedDeep d && before.is(d.written().getBlock()) ? new PlacedDeep(d.before(), state) : what);
    }

    public boolean setBlockMetadataWithNotify(int x, int y, int z, int meta, int flags) {
        if (mcc$level == null) return org.kylebeep.legacyconnector.v1_7_10.bridge.OwnWorlds1710.setMetadata(this, x, y, z, meta, flags);
        flags = mcc$flags(flags);
        if (isRemote) org.kylebeep.legacyconnector.v1_6_4.bridge.OneWorld125.wroteMeta(this, x, y, z, meta, flags);
        if (mcc$pastTheEdge(lvl(), x, y, z)) return false;
        mcc$loadForWrite(lvl(), x, z);
        BlockPos p = pos(x, y, z);
        if (outsideRegion(p)) {
            org.kylebeep.legacyconnector.core.worldgen.GenAudit.write(org.kylebeep.legacyconnector.core.worldgen.GenAudit.Outcome.DEFERRED);
            deferOutsideRegion(p, null, meta);
            return false;
        }
        // a wall left out until the run is over keeps the metadata written to it since (a dungeon mosses its stones afterwards)
        if (WALLS.get() != null) WALLS.get().change(p, what -> what instanceof LeftOut o ? new LeftOut(x, y, z, o.block(), meta, o.flags()) : what);
        if (mcc$waitsInRegion(p)) {
            return org.kylebeep.legacyconnector.v1_7_10.bridge.DeferredGenWrites.metaInReach(((net.minecraft.server.level.WorldGenRegion) lvl()).getLevel(), p, meta);
        }
        if (lvl() instanceof ServerLevel late) {
            var read = org.kylebeep.legacyconnector.core.LateWrites.chunk(late, p, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
            BlockState turned = read == null ? null : BlockBridge.withMeta(read.getBlockState(p), meta);
            if (turned != null) return org.kylebeep.legacyconnector.core.LateWrites.put(late, read, p, turned);
        }
        BlockState current = lvl().getBlockState(p);
        // a metadata change (a stair turned, a trapdoor opened) keeps the water of a waterlogged block
        BlockState next = BlockBridge.withMeta(current, meta);
        next = mcc$keepChestPair(p, current, next, flags);
        next = org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyWaterlogging.inWater(mcc$pairDoorHalves(p, next), lvl(), p);
        if (org.kylebeep.legacyconnector.core.UnloadingChunk.writing() && org.kylebeep.legacyconnector.core.UnloadingChunk.keepsMetadata(lvl(), p, next, flags)) return next != current;
        if (next == current) {
            if (org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesWorld.SET_BLOCK_PRE.listed()) org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesWorld.sameAgain(lvl(), p, next);
            return false;
        }
        if (!org.kylebeep.legacyconnector.core.worldgen.InPlaceStructureGuard.allowWrite(lvl(), p, next)) return false;
        BlockState written = next;
        int how = flags;
        boolean changed, liquid = org.kylebeep.legacyconnector.v1_7_10.bridge.StillLiquids1710.placing(p, null, next);
        try {
            changed = lvl() instanceof Level client && client.isClientSide()
                    ? org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockEntity.metadataWrite(() -> org.kylebeep.legacyconnector.core.NeighbourUpdates.setBlock(client, p, written, how))
                    : org.kylebeep.legacyconnector.core.NeighbourUpdates.setBlock(lvl(), p, next, flags);
        } finally {
            if (liquid) org.kylebeep.legacyconnector.v1_7_10.bridge.StillLiquids1710.placed();
        }
        // still the run's own block, now of another kind (each subtype is a block of its own)
        if (changed && WALLS.get() != null) WALLS.get().change(p, what -> what instanceof PlacedDeep d && current.is(d.written().getBlock()) ? new PlacedDeep(d.before(), written) : what);
        if (changed) org.kylebeep.legacyconnector.core.ClickAim.wrote(lvl(), p, flags);
        return changed;
    }

    /** As 1.7.10: {@code setBlock} with air, so a deep pass refuses it like its other air, and past the generation region it waits for its chunk. */
    public boolean setBlockToAir(int x, int y, int z) {
        return setBlock(x, y, z, legacyconnector.v1_7_10.net.minecraft.init.Blocks.air, 0, 3);
    }

    /**
     * Where 1.7.10's setBlock, setBlockMetadataWithNotify and (through getBlock's air) breakBlock did nothing before they took the chunk: past 30000000
     * blocks and above or below the world. The game's own calls look at the height only, and some of them (with Lithium) after they made the chunk.
     */
    private static boolean mcc$pastTheEdge(LevelAccessor level, int x, int y, int z) {
        return level instanceof Level && (x < -30000000 || z < -30000000 || x >= 30000000 || z >= 30000000 || level.isOutsideBuildHeight(y));
    }

    /** {@code func_147480_a}: break a block, optionally dropping its items. */
    public boolean breakBlock(int x, int y, int z, boolean drop) {
        if (mcc$level == null) return org.kylebeep.legacyconnector.v1_7_10.bridge.OwnWorldReads1710.breakBlock(this, x, y, z, drop);
        if (outsideRegion(pos(x, y, z)) || mcc$pastTheEdge(lvl(), x, y, z)) return false;
        mcc$replacesWaiting(lvl(), pos(x, y, z));
        TileEntityBridge.beforeBlockChange(this, pos(x, y, z));
        return org.kylebeep.legacyconnector.core.BreakExperience.destroyWithout(lvl(), pos(x, y, z), drop);
    }

    @Override
    public boolean isAirBlock(int x, int y, int z) {
        if (mcc$level == null) return getBlock(x, y, z).isAir(this, x, y, z);
        GenerationReads reads = mcc$reads;
        if (reads != null && reads.mine() && MCC_OWN_ACTIVE.get() == 0 && (x != 0 || y != 0 || z != 0)) { // the origin has a rule of its own, below
            BlockState read = reads.state(x, y, z);
            if (read != null) return mcc$isAir(read, x, y, z);
        }
        if (mcc$aboveLegacyTop(y)) return true;
        if (mcc$aboveDeepLayer(y)) return false;
        int under = mcc$underWorld(y);
        if (under != 0) return under == 2;
        BlockState far = mcc$farGenState(x, y, z);
        // a chunk that is not ready is air, as for getBlock: the level would generate it on the server thread and wait (a world-tick
        // generator's cluster reaching past the generated chunks stood the server still for seconds each time a player moved)
        if (far == null && unloaded(x, z) && (far = mcc$keptState(x, y, z)) == null) return true;
        BlockState offThread = far != null ? far : mcc$offThreadState(x, y, z);
        BlockState state = offThread != null ? offThread : lvl().getBlockState(pos(x, y, z));
        return mcc$isAir(state, x, y, z) && !mcc$bedrockFloor(x, y, z, state);
    }

    /** A mod's block says itself whether it is air. */
    private boolean mcc$isAir(BlockState state, int x, int y, int z) {
        if (!(state.getBlock() instanceof org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter)) return state.isAir();
        Block block = BlockBridge.legacyBlock(state);
        return block == null ? state.isAir() : block.isAir(this, x, y, z);
    }

    public boolean blockExists(int x, int y, int z) {
        if (mcc$level == null) return y >= 0 && y < 256 && chunkExists(x >> 4, z >> 4);
        // 1.7.10 had a chunk with its terrain or none. A generation region also names chunks up to eight away that hold nothing yet: a generator that spreads
        // block by block until the next chunk is missing (a sheet of stone along the rock faces) went on there over the predicted terrain, which has no
        // surface, caves or reshaping of a mod, and its blocks stood in the air and the water once the real terrain was made.
        GenerationReads reads = mcc$reads;
        if (reads != null && !reads.mine()) reads = null;
        if (reads != null && reads.exists(x, z)) return true;
        if (lvl() instanceof net.minecraft.server.level.WorldGenRegion region) {
            boolean made = org.kylebeep.legacyconnector.core.worldgen.RegionChunks.madeForPopulation(region, x >> 4, z >> 4);
            if (made && reads != null) reads.rememberExists(x, z);
            return made;
        }
        return mcc$hasChunkAt(pos(x, y, z)) || mcc$kept(x >> 4, z >> 4) != null;
    }

    public boolean checkChunksExist(int x1, int y1, int z1, int x2, int y2, int z2) {
        if (mcc$level == null) { // a world of a mod's own
            if (y2 < 0 || y1 >= 256) return false;
            for (int cx = x1 >> 4; cx <= x2 >> 4; cx++) {
                for (int cz = z1 >> 4; cz <= z2 >> 4; cz++) if (!chunkExists(cx, cz)) return false;
            }
            return true;
        }
        if (y2 < mcc$buildBottom() || y1 >= lvl().getMaxBuildHeight()) return false; // wholly above or below the world
        if (lvl() instanceof ServerLevel sl) {
            for (int cx = Math.min(x1, x2) >> 4; cx <= Math.max(x1, x2) >> 4; cx++) {
                for (int cz = Math.min(z1, z2) >> 4; cz <= Math.max(z1, z2) >> 4; cz++) if (!mcc$isThere(sl, cx, cz)) return false;
            }
            return true;
        }
        return lvl().hasChunksAt(x1, z1, x2, z2);
    }

    public boolean doChunksNearChunkExist(int x, int y, int z, int range) {
        return checkChunksExist(x - range, y - range, z - range, x + range, y + range, z + range);
    }

    /** A mod's own world answers these for the chunks its provider has; anywhere else the asker's own answer holds. */
    private boolean mcc$ownLand(int x, int z) {
        if (mcc$ownChunks == null || x < -30000000 || z < -30000000 || x >= 30000000 || z >= 30000000) return false;
        var chunk = mcc$ownChunks.provideChunk(x >> 4, z >> 4);
        return chunk != null && !chunk.isEmpty();
    }

    public boolean isBlockNormalCubeDefault(int x, int y, int z, boolean def) {
        if (mcc$level == null) return mcc$ownLand(x, z) ? getBlock(x, y, z).isNormalCube(this, x, y, z) : def;
        int under = mcc$underWorld(y);
        if (under != 0) return under == 1;
        BlockPos p = pos(x, y, z);
        var land = mcc$land(p);
        return land == null ? def : org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockCore.normalCube(land, p, land.getBlockState(p));
    }

    public boolean isBlockFullCube(int x, int y, int z) {
        if (mcc$level == null) {
            var box = getBlock(x, y, z).getCollisionBoundingBoxFromPool(this, x, y, z);
            return box != null && box.getAverageEdgeLength() >= 1.0D;
        }
        int under = mcc$underWorld(y);
        if (under != 0) return under == 1;
        BlockPos p = pos(x, y, z);
        var land = mcc$land(p); // as the other solidity checks: an unready chunk is waited for only in a tile entity's tick
        return land != null && land.getBlockState(p).isCollisionShapeFullBlock(land, p);
    }

    @Override
    public boolean isSideSolid(int x, int y, int z, ForgeDirection side, boolean defaultValue) {
        if (mcc$level == null) return mcc$ownLand(x, z) ? getBlock(x, y, z).isSideSolid(this, x, y, z, side) : defaultValue;
        int under = mcc$underWorld(y);
        if (under != 0) return under == 1;
        BlockPos p = pos(x, y, z);
        var land = mcc$land(p);
        if (land == null) return defaultValue;
        Boolean game = Block.mcc$gameSideSolid(getBlock(x, y, z), this, x, y, z, side);
        if (game != null) return game;
        Direction d = side.mcc$modern();
        return d != null && org.kylebeep.legacyconnector.core.SolidFaces.isSideSolid(land.getBlockState(p), land, p, d);
    }

    public boolean isSideSolid(int x, int y, int z, ForgeDirection side) {
        return isSideSolid(x, y, z, side, false);
    }

    public static boolean doesBlockHaveSolidTopSurface(IBlockAccess world, int x, int y, int z) {
        return world.isSideSolid(x, y, z, ForgeDirection.UP, false);
    }

    public Block getTopBlock(int x, int z) {
        // 1.7.10 went up from y 63 to the first block with air above it: the ground under a tree, and air where the ground is lower
        int y = 63;
        while (!isAirBlock(x, y + 1, z)) y++;
        return getBlock(x, y, z);
    }

    /**
     * Height of the first block that stops motion or holds fluid, scanning down the column. While a chunk is being
     * generated only the generation heightmaps exist (MOTION_BLOCKING reads as unprimed there), so decoration and
     * structure code that asks for the surface must be answered from the blocks themselves.
     */
    private int surface(int x, int z, Heightmap.Types type) {
        return mcc$legacySurface(modernSurface(x, z, type));
    }

    private int modernSurface(int x, int z, Heightmap.Types type) {
        net.minecraft.world.level.LevelReader level = org.kylebeep.legacyconnector.core.worldgen.KeptLand.or(lvl(), x >> 4, z >> 4);
        if (level == null) return lvl().getSeaLevel(); // a region without the chunk
        if (level instanceof net.minecraft.server.level.WorldGenRegion region) {
            BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
            boolean floor = type == Heightmap.Types.OCEAN_FLOOR;
            boolean noLeaves = type == Heightmap.Types.MOTION_BLOCKING_NO_LEAVES;
            for (int y = region.getMaxBuildHeight() - 1; y >= region.getMinBuildHeight(); y--) {
                var state = region.getBlockState(p.set(x, y, z));
                if (state.isAir()) continue;
                if (floor) {
                    if (org.kylebeep.legacyconnector.v1_7_10.bridge.SurfaceBlocks.ground(this, state, x, legacyY(y), z)) return y + 1;
                    continue;
                }
                if (noLeaves && org.kylebeep.legacyconnector.v1_7_10.bridge.SurfaceBlocks.leaves(state)) continue;
                if (type == Heightmap.Types.WORLD_SURFACE || org.kylebeep.legacyconnector.v1_7_10.bridge.SurfaceBlocks.blocksMovement(state)
                        || !state.getFluidState().isEmpty()) return y + 1;
            }
            return region.getMinBuildHeight();
        }
        // (getTopSolidOrLiquidBlock and getPrecipitationHeight; getHeightValue answered 0 before it came here)
        // a server chunk that is not ready: its height is read without waiting for it (sea level), as for blocks (unloaded()), except inside
        // one explicit action (MCC_LOAD_ON_READ: a teleporter, a command, a player's packet), where 1.7.10 loaded the chunk and the player
        // needs the real ground. The modern level answers the bottom of the world for a chunk it has not loaded, so load it first.
        var kept = level instanceof ServerLevel sl && !mcc$chunkReady(sl, x >> 4, z >> 4) ? org.kylebeep.legacyconnector.core.ReadyChunks.atHand(sl, x >> 4, z >> 4) : null;
        net.minecraft.world.level.BlockGetter land = kept != null ? kept : level;
        if (kept == null && level instanceof ServerLevel sl && !mcc$chunkReady(sl, x >> 4, z >> 4)) {
            if (!mcc$mayLoadChunks(sl) || !org.kylebeep.legacyconnector.core.worldgen.LegacySearches.mayLoad(sl, x >> 4, z >> 4)) return sl.getSeaLevel();
            if (mcc$loadNow(sl, x >> 4, z >> 4) == null) return sl.getSeaLevel();
        }
        if (type == Heightmap.Types.OCEAN_FLOOR) {
            // down from the top of the column (a client level keeps no ocean floor heightmap): the first block that blocks movement and is no leaves
            int min = level.getMinBuildHeight();
            BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
            for (int y = mcc$top(level, kept, Heightmap.Types.MOTION_BLOCKING, x, z) - 1; y >= min; y--) {
                var state = land.getBlockState(p.set(x, y, z));
                if (org.kylebeep.legacyconnector.v1_7_10.bridge.SurfaceBlocks.ground(this, state, x, legacyY(y), z)) return y + 1;
            }
            return min;
        }
        int top = mcc$top(level, kept, type, x, z);
        if (type != Heightmap.Types.MOTION_BLOCKING) return top;
        // the modern map also counts hosted blocks of a passable material that have a collision box
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int min = level.getMinBuildHeight(); top > min; top--) {
            var state = land.getBlockState(p.set(x, top - 1, z));
            if (org.kylebeep.legacyconnector.v1_7_10.bridge.SurfaceBlocks.blocksMovement(state) || !state.getFluidState().isEmpty()) break;
        }
        return top;
    }

    private static int mcc$top(net.minecraft.world.level.LevelReader level, net.minecraft.world.level.chunk.LevelChunk kept, Heightmap.Types type, int x, int z) {
        return kept != null ? kept.getHeight(type, x & 15, z & 15) + 1 : level.getHeight(type, x, z);
    }

    /**
     * 1.7.10's {@code Chunk.heightMap} of a column, as a modern height: above the topmost block that takes light away. Glass, torches, flowers and a
     * mod's clear blocks do not count, cobwebs do. The top block of any kind bounds it from above, so mostly one block is read.
     */
    private int mcc$modernLightHeight(int x, int z) {
        var level = org.kylebeep.legacyconnector.core.worldgen.KeptLand.or(lvl(), x >> 4, z >> 4);
        int y = modernSurface(x, z, Heightmap.Types.WORLD_SURFACE);
        if (level == null) return y;
        net.minecraft.world.level.BlockGetter land = level;
        if (level instanceof ServerLevel sl && !mcc$chunkReady(sl, x >> 4, z >> 4)) {
            land = org.kylebeep.legacyconnector.core.ReadyChunks.atHand(sl, x >> 4, z >> 4);
            if (land == null) return y; // sea level, for a chunk that is not read
        }
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int min = level.getMinBuildHeight(); y > min; y--) {
            var state = land.getBlockState(p.set(x, y - 1, z));
            if (org.kylebeep.legacyconnector.v1_7_10.bridge.SurfaceBlocks.dimsLight(this, land, state, p, legacyY(y - 1))) break;
        }
        return y;
    }

    private int mcc$lightHeight(int x, int z) {
        return mcc$legacySurface(mcc$modernLightHeight(x, z));
    }

    /** A chunk that a mod holds and the level has not got ready: one resting at an earlier step beside a player's land, or one the game has let go of. */
    private boolean mcc$notReady(net.minecraft.world.level.chunk.ChunkAccess held) {
        return held != null && lvl() instanceof ServerLevel sl && !mcc$chunkReady(sl, held.getPos().x, held.getPos().z);
    }

    /**
     * {@code Chunk.getHeightValue} of a chunk a mod holds. 1.7.10's chunk said it from its own table, also where the world, which asks whether the chunk
     * exists, answered 0. Read from the blocks: the chunk's height maps may not be made yet, and asking would make them under the hands of a worker.
     */
    public int mcc$heightIn(net.minecraft.world.level.chunk.ChunkAccess held, int x, int z) {
        if (!mcc$notReady(held) || mcc$loadedBefore((ServerLevel) lvl(), x >> 4, z >> 4)) return getHeightValue(x, z);
        return mcc$topIn(held, x, z, (state, p) -> org.kylebeep.legacyconnector.v1_7_10.bridge.SurfaceBlocks.dimsLight(this, held, state, p, legacyY(p.getY())), 0);
    }

    /** {@code Chunk.getPrecipitationHeight} of such a chunk: above the first block that blocks movement or is a liquid. */
    public int mcc$rainHeightIn(net.minecraft.world.level.chunk.ChunkAccess held, int x, int z) {
        if (!mcc$notReady(held)) return getPrecipitationHeight(x, z);
        return mcc$topIn(held, x, z, (state, p) -> org.kylebeep.legacyconnector.v1_7_10.bridge.SurfaceBlocks.blocksMovement(state) || !state.getFluidState().isEmpty(),
                org.kylebeep.legacyconnector.core.worldgen.WorldFloor.NO_BLOCK);
    }

    private int mcc$topIn(net.minecraft.world.level.chunk.ChunkAccess held, int x, int z, java.util.function.BiPredicate<BlockState, BlockPos> counts, int none) {
        int section = held.getHighestFilledSectionIndex();
        if (section < 0) return none;
        var p = new BlockPos.MutableBlockPos();
        for (int y = (held.getSectionYFromSectionIndex(section) << 4) + 15, min = held.getMinBuildHeight(); y >= min; y--) {
            if (counts.test(held.getBlockState(p.set(x, y, z)), p)) return mcc$legacySurface(y + 1);
        }
        return none;
    }

    /**
     * Whether such a chunk has a block there that never has a tile entity. 1.7.10's chunk looked at its own block first and said null; the level would load
     * the chunk and wait for it to say the same.
     */
    public boolean mcc$noTileIn(net.minecraft.world.level.chunk.ChunkAccess held, int x, int y, int z) {
        if (!mcc$notReady(held)) return false;
        BlockPos p = pos(x, y, z);
        if (held.isOutsideBuildHeight(p)) return true;
        BlockState state = held.getBlockState(p);
        if (state.hasBlockEntity() || org.kylebeep.legacyconnector.core.flatten.ToldByTile.alone(state)
                || state.getBlock() instanceof net.minecraft.world.WorldlyContainerHolder) return false;
        Block block = BlockBridge.legacyBlock(state);
        return block == null || !block.hasTileEntity(BlockBridge.legacyMeta(state));
    }

    public int getHeightValue(int x, int z) {
        if (mcc$level == null) return org.kylebeep.legacyconnector.v1_7_10.bridge.OwnWorldReads1710.height(this, x, z);
        if (x < -30000000 || z < -30000000 || x >= 30000000 || z >= 30000000) return 64;
        // also while land is made: a chunk that is not loaded, or has no land yet, answered 0; it was not made for this
        if (lvl() instanceof net.minecraft.server.level.WorldGenRegion region) {
            var land = org.kylebeep.legacyconnector.core.worldgen.KeptLand.or(region, x >> 4, z >> 4);
            if (land == null || land == region && !org.kylebeep.legacyconnector.core.worldgen.RegionChunks.hasLand(region, x >> 4, z >> 4)) return 0;
        }
        if (lvl() instanceof ServerLevel sl && !mcc$isThere(sl, x >> 4, z >> 4) && org.kylebeep.legacyconnector.core.ReadyChunks.told(sl, x >> 4, z >> 4) == null && !mcc$loadedBefore(sl, x >> 4, z >> 4)) return 0;
        return mcc$lightHeight(x, z);
    }

    /**
     * 1.7.10's getHeightValue never loaded a chunk: it asked chunkExists and answered 0. Inside one explicit action (a teleporter, a command, a player's
     * packet or click) or a tile entity's own tick (where its other reads wait too) a chunk that is not ready here is loaded for it only where the old game had it loaded at that moment:
     * <ul>
     * <li>round a player ({@code PlayerManager.getOrCreateChunkWatcher} called {@code loadChunk} at once) or held by a ticket
     * ({@code ForgeChunkManager.forceChunk}): the modern game has asked for it and makes it later;</li>
     * <li>the overworld within 128 blocks of the spawn ({@code MinecraftServer.initialWorldChunkLoad} loaded it, {@code ChunkProviderServer.dropChunk} kept it).</li>
     * </ul>
     * Not for a teleporter as such: {@code transferEntityToWorld} called {@code placeInPortal} before {@code spawnEntityInWorld} loaded the arrival chunk. A
     * chunk its portal search has read blocks of is loaded by that read, here as there.
     */
    private static boolean mcc$loadedBefore(ServerLevel sl, int cx, int cz) {
        if (!mcc$heldLoaded(sl, cx, cz)) return false;
        if (mcc$tileWaits(sl, cx, cz)) return true;
        return mcc$mayLoadChunks(sl) && org.kylebeep.legacyconnector.core.worldgen.LegacySearches.mayLoad(sl, cx, cz) && mcc$loadNow(sl, cx, cz) != null;
    }

    private static boolean mcc$heldLoaded(ServerLevel sl, int cx, int cz) {
        if (sl.getChunkSource().hasChunk(cx, cz) || org.kylebeep.legacyconnector.core.LegacyChunkLoading.pending(sl, cx, cz)) return true;
        if (sl.dimension() != Level.OVERWORLD) return false;
        BlockPos spawn = sl.getSharedSpawnPos();
        return Math.abs(cx * 16 + 8 - spawn.getX()) <= 128 && Math.abs(cz * 16 + 8 - spawn.getZ()) <= 128;
    }

    public int getTopSolidOrLiquidBlock(int x, int z) {
        if (mcc$level == null) return org.kylebeep.legacyconnector.v1_7_10.bridge.OwnWorldReads1710.ground(this, x, z);
        // 1.7.10 went down to the first block that blocks movement and is no leaves or foliage: despite the name, through water and lava, so
        // under the sea the answer is one above the sea floor (sea-floor features and the vanilla sand, clay and gravel patches go there)
        return mcc$topOrNone(x, z, Heightmap.Types.OCEAN_FLOOR);
    }

    /** {@link #surface}, or 1.7.10's -1 for a column without such a block (the End's void); its height map said 0 there, as getHeightValue does. */
    private int mcc$topOrNone(int x, int z, Heightmap.Types type) {
        mcc$awaitInTick(x, z); // these two loaded the chunk; getHeightValue did not
        int modern = modernSurface(x, z, type);
        if (modern <= lvl().getMinBuildHeight()) return org.kylebeep.legacyconnector.core.worldgen.WorldFloor.NO_BLOCK;
        return mcc$legacySurface(modern);
    }

    public int getPrecipitationHeight(int x, int z) {
        if (mcc$level == null) return org.kylebeep.legacyconnector.v1_7_10.bridge.OwnWorldReads1710.rainHeight(this, x, z);
        if (org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesGen.PRECIPITATION_STOP.listed() && !inDeepPass()) {
            int hooked = mcc$precipitationHeightHooked(x, z);
            if (hooked != Integer.MIN_VALUE) return hooked;
        }
        return mcc$topOrNone(x, z, Heightmap.Types.MOTION_BLOCKING);
    }

    /**
     * 1.7.10's Chunk.getPrecipitationHeight with its coremod place (CoremodSitesGen.PRECIPITATION_STOP): down the column from the top
     * block, the first block the hook says stops rain and snow; the top is one above it. {@code Integer.MIN_VALUE} when no hook is
     * callable or the chunk is not ready (the plain surface answers then).
     */
    private int mcc$precipitationHeightHooked(int x, int z) {
        if (!org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesGen.PRECIPITATION_STOP.active()) return Integer.MIN_VALUE;
        LevelAccessor level = lvl();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, 0, z);
        if (!mcc$readable(p)) return Integer.MIN_VALUE;
        legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk chunk = mcc$chunkOrNull(x >> 4, z >> 4);
        if (chunk == null) return Integer.MIN_VALUE;
        int min = level.getMinBuildHeight();
        // the top non-air block: generation regions have no primed WORLD_SURFACE heightmap, so they scan from the top of the world
        int start = level instanceof net.minecraft.server.level.WorldGenRegion ? level.getMaxBuildHeight() - 1
                : level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1;
        for (int y = start; y >= min; y--) {
            var state = level.getBlockState(p.setY(y));
            if (state.isAir()) continue; // air neither blocks movement nor is liquid: 1.7.10's loop passed it by
            boolean stops = org.kylebeep.legacyconnector.v1_7_10.bridge.SurfaceBlocks.blocksMovement(state) || !state.getFluidState().isEmpty();
            Block block = org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge.legacyBlock(state);
            if (block != null) stops = org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesGen.precipitationStops(chunk, block, x & 15, legacyY(y), z & 15, stops);
            if (stops) return legacyY(y + 1);
        }
        return org.kylebeep.legacyconnector.core.worldgen.WorldFloor.NO_BLOCK;
    }

    public boolean canBlockSeeTheSky(int x, int y, int z) {
        if (mcc$level == null) return org.kylebeep.legacyconnector.v1_7_10.bridge.OwnWorldReads1710.seesSky(this, x, y, z);
        if (inDeepPass() && !shiftedPass()) return false; // the deep layer is buried (see mcc$aboveDeepLayer)
        BlockPos p = pos(x, y, z);
        // a chunk a generator cannot reach is 1.7.10's EmptyChunk: no sky; asking its height would write a crash report first
        var land = org.kylebeep.legacyconnector.core.worldgen.KeptLand.or(lvl(), x >> 4, z >> 4);
        if (land == null) return false;
        mcc$awaitInTick(x, z);
        boolean sky;
        // a chunk being generated has no light yet (the modern engine lights it after the features) and canSeeSky reads the sky light:
        // the heightmap answers, as the legacy height map did (#326: flowers of legacy decorators never generated)
        if (land instanceof net.minecraft.server.level.WorldGenRegion) sky = p.getY() >= mcc$modernLightHeight(p.getX(), p.getZ());
        else sky = land.canSeeSky(p);
        // 1.7.10 asked the chunk (Chunk.canBlockSeeTheSky), a coremod place: the hook answers, its default being this answer
        if (org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesGen.CAN_SEE_SKY.listed()) {
            sky = org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesGen.canSeeSky(this, mcc$chunkOrNull(x >> 4, z >> 4), x, y, z, sky);
        }
        return sky;
    }

    /** Brightness 0..1 (light level scaled by the dimension's ambient light curve). */
    public float getLightBrightness(int x, int y, int z) {
        if (mcc$level == null) return org.kylebeep.legacyconnector.v1_7_10.bridge.OwnWorldReads1710.brightness(this, x, y, z);
        return lvl().getLightLevelDependentMagicValue(pos(x, y, z));
    }

    public int getBlockLightValue(int x, int y, int z) {
        if (mcc$level == null) return getBlockLightValue_do(x, y, z, true);
        if (lvl() instanceof net.minecraft.server.level.WorldGenRegion) return getFullBlockLightValue(x, y, z);
        mcc$awaitInTick(x, z);
        return lvl().getMaxLocalRawBrightness(pos(x, y, z));
    }

    public int getSavedLightValue(EnumSkyBlock type, int x, int y, int z) {
        if (mcc$level == null) return org.kylebeep.legacyconnector.v1_7_10.bridge.OwnWorldReads1710.saved(this, type, x, y, z);
        if (type == EnumSkyBlock.Sky && lvl() instanceof net.minecraft.server.level.WorldGenRegion) return mcc$unlitSky(x, y, z);
        return lvl().getBrightness(type == EnumSkyBlock.Sky ? net.minecraft.world.level.LightLayer.SKY : net.minecraft.world.level.LightLayer.BLOCK, pos(x, y, z));
    }

    /** Re-checks the light at a block: mods call it when a tile entity changes the light its block gives. */
    public boolean updateAllLightTypes(int x, int y, int z) {
        boolean sky = mcc$get$provider(this) != null && !mcc$get$provider(this).hasNoSky && updateLightByType(EnumSkyBlock.Sky, x, y, z);
        return updateLightByType(EnumSkyBlock.Block, x, y, z) | sky;
    }

    /** The handler a mod gave this world, else the one of the save the level belongs to. The game itself saves its levels its own way. */
    public legacyconnector.v1_7_10.net.minecraft.world.storage.ISaveHandler getSaveHandler() {
        var given = mcc$givenSaveHandler;
        return given != null ? given : mcc$gameSaveHandler();
    }

    /** The handler of the save the level belongs to, whatever a mod put into the field. */
    public legacyconnector.v1_7_10.net.minecraft.world.storage.SaveHandler mcc$gameSaveHandler() {
        Level level = mcc$fullLevel();
        net.minecraft.server.MinecraftServer server = level instanceof ServerLevel s ? s.getServer() : null;
        // a client world in single player (1.2.5-1.6.4 mods read Minecraft.theWorld.saveHandler to find the save folder): the integrated server's
        if (server == null && level != null && level.isClientSide() && net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) server = ClientServers.integrated();
        if (server == null) return new legacyconnector.v1_7_10.net.minecraft.world.storage.SaveHandler(new java.io.File("."), ".");
        return mcc$anvil(server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT));
    }

    /** The game's own kind of handler (mods cast to it to find a dimension's folder), for a world folder whose path ends in "/." */
    static legacyconnector.v1_7_10.net.minecraft.world.storage.SaveHandler mcc$anvil(java.nio.file.Path root) {
        java.nio.file.Path world = root.normalize();
        java.io.File saves = world.getParent() == null ? new java.io.File(".") : world.getParent().toFile();
        return new legacyconnector.v1_7_10.net.minecraft.world.chunk.storage.AnvilSaveHandler(saves, world.getFileName() == null ? "" : world.getFileName().toString(), true);
    }

    /** Client-only lookup in its own class: a dedicated server must never load the client classes. */
    private static final class ClientServers {
        static net.minecraft.server.MinecraftServer integrated() {
            var server = net.minecraft.client.Minecraft.getInstance().getSingleplayerServer();
            // the client lets go of the server before it stops, and that is when mods save
            return server != null ? server : net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        }
    }

    /** The {@code saveHandler} field of 1.2.5 to 1.7.10's World (a phantom, see {@link #saveHandler}). */
    public static legacyconnector.v1_7_10.net.minecraft.world.storage.ISaveHandler mcc$get$saveHandler(World w) {
        return w.getSaveHandler();
    }

    public static void mcc$set$saveHandler(World w, legacyconnector.v1_7_10.net.minecraft.world.storage.ISaveHandler handler) {
        w.mcc$givenSaveHandler = handler;
    }

    /** Whether the player may break blocks here; the provider decides (by default {@link #canMineBlockBody}: spawn protection). */
    public boolean canMineBlock(EntityPlayer player, int x, int y, int z) {
        return mcc$get$provider(this).canMineBlock(player, x, y, z);
    }

    public float getWeightedThunderStrength(float partialTicks) {
        Level level = mcc$liveLevel();
        return level == null ? 0.0F : level.getThunderLevel(partialTicks);
    }

    /**
     * The light at a block without the night's darkening (legacy {@code Chunk.getBlockLightValue(x, y, z, 0)}): 1.6.4 plants test it
     * ({@code >= 8}), so the darkened value made them drop under any roof at night (#326). In a chunk being generated, which has no light
     * yet, it is what the legacy sky map had ({@link org.kylebeep.legacyconnector.core.worldgen.GenerationLight}).
     */
    public int getFullBlockLightValue(int x, int y, int z) {
        if (mcc$level == null) return org.kylebeep.legacyconnector.v1_7_10.bridge.OwnWorldReads1710.fullLight(this, x, y, z);
        var land = org.kylebeep.legacyconnector.core.worldgen.KeptLand.or(lvl(), x >> 4, z >> 4);
        if (land == null) return 0; // as 1.7.10's EmptyChunk
        mcc$awaitInTick(x, z);
        BlockPos p = pos(x, y, z);
        return land instanceof net.minecraft.server.level.WorldGenRegion ? org.kylebeep.legacyconnector.core.worldgen.GenerationLight.at(lvl(), p) : land.getRawBrightness(p, 0);
    }

    /** The sky light in a chunk being generated; full where no chunk is (1.7.10's EmptyChunk and its missing sections answered the default). */
    private int mcc$unlitSky(int x, int y, int z) {
        var land = org.kylebeep.legacyconnector.core.worldgen.KeptLand.or(lvl(), x >> 4, z >> 4);
        if (land == null) return 15;
        return land instanceof net.minecraft.server.level.WorldGenRegion ? org.kylebeep.legacyconnector.core.worldgen.GenerationLight.sky(lvl(), pos(x, y, z))
                : land.getBrightness(net.minecraft.world.level.LightLayer.SKY, pos(x, y, z));
    }

    @Override
    public int getLightBrightnessForSkyBlocks(int x, int y, int z, int min) {
        if (mcc$level == null) return org.kylebeep.legacyconnector.v1_7_10.bridge.OwnWorldReads1710.packed(this, x, y, z, min);
        BlockPos p = pos(x, y, z);
        var level = lvl();
        int sky = mcc$skyLightAt(y, level.getMaxBuildHeight(), level.dimensionType().hasSkyLight(),
                level.getBrightness(net.minecraft.world.level.LightLayer.SKY, p));
        int block = Math.max(min, level.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, p));
        return sky << 20 | block << 4;
    }

    static int mcc$skyLightAt(int y, int maxBuildHeight, boolean hasSkyLight, int sampled) {
        return y >= maxBuildHeight && hasSkyLight ? 15 : sampled;
    }

    /**
     * The world's height for legacy code: the modern level's top (320 in the overworld, 256 in the nether, end and mod dimensions)
     * where players act, so checks like RotaryCraft's {@code y < world.provider.getHeight() - 1} allow the whole build range.
     * Generation views keep 1.7.10's 256: generators pick heights with {@code nextInt(world.getHeight())}. So does every deep pass of a generator whose ores
     * are spread (each pass has to draw the same veins); one that is not spread fills the shifted column up to the modern top (CustomOreGen #82).
     */
    @Override
    public int getHeight() {
        if (shiftedPass() && org.kylebeep.legacyconnector.core.worldgen.OreSpread.enabled()) return 256;
        return mcc$buildTop();
    }

    /**
     * The lowest y blocks can be at: the modern level's bottom (-64 in the overworld), 0 in generation views (legacy generators
     * see 0..255; the deep pass shifts the world so that 0 is the modern bottom) and in levels that start at 0. The loader turns
     * 1.7.10's hard-coded {@code y < 0} checks on a method's y parameter into a call here (BuildHeightRewriter, BuildHeight).
     */
    public int mcc$buildBottom() {
        LevelAccessor level = lvl();
        return level == null || mcc$legacyRange(level) ? 0 : level.getMinBuildHeight();
    }

    /** One above the highest y blocks can be at (see {@link #mcc$buildBottom}); 256 in generation views. */
    public int mcc$buildTop() {
        LevelAccessor level = lvl();
        if (level != null && shiftedPass()) return legacyTop();
        return level == null || mcc$legacyRange(level) ? 256 : level.getMaxBuildHeight();
    }

    private static boolean mcc$legacyRange(LevelAccessor level) {
        return inDeepPass() || !(level instanceof Level);
    }

    /**
     * The usable build height: 128 under a ceiling (the Nether) and otherwise the world's height, which the provider cannot know
     * (it answers 256): a modern overworld builds to 320, and mods cap their growth and spawning scans with this value.
     * In dimensions that are 256 high {@link #getHeight()} is 256 as well. In every generation pass it is what the provider says, as in 1.7.10:
     * mods scale the heights of their ores by it, and the passes of the deep layer have to make the same veins.
     */
    public int getActualHeight() {
        int provided = mcc$get$provider(this).getActualHeight();
        GenerationReads reads = mcc$reads;
        if (reads != null && reads.mine()) return provided; // on a generation region, which has the old range; generators ask in their innermost loop
        if (mcc$legacyRange(lvl())) return provided;
        return provided >= 256 && !mcc$get$provider(this).hasNoSky ? getHeight() : provided;
    }

    @Override
    public boolean extendedLevelsInChunkCache() {
        return false;
    }

    // ------------------------------------------------------------------ updates and redstone

    public void markBlockForUpdate(int x, int y, int z) {
        // a single-world mod's GUI changes the server's world from the client thread
        if (mcc$liveLevel() instanceof net.minecraft.server.level.ServerLevel server
                && org.kylebeep.legacyconnector.v1_6_4.bridge.OneWorld125.late(server, () -> markBlockForUpdate(x, y, z))) return;
        mcc$updateBlock(x, y, z, false);
    }

    private void mcc$updateBlock(int x, int y, int z, boolean drawOnly) {
        Level level = mcc$liveLevel();
        if (level == null) return;
        // Client: the same block state is no change to the renderer, so a tile entity whose client copy changed (a conduit's
        // connections arriving over the mod's own channel) must dirty the sections itself.
        if (level.isClientSide()) {
            legacyconnector.v1_7_10.net.minecraft.client.renderer.RenderGlobal.mcc$dirty(x - 1, y - 1, z - 1, x + 1, y + 1, z + 1);
            // a renderer that works out its connections while a chunk is meshed (Applied Energistics' cables) marks from the meshing thread:
            // the render thread rebuilds the sections (queued above), and the level's own update notice is for that thread only
            if (!net.minecraft.client.Minecraft.getInstance().isSameThread()) return;
        }
        // Generation workers (lighting passes of mod chunk providers) must not read the live level: that waits for the
        // main thread, which may be waiting for the chunk being generated. Nothing is sent to clients for them yet anyway.
        if (level instanceof net.minecraft.server.level.ServerLevel sl && !sl.getServer().isSameThread()) return;
        // Nor a chunk that is not loaded: no client sees it, and reading it waits for a load that never finishes when the
        // chunk is the one unloading (Thaumcraft's vis relays mark their neighbours from invalidate(): the shutdown save hung)
        if (level instanceof net.minecraft.server.level.ServerLevel sl && !mcc$chunkReady(sl, x >> 4, z >> 4)) return;
        BlockPos p = pos(x, y, z);
        // 1.7.10 ignored positions outside the world; modern chunk holders throw (a tritium lamp marked one below the floor)
        if (level.isOutsideBuildHeight(p)) return;
        if (drawOnly) mcc$tell(l -> l.markBlockForRenderUpdate(x, y, z));
        else mcc$tell(l -> l.markBlockForUpdate(x, y, z));
        BlockState s = level.getBlockState(p);
        org.kylebeep.legacyconnector.core.BlockChangeTells.told(drawOnly ? null : MCC_BLOCK_CHANGES, () -> level.sendBlockUpdated(p, s, s, 3));
        // an unchanged state brings no light check to the client, where 1.7.10 re-checked the light of every updated block
        if (!level.isClientSide() && s.getBlock() instanceof org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter adapter
                && adapter.dynamicLight()) org.kylebeep.legacyconnector.core.network.LightRecheck.check(level, p);
    }

    public void markBlockForRenderUpdate(int x, int y, int z) {
        mcc$updateBlock(x, y, z, true);
    }

    public void markBlockRangeForRenderUpdate(int x1, int y1, int z1, int x2, int y2, int z2) {
        if (isRemote) legacyconnector.v1_7_10.net.minecraft.client.renderer.RenderGlobal.mcc$dirty(x1 - 1, y1 - 1, z1 - 1, x2 + 1, y2 + 1, z2 + 1);
        if (mcc$listenersThread()) mcc$tell(l -> l.markBlockRangeForRenderUpdate(x1, y1, z1, x2, y2, z2));
    }

    /** 1.4.7: marks the block's section for a render update, even when the world is not updating its blocks. */
    public void markBlockForRenderUpdate2(int x, int y, int z) {
        markBlockRangeForRenderUpdate(x, y, z, x, y, z);
    }

    /** 1.4.7: the tile entity changed, so the chunk holding it is saved (the name 1.5 gave to {@link #markTileEntityChunkModified}). */
    public void updateTileEntityChunkAndDoNothing(int x, int y, int z, TileEntity te) {
        markTileEntityChunkModified(x, y, z, te);
    }

    /** Up to 1.4.7: while a mod has this set (a portal built block by block), block changes and notifications do not reach the neighbours. */
    public boolean editingBlocks;

    public void markTileEntityChunkModified(int x, int y, int z, TileEntity te) {
        Level level = mcc$liveLevel();
        if (level != null) org.kylebeep.legacyconnector.core.ChunkSaveMarks.markIfLoaded(level, pos(x, y, z)); // 1.7.10: loaded chunks only, never waits
    }

    public void notifyBlocksOfNeighborChange(int x, int y, int z, Block block) {
        // a single-world mod's GUI changes the server's world from the client thread
        if (mcc$liveLevel() instanceof net.minecraft.server.level.ServerLevel server
                && org.kylebeep.legacyconnector.v1_6_4.bridge.OneWorld125.late(server, () -> notifyBlocksOfNeighborChange(x, y, z, block))) return;
        if (editingBlocks) return;
        if (mcc$level == null) {
            org.kylebeep.legacyconnector.v1_7_10.bridge.OwnWorlds1710.tellNeighbours(this, x, y, z, block, -1);
            return;
        }
        org.kylebeep.legacyconnector.core.NeighbourUpdates.notifying(lvl(), pos(x, y, z), () -> {
            lvl().blockUpdated(pos(x, y, z), BlockBridge.modernBlock(block));
            org.kylebeep.legacyconnector.core.NeighbourUpdates.dropUnsupported(lvl(), pos(x, y, z), null);
        });
    }

    public void notifyBlocksOfNeighborChange(int x, int y, int z, Block block, int skipSide) {
        // a single-world mod's GUI changes the server's world from the client thread
        if (mcc$liveLevel() instanceof net.minecraft.server.level.ServerLevel server
                && org.kylebeep.legacyconnector.v1_6_4.bridge.OneWorld125.late(server, () -> notifyBlocksOfNeighborChange(x, y, z, block, skipSide))) return;
        if (editingBlocks) return;
        if (mcc$level == null) {
            org.kylebeep.legacyconnector.v1_7_10.bridge.OwnWorlds1710.tellNeighbours(this, x, y, z, block, skipSide);
            return;
        }
        Level level = mcc$liveLevel();
        if (level == null) return;
        Direction skip = skipSide >= 0 && skipSide < 6 ? Direction.from3DDataValue(skipSide) : null;
        org.kylebeep.legacyconnector.core.NeighbourUpdates.notifying(level, pos(x, y, z), () -> {
            level.updateNeighborsAtExceptFromFacing(pos(x, y, z), BlockBridge.modernBlock(block), skip);
            org.kylebeep.legacyconnector.core.NeighbourUpdates.dropUnsupported(level, pos(x, y, z), skip);
        });
    }

    public void notifyBlockOfNeighborChange(int x, int y, int z, Block block) {
        // a single-world mod's GUI changes the server's world from the client thread
        if (mcc$liveLevel() instanceof net.minecraft.server.level.ServerLevel server
                && org.kylebeep.legacyconnector.v1_6_4.bridge.OneWorld125.late(server, () -> notifyBlockOfNeighborChange(x, y, z, block))) return;
        if (editingBlocks) return;
        if (mcc$level == null) {
            org.kylebeep.legacyconnector.v1_7_10.bridge.OwnWorlds1710.neighbourChanged(this, x, y, z, block);
            return;
        }
        Level level = mcc$liveLevel();
        if (level != null) org.kylebeep.legacyconnector.core.NeighbourUpdates.notifying(level, pos(x, y, z), () -> {
            level.neighborChanged(pos(x, y, z), BlockBridge.modernBlock(block), pos(x, y, z));
            org.kylebeep.legacyconnector.core.NeighbourUpdates.dropIfUnsupported(level, pos(x, y, z));
        });
    }

    public void notifyBlockChange(int x, int y, int z, Block block) {
        notifyBlocksOfNeighborChange(x, y, z, block);
    }

    public void func_147453_f(int x, int y, int z, Block block) {
        Level level = mcc$liveLevel();
        if (level != null) org.kylebeep.legacyconnector.core.NeighbourUpdates.notifying(level, pos(x, y, z), () -> level.updateNeighbourForOutputSignal(pos(x, y, z), BlockBridge.modernBlock(block)));
    }

    public void scheduleBlockUpdate(int x, int y, int z, Block block, int delay) {
        scheduleBlockUpdateWithPriority(x, y, z, block, delay, 0);
    }

    /** Of the ticks due at one time the lower priority goes first (a repeater feeding another one, -3). */
    public void scheduleBlockUpdateWithPriority(int x, int y, int z, Block block, int delay, int priority) {
        if (mcc$get$scheduledUpdatesAreImmediate(this) && block != null && block.getMaterial() != legacyconnector.v1_7_10.net.minecraft.block.material.Material.air
                && lvl() instanceof net.minecraft.world.level.WorldGenLevel) {
            if (block.requiresUpdates()) {
                mcc$updateNow(x, y, z, block);
                return;
            }
            delay = 1;
        }
        mcc$schedule(x, y, z, block, delay, priority);
    }

    /** With {@link #scheduledUpdatesAreImmediate} on: the update runs now when the land around it is there and the block still stands, or never. */
    private void mcc$updateNow(int x, int y, int z, Block block) {
        var region = lvl() instanceof net.minecraft.server.level.WorldGenRegion r ? r : null;
        boolean there = region != null ? org.kylebeep.legacyconnector.core.ImmediateUpdates.reaches(region, x, z, 8) : checkChunksExist(x - 8, y - 8, z - 8, x + 8, y + 8, z + 8);
        if (!there || getBlock(x, y, z) != block && !org.kylebeep.legacyconnector.core.ImmediateUpdates.liquid(lvl(), pos(x, y, z), BlockBridge.modernBlock(block))) return;
        if (block.mcc$vanilla != null && block.getClass().getName().startsWith("legacyconnector.")) { // not a mod's block that took its place
            if (region != null) {
                org.kylebeep.legacyconnector.core.ImmediateUpdates.whenThere(region, pos(x, y, z), BlockBridge.modernBlock(block));
                return;
            }
            if (lvl() instanceof ServerLevel level && org.kylebeep.legacyconnector.core.ImmediateUpdates.flow(level, pos(x, y, z))) return;
        }
        block.updateTick(this, x, y, z, rand);
    }

    /** Puts the update on the list of waiting ones, whatever {@link #scheduledUpdatesAreImmediate} says (an update from a saved chunk). */
    public void mcc$schedule(int x, int y, int z, Block block, int delay, int priority) {
        if (mcc$level == null) return; // 1.7.10's World kept no list of ticks, only its server world did
        var modern = BlockBridge.modernBlock(block);
        org.kylebeep.legacyconnector.v1_7_10.bridge.DeferredGenWrites.schedule(lvl(), pos(x, y, z), modern, delay, net.minecraft.world.ticks.TickPriority.byValue(priority));
        // A vanilla plant's growth is its random tick now, which a scheduled tick does not run: legacy code scheduling one to
        // grow it (Thaumcraft's Lamp of Growth) gets the 1.7.10 updateTick when the delay is up.
        if (block != null && block.mcc$vanilla != null && modern.defaultBlockState().isRandomlyTicking()
                && mcc$liveLevel() instanceof net.minecraft.server.level.ServerLevel level) {
            org.kylebeep.legacyconnector.core.LateUpdates.add(level, pos(x, y, z), modern, delay, () -> block.updateTick(this, x, y, z, rand));
        }
    }

    public void func_147454_a(int x, int y, int z, Block block, int delay, int priority) {
        scheduleBlockUpdateWithPriority(x, y, z, block, delay, priority);
    }

    public boolean isBlockTickScheduledThisTick(int x, int y, int z, Block block) {
        if (mcc$level == null) return false;
        return lvl().getBlockTicks().willTickThisTick(pos(x, y, z), BlockBridge.modernBlock(block));
    }

    public void addBlockEvent(int x, int y, int z, Block block, int id, int param) {
        Level level = mcc$liveLevel();
        if (level != null) level.blockEvent(pos(x, y, z), BlockBridge.modernBlock(block), id, param);
    }

    public boolean isBlockIndirectlyGettingPowered(int x, int y, int z) {
        if (mcc$level == null) return org.kylebeep.legacyconnector.v1_7_10.bridge.OwnWorldReads1710.strongestPower(this, x, y, z) > 0;
        return lvl() instanceof SignalGetter s && org.kylebeep.legacyconnector.core.LegacyChunkRead.asked(s, pos(x, y, z), () -> s.hasNeighborSignal(pos(x, y, z)), false);
    }

    public int getStrongestIndirectPower(int x, int y, int z) {
        if (mcc$level == null) return org.kylebeep.legacyconnector.v1_7_10.bridge.OwnWorldReads1710.strongestPower(this, x, y, z);
        return lvl() instanceof SignalGetter s ? org.kylebeep.legacyconnector.core.LegacyChunkRead.asked(s, pos(x, y, z), () -> s.getBestNeighborSignal(pos(x, y, z)), 0) : 0;
    }

    public boolean getIndirectPowerOutput(int x, int y, int z, int side) {
        return getIndirectPowerLevelTo(x, y, z, side) > 0;
    }

    public int getIndirectPowerLevelTo(int x, int y, int z, int side) {
        if (mcc$level == null) return org.kylebeep.legacyconnector.v1_7_10.bridge.OwnWorldReads1710.powerTo(this, x, y, z, side);
        return org.kylebeep.legacyconnector.core.LegacyChunkRead.asked(lvl(), pos(x, y, z), () -> lvl() != null && org.kylebeep.legacyconnector.core.worldgen.KeptLand.at(lvl(), pos(x, y, z)) instanceof SignalGetter s
                ? s.getSignal(pos(x, y, z), Direction.from3DDataValue(side)) : 0, 0);
    }

    public int getBlockPowerInput(int x, int y, int z) {
        if (mcc$level == null) return org.kylebeep.legacyconnector.v1_7_10.bridge.OwnWorldReads1710.powerInto(this, x, y, z);
        return org.kylebeep.legacyconnector.core.LegacyChunkRead.asked(lvl(), pos(x, y, z), () -> lvl() != null && org.kylebeep.legacyconnector.core.worldgen.KeptLand.at(lvl(), pos(x, y, z)) instanceof SignalGetter s
                ? s.getDirectSignalTo(pos(x, y, z)) : 0, 0);
    }

    @Override
    public net.minecraft.world.level.block.state.BlockState mcc$modernState(int x, int y, int z) {
        BlockPos p = pos(x, y, z);
        if (lvl() instanceof ServerLevel sl && !sl.getServer().isSameThread()) {
            // from a thread of the mod's own: the level would wait for the server thread, which may be waiting for that thread (#308)
            var chunk = org.kylebeep.legacyconnector.core.ReadyChunks.now(sl, x >> 4, z >> 4);
            return chunk == null ? null : chunk.getBlockState(p);
        }
        return mcc$readable(p) ? lvl().getBlockState(p) : mcc$offThreadState(x, y, z);
    }

    @Override
    public net.minecraft.world.level.BlockGetter mcc$blockGetter() {
        return lvl();
    }

    @Override
    public int mcc$weakSignal(int x, int y, int z, int side) {
        if (mcc$level == null) return org.kylebeep.legacyconnector.v1_7_10.bridge.OwnWorldReads1710.signal(this, x, y, z, side, false);
        BlockPos p = pos(x, y, z);
        var land = mcc$land(p);
        return land == null ? 0 : land.getBlockState(p).getSignal(land, p, Direction.from3DDataValue(side));
    }

    /** The game's block at the place, seen as {@code seen}, hears from a mod that {@code neighbor} beside it changed; it looks around by its own rules. */
    public void mcc$tellGame(int x, int y, int z, Block seen, Block neighbor) {
        if (!(mcc$liveLevel() instanceof ServerLevel level) || !level.getServer().isSameThread() || getBlock(x, y, z) != seen) return;
        BlockPos p = pos(x, y, z);
        BlockState state = level.getBlockState(p);
        if (state.isAir()) return;
        var from = neighbor == null ? state.getBlock() : BlockBridge.modernBlock(neighbor);
        // plain: a mod's block that took the place of the game's passed the call on, which must not come back to it
        org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaSwap1710.plain(seen, "onNeighborBlockChange", () -> org.kylebeep.legacyconnector.core.NeighbourUpdates.tell(level, p, state, from, p));
    }

    @Override
    public int isBlockProvidingPowerTo(int x, int y, int z, int side) {
        if (mcc$level == null) return org.kylebeep.legacyconnector.v1_7_10.bridge.OwnWorldReads1710.strongPower(this, x, y, z, side);
        BlockPos p = pos(x, y, z);
        var land = mcc$land(p);
        return land == null ? 0 : land.getBlockState(p).getDirectSignal(land, p, Direction.from3DDataValue(side));
    }

    // ------------------------------------------------------------------ tile entities

    /** Every loaded tile entity inside the box (inclusive corners). */
    public List func_147486_a(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        if (!(lvl() instanceof Level level)) return new java.util.ArrayList();
        return org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockEntity.mcc$inBox(level, minX, minY, minZ, maxX, maxY, maxZ);
    }

    @Override
    public TileEntity getTileEntity(int x, int y, int z) {
        if (mcc$level == null) return org.kylebeep.legacyconnector.v1_7_10.bridge.OwnWorlds1710.tile(this, x, y, z);
        if (outsideRegion(pos(x, y, z))) return inDeepPass() ? mcc$deepStandIn(pos(x, y, z)) : deferredTile(pos(x, y, z));
        if (mcc$waitsInRegion(pos(x, y, z))) return deferredTile(pos(x, y, z));
        TileEntity te = TileEntityBridge.legacyAt(this, pos(x, y, z));
        te = te == null && DEEP_REFUSED.get() != null ? mcc$deepStandIn(pos(x, y, z)) : te;
        return te;
    }

    /**
     * A populator that placed a block past its generation region (deferred, see {@link #deferOutsideRegion}) and then asks for its tile
     * entity (ChromatiCraft's structure controller, chests filled with loot) gets a stand-in made by the block; when the block is placed,
     * the stand-in becomes the real block entity's legacy tile entity, so what the populator stored in it is not lost.
     */
    private TileEntity deferredTile(BlockPos p) {
        if (!(lvl() instanceof net.minecraft.server.level.WorldGenRegion r) || shiftedPass()) return null; // see deferOutsideRegion
        Object tile = org.kylebeep.legacyconnector.v1_7_10.bridge.DeferredGenWrites.tile(r.getLevel(), p, modernState -> {
            try {
                Block block = BlockBridge.legacyBlock(modernState);
                int meta = BlockBridge.legacyMeta(modernState);
                if (block == null || !block.hasTileEntity(meta)) return null;
                TileEntity te = block.createTileEntity(this, meta);
                // a vanilla block whose shim has no factory of its own (chests, dispensers, hoppers): the view of a detached modern
                // block entity holds what the populator puts in until the block is placed, else far chests came out empty (#124)
                if (te == null) te = TileEntityBridge.detached(modernState, p);
                if (te == null && modernState.getBlock() instanceof net.minecraft.world.level.block.NoteBlock) {
                    te = new legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityNote(); // has no block entity today
                }
                if (te instanceof org.kylebeep.legacyconnector.core.flatten.ToldByTile.OfBlock says) says.mcc$from(modernState);
                if (te != null) {
                    te.worldObj = this;
                    te.xCoord = p.getX();
                    te.yCoord = p.getY();
                    te.zCoord = p.getZ();
                }
                return te;
            } catch (RuntimeException | LinkageError e) {
                return null;
            }
        }, be -> {
            // the populator may have replaced the stand-in by setTileEntity: look it up again
            Object stand = org.kylebeep.legacyconnector.v1_7_10.bridge.DeferredGenWrites.standIn(r.getLevel(), p);
            if (stand instanceof TileEntity te && be instanceof org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockEntity host) {
                te.worldObj = null; // the generation region is gone: the host gives it the real world
                host.replaceLegacy(te);
            } else if (stand instanceof TileEntity te && be.getLevel() != null && org.kylebeep.legacyconnector.v1_7_10.bridge.GuestTiles1710.put(mcc$wrap(be.getLevel()), be.getBlockPos(), te)) {
                return; // a mod's own class stays what it is
            } else if (stand instanceof TileEntity te) {
                // a vanilla block entity (spawner, chest, ...) got what the populator put into the stand-in: copy it over, else
                // everything generated past the region came out empty (Roguelike Dungeons' spawners and chests, #124)
                copyStandIn(te, be, r.getLevel().registryAccess());
            }
        }, modernState -> {
            // the server saves while the block waits: the same contents as a tag, the stand-in itself stays with the queue
            if (!(org.kylebeep.legacyconnector.v1_7_10.bridge.DeferredGenWrites.standIn(r.getLevel(), p) instanceof TileEntity te)
                    || !modernState.hasBlockEntity()) return null;
            var detached = org.kylebeep.legacyconnector.core.SwappedTiles.make(p.immutable(), modernState);
            if (detached instanceof org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockEntity) {
                var own = new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound();
                te.writeToNBT(own);
                var tag = new net.minecraft.nbt.CompoundTag();
                tag.put("legacy", own.mcc$modern());
                return tag;
            }
            if (detached == null) return null;
            copyStandIn(te, detached, r.getLevel().registryAccess());
            return detached.saveCustomOnly(r.getLevel().registryAccess());
        });
        return tile instanceof TileEntity te ? te : null;
    }

    /** Copies what a populator put into a stand-in over to the game's own block entity. */
    private static void copyStandIn(TileEntity te, net.minecraft.world.level.block.entity.BlockEntity be, net.minecraft.core.HolderLookup.Provider registries) {
        try {
            TileEntity real = TileEntityBridge.viewOf(be);
            if (te instanceof legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityMobSpawner s
                    && real instanceof legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityMobSpawner rs) {
                var nbt = new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound();
                s.getSpawnerBaseLogic().writeToNBT(nbt);
                rs.getSpawnerBaseLogic().readFromNBT(nbt);
            } else if (te instanceof legacyconnector.v1_7_10.net.minecraft.inventory.IInventory a
                    && real instanceof legacyconnector.v1_7_10.net.minecraft.inventory.IInventory b && te != real) {
                int n = Math.min(a.getSizeInventory(), b.getSizeInventory());
                for (int i = 0; i < n; i++) {
                    ItemStack stack = a.getStackInSlot(i);
                    if (stack != null) b.setInventorySlotContents(i, stack);
                }
            } else if (be.getLevel() == null || TileEntityBridge.legacyAt(mcc$wrap(be.getLevel()), be.getBlockPos()) != null) {
                // a head, a sign: whatever its tag says (the view knows its world, whose block a head's kind is)
                TileEntityBridge.fill(be, te, registries);
            }
        } catch (RuntimeException | LinkageError e) {
            // keep the block entity as generated
        }
    }

    public void setTileEntity(int x, int y, int z, TileEntity te) {
        if (mcc$level == null) {
            org.kylebeep.legacyconnector.v1_7_10.bridge.OwnWorlds1710.setTile(this, x, y, z, te);
            return;
        }
        if (te == null) return; // the one there stays: removeTileEntity takes it away
        boolean waits = mcc$waitsInRegion(pos(x, y, z));
        if (waits || outsideRegion(pos(x, y, z))) {
            if (waits) deferredTile(pos(x, y, z)); // the stand-in to replace
            if (te != null && lvl() instanceof net.minecraft.server.level.WorldGenRegion r) {
                // the populator hands its own tile entity to a block it deferred: that one is placed instead of the stand-in
                te.worldObj = this;
                te.xCoord = x;
                te.yCoord = y;
                te.zCoord = z;
                org.kylebeep.legacyconnector.v1_7_10.bridge.DeferredGenWrites.replaceStandIn(r.getLevel(), pos(x, y, z), te);
            }
            org.kylebeep.legacyconnector.core.worldgen.GenAudit.write(te != null ? org.kylebeep.legacyconnector.core.worldgen.GenAudit.Outcome.TILE_DEFERRED : org.kylebeep.legacyconnector.core.worldgen.GenAudit.Outcome.TILE_LOST);
            return;
        }
        // as 1.7.10's chunk did: a tile entity above or below the world is dropped without a word (generators that place
        // decorations on the top layer of a fixed-height dimension set some one block above it; each one logged a warning)
        if (lvl().isOutsideBuildHeight(pos(x, y, z))) {
            org.kylebeep.legacyconnector.core.worldgen.GenAudit.write(org.kylebeep.legacyconnector.core.worldgen.GenAudit.Outcome.TILE_LOST);
            return;
        }
        // 1.7.10's Chunk.func_150812_a gave the tile entity this world and the position first, whatever the block there: a generator that
        // makes its own tile entity when the world has none and fills it right away (a structure's door binding its key) needs its world
        if (te != null) {
            te.worldObj = this;
            te.xCoord = x;
            te.yCoord = y;
            te.zCoord = z;
        }
        TileEntityBridge.setAt(this, pos(x, y, z), te);
        if (te != null && org.kylebeep.legacyconnector.core.UnloadingChunk.writing()) org.kylebeep.legacyconnector.core.UnloadingChunk.tileSet(lvl(), pos(x, y, z));
        if (te != null) org.kylebeep.legacyconnector.core.worldgen.GenAudit.write(org.kylebeep.legacyconnector.core.worldgen.GenAudit.Outcome.TILE_ATTACHED);
        // client: the block may be drawn from its tile (a packet handler swaps in the tile that names the texture)
        if (isRemote) markBlockRangeForRenderUpdate(x, y, z, x, y, z);
        func_147453_f(x, y, z, getBlock(x, y, z)); // the comparators beside it
    }

    public void removeTileEntity(int x, int y, int z) {
        if (mcc$level == null) {
            org.kylebeep.legacyconnector.v1_7_10.bridge.OwnWorlds1710.removeTile(this, x, y, z);
            return;
        }
        if (outsideRegion(pos(x, y, z)) || org.kylebeep.legacyconnector.core.LateWrites.removeTile(lvl(), pos(x, y, z))) return;
        lvl().getChunk(pos(x, y, z)).removeBlockEntity(pos(x, y, z));
        func_147453_f(x, y, z, getBlock(x, y, z));
    }

    // ------------------------------------------------------------------ entities

    public boolean spawnEntityInWorld(Entity entity) {
        return mcc$spawn(entity, true);
    }

    /**
     * {@code Chunk.addEntity}: the entity is in the world from here on, without the join event {@link #spawnEntityInWorld} posts. Mods call it from inside
     * that event to swap one entity for another, where a second event would run them again.
     */
    public void mcc$addWithoutEvent(Entity entity) {
        mcc$spawn(entity, false);
    }

    private boolean mcc$spawn(Entity entity, boolean event) {
        if (mcc$level == null) return org.kylebeep.legacyconnector.v1_7_10.bridge.OwnWorldEntities1710.spawn(this, entity, event);
        if (inDeepPass()) return false; // entity positions are not shifted; entities come from the normal pass (so no refusal to report)
        if (entity instanceof legacyconnector.v1_7_10.net.minecraft.entity.effect.EntityLightningBolt) return addWeatherEffect(entity);
        // an entity made for the client's own level stays there
        if (isRemote && (entity.mcc$entity == null || !entity.mcc$entity.level().isClientSide)
                && org.kylebeep.legacyconnector.v1_6_4.bridge.OneWorld125.spawn(this, entity, w -> w.mcc$spawn(entity, event))) return true;
        boolean spawned = EntityBridge.spawn(this, entity, event);
        org.kylebeep.legacyconnector.core.worldgen.GenAudit.write(spawned ? org.kylebeep.legacyconnector.core.worldgen.GenAudit.Outcome.ENTITY_SPAWNED : org.kylebeep.legacyconnector.core.worldgen.GenAudit.Outcome.ENTITY_REJECTED);
        if (spawned && mcc$entityList != null) mcc$entityList.add(entity);
        return spawned;
    }

    public void removeEntity(Entity entity) {
        // 1.7.10 only marked the entity dead (a player also left the player list): portal code removes a player, sets isDead back to false and
        // places it in the other world (Caveworld's portals do), and the entity was still there. The modern player is removed by its
        // disconnect only, so for a player this does nothing; discarding it would end the transfer with a removed player.
        if (entity.mcc$entity instanceof net.minecraft.world.entity.player.Player) return;
        entity.setDead();
    }

    public EntityPlayer getClosestPlayer(double x, double y, double z, double distance) {
        if (mcc$level == null) return org.kylebeep.legacyconnector.v1_7_10.bridge.OwnWorldReads1710.closestPlayer(this, x, y, z, distance);
        // from where the point shows in the world (a block of a ship's plot: see WorldPositions)
        var at = org.kylebeep.legacyconnector.core.WorldPositions.project(mcc$levelObject(), x, y, z);
        var p = lvl().getNearestPlayer(at.x, at.y, at.z, distance, false);
        return p == null ? null : (EntityPlayer) EntityBridge.wrap(p);
    }

    public EntityPlayer getClosestPlayerToEntity(Entity entity, double distance) {
        return getClosestPlayer(entity.mcc$x(), entity.mcc$y(), entity.mcc$z(), distance);
    }

    /** The nearest player a creature may hunt: a sneaking one is noticed from 0.8 of the distance, an invisible one by the armour worn. */
    public EntityPlayer getClosestVulnerablePlayer(double x, double y, double z, double distance) {
        return mcc$closestVulnerable(null, x, y, z, distance);
    }

    private EntityPlayer mcc$closestVulnerable(Entity hunter, double x, double y, double z, double distance) {
        var at = org.kylebeep.legacyconnector.core.WorldPositions.project(mcc$levelObject(), x, y, z);
        net.minecraft.world.entity.player.Player best = null;
        double nearest = -1.0D;
        Boolean plain = null;
        for (var p : lvl().players()) {
            if (p.getAbilities().invulnerable || p.isSpectator() || !p.isAlive()) continue;
            double away = p.distanceToSqr(at.x, at.y, at.z);
            double range = distance;
            if (p.isShiftKeyDown() || p.isInvisible()) {
                // Minecraft 1.2.5 looked at the distance alone
                if (plain == null) plain = org.kylebeep.legacyconnector.v1_6_4.bridge.Mc125Host.singleWorld(hunter) || org.kylebeep.legacyconnector.v1_6_4.bridge.Mc125Host.singleWorldCaller();
                if (!plain && p.isShiftKeyDown()) range = distance * 0.800000011920929D;
                if (!plain && p.isInvisible()) range *= 0.7F * Math.max(p.getArmorCoverPercentage(), 0.1F);
            }
            // 1.7.10 asked nobody else; a modern mod that hides its player does so from old mobs too
            double seen = net.neoforged.neoforge.common.CommonHooks.getEntityVisibilityMultiplier(p, hunter == null ? null : hunter.mcc$entity, 1.0D);
            if (seen <= 0.0D) continue; // hidden from a search without a limit as well
            range *= seen;
            if ((distance < 0.0D || away < range * range) && (nearest == -1.0D || away < nearest)) {
                nearest = away;
                best = p;
            }
        }
        return best == null ? null : (EntityPlayer) EntityBridge.wrap(best);
    }

    public EntityPlayer getClosestVulnerablePlayerToEntity(Entity entity, double distance) {
        return mcc$closestVulnerable(entity, entity.mcc$x(), entity.mcc$y(), entity.mcc$z(), distance);
    }

    /** The legacy biome at a column (the modern biome at its surface, as its legacy counterpart). */
    /** Reseeds {@link #rand} for a position (structures and generators use it for repeatable placement). */
    public java.util.Random setRandomSeed(int x, int z, int salt) {
        long seed = x * 341873128712L + z * 132897987541L + getSeed() + salt;
        rand.setSeed(seed);
        // the old game had one thread: whoever seeded this random drew the next numbers. Terrain is made by worker threads here, and the server thread draws
        // from the same random between the seed and the draw: a worker gets the same numbers from a random of its own
        return mcc$ownThread() ? rand : new java.util.Random(seed);
    }

    /** Whether this thread is the one that ticks the world (always, for a world without a server). */
    private boolean mcc$ownThread() {
        return !(mcc$levelObject() instanceof ServerLevel s) || s.getServer() == null || s.getServer().isSameThread();
    }

    private legacyconnector.v1_7_10.net.minecraft.world.biome.WorldChunkManager mcc$chunkManager;

    public legacyconnector.v1_7_10.net.minecraft.world.biome.WorldChunkManager getWorldChunkManager() {
        if (mcc$chunkManager == null) {
            // A mod dimension's provider has its own biome layers (1.7.10: provider.worldChunkMgr).
            var provided = mcc$get$provider(this).worldChunkMgr;
            mcc$chunkManager = provided != null ? provided
                    : new legacyconnector.v1_7_10.net.minecraft.world.biome.WorldChunkManager.WorldView(this);
        }
        return mcc$chunkManager;
    }

    /**
     * DragonAPI's {@code CustomBiomeDistributionWorld}: a provider that answers {@code getBiomeID(World, x, z)} itself (ChromatiCraft's
     * dimension has no chunk manager; DragonAPI patched {@code World.getBiomeGenForCoords} to ask the provider). Looked up by interface
     * name so DragonAPI is not a dependency.
     */
    private static final ClassValue<java.lang.reflect.Method> CUSTOM_BIOME_ID = new ClassValue<>() {
        @Override
        protected java.lang.reflect.Method computeValue(Class<?> type) {
            for (Class<?> c = type; c != null; c = c.getSuperclass()) {
                for (Class<?> i : c.getInterfaces()) {
                    if (!i.getName().equals("Reika.DragonAPI.Interfaces.CustomBiomeDistributionWorld")) continue;
                    try {
                        return Declared.publicMethod(i, "getBiomeID", legacyconnector.v1_7_10.net.minecraft.world.World.class, int.class, int.class);
                    } catch (ReflectiveOperationException e) {
                        return null;
                    }
                }
            }
            return null;
        }
    };

    /**
     * The biome a provider with DragonAPI's {@code CustomBiomeDistributionWorld} answers for a block (it has no chunk manager), or null
     * when the provider is not one or fails. The mod dimension's biome source asks this too.
     */
    public static legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase mcc$customBiome(Object provider, World world, int x, int z) {
        if (provider == null) return null;
        var custom = CUSTOM_BIOME_ID.get(provider.getClass());
        if (custom == null) return null;
        try {
            return legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase.getBiome((Integer) custom.invoke(provider, world, x, z));
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    /** Whether a provider answers its biomes itself ({@link #mcc$customBiome}). */
    public static boolean mcc$hasCustomBiomes(Object provider) {
        return provider != null && CUSTOM_BIOME_ID.get(provider.getClass()) != null;
    }

    private static final Class<?>[] COLUMN = {int.class, int.class};

    /** Forge asks the world provider, whose default is {@link #getBiomeGenForCoordsBody}: a mod's provider may name the biome of a column itself. */
    public legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase getBiomeGenForCoords(int x, int z) {
        var asked = mcc$get$provider(this);
        if (asked != null && asked.worldObj != null
                && org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHosts.overrides(asked.getClass(), "getBiomeGenForCoords", COLUMN)) {
            var biome = asked.getBiomeGenForCoords(x, z);
            if (biome != null) return biome;
        }
        return getBiomeGenForCoordsBody(x, z);
    }

    public legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase getBiomeGenForCoordsBody(int x, int z) {
        var customProvider = mcc$get$provider(this);
        if (customProvider != null) {
            var custom = CUSTOM_BIOME_ID.get(customProvider.getClass());
            if (custom != null) {
                try {
                    var biome = legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase.getBiome((Integer) custom.invoke(customProvider, this, x, z));
                    if (biome != null) return biome;
                } catch (ReflectiveOperationException | RuntimeException e) {
                    // fall through to the generic lookup
                }
            }
        }
        // A mod dimension's biomes come from its provider's layers (not from the chunks, which may not exist yet).
        var provided = mcc$get$provider(this).worldChunkMgr;
        if (provided != null && !(provided instanceof legacyconnector.v1_7_10.net.minecraft.world.biome.WorldChunkManager.WorldView)) {
            var source = isRemote || !(mcc$fullLevel(lvl()) instanceof ServerLevel server)
                    || !(server.getChunkSource().getGenerator().getBiomeSource() instanceof org.kylebeep.legacyconnector.v1_7_10.dimension.LegacyBiomeSource s) ? null : s;
            var biome = mcc$managerBiome(provided, source, x, z);
            if (biome != null) {
                // 1.7.10 read the chunk, which held the manager's 256 answers and what was written over them. The modern chunk keeps one biome for 4x4 columns:
                // it says whether something else was written there, the manager which biome each column has.
                var cell = mcc$placedBiome(x, z);
                if (cell == null || mcc$managerPlaced(provided, source, x, z, biome, cell)) return biome;
                var written = org.kylebeep.legacyconnector.v1_7_10.bridge.LegacyEntitySpawns.legacyBiome(cell.unwrapKey().map(k -> k.location()).orElse(null));
                return written != null ? written : biome;
            }
        }
        GenerationReads reads = mcc$reads;
        boolean aside = reads != null && reads.mine() && !reads.center(x, z);
        if (aside && reads.biome(x >> 2, z >> 2) instanceof legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase known) return known;
        // Outside a generation region's chunks there is no heightmap to read: sample at sea level.
        // A generation worker must not ask the real level for a chunk: that waits on the main thread, which may be
        // waiting for this very chunk (a self-test or player load that generates synchronously).
        boolean offThread = lvl() instanceof net.minecraft.server.level.ServerLevel sl
                && (!sl.getServer().isSameThread() || org.kylebeep.legacyconnector.core.worldgen.OldLand.shaping());
        if (offThread) {
            var holder = generatorBiome(x, lvl().getSeaLevel(), z);
            var key = holder == null ? null : holder.unwrapKey().map(k -> k.location()).orElse(null);
            var legacy = org.kylebeep.legacyconnector.v1_7_10.bridge.LegacyEntitySpawns.legacyBiome(key);
            return legacy != null ? legacy : legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase.plains;
        }
        // a server level's chunk counts only when fully loaded now: hasChunk is also true for a chunk still being promoted,
        // and reading its height waits for it (Thaumcraft's entity-join handler asks for the biome of an entity of the chunk
        // being loaded, which hung the server)
        boolean present = lvl() instanceof net.minecraft.server.level.WorldGenRegion region
                ? region.getCenter().x == x >> 4 && region.getCenter().z == z >> 4 && org.kylebeep.legacyconnector.core.worldgen.RegionChunks.readable(region, x >> 4, z >> 4)
                : lvl() instanceof net.minecraft.server.level.ServerLevel sl
                        ? sl.getChunkSource().getChunkNow(x >> 4, z >> 4) != null
                        : lvl().hasChunk(x >> 4, z >> 4);
        // full chunks drop the _WG heightmaps: reading one logs "Unprimed heightmap" (CustomOreGen's debug wireframes, per sample)
        var heightmap = lvl() instanceof net.minecraft.server.level.WorldGenRegion
                ? net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE_WG : net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE;
        var land = present ? null : org.kylebeep.legacyconnector.core.worldgen.KeptLand.over(lvl(), x >> 4, z >> 4); // a finished region a mod kept
        int y = land != null ? land.getHeight(heightmap, x, z) : present ? lvl().getHeight(heightmap, x, z) : lvl().getSeaLevel();
        net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome> holder;
        try {
            // outside a generation region, ask the generator directly: the region throws, after building a whole crash report
            // with a system report (CustomOreGen samples biomes far around each chunk: generation took an hour)
            // (inside it, the chunk's own biome: getBiome's zoom samples neighbours, which may lie outside the region)
            // (the exact 4x4x4 cell, not getBiome's fuzzy zoom: a column a mod set (Thaumcraft's taint spread) must read back as set)
            // (a chunk still being made would be waited for until it has its biomes: not under a monitor its generation may need. The generator's is the same biome)
            if (land != null) holder = land.getNoiseBiome(x >> 2, y >> 2, z >> 2);
            else if (!present && lvl() instanceof ServerLevel && org.kylebeep.legacyconnector.core.worldgen.GenerationMonitors.heldHere()) holder = generatorBiome(x, y, z);
            else if (!present && lvl() instanceof ServerLevel sl) {
                // a chunk that has its biomes tells them, a mod may have set them; without one the generator does: once per cell, at the surface, as for a worker.
                // The same under a monitor of the mod's own, once the chunk's generation stands there
                holder = org.kylebeep.legacyconnector.core.LegacyChunkRead.biome(sl, x >> 2, org.kylebeep.legacyconnector.core.worldgen.ColumnBiome.height(sl, y) >> 2, z >> 2);
                if (holder == null) holder = generatorBiome(x, y, z);
            } else if (!(lvl() instanceof net.minecraft.server.level.WorldGenRegion)) holder = lvl().getNoiseBiome(x >> 2, y >> 2, z >> 2);
            // only the centre chunk is safe to read: hasChunk covers the whole cache, getChunk only the step's radius
            else holder = present ? lvl().getNoiseBiome(x >> 2, y >> 2, z >> 2) : generatorBiome(x, y, z);
        } catch (RuntimeException e) {
            // A generation region only holds its own chunks: ask the generator's biome source (what vanilla
            // 1.7.10's chunk manager answered for any coordinate).
            holder = generatorBiome(x, y, z);
        }
        var key = holder == null ? null : holder.unwrapKey().map(k -> k.location()).orElse(null);
        var legacy = org.kylebeep.legacyconnector.v1_7_10.bridge.LegacyEntitySpawns.legacyBiome(key);
        if (legacy == null) legacy = legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase.plains;
        // beside the chunk being generated the answer is the generator's for the 4x4 cell at sea level, the same for the whole run
        if (aside && holder != null) reads.rememberBiome(x >> 2, z >> 2, legacy);
        return legacy;
    }

    /** The chunk manager's own answer for one column, remembered by the level's biome source when it has a legacy one. */
    private legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase mcc$managerBiome(legacyconnector.v1_7_10.net.minecraft.world.biome.WorldChunkManager provided,
            org.kylebeep.legacyconnector.v1_7_10.dimension.LegacyBiomeSource source, int x, int z) {
        // any thread: a column the manager already answered, without the generation lock (generators ask the same columns over and over, and the server
        // thread stalled behind a worker's whole chunk for each mob's biome check)
        var biome = source == null ? null : source.exactLegacy(x, z);
        if (biome != null) return biome;
        // the server's lookups share the generation monitor; a client world's managers must not wait for the server's workers
        Object monitor = isRemote ? provided : org.kylebeep.legacyconnector.v1_7_10.dimension.LegacyGeneration.monitor(provided);
        // 1.7.10's cache computes 16x16 columns for the first of them: all are taken under the one lock then. A manager that computes each column is asked for this one only
        boolean whole = source != null && !org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHosts.overrides(provided.getClass(), "getBiomeGenAt", COLUMN);
        try (var turn = isRemote || !(mcc$fullLevel(lvl()) instanceof ServerLevel full) ? org.kylebeep.legacyconnector.core.worldgen.GenerationTurns.NONE
                : org.kylebeep.legacyconnector.core.worldgen.GenerationTurns.turn(monitor, full, x >> 4, z >> 4)) { // nearest a player first
            synchronized (monitor) {
                synchronized (provided) {
                    biome = provided.getBiomeGenAt(x, z);
                    if (whole) {
                        int x0 = x & ~15, z0 = z & ~15;
                        for (int i = 0; i < 256; i++) source.rememberExact(x0 + (i & 15), z0 + (i >> 4), provided.getBiomeGenAt(x0 + (i & 15), z0 + (i >> 4)));
                    }
                }
            }
        }
        if (source != null) source.rememberExact(x, z, biome);
        return biome;
    }

    /** The biome the chunk of a column holds now, at the ground; null when that chunk cannot be read without waiting for it. */
    private net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome> mcc$placedBiome(int x, int z) {
        try {
            var level = lvl();
            net.minecraft.world.level.chunk.ChunkAccess chunk;
            if (level instanceof net.minecraft.server.level.WorldGenRegion region) {
                // the chunks its step may read (a population asks for the next one's); the biomes are the same at every height as long as a chunk is being made
                if (!org.kylebeep.legacyconnector.core.worldgen.RegionChunks.readable(region, x >> 4, z >> 4)) return null;
                chunk = region.getChunk(x >> 4, z >> 4);
                if (!chunk.getHighestGeneratedStatus().isOrAfter(net.minecraft.world.level.chunk.status.ChunkStatus.BIOMES)) return null; // far ones have none yet
                return chunk.getNoiseBiome(x >> 2, region.getSeaLevel() >> 2, z >> 2);
            }
            // old land that is shaped is the same whichever chunks are loaded
            if (level == null || level instanceof ServerLevel sl && (!sl.getServer().isSameThread() || org.kylebeep.legacyconnector.core.worldgen.OldLand.shaping())) return null;
            chunk = level.getChunkSource().getChunkNow(x >> 4, z >> 4);
            if (chunk == null) return null;
            int y = chunk.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE, x & 15, z & 15);
            return chunk.getNoiseBiome(x >> 2, y >> 2, z >> 2);
        } catch (RuntimeException e) {
            return null; // a chunk that has no biomes yet
        }
    }

    /** Whether the chunk's biome {@code cell} is the one generation put there for the manager's answers, so that nothing was written over it. */
    private boolean mcc$managerPlaced(legacyconnector.v1_7_10.net.minecraft.world.biome.WorldChunkManager provided,
            org.kylebeep.legacyconnector.v1_7_10.dimension.LegacyBiomeSource source, int x, int z,
            legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase biome, net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome> cell) {
        if (source != null && source.peekPlaced(x, z) == cell || mcc$sameBiome(source, biome, cell)) return true;
        // a border runs through the cell: it was filled with the biome at its centre
        var centre = mcc$managerBiome(provided, source, (x & ~3) + 2, (z & ~3) + 2);
        return centre == null || mcc$sameBiome(source, centre, cell);
    }

    private static boolean mcc$sameBiome(org.kylebeep.legacyconnector.v1_7_10.dimension.LegacyBiomeSource source,
            legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase biome, net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome> cell) {
        var placed = source == null ? null : source.placed(biome);
        if (placed != null) return placed == cell || cell.unwrapKey().isPresent() && cell.unwrapKey().equals(placed.unwrapKey());
        var id = org.kylebeep.legacyconnector.v1_7_10.bridge.LegacyEntitySpawns.modernBiome(biome);
        return id == null || cell.is(id); // a biome without a modern one cannot have been placed: the manager's word stands
    }

    private net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome> generatorBiome(int x, int y, int z) {
        try {
            // only the generator's biome source and sampler are read, no chunk
            if (mcc$levelObject() instanceof net.minecraft.server.level.ServerLevel sl) {
                // remembered per cell, as 1.7.10's BiomeCache answered repeated reads (see GeneratorBiomeCache)
                return org.kylebeep.legacyconnector.core.worldgen.GeneratorBiomeCache.biome(sl, x >> 2, org.kylebeep.legacyconnector.core.worldgen.ColumnBiome.height(sl, y) >> 2, z >> 2);
            }
        } catch (RuntimeException e) {
            // fall through
        }
        return null;
    }

    public legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk getChunkFromBlockCoords(int x, int z) {
        return getChunkFromChunkCoords(x >> 4, z >> 4);
    }

    /**
     * A view of the chunk: a loaded one (or one resting at an earlier generation status). A chunk nobody has loaded is loaded or
     * generated, as 1.7.10's chunk provider did, only inside one explicit action ({@link #mcc$mayLoadChunks}: Extra Utilities'
     * teleporter scans the chunks around its destination for a portal); elsewhere it is the empty chunk, without waiting.
     */
    public legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk getChunkFromChunkCoords(int cx, int cz) {
        if (mcc$level == null) {
            var made = mcc$ownChunks == null ? null : mcc$ownChunks.provideChunk(cx, cz);
            if (made != null) return made;
            var none = mcc$noChunk; // asked block by block
            return none != null && none.isAtLocation(cx, cz) ? none : (mcc$noChunk = new legacyconnector.v1_7_10.net.minecraft.world.chunk.EmptyChunk(this, cx, cz));
        }
        var chunk = mcc$chunkOrNull(cx, cz);
        // 1.7.10 never answered null here (Mystcraft's MystWorldGenerator reads isTerrainPopulated of the result): an empty chunk
        // stands in for one a generation region or another thread cannot reach
        return chunk != null ? chunk : new legacyconnector.v1_7_10.net.minecraft.world.chunk.EmptyChunk(this, cx, cz).mcc$standInForUnloaded();
    }

    /** The last chunk a world of a mod's own did not have. */
    private legacyconnector.v1_7_10.net.minecraft.world.chunk.EmptyChunk mcc$noChunk;

    private record McChunkView(net.minecraft.world.level.chunk.ChunkAccess access, legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk view) {}

    /** The last chunk view handed out (one per world; a record, so threads never see half of it). None for the view of a generation region: {@link #mcc$last}. */
    private volatile McChunkView mcc$lastView;

    /** The views before that one: mods go back and forth between neighbouring chunks. */
    private final org.kylebeep.legacyconnector.core.ChunkViews<legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk> mcc$views = new org.kylebeep.legacyconnector.core.ChunkViews<>();

    /**
     * The legacy view of a modern chunk, the same one again for the same chunk: biome layers such as WorldEngine's (Alfheim) ask
     * {@code getChunkFromBlockCoords} once per biome lookup, and every view used to be built anew (with its 16 entity lists): a twelfth of
     * the generation workers' time on arrival in fresh Alfheim land.
     */
    private legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk mcc$view(net.minecraft.world.level.chunk.ChunkAccess access) {
        McChunkView last = mcc$lastView;
        if (last != null && last.access() == access) return last.view();
        var at = access.getPos();
        var known = mcc$views.get(access, at.x, at.z);
        if (known != null) {
            known.mcc$askedAgain();
            mcc$last(access, known);
            return known;
        }
        // a loaded chunk keeps its view while it lives (mods key weak maps by the Chunk object: see ChunkViewAnchor); only when a coremod asks for it
        var anchor = access instanceof org.kylebeep.legacyconnector.core.ChunkViewAnchor a
                && org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesCollision.CHANGE_ALLOWED.listed() ? a : null;
        if (anchor != null && anchor.mcc$anchoredView() instanceof legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk kept && kept.worldObj == this) {
            mcc$last(access, kept);
            return kept;
        }
        var view = new legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk(this, access);
        if (anchor != null) anchor.mcc$anchorView(view);
        mcc$views.put(access, at.x, at.z, view);
        mcc$last(access, view);
        return view;
    }

    /** A chunk leads to its level, and nobody tells the view of a generation region that the server has stopped (StoppedServerViews): {@link #mcc$views} is enough there. */
    private void mcc$last(net.minecraft.world.level.chunk.ChunkAccess access, legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk view) {
        if (mcc$level == null || !mcc$level.isRegion()) mcc$lastView = new McChunkView(access, view);
    }

    /** {@link #getChunkFromChunkCoords} for the layer's own code: null where the chunk is not available. */
    public legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk mcc$chunkOrNull(int cx, int cz) {
        if (mcc$level == null) return null;
        if (lvl() instanceof net.minecraft.server.level.ServerLevel sl && !sl.getServer().isSameThread()) {
            // another thread (the render thread reading the integrated server's world, as BuildCraft's RenderTank does): the level would
            // block until the busy server thread answers; 1.7.10 read the loaded chunk directly and had nothing for an unloaded one
            var loaded = org.kylebeep.legacyconnector.core.ReadyChunks.now(sl, cx, cz);
            return loaded == null ? new legacyconnector.v1_7_10.net.minecraft.world.chunk.EmptyChunk(this, cx, cz)
                    : mcc$view(loaded);
        }
        if (lvl() instanceof net.minecraft.server.level.ServerLevel sl) {
            // the server thread: never wait on a chunk a generation worker is still working on (LOTR's chunk-unwatch handler read a
            // chunk that was being generated and stood the server still for 40 s behind the workers), except in a tile entity's own tick
            mcc$readyInTick(sl, cx, cz);
            var holder = org.kylebeep.legacyconnector.core.ReadyChunks.holder(sl, cx, cz);
            if (holder != null) {
                net.minecraft.world.level.chunk.ChunkAccess now = org.kylebeep.legacyconnector.core.ReadyChunks.now(sl, cx, cz);
                if (now == null) now = org.kylebeep.legacyconnector.core.ReadyChunks.told(sl, cx, cz); // the chunk itself, not the game's read-only cover of it
                if (now == null) now = holder.getLatestChunk(); // a border chunk resting at an earlier status, as before
                if (now != null) return mcc$view(now);
            }
            if (lvl() != mcc$liveLevel()) return null;
            var loaded = mcc$loadCold(sl, cx, cz);
            return loaded == null ? null : mcc$view(loaded);
        }
        var access = mcc$chunkAccess(cx, cz);
        return access == null ? null : mcc$view(access);
    }

    /**
     * The modern chunk, or null where there is none. A generation region is asked first whether it has it: it answers a request beyond its reach with a
     * crash report, which reads the machine's hardware (seconds each). A generator that compares its chunk with a fixed place asks that way in every chunk.
     */
    private net.minecraft.world.level.chunk.ChunkAccess mcc$chunkAccess(int cx, int cz) {
        if (lvl() == null) return null;
        if (lvl() instanceof net.minecraft.server.level.WorldGenRegion region && !org.kylebeep.legacyconnector.core.worldgen.RegionChunks.readable(region, cx, cz)) return null;
        try {
            return lvl().getChunk(cx, cz, net.minecraft.world.level.chunk.status.ChunkStatus.EMPTY, false);
        } catch (net.minecraft.ReportedException e) {
            return null; // not available, as any unloaded chunk
        }
    }

    /**
     * Whether a legacy read on this thread may load a chunk nobody has loaded and wait for it: only on the server thread inside one
     * explicit action ({@link #MCC_LOAD_ON_READ}: a teleporter, a command, a packet a player sent), as 1.7.10's chunk provider loaded
     * every chunk it was asked for. Everywhere else (tile entity and entity ticks, events such as LOTR's chunk-unwatch handler, which
     * stood a flying player's server still until the watchdog killed it) an unloaded chunk reads as not loaded, without waiting.
     */
    public static boolean mcc$mayLoadChunks(net.minecraft.server.level.ServerLevel level) {
        return mcc$inLoadScope() && level.getServer().isSameThread() && org.kylebeep.legacyconnector.core.Servers.live(level.getServer());
    }

    /** Whether this thread runs one explicit action ({@link #mcc$loadingReads}); false for every tick, event and worker. */
    public static boolean mcc$inLoadScope() {
        return MCC_LOAD_ON_READ.get() == Boolean.TRUE;
    }

    /** Whether a chunk can be read: it is ready, or this explicit action may load it and has done so. */
    public static boolean mcc$readyOrLoaded(net.minecraft.server.level.ServerLevel sl, int cx, int cz) {
        return mcc$chunkReady(sl, cx, cz) || mcc$loadCold(sl, cx, cz) != null;
    }

    /** A chunk nobody has loaded, read on the server thread: loaded now inside one explicit action ({@link #mcc$mayLoadChunks}), else null. */
    private static net.minecraft.world.level.chunk.ChunkAccess mcc$loadCold(net.minecraft.server.level.ServerLevel sl, int cx, int cz) {
        return mcc$mayLoadChunks(sl) && org.kylebeep.legacyconnector.core.worldgen.LegacySearches.mayLoad(sl, cx, cz) ? mcc$loadNow(sl, cx, cz) : null;
    }

    public boolean chunkExists(int cx, int cz) {
        if (mcc$level == null) {
            // a mod's provider on top of one of the layer's asks the world back
            return mcc$ownChunks != null && !(mcc$ownChunks instanceof legacyconnector.v1_7_10.net.minecraft.world.gen.ChunkProviderServer) && mcc$ownChunks.chunkExists(cx, cz);
        }
        // a generation region only hands out the chunks of its own radius at their generation status: report exactly those, so that
        // chunkExists/provideChunk agree (Mystcraft asks the provider for each chunk that exists and dereferences it)
        if (lvl() instanceof net.minecraft.server.level.WorldGenRegion region) {
            return org.kylebeep.legacyconnector.core.worldgen.RegionChunks.readable(region, cx, cz) && region.getChunk(cx, cz, net.minecraft.world.level.chunk.status.ChunkStatus.EMPTY, false) != null;
        }
        if (lvl() == null) return false;
        return lvl() instanceof ServerLevel sl ? mcc$isThere(sl, cx, cz) : lvl().hasChunk(cx, cz);
    }

    /** The world's chunks as a 1.7.10 chunk provider (only chunks that are loaded or generating here are provided). */
    public legacyconnector.v1_7_10.net.minecraft.world.chunk.IChunkProvider getChunkProvider() {
        if (mcc$level == null && mcc$givenProvider != null) return mcc$givenProvider;
        return mcc$levelProvider();
    }

    private legacyconnector.v1_7_10.net.minecraft.world.gen.ChunkProviderServer mcc$levelProvider() {
        var provider = mcc$chunkProvider;
        if (provider == null) mcc$chunkProvider = provider = new legacyconnector.v1_7_10.net.minecraft.world.gen.ChunkProviderServer(this);
        return provider;
    }

    /** One provider per world, as in 1.7.10 (mods keep it and read its fields). */
    private legacyconnector.v1_7_10.net.minecraft.world.gen.ChunkProviderServer mcc$chunkProvider;

    /** A provider a mod installs ({@code theChunkProviderServer = ...}). */
    public void mcc$setChunkProvider(legacyconnector.v1_7_10.net.minecraft.world.gen.ChunkProviderServer provider) {
        mcc$chunkProvider = provider;
    }

    public EntityPlayer func_152378_a(java.util.UUID id) {
        var p = id == null || lvl() == null ? null : lvl().getPlayerByUUID(id);
        return p == null ? null : (EntityPlayer) EntityBridge.wrap(p);
    }

    public EntityPlayer getPlayerEntityByName(String name) {
        if (lvl() == null) return null;
        for (var p : lvl().players()) {
            if (p.getGameProfile().getName().equals(name)) return (EntityPlayer) EntityBridge.wrap(p);
        }
        return null;
    }

    public EntityPlayer getPlayerEntityByUUID(java.util.UUID uuid) {
        var p = lvl() == null ? null : lvl().getPlayerByUUID(uuid);
        return p == null ? null : (EntityPlayer) EntityBridge.wrap(p);
    }

    public Entity getEntityByID(int id) {
        Level level = mcc$liveLevel();
        if (level == null) return null;
        var e = level.getEntity(id);
        // a server of the old game found the parts of an entity by their numbers as well
        if (e == null && id < 0 && level instanceof net.minecraft.server.level.ServerLevel server) e = server.getEntityOrPart(id);
        return e == null ? null : EntityBridge.wrap(e);
    }

    public legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition rayTraceBlocks(legacyconnector.v1_7_10.net.minecraft.util.Vec3 start, legacyconnector.v1_7_10.net.minecraft.util.Vec3 end) {
        return rayTraceBlocks(start, end, false, false, false);
    }

    public legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition rayTraceBlocks(legacyconnector.v1_7_10.net.minecraft.util.Vec3 start, legacyconnector.v1_7_10.net.minecraft.util.Vec3 end, boolean liquids) {
        return rayTraceBlocks(start, end, liquids, false, false);
    }

    /**
     * Null on a miss, as in 1.7.10. The modern clip stands in for the block-by-block walk; a mod block with a collisionRayTrace of its own is asked for it
     * and its own hit is the result (LegacyRayContext), and the others are met in the bounds they set for the position:
     * by default every block is hit through its selection box (OUTLINE: nodes, torches, flowers, which items such as
     * Thaumcraft's wand target); {@code ignoreNoBoundingBox} passes blocks without a collision box (projectiles). Of liquids only still ones stop the line.
     */
    public legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition rayTraceBlocks(legacyconnector.v1_7_10.net.minecraft.util.Vec3 start,
            legacyconnector.v1_7_10.net.minecraft.util.Vec3 end, boolean liquids, boolean ignoreNoBoundingBox, boolean returnLastUncollidable) {
        if (mcc$level == null) return org.kylebeep.legacyconnector.v1_7_10.bridge.OwnWorldReads1710.trace(this, start, end, liquids, ignoreNoBoundingBox, returnLastUncollidable);
        // per-tick traces (HEE's Compendium every player tick) must not load and wait for chunks; an explicit action may (see unloaded), within its
        // bounds, but not a click: a wand's long trace would load all the land it passes
        net.minecraft.world.level.BlockGetter view = lvl() instanceof ServerLevel sl ? new org.kylebeep.legacyconnector.v1_7_10.adapter.ReadyChunksView(sl,
                mcc$mayLoadChunks(sl) && !org.kylebeep.legacyconnector.core.worldgen.LegacySearches.inClick()) : lvl();
        var fluid = liquids ? net.minecraft.world.level.ClipContext.Fluid.SOURCE_ONLY : net.minecraft.world.level.ClipContext.Fluid.NONE;
        var trace = new org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyRayContext(this, lvl() instanceof Level l ? l : null, start.mcc$modern(), end.mcc$modern());
        var hit = view.clip(ignoreNoBoundingBox ? new org.kylebeep.legacyconnector.core.BodiedClip(start.mcc$modern(), end.mcc$modern(), fluid, trace)
                : new net.minecraft.world.level.ClipContext(start.mcc$modern(), end.mcc$modern(), net.minecraft.world.level.ClipContext.Block.OUTLINE, fluid, trace));
        if (liquids) {
            var source = mcc$legacyLiquidSource(view, start, end, hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS ? null : hit.getLocation());
            if (source != null) return source;
        }
        if (hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS) return null;
        var pos = hit.getBlockPos();
        var own = trace.at(pos);
        if (own != null) return own;
        var at = hit.getLocation();
        return new legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition(pos.getX(), pos.getY(), pos.getZ(), hit.getDirection().get3DDataValue(),
                legacyconnector.v1_7_10.net.minecraft.util.Vec3.createVectorHelper(at.x, at.y, at.z));
    }

    /**
     * The first source block (meta 0) of a legacy liquid on the ray before {@code before}: mod fluids have no modern fluid state,
     * so the fluid clip does not see them, but 1.7.10's trace with stopOnLiquid stopped there (buckets, fluid pickers).
     */
    private legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition mcc$legacyLiquidSource(net.minecraft.world.level.BlockGetter view, legacyconnector.v1_7_10.net.minecraft.util.Vec3 start,
            legacyconnector.v1_7_10.net.minecraft.util.Vec3 end, net.minecraft.world.phys.Vec3 before) {
        var from = start.mcc$modern();
        var to = before != null ? before : end.mcc$modern();
        double length = from.distanceTo(to);
        if (length <= 0 || length > 512) return null;
        var dir = to.subtract(from).normalize();
        var cursor = new net.minecraft.core.BlockPos.MutableBlockPos();
        long last = Long.MIN_VALUE;
        for (double d = 0; d <= length; d += 0.05) {
            var at = from.add(dir.scale(d));
            cursor.set(at.x, at.y, at.z);
            if (cursor.asLong() == last) continue;
            last = cursor.asLong();
            var state = view.getBlockState(cursor); // the trace's view: per-tick traces stop at unready chunks
            if (state.getBlock() instanceof org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter && state.liquid()
                    && org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge.legacyMeta(state) == 0) {
                // the face entered: the axis whose cell boundary was crossed last
                var prev = from.add(dir.scale(Math.max(0, d - 0.05)));
                int side = Math.floor(prev.y) != cursor.getY() ? (prev.y < cursor.getY() ? 0 : 1)
                        : Math.floor(prev.z) != cursor.getZ() ? (prev.z < cursor.getZ() ? 2 : 3) : prev.x < cursor.getX() ? 4 : 5;
                return new legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition(cursor.getX(), cursor.getY(), cursor.getZ(), side,
                        legacyconnector.v1_7_10.net.minecraft.util.Vec3.createVectorHelper(at.x, at.y, at.z));
            }
        }
        return null;
    }

    /** Boxes of the blocks colliding with {@code box}, then of the entities near it that others collide with (boats, a mod's vehicles). */
    public List getCollidingBoundingBoxes(Entity entity, AxisAlignedBB box) {
        List out = mcc$blockCollisions(entity, box);
        for (Object o : getEntitiesWithinAABBExcludingEntity(entity, box.expand(0.25D, 0.25D, 0.25D))) {
            Entity other = (Entity) o;
            AxisAlignedBB hull = other.getBoundingBox();
            if (hull != null && hull.intersectsWith(box)) out.add(hull);
            hull = entity == null ? null : entity.getCollisionBox(other); // the original needed an entity here
            if (hull != null && hull.intersectsWith(box)) out.add(hull);
        }
        return out;
    }

    private List mcc$blockCollisions(Entity entity, AxisAlignedBB box) {
        if (mcc$level == null) return org.kylebeep.legacyconnector.v1_7_10.bridge.OwnWorldReads1710.boxes(this, entity, box);
        List<AxisAlignedBB> out = new ArrayList<>();
        var modernEntity = entity == null ? null : entity.mcc$entity();
        for (var shape : lvl().getBlockCollisions(modernEntity, box.mcc$modern())) {
            for (AABB part : shape.toAabbs()) out.add(AxisAlignedBB.mcc$of(part));
        }
        return out;
    }

    @Override
    public int mcc$blockTint(int x, int y, int z, int kind) {
        return BlockAccessView.tint(lvl(), x, y, z, kind);
    }

    public List getEntitiesWithinAABB(Class type, AxisAlignedBB box) {
        return selectEntitiesWithinAABB(type, box, null);
    }

    public List selectEntitiesWithinAABB(Class type, AxisAlignedBB box, legacyconnector.v1_7_10.net.minecraft.command.IEntitySelector selector) {
        List<Object> out = new ArrayList<>();
        if (mcc$level == null) return org.kylebeep.legacyconnector.v1_7_10.bridge.OwnWorldEntities1710.ofType(this, type, box, selector);
        // only the query below knew the parts of multi-part entities
        var wanted = box.mcc$modern();
        var search = org.kylebeep.legacyconnector.core.EntityReach.search(wanted, MAX_ENTITY_RADIUS);
        java.util.function.Predicate<net.minecraft.world.entity.Entity> asked = e -> !(e instanceof org.kylebeep.legacyconnector.core.host.LegacyPartEntity)
                && visibleToLegacy(e) && org.kylebeep.legacyconnector.core.EntityReach.touches(e, wanted, search);
        out.addAll(lvl().getEntities(net.minecraft.world.level.entity.EntityTypeTest.forClass(EntityBridge.modernBase(type)), search, asked));
        org.kylebeep.legacyconnector.core.EntityViewSearch.keep(out, type, EntityBridge.wanted(type), EntityBridge.SEARCH, null,
                selector == null ? null : e -> selector.isEntityApplicable((Entity) e));
        if (lvl() instanceof net.minecraft.server.level.WorldGenRegion region && !inDeepPass()) { // the region itself finds no entity at all
            org.kylebeep.legacyconnector.v1_7_10.bridge.GeneratedEntities1710.answer(region.getLevel(), type, box.mcc$modern(),
                    selector == null ? null : selector::isEntityApplicable, out);
        }
        return out;
    }

    public List getEntitiesWithinAABBExcludingEntity(Entity except, AxisAlignedBB box) {
        List<Entity> out = new ArrayList<>();
        if (mcc$level == null) return org.kylebeep.legacyconnector.v1_7_10.bridge.OwnWorldEntities1710.excluding(this, except, box, null);
        var exceptModern = except == null ? null : except.mcc$entity();
        var wanted = box.mcc$modern();
        var search = org.kylebeep.legacyconnector.core.EntityReach.search(wanted, MAX_ENTITY_RADIUS);
        for (var e : lvl().getEntities(exceptModern, search, World::visibleToLegacy)) {
            if (!org.kylebeep.legacyconnector.core.EntityReach.touches(e, wanted, search)) continue;
            if (e instanceof org.kylebeep.legacyconnector.core.host.LegacyPartEntity part && (part.getParent() == exceptModern || part.legacy() == except || !part.stands())) continue;
            out.add(EntityBridge.wrap(e));
        }
        return out;
    }

    /**
     * Item entities whose stack is empty (merged into another stack, removed on the next tick) are not reported: in 1.7.10 an
     * item entity always held a stack, and mods read {@code getEntityItem().getItem()} without a check.
     */
    private static boolean visibleToLegacy(net.minecraft.world.entity.Entity e) {
        return !(e instanceof net.minecraft.world.entity.item.ItemEntity item) || !item.getItem().isEmpty()
                || item instanceof org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHost; // a mod's own answers a stone for no stack, as 1.7.10's
    }

    public List getEntitiesWithinAABBExcludingEntity(Entity except, AxisAlignedBB box, legacyconnector.v1_7_10.net.minecraft.command.IEntitySelector selector) {
        List<Entity> out = new ArrayList<>();
        for (Object o : getEntitiesWithinAABBExcludingEntity(except, box)) {
            if (selector == null || selector.isEntityApplicable((Entity) o)) out.add((Entity) o);
        }
        return out;
    }

    public Entity findNearestEntityWithinAABB(Class type, AxisAlignedBB box, Entity entity) {
        Entity best = null;
        double bestDist = Double.MAX_VALUE;
        for (Object o : getEntitiesWithinAABB(type, box)) {
            Entity e = (Entity) o;
            if (e == entity) continue;
            double d = e.getDistanceSqToEntity(entity);
            if (d <= bestDist) {
                best = e;
                bestDist = d;
            }
        }
        return best;
    }

    public int countEntities(Class type) {
        return mcc$count(mcc$get$loadedEntityList(this), type);
    }

    /** Those of the class; a mob that never despawns does not count. */
    public static int mcc$count(Iterable<?> entities, Class<?> type) {
        int n = 0;
        for (Object o : entities) if (type.isInstance(o) && !(o instanceof legacyconnector.v1_7_10.net.minecraft.entity.EntityLiving l && l.isNoDespawnRequired())) n++;
        return n;
    }

    /** Those that say they are of the type, as Forge asked each entity: a mod's may count as something else than its class says. */
    public static int mcc$count(Iterable<?> entities, legacyconnector.v1_7_10.net.minecraft.entity.EnumCreatureType type, boolean forSpawnCount) {
        int n = 0;
        for (Object o : entities) if (o instanceof Entity e && e.isCreatureType(type, forSpawnCount)) n++;
        return n;
    }

    /** The folder's own name; the game gives a world's folder as {@code saves/name/.}, whose last part is the dot. */
    public static String mcc$folderName(java.io.File dir) {
        var name = dir.toPath().toAbsolutePath().normalize().getFileName();
        return name == null ? dir.getName() : name.toString();
    }

    public boolean checkNoEntityCollision(AxisAlignedBB box) {
        return checkNoEntityCollision(box, null);
    }

    public boolean checkNoEntityCollision(AxisAlignedBB box, Entity except) {
        // a mod's own world without a level (a structure preview) has the entities it says it has
        if (lvl() == null) {
            for (Object o : getEntitiesWithinAABBExcludingEntity(null, box)) if (o instanceof Entity e && !Entity.mcc$get$isDead(e) && Entity.mcc$get$preventEntitySpawning(e) && e != except) return false;
            return true;
        }
        var exceptModern = except == null ? null : except.mcc$entity();
        return lvl().isUnobstructed(exceptModern, net.minecraft.world.phys.shapes.Shapes.create(box.mcc$modern()));
    }

    private static final java.util.Set<String> MCC_BOX_FAILURES = java.util.concurrent.ConcurrentHashMap.newKeySet();

    public boolean canPlaceEntityOnSide(Block block, int x, int y, int z, boolean skipCollision, int side, Entity placer, ItemStack stack) {
        Block existing = getBlock(x, y, z);
        AxisAlignedBB box = null;
        if (!skipCollision) {
            try {
                box = block.getCollisionBoundingBoxFromPool(this, x, y, z);
            } catch (NullPointerException e) {
                // The block is asked for its box at a position it does not occupy yet, so a block reading its tile entity there
                // (Blood Magic's mimic block, which 1.7.10 only ever placed from its ritual) finds none. Placement goes on without
                // a collision check; once placed the tile exists and the block answers properly.
                if (MCC_BOX_FAILURES.add(block.getClass().getName())) {
                    org.slf4j.LoggerFactory.getLogger("LegacyConnector/World").warn("{} threw asking for its collision box before it was placed; placing it without a collision check", block.getClass().getName(), e);
                }
            }
        }
        if (box != null && !checkNoEntityCollision(box, placer)) return false;
        if (existing.getMaterial() == legacyconnector.v1_7_10.net.minecraft.block.material.Material.circuits
                && block == legacyconnector.v1_7_10.net.minecraft.init.Blocks.anvil) return true;
        return existing.isReplaceable(this, x, y, z) && block.canReplace(this, x, y, z, side, stack);
    }

    // ------------------------------------------------------------------ sound, particles, explosions

    /*
     * A 1.7.10 client world was silent for the three server calls below (its RenderGlobal's sound methods were empty): code running
     * on both sides, as every ItemBlock placement does, is heard once through the server's packet. Client code that wants to be
     * heard calls {@link #playSound(double, double, double, String, float, float, boolean)} or the local player's playSound.
     */
    public void playSoundEffect(double x, double y, double z, String name, float volume, float pitch) {
        Level level = mcc$liveLevel();
        if (level != null && !level.isClientSide()
                && org.kylebeep.legacyconnector.core.LevelTells.playing(name, () -> SoundBridge.play(level, null, x, y, z, name, volume, pitch))) return;
        mcc$tell(l -> l.playSound(name, x, y, z, volume, pitch));
    }

    public void playSoundAtEntity(Entity entity, String asked, float volume, float pitch) {
        String name = org.kylebeep.legacyconnector.v1_7_10.bridge.EntitySounds1710.asked(entity, asked, volume, pitch);
        if (entity == null || name == null) return;
        Level level = mcc$liveLevel();
        // the event was asked above; the level tells the listeners, what it does not play they hear at once
        if (level != null && !level.isClientSide() && org.kylebeep.legacyconnector.core.LevelTells.playing(name,
                () -> SoundBridge.play(level, null, entity.mcc$x(), entity.mcc$y(), entity.mcc$z(), name, volume, pitch,
                        entity.mcc$entity != null ? entity.mcc$entity.getSoundSource() : net.minecraft.sounds.SoundSource.NEUTRAL))) return;
        mcc$tell(l -> l.playSound(name, entity.mcc$x(), entity.mcc$y(), entity.mcc$z(), volume, pitch));
    }

    /** Forge 1.6 hook: the client world returns the updater that plays a minecart's rolling sound, a server world null; the modern game plays that sound itself. */
    public legacyconnector.v1_7_10.net.minecraft.server.gui.IUpdatePlayerListBox getMinecartSoundUpdater(legacyconnector.v1_7_10.net.minecraft.entity.item.EntityMinecart minecart) {
        return null;
    }

    public void playSoundToNearExcept(EntityPlayer player, String asked, float volume, float pitch) {
        String name = org.kylebeep.legacyconnector.v1_7_10.bridge.EntitySounds1710.asked(player, asked, volume, pitch);
        if (player == null || name == null) return;
        Level level = mcc$liveLevel();
        if (level != null && !level.isClientSide() && org.kylebeep.legacyconnector.core.LevelTells.playing(name,
                () -> SoundBridge.play(level, player.mcc$player(), player.mcc$x(), player.mcc$y(), player.mcc$z(), name, volume, pitch))) return;
        mcc$tell(l -> l.playSoundToNearExcept(player, name, player.mcc$x(), player.mcc$y(), player.mcc$z(), volume, pitch));
    }

    public void playSound(double x, double y, double z, String name, float volume, float pitch, boolean distanceDelay) {
        Level level = mcc$liveLevel();
        if (level != null) SoundBridge.play(level, null, x, y, z, name, volume, pitch);
    }

    /** A world effect by its 1.7.10 id; the ids (and some data values) changed, so it is translated to the modern level event. */
    public void playAuxSFX(int type, int x, int y, int z, int data) {
        playAuxSFXAtEntity(null, type, x, y, z, data);
    }

    public void playAuxSFXAtEntity(EntityPlayer player, int type, int x, int y, int z, int data) {
        mcc$tell(l -> l.playAuxSFX(player, type, x, y, z, data));
        if (mcc$level == null) return; // a world of a mod's own: only its listeners hear it
        org.kylebeep.legacyconnector.core.LevelTells.told(org.kylebeep.legacyconnector.v1_7_10.bridge.LevelTells1710.LISTENERS, () -> mcc$effect(player, type, x, y, z, data));
    }

    private void mcc$effect(EntityPlayer player, int type, int x, int y, int z, int data) {
        if (type == 1003 && playToggleSound(x, y, z)) return;
        int[] modern = org.kylebeep.legacyconnector.v1_7_10.bridge.LevelEvents1710.toModern(lvl(), pos(x, y, z), type, data);
        if (modern == null) return;
        lvl().levelEvent(player == null ? null : player.mcc$player(), modern[0], pos(x, y, z), modern[1]);
    }

    /**
     * 1.7.10 effect 1003 ("door toggled"): doors, fence gates and trapdoors all play it. The modern game dropped that level event (each block
     * plays its own sound), so the open or close sound is played here, by block kind and by the open bit (4) of the block's metadata (the
     * upper half of a door answers through its lower half). Wood sounds, as every 1.7.10 door but the iron one that nothing toggles by hand.
     */
    private boolean playToggleSound(int x, int y, int z) {
        Level level = mcc$liveLevel();
        if (level == null || level.isClientSide()) return level != null;
        Block block = getBlock(x, y, z);
        int meta = getBlockMetadata(x, y, z);
        net.minecraft.sounds.SoundEvent sound;
        if (block instanceof legacyconnector.v1_7_10.net.minecraft.block.BlockFenceGate) {
            boolean open = (meta & 4) != 0;
            sound = open ? net.minecraft.sounds.SoundEvents.FENCE_GATE_OPEN : net.minecraft.sounds.SoundEvents.FENCE_GATE_CLOSE;
        } else if (block instanceof legacyconnector.v1_7_10.net.minecraft.block.BlockTrapDoor) {
            boolean open = (meta & 4) != 0;
            sound = open ? net.minecraft.sounds.SoundEvents.WOODEN_TRAPDOOR_OPEN : net.minecraft.sounds.SoundEvents.WOODEN_TRAPDOOR_CLOSE;
        } else if (block instanceof legacyconnector.v1_7_10.net.minecraft.block.BlockDoor) {
            if ((meta & 8) != 0) meta = getBlockMetadata(x, y - 1, z);
            boolean open = (meta & 4) != 0;
            sound = open ? net.minecraft.sounds.SoundEvents.WOODEN_DOOR_OPEN : net.minecraft.sounds.SoundEvents.WOODEN_DOOR_CLOSE;
        } else {
            return false;
        }
        level.playSound(null, pos(x, y, z), sound, net.minecraft.sounds.SoundSource.BLOCKS, 1.0F, level.getRandom().nextFloat() * 0.1F + 0.9F);
        return true;
    }

    public void spawnParticle(String name, double x, double y, double z, double vx, double vy, double vz) {
        // renderers that spawn particles while they draw run a second time in Iris's shadow pass (client only: the flag is global)
        if (isRemote && org.kylebeep.legacyconnector.compat.IrisState.compatShadowPass()) return;
        if (isRemote && org.kylebeep.legacyconnector.v1_6_4.bridge.EditedParticles.spawn(name, this, x, y, z, vx, vy, vz)) return;
        if (mcc$level != null) SoundBridge.particle(lvl(), name, x, y, z, vx, vy, vz);
        mcc$tell(l -> l.spawnParticle(name, x, y, z, vx, vy, vz));
    }

    public Explosion createExplosion(Entity entity, double x, double y, double z, float strength, boolean smoke) {
        return newExplosion(entity, x, y, z, strength, false, smoke);
    }

    public Explosion newExplosion(Entity entity, double x, double y, double z, float strength, boolean fire, boolean smoke) {
        if (isRemote) {
            int id = entity == null || entity.mcc$entity == null ? 0 : entity.mcc$entity.getId();
            // the server tells the client, which draws and hears it
            if (org.kylebeep.legacyconnector.v1_6_4.bridge.OneWorld125.change(this, w -> w.newExplosion(id == 0 ? null : w.getEntityByID(id), x, y, z, strength, fire, smoke))) {
                Explosion there = new Explosion(this, entity, x, y, z, strength);
                there.isFlaming = fire;
                there.isSmoking = smoke;
                return there;
            }
        }
        Level level = mcc$liveLevel();
        if (level == null) return new Explosion(this, entity, x, y, z, strength);
        var modern = level.explode(entity == null ? null : entity.mcc$entity(), x, y, z, strength, fire,
                smoke ? Level.ExplosionInteraction.TNT : Level.ExplosionInteraction.NONE);
        Explosion done = modern == null ? new Explosion(this, entity, x, y, z, strength) : Explosion.mcc$of(this, modern); // the one the events had
        done.isFlaming = fire;
        done.isSmoking = smoke;
        if (modern != null) done.mcc$hit(modern);
        return done;
    }

    // ------------------------------------------------------------------ time and weather

    public long getTotalWorldTime() {
        var info = mcc$modInfo();
        if (info != null) return info.getWorldTotalTime();
        if (lvl() == null) return getWorldInfo().getWorldTotalTime(); // a world a mod builds itself
        return lvl().getLevelData().getGameTime();
    }

    /** Forge: {@code provider.getWorldTime()}; a mod dimension with a clock of its own answers (Mystcraft's ages). */
    public long getWorldTime() {
        var p = mcc$levelObject() == null ? null : mcc$get$provider(this);
        return p != null && org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHosts.overrides(p.getClass(), "getWorldTime") ? p.getWorldTime() : mcc$levelTime();
    }

    /** The time of the level itself (what the shim's default {@code WorldProvider.getWorldTime} returns). */
    public long mcc$levelTime() {
        var info = mcc$modInfo();
        if (info != null) return info.getWorldTime();
        if (lvl() == null) return getWorldInfo().getWorldTime();
        return lvl().getLevelData().getDayTime();
    }

    public void setWorldTime(long time) {
        var p = mcc$levelObject() == null ? null : mcc$get$provider(this);
        if (p != null && org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHosts.overrides(p.getClass(), "setWorldTime", long.class)) p.setWorldTime(time);
        else mcc$setLevelTime(time);
    }

    private void mcc$setLevelTime(long time) {
        var info = mcc$modInfo();
        if (isRemote && org.kylebeep.legacyconnector.v1_6_4.bridge.OneWorld125.change(this, w -> w.setWorldTime(time))) return;
        if (info != null) info.setWorldTime(time);
        else if (mcc$levelObject() instanceof ServerLevel s) s.setDayTime(time);
    }

    /**
     * The world info a mod put in place of this world's own ({@code worldInfo} replaced by reflection), or null. 1.7.10's world asked its info for
     * the time: LOTR's Middle-earth info runs LOTR's own clock (48000-tick days, the Shire date counts those) and ignores setWorldTime.
     */
    private legacyconnector.v1_7_10.net.minecraft.world.storage.WorldInfo mcc$modInfo() {
        var info = worldInfo;
        return info == null || info.getClass() == legacyconnector.v1_7_10.net.minecraft.world.storage.WorldInfo.class ? null : info;
    }

    /** The day time of a mod's world info put in place of this world's own, or {@code fallback} (DimensionTime1710: the modern level's day time). */
    public long mcc$modWorldTime(long fallback) {
        var info = mcc$modInfo();
        return info == null ? fallback : info.getWorldTime();
    }

    /** Asked of the world provider (Forge): a dimension of eternal night or day answers for itself. */
    public boolean isDaytime() {
        var provider = mcc$levelObject() == null ? null : mcc$get$provider(this);
        return provider == null ? mcc$isDaytime() : provider.isDaytime();
    }

    /** The provider's default answer. */
    public final boolean mcc$isDaytime() {
        Level level = mcc$levelObject();
        return level != null && level.isDay();
    }

    /** Registers a listener for world changes: it hears of every changed block, what legacy code does through this world, and the entities that come and go. */
    public void addWorldAccess(IWorldAccess access) {
        if (access == null) return;
        mcc$anyListener = true;
        if (isRemote) org.kylebeep.legacyconnector.v1_12_2.client.LightSets1122.listening = true;
        org.kylebeep.legacyconnector.core.BlockChangeTells.listen(MCC_BLOCK_CHANGES);
        org.kylebeep.legacyconnector.core.LevelTells.listen(org.kylebeep.legacyconnector.v1_7_10.bridge.LevelTells1710.LISTENERS);
        worldAccesses.add(access);
    }

    /** 1.7.10's {@code markAndNotifyBlock} and {@code setBlockMetadataWithNotify}: a change with flag 2 marks the block for every listener. */
    private static final org.kylebeep.legacyconnector.core.BlockChangeTells.Teller MCC_BLOCK_CHANGES = (level, pos, before, after, flags) -> {
        World world = mcc$wrap(level);
        if (world != null) world.mcc$tell(l -> l.markBlockForUpdate(pos.getX(), pos.getY(), pos.getZ()));
    };

    /** Whether any world was ever given a listener (the entity events are not looked at before that). */
    public static volatile boolean mcc$anyListener;

    /** How deep this thread is in telling listeners of something the world has done already. */
    private static final ThreadLocal<int[]> MCC_TELLING = ThreadLocal.withInitial(() -> new int[1]);

    /**
     * Tells every listener. 1.7.10's renderer was one of them and drew the particle; here the world has drawn it already, so a listener
     * that hands the call on to {@code RenderGlobal} must not draw it twice: that one asks {@link #mcc$telling}.
     */
    public void mcc$tell(java.util.function.Consumer<IWorldAccess> event) {
        if (!mcc$hasListeners()) return;
        int[] depth = MCC_TELLING.get();
        depth[0]++;
        try {
            for (IWorldAccess access : worldAccesses) {
                try {
                    event.accept(access);
                } catch (RuntimeException | LinkageError e) {
                    org.kylebeep.legacyconnector.core.degraded.Ledgers.swallowed("1.7.10 IWorldAccess", access, e);
                }
            }
        } finally {
            depth[0]--;
        }
    }

    public boolean mcc$hasListeners() {
        return worldAccesses != null && !worldAccesses.isEmpty();
    }

    /** Whether this thread is telling listeners of something a world has done already (see {@link #mcc$tell}). */
    public static boolean mcc$telling() {
        return MCC_TELLING.get()[0] > 0;
    }

    /** The client worked out the light of these blocks anew ({@code BlockPos.asLong}): 1.7.10's {@code setLightValue} told its listeners of each to draw it again. */
    public void mcc$lightSet(long[] positions) {
        if (positions.length == 0) return;
        mcc$tell(l -> {
            for (long p : positions) l.markBlockForRenderUpdate(BlockPos.getX(p), BlockPos.getY(p), BlockPos.getZ(p));
        });
    }

    /** Whether listeners may be told of a drawing order from this thread, the one the world lives on: chunk meshing and generation workers mark blocks too, the listeners are not made for them. */
    private boolean mcc$listenersThread() {
        Level level = mcc$liveLevel();
        if (level instanceof ServerLevel server) return server.getServer().isSameThread();
        return level != null && level.isClientSide() && net.minecraft.client.Minecraft.getInstance().isSameThread();
    }

    public void removeWorldAccess(IWorldAccess access) {
        worldAccesses.remove(access);
    }

    private final java.util.List<IWorldAccess> worldAccesses = new java.util.concurrent.CopyOnWriteArrayList<>();

    public boolean isRaining() {
        Level level = mcc$levelObject();
        return level != null && level.isRaining();
    }

    public boolean isThundering() {
        Level level = mcc$levelObject();
        return level != null && level.isThundering();
    }

    public boolean canLightningStrikeAt(int x, int y, int z) {
        Level level = mcc$liveLevel();
        return level != null && level.isRainingAt(pos(x, y, z));
    }

    /** Phantom field: how far the rain has come up. */
    @Deprecated
    public float rainingStrength;

    public static float mcc$get$rainingStrength(World e) {
        Level l = e.mcc$levelObject();
        return l == null ? 0.0F : l.rainLevel;
    }

    public static void mcc$set$rainingStrength(World e, float v) {
        Level l = e.mcc$levelObject();
        if (l != null) l.rainLevel = v;
    }

    /** Phantom field: {@link #rainingStrength} a tick ago. */
    @Deprecated
    public float prevRainingStrength;

    public static float mcc$get$prevRainingStrength(World e) {
        Level l = e.mcc$levelObject();
        return l == null ? 0.0F : l.oRainLevel;
    }

    public static void mcc$set$prevRainingStrength(World e, float v) {
        Level l = e.mcc$levelObject();
        if (l != null) l.oRainLevel = v;
    }

    /** Phantom field: {@link #thunderingStrength} a tick ago. */
    @Deprecated
    public float prevThunderingStrength;

    public static float mcc$get$prevThunderingStrength(World e) {
        Level l = e.mcc$levelObject();
        return l == null ? 0.0F : l.oThunderLevel;
    }

    public static void mcc$set$prevThunderingStrength(World e, float v) {
        Level l = e.mcc$levelObject();
        if (l != null) l.oThunderLevel = v;
    }

    /** Phantom field: how far the thunderstorm has come up. */
    @Deprecated
    public float thunderingStrength;

    public static float mcc$get$thunderingStrength(World e) {
        Level l = e.mcc$levelObject();
        return l == null ? 0.0F : l.thunderLevel;
    }

    public static void mcc$set$thunderingStrength(World e, float v) {
        Level l = e.mcc$levelObject();
        if (l != null) l.thunderLevel = v;
    }

    /** Phantom field: ticks the sky is lit by lightning (a client world's; mods set 2 to flash it). */
    @Deprecated
    public int lastLightningBolt;

    public static int mcc$get$lastLightningBolt(World e) {
        Level l = e.mcc$levelObject();
        return l == null || !l.isClientSide ? 0 : org.kylebeep.legacyconnector.v1_7_10.client.SkyFlash1710.get(l);
    }

    public static void mcc$set$lastLightningBolt(World e, int v) {
        Level l = e.mcc$levelObject();
        if (l != null) l.setSkyFlashTime(v);
    }

    public float getRainStrength(float partial) {
        Level level = mcc$levelObject();
        return level == null ? 0 : level.getRainLevel(partial);
    }

    public int getMoonPhase() {
        return mcc$get$provider(this).getMoonPhase(getWorldInfo().getWorldTime());
    }

    public float getCelestialAngle(float partial) {
        return lvl().getTimeOfDay(partial);
    }

    /** Forge's {@code World.getSeed()} is {@code provider.getSeed()}: a mod dimension's provider answers it (Caveworld loads its dimension data there). */
    public long getSeed() {
        WorldProvider p = mcc$get$provider(this);
        if (p != null && org.kylebeep.legacyconnector.v1_7_10.dimension.LegacyChunkGenerator.providerOverridesSeed(p)) return p.getSeed();
        return mcc$levelSeed();
    }

    /** The seed of the level itself (what the shim's default {@code WorldProvider.getSeed} returns). */
    public long mcc$levelSeed() {
        if (lvl() instanceof WorldGenLevel g) return g.getSeed();
        return mcc$homeLevel() instanceof ServerLevel s ? s.getSeed() : 0L;
    }

    /** 1.7.10's {@code World.worldInfo} ({@code field_72986_A}): mods replace it by reflection (LOTR swaps in its own LOTRWorldInfo). */
    protected legacyconnector.v1_7_10.net.minecraft.world.storage.WorldInfo worldInfo;

    public legacyconnector.v1_7_10.net.minecraft.world.storage.WorldInfo getWorldInfo() {
        if (worldInfo == null) worldInfo = new legacyconnector.v1_7_10.net.minecraft.world.storage.WorldInfo(this);
        return worldInfo;
    }

    private boolean mcc$askingSpawn;

    public ChunkCoordinates getSpawnPoint() {
        Level level = mcc$levelObject();
        if (level != null && !mcc$askingSpawn) {
            // Forge asked the world provider; a mod's may keep a spawn point of its own for its dimension
            WorldProvider p = mcc$get$provider(this);
            if (p != null && p.worldObj != null && org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHosts.overrides(p.getClass(), "getSpawnPoint")) {
                mcc$askingSpawn = true;
                try {
                    ChunkCoordinates own = p.getSpawnPoint();
                    if (own != null) return own;
                } finally {
                    mcc$askingSpawn = false;
                }
            }
        }
        BlockPos spawn = level == null ? BlockPos.ZERO : level.getSharedSpawnPos();
        return new ChunkCoordinates(spawn.getX(), spawn.getY(), spawn.getZ());
    }

    public String getProviderName() {
        return mcc$get$provider(this).getDimensionName();
    }

    /** A world event every player hears wherever they are (the wither's spawn, the dragon's death). */
    public void playBroadcastSound(int type, int x, int y, int z, int data) {
        Level level = mcc$liveLevel();
        int modern = org.kylebeep.legacyconnector.v1_7_10.bridge.LevelEvents1710.broadcast(type);
        if (level != null && modern >= 0) org.kylebeep.legacyconnector.core.LevelTells.told(org.kylebeep.legacyconnector.v1_7_10.bridge.LevelTells1710.LISTENERS,
                () -> level.globalLevelEvent(modern, pos(x, y, z), data));
        mcc$tell(l -> l.broadcastSound(type, x, y, z, data));
    }

    /** The block changes legacy code recorded for an item use (Forge's snapshot list; the modern snapshots are separate). */
    public java.util.ArrayList capturedBlockSnapshots = new java.util.ArrayList();

    /** Phantom: redirected to {@link #mcc$get$captureBlockSnapshots}. Forge's flag that block changes are being recorded for an item use. */
    @Deprecated
    public boolean captureBlockSnapshots;

    public static boolean mcc$get$captureBlockSnapshots(World w) {
        Level level = w.mcc$liveLevel(); // a generation step records nothing: the server's own recording is not its business
        return level != null && level.captureBlockSnapshots;
    }

    /**
     * Legacy code turns the capture off around changes that must apply at once (bonemeal effects). Turning it on is ignored: the
     * modern snapshots would never be replayed or cleared by legacy code, which reads its own snapshot list.
     */
    public static void mcc$set$captureBlockSnapshots(World w, boolean capture) {
        Level level = w.mcc$liveLevel();
        if (level != null && !capture) level.captureBlockSnapshots = false;
    }

    // ------------------------------------------------------------------ sky, sun and stars (World asks the provider, which answers with the *Body methods)

    private static float clamp01(float f) {
        return f < 0.0F ? 0.0F : Math.min(f, 1.0F);
    }

    /** The day-light curve 1.7.10 used for the sky: cos of the sun angle, scaled and clamped to 0..1. */
    private float mcc$daylight(float partial, float offset) {
        return clamp01(net.minecraft.util.Mth.cos(getCelestialAngle(partial) * (float) Math.PI * 2.0F) * 2.0F + offset);
    }

    public legacyconnector.v1_7_10.net.minecraft.util.Vec3 getSkyColor(Entity entity, float partial) {
        return mcc$get$provider(this).getSkyColor(entity, partial);
    }

    /** Vanilla's sky colour: the biome's sky colour darkened at night and greyed by rain and thunder. */
    public legacyconnector.v1_7_10.net.minecraft.util.Vec3 getSkyColorBody(Entity entity, float partial) {
        float light = mcc$daylight(partial, 0.5F);
        int color = 0x78A7FF;
        try {
            if (entity != null) {
                BlockPos p = BlockPos.containing(entity.mcc$x(), entity.mcc$y(), entity.mcc$z());
                if (mcc$hasChunkAt(p)) color = lvl().getBiome(p).value().getSkyColor();
            }
        } catch (RuntimeException e) {
            // no biome here: the default sky
        }
        float r = (color >> 16 & 255) / 255.0F * light;
        float g = (color >> 8 & 255) / 255.0F * light;
        float b = (color & 255) / 255.0F * light;
        float rain = getRainStrength(partial);
        if (rain > 0.0F) {
            float grey = (r * 0.3F + g * 0.59F + b * 0.11F) * 0.6F;
            float keep = 1.0F - rain * 0.75F;
            r = r * keep + grey * (1.0F - keep);
            g = g * keep + grey * (1.0F - keep);
            b = b * keep + grey * (1.0F - keep);
        }
        float thunder = getWeightedThunderStrength(partial);
        if (thunder > 0.0F) {
            float grey = (r * 0.3F + g * 0.59F + b * 0.11F) * 0.2F;
            float keep = 1.0F - thunder * 0.75F;
            r = r * keep + grey * (1.0F - keep);
            g = g * keep + grey * (1.0F - keep);
            b = b * keep + grey * (1.0F - keep);
        }
        return legacyconnector.v1_7_10.net.minecraft.util.Vec3.createVectorHelper(r, g, b);
    }

    public legacyconnector.v1_7_10.net.minecraft.util.Vec3 getCloudColour(float partial) {
        return mcc$get$provider(this).drawClouds(partial);
    }

    /** Vanilla's cloud colour: white, darker at night and grey in rain and thunder. */
    public legacyconnector.v1_7_10.net.minecraft.util.Vec3 drawCloudsBody(float partial) {
        float light = mcc$daylight(partial, 0.5F);
        float r = 1.0F, g = 1.0F, b = 1.0F;
        float rain = getRainStrength(partial);
        if (rain > 0.0F) {
            float grey = (r * 0.3F + g * 0.59F + b * 0.11F) * 0.6F;
            float keep = 1.0F - rain * 0.95F;
            r = r * keep + grey * (1.0F - keep);
            g = g * keep + grey * (1.0F - keep);
            b = b * keep + grey * (1.0F - keep);
        }
        r *= light * 0.9F + 0.1F;
        g *= light * 0.9F + 0.1F;
        b *= light * 0.85F + 0.15F;
        float thunder = getWeightedThunderStrength(partial);
        if (thunder > 0.0F) {
            float grey = (r * 0.3F + g * 0.59F + b * 0.11F) * 0.2F;
            float keep = 1.0F - thunder * 0.95F;
            r = r * keep + grey * (1.0F - keep);
            g = g * keep + grey * (1.0F - keep);
            b = b * keep + grey * (1.0F - keep);
        }
        return legacyconnector.v1_7_10.net.minecraft.util.Vec3.createVectorHelper(r, g, b);
    }

    public legacyconnector.v1_7_10.net.minecraft.util.Vec3 getFogColor(float partial) {
        return mcc$get$provider(this).getFogColor(getCelestialAngle(partial), partial);
    }

    public float getStarBrightness(float partial) {
        return mcc$get$provider(this).getStarBrightness(partial);
    }

    public float getStarBrightnessBody(float partial) {
        float f = 1.0F - mcc$daylight(partial, 0.25F);
        return f * f * 0.5F;
    }

    public float getSunBrightness(float partial) {
        return mcc$get$provider(this).getSunBrightness(partial);
    }

    /** How bright the sun makes the world (0.2 at night .. 1 at noon), dimmed by rain and thunder. */
    public float getSunBrightnessBody(float partial) {
        float f = mcc$daylight(partial, 0.2F);
        f *= 1.0F - getRainStrength(partial) * 5.0F / 16.0F;
        f *= 1.0F - getWeightedThunderStrength(partial) * 5.0F / 16.0F;
        return f * 0.8F + 0.2F;
    }

    /** Forge: the raw daylight factor (0 at night .. 1 at noon) after rain and thunder. */
    public float getSunBrightnessFactor(float partial) {
        float f = mcc$daylight(partial, 0.5F);
        f = (float) (f * (1.0D - getRainStrength(partial) * 5.0F / 16.0D));
        f = (float) (f * (1.0D - getWeightedThunderStrength(partial) * 5.0F / 16.0D));
        return f;
    }

    /** Phantom: how much darker than full daylight the sky is (0 by day, 11 at night). */
    @Deprecated
    public int skylightSubtracted;

    /** In a world of a mod's own: what the mod says, day before that. */
    private int mcc$ownDarkness;

    public static int mcc$get$skylightSubtracted(World w) {
        return w.mcc$level == null ? w.mcc$ownDarkness : w.lvl().getSkyDarken();
    }

    /** Kept until the level works it out again next tick, as 1.7.10's did. */
    public static void mcc$set$skylightSubtracted(World w, int v) {
        if (w.mcc$level == null) w.mcc$ownDarkness = v;
        org.kylebeep.legacyconnector.core.SkyDarken.set(w.mcc$liveLevel(), v);
    }

    public int calculateSkylightSubtracted(float partial) {
        return (int) ((1.0F - mcc$get$provider(this).getSunBrightnessFactor(partial)) * 11.0F); // Forge asks the provider
    }

    /** The height the sky's horizon is drawn at (the provider's: 63, or 0 in flat worlds). */
    public double getHorizon() {
        return mcc$get$provider(this).getHorizon();
    }

    public void setRainStrength(float strength) {
        Level level = mcc$fullLevel();
        if (level != null) level.setRainLevel(strength);
    }

    public void setThunderStrength(float strength) {
        Level level = mcc$fullLevel();
        if (level != null) level.setThunderLevel(strength);
    }

    // ------------------------------------------------------------------ weather, snow and ice

    /** One step of the game's own weather. */
    public void updateWeatherBody() {
        org.kylebeep.legacyconnector.core.WeatherStep.run(mcc$fullLevel());
    }

    public void updateWeather() {
        mcc$get$provider(this).updateWeather();
    }

    /** The rain and thunder strength start at the saved weather. */
    public void calculateInitialWeatherBody() {
        org.kylebeep.legacyconnector.core.WeatherStep.startFromData(mcc$fullLevel());
    }

    public void calculateInitialWeather() {
        mcc$get$provider(this).calculateInitialWeather();
    }

    /** Sky light is computed by the modern light engine. */
    public void calculateInitialSkylight() {
    }

    public boolean canBlockFreeze(int x, int y, int z, boolean byWater) {
        return mcc$get$provider(this).canBlockFreeze(x, y, z, byWater);
    }

    /** Whether still water here turns to ice: a cold biome, dim light, and (with {@code byWater}) not surrounded by water. */
    public boolean canBlockFreezeBody(int x, int y, int z, boolean byWater) {
        try {
            BlockPos p = pos(x, y, z);
            var land = mcc$land(p);
            return land != null && org.kylebeep.legacyconnector.core.LegacyChunkRead.asked(land, p, () -> land.getBiome(p).value().shouldFreeze(land, p, byWater), false);
        } catch (RuntimeException e) {
            return false;
        }
    }

    public boolean isBlockFreezableNaturally(int x, int y, int z) {
        return canBlockFreeze(x, y, z, true);
    }

    /** Whether a snow layer may form here: a cold biome and (with {@code checkLight}) dim light and air above a block snow can rest on. */
    public boolean canSnowAtBody(int x, int y, int z, boolean checkLight) {
        try {
            BlockPos p = pos(x, y, z);
            var land = mcc$land(p);
            if (land == null) return false;
            return org.kylebeep.legacyconnector.core.LegacyChunkRead.asked(land, p, () -> {
                var biome = land.getBiome(p).value();
                return checkLight ? biome.shouldSnow(land, p) : !biome.warmEnoughToRain(p); // without the light the old check ended here
            }, false);
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** Whether the biome here is humid (rainfall above 0.85: jungles and swamps); Forge asks the provider. */
    public boolean isBlockHighHumidity(int x, int y, int z) {
        // Forge: the dimension's provider answers (by default from the biome)
        var provider = mcc$get$provider(this);
        if (provider != null) return provider.isBlockHighHumidity(x, y, z);
        var biome = getBiomeGenForCoords(x, z);
        return biome != null && biome.isHighHumidity();
    }

    /** Whether the player may break the block (spawn protection and world border on a server). */
    public boolean canMineBlockBody(EntityPlayer player, int x, int y, int z) {
        Level level = mcc$liveLevel();
        if (level == null || player == null || player.mcc$player() == null) return true;
        return level.mayInteract(player.mcc$player(), pos(x, y, z));
    }

    /** Puts out the fire on the given side of the block (the player punched it), as vanilla did. */
    public boolean extinguishFire(EntityPlayer player, int x, int y, int z, int side) {
        switch (side) {
            case 0 -> y--;
            case 1 -> y++;
            case 2 -> z--;
            case 3 -> z++;
            case 4 -> x--;
            case 5 -> x++;
            default -> { }
        }
        if (getBlock(x, y, z) != legacyconnector.v1_7_10.net.minecraft.init.Blocks.fire) return false;
        playAuxSFXAtEntity(player, 1004, x, y, z, 0);
        setBlockToAir(x, y, z);
        return true;
    }

    // ------------------------------------------------------------------ light and heights

    /** The light level of the block (sky light less the time of day, or block light), as {@link #getBlockLightValue}. */
    public int getBlockLightValue_do(int x, int y, int z, boolean useNeighbours) {
        if (mcc$level == null) return org.kylebeep.legacyconnector.v1_7_10.bridge.OwnWorldReads1710.light(this, x, y, z, useNeighbours);
        if (y < mcc$buildBottom()) return 0;
        return getBlockLightValue(x, y, z);
    }

    /** The lowest value of the chunk's height map (where sky light may reach the lowest). */
    public int getChunkHeightMapMinimum(int x, int z) {
        if (mcc$level == null) return org.kylebeep.legacyconnector.v1_7_10.bridge.OwnWorldReads1710.lowestHeight(this, x, z);
        var chunk = mcc$chunkAccess(x >> 4, z >> 4);
        if (chunk == null) return 0;
        int min = Integer.MAX_VALUE;
        for (int cx = 0; cx < 16; cx++) {
            for (int cz = 0; cz < 16; cz++) min = Math.min(min, chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, cx, cz) + 1);
        }
        return legacyY(min);
    }

    /** Sky light of a column changed between two heights: the modern engine relights the blocks. */
    public void markBlocksDirtyVertical(int x, int z, int y1, int y2) {
        if (y1 > y2) {
            int t = y1;
            y1 = y2;
            y2 = t;
        }
        var engine = lvl().getLightEngine();
        if (engine != null && !mcc$get$provider(this).hasNoSky) {
            for (int y = y1; y <= y2 && y - y1 < 512; y++) engine.checkBlock(pos(x, y, z));
        }
        markBlockRangeForRenderUpdate(x, y1, z, x, y2, z);
    }

    /**
     * The local difficulty (1.7.10's {@code func_147473_B}): grows with the time players spent in the chunk and the moon phase, scaled
     * by the difficulty setting.
     */
    public float func_147473_B(int x, int y, int z) {
        // a World without a level (entities built during init to read their settings): no chunk, no time spent in it
        if (lvl() == null) return 0.0F;
        var difficulty = lvl().getDifficulty();
        boolean hard = difficulty == net.minecraft.world.Difficulty.HARD;
        float f = 0.0F;
        var chunk = mcc$chunkAccess(x >> 4, z >> 4);
        if (chunk != null) {
            f += clamp01(chunk.getInhabitedTime() / 3600000.0F) * (hard ? 1.0F : 0.75F);
            f += getCurrentMoonPhaseFactor() * 0.25F;
        }
        if (difficulty == net.minecraft.world.Difficulty.EASY || difficulty == net.minecraft.world.Difficulty.PEACEFUL) {
            f *= difficulty.getId() / 2.0F;
        }
        return Math.max(0.0F, Math.min(f, hard ? 1.5F : 1.0F));
    }

    // ------------------------------------------------------------------ ticks and updates the modern level runs itself

    /** The world's tick (weather and spawning) is run by the modern level. */
    public void tick() {
    }

    /** Scheduled block updates are run by the modern level; nothing is pending here. */
    public boolean tickUpdates(boolean runAll) {
        return false;
    }

    /** Entities and tile entities are ticked by the modern level. */
    public void updateEntities() {
        if (mcc$level == null) {
            org.kylebeep.legacyconnector.v1_7_10.bridge.OwnWorldEntities1710.tick(this);
            org.kylebeep.legacyconnector.v1_7_10.bridge.OwnWorldReads1710.tickTiles(this);
        }
        mcc$dropMarked();
    }

    /** A scheduled update read back from a save ({@code func_147446_b}): it keeps its delay and priority, whatever a generator switched on. */
    public void func_147446_b(int x, int y, int z, Block block, int delay, int priority) {
        if (block != null && block.getMaterial() != legacyconnector.v1_7_10.net.minecraft.block.material.Material.air) mcc$schedule(x, y, z, block, delay, priority);
    }

    /** Runs one tick of the entity now (1.7.10: updateEntityWithOptionalForce(entity, true)). */
    public void updateEntity(Entity entity) {
        updateEntityWithOptionalForce(entity, true);
    }

    /** Tile entities added in bulk (a chunk's, after a move): each joins the world at its position. */
    public void func_147448_a(java.util.Collection tiles) {
        if (tiles == null) return;
        for (Object o : tiles) {
            if (o instanceof TileEntity te) addTileEntity(te);
        }
    }

    /**
     * The tile entity is told {@code onChunkUnload} and leaves the ticking list at the end of the tick; its chunk keeps it (multiparts do this when
     * they stop needing ticks).
     */
    public void markTileEntityForRemoval(TileEntity te) {
        if (te != null) mcc$marked.add(te);
    }

    private final List<TileEntity> mcc$marked = new ArrayList<>();

    /** What {@link #updateEntities} did with the marked tile entities; the level's tick asks for it. */
    public final void mcc$dropMarked() {
        if (mcc$marked.isEmpty()) return;
        var marked = new ArrayList<>(mcc$marked);
        for (TileEntity te : marked) te.onChunkUnload();
        mcc$get$loadedTileEntityList(this).removeAll(marked);
        mcc$marked.clear();
    }

    /** Notifies the world listeners that static entities (paintings, item frames) changed. */
    public void func_147450_X() {
        mcc$tell(IWorldAccess::onStaticEntitiesChanged);
    }

    /** Sets the total world time ({@code func_82738_a}; the game time of the server level). */
    public void func_82738_a(long time) {
        if (mcc$fullLevel() instanceof ServerLevel s && s.getLevelData() instanceof net.minecraft.world.level.storage.ServerLevelData data) {
            data.setGameTime(time);
        }
    }

    /** Session locks belong to the modern save; there is no lock to lose here. */
    public void checkSessionLock() {
    }

    /** Disconnecting is handled by the modern client. */
    public void sendQuittingDisconnectingPacket() {
    }

    // ------------------------------------------------------------------ entities

    public List getLoadedEntityList() {
        return mcc$get$loadedEntityList(this);
    }

    public String getDebugLoadedEntities() {
        return "All: " + mcc$get$loadedEntityList(this).size();
    }

    /** Entities joining the world in bulk (moved in from another dimension or a saved area): each is spawned if not yet in it. */
    public void addLoadedEntities(List entities) {
        if (entities == null) return;
        if (mcc$level == null) {
            org.kylebeep.legacyconnector.v1_7_10.bridge.OwnWorldEntities1710.load(this, entities);
            return;
        }
        for (Object o : new ArrayList<>(entities)) {
            if (o instanceof Entity e) joinEntityInSurroundings(e);
        }
    }

    /** Entities leaving the world without dying (moved elsewhere): removed from the level. Players are left to the server. */
    public void unloadEntities(List entities) {
        if (entities == null) return;
        if (mcc$level == null) {
            org.kylebeep.legacyconnector.v1_7_10.bridge.OwnWorldEntities1710.unload(this, entities);
            return;
        }
        for (Object o : new ArrayList<>(entities)) {
            if (o instanceof Entity e && e.mcc$entity != null && !(e.mcc$entity instanceof net.minecraft.world.entity.player.Player)) {
                e.mcc$entity.remove(net.minecraft.world.entity.Entity.RemovalReason.CHANGED_DIMENSION);
            }
        }
    }

    /** Spawns the entity unless the world already has it (vanilla also loaded the chunks around it). */
    public void joinEntityInSurroundings(Entity entity) {
        if (entity == null) return;
        if (entity.mcc$entity != null && !entity.mcc$entity.isRemoved() && entity.mcc$entity.level() == mcc$fullLevel()
                && mcc$fullLevel() instanceof ServerLevel s && s.getEntity(entity.mcc$entity.getUUID()) != null) {
            return;
        }
        spawnEntityInWorld(entity);
    }

    /** Removes the entity at once (vanilla: without the end-of-tick cleanup). Players stay: the server removes them when they leave. */
    public void removePlayerEntityDangerously(Entity entity) {
        if (entity == null) return;
        if (mcc$level == null) {
            org.kylebeep.legacyconnector.v1_7_10.bridge.OwnWorldEntities1710.removeNow(this, entity);
            return;
        }
        if (entity.mcc$entity != null && entity.mcc$entity instanceof net.minecraft.world.entity.player.Player) return;
        entity.setDead();
    }

    /** How many entities of the spawn category the world holds ({@code forSpawnCount}: only those that count against the mob cap). */
    public int countEntities(legacyconnector.v1_7_10.net.minecraft.entity.EnumCreatureType type, boolean forSpawnCount) {
        // the server thread only (see mcc$get$loadedEntityList): a generator's spawn checks count nothing rather than race the entity storage
        if (type != null && mcc$level == null) return mcc$count(mcc$get$loadedEntityList(this), type, forSpawnCount);
        if (type == null || !(mcc$levelObject() instanceof ServerLevel s) || !s.getServer().isSameThread()) return 0;
        return mcc$count(mcc$get$loadedEntityList(this), type, forSpawnCount);
    }

    /** Sets whether hostile and peaceful mobs spawn naturally in this world; the provider decides, as in Forge. */
    public void setAllowedSpawnTypes(boolean hostile, boolean peaceful) {
        WorldProvider p = mcc$get$provider(this);
        if (p != null && p.worldObj != null) p.setAllowedSpawnTypes(hostile, peaceful);
        else mcc$applySpawnTypes(hostile, peaceful);
    }

    public void mcc$applySpawnTypes(boolean hostile, boolean peaceful) {
        Level level = mcc$fullLevel();
        if (level != null) level.setSpawnSettings(hostile, peaceful);
    }

    /** A path for the entity to another entity (to its feet), as {@link #getEntityPathToXYZ}. */
    public legacyconnector.v1_7_10.net.minecraft.pathfinding.PathEntity getPathEntityToEntity(Entity entity, Entity target, float distance,
            boolean passOpenDoors, boolean openDoors, boolean avoidWater, boolean swim) {
        // a coremod that took this method over answers first (1.7.10 never routed this method through getEntityPathToXYZ, so that one's hooks stay out)
        Object[] hooked = org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesMobs.pathToEntity(this, entity, target, distance, passOpenDoors, openDoors,
                avoidWater, swim);
        if (hooked != null) return (legacyconnector.v1_7_10.net.minecraft.pathfinding.PathEntity) hooked[0];
        if (target == null) return null;
        return mcc$pathTo(entity, target.mcc$x(), target.mcc$y(), target.mcc$z(), distance,
                passOpenDoors, openDoors, avoidWater, swim);
    }

    /** Whether any block that is not air overlaps the box. */
    public boolean checkBlockCollision(AxisAlignedBB box) {
        int x1 = (int) Math.floor(box.minX), x2 = (int) Math.floor(box.maxX + 1.0D);
        int y1 = (int) Math.floor(box.minY), y2 = (int) Math.floor(box.maxY + 1.0D);
        int z1 = (int) Math.floor(box.minZ), z2 = (int) Math.floor(box.maxZ + 1.0D);
        if (box.minX < 0.0D) x1--;
        if (box.minY < 0.0D) y1--;
        if (box.minZ < 0.0D) z1--;
        for (int x = x1; x < x2; x++) {
            for (int y = y1; y < y2; y++) {
                for (int z = z1; z < z2; z++) {
                    Block block = getBlock(x, y, z);
                    if (block != null && block.getMaterial() != legacyconnector.v1_7_10.net.minecraft.block.material.Material.air) return true;
                }
            }
        }
        var site = org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.BLOCK_COLLISION_EXTRA; // coremod hook site (no-op unless listed)
        return site.listed() && org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.blockCollisionExtra(this, box);
    }

    /** The world's crash report section: its name, chunk statistics and level data. */
    public legacyconnector.v1_7_10.net.minecraft.crash.CrashReportCategory addWorldInfoToCrashReport(legacyconnector.v1_7_10.net.minecraft.crash.CrashReport report) {
        var category = report.makeCategoryDepth("Affected level", 1);
        category.addCrashSection("Level name", getWorldInfo().getWorldName());
        category.addCrashSectionCallable("All players", () -> mcc$get$playerEntities(this).size() + " total");
        category.addCrashSectionCallable("Chunk stats", () -> getChunkProvider().makeString());
        category.addCrashSection("Level", String.valueOf(lvl()));
        return category;
    }

    // ------------------------------------------------------------------ spawn and structures

    /** Sets the world spawn to the first surface block from (8, 64, 8) (vanilla's default spawn search). */
    public void setSpawnLocation() {
        setSpawnLocation(8, 64, 8);
    }

    public void setSpawnLocation(int x, int y, int z) {
        if (isRemote && org.kylebeep.legacyconnector.v1_6_4.bridge.OneWorld125.change(this, w -> w.setSpawnLocation(x, y, z))) return;
        WorldProvider p = mcc$levelObject() == null || mcc$askingSpawn ? null : mcc$get$provider(this);
        if (p != null && p.worldObj != null
                && org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHosts.overrides(p.getClass(), "setSpawnPoint", int.class, int.class, int.class)) {
            mcc$askingSpawn = true;
            try {
                p.setSpawnPoint(x, y, z); // a mod's provider keeps the spawn point of its dimension itself
            } finally {
                mcc$askingSpawn = false;
            }
            return;
        }
        // it went to the world's info, and another dimension's (DerivedWorldInfo) does nothing with it
        if (mcc$levelObject() instanceof ServerLevel s && s.dimension() == net.minecraft.world.level.Level.OVERWORLD) s.setDefaultSpawnPos(new BlockPos(x, y, z), 0.0F);
    }

    /**
     * The nearest structure of a legacy name ("Stronghold", "Village", "Mineshaft", "Temple", "Fortress", "Monument"): the modern
     * structure locator (what eyes of ender use), within 100 chunks. Null when there is none or this is not the server thread.
     */
    public ChunkPosition findClosestStructure(String name, int x, int y, int z) {
        if (mcc$level == null) return getChunkProvider().findClosestStructure(this, name, x, y, z);
        // 1.7.10: World.func_147440_a asked the chunk provider; a mod dimension's provider answers for the structures it generates itself
        var legacy = org.kylebeep.legacyconnector.v1_7_10.dimension.LegacyChunkGenerator.legacyProviderOf(this);
        if (legacy != null && org.kylebeep.legacyconnector.v1_7_10.dimension.LegacyChunkGenerator.answersLocate(legacy, name)) {
            try {
                return name == null ? null : org.kylebeep.legacyconnector.core.worldgen.LegacySearches.run(legacy, name, x, z, true, () -> legacy.findClosestStructure(this, name, x, y, z));
            } catch (RuntimeException | LinkageError failure) {
                org.kylebeep.legacyconnector.core.degraded.Ledgers.swallowed("legacy findClosestStructure", legacy, failure);
                return null;
            }
        }
        return mcc$locateStructure(name, x, y, z);
    }

    /** What the game itself knows: the modern structure locator (the default answer of a chunk provider that has none of its own). */
    public ChunkPosition mcc$locateStructure(String name, int x, int y, int z) {
        if (name == null || !(mcc$liveLevel() instanceof ServerLevel level) || !level.getServer().isSameThread()) return null;
        String[] ids = switch (name) {
            case "Stronghold" -> new String[] {"stronghold"};
            case "Village" -> new String[] {"village_plains", "village_desert", "village_savanna", "village_snowy", "village_taiga"};
            case "Mineshaft" -> new String[] {"mineshaft", "mineshaft_mesa"};
            case "Temple" -> new String[] {"desert_pyramid", "jungle_pyramid", "swamp_hut", "igloo"};
            case "Fortress" -> new String[] {"fortress"};
            case "Monument" -> new String[] {"monument"};
            default -> new String[0];
        };
        try {
            var registry = level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.STRUCTURE);
            List<net.minecraft.core.Holder<net.minecraft.world.level.levelgen.structure.Structure>> holders = new ArrayList<>();
            for (String id : ids) {
                registry.getHolder(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.STRUCTURE,
                        net.minecraft.resources.ResourceLocation.withDefaultNamespace(id))).ifPresent(holders::add);
            }
            if (holders.isEmpty()) return null;
            var found = org.kylebeep.legacyconnector.v1_7_10.dimension.LegacyChunkGenerator.locateNatively(() -> level.getChunkSource().getGenerator()
                    .findNearestMapStructure(level, net.minecraft.core.HolderSet.direct(holders), pos(x, y, z), 100, false));
            if (found == null) return null;
            BlockPos at = found.getFirst();
            return new ChunkPosition(at.getX(), legacyY(at.getY()), at.getZ());
        } catch (RuntimeException e) {
            return null;
        }
    }

    // ------------------------------------------------------------------ helpers used by other shims

    public int mcc$maxBuildHeight() {
        LevelAccessor level = lvl();
        return level == null ? 256 : level.getMaxBuildHeight(); // a world of a mod's own (a multiblock preview) is as high as 1.7.10's
    }

    public void mcc$playPlaceSound(Block block, int x, int y, int z) {
        playSoundEffect(x + 0.5, y + 0.5, z + 0.5, block.stepSound.getPlaceSound(), (block.stepSound.getVolume() + 1.0F) / 2.0F,
                block.stepSound.getPitch() * 0.8F);
    }

    public void mcc$dropXp(int x, int y, int z, int amount) {
        if (mcc$liveLevel() instanceof ServerLevel s && amount > 0) {
            net.minecraft.world.entity.ExperienceOrb.award(s, net.minecraft.world.phys.Vec3.atCenterOf(pos(x, y, z)), amount);
        }
    }

    @Override
    public String toString() {
        return "LegacyWorld{" + lvl() + "}";
    }

    /** Forge: chunks held loaded by chunk-loading tickets. */
    public com.google.common.collect.ImmutableSetMultimap<ChunkCoordIntPair, legacyconnector.v1_7_10.net.minecraftforge.common.ForgeChunkManager.Ticket> getPersistentChunks() {
        return legacyconnector.v1_7_10.net.minecraftforge.common.ForgeChunkManager.getPersistentChunksFor(this);
    }

    public GameRules getGameRules() {
        return GameRules.mcc$of(mcc$levelObject());
    }

    /** Whether any block overlapping the box has the given material (vanilla: water checks of items, entities). */
    public boolean isMaterialInBB(legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB box,
            legacyconnector.v1_7_10.net.minecraft.block.material.Material material) {
        int x1 = (int) Math.floor(box.minX), x2 = (int) Math.floor(box.maxX + 1.0);
        int y1 = (int) Math.floor(box.minY), y2 = (int) Math.floor(box.maxY + 1.0);
        int z1 = (int) Math.floor(box.minZ), z2 = (int) Math.floor(box.maxZ + 1.0);
        for (int x = x1; x < x2; x++) {
            for (int y = y1; y < y2; y++) {
                for (int z = z1; z < z2; z++) {
                    var block = getBlock(x, y, z);
                    if (block != null && block.getMaterial() == material) return true;
                }
            }
        }
        return false;
    }

    /** Whether any block overlapping the box is a liquid. */
    public boolean isAnyLiquid(legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB box) {
        int x1 = (int) Math.floor(box.minX), x2 = (int) Math.floor(box.maxX + 1.0);
        int y1 = (int) Math.floor(box.minY), y2 = (int) Math.floor(box.maxY + 1.0);
        int z1 = (int) Math.floor(box.minZ), z2 = (int) Math.floor(box.maxZ + 1.0);
        for (int x = x1; x < x2; x++) {
            for (int y = Math.max(mcc$buildBottom(), y1); y < y2; y++) {
                for (int z = z1; z < z2; z++) {
                    var block = getBlock(x, y, z);
                    if (block != null && block.getMaterial().isLiquid()) return true;
                }
            }
        }
        return false;
    }

    /** The calendar date (vanilla: the real clock; mods time-limit features by it). */
    public java.util.Calendar getCurrentDate() {
        java.util.Calendar calendar = java.util.Calendar.getInstance();
        calendar.setTimeInMillis(System.currentTimeMillis());
        return calendar;
    }

    /**
     * 1.7.10's {@code func_147453_f} under its later MCP name (what translated mods call): tells the comparators beside the block, and
     * those behind a solid neighbour, that its output may have changed. Nothing else is notified. {@code TileEntity.markDirty} calls it
     * on every save; notifying all neighbours there made tiles that react to neighbour changes by saving (DragonAPI's redstone check,
     * then {@code syncAllData}) update each other in an endless chain that stalled the server.
     */
    public void updateNeighborsAboutBlockChange(int x, int y, int z, Block block) {
        func_147453_f(x, y, z, block);
    }

    /** Phantom: redirected to {@link #mcc$get$restoringBlockSnapshots}. While Forge puts snapshots back, nothing drops. */
    @Deprecated
    public boolean restoringBlockSnapshots;
    private boolean mcc$restoringSnapshots;

    public static boolean mcc$get$restoringBlockSnapshots(World w) {
        LevelAccessor step = w.mcc$sharedStep();
        if (step == null) return w.mcc$restoringSnapshots;
        StepSwitches own = mcc$switches(step, false);
        return own != null && own.restoringSnapshots;
    }

    public static void mcc$set$restoringBlockSnapshots(World w, boolean on) {
        LevelAccessor step = w.mcc$sharedStep();
        if (step == null) {
            w.mcc$restoringSnapshots = on;
            return;
        }
        StepSwitches own = mcc$switches(step, on);
        if (own != null) own.restoringSnapshots = on;
    }

    public boolean updateLightByType(EnumSkyBlock type, int x, int y, int z) {
        LevelAccessor level = lvl();
        if (!doChunksNearChunkExist(x, y, z, 17)) return false;
        if (level == null) return true; // no light spreads in a world of a mod's own
        if (level instanceof Level live) org.kylebeep.legacyconnector.core.network.LightRecheck.check(live, pos(x, y, z));
        else if (level.getLightEngine() != null) level.getLightEngine().checkBlock(pos(x, y, z));
        return true;
    }

    public void setEntityState(Entity entity, byte state) {
        if (entity.mcc$entity != null && entity.mcc$entity.level() instanceof net.minecraft.server.level.ServerLevel server) {
            server.broadcastEntityEvent(entity.mcc$entity, state);
        }
    }

    /** Phantom: redirected to {@link #mcc$get$weatherEffects}. Mods add lightning to it directly (Mystcraft's lightning effect). */
    @Deprecated
    public List weatherEffects;
    private List mcc$weatherEffects;

    /** A list whose additions strike: 1.7.10 ticked and sent every entity in it. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static List mcc$get$weatherEffects(World w) {
        if (w.mcc$weatherEffects == null) {
            w.mcc$weatherEffects = new java.util.ArrayList() {
                @Override
                public boolean add(Object o) {
                    if (o instanceof Entity e) w.addWeatherEffect(e);
                    return true;
                }
            };
        }
        return w.mcc$weatherEffects;
    }

    /**
     * Lightning a mod creates strikes as a modern lightning bolt (fire, damage, sound and flash included). Anything else (fireflies, a shield's glow) was
     * ticked and drawn from the weather list of the side that added it: on a client it is an entity of that client alone, without the join event.
     */
    public boolean addWeatherEffect(Entity entity) {
        if (isRemote && entity instanceof legacyconnector.v1_7_10.net.minecraft.entity.effect.EntityLightningBolt
                && org.kylebeep.legacyconnector.v1_6_4.bridge.OneWorld125.change(this, w -> w.addWeatherEffect(entity))) return true;
        Level level = mcc$liveLevel();
        if (entity == null || level == null) return false;
        if (!(entity instanceof legacyconnector.v1_7_10.net.minecraft.entity.effect.EntityLightningBolt)) {
            if (level.isClientSide()) return mcc$spawn(entity, false);
            org.kylebeep.legacyconnector.v1_7_10.bridge.WeatherEffects1710.add(level, entity);
            return true;
        }
        var bolt = net.minecraft.world.entity.EntityType.LIGHTNING_BOLT.create(level);
        if (bolt == null) return false;
        bolt.moveTo(Entity.mcc$get$posX(entity), Entity.mcc$get$posY(entity), Entity.mcc$get$posZ(entity));
        // a mod's bolt with its own update (no fire, its own damage): the game only draws it, the mod's code runs the rest
        if (((legacyconnector.v1_7_10.net.minecraft.entity.effect.EntityLightningBolt) entity).mcc$ownUpdate()) {
            bolt.setVisualOnly(true);
            org.kylebeep.legacyconnector.v1_7_10.bridge.WeatherEffects1710.add(level, entity);
        }
        return level.isClientSide() ? EntityBridge.addOnClient(level, bolt) : level.addFreshEntity(bolt); // a client's own bolt is its own
    }

    /** The legacy entity update; see {@link org.kylebeep.legacyconnector.core.EntityUpdates}. */
    public void updateEntityWithOptionalForce(Entity entity, boolean force) {
        if (entity == null) return;
        if (mcc$level == null && entity.mcc$entity == null) org.kylebeep.legacyconnector.v1_7_10.bridge.OwnWorldEntities1710.update(this, entity, force);
        else org.kylebeep.legacyconnector.core.EntityUpdates.tick(entity.mcc$entity, force);
    }

    /** The server counts its sleepers again (a mod that puts a player to bed or wakes him itself calls this for the night to pass); empty on a client. */
    public void updateAllPlayersSleepingFlag() {
        if (mcc$levelObject() instanceof net.minecraft.server.level.ServerLevel server) server.updateSleepingPlayerList();
    }

    /** An entity left the world: its listeners hear of it. */
    public void onEntityRemoved(Entity entity) {
        org.kylebeep.legacyconnector.v1_7_10.bridge.WorldLists1710.removed(this, mcc$entityView, entity);
        mcc$tell(l -> l.onEntityDestroy(entity));
    }

    /** An entity joined the world: its listeners hear of it (the modern level tracks the entity itself). */
    public void onEntityAdded(Entity entity) {
        mcc$tell(l -> l.onEntityCreate(entity));
    }

    /**
     * Block-change notifications after a block was set ({@code setBlock} called this in Forge): clients with flag 2 (unless
     * flag 4 on a client world), neighbours with flag 1, and comparators reading the new block.
     */
    public void markAndNotifyBlock(int x, int y, int z, legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk chunk, Block oldBlock, Block newBlock,
            int flags) {
        if ((flags & 2) != 0 && (mcc$level != null || chunk == null || chunk.func_150802_k()) && (!isRemote || (flags & 4) == 0)) markBlockForUpdate(x, y, z);
        if (!isRemote && (flags & 1) != 0) {
            notifyBlockChange(x, y, z, oldBlock);
            if (newBlock != null && newBlock.hasComparatorInputOverride()) func_147453_f(x, y, z, newBlock);
        }
    }

    /**
     * A path for the entity to the block, at most {@code distance} blocks long, found by a ground navigator with the given door
     * and swimming abilities (water avoidance is the entity's own). Null for entities that cannot path (not mobs) or on clients.
     */
    public legacyconnector.v1_7_10.net.minecraft.pathfinding.PathEntity getEntityPathToXYZ(Entity entity, int x, int y, int z, float distance,
            boolean passOpenDoors, boolean openDoors, boolean avoidWater, boolean swim) {
        // a coremod that took this method over answers first
        Object[] hooked = org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesMobs.pathToXYZ(this, entity, x, y, z, distance, passOpenDoors, openDoors,
                avoidWater, swim);
        if (hooked != null) return (legacyconnector.v1_7_10.net.minecraft.pathfinding.PathEntity) hooked[0];
        return mcc$pathToXYZ(entity, x, y, z, distance, passOpenDoors, openDoors, avoidWater, swim);
    }

    /** The path search itself, without the coremod place (the shim's PathFinder calls this: a hook that took the world's method over builds one). */
    public legacyconnector.v1_7_10.net.minecraft.pathfinding.PathEntity mcc$pathToXYZ(Entity entity, int x, int y, int z, float distance,
            boolean passOpenDoors, boolean openDoors, boolean avoidWater, boolean swim) {
        return mcc$pathTo(entity, x + 0.5F, y + 0.5F, z + 0.5F, distance, passOpenDoors, openDoors, avoidWater, swim);
    }

    /** {@link #mcc$pathToXYZ} to a place in a block, which counts for where the path of a wide mob ends. */
    public legacyconnector.v1_7_10.net.minecraft.pathfinding.PathEntity mcc$pathTo(Entity entity, double x, double y, double z, float distance,
            boolean passOpenDoors, boolean openDoors, boolean avoidWater, boolean swim) {
        if (entity == null || !(entity.mcc$entity instanceof net.minecraft.world.entity.Mob mob) || !(mob.level() instanceof ServerLevel level)) return null;
        var navigation = new org.kylebeep.legacyconnector.v1_7_10.entity.Navigation1710(mob, level) {
            net.minecraft.world.level.pathfinder.Path mcc$find(BlockPos target, float range) {
                return createPath(java.util.Set.of(target), 8, false, 0, range);
            }
        };
        navigation.setCanPassDoors(passOpenDoors);
        navigation.setCanOpenDoors(openDoors);
        navigation.setCanFloat(swim);
        var host = mob instanceof org.kylebeep.legacyconnector.v1_7_10.entity.LegacyMobHost h ? h : null;
        if (host != null) host.mcc$searchWater(org.kylebeep.legacyconnector.core.LegacyMobRules.searchWaterCost(avoidWater, swim, host.isInWater()));
        net.minecraft.world.level.pathfinder.Path path;
        try {
            path = org.kylebeep.legacyconnector.core.entity.OldPaths.orNone(
                    navigation.mcc$find(legacyconnector.v1_7_10.net.minecraft.pathfinding.PathFinder.mcc$target(entity, x, y, z), distance));
        } finally {
            if (host != null) host.mcc$searchWater(null);
        }
        return path == null ? null : new legacyconnector.v1_7_10.net.minecraft.pathfinding.PathEntity(path);
    }

    /**
     * Pushes the entity along the flow of the liquid of {@code material} it overlaps (vanilla: water currents); true if it
     * touches any. Vanilla liquids flow as the modern fluid does, mod liquids by their {@code velocityToAddToEntity}.
     */
    public boolean handleMaterialAcceleration(AxisAlignedBB box, legacyconnector.v1_7_10.net.minecraft.block.material.Material material, Entity entity) {
        int x1 = (int) Math.floor(box.minX), x2 = (int) Math.floor(box.maxX + 1.0D);
        int y1 = (int) Math.floor(box.minY), y2 = (int) Math.floor(box.maxY + 1.0D);
        int z1 = (int) Math.floor(box.minZ), z2 = (int) Math.floor(box.maxZ + 1.0D);
        if (!checkChunksExist(x1, y1, z1, x2, y2, z2)) return false;
        boolean inside = false;
        legacyconnector.v1_7_10.net.minecraft.util.Vec3 flow = legacyconnector.v1_7_10.net.minecraft.util.Vec3.createVectorHelper(0.0D, 0.0D, 0.0D);
        for (int x = x1; x < x2; x++) {
            for (int y = y1; y < y2; y++) {
                for (int z = z1; z < z2; z++) {
                    Block block = getBlock(x, y, z);
                    if (block == null || block.getMaterial() != material) continue;
                    double surface = y + 1 - legacyconnector.v1_7_10.net.minecraft.block.BlockLiquid.getLiquidHeightPercent(getBlockMetadata(x, y, z));
                    if (y2 < surface) continue;
                    inside = true;
                    if (block.mcc$vanilla != null) {
                        BlockPos p = pos(x, y, z);
                        var fluid = lvl().getFluidState(p);
                        if (!fluid.isEmpty()) {
                            var v = fluid.getFlow(lvl(), p);
                            flow.xCoord += v.x;
                            flow.yCoord += v.y;
                            flow.zCoord += v.z;
                        }
                    } else {
                        block.velocityToAddToEntity(this, x, y, z, entity, flow);
                    }
                }
            }
        }
        boolean pushed = entity == null || entity.mcc$entity == null || entity.mcc$entity.isPushedByFluid();
        if (flow.lengthVector() > 0.0D && pushed && entity != null) {
            flow = flow.normalize();
            Entity.mcc$set$motionX(entity, Entity.mcc$get$motionX(entity) + flow.xCoord * 0.014D);
            Entity.mcc$set$motionY(entity, Entity.mcc$get$motionY(entity) + flow.yCoord * 0.014D);
            Entity.mcc$set$motionZ(entity, Entity.mcc$get$motionZ(entity) + flow.zCoord * 0.014D);
        }
        return inside;
    }

    /**
     * The view distance in chunks (1.7.10's func_152379_p, abstract there): the server's view distance on a server world, the client's
     * render distance on a client world. Mods call it by reflection to size work done around players.
     */
    protected int getRenderDistanceChunks() {
        if (mcc$liveLevel() instanceof ServerLevel s) return s.getServer().getPlayerList().getViewDistance();
        if (isRemote) return legacyconnector.v1_7_10.net.minecraft.client.settings.GameSettings.mcc$get$renderDistanceChunks(null);
        return 8;
    }

    /**
     * 1.7.10 put the tile entity on the world's ticking list. A mod that moves a block with its tile entity sets the block at the new place
     * (which makes a fresh tile entity there), gives its own tile entity the new coordinates and adds it here, so the moved one, with its
     * state, kept ticking. The layer ticks a tile entity through the block entity at its position: the moved one replaces an empty slot or
     * a tile entity of its own class there (a fresh copy), and so is also the one saved. A tile entity of another class there is kept.
     */
    public void addTileEntity(legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity tile) {
        if (tile != null && mcc$level == null) { // a world of a mod's own: into the ticking list, its chunk is not asked, as in 1.7.10
            if (tile.canUpdate()) mcc$get$loadedTileEntityList(this).add(tile);
            return;
        }
        if (tile == null || tile.isInvalid()) return;
        BlockPos p = pos(tile.xCoord, tile.yCoord, tile.zCoord);
        if (outsideRegion(p) || lvl().isOutsideBuildHeight(p)) return;
        if (tile.worldObj == null) tile.worldObj = this;
        legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity there = TileEntityBridge.legacyAt(this, p);
        if (there == tile) {
            // in the world already: 1.7.10 only put it (back) into the ticking list
            if (tile.mcc$unlisted) mcc$get$loadedTileEntityList(this).add(tile);
            return;
        }
        if (there == null || there.getClass() == tile.getClass()) TileEntityBridge.setAt(this, p, tile);
    }

    public int getBlockLightOpacity(int x, int y, int z) {
        return getBlock(x, y, z).getLightOpacity(this, x, y, z);
    }

    public float getCelestialAngleRadians(float partial) {
        return getCelestialAngle(partial) * (float) Math.PI * 2.0F;
    }

    public boolean isAABBInMaterial(AxisAlignedBB box, legacyconnector.v1_7_10.net.minecraft.block.material.Material material) {
        int x0 = (int) Math.floor(box.minX);
        int x1 = (int) Math.floor(box.maxX + 1.0D);
        int y0 = (int) Math.floor(box.minY);
        int y1 = (int) Math.floor(box.maxY + 1.0D);
        int z0 = (int) Math.floor(box.minZ);
        int z1 = (int) Math.floor(box.maxZ + 1.0D);
        for (int x = x0; x < x1; x++) {
            for (int y = y0; y < y1; y++) {
                for (int z = z0; z < z1; z++) {
                    if (getBlock(x, y, z).getMaterial() != material) continue;
                    int meta = getBlockMetadata(x, y, z); // a flowing liquid does not fill its block
                    if (y + 1 - (meta < 8 ? meta / 8.0D : 0.0D) >= box.minY) return true;
                }
            }
        }
        return false;
    }

    /**
     * The block boxes colliding with {@code box}, for no entity. As in 1.7.10 this is a query of its own and never goes through
     * {@link #getCollidingBoundingBoxes}: a coremod that replaces that method always got an entity there and reads it without a check.
     */
    public java.util.List func_147461_a(AxisAlignedBB box) {
        return mcc$blockCollisions(null, box);
    }

    /** The scheduled block updates of the chunk (and two blocks around it), optionally removing them; null when there are none. */
    public java.util.List getPendingBlockUpdates(legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk chunk, boolean remove) {
        if (chunk == null) return null;
        int x1 = (chunk.xPosition << 4) - 2, z1 = (chunk.zPosition << 4) - 2;
        // the whole height of the column: modern worlds reach below 0 and above 255
        return func_147491_a(new legacyconnector.v1_7_10.net.minecraft.world.gen.structure.StructureBoundingBox(x1, -4096, z1, x1 + 18, 4096, z1 + 18), remove);
    }

    /**
     * The scheduled block updates inside the box (x and z exclusive of the maximum), as {@link NextTickListEntry}s with their due time and
     * priority; with {@code remove} they are taken off the schedule (a mod moving the blocks schedules them again). Null when there are none.
     */
    public java.util.List func_147491_a(legacyconnector.v1_7_10.net.minecraft.world.gen.structure.StructureBoundingBox box, boolean remove) {
        if (box == null || !(mcc$liveLevel() instanceof ServerLevel level) || !level.getServer().isSameThread()) return null;
        java.util.List<NextTickListEntry> out = new ArrayList<>();
        for (int cx = box.minX >> 4; cx <= (box.maxX - 1) >> 4; cx++) {
            for (int cz = box.minZ >> 4; cz <= (box.maxZ - 1) >> 4; cz++) {
                var chunk = level.getChunkSource().getChunkNow(cx, cz);
                if (chunk == null || !(chunk.getBlockTicks() instanceof net.minecraft.world.ticks.LevelChunkTicks<net.minecraft.world.level.block.Block> ticks)) continue;
                ticks.getAll().forEach(t -> {
                    BlockPos p = t.pos();
                    if (p.getX() < box.minX || p.getX() >= box.maxX || p.getZ() < box.minZ || p.getZ() >= box.maxZ) return;
                    if (p.getY() < box.minY || p.getY() > box.maxY) return;
                    var entry = new NextTickListEntry(p.getX(), p.getY(), p.getZ(), BlockBridge.legacyBlock(t.type().defaultBlockState()));
                    entry.setScheduledTime(t.triggerTick());
                    entry.setPriority(t.priority().getValue());
                    out.add(entry);
                });
            }
        }
        if (out.isEmpty()) return null;
        if (remove) {
            level.getBlockTicks().clearArea(new net.minecraft.world.level.levelgen.structure.BoundingBox(box.minX, Math.max(level.getMinBuildHeight(), box.minY),
                    box.minZ, box.maxX - 1, Math.min(level.getMaxBuildHeight(), box.maxY), box.maxZ - 1));
        }
        return out;
    }

    /** Whether snow may settle here; the dimension's provider decides (by default {@link #canSnowAtBody}). */
    public boolean canSnowAt(int x, int y, int z, boolean checkLight) {
        return mcc$get$provider(this).canSnowAt(x, y, z, checkLight);
    }

    /** Whether still water here freezes (any water, not only at a shore). */
    public boolean isBlockFreezable(int x, int y, int z) {
        return canBlockFreeze(x, y, z, false);
    }

    public int getSkyBlockTypeBrightness(EnumSkyBlock type, int x, int y, int z) {
        if (mcc$level == null) return org.kylebeep.legacyconnector.v1_7_10.bridge.OwnWorldReads1710.brightness(this, type, x, y, z);
        if (type == EnumSkyBlock.Sky && lvl() instanceof net.minecraft.server.level.WorldGenRegion) {
            if (y < 0 || y >= 256 || !getBlock(x, y, z).getUseNeighborBrightness()) return mcc$unlitSky(x, y, z);
            // a slab, stairs or farmland: the brightest of the places above and beside it, not its own
            int beside = Math.max(Math.max(mcc$unlitSky(x + 1, y, z), mcc$unlitSky(x - 1, y, z)), Math.max(mcc$unlitSky(x, y, z + 1), mcc$unlitSky(x, y, z - 1)));
            return Math.max(mcc$unlitSky(x, y + 1, z), beside);
        }
        return lvl().getBrightness(type == EnumSkyBlock.Sky ? net.minecraft.world.level.LightLayer.SKY : net.minecraft.world.level.LightLayer.BLOCK, pos(x, y, z));
    }

    /** Shows the cracks of a block being broken (progress 0-9, anything else takes them away) to everyone near but the breaker with that entity id. */
    public void destroyBlockInWorldPartially(int breakerId, int x, int y, int z, int progress) {
        Level level = mcc$liveLevel();
        if (level != null) org.kylebeep.legacyconnector.core.LevelTells.told(org.kylebeep.legacyconnector.v1_7_10.bridge.LevelTells1710.LISTENERS,
                () -> level.destroyBlockProgress(breakerId, pos(x, y, z), progress));
        mcc$tell(l -> l.destroyBlockPartially(breakerId, x, y, z, progress));
    }

    /** Plays the record of that song name at the position (null or empty stops it), as the client's RenderGlobal did. */
    public void playRecord(String name, int x, int y, int z) {
        mcc$tell(l -> l.playRecord(name, x, y, z));
        if (name == null || name.isEmpty()) {
            if (isRemote) org.kylebeep.legacyconnector.v1_7_10.client.NamedRecords.play(null, x, y, z);
            playAuxSFX(1005, x, y, z, 0);
            return;
        }
        var disc = legacyconnector.v1_7_10.net.minecraft.item.ItemRecord.getRecord(name.startsWith("records.") ? name.substring(8) : name);
        if (disc != null) {
            if (isRemote) org.kylebeep.legacyconnector.v1_7_10.client.NamedRecords.play(null, x, y, z);
            playAuxSFX(1005, x, y, z, legacyconnector.v1_7_10.net.minecraft.item.Item.getIdFromItem(disc));
        } else if (isRemote) {
            // no disc of that name: 1.7.10's client renderer played the name itself as a sound event
            org.kylebeep.legacyconnector.v1_7_10.client.NamedRecords.play(name, x, y, z);
        }
    }

    /** How full the moon is (1 full .. 0 new), as the dimension's provider says (Forge). */
    public float getCurrentMoonPhaseFactor() {
        return mcc$get$provider(this).getCurrentMoonPhaseFactor();
    }

    /** Forge: what the provider answers unless it has its own, vanilla's per-phase table. */
    public float getCurrentMoonPhaseFactorBody() {
        return net.minecraft.world.level.dimension.DimensionType.MOON_BRIGHTNESS_PER_PHASE[Math.floorMod(getMoonPhase(), 8)];
    }

    /**
     * The share of sample points of the box that see {@code origin} without a block in between, as 1.7.10 counted the exposure of an
     * entity to an explosion (mods' own explosions, grenades and blasts scale their damage and push by it: through a wall the
     * answer is 0, behind cover it is partial).
     */
    public float getBlockDensity(legacyconnector.v1_7_10.net.minecraft.util.Vec3 origin, AxisAlignedBB box) {
        if (origin == null || box == null) return 1.0F;
        double stepX = 1.0D / ((box.maxX - box.minX) * 2.0D + 1.0D);
        double stepY = 1.0D / ((box.maxY - box.minY) * 2.0D + 1.0D);
        double stepZ = 1.0D / ((box.maxZ - box.minZ) * 2.0D + 1.0D);
        int seen = 0;
        int total = 0;
        for (float fx = 0.0F; fx <= 1.0F; fx = (float) (fx + stepX)) {
            for (float fy = 0.0F; fy <= 1.0F; fy = (float) (fy + stepY)) {
                for (float fz = 0.0F; fz <= 1.0F; fz = (float) (fz + stepZ)) {
                    double x = box.minX + (box.maxX - box.minX) * fx;
                    double y = box.minY + (box.maxY - box.minY) * fy;
                    double z = box.minZ + (box.maxZ - box.minZ) * fz;
                    if (rayTraceBlocks(legacyconnector.v1_7_10.net.minecraft.util.Vec3.createVectorHelper(x, y, z), origin) == null) seen++;
                    total++;
                }
            }
        }
        return total == 0 ? 1.0F : (float) seen / (float) total;
    }

    public void makeFireworks(double x, double y, double z, double motionX, double motionY, double motionZ, legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) {
        if (!isRemote) return;
        var root = new net.minecraft.nbt.CompoundTag();
        if (tag != null) root.put("Fireworks", tag.mcc$modern());
        var explosions = org.kylebeep.legacyconnector.core.itemdata.PlainItemData.rocketOf(root).get(net.minecraft.core.component.DataComponents.FIREWORKS).explosions();
        if (lvl() instanceof net.minecraft.world.level.Level level) level.createFireworks(x, y, z, motionX, motionY, motionZ, explosions);
    }

    /** Whether something in the box sets on fire ({@code func_147470_e}): fire, lava or a block that says it burns; water does not. */
    public boolean func_147470_e(legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB box) {
        int x1 = (int) Math.floor(box.minX), x2 = (int) Math.floor(box.maxX + 1.0);
        int y1 = (int) Math.floor(box.minY), y2 = (int) Math.floor(box.maxY + 1.0);
        int z1 = (int) Math.floor(box.minZ), z2 = (int) Math.floor(box.maxZ + 1.0);
        for (int x = x1; x < x2; x++) {
            for (int y = Math.max(mcc$buildBottom(), y1); y < y2; y++) {
                for (int z = z1; z < z2; z++) {
                    var block = getBlock(x, y, z);
                    if (block == null) continue;
                    if (block == legacyconnector.v1_7_10.net.minecraft.init.Blocks.fire || block == legacyconnector.v1_7_10.net.minecraft.init.Blocks.lava
                            || block == legacyconnector.v1_7_10.net.minecraft.init.Blocks.flowing_lava || block.isBurning(this, x, y, z)) return true;
                }
            }
        }
        return false;
    }

    /** The modern light engine computes light itself; a written block light has it look at the block again ({@code LightRecheck.written}). */
    public void setLightValue(EnumSkyBlock type, int x, int y, int z, int value) {
        if (mcc$level == null) {
            org.kylebeep.legacyconnector.v1_7_10.bridge.OwnWorldReads1710.setLight(this, type, x, y, z, value);
            return;
        }
        if (type == EnumSkyBlock.Block && lvl() instanceof Level live) org.kylebeep.legacyconnector.core.network.LightRecheck.written(live, pos(x, y, z), value);
    }

    /** The local difficulty at the point ({@link #func_147473_B} of its block). */
    public float getTensionFactorForBlock(double x, double y, double z) {
        return func_147473_B((int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z));
    }

    // Members125 batch 1: members of Minecraft 1.2.5's World that 1.3 renamed or moved (the loader names them mcc125$<Feather name>)

    /** 1.2.5 {@code World.getEntity(id)} (1.3: {@code getEntityByID}). */
    public Entity mcc125$getEntity(int id) {
        return getEntityByID(id);
    }

    /** 1.2.5 {@code World.getMoonPhase(partialTicks)}: the phase 0 to 7 (the modern level answers the phase of the current day). */
    public int getMoonPhase(float partialTicks) {
        return getMoonPhase();
    }

    /** Phantom field {@code World.isNew} (1.2.5 {@code isNewWorld}): true while the world was created in this session (its first minute). */
    public static boolean mcc$get$mcc125$isNew(World w) {
        return w.getTotalWorldTime() < 1200L;
    }

    public static void mcc$set$mcc125$isNew(World w, boolean v) {
    }

    /** 1.2.5 {@code World.isSolidRender(x, y, z)} (Feather name; {@code isBlockOpaqueCube}): the block there is a full opaque cube. */
    public boolean mcc125$isSolidRender(int x, int y, int z) {
        Block block = getBlock(x, y, z);
        return block != null && block.isOpaqueCube();
    }

    private int mcc$lastSaveTime;

    /**
     * Phantom field {@code lastSaveTime} (1.2.5's autosave countdown of a world: mods push it forward so the world does not save while a sleep fast-forwards the clock). The modern server
     * autosaves on its own schedule that a mod cannot move, so the value is kept per world and has no other effect.
     */
    public static int mcc$get$mcc125$lastSaveTime(World w) {
        return w.mcc$lastSaveTime;
    }

    public static void mcc$set$mcc125$lastSaveTime(World w, int v) {
        w.mcc$lastSaveTime = v;
    }

    /** 1.2.5 {@code World.save(flush, progress)}: saves the world's chunks and level data of a server world; a client world has nothing to save. */
    public void mcc125$save(boolean flush, legacyconnector.v1_7_10.net.minecraft.util.IProgressUpdate progress) {
        if (this instanceof WorldServer server) server.saveAllChunks(flush, progress);
    }

    /** 1.2.5 {@code World.forceSave(progress)}: a full save (the 1.2.5 {@code save(true, progress)}). */
    public void mcc125$forceSave(legacyconnector.v1_7_10.net.minecraft.util.IProgressUpdate progress) {
        mcc125$save(true, progress);
    }

    // members of Minecraft 1.0's and 1.1's World (named mcc125$<Feather name> like 1.2.5's)

    /** 1.0 to 1.2.5 {@code isBlockProvidingPowerTo} as a boolean (1.3 made it a strength). */
    public boolean mcc125$hasDirectSignal(int x, int y, int z, int side) {
        return isBlockProvidingPowerTo(x, y, z, side) > 0;
    }

    /** 1.0 and 1.1 {@code getWorldChunkManager}. */
    public legacyconnector.v1_7_10.net.minecraft.world.biome.WorldChunkManager mcc125$getBiomeSource() {
        return getWorldChunkManager();
    }

    /** 1.0 and 1.1 {@code isAirBlock}. */
    public boolean mcc125$isAir(int x, int y, int z) {
        return isAirBlock(x, y, z);
    }

    /** Phantom field {@code height} (1.0 and 1.1 {@code worldHeight}): the build height; those releases kept it per world, a mod cannot change it here. */
    public static int mcc$get$mcc125$height(World w) {
        return w.getHeight();
    }

    public static void mcc$set$mcc125$height(World w, int v) {
    }

    /** Phantom field {@code maxY} (1.0 and 1.1 {@code worldMaxY}): the highest block position. */
    public static int mcc$get$mcc125$maxY(World w) {
        return w.getHeight() - 1;
    }

    public static void mcc$set$mcc125$maxY(World w, int v) {
    }

    /** 1.0 and 1.1 {@code getPathToEntity}: without the door and water options 1.2 added. */
    public legacyconnector.v1_7_10.net.minecraft.pathfinding.PathEntity mcc125$findPath(Entity entity, Entity target, float distance) {
        return getPathEntityToEntity(entity, target, distance, true, false, false, true);
    }

    /** 1.0 and 1.1 {@code getEntityPathToXYZ}: without the door and water options 1.2 added. */
    public legacyconnector.v1_7_10.net.minecraft.pathfinding.PathEntity mcc125$findPath(Entity entity, int x, int y, int z, float distance) {
        return getEntityPathToXYZ(entity, x, y, z, distance, true, false, false, true);
    }

    /** 1.0 to 1.2.5 {@code scheduleLightingUpdate(type, x1, y1, z1, x2, y2, z2)}: recomputes the light of a box (an area over 32768 blocks is left to the light engine). */
    public void mcc125$updateLight(EnumSkyBlock type, int x1, int y1, int z1, int x2, int y2, int z2) {
        long volume = Math.max(0L, (long) x2 - x1 + 1) * Math.max(0L, (long) y2 - y1 + 1) * Math.max(0L, (long) z2 - z1 + 1);
        if (volume == 0 || volume > 32768) return;
        for (int x = x1; x <= x2; x++) for (int z = z1; z <= z2; z++) for (int y = y1; y <= y2; y++) updateLightByType(type, x, y, z);
    }

    /** 1.0 and 1.1 {@code setSpawnPoint(coordinates)}. */
    public void mcc125$setSpawnPoint(ChunkCoordinates spawn) {
        if (spawn != null) setSpawnLocation(spawn.posX, spawn.posY, spawn.posZ);
    }

    /**
     * 1.7.10 worked out the chunks around the players here every tick, before it ticked them. {@link #activeChunkSet} is worked out whenever it is read and
     * the modern light engine finds unlit places itself, so nothing is left to do; a world of a mod's own may override it.
     */
    protected void func_147456_g() {
    }

    /**
     * A chunk's turn in {@link #func_147456_g}: 1.7.10 played a cave sound at a dark spot (on a server) and lit columns waiting for light. The modern game plays
     * its cave sounds by biome and lights by itself, so a call adds none of its own; a mod's world may override it.
     */
    protected void func_147467_a(int x, int z, legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk chunk) {
    }

    /** A new world's first step: its info is marked as set up (the overworld's spawn is the game's to pick). */
    protected void initialize(legacyconnector.v1_7_10.net.minecraft.world.WorldSettings settings) {
        getWorldInfo().setServerInitialized(true);
    }
}
