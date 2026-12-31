package org.kylebeep.legacyconnector.v1_16_5.migrate;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BiPredicate;
import java.util.function.Predicate;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.network.protocol.game.ClientboundContainerSetDataPacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.CollisionGetter;
import net.minecraft.world.level.EntityGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Forward stage A1, level, server level and server player API that 1.17 removed or reshaped ({@code forward/1.16.5/mc-calls.tsv}, batch "wide
 * rows"): the block entity lists of the level, collision streams, the biome search and name, the container sync of a server player.
 */
public final class Level1165 {
    private Level1165() {
    }

    /** {@code level.getLogicalHeight()}: 1.16 asked the dimension type the same. */
    public static int logicalHeight(net.minecraft.world.level.LevelReader level) {
        return level.dimensionType().logicalHeight();
    }

    /**
     * {@code level.blockEntityList} (1.16: every block entity of the loaded chunks; 1.17 keeps them only in their chunks). A snapshot of them; a block
     * entity a mod adds to it is added to the level ({@link BlockEntityList}), removing one from it leaves the level as it is.
     */
    public static List<BlockEntity> blockEntityList(Level level) {
        BlockEntityList out = new BlockEntityList(level);
        for (LevelChunk chunk : loadedChunks(level)) out.snapshot(chunk.getBlockEntities().values());
        return out;
    }

    /**
     * {@code level.blockEntitiesToUnload} (1.16 {@code tileEntitiesToBeRemoved}): 1.16's {@code unload(chunk)} put the chunk's block entities there and
     * the next block entity tick told each that its chunk unloaded ({@code onChunkUnloaded}) and stopped ticking it. 1.17+ does that in the chunk's own
     * unload ({@code clearAllBlockEntities}), which a level subclass overriding {@code unload} without calling it skips; an add here does it at once
     * ({@code onChunkUnloaded}, then as {@link BlockEntity1165#leaveWithChunk} says). The set itself stays empty, as 1.16's was after that tick.
     */
    public static Set<BlockEntity> blockEntitiesToUnload(Level level) {
        return UNLOAD_QUEUE;
    }

    private static final Set<BlockEntity> UNLOAD_QUEUE = new java.util.AbstractSet<>() {
        @Override
        public boolean add(BlockEntity be) {
            if (be == null || be.isRemoved()) return false;
            be.onChunkUnloaded();
            BlockEntity1165.leaveWithChunk(be, BlockEntity::setRemoved);
            return true;
        }

        @Override
        public java.util.Iterator<BlockEntity> iterator() {
            return java.util.Collections.emptyIterator();
        }

        @Override
        public int size() {
            return 0;
        }
    };

    /**
     * 1.16's level lists of block entities, as 1.21.1 answers them: a copy of the loaded chunks' block entities. In 1.16 a block entity in these lists
     * was in the level and ticked ({@code addBlockEntity} put it there); an add here gives it to the level ({@code placer}). Removing one from
     * {@code blockEntityList} left the level as it was in 1.16 too (the chunk kept it and {@code tickableTileEntities} kept ticking it), so that list has
     * no remover; removing one from {@code tickableBlockEntities} stopped its ticking, which that list's remover does ({@link #stopTicking}). Every
     * change goes through {@link #add(int, BlockEntity)}, {@link #set} and {@link #remove(int)} (an {@link java.util.AbstractList}: iterators,
     * {@code removeIf}, {@code clear} and sublists use them).
     */
    static final class BlockEntityList extends java.util.AbstractList<BlockEntity> implements java.util.RandomAccess {
        private final List<BlockEntity> entries = new ArrayList<>();
        private final transient java.util.function.Consumer<BlockEntity> placer;
        private final transient java.util.function.Consumer<BlockEntity> remover;

        BlockEntityList(Level level) {
            this(be -> place(level, be), be -> {});
        }

        BlockEntityList(java.util.function.Consumer<BlockEntity> placer, java.util.function.Consumer<BlockEntity> remover) {
            this.placer = placer;
            this.remover = remover;
        }

        /** The level's own block entities, copied in without being placed again. */
        void snapshot(java.util.Collection<BlockEntity> blockEntities) {
            entries.addAll(blockEntities);
        }

        private static void place(Level level, BlockEntity be) {
            if (level == null || be.isRemoved()) return;
            BlockPos pos = be.getBlockPos();
            if (!level.isLoaded(pos) || level.getBlockEntity(pos) == be) return;
            level.setBlockEntity(be);
        }

        @Override
        public BlockEntity get(int index) {
            return entries.get(index);
        }

        @Override
        public int size() {
            return entries.size();
        }

        @Override
        public void add(int index, BlockEntity be) {
            if (be != null) placer.accept(be);
            entries.add(index, be);
            modCount++;
        }

        @Override
        public BlockEntity set(int index, BlockEntity be) {
            BlockEntity old = entries.set(index, be);
            if (old != null && old != be) remover.accept(old);
            if (be != null && old != be) placer.accept(be);
            return old;
        }

        @Override
        public BlockEntity remove(int index) {
            BlockEntity old = entries.remove(index);
            modCount++;
            if (old != null) remover.accept(old);
            return old;
        }
    }

    /** Block entities whose ticking a mod stopped by taking them out of {@code tickableBlockEntities}; placing one again ends it. */
    private static final Set<BlockEntity> STOPPED = java.util.Collections.newSetFromMap(java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>()));

    /**
     * Removing a block entity from 1.16's {@code tickableTileEntities}: it stayed in its chunk and in {@code loadedTileEntityList} but was not ticked
     * again until it was added back ({@code addBlockEntity}, {@code setTileEntity}, a reload of its chunk). 1.21.1 ticks through the chunk's tickers:
     * the chunk drops the ticker at its position, and {@link #tickerAllowed} keeps a block state change from giving it a new one, which 1.21.1 does
     * ({@code LevelChunk.setBlockState} calls {@code updateBlockEntityTicker}) and 1.16 did not.
     */
    static void stopTicking(BlockEntity be) {
        Level level = be.getLevel();
        if (level == null || be.isRemoved()) return;
        BlockPos pos = be.getBlockPos();
        if (!level.isLoaded(pos) || level.getBlockEntity(pos) != be) return;
        STOPPED.add(be);
        LevelChunk chunk = level.getChunkAt(pos);
        ((org.kylebeep.legacyconnector.mixin.LevelChunkTickerAccess) chunk).legacyconnector$removeBlockEntityTicker(pos);
    }

    /** An add to {@code tickableBlockEntities}: the block entity ticks again (placed in the level if it is not there). */
    static void resumeTicking(Level level, BlockEntity be) {
        boolean stopped = STOPPED.remove(be);
        BlockPos pos = be.getBlockPos();
        if (stopped && level != null && !be.isRemoved() && level.isLoaded(pos) && level.getBlockEntity(pos) == be) {
            level.getChunkAt(pos).updateBlockEntityTicker(be);
        } else {
            BlockEntityList.place(level, be);
        }
    }

    /** {@code LevelChunk.addAndRegisterBlockEntity} (1.16 {@code setTileEntity}): a block entity placed again ticks again. */
    public static void placed(BlockEntity be) {
        if (!STOPPED.isEmpty()) STOPPED.remove(be);
    }

    /** Whether the chunk may give this block entity a ticker: not while a mod has stopped its ticking (see {@link #stopTicking}). */
    public static boolean tickerAllowed(BlockEntity be) {
        return STOPPED.isEmpty() || !STOPPED.contains(be);
    }

    /** {@code level.tickableBlockEntities}: the loaded block entities whose block gives them a ticker (1.16: {@code ITickableTileEntity}); see {@link BlockEntityList}. */
    public static List<BlockEntity> tickableBlockEntities(Level level) {
        BlockEntityList out = new BlockEntityList(be -> resumeTicking(level, be), Level1165::stopTicking);
        for (BlockEntity be : blockEntityList(level)) {
            BlockState state = be.getBlockState();
            if (!tickerAllowed(be)) continue;
            var fromBlock = state.getBlock() instanceof net.minecraft.world.level.block.EntityBlock eb ? eb.getTicker(level, state, be.getType()) : null;
            if (be instanceof TickableBlockEntity1165 || BlockEntity1165.tickerFor(fromBlock, be, level.isClientSide) != null) {
                out.snapshot(List.of(be));
            }
        }
        return out;
    }

    /** The chunks a level holds in full: a server level's chunk map, otherwise the chunks around its players. */
    static Iterable<LevelChunk> loadedChunks(Level level) {
        Set<LevelChunk> out = new LinkedHashSet<>();
        if (level instanceof ServerLevel server) {
            for (ChunkHolder holder : server.getChunkSource().chunkMap.getChunks()) {
                LevelChunk chunk = holder.getTickingChunk();
                if (chunk != null) out.add(chunk);
            }
            return out;
        }
        int radius = 12;
        for (Player player : level.players()) {
            ChunkPos center = player.chunkPosition();
            for (int x = center.x - radius; x <= center.x + radius; x++) {
                for (int z = center.z - radius; z <= center.z + radius; z++) {
                    LevelChunk chunk = level.getChunkSource().getChunk(x, z, false);
                    if (chunk != null) out.add(chunk);
                }
            }
        }
        return out;
    }

    /** {@code level.getBlockCollisions(entity, box)}: a stream until 1.17. */
    public static Stream<VoxelShape> blockCollisions(Level level, Entity entity, AABB box) {
        return StreamSupport.stream(level.getBlockCollisions(entity, box).spliterator(), false);
    }

    /** {@code level.getBlockCollisions(entity, box, filter)}: only blocks the filter accepts collide. */
    public static Stream<VoxelShape> blockCollisions(Level level, Entity entity, AABB box, BiPredicate<BlockState, BlockPos> filter) {
        List<VoxelShape> out = new ArrayList<>();
        CollisionContext context = entity == null ? CollisionContext.empty() : CollisionContext.of(entity);
        VoxelShape boxShape = Shapes.create(box);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int x0 = Mth.floor(box.minX - 1.0E-7) - 1, x1 = Mth.floor(box.maxX + 1.0E-7) + 1;
        int y0 = Mth.floor(box.minY - 1.0E-7) - 1, y1 = Mth.floor(box.maxY + 1.0E-7) + 1;
        int z0 = Mth.floor(box.minZ - 1.0E-7) - 1, z1 = Mth.floor(box.maxZ + 1.0E-7) + 1;
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                if (!level.hasChunkAt(pos.set(x, 0, z))) continue;
                for (int y = y0; y <= y1; y++) {
                    pos.set(x, y, z);
                    BlockState state = level.getBlockState(pos);
                    if (state.isAir() || !filter.test(state, pos)) continue;
                    VoxelShape shape = state.getCollisionShape(level, pos, context);
                    if (shape.isEmpty()) continue;
                    VoxelShape moved = shape.move(x, y, z);
                    if (Shapes.joinIsNotEmpty(moved, boxShape, BooleanOp.AND)) out.add(moved);
                }
            }
        }
        return out.stream();
    }

    /** {@code level.getEntityCollisions(entity, box, filter)}: a stream of the boxes of the entities the filter accepts. */
    public static Stream<VoxelShape> entityCollisions(Level level, Entity entity, AABB box, Predicate<Entity> filter) {
        if (box.getSize() < 1.0E-7) return Stream.empty();
        AABB grown = box.inflate(1.0E-7);
        return level.getEntities(entity, grown, solidFor(entity, filter)).stream().map(e -> Shapes.create(e.getBoundingBox()));
    }

    /** The entities 1.16 let collide: accepted by the filter, then solid for {@code entity}, or solid for everything when nobody is named (a boat, a shulker). */
    static Predicate<Entity> solidFor(Entity entity, Predicate<Entity> filter) {
        return e -> (filter == null || filter.test(e)) && (entity == null ? e.canBeCollidedWith() : entity.canCollideWith(e));
    }

    /**
     * {@code level.noCollision(entity, box, filter)} (1.16 and 1.17): no block, no world border and none of the solid entities the filter accepts. The
     * filter is asked for each entity the box touches, never for {@code entity} itself nor for blocks, and only when nothing before it was in the way.
     */
    public static boolean noCollision(CollisionGetter level, Entity entity, AABB box, Predicate<Entity> filter) {
        if (entity != null && atBorder(level.getWorldBorder(), entity.getBoundingBox())) return false;
        if (!level.noBlockCollision(entity, box)) return false;
        // a reader without entities (the chunks around a path) answers its own list: none
        if (!(level instanceof EntityGetter entities)) return level.getEntityCollisions(entity, box).isEmpty();
        if (box.getSize() < 1.0E-7) return true;
        for (Entity other : entities.getEntities(entity, box.inflate(1.0E-7), solidFor(entity, filter))) {
            if (!Shapes.create(other.getBoundingBox()).isEmpty()) return false;
        }
        return true;
    }

    /** 1.16's border rule: the entity's own box (not the one asked about) reaches the border from inside; one that is already in it moves freely. */
    private static boolean atBorder(WorldBorder border, AABB box) {
        double x0 = Mth.floor(border.getMinX()), z0 = Mth.floor(border.getMinZ()), x1 = Mth.ceil(border.getMaxX()), z1 = Mth.ceil(border.getMaxZ());
        if (box.minX > x0 && box.minX < x1 && box.minZ > z0 && box.minZ < z1 && box.maxX > x0 && box.maxX < x1 && box.maxZ > z0 && box.maxZ < z1) return false;
        VoxelShape wall = border.getCollisionShape();
        return !Shapes.joinIsNotEmpty(wall, Shapes.create(box.deflate(1.0E-7)), BooleanOp.AND)
                && Shapes.joinIsNotEmpty(wall, Shapes.create(box.inflate(1.0E-7)), BooleanOp.AND);
    }

    /** {@code level.getCollisions(entity, box, filter)}: blocks, then the entities the filter accepts. */
    public static Stream<VoxelShape> collisions(Level level, Entity entity, AABB box, Predicate<Entity> filter) {
        return Stream.concat(blockCollisions(level, entity, box), entityCollisions(level, entity, box, filter));
    }

    /** {@code level.getPendingBlockEntityAt(pos)}: 1.17 adds block entities at once. */
    public static BlockEntity pendingBlockEntity(Level level, BlockPos pos) {
        return level.getBlockEntity(pos);
    }

    /** {@code level.addBlockEntity(be)}: places it at its own position. */
    public static boolean addBlockEntity(Level level, BlockEntity be) {
        level.setBlockEntity(be);
        return true;
    }

    /** {@code serverLevel.despawn(entity)}: 1.16 dropped a removed entity from the level's maps; 1.17 does that when it is discarded. */
    public static void despawn(ServerLevel level, Entity entity) {
        if (!entity.isRemoved()) entity.discard();
    }

    /** {@code serverLevel.updateChunkPos(entity)}: entity sections follow their entities by themselves since 1.17. */
    public static void updateChunkPos(ServerLevel level, Entity entity) {
    }

    /** {@code serverLevel.add(entity)}. */
    public static void add(ServerLevel level, Entity entity) {
        level.addFreshEntity(entity);
    }

    /** {@code DimensionType.getStorageFolder(key, folder)}: a path since 1.17. */
    public static File storageFolder(ResourceKey<Level> key, File folder) {
        return DimensionType.getStorageFolder(key, folder.toPath()).toFile();
    }

    /** {@code type.equalTo(other)}: 1.16 compared the settings; the record's equality does the same. */
    public static boolean equalTo(DimensionType type, DimensionType other) {
        return type.equals(other);
    }

    /** {@code type.brightness(light)}: 1.17 moved the curve to the client's light texture; the same curve over the type's ambient light. */
    public static float brightness(DimensionType type, int light) {
        float f = light / 15.0F;
        float curved = f / (4.0F - 3.0F * f);
        return Mth.lerp(type.ambientLight(), curved, 1.0F);
    }

    /** {@code player.broadcastCarriedItem()}: send the stack on the cursor (1.16 sent it as slot -1 of window -1). */
    public static void broadcastCarriedItem(ServerPlayer player) {
        AbstractContainerMenu menu = player.containerMenu;
        ItemStack carried = menu.getCarried();
        menu.setRemoteCarried(carried);
        player.connection.send(new ClientboundContainerSetSlotPacket(-1, menu.incrementStateId(), -1, carried));
    }

    /** {@code player.ignoreSlotUpdateHack}: 1.17's menus track what the client has, so the flag has nothing left to suppress. */
    public static boolean ignoreSlotUpdateHack(ServerPlayer player) {
        return false;
    }

    public static void setIgnoreSlotUpdateHack(ServerPlayer player, boolean value) {
    }

    /** {@code player.refreshContainer(menu, items)}: the whole menu goes to the client. */
    public static void refreshContainer(ServerPlayer player, AbstractContainerMenu menu, NonNullList<ItemStack> items) {
        menu.sendAllDataToRemote();
    }

    /** {@code player.slotChanged(menu, slot, stack)} (1.16's container listener). */
    public static void slotChanged(ServerPlayer player, AbstractContainerMenu menu, int slot, ItemStack stack) {
        player.connection.send(new ClientboundContainerSetSlotPacket(menu.containerId, menu.incrementStateId(), slot, stack));
    }

    /** {@code player.setContainerData(menu, id, value)} (1.16's container listener). */
    public static void setContainerData(ServerPlayer player, AbstractContainerMenu menu, int id, int value) {
        player.connection.send(new ClientboundContainerSetDataPacket(menu.containerId, id, value));
    }

    /** {@code player.setSlot(slot, stack)}: 1.17 reaches the slots through slot access. */
    public static boolean setSlot(Player player, int slot, ItemStack stack) {
        return player.getSlot(slot).set(stack);
    }

    /** {@code entity.xChunk} / {@code zChunk}: the chunk the entity is in. */
    public static int xChunk(Entity entity) {
        return entity.chunkPosition().x;
    }

    public static int zChunk(Entity entity) {
        return entity.chunkPosition().z;
    }

    /**
     * 1.16's {@code new ServerPlayerGameMode(level)}, made before its player (1.17 builds a player's game mode from the player): null. 1.16 code hands it
     * straight to {@code new ServerPlayer(server, level, profile, gameMode)}, whose row builds the player with 1.21.1's own game mode and drops this
     * argument; the player's game mode is {@code player.gameMode}, as in 1.16 (where the constructor set the passed object's player).
     */
    public static net.minecraft.server.level.ServerPlayerGameMode gameModeBeforePlayer(net.minecraft.server.level.ServerLevel level) {
        return null;
    }
}
