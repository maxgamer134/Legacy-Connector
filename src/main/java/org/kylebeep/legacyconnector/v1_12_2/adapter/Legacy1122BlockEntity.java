package org.kylebeep.legacyconnector.v1_12_2.adapter;

import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_12_2.net.minecraft.util.ITickable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.TileEntityBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Modern block entity hosting a 1.12.2 tile entity; the legacy NBT is stored verbatim under "legacy". */
public class Legacy1122BlockEntity extends net.minecraft.world.level.block.entity.BlockEntity
        implements org.kylebeep.legacyconnector.core.perf.StaticTickers.Host, org.kylebeep.legacyconnector.core.LeftHost,
        org.kylebeep.legacyconnector.core.GuestDispenser.Host, org.kylebeep.legacyconnector.core.crossversion.Hybrid.Outer,
        org.kylebeep.legacyconnector.core.BlockEntityJoins.HostsOnLoad, org.kylebeep.legacyconnector.core.UnchangedChunkSaves.Tile, org.kylebeep.legacyconnector.core.degraded.GapSubject {
    @Override
    public Object gapSubject() {
        return mcc$legacyIfPresent();
    }

    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/TileEntities");
    private TileEntity legacy;
    /**
     * Another version's tile entity this block's own code made (a carrier came back from {@code createTileEntity}: the add-on's tile extends a
     * 1.7.10 mod's), run by its own version ({@link org.kylebeep.legacyconnector.core.crossversion.Hybrid.Hosted}); saved under "hosted".
     */
    private org.kylebeep.legacyconnector.core.crossversion.Hybrid.Hosted hosted;
    private CompoundTag hostedPending;

    @Override
    public org.kylebeep.legacyconnector.core.crossversion.Hybrid.Hosted mcc$hosted() {
        return hosted;
    }

    /** The tile is a carrier of another version's hybrid tile: that version hosts the tile here, with the saved data if there is some. */
    private void adoptHybrid() {
        if (hosted != null || !(legacy instanceof org.kylebeep.legacyconnector.core.crossversion.Hybrid.View view)) return;
        hosted = org.kylebeep.legacyconnector.core.crossversion.CrossVersion.hostTile(this, view.mcc$hybrid());
        if (hosted != null && hostedPending != null) {
            try {
                hosted.load(hostedPending, registries());
            } catch (RuntimeException | LinkageError e) {
                LOG.warn("Hosted tile entity {} at {} failed to read its data: {}", view.mcc$hybrid().getClass().getName(), worldPosition, e.toString());
            }
            hostedPending = null;
        }
    }

    private HolderLookup.Provider registries() {
        return level != null ? level.registryAccess() : net.minecraft.core.RegistryAccess.EMPTY;
    }
    private CompoundTag pending;
    /** The turns of the structures this block entity was placed with, for a tile entity not made yet ({@code TileTurns1122}). */
    private String turns;

    /** A structure of the game placed this block entity turned, and has loaded its data: the tile entity turns now, or when it is made. */
    public void mcc$turned(net.minecraft.world.level.block.Mirror mirror, net.minecraft.world.level.block.Rotation rotation) {
        turns = org.kylebeep.legacyconnector.v1_12_2.bridge.TileTurns1122.add(turns, mirror, rotation);
        if (legacy() != null) turnTile();
    }

    private void turnTile() {
        String now = turns;
        turns = null;
        org.kylebeep.legacyconnector.v1_12_2.bridge.TileTurns1122.apply(legacy, now);
    }
    private boolean failed;
    /** The chunk unloads: 1.12.2 told the tile entity only {@code onChunkUnload}, {@code invalidate} meant that it left the world for good. */
    private boolean chunkUnloading;

    public Legacy1122BlockEntity(BlockPos pos, BlockState state) {
        super(TileEntityBridge1122.type(), pos, state);
    }

    /**
     * The legacy state of the {@code World.setBlockState} that is placing a block right now. A modern state keeps only the block's meta, but 1.12 asked
     * the tile entity of the block for the full state (a colour property that is not part of the meta: Colored Redstone's dust is told its colour that way).
     */
    private static final ThreadLocal<IBlockState> PLACING = new ThreadLocal<>();
    private IBlockState placedState;

    public static void mcc$placing(IBlockState state) {
        if (state == null) PLACING.remove();
        else PLACING.set(state);
    }

    /** The state being placed if it is one of {@code block}, else null. */
    public static IBlockState mcc$placingOf(legacyconnector.v1_12_2.net.minecraft.block.Block block) {
        IBlockState s = PLACING.get();
        return s != null && s.getBlock() == block ? s : null;
    }

    /** Called when the block creates this entity: takes over the state being placed, if it is a state of this entity's block. */
    public void mcc$adoptPlacing() {
        IBlockState s = PLACING.get();
        if (s != null && s.getBlock() == StatesBridge1122.legacyBlock(getBlockState())) placedState = s;
    }

    private static final java.util.Set<String> MISSING_REPORTED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /**
     * What stands at {@code p} in a server's chunk, for another thread (a mod that draws from the server's world): only a tile entity that is there. Made
     * here it would be a second one beside the one the server makes, or a half-built one; waiting block entities stay the server's too.
     */
    public static TileEntity mcc$seenFromElsewhere(net.minecraft.world.level.chunk.LevelChunk chunk, BlockPos p) {
        return chunk != null && chunk.getBlockEntities().get(p) instanceof Legacy1122BlockEntity host && !host.isRemoved() ? host.legacy : null;
    }

    /**
     * 1.12.2's {@code Chunk.setBlockState} told a placed block's tile entity about its block once the block stood in the world. Something that asked
     * the tile for its state before that may have left air in the tile's own cache, which only this call clears (a wall gate of RedstoneControl
     * kept its ports in the first orientation).
     *
     * @param make whether a tile entity that was not asked for yet is made now, as 1.12.2 made it with the block
     */
    public void mcc$toldItsBlock(boolean make) {
        TileEntity te = make ? legacy() : legacy;
        if (te == null) return;
        try {
            te.updateContainingBlockInfo();
        } catch (RuntimeException | LinkageError e) {
            org.kylebeep.legacyconnector.core.degraded.LegacyCall.failed("updateContainingBlockInfo", te, e, null);
        }
    }

    /** The legacy tile entity if it has been created. */
    public TileEntity mcc$legacyIfPresent() {
        return legacy;
    }

    /** The legacy tile entity, created on first use (its creation may need the world). */
    public TileEntity legacy() {
        if (arrivesWith != null && arrivesWith.loaded) {
            arrivesWith = null;
            try {
                if (legacy != null) legacy.validate();
            } catch (RuntimeException | LinkageError e) {
                LOG.warn("Legacy tile entity {} failed in validate: {}", legacy.getClass().getName(), e.toString());
            }
        }
        if (legacy == null && !failed && !creating && level != null) {
            create(WorldBridge1122.wrap(level));
            tellLoaded(legacy);
        }
        return legacy;
    }

    /**
     * The tile entity of a block a legacy generator has just placed in a chunk still being generated (no level yet), made with the
     * generator's world: generators fill it right away (Techguns' structure spawners get their mobs and limits, dungeon chests their loot),
     * as 1.12 made it on the spot. It moves to the real level when the chunk is finished ({@link #setLevel}).
     */
    public TileEntity mcc$legacyForGeneration(legacyconnector.v1_12_2.net.minecraft.world.World world) {
        if (level != null) return legacy();
        if (legacy == null && !failed && !creating && world != null) create(world);
        return legacy;
    }

    /**
     * Whether a block's change from {@code old} to {@code now} takes the tile entity away. Forge's chunks asked {@code shouldRefresh} at every state change,
     * also one of the same block, on both sides. Within one block the tile is only replaced by one of another kind (another class, none, or made with other
     * values for the state, {@code TileKinds}): where the block would make the same again, the old game's new tile got its state back from a description
     * packet, which a mod may not send here.
     */
    static boolean replaces(TileEntity tile, legacyconnector.v1_12_2.net.minecraft.world.World world, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos,
            IBlockState old, IBlockState now) {
        if (old == now || !tile.shouldRefresh(world, pos, old, now)) return false;
        var block = now.getBlock();
        if (old.getBlock() != block) return true;
        if (!block.hasTileEntity(now)) return true;
        TileEntity next = tried(block, world, pos, now);
        if (next == null || next.getClass() != tile.getClass()) return true;
        return block.hasTileEntity(old) && org.kylebeep.legacyconnector.util.TileKinds.differ(() -> tried(block, world, pos, old), () -> tried(block, world, pos, now), TileEntity.class);
    }

    /**
     * A tile entity made only to be looked at. It gets its world and place like every one the old chunk made: a mod whose constructor hands the tile to its own
     * scheduler asks the world there whether the tile still stands, and without a world that task failed at every tick and held up the ones after it.
     */
    private static TileEntity tried(legacyconnector.v1_12_2.net.minecraft.block.Block block, legacyconnector.v1_12_2.net.minecraft.world.World world,
            legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, IBlockState state) {
        TileEntity tile = block.createTileEntity(world, state);
        if (tile == null || world == null) return tile;
        tile.setWorld(world);
        tile.setPos(pos);
        return tile;
    }

    /** The same legacy block got another state: its tile entity goes when that state has another kind, and the new one is made at once, as in 1.12. */
    private void refreshFor(BlockState before, BlockState after, legacyconnector.v1_12_2.net.minecraft.world.World world) {
        if (legacy == null || hosted != null || world == null || before == after) return;
        var block = StatesBridge1122.legacyBlock(after);
        if (block == null || block != StatesBridge1122.legacyBlock(before)) return;
        boolean refresh;
        try {
            IBlockState placing = mcc$placingOf(block);
            refresh = replaces(legacy, world, legacy.getPos(), StatesBridge1122.toLegacy(before),
                    placing != null ? placing : StatesBridge1122.toLegacy(after));
        } catch (RuntimeException | LinkageError e) {
            org.kylebeep.legacyconnector.core.degraded.LegacyCall.failed("shouldRefresh", legacy, e, null);
            return;
        }
        if (!refresh) return;
        try {
            invalidate(legacy);
        } catch (RuntimeException | LinkageError e) {
            // replaced regardless
        }
        org.kylebeep.legacyconnector.v1_12_2.bridge.DataFix1122.forget(this);
        unknown = lent = null;
        legacy = null;
        failed = false;
        pending = null;
        mcc$adoptPlacing();
        mcc$legacyForGeneration(world);
        org.kylebeep.legacyconnector.core.NeighbourUpdates.changed(this);
        tickerMayChange();
    }

    /** The state changed under a kept tile entity: 1.12 called updateContainingBlockInfo for that too. */
    @Override
    @SuppressWarnings("deprecation")
    public void setBlockState(net.minecraft.world.level.block.state.BlockState state) {
        mcc$setBlockState(state, level == null ? null : WorldBridge1122.wrap(level));
    }

    /** As {@link #setBlockState}, in the world of a generator: an unfinished chunk tells its block entities nothing. */
    @SuppressWarnings("deprecation")
    public void mcc$setBlockState(BlockState state, legacyconnector.v1_12_2.net.minecraft.world.World world) {
        BlockState before = getBlockState();
        super.setBlockState(state);
        refreshFor(before, state, world);
        if (legacy == null) return;
        try {
            legacy.updateContainingBlockInfo();
        } catch (RuntimeException | LinkageError e) {
            org.kylebeep.legacyconnector.core.degraded.LegacyCall.failed("updateContainingBlockInfo", legacy, e, null);
        }
    }

    @Override
    public void setLevel(net.minecraft.world.level.Level level) {
        if (this.level != null && this.level != level) CLIENT_HOSTS.remove(this.level, this);
        super.setLevel(level);
        if (level != null && level.isClientSide) CLIENT_HOSTS.add(level, this);
        if (legacy != null) legacy.setWorld(WorldBridge1122.wrap(level));
        if (hosted != null) hosted.setLevel(level);
    }

    /**
     * Set while {@link #create} runs. A tile entity's readFromNBT may ask a neighbour, whose own creation asks back (IC2's Matter
     * Fabricators read their redstone input while loading): in 1.12 a tile entity being read was not in its chunk yet, so the neighbour
     * found none there; here it gets null too instead of starting a second creation, which recursed until the stack overflowed.
     */
    private boolean creating;

    /** Beside the data of the game's own tile entity: those of a mod that is not here, which the game's has read. Not in 1.12.2, where they were lost. */
    private static final String UNKNOWN = "mcc$unknown";
    private CompoundTag unknown;
    /**
     * What the game's tile entity took over of them. Where it has something else now, somebody used it, and the mod gets that; all the rest goes back as it
     * was. So nothing is there twice, and nothing the game's could not show is lost.
     */
    private static final String LENT = "mcc$lent";
    private CompoundTag lent;
    /** Stacks that were put in while the mod was away and have no place in its data. */
    private net.minecraft.nbt.ListTag left;
    private static final String VERSIONS = legacyconnector.v1_12_2.net.minecraftforge.common.util.CompoundDataFixer.VERSIONS;
    /** The versions of the mods' data fixes that came with {@link #pending}. */
    private CompoundTag versions;

    private void setAside(legacyconnector.v1_12_2.net.minecraft.block.Block block) {
        if (block == null || block.mcc$vanilla == null || !TileEntityBridge1122.nobodys(pending)) return;
        unknown = pending.copy();
        if (versions != null) org.kylebeep.legacyconnector.v1_12_2.bridge.DataFix1122.setAside(unknown, versions);
        lent = TileEntityBridge1122.saved(legacy);
    }

    /** The data set aside, when their mod is here again, with what the game's tile entity, saved as {@code own}, has by now; else null. */
    private CompoundTag back(CompoundTag own) {
        if (unknown == null || lent == null || TileEntityBridge1122.nobodys(unknown)) return null;
        var back = org.kylebeep.legacyconnector.core.data.LentTile.back(own, lent, unknown);
        if (back == null) {
            org.kylebeep.legacyconnector.core.data.LentDrops.staysAway(unknown, worldPosition);
            return null;
        }
        left = org.kylebeep.legacyconnector.core.data.LentDrops.of(back, unknown, worldPosition);
        unknown = lent = null;
        return back.data();
    }

    private void leftSoon() {
        org.kylebeep.legacyconnector.core.data.LentDrops.soon(this, () -> {
            var stacks = left;
            left = null;
            org.kylebeep.legacyconnector.core.data.LentDrops.drop(level, worldPosition, stacks, Legacy1122BlockEntity::stack);
            setChanged();
        });
    }

    private static net.minecraft.world.item.ItemStack stack(CompoundTag saved) {
        return org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.toModern(new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(new NBTTagCompound(saved)));
    }

    /** The game's block this stands in goes: what its mod would still get is dropped with the rest. */
    public void mcc$dropKept() {
        var stacks = left;
        CompoundTag away = unknown, shown = lent;
        left = null;
        unknown = lent = null;
        org.kylebeep.legacyconnector.core.data.LentDrops.broken(level, worldPosition, stacks, away, shown, Legacy1122BlockEntity::stack);
    }

    private void create(legacyconnector.v1_12_2.net.minecraft.world.World world) {
        creating = true;
        try {
            try {
                var block = StatesBridge1122.legacyBlock(getBlockState());
                var state = StatesBridge1122.toLegacy(getBlockState());
                boolean fresh = pending == null;
                if (pending != null) {
                    legacy = TileEntityBridge1122.createAndLoad(block, world, state, new NBTTagCompound(pending));
                    // nothing made of the data (no tile for the state, no class for its id): it is kept and saved as it is
                    if (legacy != null) {
                        setAside(block);
                        pending = null;
                    }
                } else if (block != null && block.hasTileEntity(placedState != null ? placedState : state)) {
                    legacy = block.createTileEntity(world, placedState != null ? placedState : state);
                }
                placedState = null;
                if (legacy != null) {
                    bind(legacy, world);
                    turnTile();
                    adoptHybrid();
                    // 1.12's Chunk.setBlockState told a newly placed tile entity about its block (RedstoneControl's gates take their
                    // orientation there); a loaded one restores that from its data
                    if (fresh) legacy.updateContainingBlockInfo();
                }
            } catch (RuntimeException | LinkageError e) {
                failed = true;
                if (e instanceof NoClassDefFoundError missing) {
                    // a tile entity needing an absent optional mod (NTM-CE's OpenComputers cable without OpenComputers): the block stays
                    // inert, named once per missing class instead of a stack trace per placement
                    if (MISSING_REPORTED.add(String.valueOf(missing.getMessage()))) {
                        LOG.warn("Legacy tile entity at {} needs {}, which is not installed; the block stays inert", getBlockPos(), missing.getMessage());
                    }
                } else {
                    LOG.error("Legacy tile entity at {} could not be created", getBlockPos(), e);
                }
            }
        } finally {
            creating = false;
        }
    }

    @Override
    public net.minecraft.world.level.block.entity.DispenserBlockEntity mcc$dispenser(
            net.minecraft.world.level.block.entity.BlockEntityType<? extends net.minecraft.world.level.block.entity.DispenserBlockEntity> type) {
        return org.kylebeep.legacyconnector.v1_12_2.bridge.GuestTiles1122.dispenser(this, type);
    }

    /** Its reads wait for no chunk, also when a tile entity's own tick takes this one away. */
    private static void invalidate(TileEntity te) {
        org.kylebeep.legacyconnector.core.TileTickReads.without(te::invalidate);
    }

    /** {@code World.setTileEntity}: this block entity now hosts the given tile entity. */
    public void mcc$setLegacy(TileEntity te) {
        if (te == null || te == legacy) return;
        if (legacy != null) {
            try {
                invalidate(legacy);
            } catch (RuntimeException | LinkageError e) {
                // replaced regardless
            }
        }
        if (hosted != null) {
            hosted.removed();
            hosted = null;
        }
        org.kylebeep.legacyconnector.v1_12_2.bridge.DataFix1122.forget(this);
        unknown = lent = null;
        legacy = te;
        failed = false;
        pending = null;
        bind(te, level == null ? null : WorldBridge1122.wrap(level));
        adoptHybrid();
        tellLoaded(te);
        org.kylebeep.legacyconnector.core.NeighbourUpdates.changed(this);
        tickerMayChange();
    }

    /** The data of a tile entity a generator filled before the block existed (a stand-in) becomes this one's. */
    public void mcc$loadFrom(TileEntity standIn) {
        CompoundTag tag = standIn.writeToNBT(new NBTTagCompound()).mcc$modern().copy();
        tag.putInt("x", worldPosition.getX());
        tag.putInt("y", worldPosition.getY());
        tag.putInt("z", worldPosition.getZ());
        org.kylebeep.legacyconnector.v1_12_2.bridge.DataFix1122.forget(this);
        unknown = lent = null;
        if (!readInPlace(tag)) {
            legacy = null;
            failed = false;
            pending = tag;
        }
        org.kylebeep.legacyconnector.core.NeighbourUpdates.changed(this);
        tickerMayChange();
    }

    private void bind(TileEntity te, legacyconnector.v1_12_2.net.minecraft.world.World world) {
        te.mcc$host = this;
        if (world != null) te.setWorld(world);
        te.setPos(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(worldPosition.getX(), worldPosition.getY(), worldPosition.getZ()));
        // asked for while its chunk was read: many such chunks only border on the world for now, and a machine that is told it is in the world sets to work
        arrivesWith = org.kylebeep.legacyconnector.core.ArrivingChunks.readAt(level, worldPosition);
        if (arrivesWith == null) te.validate();
    }

    /** The chunk whose arrival the tile entity waits for to be told that it is in the world. */
    private net.minecraft.world.level.chunk.LevelChunk arrivesWith;

    /** What a mod put in the place of this tile entity into the table of a chunk that is being read: 1.12 kept the object and told neither of the two. */
    public void mcc$arriveWith(TileEntity te) {
        if (te == legacy) return;
        org.kylebeep.legacyconnector.v1_12_2.bridge.DataFix1122.forget(this);
        unknown = lent = null;
        legacy = te;
        failed = false;
        pending = null;
        bind(te, WorldBridge1122.wrap(level));
        arrivesWith = null;
        adoptHybrid();
    }

    /** This block entity is in the world and was told so; from then on every tile entity it takes over is told too. */
    private boolean joined;
    /** The tile entity that was told {@code onLoad} last. */
    private TileEntity told;

    /** As Forge did, at once when it joins the world ({@link org.kylebeep.legacyconnector.core.BlockEntityJoins}), not in the next tick. */
    @Override
    public void onLoad() {
        super.onLoad();
        if (left != null) leftSoon();
        joined = true;
        told = null;
        tellLoaded(legacy());
    }

    /** {@code onLoad}, once per tile entity: Forge called it for each one the world was given, also for one set in another's place later. */
    private void tellLoaded(TileEntity te) {
        if (!joined || te == null || te == told) return;
        told = te;
        try {
            te.onLoad();
        } catch (RuntimeException | LinkageError e) {
            LOG.warn("Legacy tile entity {} failed in onLoad: {}", te.getClass().getName(), e.toString());
        }
    }

    /**
     * Data for a tile entity that was told {@code onLoad} already (a structure or a command places the block, then gives it its data): 1.12 read it into
     * that tile entity. A new one in its place would leave the first behind in whatever it joined. False when there is no such tile entity.
     */
    private boolean readInPlace(CompoundTag tag) {
        TileEntity te = legacy;
        if (te == null || te != told || !joined || hosted != null) return false;
        CompoundTag data = tag.copy();
        data.putInt("x", worldPosition.getX());
        data.putInt("y", worldPosition.getY());
        data.putInt("z", worldPosition.getZ());
        try {
            te.readFromNBT(new NBTTagCompound(data));
        } catch (RuntimeException | LinkageError e) {
            LOG.warn("Legacy tile entity {} at {} failed to read its data: {}", te.getClass().getName(), worldPosition, e.toString());
        }
        return true;
    }

    /** The hosts of client levels, whose chunks cannot be walked as the server's can (see {@code World.loadedTileEntityList}). */
    private static final org.kylebeep.legacyconnector.core.HostedTiles<Legacy1122BlockEntity> CLIENT_HOSTS = new org.kylebeep.legacyconnector.core.HostedTiles<>();

    /** The legacy tile entities in the loaded chunks of a client level, on the client's own thread. */
    public static java.util.List<TileEntity> mcc$loadedOnClient(net.minecraft.world.level.Level level) {
        java.util.List<TileEntity> out = new java.util.ArrayList<>();
        for (Legacy1122BlockEntity host : CLIENT_HOSTS.hosts(level)) {
            if (!org.kylebeep.legacyconnector.core.HostedTiles.inChunk(level, host)) continue;
            TileEntity te = host.legacy();
            if (te != null) out.add(te);
        }
        return out;
    }

    @Override
    public void setRemoved() {
        joined = false;
        CLIENT_HOSTS.remove(level, this);
        if (hosted != null) hosted.removed();
        if (legacy != null && !chunkUnloading && arrivesWith == null) {
            try {
                invalidate(legacy);
            } catch (RuntimeException | LinkageError e) {
                // the block entity goes away regardless
            }
        }
        super.setRemoved();
    }

    /** Block events (addBlockEvent: chest lids, pistons) reach the legacy tile entity as 1.12's BlockContainer passed them on. */
    @Override
    public boolean triggerEvent(int id, int type) {
        TileEntity te = legacy();
        if (hosted != null && hosted.host() instanceof net.minecraft.world.level.block.entity.BlockEntity own) return own.triggerEvent(id, type);
        if (te != null) {
            try {
                if (te.receiveClientEvent(id, type)) return true;
            } catch (RuntimeException | LinkageError e) {
                LOG.warn("Legacy tile entity {} failed in receiveClientEvent: {}", te.getClass().getName(), e.toString());
            }
        }
        return super.triggerEvent(id, type);
    }

    @Override
    public void onChunkUnloaded() {
        chunkUnloading = true;
        CLIENT_HOSTS.remove(level, this);
        super.onChunkUnloaded();
        if (hosted != null) hosted.chunkUnloaded();
        TileEntity te = legacy;
        // not told when the world is closed: a quarry gives its chunk loading ticket back there, and it was gone in the next session
        if (te != null && !org.kylebeep.legacyconnector.core.Servers.closing(level)) {
            try {
                org.kylebeep.legacyconnector.core.TileTickReads.without(() -> org.kylebeep.legacyconnector.core.UnloadingChunk.leaving(te::onChunkUnload));
            } catch (RuntimeException | LinkageError e) {
                LOG.warn("Legacy tile entity {} failed in onChunkUnload: {}", te.getClass().getName(), e.toString());
            }
        }
    }

    // ------------------------------------------------------------------ perf.staticTileEntities

    /** The tile entity whose update() threw (it stops ticking, as the log says). */
    private TileEntity tickFailed;
    /** The chunk was told to drop this host's ticker. */
    private boolean tickerDropped;

    /** 1.12.2's World ticked only ITickable tile entities: any other one (or one that crashed while ticking) needs no ticker. */
    @Override
    public boolean legacyconnector$isStatic() {
        TileEntity te = legacy;
        if (hosted != null) return false; // its own version decides when it ticks
        if (te == null) return failed && pending == null; // creation failed: none will be made
        return !(te instanceof ITickable) || te == tickFailed;
    }

    /** The tile entity changed: a ticker dropped for the old one is restored (the chunk asks {@link #legacyconnector$isStatic} again). */
    private void tickerMayChange() {
        if (tickerDropped && !legacyconnector$isStatic()) {
            tickerDropped = false;
            org.kylebeep.legacyconnector.core.perf.StaticTickers.refresh(this);
        }
    }

    public void tick() {
        if (org.kylebeep.legacyconnector.core.VirtualLevels.skipTick(level)) return;
        TileEntity te = legacy();
        if (hosted != null) {
            hosted.tick();
            return;
        }
        boolean perf = org.kylebeep.legacyconnector.core.perf.Perf.STATIC_TILE_ENTITIES;
        if (perf && (te == null ? failed : !(te instanceof ITickable) || te == tickFailed)) {
            if (!tickerDropped) {
                tickerDropped = true;
                org.kylebeep.legacyconnector.core.perf.StaticTickers.refresh(this);
            }
            return;
        }
        if (te instanceof ITickable t && !te.isInvalid() && !te.mcc$untickable && !(perf && te == tickFailed)) {
            var outer = org.kylebeep.legacyconnector.core.TileTickReads.enter(this);
            try {
                // coremod hook site (no-op unless listed): World.updateEntities' tick call, which a hook may stand in for
                if (!org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesGame1122.tileTicked(t)) t.update();
            } catch (RuntimeException | LinkageError e) {
                org.kylebeep.legacyconnector.core.degraded.Ledgers.swallowed("1.12.2 tile entity tick", te, e);
                if (!failed) LOG.error("Legacy tile entity {} failed while ticking; it stops ticking", te.getClass().getName(), e);
                failed = true;
                tickFailed = te;
            } finally {
                org.kylebeep.legacyconnector.core.TileTickReads.leave(this, outer);
            }
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (hosted != null) {
            tag.put("hosted", (CompoundTag) hosted.save(registries));
            return;
        }
        if (hostedPending != null) {
            tag.put("hosted", hostedPending);
            return;
        }
        TileEntity te = legacy;
        if (left != null) tag.put(org.kylebeep.legacyconnector.core.data.LentDrops.KEY, left);
        if (te != null) {
            // a throwing writeNBT (or a tag the chunk writer rejects) must neither fail the chunk save nor wipe the tile's data: save the last good copy
            CompoundTag fresh = org.kylebeep.legacyconnector.core.NbtSaveGuard.attempt(() -> te.writeToNBT(new NBTTagCompound()).mcc$modern(),
                    te, net.minecraft.core.registries.BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(getType()), getBlockPos().toShortString());
            if (fresh != null) lastGood = fresh;
            if (lastGood != null) {
                tag.put("legacy", lastGood);
                org.kylebeep.legacyconnector.v1_12_2.bridge.DataFix1122.stamp(tag, this);
            }
            if (unknown != null) {
                tag.put(UNKNOWN, unknown);
                tag.put(LENT, lent);
            }
        } else if (pending != null) {
            tag.put("legacy", pending);
            org.kylebeep.legacyconnector.v1_12_2.bridge.DataFix1122.stamp(tag, this);
            if (turns != null) tag.putString(org.kylebeep.legacyconnector.v1_12_2.bridge.TileTurns1122.KEY, turns);
        }
    }

    /** What the client is told about this tile entity: the legacy update tag (its own idea of what the client needs). */
    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        TileEntity te = legacy();
        if (hosted != null) {
            tag.put("hosted", (CompoundTag) hosted.updateTag(registries));
            return tag;
        }
        if (te != null && !org.kylebeep.legacyconnector.v1_8_9.bridge.TileDescriptions189.describesItself(te.getClass())) {
            try {
                tag.put("legacy", te.getUpdateTag().mcc$modern());
            } catch (RuntimeException | LinkageError e) {
                LOG.warn("Legacy tile entity {} failed to build its update tag: {}", te.getClass().getName(), e.toString());
            }
        }
        return tag;
    }

    /**
     * The tile entity's own update packet when it makes one: its data and type travel in the modern block entity packet and reach its {@code onDataPacket} on
     * the client. One that answers null sends nothing, as in 1.12.2 ({@code PlayerChunkMapEntry.sendBlockEntity}); the update tag goes with the chunk only.
     * A 1.8 tile entity may answer another packet (its mod's channel): that one is sent as it is.
     */
    @Override
    @SuppressWarnings("unchecked")
    public net.minecraft.network.protocol.Packet<net.minecraft.network.protocol.game.ClientGamePacketListener> getUpdatePacket() {
        TileEntity te = legacy();
        if (te != null) {
            try {
                var description = te.mcc$getDescriptionPacket();
                if (description != null && !(description instanceof legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketUpdateTileEntity)) {
                    // the connection takes any clientbound packet, the type only names the usual listener
                    var modern = description.mcc$modern();
                    if (modern != null) return (net.minecraft.network.protocol.Packet<net.minecraft.network.protocol.game.ClientGamePacketListener>) modern;
                }
                var shown = org.kylebeep.legacyconnector.v1_12_2.bridge.GuestTiles1122.shown(this); // a client has the game's own there
                if (shown != this) return (net.minecraft.network.protocol.Packet<net.minecraft.network.protocol.game.ClientGamePacketListener>) shown.getUpdatePacket();
                if (description instanceof legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketUpdateTileEntity packet) {
                    CompoundTag tag = new CompoundTag();
                    tag.putInt("mcc$type", packet.getTileEntityType());
                    if (packet.getNbtCompound() != null) tag.put("mcc$packet", packet.getNbtCompound().mcc$modern().copy());
                    return net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.create(this, (be, reg) -> tag);
                }
            } catch (RuntimeException | LinkageError e) {
                LOG.warn("Legacy tile entity {} failed to build its update packet: {}", te.getClass().getName(), e.toString());
            }
            return null;
        }
        return net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.create(this);
    }

    private static final java.util.concurrent.atomic.AtomicInteger DELIVERY_FAILURES = new java.util.concurrent.atomic.AtomicInteger();

    @Override
    public void onDataPacket(net.minecraft.network.Connection net, net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket pkt,
            HolderLookup.Provider registries) {
        CompoundTag tag = pkt.getTag();
        if (tag.contains("hosted")) {
            handleUpdateTag(tag, registries);
            return;
        }
        if (!tag.contains("mcc$type")) {
            super.onDataPacket(net, pkt, registries);
            return;
        }
        TileEntity te = legacy();
        if (te == null) return;
        var pos = new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(worldPosition.getX(), worldPosition.getY(), worldPosition.getZ());
        NBTTagCompound data = tag.contains("mcc$packet") ? new NBTTagCompound(tag.getCompound("mcc$packet")) : null;
        try {
            te.mcc$take(legacyconnector.v1_12_2.net.minecraft.network.NetworkManager.mcc$of(net),
                    new legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketUpdateTileEntity(pos, tag.getInt("mcc$type"), data));
        } catch (RuntimeException | LinkageError e) {
            // a mod's packet handler throwing must not disconnect the player
            if (DELIVERY_FAILURES.incrementAndGet() <= 10) LOG.warn("{} failed to handle its update packet", te.getClass().getName(), e);
        }
    }

    /**
     * The chunk's tile entity tags on the client (and any update tag): 1.12 handed each to {@code TileEntity.handleUpdateTag}, which a mod overrides to
     * take the data its own packet system carries (CoFH's {@code TileCore.getUpdateTag} adds the tile packet and its {@code handleUpdateTag} applies it,
     * so Thermal Dynamics ducts showed no connections after a reload). Without an override the shim's default reads the tag, as before. The tag
     * arrives before the chunk is stored, when the client world cannot find this block entity yet and a handler that looks its tile entity up by
     * coordinates finds nothing: delivery waits until it can be found.
     */
    @Override
    public void handleUpdateTag(CompoundTag tag, HolderLookup.Provider registries) {
        if (tag.contains("hosted") && level != null) {
            if (legacy == null) legacy();
            if (hosted != null) hosted.deliver(tag.getCompound("hosted"), registries);
            return;
        }
        if (!tag.contains("legacy") || level == null) {
            super.handleUpdateTag(tag, registries);
            return;
        }
        if (legacy == null && pending == null) legacy();
        if (legacy == null) {
            super.handleUpdateTag(tag, registries);
            return;
        }
        deliverUpdateTag(tag.getCompound("legacy").copy(), 0);
    }

    private void deliverUpdateTag(CompoundTag data, int tries) {
        if (level == null || isRemoved()) return;
        if (level.isClientSide && level.getBlockEntity(worldPosition) != this && tries < 400) {
            net.minecraft.client.Minecraft.getInstance().tell(() -> deliverUpdateTag(data, tries + 1));
            return;
        }
        TileEntity te = legacy();
        if (te == null) return;
        try {
            te.handleUpdateTag(new NBTTagCompound(data));
        } catch (RuntimeException | LinkageError e) {
            if (DELIVERY_FAILURES.incrementAndGet() <= 10) LOG.warn("{} failed to handle its update tag", te.getClass().getName(), e);
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("hosted")) {
            // another version's tile this block made: its data goes back to it, or waits until the block makes it again
            if (hosted != null) hosted.load(tag.getCompound("hosted"), registries);
            else hostedPending = tag.getCompound("hosted");
            return;
        }
        // the game's own block entity stood here (a furnace of a world from before the mod): 1.12.2 saved both in one shape
        CompoundTag game = tag.contains("legacy") ? null : org.kylebeep.legacyconnector.core.GameTileData.read(this, tag, registries,
                stack -> org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.view(stack).writeToNBT(new NBTTagCompound()).mcc$modern());
        CompoundTag own = game != null ? game : org.kylebeep.legacyconnector.core.data.TileFields.of(tag, legacy != null);
        unknown = tag.contains(UNKNOWN) ? tag.getCompound(UNKNOWN) : null;
        lent = tag.contains(LENT) ? tag.getCompound(LENT) : null;
        left = org.kylebeep.legacyconnector.core.data.LentDrops.read(tag);
        if (own != null) {
            CompoundTag back = back(own), holder = back == null ? tag : back; // those set aside have their versions in them
            if (back != null) {
                own = back.copy();
                own.remove(VERSIONS);
            }
            if (left != null) leftSoon();
            versions = new CompoundTag();
            if (holder.contains(VERSIONS)) versions.put(VERSIONS, holder.getCompound(VERSIONS));
            // the layer's own saves get mods' data fixes, as the original's chunk loading ran them (not the client's copy of the data)
            pending = !tag.contains("legacy") || level != null && level.isClientSide ? own : org.kylebeep.legacyconnector.v1_12_2.bridge.DataFix1122.tile(own, holder, this);
            // Saved at another position (Create contraptions and Sable/Create Aeronautics sub-levels load a moved block's tag into a new
            // block entity, fixing only the modern x/y/z): readFromNBT must see where the tile entity is now.
            if (pending.contains("x") && (pending.getInt("x") != worldPosition.getX() || pending.getInt("y") != worldPosition.getY()
                    || pending.getInt("z") != worldPosition.getZ())) {
                pending = pending.copy();
                pending.putInt("x", worldPosition.getX());
                pending.putInt("y", worldPosition.getY());
                pending.putInt("z", worldPosition.getZ());
            }
            lastGood = pending;
            if (!tag.contains("legacy")) org.kylebeep.legacyconnector.v1_12_2.bridge.DataFix1122.forget(this);
            String kept = tag.getString(org.kylebeep.legacyconnector.v1_12_2.bridge.TileTurns1122.KEY);
            turns = kept.isEmpty() ? null : kept;
            if (readInPlace(pending)) {
                pending = null;
                turnTile();
                return;
            }
            legacy = null;
            failed = false;
        }
    }

    /** The legacy NBT of the last successful save or load (see NbtSaveGuard). */
    private CompoundTag lastGood;
}
