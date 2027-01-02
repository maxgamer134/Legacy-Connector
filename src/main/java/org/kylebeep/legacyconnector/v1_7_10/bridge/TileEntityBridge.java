package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BlockEntityType;
import org.kylebeep.legacyconnector.core.registry.LegacyRegistrar;
import org.kylebeep.legacyconnector.util.Declared;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockEntity;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyEntityHost;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Legacy tile entity id mappings and the single modern block entity type ({@code legacyconnector:legacy_tile_1_7_10}) that
 * hosts every legacy tile entity. One type suffices because the legacy class is recorded in the saved NBT.
 */
public final class TileEntityBridge {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/TileEntities");
    /** The game's own two tables ({@code TileEntity.nameToClassMap}, {@code classToNameMap}): which class an id is read as, and the id a class is saved under. */
    private static final Map<String, Class<? extends TileEntity>> BY_ID = new java.util.concurrent.ConcurrentHashMap<>();
    private static final Map<Class<?>, String> IDS = new java.util.concurrent.ConcurrentHashMap<>();
    /** The classes that are in neither ({@link #idOrFallback}). */
    private static final Map<String, Class<? extends TileEntity>> UNNAMED = new HashMap<>();
    private static BlockEntityType<LegacyBlockEntity> type;

    private TileEntityBridge() {}

    /** Prefix of the id a tile entity class gets when nothing registered it (see {@link #idOrFallback}). */
    private static final String FALLBACK = "mcc:";
    /** Class loaders of the registered tile entity classes: where a fallback id finds its class again after a restart. */
    private static final java.util.Set<ClassLoader> LOADERS = new java.util.LinkedHashSet<>();

    /**
     * Registers a tile entity class under {@code id} and answers the id it is saved under. 1.4.7 to 1.7.10 had one tile entity table, where a
     * second class for an id was a mod bug; a pack that holds two versions of a mod (both register the same name for different classes) or two mods
     * that picked the same name must still save both, so the later class gets {@code id@className}: the first keeps the plain id, as before.
     */
    public static synchronized String addMapping(Class<?> cls, String id) {
        // 1.7.10 kept the mapping in plain maps, which took a null class without complaint: Iron Chests registers every chest type in a
        // loop, and its wood type has no tile entity class. Nothing to map, and it must not fail the mod's init.
        if (cls == null || id == null) return id;
        String written = asWritten(id);
        if (!written.equals(id)) {
            String saved = addMapping(cls, written);
            addAlias(id, saved); // worlds saved by a build that did not know better
            return saved;
        }
        String known = IDS.get(cls);
        if (id.equals(known)) return known;
        String use = id;
        if (BY_ID.containsKey(id) && BY_ID.get(id) != cls) {
            use = id + "@" + cls.getName();
            LOG.warn("Legacy tile entity id {} is taken by {}: {} saves as {}", id, BY_ID.get(id).getName(), cls.getName(), use);
            if (BY_ID.containsKey(use)) return use;
        }
        @SuppressWarnings("unchecked")
        Class<? extends TileEntity> te = (Class<? extends TileEntity>) cls;
        BY_ID.put(use, te);
        IDS.put(cls, use);
        remember(cls);
        return use;
    }

    private static void remember(Class<?> cls) {
        if (cls.getClassLoader() != null) LOADERS.add(cls.getClassLoader());
    }

    /**
     * {@code TileEntity.nameToClassMap}, for the mods that write into it: an older name of a tile, or a class of their own that reads the data of a tile whose
     * class they only make while the game runs. The game read its saves through this map, so what they put there counts.
     */
    public static Map<String, Class<?>> nameToClassMap() {
        return org.kylebeep.legacyconnector.core.LiveMaps.map(() -> java.util.Collections.unmodifiableMap(BY_ID), TileEntityBridge::reads, BY_ID::remove);
    }

    /** {@code TileEntity.classToNameMap}: the game wrote its saves through this one. Several classes may have one id. */
    public static Map<Class<?>, String> classToNameMap() {
        return org.kylebeep.legacyconnector.core.LiveMaps.map(() -> IDS, TileEntityBridge::saves, IDS::remove);
    }

    @SuppressWarnings("unchecked")
    private static synchronized void reads(String id, Class<?> cls) {
        if (id == null || cls == null) return;
        BY_ID.put(id, (Class<? extends TileEntity>) cls);
        BY_ID.putIfAbsent(asWritten(id), (Class<? extends TileEntity>) cls);
        remember(cls);
    }

    private static synchronized void saves(Class<?> cls, String id) {
        if (id == null || cls == null) return;
        IDS.put(cls, asWritten(id));
        remember(cls);
    }

    private static synchronized Class<? extends TileEntity> classOf(String id) {
        Class<? extends TileEntity> cls = BY_ID.get(id);
        if (cls == null) cls = BY_ID.get(asWritten(id)); // named after a class of the game, and saved before mods were told its original name
        return cls != null ? cls : UNNAMED.get(id);
    }

    /**
     * The id the data would have today. Data saved under the name of a class ({@link #idOrFallback}) belongs to the id that class has by now, and so does that
     * of a class a mod had made for that one run of the game.
     */
    static String current(String id) {
        if (!id.startsWith(FALLBACK)) return id;
        Class<?> cls = classOf(id);
        if (cls == null) cls = resolveFallback(id);
        String now = cls != null ? IDS.get(cls) : org.kylebeep.legacyconnector.compat.saves.MadeTileClasses.idOf(id.substring(FALLBACK.length()));
        return now != null && classOf(now) != null ? now : id;
    }

    /**
     * Whether this tile entity only holds the data it was made from until its mod puts the real one in its place: a mod's class that reads an id and is saved
     * under none. The game could not save one ("is missing a mapping"); its data are to stay as they are.
     */
    public static boolean holdsDataOnly(TileEntity tile, String readAs) {
        if (IDS.containsKey(tile.getClass())) return false;
        readAs = current(readAs);
        return !readAs.startsWith(FALLBACK) && classOf(readAs) == tile.getClass();
    }

    /**
     * The id a tile entity class is saved under: its registered one, else (a class nothing registered: a subclass a mod's block creates, a
     * registration that failed) {@code mcc:className}, which {@link #createAndLoad} resolves through the class loaders of the registered tiles. The game
     * threw here ("is missing a mapping"), which dropped the tile's data; this keeps it, and the id is a function of the class, so it survives a restart.
     */
    public static synchronized String idOrFallback(Class<?> cls) {
        String id = IDS.get(cls);
        if (id != null) return id;
        id = FALLBACK + cls.getName();
        if (UNNAMED.containsKey(id)) return id;
        LOG.warn("Legacy tile entity class {} has no registered id: it saves as {}", cls.getName(), id);
        @SuppressWarnings("unchecked")
        Class<? extends TileEntity> te = (Class<? extends TileEntity>) cls;
        UNNAMED.put(id, te);
        return id;
    }

    /** The id a tile entity is saved under; a view of a block entity 1.7.10 had no class for (a barrel, a modern mod's machine) has that one's own id. */
    public static String idOf(TileEntity tile, net.minecraft.world.level.block.entity.BlockEntity host) {
        if (host != null && !(host instanceof LegacyBlockEntity) && tile.getClass().getName().startsWith("org.kylebeep.legacyconnector.")) {
            var id = net.minecraft.core.registries.BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(host.getType());
            if (id != null) return id.toString();
        }
        return idOrFallback(tile.getClass());
    }

    private static synchronized Class<? extends TileEntity> resolveFallback(String id) {
        if (!id.startsWith(FALLBACK)) return null;
        String name = id.substring(FALLBACK.length());
        java.util.List<ClassLoader> loaders = new java.util.ArrayList<>(LOADERS);
        loaders.add(Thread.currentThread().getContextClassLoader());
        for (ClassLoader l : loaders) {
            if (l == null) continue;
            try {
                Class<?> c = Class.forName(name, false, l);
                if (TileEntity.class.isAssignableFrom(c)) {
                    @SuppressWarnings("unchecked")
                    Class<? extends TileEntity> te = (Class<? extends TileEntity>) c;
                    UNNAMED.put(id, te);
                    return te;
                }
            } catch (ClassNotFoundException | LinkageError ignored) {
                // the next loader
            }
        }
        return null;
    }

    public static synchronized void addAlias(String alias, String id) {
        Class<? extends TileEntity> cls = BY_ID.get(id);
        if (cls == null || alias == null) return; // 1.7.10's map took a null name, which no saved tile ever has
        BY_ID.putIfAbsent(alias, cls);
        BY_ID.putIfAbsent(asWritten(alias), cls);
    }

    private static final java.util.regex.Pattern RELOCATED = java.util.regex.Pattern.compile("legacyconnector(?:_synth)?[./]v\\w+[./]((?:net[./]minecraft|net[./]minecraftforge|cpw[./]mods)[./].+)");

    /**
     * The id as the mod wrote it. Mods from before 1.6 named their tiles like a class in the game's package ({@code net.minecraft.src.buildcraft.factory
     * .TilePump}), and the translation takes such a text for the name of a class and moves it with the others. Worlds have the mod's own.
     */
    static String asWritten(String id) {
        var m = RELOCATED.matcher(id);
        return m.matches() ? m.group(1) : id;
    }

    /** Whether two saved ids mean the same tile entity class. */
    public static synchronized boolean same(String id, String other) {
        Class<?> cls = classOf(id);
        return id.equals(other) || cls != null && cls == classOf(other);
    }

    public static synchronized String idOf(Class<?> cls) {
        return cls == null ? null : IDS.get(cls);
    }

    /** Creates a registered tile with its constructor defaults, before the mod's description packet supplies its client state. */
    public static TileEntity create(String id) {
        id = current(id);
        Class<? extends TileEntity> cls = classOf(id);
        if (cls == null) {
            LOG.warn("Skipping legacy tile entity with unknown id {}", id);
            return null;
        }
        try {
            var ctor = Declared.constructor(cls);
            ctor.setAccessible(true);
            return ctor.newInstance();
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            LOG.error("Failed to create legacy tile entity {}", cls.getName(), e);
            return null;
        }
    }

    /** Whether a registered (or findable) tile entity class goes by this saved id. */
    public static boolean knows(String id) {
        return classOf(current(id)) != null;
    }

    /** What a newly made tile entity of this id saves; null when it cannot say so without a world. */
    static net.minecraft.nbt.CompoundTag savedNew(String id) {
        TileEntity te = create(id);
        if (te == null) return null;
        try {
            NBTTagCompound out = new NBTTagCompound();
            te.writeToNBT(out);
            return out.mcc$modern().copy();
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    /** Whether these are the data of a tile entity as it was made: nobody has put anything into it. */
    public static boolean untouched(net.minecraft.nbt.CompoundTag saved) {
        net.minecraft.nbt.CompoundTag made = savedNew(saved.getString("id"));
        if (made == null) return false;
        for (String at : new String[] {"x", "y", "z"}) if (saved.contains(at)) made.put(at, saved.get(at));
        return made.equals(saved);
    }

    /** {@code TileEntity.createAndLoadEntity}. */
    public static TileEntity createAndLoad(NBTTagCompound tag) {
        // coremod place at its head
        return createFrom(CoremodSitesEdits.TILE_LOADING.listed() || CoremodSitesEdits.TILE_LOADING_TAG.listed() ? CoremodSitesEdits.tileLoading(tag) : tag);
    }

    /** Whether a mod took these data of a block entity 1.7.10 had no class for: {@code createAndLoadEntity} answers with the tile entity its block answers. */
    public static boolean carried(NBTTagCompound tag) {
        return org.kylebeep.legacyconnector.core.MovedBlockEntities.in(tag.mcc$modern()) && !knows(tag.getString("id"));
    }

    public static TileEntity carriedTile(NBTTagCompound tag) {
        TileEntity te = new AnsweredTile1710();
        te.mcc$answer = true;
        te.readFromNBT(tag);
        return te;
    }

    /** The same where 1.7.10 did not go through that method. */
    public static TileEntity createFrom(NBTTagCompound tag) {
        String id = tag.getString("id"), now = current(id);
        if (!now.equals(id)) { // the mod may look at the id too
            tag = (NBTTagCompound) tag.copy();
            tag.setString("id", now);
        }
        TileEntity te = create(now);
        if (te == null) return null;
        try {
            te.readFromNBT(tag);
            return te;
        } catch (RuntimeException | LinkageError e) {
            LOG.error("Failed to load legacy tile entity {}", te.getClass().getName(), e);
            return null;
        }
    }

    public static BlockEntityType<LegacyBlockEntity> type() {
        return type;
    }

    /** Registers the host block entity type once all legacy blocks exist (end of legacy loading). */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void registerType(List<LegacyBlockAdapter> adapters) {
        if (type != null) return;
        // and the vanilla blocks that run a mod's block with its own tile entity
        var blocks = java.util.stream.Stream.concat(adapters.stream().filter(a -> a instanceof LegacyEntityHost), VanillaSwap1710.tileBlocks().stream())
                .toArray(net.minecraft.world.level.block.Block[]::new);
        org.kylebeep.legacyconnector.core.FirstTickHold.listen();
        BlockEntityType<LegacyBlockEntity> built = BlockEntityType.Builder.of(LegacyBlockEntity::new, blocks).build(null);
        LegacyRegistrar.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, ResourceLocation.fromNamespaceAndPath("legacyconnector", "legacy_tile_1_7_10"),
                (BlockEntityType<?>) built);
        type = built;
    }

    /** Views of vanilla/modern block entities, kept per block entity so identity is stable for legacy code. */
    private static final Map<net.minecraft.world.level.block.entity.BlockEntity, TileEntity> VIEWS =
            java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    static {
        org.kylebeep.legacyconnector.core.ViewSweeper.register("1.7.10 block entity", VIEWS, org.kylebeep.legacyconnector.core.ViewLiveness::blockEntityGone);
        org.kylebeep.legacyconnector.core.HostedMovingPiston.reads("1.7.10", LegacyMovingPiston1710::read);
    }

    /**
     * The block entity at {@code pos}. Legacy generators probe for tile entities everywhere; a generation region warns
     * for every block that will have one but has none yet (hundreds of thousands of lines), so it asks the chunk and
     * only falls back to the region when the chunk holds pending data for the position.
     */
    static net.minecraft.world.level.block.entity.BlockEntity blockEntityAt(net.minecraft.world.level.LevelAccessor level, BlockPos pos) {
        if (level instanceof net.minecraft.server.level.WorldGenRegion region) {
            var land = org.kylebeep.legacyconnector.core.worldgen.KeptLand.or(region, pos.getX() >> 4, pos.getZ() >> 4);
            if (land != region) return land == null ? null : land.getBlockEntity(pos); // a region a mod kept
            var chunk = region.getChunk(pos);
            var be = chunk.getBlockEntity(pos);
            if (be != null) return be;
            var pending = chunk.getBlockEntityNbt(pos);
            if (pending == null) return null;
            // the placeholder queued when an entity block was placed: build it here, as the region does, but quietly when
            // the legacy block has no tile entity for this metadata (the region warns: Thaumcraft's hilltop stones, IE ores)
            if ("DUMMY".equals(pending.getString("id"))) {
                var state = chunk.getBlockState(pos);
                be = org.kylebeep.legacyconnector.core.SwappedTiles.make(pos, state);
                if (be != null) chunk.setBlockEntity(be);
                return be;
            }
            return region.getBlockEntity(pos);
        }
        // The game answers null for a server's world on another thread. In single player mods draw from the server's tile entity (BuildCraft's tanks).
        if (otherThread(level)) {
            var chunk = org.kylebeep.legacyconnector.core.ReadyChunks.now((net.minecraft.server.level.ServerLevel) level, pos.getX() >> 4, pos.getZ() >> 4);
            return chunk == null ? null : chunk.getBlockEntities().get(pos); // what is there: getBlockEntity also finishes waiting ones
        }
        // A tile entity invalidated while the server saves and stops (Galacticraft's wire network splitting) asks for its neighbours: the chunk
        // system no longer runs its load tasks then, and a blocking getChunk would never return (the server hung in "Saving worlds").
        // The same while a chunk unloads in a running game: the chunk a tile entity asks for in its onChunkUnload would come back, unload again and ask again.
        if (level instanceof net.minecraft.server.level.ServerLevel server && looksOnly(server)) {
            var loaded = server.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
            return loaded == null ? null : loaded.getBlockEntity(pos);
        }
        return level.getBlockEntity(pos);
    }

    /** Whether a lookup takes what is loaded and never loads a chunk: the server stops, or a mod is told that a chunk goes. */
    private static boolean looksOnly(net.minecraft.server.level.ServerLevel level) {
        return !org.kylebeep.legacyconnector.core.Servers.live(level.getServer()) || org.kylebeep.legacyconnector.core.UnloadingChunk.inEvent()
                || org.kylebeep.legacyconnector.core.UnloadingChunk.leavingTile();
    }

    /** Whether a running server's world is asked by a thread that is not the server's. Not so for generators: their level is a WorldGenRegion, so their tiles are made. */
    private static boolean otherThread(net.minecraft.world.level.LevelAccessor level) {
        return level instanceof net.minecraft.server.level.ServerLevel server && org.kylebeep.legacyconnector.core.Servers.live(server.getServer()) && !server.getServer().isSameThread();
    }

    public static TileEntity legacyAt(World world, BlockPos pos) {
        // as 1.7.10's World.getTileEntity, before anything takes the chunk: Lithium's Level.getBlockState takes it first and looks at the height
        // afterwards, and a chunk made for a position that has run over (ChromatiCraft's lone pylon block: 2147483647) never gets ready
        if (world.mcc$level() != null && world.mcc$level().isOutsideBuildHeight(pos)) return null;
        net.minecraft.world.level.block.entity.BlockEntity still = null;
        if (world.mcc$level() instanceof net.minecraft.server.level.ServerLevel server && server.getServer().isSameThread()
                && server.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) == null) {
            var kept = org.kylebeep.legacyconnector.core.ReadyChunks.kept(server, pos.getX() >> 4, pos.getZ() >> 4);
            still = org.kylebeep.legacyconnector.core.LateWrites.tile(server, pos); // of a block a late generator has just set
            if (still == null && org.kylebeep.legacyconnector.core.ReadyChunks.told(server, pos.getX() >> 4, pos.getZ() >> 4) != null)
                return org.kylebeep.legacyconnector.core.LateWrites.known(server, pos) ? stateView(world, pos) : null; // a pot, a note block
            if (kept != null) {
                still = kept.getBlockEntities().get(pos);
                if (still == null && !kept.getBlockState(pos).hasBlockEntity()) return stateView(world, pos);
                if (still == null) still = kept.getBlockEntity(pos, net.minecraft.world.level.chunk.LevelChunk.EntityCreationType.IMMEDIATE); // its data still wait, or it was taken away: made as in the world, nobody waits
                if (still == null) return null;
                // the game marks a chunk for a change of its block entity only while it hands it out: what a mod puts in now has to reach the disk too
                kept.setUnsaved(true);
            }
        }
        // the level loads the chunk and waits for it: never under a monitor its generation may need (a pipe that asks its neighbour for its own shape)
        if (still == null && world.mcc$level() instanceof net.minecraft.server.level.ServerLevel live && live.getServer().isSameThread()
                && live.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) == null
                && (org.kylebeep.legacyconnector.core.worldgen.GenerationMonitors.heldHere() || live.getServer().isRunning()
                        && !org.kylebeep.legacyconnector.core.LegacyChunkRead.ready(live, pos.getX(), pos.getZ()))) return null;
        var be = still != null ? still : blockEntityAt(world.mcc$level(), pos);
        if (be == null && world.mcc$level() instanceof net.minecraft.server.level.ServerLevel level && looksOnly(level)) return stateView(world, pos); // which waits for nothing
        // "none" on another thread does not mean that it was never made: a new one here took the place of the full tank, with every frame drawn (#770)
        if (be == null && otherThread(world.mcc$level())) return stateView(world, pos); // a note block's is never "not made yet"
        if (be == null && world.mcc$level() instanceof net.minecraft.world.level.Level live) {
            // 1.7.10's Chunk.func_150806_e creates the tile entity of a block that has one on the first request: a block's onBlockAdded asks for it
            // (ReactorCraft's steam line, many pipes) before the modern chunk has made the block entity
            var state = live.getBlockState(pos);
            if (state.getBlock() instanceof org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyEntityHost a && state.hasBlockEntity()) {
                be = a.newBlockEntity(pos, state);
                if (be != null) live.setBlockEntity(be);
            }
        } else if (be == null && world.mcc$level() instanceof net.minecraft.server.level.WorldGenRegion region && org.kylebeep.legacyconnector.core.worldgen.RegionChunks.readable(region, pos.getX() >> 4, pos.getZ() >> 4)) {
            // the same during generation: a populator that places a block and asks for its tile entity right away (ChromatiCraft's pylons
            // colour theirs); the generation chunk would only warn "accessed before it was created" and answer null
            var state = region.getBlockState(pos);
            if (state.getBlock() instanceof org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyEntityHost a && state.hasBlockEntity()) {
                be = a.newBlockEntity(pos, state);
                if (be != null) region.getChunk(pos).setBlockEntity(be);
            } else {
                // a write the in-place structure guard refused (inside a modern structure): a detached tile entity, never placed
                be = org.kylebeep.legacyconnector.core.worldgen.InPlaceStructureGuard.refusedTile(region, pos, refused ->
                        refused.getBlock() instanceof org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyEntityHost a && refused.hasBlockEntity()
                                ? a.newBlockEntity(pos.immutable(), refused) : null);
            }
        }
        if (be == null) return stateView(world, pos);
        // a region a mod kept (see blockEntityAt): the tile is the live world's, read from a thread of the mod's own
        boolean kept = org.kylebeep.legacyconnector.core.worldgen.RegionChunks.outOfReach(world.mcc$level(), pos.getX(), pos.getZ());
        // another version's block entity hosting a 1.7.10 hybrid tile (a 1.12.2 add-on's block, the tile on a 1.7.10 mod's): its 1.7.10 host
        LegacyBlockEntity foreign = org.kylebeep.legacyconnector.v1_7_10.adapter.ForeignHost1710.hostIn(be);
        if (foreign != null) be = foreign;
        if (be instanceof LegacyBlockEntity l) {
            TileEntity te = kept || otherThread(world.mcc$level()) ? l.mcc$legacyIfPresent() : l.legacy(world);
            // A tile entity placed while a chunk is generated has no level yet: it lives in the world it was asked through.
            if (te != null && te.worldObj == null) {
                te.worldObj = world;
                te.xCoord = pos.getX();
                te.yCoord = pos.getY();
                te.zCoord = pos.getZ();
            }
            return te;
        }
        TileEntity view = org.kylebeep.legacyconnector.core.FirstView.of(VIEWS, be, TileEntityBridge::view);
        if (view == null) view = plainView(be);
        if (view != null) {
            view.worldObj = world;
            view.xCoord = pos.getX();
            view.yCoord = pos.getY();
            view.zCoord = pos.getZ();
            if (view instanceof legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityChest chest) {
                chest.mcc$refresh();
                if (!kept) chest.numPlayersUsing = net.minecraft.world.level.block.entity.ChestBlockEntity.getOpenCount(org.kylebeep.legacyconnector.core.worldgen.KeptLand.at(world.mcc$level(), pos), pos);
                chest.mcc$refreshLid();
                if (!kept) linkDoubleChest(world, pos, chest); // both read the blocks around it through the region
            } else if (view instanceof legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntitySign sign) {
                sign.mcc$refresh();
                if (world.mcc$level() instanceof net.minecraft.server.level.WorldGenRegion || World.mcc$inRegion()) sign.mcc$generated();
            } else if (view instanceof legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityFurnace furnace) {
                furnace.mcc$refresh();
            }
        }
        return view;
    }

    /**
     * A modern double chest is two block entities of 27 slots, as 1.7.10's were two tile entities: the half that sits beside this one is
     * set in the matching {@code adjacentChest*} field, which is where Thaumcraft's golems (InventoryUtils.getDoubleChest) and other mods
     * look for the other half (without it they only ever saw one half).
     */
    private static void linkDoubleChest(World world, BlockPos pos, legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityChest chest) {
        chest.adjacentChestXNeg = chest.adjacentChestXPos = chest.adjacentChestZNeg = chest.adjacentChestZPos = null;
        chest.adjacentChestChecked = true;
        var level = world.mcc$level();
        var land = org.kylebeep.legacyconnector.core.worldgen.KeptLand.at(level, pos);
        var state = land.getBlockState(pos);
        if (!(state.getBlock() instanceof net.minecraft.world.level.block.ChestBlock)
                || state.getValue(net.minecraft.world.level.block.ChestBlock.TYPE) == net.minecraft.world.level.block.state.properties.ChestType.SINGLE) return;
        net.minecraft.core.Direction d = net.minecraft.world.level.block.ChestBlock.getConnectedDirection(state);
        BlockPos other = pos.relative(d);
        if (!(org.kylebeep.legacyconnector.core.LegacyChunkRead.asked(level, other, () -> land == level ? blockEntityAt(level, other) : land.getBlockEntity(other), null) instanceof net.minecraft.world.level.block.entity.ChestBlockEntity otherBe)) return;
        TileEntity v = org.kylebeep.legacyconnector.core.FirstView.of(VIEWS, otherBe, TileEntityBridge::view);
        if (!(v instanceof legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityChest oc)) return;
        oc.worldObj = world;
        oc.xCoord = other.getX();
        oc.yCoord = other.getY();
        oc.zCoord = other.getZ();
        oc.mcc$refresh();
        switch (d) {
            case WEST -> chest.adjacentChestXNeg = oc;
            case EAST -> chest.adjacentChestXPos = oc;
            case NORTH -> chest.adjacentChestZNeg = oc;
            default -> chest.adjacentChestZPos = oc;
        }
    }

    /**
     * 1.7.10 note blocks and flower pots had tile entities; their modern blocks keep that state in the block itself. Legacy code
     * asking a world, also one that is generated, for one gets a view over the block (a new one each time: it reads and writes the block's own state).
     */
    private static TileEntity stateView(World world, BlockPos pos) {
        var level = world.mcc$level();
        // a region a mod kept has the live land there, as getBlock says: the block always had its tile entity
        var state = org.kylebeep.legacyconnector.core.worldgen.KeptLand.state(level, pos);
        if (state == null) return null;
        var block = state.getBlock();
        TileEntity view;
        if (block instanceof net.minecraft.world.level.block.NoteBlock) {
            view = new legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityNote(level, pos);
        } else if (block instanceof net.minecraft.world.level.block.FlowerPotBlock) {
            view = new legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityFlowerPot(level, pos);
        } else if (block instanceof net.minecraft.world.WorldlyContainerHolder holder) {
            // a block that is an inventory without a block entity (the composter): its container, as a hopper reaches it
            view = new VanillaSidedInventoryTile(holder.getContainer(state, org.kylebeep.legacyconnector.core.worldgen.KeptLand.live(level, pos), pos));
        } else {
            return null;
        }
        view.worldObj = world;
        view.xCoord = pos.getX();
        view.yCoord = pos.getY();
        view.zCoord = pos.getZ();
        return view;
    }

    private static final class HolderView {
        static final VanillaInventoryTile VIEW = new VanillaInventoryTile(new net.minecraft.world.SimpleContainer(1));
    }

    /** What a block renderer sees at a block that is an inventory without a block entity (composter): an inventory, nothing it could change. */
    public static TileEntity renderViewOfHolder(net.minecraft.world.level.block.state.BlockState state) {
        return state.getBlock() instanceof net.minecraft.world.WorldlyContainerHolder ? HolderView.VIEW : null;
    }

    /**
     * The cached legacy view of a vanilla or foreign block entity for a block renderer (chunk meshing threads: no state is refreshed, the
     * position and the client world are set so the view answers like the one {@link #legacyAt} gives). Null when no legacy view applies.
     */
    public static TileEntity renderViewOf(net.minecraft.world.level.block.entity.BlockEntity be, BlockPos pos) {
        TileEntity view = org.kylebeep.legacyconnector.core.FirstView.of(VIEWS, be, TileEntityBridge::view);
        if (view == null) return null;
        if (view.worldObj == null) {
            var level = be.getLevel();
            if (level != null) view.worldObj = World.mcc$wrap(level);
        }
        view.xCoord = pos.getX();
        view.yCoord = pos.getY();
        view.zCoord = pos.getZ();
        return view;
    }

    /** The view of a block entity of the game's (or a modern mod's) that is in no level: what a block without a factory of its own would have there. */
    public static TileEntity detached(net.minecraft.world.level.block.state.BlockState state, BlockPos pos) {
        var made = org.kylebeep.legacyconnector.core.SwappedTiles.make(pos.immutable(), state);
        return made == null || made instanceof LegacyBlockEntity ? null : viewOf(made);
    }

    /** The tile entity 1.7.10 had for one of the game's blocks, for a world a mod made itself: of the same class as the view, but on its own. */
    public static TileEntity ownTile(legacyconnector.v1_7_10.net.minecraft.block.Block block, int meta, BlockPos pos) {
        TileEntity view = detached(BlockBridge.toModern(block, meta), pos);
        if (view == null) return null;
        try {
            return org.kylebeep.legacyconnector.util.Declared.publicConstructor(view.getClass()).newInstance();
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            return view; // a class that is nothing but a view
        }
    }

    /**
     * What {@code Block.createTileEntity} answers for a block of the game's or of a modern mod: a new, empty tile entity that stands nowhere, of the class 1.7.10 had
     * for that block. No block entity is made for it, and none is looked at. Null for the moving piston, as in 1.7.10.
     */
    public static TileEntity answer(legacyconnector.v1_7_10.net.minecraft.block.Block block) {
        TileEntity made = switch (BlockBridge.modernBlock(block)) {
            case net.minecraft.world.level.block.piston.MovingPistonBlock moving -> null;
            case net.minecraft.world.level.block.TrappedChestBlock chest -> new legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityChest(1);
            case net.minecraft.world.level.block.ChestBlock chest when block instanceof legacyconnector.v1_7_10.net.minecraft.block.BlockChest ->
                    new legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityChest();
            case net.minecraft.world.level.block.AbstractFurnaceBlock furnace -> new legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityFurnace();
            case net.minecraft.world.level.block.DropperBlock dropper -> new legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityDropper();
            case net.minecraft.world.level.block.DispenserBlock dispenser -> new legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityDispenser();
            case net.minecraft.world.level.block.HopperBlock hopper -> new legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityHopper();
            case net.minecraft.world.level.block.BeaconBlock beacon -> new legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityBeacon();
            case net.minecraft.world.level.block.BrewingStandBlock stand -> new legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityBrewingStand();
            case net.minecraft.world.level.block.EnchantingTableBlock table -> new legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityEnchantmentTable();
            case net.minecraft.world.level.block.DaylightDetectorBlock detector -> new legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityDaylightDetector();
            case net.minecraft.world.level.block.JukeboxBlock jukebox -> new legacyconnector.v1_7_10.net.minecraft.block.BlockJukebox.TileEntityJukebox();
            case net.minecraft.world.level.block.NoteBlock note -> new legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityNote();
            default -> new AnsweredTile1710();
        };
        if (made != null) made.mcc$answer = true;
        return made;
    }

    /** A legacy view over a vanilla or foreign block entity (a fresh one; the cached one is TileEntityBridge.legacyAt). */
    public static TileEntity viewOf(net.minecraft.world.level.block.entity.BlockEntity be) {
        // a block entity hosting a 1.7.10 tile is that tile (a 1.12.2 add-on's tile built on a 1.7.10 mod's, met through its 1.12.2 view)
        if (be instanceof LegacyBlockEntity own && own.legacy() != null) return own.legacy();
        LegacyBlockEntity foreign = org.kylebeep.legacyconnector.v1_7_10.adapter.ForeignHost1710.hostIn(be);
        if (foreign != null) return foreign.legacy();
        TileEntity view = view(be);
        return view == null ? plainView(be) : view;
    }

    /**
     * A plain tile entity standing for a block entity that offers no capability (a beehive, a modern mod's block that holds data of its own, a 1.12.2 cable or
     * conduit): 1.7.10 code finds a tile there, as its block says, and its check for an interface linked across versions sees the hosted tile through the block
     * entity. Null for the bed, which had none. A new one each time, not cached: the block entity may offer a capability later (a cable added to a bundle) and is
     * then the view of that.
     */
    private static TileEntity plainView(net.minecraft.world.level.block.entity.BlockEntity be) {
        if (be instanceof net.minecraft.world.level.block.entity.BedBlockEntity) return null;
        if (be instanceof LegacyBlockEntity && !(be instanceof org.kylebeep.legacyconnector.core.crossversion.Hybrid.Outer)) return null; // a mod of 1.7.10 whose block made none
        return new PlainTile1710(be);
    }

    private static TileEntity view(net.minecraft.world.level.block.entity.BlockEntity be) {
        TileEntity view = null;
        if (be instanceof net.minecraft.world.level.block.entity.SpawnerBlockEntity spawner) {
            view = new legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityMobSpawner(spawner);
        } else if (be instanceof LegacyMovingPiston1710 own) {
            return own.legacy();
        } else if (be instanceof net.minecraft.world.level.block.piston.PistonMovingBlockEntity moving) {
            view = new legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityPiston(moving);
        } else if (be instanceof net.minecraft.world.level.block.entity.HopperBlockEntity hopper) {
            view = new legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityHopper(hopper);
        } else if (be instanceof net.minecraft.world.level.block.entity.DispenserBlockEntity dispenser) {
            view = dispenser instanceof net.minecraft.world.level.block.entity.DropperBlockEntity
                    ? new legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityDropper(dispenser)
                    : new legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityDispenser(dispenser);
        } else if (be instanceof net.minecraft.world.level.block.entity.BeaconBlockEntity beacon) {
            view = new legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityBeacon(beacon);
        } else if (be instanceof net.minecraft.world.level.block.entity.SkullBlockEntity skull) {
            var head = new legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntitySkull();
            head.mcc$sync(skull);
            view = head;
        } else if (be instanceof net.minecraft.world.level.block.entity.ChestBlockEntity chest) {
            view = new legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityChest(chest);
        } else if (be instanceof net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity furnace) {
            view = new legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityFurnace(furnace);
        } else if (be instanceof net.minecraft.world.level.block.entity.SignBlockEntity sign) {
            view = new legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntitySign(sign);
        } else if (be instanceof net.minecraft.world.level.block.entity.CommandBlockEntity command) {
            view = new legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityCommandBlock(command);
        } else if (be instanceof net.minecraft.world.level.block.entity.BrewingStandBlockEntity stand) {
            view = new legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityBrewingStand(stand);
        } else if (be instanceof net.minecraft.world.level.block.entity.JukeboxBlockEntity jukebox) {
            view = new legacyconnector.v1_7_10.net.minecraft.block.BlockJukebox.TileEntityJukebox(jukebox);
        } else if (be instanceof net.minecraft.world.level.block.entity.EnchantingTableBlockEntity table) {
            view = new legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityEnchantmentTable(table);
        } else if (be instanceof net.minecraft.world.level.block.entity.ComparatorBlockEntity comparator) {
            view = new legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityComparator(comparator);
        } else if (be instanceof net.minecraft.world.level.block.entity.EnderChestBlockEntity) {
            view = new legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityEnderChest();
        } else if (be instanceof net.minecraft.world.level.block.entity.DaylightDetectorBlockEntity) {
            view = new legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityDaylightDetector();
        } else if (be instanceof net.minecraft.world.WorldlyContainer c) {
            view = new VanillaSidedInventoryTile(c);
        } else if (be instanceof net.minecraft.world.Container c) {
            view = new VanillaInventoryTile(c);
        } else if (ModernCapabilityTile.offers(be)) {
            // another NeoForge mod's machine: legacy generators and pumps push into IEnergyHandler/IFluidHandler neighbours
            view = ModernCapabilityTile.of(be);
        }
        if (view != null) view.mcc$host = be;
        return view;
    }

    /** A view whose block was replaced by another one of its kind: it is the view of the block entity that came with it. */
    public static void adopt(net.minecraft.world.level.block.entity.BlockEntity be, TileEntity view) {
        view.mcc$host = be;
        VIEWS.put(be, view);
    }

    /** Called before legacy code changes the block at {@code pos}: writes back reflective edits to chest views. */
    public static void beforeBlockChange(World world, BlockPos pos) {
        var be = blockEntityAt(world.mcc$level(), pos);
        if (be == null) return;
        TileEntity view = VIEWS.get(be);
        if (view instanceof legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityChest chest) chest.mcc$flush();
        else if (view instanceof legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntitySign sign) sign.mcc$flush();
    }

    /** Legacy setBlock with the same block and another metadata: the tile entity refreshes as in 1.7.10 (setBlockMetadata does not). */
    public static void beforeSetBlock(World world, BlockPos pos, net.minecraft.world.level.block.state.BlockState next) {
        if (!(next.getBlock() instanceof org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter)) return;
        var current = world.mcc$level().getBlockState(pos);
        // the same legacy block: the same modern block or another flattened subtype block of it
        if (!org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter.sameFamily(current.getBlock(), next.getBlock())) return;
        var be = blockEntityAt(world.mcc$level(), pos);
        if (be instanceof LegacyBlockEntity l) {
            l.refreshForMeta(org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter.metaOf(current),
                    org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter.metaOf(next));
        }

    }

    public static void setAt(World world, BlockPos pos, TileEntity te) {
        var be = org.kylebeep.legacyconnector.core.LateWrites.tile(world.mcc$level(), pos);
        boolean late = org.kylebeep.legacyconnector.core.LateWrites.known(world.mcc$level(), pos);
        if (!late) be = blockEntityAt(world.mcc$level(), pos);
        if (be instanceof LegacyBlockEntity l) {
            l.replaceLegacy(te);
            if (te != null && te.worldObj == null) te.worldObj = world;
        } else if (te != null && world.mcc$level() != null
                && org.kylebeep.legacyconnector.core.worldgen.KeptLand.at(world.mcc$level(), pos).getBlockState(pos).getBlock() instanceof net.minecraft.world.level.block.piston.MovingPistonBlock) {
            // a mod's piston moving a block: the legacy moving piston becomes the modern one; a mod's own subclass of it, or a tile entity of the
            // mod's own that is no moving piston at all (its own fields, its own move and renderer), stays the mod's object inside a modern
            // moving piston that runs it (the moving block hosted any tile entity set there)
            var level = world.mcc$level();
            if (!(te instanceof legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityPiston piston) || LegacyMovingPiston1710.isModOwn(piston)) {
                te.worldObj = world;
                te.xCoord = pos.getX();
                te.yCoord = pos.getY();
                te.zCoord = pos.getZ();
                if (level instanceof net.minecraft.world.level.Level live) live.setBlockEntity(new LegacyMovingPiston1710(pos, level.getBlockState(pos), te));
                return;
            }
            var modern = piston.mcc$toModern(pos, level.getBlockState(pos), level.registryAccess());
            if (modern == null || !(level instanceof net.minecraft.world.level.Level live)) return;
            if (modern != be) live.setBlockEntity(modern);
            shows(modern, te);
        } else if (te != null && be == null && stateView(world, pos) instanceof TileEntity view && view != te && view.getClass() == te.getClass()) {
            NBTTagCompound tag = new NBTTagCompound(); // a pot's plant, a note: the block takes it over
            te.writeToNBT(tag);
            view.readFromNBT(tag);
            te.updateContainingBlockInfo();
            if (te instanceof legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityNote note) note.mcc$show(world.mcc$level(), pos);
            else if (te instanceof legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityFlowerPot pot) pot.mcc$show(world.mcc$level(), pos);
            te.validate();
        } else if (te != null) {
            if (be == null || legacyAt(world, pos) == null || !fill(be, te, world.mcc$level().registryAccess())) {
                LOG.debug("Legacy setTileEntity at {} ignored: block there does not host legacy tile entities", pos);
                return;
            }
            var now = late ? org.kylebeep.legacyconnector.core.LateWrites.tile(world.mcc$level(), pos) : blockEntityAt(world.mcc$level(), pos); // a head of another kind is another block
            if (now != null) shows(now, te);
        }
    }

    /**
     * The tile entity a mod set on a block is the block's from here on, as 1.7.10's chunk kept the object it was given: the world hands it out, and what
     * is written into it goes there and no longer into the block it came from, which gets a view of its own when it still stands.
     */
    private static void shows(net.minecraft.world.level.block.entity.BlockEntity be, TileEntity te) {
        if (te instanceof AnsweredTile1710) return; // never kept: it only passes on
        if (te instanceof PlainTile1710) { // never kept either (plainView)
            te.mcc$show(be);
            te.validate();
            return;
        }
        TileEntity before = VIEWS.get(be);
        if (before != te) {
            if (te.mcc$host != null) VIEWS.remove(te.mcc$host, te);
            if (before != null) before.invalidate();
            te.mcc$show(be);
            VIEWS.put(be, te);
        }
        te.updateContainingBlockInfo();
        te.validate();
    }

    /**
     * The tile entities a generator put into the chunk it made go into the game's chunk with the blocks they belong to: 1.7.10 loaded them with the chunk. One
     * whose block did not get there (terrain added only where there was air) has no place.
     */
    public static void intoChunk(net.minecraft.world.level.chunk.ChunkAccess chunk, legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk made) {
        var tiles = legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk.mcc$get$chunkTileEntityMap(made);
        if (tiles.isEmpty()) return;
        for (var entry : new java.util.ArrayList<>(tiles.entrySet())) {
            TileEntity te = entry.getValue();
            if (te == null || te.isInvalid() || !(entry.getKey() instanceof legacyconnector.v1_7_10.net.minecraft.world.ChunkPosition at)) continue;
            int x = at.chunkPosX & 15, y = at.chunkPosY, z = at.chunkPosZ & 15;
            var pos = new BlockPos(chunk.getPos().getMinBlockX() + x, y, chunk.getPos().getMinBlockZ() + z);
            try {
                int meta = made.getBlockMetadata(x, y, z);
                var state = chunk.getBlockState(pos);
                if (!made.getBlock(x, y, z).hasTileEntity(meta) || BlockBridge.toModern(made.getBlock(x, y, z), meta) != state) continue;
                var be = org.kylebeep.legacyconnector.core.SwappedTiles.make(pos, state);
                if (be == null) continue;
                var level = te.worldObj == null ? null : te.worldObj.mcc$levelObject();
                if (be instanceof LegacyBlockEntity host) host.replaceLegacy(te);
                else if (!fill(be, te, level == null ? net.minecraft.core.RegistryAccess.EMPTY : level.registryAccess())) continue;
                chunk.setBlockEntity(be);
            } catch (RuntimeException | LinkageError e) {
                org.kylebeep.legacyconnector.core.worldgen.GenerationFailures.report(LOG, "a tile entity its generator placed", te, pos.toShortString(), e);
            }
        }
    }

    /** A view of a block entity 1.7.10 had no class for: the metadata a mod carries beside it does not tell the block's state. */
    private static boolean modernOnly(TileEntity te) {
        return te.getClass().getName().startsWith("org.kylebeep.legacyconnector.");
    }

    /** A tag of another place read into the view of a block entity, which stays where it is. */
    static void read(TileEntity view, NBTTagCompound tag) {
        int x = view.xCoord, y = view.yCoord, z = view.zCoord;
        view.readFromNBT(tag);
        view.xCoord = x;
        view.yCoord = y;
        view.zCoord = z;
        if (view.mcc$host != null) org.kylebeep.legacyconnector.core.MovedBlockEntities.changed(view.mcc$host);
    }

    /**
     * A tile entity put on a block that has the game's own (or a modern mod's) block entity: that one takes over what the tile holds. The tile is the
     * view of one taken away elsewhere (RedPower's frames carry a chest: pick up, remove, set the block, put the tile there), or a tile of its own
     * that a mod filled or loaded from a tag ({@code createAndLoadEntity}). Whether anything was done.
     */
    public static boolean fill(net.minecraft.world.level.block.entity.BlockEntity be, TileEntity te, net.minecraft.core.HolderLookup.Provider registries) {
        if (te.mcc$host == be) return true;
        try {
            if (te instanceof legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityChest chest) chest.mcc$flush();
            else if (te instanceof legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntitySign sign) sign.mcc$flush();
            else if (te instanceof legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityFurnace furnace) furnace.mcc$flush();
            // a head's kind is its block today, which the block entity does not say: that first, it may bring a new block entity
            boolean head = te instanceof legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntitySkull;
            if (head && te.mcc$host != null && be.getLevel() != null && !be.isRemoved()
                    && org.kylebeep.legacyconnector.core.flatten.ToldByTile.place(be.getLevel(), be.getBlockPos(), (org.kylebeep.legacyconnector.core.flatten.ToldByTile.OfBlock) te) instanceof net.minecraft.world.level.block.entity.SkullBlockEntity now) be = now;
            if (te.mcc$host != null && org.kylebeep.legacyconnector.core.MovedBlockEntities.copy(te.mcc$host, be, registries) && !head) {
                if (modernOnly(te)) org.kylebeep.legacyconnector.core.MovedBlockEntities.stands(be, te.mcc$host.getBlockState());
                return true;
            }
            TileEntity view = org.kylebeep.legacyconnector.core.FirstView.of(VIEWS, be, TileEntityBridge::view);
            if (te instanceof AnsweredTile1710 answer) {
                // the block's own answer: what a mod read into it goes into the block entity; one nothing was read into leaves it as it is
                if (view == null) view = plainView(be);
                if (view == null) return false;
                if (view instanceof PlainTile1710 && be.getLevel() != null) view.worldObj = World.mcc$wrap(be.getLevel());
                if (answer.data() != null) read(view, answer.data());
                answer.placedAs(view);
                return true;
            }
            // a class of the mod's own is no tile of this block
            if (view == null || view == te || view.getClass() != te.getClass()) return false;
            NBTTagCompound tag = new NBTTagCompound();
            te.writeToNBT(tag);
            view.readFromNBT(tag);
            if (view instanceof legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntitySign sign) sign.mcc$flush();
            org.kylebeep.legacyconnector.core.MovedBlockEntities.changed(be.isRemoved() && view.mcc$host != null ? view.mcc$host : be);
            return true;
        } catch (RuntimeException | LinkageError e) {
            LOG.warn("The contents of a legacy tile entity {} did not reach the block at {}", te.getClass().getName(), be.getBlockPos(), e);
            return false;
        }
    }
}
