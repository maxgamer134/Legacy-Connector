package org.kylebeep.legacyconnector.v1_7_10.adapter;

import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.network.NetworkManager;
import legacyconnector.v1_7_10.net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.util.Declared;
import org.kylebeep.legacyconnector.v1_7_10.bridge.TileEntityBridge;
import org.slf4j.LoggerFactory;

/**
 * Modern block entity hosting a 1.7.10 {@link TileEntity}. Persists the legacy NBT verbatim under {@code "legacy"},
 * so the legacy tile entity sees exactly the data it wrote, and forwards ticking and description packets.
 */
public class LegacyBlockEntity extends BlockEntity implements org.kylebeep.legacyconnector.core.perf.StaticTickers.Host, org.kylebeep.legacyconnector.core.UnchangedChunkSaves.Tile,
        org.kylebeep.legacyconnector.core.LeftHost, org.kylebeep.legacyconnector.core.GuestDispenser.Host, org.kylebeep.legacyconnector.core.degraded.GapSubject {
    @Override
    public Object gapSubject() {
        return mcc$legacyIfPresent();
    }

    @Override
    public net.minecraft.world.level.block.entity.DispenserBlockEntity mcc$dispenser(
            net.minecraft.world.level.block.entity.BlockEntityType<? extends net.minecraft.world.level.block.entity.DispenserBlockEntity> type) {
        return org.kylebeep.legacyconnector.v1_7_10.bridge.GuestTiles1710.dispenser(this, type);
    }

    private TileEntity legacy;
    private CompoundTag pending;
    private boolean tickFailed;

    /** Only holds a tile entity for a renderer to look at ({@code BlockAccessView.detached}): it joins no world, so nothing is validated. */
    public boolean mcc$viewOnly;

    public LegacyBlockEntity(BlockPos pos, BlockState state) {
        super(TileEntityBridge.type(), pos, state);
    }

    /** The legacy tile entity if it has been created: another thread than the level's asks for this, so that two never create one each. */
    public TileEntity mcc$legacyIfPresent() {
        return legacy;
    }

    /** The legacy block of the host's state: its own modern block's, or the mod's block that runs in a vanilla one ({@code VanillaSwap1710}). */
    private static Block blockOf(BlockState state) {
        return state.getBlock() instanceof LegacyBlockAdapter a ? (Block) a.legacy() : org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge.rawLegacyBlock(state);
    }

    private static int metaOf(BlockState state) {
        return state.getBlock() instanceof LegacyBlockAdapter ? LegacyBlockAdapter.metaOf(state) : org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge.legacyMeta(state);
    }

    /** The legacy tile entity, created on first use (legacy createTileEntity may need the world). */
    public TileEntity legacy() {
        return legacy(null);
    }

    /** As {@link #legacy()}; {@code fallback} is the world to create the tile entity in while this block entity has no level yet (world generation). */
    public TileEntity legacy(World fallback) {
        if (arrivesWith != null && arrivesWith.loaded) {
            arrivesWith = null;
            if (legacy != null) validate(legacy);
        }
        if (legacy == null && !createFailed) {
            try {
                if (pending != null) {
                    // the object a generator set up before this chunk was written mid-generation (GenerationTiles), else from the saved data
                    net.minecraft.world.level.Level in = level != null ? level
                            : fallback != null && fallback.mcc$level() instanceof net.minecraft.server.level.WorldGenRegion r ? r.getLevel() : null;
                    TileEntity kept = in == null ? null : GenerationTiles.take(in, worldPosition, pending.getString("id"));
                    legacy = kept != null ? kept : TileEntityBridge.createAndLoad(new NBTTagCompound(pending));
                    if (legacy == null && TileEntityBridge.knows(pending.getString("id"))) {
                        // its class is here and could not read the data: a new tile entity would be saved over it. The block has none
                        // until a load reads it (the data stays as it is)
                        createFailed = true;
                        return null;
                    }
                    boolean nobody = legacy == null;
                    if (nobody) { // the mod is gone: the game's furnace it was has what it held
                        legacy = org.kylebeep.legacyconnector.v1_7_10.bridge.GuestTiles1710.without(this);
                        if (legacy != null) {
                            legacy.readFromNBT(new NBTTagCompound(pending));
                            lent = TileEntityBridge.saved(legacy);
                        }
                    }
                    // nobody here knows its id: the old game dropped it. It is saved as it was, for the day its mod or a repair of ours knows it again
                    if (nobody && !pending.getString("id").isEmpty()) unknown = pending;
                    pending = null;
                }
                if (legacy == null && (level != null || fallback != null)) {
                    Block block = blockOf(getBlockState());
                    int meta = metaOf(getBlockState());
                    if (block == null || !block.hasTileEntity(meta)) return null;
                    legacy = block.createTileEntity(level != null ? World.mcc$wrap(level) : fallback, meta);
                }
            } catch (RuntimeException | LinkageError | AssertionError e) {
                // A tile entity that cannot be created must not take the server down (this runs while chunks are sent
                // and saved): the block stays, without its tile entity.
                createFailed = true;
                legacy = null;
                Object block = blockOf(getBlockState());
                if (block == null) block = getBlockState().getBlock();
                if (CREATE_FAILURES.add(block.getClass().getName())) {
                    org.slf4j.LoggerFactory.getLogger("LegacyConnector/TileEntities").error("Legacy tile entity of {} could not be created; such blocks have none",
                            block.getClass().getName(), e);
                }
            }
            if (legacy != null) attach(legacy);
        }
        return legacy;
    }

    private static final java.util.Set<String> CREATE_FAILURES = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private boolean createFailed;
    private boolean chunkUnloading;

    /** Whether creating the legacy tile entity threw (as opposed to the block having none for this metadata). */
    public boolean createFailed() {
        return createFailed;
    }

    /**
     * 1.7.10's Chunk.setBlock: when the metadata of the block changes, the tile entity is dropped if it asks to be refreshed, and the
     * block creates the one for the new metadata on next access (a table becoming a research table gets a TileResearchTable).
     */
    public void refreshForMeta(int oldMeta, int newMeta) {
        if (legacy == null || oldMeta == newMeta || metadataWrites > 0) return;
        // Forge for 1.4.7 asked shouldRefresh already (Chunk.java.patch): two tables that become a research table by metadata get its tile entity on the client
        // this way (#721). Forge for 1.2.5 asked nobody: the tile entity went with every change, and the block made the one of the new metadata (a frame that
        // starts or stops moving, #312). The game itself kept it there, but then a block has one kind only, which sameKind keeps below.
        boolean refresh;
        try {
            Block block = blockOf(getBlockState());
            refresh = legacy.shouldRefresh(block, block, oldMeta, newMeta, legacy.worldObj, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ());
            // Minecraft 1.4.7 sent the tile entity's own packet right after the block change, which gave the new one its state back. Here a mod's packet may not
            // (Railcraft's client track stayed plain when the rail turned, #323), so the tile is only replaced by one of another kind.
            if (refresh && org.kylebeep.legacyconnector.v1_7_10.gui.LegacyMenu.isPreDragEraClass(legacy.getClass())) refresh = !sameKind(legacy, block, legacy.worldObj, oldMeta, newMeta);
        } catch (RuntimeException | LinkageError e) {
            refresh = false;
        }
        if (!refresh) return;
        invalidateLegacy(legacy);
        legacy = null;
        unknown = lent = null;
        describedFirst = true;
        HOSTS.changed(level);
        pending = null;
        createFailed = false;
        tickerMayChange();
    }

    /** Main thread of the client: depth of {@link #metadataWrite}. */
    private static int metadataWrites;

    /**
     * Client: a mod's own {@code setBlockMetadataWithNotify}. 1.7.10's Chunk.setBlockMetadata kept the tile entity there; only the whole block changes of
     * the server (Chunk.setBlock) asked it whether to be refreshed. A block that fills its tile entity when placed and then turns itself lost the data.
     */
    public static boolean metadataWrite(java.util.function.BooleanSupplier write) {
        metadataWrites++;
        try {
            return write.getAsBoolean();
        } finally {
            metadataWrites--;
        }
    }

    /** Whether the block would make a tile entity of the class {@code now} has for the new metadata, too, and with the same values as for the old. */
    static boolean sameKind(TileEntity now, Block block, World world, int oldMeta, int meta) {
        if (!block.hasTileEntity(meta)) return false;
        TileEntity next = tried(now, block, world, meta);
        return next != null && next.getClass() == now.getClass() && !(block.hasTileEntity(oldMeta)
                && org.kylebeep.legacyconnector.util.TileKinds.differ(() -> tried(now, block, world, oldMeta), () -> tried(now, block, world, meta), TileEntity.class));
    }

    /** A tile entity made only to be compared with {@code now}, with its world and place: a task its constructor gave to a mod's scheduler asks them. */
    private static TileEntity tried(TileEntity now, Block block, World world, int meta) {
        TileEntity tile = block.createTileEntity(world, meta);
        if (tile == null || world == null) return tile;
        tile.setWorldObj(world);
        tile.xCoord = now.xCoord;
        tile.yCoord = now.yCoord;
        tile.zCoord = now.zCoord;
        return tile;
    }

    @Override
    public boolean mcc$sameBlock(net.minecraft.world.level.block.Block before, net.minecraft.world.level.block.Block now) {
        return LegacyBlockAdapter.sameFamily(before, now);
    }

    /** Client: a metadata change from the server is 1.7.10's client-side setBlock, which refreshes the tile entity as on the server. */
    @Override
    public void setBlockState(BlockState state) {
        BlockState old = getBlockState();
        super.setBlockState(state);
        // the same legacy block: one modern block, or two flattened subtype blocks of it (a metadata change across subtypes)
        boolean sameLegacyBlock = old.getBlock() instanceof LegacyBlockAdapter ? LegacyBlockAdapter.sameFamily(old.getBlock(), state.getBlock())
                : old.getBlock() == state.getBlock() && blockOf(old) == blockOf(state);
        int oldMeta = metaOf(old), newMeta = metaOf(state);
        if (level != null && level.isClientSide && sameLegacyBlock) {
            refreshForMeta(oldMeta, newMeta);
        }
        // 1.7.10's Chunk.setBlockMetadata told a kept tile entity its new metadata (updateContainingBlockInfo, blockMetadata = meta);
        // a cached getBlockMetadata() otherwise stays at the value read first. Witchery's fume funnel caches 0 before its facing
        // is set on placement and never draws the pipes to the oven beside it.
        if (legacy != null && sameLegacyBlock && oldMeta != newMeta) {
            try {
                legacy.updateContainingBlockInfo();
            } catch (RuntimeException | LinkageError ignored) {
                // a mod's override that needs more world than it has here
            }
            legacy.blockMetadata = newMeta;

        }
    }

    public void replaceLegacy(TileEntity te) {
        if (legacy != null) invalidateLegacy(legacy);
        if (te != legacy) unknown = lent = null; // those of the tile entity that goes now
        legacy = te;
        HOSTS.changed(level);
        if (te != null) attach(te);
        org.kylebeep.legacyconnector.core.NeighbourUpdates.changed(this);
        tickerMayChange();
    }

    private void attach(TileEntity te) {
        te.mcc$host = this;
        te.mcc$unlisted = false; // a tile entity set into the world is in its list again
        tickedTile = null; // and whether it ticks is asked anew, also for the one that stood here
        HOSTS.changed(level);
        te.xCoord = worldPosition.getX();
        te.yCoord = worldPosition.getY();
        te.zCoord = worldPosition.getZ();
        try {
            if (level != null) te.setWorldObj(World.mcc$wrap(level));
        } catch (RuntimeException | LinkageError e) {
            // setWorldObj runs mod code (MineFactory Reloaded's grinder builds a fake WorldServer there; a missing constructor was a
            // NoSuchMethodError raised while saving a chunk and took the whole server down): the tile entity keeps running without it
            if (CREATE_FAILURES.add("setWorldObj:" + te.getClass().getName())) {
                LoggerFactory.getLogger("LegacyConnector/TileEntity").error("Legacy tile entity {} failed in setWorldObj()", te.getClass().getName(), e);
            }
        }
        if (mcc$viewOnly) return;
        // asked for while its chunk was read: many such chunks only border on the world for now, and a machine that is told it is in the world sets to work
        arrivesWith = org.kylebeep.legacyconnector.core.ArrivingChunks.readAt(level, worldPosition);
        if (arrivesWith == null) validate(te);
    }

    /** The chunk whose arrival the tile entity waits for to be told that it is in the world. */
    private net.minecraft.world.level.chunk.LevelChunk arrivesWith;

    /** What a mod put in the place of this tile entity into the table of a chunk that is being read: the old games kept the object and told neither of the two. */
    public void arriveWith(TileEntity te) {
        if (te == legacy) return; // it still waits to be told that it is in the world
        unknown = lent = null;
        legacy = te;
        pending = null;
        createFailed = false;
        attach(te);
        arrivesWith = null;
    }

    private void validate(TileEntity te) {
        try {
            te.validate();
        } catch (RuntimeException | LinkageError e) {
            // e.g. multiblock registration using an API this world view lacks: the tile entity still exists and ticks.
            if (CREATE_FAILURES.add("validate:" + te.getClass().getName())) {
                LoggerFactory.getLogger("LegacyConnector/TileEntity").error("Legacy tile entity {} failed in validate()", te.getClass().getName(), e);
            }
        }
        try {
            te.cofh_validate();
        } catch (RuntimeException | LinkageError e) {
            if (CREATE_FAILURES.add("cofh_validate:" + te.getClass().getName())) {
                LoggerFactory.getLogger("LegacyConnector/TileEntity").error("Legacy tile entity {} failed in cofh_validate()", te.getClass().getName(), e);
            }
        }
    }

    /** {@code invalidate()}, then the hook CoFH Core's patched world called when a tile entity left its list. */
    private static void invalidateLegacy(TileEntity te) {
        // also when a tile entity's own tick takes this one away
        org.kylebeep.legacyconnector.core.TileTickReads.without(() -> invalidateNow(te));
    }

    private static void invalidateNow(TileEntity te) {
        te.invalidate();
        try {
            te.cofh_invalidate();
        } catch (RuntimeException | LinkageError e) {
            if (CREATE_FAILURES.add("cofh_invalidate:" + te.getClass().getName())) {
                LoggerFactory.getLogger("LegacyConnector/TileEntity").error("Legacy tile entity {} failed in cofh_invalidate()", te.getClass().getName(), e);
            }
        }
    }

    @Override
    public void setLevel(Level level) {
        if (this.level != null && this.level != level) HOSTS.remove(this.level, this);
        super.setLevel(level);
        HOSTS.add(level, this);
        if (legacy != null) {
            GenerationTiles.forget(level, worldPosition, legacy);
            legacy.setWorldObj(World.mcc$wrap(level));
        }
        if (level instanceof net.minecraft.server.level.ServerLevel) {
            listenForSaves();
        }
    }

    // ------------------------------------------------------------------ saving

    /** The hosts by level, both sides (removed when the host is removed or its chunk unloads). */
    private static final org.kylebeep.legacyconnector.core.HostedTiles<LegacyBlockEntity> HOSTS = new org.kylebeep.legacyconnector.core.HostedTiles<>();
    private static boolean listening;

    /**
     * 1.4.7 to 1.7.10 saved a chunk whenever it was "modified" or held entities and a player was around (Chunk.needsSaving), and most tile entities never
     * called markDirty when a field of theirs changed (an engine's heat, a conduit's liquid, a machine's progress): their state reached the disk with the
     * regular chunk save. A modern chunk is written only when something set it unsaved, so those tile entities lost everything since their chunk was last
     * dirtied. Before a level or a chunk is written, the chunks that hold a live legacy tile entity are therefore marked unsaved.
     */
    private static synchronized void listenForSaves() {
        if (listening) return;
        listening = true;
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.level.LevelEvent.Save e) -> {
            if (e.getLevel() instanceof net.minecraft.server.level.ServerLevel sl) markChunksUnsaved(sl);
        });
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.level.ChunkEvent.Unload e) -> {
            if (e.getChunk() instanceof net.minecraft.world.level.chunk.LevelChunk chunk && !chunk.getLevel().isClientSide) {
                for (BlockEntity be : chunk.getBlockEntities().values()) {
                    if (be instanceof LegacyBlockEntity host && host.legacy != null) {
                        chunk.setUnsaved(true);
                        break;
                    }
                }
            }
        });
    }

    private static void markChunksUnsaved(net.minecraft.server.level.ServerLevel level) {
        for (LegacyBlockEntity be : HOSTS.hosts(level, h -> h.level == level && !h.isRemoved() && h.legacy != null)) {
            net.minecraft.world.level.chunk.LevelChunk chunk = level.getChunkSource().getChunkNow(be.worldPosition.getX() >> 4, be.worldPosition.getZ() >> 4);
            if (chunk != null) chunk.setUnsaved(true);
        }
    }

    // ------------------------------------------------------------------ perf.staticTileEntities

    /** Whether {@link #tickedTile} ticks; decided once per tile entity, as 1.7.10 decided when it added the tile entity to the world. */
    private boolean tileTicks;
    /** The tile entity {@link #tileTicks} was decided for (null: not yet). */
    private TileEntity tickedTile;
    /** The chunk was told to drop this host's ticker. */
    private boolean tickerDropped;

    /** Classes whose {@code updateEntity()} is the shim's empty TileEntity one: ticking them did nothing in 1.7.10 either. */
    private static final ClassValue<Boolean> EMPTY_UPDATE = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            try {
                return Declared.publicOwner(type, "updateEntity") == TileEntity.class;
            } catch (NoSuchMethodException | LinkageError | SecurityException e) {
                return false;
            }
        }
    };

    /** Whether 1.7.10 would have ticked this tile entity at all (Forge's canUpdate(), or the mod put it into the world's list itself, as IndustrialCraft 2 does). */
    static boolean ticks(TileEntity te) {
        if (te.mcc$unlisted || EMPTY_UPDATE.get(te.getClass())) return false;
        try {
            return te.canUpdate() || te.mcc$modTicked;
        } catch (RuntimeException | LinkageError e) {
            return true;
        }
    }

    /** The mod added the tile entity to the world's ticking list (a ticker dropped for it is restored) or took it out. */
    public void mcc$tickingChanged() {
        tickedTile = null;
        HOSTS.changed(level);
        tickerMayChange();
    }

    /** Whether 1.7.10's world had the tile entity in its list: Forge added those that ask for updates, a mod may add or remove any. */
    private static boolean listed(TileEntity te) {
        if (te.mcc$unlisted) return false;
        try {
            return te.mcc$modTicked || te.canUpdate();
        } catch (RuntimeException | LinkageError e) {
            return true;
        }
    }

    /** The list of the level's ticked tile entities, for {@code World.loadedTileEntityList}. */
    public static org.kylebeep.legacyconnector.v1_7_10.bridge.LoadedTiles1710 mcc$listOf(Level level) {
        return new org.kylebeep.legacyconnector.v1_7_10.bridge.LoadedTiles1710(new Listing(new java.lang.ref.WeakReference<>(level)));
    }

    /** All loaded legacy tile entities of the level inside the box (inclusive corners), ticking or not. */
    public static java.util.List<TileEntity> mcc$inBox(Level level, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        return tiles(level, HOSTS.hosts(level, h -> {
            BlockPos p = h.worldPosition;
            return p.getX() >= minX && p.getX() <= maxX && p.getY() >= minY && p.getY() <= maxY && p.getZ() >= minZ && p.getZ() <= maxZ;
        }), org.kylebeep.legacyconnector.core.EntityUpdates.onOwnThread(level));
    }

    /** The tile entities of the hosts; {@code create} (the level's own thread only) makes those of loaded chunks that nothing has asked for yet. */
    private static java.util.List<TileEntity> tiles(Level level, java.util.List<LegacyBlockEntity> hosts, boolean create) {
        java.util.List<TileEntity> out = new java.util.ArrayList<>(hosts.size());
        for (LegacyBlockEntity host : hosts) {
            if (host.isRemoved() || host.level != level) continue;
            TileEntity te = host.legacy;
            // a client also holds hosts made for drawing an item: only those a chunk holds are in the world
            if (create && (te == null || level.isClientSide)) {
                if (!org.kylebeep.legacyconnector.core.HostedTiles.inChunk(level, host)) continue;
                te = host.legacy();
            }
            if (te != null && !te.isInvalid()) out.add(te);
        }
        return out;
    }

    private record Listing(java.lang.ref.WeakReference<Level> of) implements org.kylebeep.legacyconnector.v1_7_10.bridge.LoadedTiles1710.Source {
        @Override
        public long version() {
            Level level = of.get();
            // once a second as well: canUpdate() of a tile entity may answer differently later, a chunk may have finished loading
            return level == null ? 0 : (level.getGameTime() / 20 << 32) ^ HOSTS.changes(level);
        }

        @Override
        public boolean mayCreate() {
            Level level = of.get();
            return level != null && org.kylebeep.legacyconnector.core.EntityUpdates.onOwnThread(level);
        }

        @Override
        public java.util.List<TileEntity> tiles(boolean create) {
            Level level = of.get();
            if (level == null) return java.util.List.of();
            java.util.List<TileEntity> out = LegacyBlockEntity.tiles(level, HOSTS.hosts(level), create);
            out.removeIf(te -> !listed(te));
            return out;
        }

        @Override
        public boolean lists(TileEntity te) {
            return te.mcc$host instanceof LegacyBlockEntity host && host.legacy == te && !host.isRemoved() && host.level != null && host.level == of.get()
                    && !te.isInvalid() && listed(te);
        }

        @Override
        public void list(TileEntity te, boolean on) {
            te.mcc$modTicked = on;
            te.mcc$unlisted = !on;
            if (te.mcc$host instanceof LegacyBlockEntity host) host.mcc$tickingChanged();
        }
    }

    @Override
    public boolean legacyconnector$isStatic() {
        if (tickFailed) return true; // crashed while ticking: never ticks again
        if (createFailed && legacy == null) return true; // no tile entity will ever be made (until the metadata changes)
        return legacy != null && legacy == tickedTile && !tileTicks;
    }

    /** The tile entity changed: a ticker dropped for the old one is restored (the chunk asks {@link #legacyconnector$isStatic} again). */
    private void tickerMayChange() {
        if (tickerDropped && !legacyconnector$isStatic()) {
            tickerDropped = false;
            org.kylebeep.legacyconnector.core.perf.StaticTickers.refresh(this);
        }
    }

    private void dropTicker() {
        if (tickerDropped) return;
        tickerDropped = true;
        org.kylebeep.legacyconnector.core.perf.StaticTickers.refresh(this);
    }

    public void tick() {
        if (tickFailed || org.kylebeep.legacyconnector.core.VirtualLevels.skipTick(level)) return;
        if (org.kylebeep.legacyconnector.core.perf.Perf.STATIC_TILE_ENTITIES) {
            TileEntity te = legacy();
            if (te == null) {
                if (createFailed) dropTicker();
                return;
            }
            if (te != tickedTile) {
                tickedTile = te;
                tileTicks = ticks(te);
            }
            if (!tileTicks) {
                dropTicker();
                return;
            }
            if (te.isInvalid()) return;
            update(te);
            return;
        }
        TileEntity te = legacy();
        if (te == null || te.isInvalid() || !ticks(te)) return;
        update(te);
    }

    /** {@link org.kylebeep.legacyconnector.core.FirstTickHold}: the ticks waited before the first one. */
    private int heldTicks;
    /** {@link org.kylebeep.legacyconnector.core.VillageFirstTick}: the village's chunks still to come. */
    private long[] villageAsked;

    private void update(TileEntity te) {
        if (heldTicks != org.kylebeep.legacyconnector.core.FirstTickHold.STARTED) {
            heldTicks = level instanceof net.minecraft.server.level.ServerLevel server ? org.kylebeep.legacyconnector.core.FirstTickHold.next(heldTicks,
                    () -> {
                        boolean generated = org.kylebeep.legacyconnector.core.FirstTickHold.take(server, worldPosition);
                        if (generated) villageAsked = org.kylebeep.legacyconnector.core.VillageFirstTick.ask(server, worldPosition);
                        return generated;
                    },
                    () -> org.kylebeep.legacyconnector.core.VillageFirstTick.missing(server, villageAsked)
                            || org.kylebeep.legacyconnector.core.FirstTickHold.onTheWay(server, new net.minecraft.world.level.ChunkPos(worldPosition)))
                    : org.kylebeep.legacyconnector.core.FirstTickHold.STARTED;
            if (heldTicks != org.kylebeep.legacyconnector.core.FirstTickHold.STARTED) return;
            villageAsked = null;
        }
        var outer = org.kylebeep.legacyconnector.core.TileTickReads.enter(this);
        try {
            te.updateEntity();
            settled = te;
        } catch (RuntimeException | LinkageError e) {
            tickFailed = true;
            org.kylebeep.legacyconnector.core.degraded.Ledgers.swallowed("1.7.10 tile entity tick", te, e);
            LoggerFactory.getLogger("LegacyConnector/TileEntity").error("Legacy tile entity {} at {} crashed while ticking; it will no longer tick",
                    te.getClass().getName(), worldPosition, e);
            if (org.kylebeep.legacyconnector.core.perf.Perf.STATIC_TILE_ENTITIES) dropTicker();
        } finally {
            org.kylebeep.legacyconnector.core.TileTickReads.leave(this, outer);
        }
    }

    @Override
    public void setRemoved() {
        // Forge never invalidated a tile entity whose chunk unloaded (only onChunkUnload): BuildCraft's quarry releases its chunk loading ticket in invalidate()
        // and the ticket would be gone from the world's save.
        if (legacy != null && !chunkUnloading && arrivesWith == null) invalidateLegacy(legacy);
        HOSTS.remove(level, this);
        if (level instanceof net.minecraft.server.level.ServerLevel) org.kylebeep.legacyconnector.core.FirstTickHold.take(level, worldPosition); // broken before its first tick
        super.setRemoved();
    }

    @Override
    public void onChunkUnloaded() {
        chunkUnloading = true;
        HOSTS.remove(level, this);
        TileEntity te = legacy;
        // not told when the world is closed: a quarry gives its chunk loading ticket back there, and it was gone in the next session
        if (te != null && !org.kylebeep.legacyconnector.core.Servers.closing(level)) {
            try {
                org.kylebeep.legacyconnector.core.TileTickReads.without(() -> org.kylebeep.legacyconnector.core.UnloadingChunk.leaving(te::onChunkUnload));
            } catch (RuntimeException | LinkageError e) {
                LoggerFactory.getLogger("LegacyConnector/TileEntity").warn("Legacy tile entity {} failed in onChunkUnload", te.getClass().getName(), e);
            }
        }
        super.onChunkUnloaded();
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        unknown = tag.contains(UNKNOWN) ? tag.getCompound(UNKNOWN) : null;
        lent = tag.contains(LENT) ? tag.getCompound(LENT) : null;
        left = org.kylebeep.legacyconnector.core.data.LentDrops.read(tag);
        // the game's own block entity stood here (a furnace of a world from before the mod): 1.7.10 saved both in one shape
        CompoundTag game = tag.contains("legacy") ? null : org.kylebeep.legacyconnector.core.GameTileData.read(this, tag, registries,
                stack -> legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(stack).writeToNBT(new NBTTagCompound()).mcc$modern());
        CompoundTag own = game != null ? game : org.kylebeep.legacyconnector.core.data.TileFields.of(tag, legacy != null);
        if (own != null) {
            if (unknown != null && TileEntityBridge.knows(unknown.getString("id"))) {
                if (lent == null) {
                    if (TileEntityBridge.untouched(own)) {
                        own = unknown;
                        unknown = null;
                    }
                } else {
                    var back = org.kylebeep.legacyconnector.core.data.LentTile.back(own, lent, unknown);
                    if (back == null) {
                        org.kylebeep.legacyconnector.core.data.LentDrops.staysAway(unknown, worldPosition);
                    } else {
                        left = org.kylebeep.legacyconnector.core.data.LentDrops.of(back, unknown, worldPosition);
                        own = back.data();
                        unknown = lent = null;
                    }
                }
            }
            CompoundTag data = atThisPosition(own);
            lastGood = data;
            if (legacy != null) {
                try {
                    legacy.readFromNBT(new NBTTagCompound(data));
                } catch (RuntimeException | LinkageError e) {
                    logNbtFailure("reading", e);
                }
                // readFromNBT set the coordinates from the tag; the tile entity stays where its host is
                legacy.xCoord = worldPosition.getX();
                legacy.yCoord = worldPosition.getY();
                legacy.zCoord = worldPosition.getZ();
            } else {
                pending = data;
                createFailed = false;
            }
        }
        if (left != null) leftSoon();
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (left != null) leftSoon();
    }

    private void leftSoon() {
        org.kylebeep.legacyconnector.core.data.LentDrops.soon(this, () -> {
            var stacks = left;
            left = null;
            org.kylebeep.legacyconnector.core.data.LentDrops.drop(level, worldPosition, stacks, LegacyBlockEntity::stack);
            setChanged();
        });
    }

    private static net.minecraft.world.item.ItemStack stack(CompoundTag saved) {
        return legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$toModern(legacyconnector.v1_7_10.net.minecraft.item.ItemStack.loadItemStackFromNBT(new NBTTagCompound(saved)));
    }

    /** The game's block this stands in goes: what its mod would still get is dropped with the rest. */
    public void mcc$dropKept() {
        var stacks = left;
        CompoundTag away = unknown, shown = lent;
        left = null;
        unknown = lent = null;
        org.kylebeep.legacyconnector.core.data.LentDrops.broken(level, worldPosition, stacks, away, shown, LegacyBlockEntity::stack);
    }

    /**
     * The legacy NBT with TileEntity.writeToNBT's "x"/"y"/"z" set to this host's position. They differ when the data was saved at
     * another place: Create contraptions and Sable/Create Aeronautics sub-levels move a block by saving its block entity and loading
     * the tag into a new one at the destination (they fix the modern tag's x/y/z, not the legacy one inside it).
     */
    private CompoundTag atThisPosition(CompoundTag data) {
        if (data.contains("x") && (data.getInt("x") != worldPosition.getX() || data.getInt("y") != worldPosition.getY() || data.getInt("z") != worldPosition.getZ())) {
            data = data.copy();
            data.putInt("x", worldPosition.getX());
            data.putInt("y", worldPosition.getY());
            data.putInt("z", worldPosition.getZ());
        }
        return data;
    }

    /** The legacy NBT of the last successful save or load (see NbtSaveGuard). */
    private CompoundTag lastGood;
    private boolean nbtFailureLogged;

    /** A legacy tile entity throwing while its NBT is read or written must not crash the chunk load or save; log it once per block entity. */
    private void logNbtFailure(String what, Throwable e) {
        if (nbtFailureLogged) return;
        nbtFailureLogged = true;
        org.slf4j.LoggerFactory.getLogger("LegacyConnector/TileEntities").warn("{} threw while {} its NBT at {}: {}", legacy == null ? "A tile entity" : legacy.getClass().getName(), what, getBlockPos(), e.toString());
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        TileEntity te = legacy();
        if (left != null) tag.put(org.kylebeep.legacyconnector.core.data.LentDrops.KEY, left);
        if (te != null) {
            // a throwing writeToNBT (or a tag the chunk writer rejects) must neither fail the chunk save nor wipe the tile's data: save the last good copy
            CompoundTag fresh = org.kylebeep.legacyconnector.core.NbtSaveGuard.attempt(() -> written(te), te, net.minecraft.core.registries.BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(getType()), getBlockPos().toShortString());
            if (fresh != null) lastGood = fresh;
            if (lastGood != null) tag.put("legacy", lastGood);
            // saved from a chunk still generating (no level yet): the object keeps what its NBT does not carry (GenerationTiles)
            if (level == null) GenerationTiles.keep(worldPosition, te);
            if (unknown != null) {
                tag.put(UNKNOWN, unknown);
                if (lent != null) tag.put(LENT, lent);
            }
        } else if (pending != null) {
            tag.put("legacy", pending);
        } else if (unknown != null) {
            tag.put("legacy", unknown);
        }
    }

    /** Beside the data of a tile entity the block made anew: those it had before, whose id nobody knew. */
    private static final String UNKNOWN = "mcc$unknown";
    private CompoundTag unknown;
    /**
     * What the game's own tile entity took over of those data. Where it has something else now, somebody used it, and the mod gets that; all the rest goes
     * back as it was. So nothing is there twice, and nothing the game's could not show is lost.
     */
    private static final String LENT = "mcc$lent";
    private CompoundTag lent;
    /** Stacks that were put in while the mod was away and have no place in its data. */
    private net.minecraft.nbt.ListTag left;

    private CompoundTag written(TileEntity te) {
        if (lastGood != null && TileEntityBridge.holdsDataOnly(te, lastGood.getString("id"))) return lastGood;
        NBTTagCompound out = new NBTTagCompound();
        // the tile reads its own block (BuildCraft's engine saves its kind from the metadata) although the saving chunk is not "loaded"
        Object[] previous = World.mcc$enterOwnState(getBlockPos(), getBlockState());
        try {
            te.writeToNBT(out);
        } finally {
            World.mcc$leaveOwnState(previous);
        }
        return out.mcc$modern();
    }

    // ------------------------------------------------------------------ client sync (getDescriptionPacket/onDataPacket)

    /** The client's tile entity of a mod of one world that has its data: it ran or read it once (see {@code SingleWorldTiles}). */
    private TileEntity settled;

    /** Client, once a tick: the tile entities of mods of one world near the player get the values of the server's. */
    public static void mcc$followServer(Level client, Level server, BlockPos near) {
        for (LegacyBlockEntity host : HOSTS.hosts(server, h -> h.legacy != null && h.worldPosition.closerThan(near, 96)
                && org.kylebeep.legacyconnector.v1_6_4.bridge.SingleWorldTiles.needs(h.legacy))) {
            if (client.isLoaded(host.worldPosition) && client.getBlockEntity(host.worldPosition) instanceof LegacyBlockEntity mine) mine.follow(host.legacy);
        }
    }

    /** Before its first run a tile entity still sets itself up, and the server's flags would say that it is done. */
    private void follow(TileEntity server) {
        if (server == null || legacy == null || legacy != settled || server == legacy) return;
        try {
            org.kylebeep.legacyconnector.v1_6_4.bridge.SingleWorldTiles.copy(server, legacy);
        } catch (RuntimeException | LinkageError e) {
            logNbtFailure("following", e);
        }
    }

    /**
     * The first data make the client's tile entity, as a loaded chunk's do: read, then its world and {@code validate()}. A pipe of BuildCraft 3.1.5 is made anew by
     * each read and learns its world in {@code validate()} only; read into a tile entity already in the world, it had none and failed in its first tick.
     */
    private void deliverOneWorld(CompoundTag tag) {
        TileEntity te = legacy;
        if (te == null || te != settled) {
            CompoundTag data = atThisPosition(tag.getCompound("mcc$oneWorld"));
            if (tag.contains("mcc$tileId")) {
                data = data.copy();
                data.putString("id", tag.getString("mcc$tileId"));
            }
            te = TileEntityBridge.createFrom(new NBTTagCompound(data));
            if (te != null) replaceLegacy(te);
            else te = legacy();
            if (te == null) return;
            if (!ticks(te)) settled = te;
        }
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        var there = server == null || level == null ? null : server.getLevel(level.dimension());
        if (there != null) {
            for (LegacyBlockEntity host : HOSTS.hosts(there, h -> h.worldPosition.equals(worldPosition) && !h.isRemoved())) follow(host.legacy);
        }
        // the mod's own markBlockNeedsUpdate drew the block again, each time
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 0);
    }

    private CompoundTag descriptionTag() {
        TileEntity te = legacy();
        if (te == null) return null;
        CompoundTag tag = descriptionTag(te);
        if (tag != null) tag.putString("mcc$tileId", TileEntityBridge.idOrFallback(te.getClass()));
        return tag;
    }

    private CompoundTag descriptionTag(TileEntity te) {
        legacyconnector.v1_7_10.net.minecraft.network.Packet p;
        try {
            p = te.getDescriptionPacket();
        } catch (RuntimeException | LinkageError e) {
            // a tile that was never given its state (placed by setBlock, not by its item) can throw here; that must not crash the chunk broadcast
            logNbtFailure("describing", e);
            return null;
        }
        if (p instanceof S35PacketUpdateTileEntity s35 && s35.getNbtCompound() != null) {
            CompoundTag tag = s35.getNbtCompound().mcc$modern().copy();
            tag.putInt("mcc$type", s35.getTileEntityType());
            // 1.6.4's Packet132TileEntityData goes to the tile's 1.6.4 onDataPacket (see Tiles164)
            if (s35 instanceof legacyconnector.v1_6_4.net.minecraft.network.packet.Packet132TileEntityData) tag.putBoolean("mcc$164", true);
            return tag;
        }
        if (p instanceof S35PacketUpdateTileEntity s35) {
            CompoundTag tag = s35.mcc$subclassTag();
            if (tag != null) return tag;
        }
        if (p instanceof legacyconnector.v1_7_10.net.minecraft.network.play.server.S33PacketUpdateSign sign) {
            CompoundTag tag = new CompoundTag();
            for (int i = 0; i < 4; i++) tag.putString("mcc$line" + i, sign.func_149347_f()[i] == null ? "" : sign.func_149347_f()[i]);
            return tag;
        }
        // an FML "tiny packet" (Packet131MapData with a mod): it travels on the layer's tiny channel like a custom payload, so the mod's ITinyPacketHandler gets it
        if (p instanceof legacyconnector.v1_6_4.net.minecraft.network.packet.Packet131MapData tiny && tiny.mcc$modId != null) {
            p = org.kylebeep.legacyconnector.v1_6_4.bridge.Network164.tiny(tiny);
        }
        if (p instanceof legacyconnector.v1_6_4.net.minecraft.network.packet.Packet250CustomPayload payload164) {
            // 1.6.4 tiles answer with a custom payload packet: carried like a 1.7.10 custom-channel one
            CompoundTag tag = new CompoundTag();
            tag.putString("mcc$channel", payload164.channel == null ? "" : payload164.channel);
            tag.putByteArray("mcc$fml", payload164.mcc$bytes());
            return tag;
        }
        if (p instanceof legacyconnector.v1_7_10.cpw.mods.fml.common.network.internal.FMLProxyPacket fml) {
            // Mods like Iron Chest return a custom-channel packet here; carry its bytes inside the BE update.
            CompoundTag tag = new CompoundTag();
            tag.putString("mcc$channel", fml.channel());
            tag.putByteArray("mcc$fml", fml.mcc$bytes());
            return tag;
        }
        var message = legacyconnector.v1_7_10.cpw.mods.fml.common.network.simpleimpl.SimpleNetworkWrapper.mcc$payloadOf(p);
        if (message != null) {
            // wrapper.getPacketFrom(message) (OpenModularTurrets' turret bases, Minechem's decomposer): the channel message goes along and the
            // channel's client handler runs it, as FML handled that packet; it has no legacy wire format of its own
            CompoundTag tag = new CompoundTag();
            tag.putString("mcc$channel", message.channel());
            tag.putInt("mcc$msgId", message.discriminator());
            tag.putByteArray("mcc$msg", message.data());
            return tag;
        }
        if (p != null) {
            // A mod's own Packet subclass (1.4.7 RedPower's Packet211TileDesc, registered with Packet.addIdClassMapping): its legacy wire format
            // (id byte, data) goes along and the client rebuilds it and runs its processPacket, which finds this tile by coordinates.
            try {
                java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
                legacyconnector.v1_7_10.net.minecraft.network.Packet.writePacket(p, new java.io.DataOutputStream(bytes));
                CompoundTag tag = new CompoundTag();
                tag.putByteArray("mcc$wire", bytes.toByteArray());
                return tag;
            } catch (java.io.IOException | RuntimeException | LinkageError e) {
                logNbtFailure("describing", e);
            }
        }
        if (p == null && org.kylebeep.legacyconnector.v1_6_4.bridge.SingleWorldTiles.needs(te)) {
            try {
                CompoundTag tag = new CompoundTag();
                tag.put("mcc$oneWorld", written(te));
                return tag;
            } catch (RuntimeException | LinkageError e) {
                logNbtFailure("describing", e);
            }
        }
        return null;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        BlockEntity shown = org.kylebeep.legacyconnector.v1_7_10.bridge.GuestTiles1710.shown(this);
        if (shown != this) return shown.getUpdatePacket();
        CompoundTag tag = descriptionTag();
        return tag == null ? null : ClientboundBlockEntityDataPacket.create(this, (be, reg) -> tag);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = descriptionTag();
        return tag == null ? new CompoundTag() : tag;
    }

    @Override
    public void onDataPacket(Connection net, ClientboundBlockEntityDataPacket pkt, HolderLookup.Provider registries) {
        deliver(pkt.getTag());
        // 1.7.10 drew a chunk after it had read every packet of the frame. Here a block may be drawn between its change and its tile entity's first data.
        if (describedFirst && !ownPacket(pkt.getTag())) {
            describedFirst = false;
            remeshAfterDescription();
        }
    }

    /** Client: the tile entity is new and has no data from the server yet. */
    private boolean describedFirst = true;

    @Override
    public void handleUpdateTag(CompoundTag tag, HolderLookup.Provider registries) {
        if (!tag.isEmpty()) deliver(tag);
    }

    private static final java.util.concurrent.atomic.AtomicInteger DELIVERY_FAILURES = new java.util.concurrent.atomic.AtomicInteger();

    private CompoundTag pendingDescription;
    private static boolean listeningForDescriptions;

    /** Chunk tags precede publication of a new client chunk. Deliver them as soon as it is published, before the next network packet. */
    private static void listenForDescriptions() {
        if (listeningForDescriptions) return;
        listeningForDescriptions = true;
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.level.ChunkEvent.Load event) -> {
            if (!event.getLevel().isClientSide() || !(event.getChunk() instanceof net.minecraft.world.level.chunk.LevelChunk chunk)) return;
            for (BlockEntity be : new java.util.ArrayList<>(chunk.getBlockEntities().values())) {
                if (be instanceof LegacyBlockEntity host) host.deliverPendingDescription();
            }
        });
    }

    private void deliverPendingDescription() {
        if (pendingDescription == null || level == null || isRemoved() || level.getBlockEntity(worldPosition) != this) return;
        CompoundTag tag = pendingDescription;
        pendingDescription = null;
        deliver(tag);
    }

    /** Client: which of the packets are drawn at once (a client class, made there only). */
    private Object remeshLimit;

    /**
     * 1.4.7 handlers of a description packet ended with {@code markBlockForRenderUpdate}, so the block is drawn again with what the packet changed (a copy block that now
     * shows the block it stands for). The packet here is handled by the mod's own code, so the chunk section is rebuilt for it. A 1.2.5 handler need not have asked for
     * it: the single world had drawn the block when the mod changed it (RedPower's covers on a tube).
     */
    private void remeshAfterDescription() {
        if (level == null || !level.isClientSide) return;
        if (remeshLimit == null) remeshLimit = new org.kylebeep.legacyconnector.core.client.DescriptionRemesh.Limit();
        org.kylebeep.legacyconnector.core.client.DescriptionRemesh.after(this, (org.kylebeep.legacyconnector.core.client.DescriptionRemesh.Limit) remeshLimit);
    }

    /**
     * Whether the client's chunk of this place is not in its world yet: a new chunk's tile entity data is read before the chunk is stored. 1.7.10 sent the
     * data after the chunk, so a mod's {@code onDataPacket} found the blocks around it; here it read air (a gate that takes the look of the fences beside
     * it kept its own after every world load, #667). A render copy of the block ({@code virtual}) has no chunk and gets its data at once.
     */
    static boolean beforeItsChunk(boolean client, boolean virtual, net.minecraft.world.level.chunk.ChunkSource chunks, BlockPos pos) {
        return client && !virtual && chunks != null && !chunks.hasChunk(pos.getX() >> 4, pos.getZ() >> 4);
    }

    private boolean beforeItsChunk() {
        return level != null && beforeItsChunk(level.isClientSide, org.kylebeep.legacyconnector.core.VirtualLevels.isVirtual(level), level.getChunkSource(), worldPosition);
    }

    private void deliver(CompoundTag tag) {
        if (tag.contains("mcc$oneWorld")) {
            deliverOneWorld(tag);
            return;
        }
        if (ownPacket(tag) ? level != null && level.isClientSide && level.getBlockEntity(worldPosition) != this : beforeItsChunk()) {
            // An executor task can run after newer custom-channel updates and overwrite them with this older chunk snapshot.
            pendingDescription = tag.copy();
            listenForDescriptions();
            return;
        }
        // Some blocks create their tile only from a placement callback, so the client has none. A mod's own packet handler may create it from what the
        // packet says (Railcraft's tracks: a stand-in made with the default constructor has no track and the handler fails on it), so the packet goes
        // to the handler first; only when that left the block without a tile entity is one made and the packet delivered again.
        if (tag.contains("mcc$tileId") && legacy() == null) {
            boolean ownHandler = ownPacket(tag);
            if (ownHandler) {
                deliverPayload(tag);
                if (isRemoved() || legacy() != null) return;
            }
            TileEntity created = TileEntityBridge.create(tag.getString("mcc$tileId"));
            if (created == null) return;
            replaceLegacy(created);
        }
        deliverPayload(tag);
    }

    /** A description that is a mod's own packet (custom channel, channel message or legacy wire), handled by the mod's code, not readFromNBT. */
    private static boolean ownPacket(CompoundTag tag) {
        return tag.contains("mcc$fml") || tag.contains("mcc$wire") || tag.contains("mcc$msg");
    }

    private void deliverPayload(CompoundTag tag) {
        if (tag.contains("mcc$msg")) {
            if (org.kylebeep.legacyconnector.core.VirtualLevels.isVirtual(level)) return;
            legacy(); // the message's handler finds the tile by coordinates
            org.kylebeep.legacyconnector.v1_7_10.bridge.NetworkBridge.deliverToClient(tag.getString("mcc$channel"), tag.getInt("mcc$msgId"), tag.getByteArray("mcc$msg"));
            remeshAfterDescription();
            return;
        }
        if (tag.contains("mcc$fml")) {
            // The mod's handler finds its tile entity in the client's world by coordinates: for a copy of this block in a moving
            // contraption's render world they are contraption-local and would hit an unrelated block of the real world.
            if (org.kylebeep.legacyconnector.core.VirtualLevels.isVirtual(level)) return;
            org.kylebeep.legacyconnector.v1_7_10.bridge.FmlChannelBridge.deliver(tag.getString("mcc$channel"), tag.getByteArray("mcc$fml"),
                    legacyconnector.v1_7_10.cpw.mods.fml.relauncher.Side.CLIENT, legacyconnector.v1_7_10.net.minecraft.client.network.NetHandlerPlayClient.INSTANCE);
            // a block drawn from its tile (a mod's track, whose texture the tile names) was meshed before the packet said what it is
            remeshAfterDescription();
            return;
        }
        if (tag.contains("mcc$wire")) {
            if (org.kylebeep.legacyconnector.core.VirtualLevels.isVirtual(level)) return;
            legacy(); // the mod's packet finds the tile by coordinates: it must exist in the client's world
            try {
                var packet = legacyconnector.v1_6_4.forward.Packets164.readPacket(null, new java.io.DataInputStream(new java.io.ByteArrayInputStream(tag.getByteArray("mcc$wire"))),
                        false, null);
                if (packet != null) packet.processPacket(legacyconnector.v1_7_10.net.minecraft.client.network.NetHandlerPlayClient.INSTANCE);
                remeshAfterDescription();
            } catch (java.io.IOException | RuntimeException | LinkageError e) {
                if (DELIVERY_FAILURES.incrementAndGet() <= 10) {
                    org.slf4j.LoggerFactory.getLogger("LegacyConnector/TileEntities").warn("{} failed to handle its description packet", getClass().getName(), e);
                }
            }
            return;
        }
        TileEntity te = legacy();
        if (te == null) return;
        if (tag.contains("mcc$line0")) {
            // a mod's own sign: the lines of the game's sign packet, unless the sign is not to be changed (NetHandlerPlayClient.handleUpdateSign)
            if (te instanceof legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntitySign sign && sign.getIsEditable()) {
                for (int i = 0; i < 4; i++) sign.signText[i] = tag.getString("mcc$line" + i);
                sign.markDirty();
            }
            return;
        }
        if (tag.contains("mcc$s35")) {
            // a mod's own tile update packet (DragonAPI's sync of changed keys): rebuilt and handed to the tile as the mod sent it
            try {
                S35PacketUpdateTileEntity packet = S35PacketUpdateTileEntity.mcc$readSubclass(tag, te.getClass().getClassLoader(),
                        worldPosition.getX(), worldPosition.getY(), worldPosition.getZ());
                if (packet != null) te.onDataPacket(NetworkManager.MCC_DUMMY, packet);
            } catch (java.io.IOException | RuntimeException | LinkageError e) {
                if (DELIVERY_FAILURES.incrementAndGet() <= 10) {
                    org.slf4j.LoggerFactory.getLogger("LegacyConnector/TileEntities").warn("{} failed to handle its update packet", te.getClass().getName(), e);
                }
            }
            return;
        }
        int type = tag.getInt("mcc$type");
        CompoundTag copy = tag.copy();
        copy.remove("mcc$type");
        copy.remove("mcc$tileId");
        boolean legacy164 = copy.getBoolean("mcc$164");
        copy.remove("mcc$164");
        try {
            if (te.mcc$loadsPacket(type)) { // the kinds of the game: the client itself reads them back
                te.readFromNBT(new NBTTagCompound(copy));
                return;
            }
            if (legacy164 && org.kylebeep.legacyconnector.v1_6_4.bridge.Tiles164.deliver(te, worldPosition.getX(), worldPosition.getY(),
                    worldPosition.getZ(), type, new NBTTagCompound(copy))) {
                return;
            }
            te.onDataPacket(NetworkManager.MCC_DUMMY, new S35PacketUpdateTileEntity(worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), type,
                    new NBTTagCompound(copy)));
        } catch (RuntimeException | LinkageError e) {
            // A mod's packet handler throwing must not disconnect the player ("Network Protocol Error").
            if (DELIVERY_FAILURES.incrementAndGet() <= 10) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/TileEntities").warn("{} failed to handle its update packet", te.getClass().getName(), e);
            }
        }
    }
}
