package org.kylepitcock.legacyconnector.v1_16_5.migrate;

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
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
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
     * {@code level.blockEntityList} (1.16: every block entity of the loaded chunks; 1.17 keeps them only in their chunks). A snapshot: adding to it
     * adds nothing to the level (1.16 mods only read it).
     */
    public static List<BlockEntity> blockEntityList(Level level) {
        List<BlockEntity> out = new ArrayList<>();
        for (LevelChunk chunk : loadedChunks(level)) out.addAll(chunk.getBlockEntities().values());
        return out;
    }

    /** {@code level.tickableBlockEntities}: the loaded block entities whose block gives them a ticker (1.16: {@code ITickableTileEntity}). */
    public static List<BlockEntity> tickableBlockEntities(Level level) {
        List<BlockEntity> out = new ArrayList<>();
        for (BlockEntity be : blockEntityList(level)) {
            BlockState state = be.getBlockState();
            if (be instanceof TickableBlockEntity1165
                    || state.getBlock() instanceof net.minecraft.world.level.block.EntityBlock eb && eb.getTicker(level, state, be.getType()) != null) {
                out.add(be);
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
        return level.getEntities(entity, grown, e -> (filter == null || filter.test(e)) && (entity == null || entity.canCollideWith(e)))
                .stream().map(e -> Shapes.create(e.getBoundingBox()));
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
}
