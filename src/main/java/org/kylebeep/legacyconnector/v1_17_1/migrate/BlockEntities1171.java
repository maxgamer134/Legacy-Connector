package org.kylebeep.legacyconnector.v1_17_1.migrate;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import org.kylebeep.legacyconnector.v1_20_1.migrate.BridgeHelpers;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Block entity calls of Minecraft 1.17.1 that 1.18 changed (forward stage A2, {@code forward/1.17.1/mc-calls.tsv}). A mod's override of
 * {@code save(CompoundTag)} is bridged to {@code saveAdditional} ({@code mc-bridges.tsv}) and its {@code super.save(tag)} becomes
 * {@code super.saveAdditional(tag)}; the calls of other code land here.
 */
public final class BlockEntities1171 {
    private static final AtomicBoolean NO_TYPE_LOGGED = new AtomicBoolean();

    private BlockEntities1171() {
    }

    /**
     * {@code blockEntity.save(tag)}: 1.17 wrote the whole block entity (its data, id and position) into the tag and returned it. 1.18 builds a new tag
     * ({@code saveWithFullMetadata}); its entries go into the caller's tag, as they did.
     */
    public static CompoundTag save(BlockEntity be, CompoundTag tag) {
        CompoundTag full = BridgeHelpers.saveWithFullMetadata(be);
        if (tag == null) return full;
        tag.merge(full);
        return tag;
    }

    /**
     * {@code tank.save(tag)} where the mod's own class declares {@code save}: that method ran, and {@code answer} is what it returned. Its {@code super.save}
     * is {@code saveAdditional} here ({@code mc-calls.tsv}), which writes the data alone: a world adds the rest itself. Up to 1.17 {@code BlockEntity.save}
     * also wrote the id, the position, Forge's own data and the attached capabilities, and mods make update tags, dropped items and moved blocks out of the
     * answer ({@code BlockEntity.loadStatic} makes nothing of a tag without an id). What the override wrote itself stays: it wrote after the game.
     */
    public static CompoundTag ownSave(BlockEntity be, CompoundTag given, CompoundTag answer) {
        if (be == null || answer == null) return answer;
        ResourceLocation id = BlockEntityType.getKey(be.getType());
        // 1.17 threw for a type nobody registered; without an id the tag is what this layer answered before
        if (id != null && !answer.contains("id")) answer.putString("id", id.toString());
        BlockPos pos = be.getBlockPos();
        if (!answer.contains("x")) answer.putInt("x", pos.getX());
        if (!answer.contains("y")) answer.putInt("y", pos.getY());
        if (!answer.contains("z")) answer.putInt("z", pos.getZ());
        if (!answer.contains("ForgeCaps")) legacyconnector.v1_20_1.CapsSave1201.save(be, answer);
        return answer;
    }

    /** {@code getTag()} of the packet before 1.18: the tag as it arrived, an empty one too (the null for an empty one of 1.20.1's rows is not for these). */
    public static CompoundTag packetTag(ClientboundBlockEntityDataPacket packet) {
        return packet.getTag();
    }

    /**
     * {@code new ClientboundBlockEntityDataPacket(pos, id, tag)}: 1.18 names the block entity type instead of a number, and the client hands the packet only to
     * a block entity of that type at the position (1.17's Forge handed it to whatever block entity was there). The type is the one of the block entity that
     * builds the packet when it stands at that position (its getUpdatePacket), else the one loaded there on the server. Without a type the packet is not
     * sent: null is what getUpdatePacket answers for "nothing to send".
     *
     * @param caller the object whose method builds the packet ({@code this}, null in a static method)
     */
    public static ClientboundBlockEntityDataPacket dataPacket(BlockPos pos, int id, CompoundTag tag, Object caller) {
        BlockEntityType<?> type = null;
        Level level = null;
        if (caller instanceof BlockEntity be) {
            level = be.getLevel();
            if (be.getBlockPos().equals(pos)) type = be.getType();
        }
        if (type == null) type = loadedType(level, pos);
        if (type == null && caller instanceof BlockEntity be) type = be.getType();
        if (type == null) {
            if (NO_TYPE_LOGGED.compareAndSet(false, true)) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector").warn("A 1.17 block entity data packet for {} has no block entity to name its type; such packets are not sent", pos);
            }
            return null;
        }
        CompoundTag data = tag == null ? new CompoundTag() : tag;
        // the packet's number (the block entity's own: 1.16/1.17's onDataPacket tells its updates apart by it) travels in the tag, see getType
        if (id != 0) {
            data = data.copy();
            data.putInt(TYPE_KEY, id);
        }
        return new ClientboundBlockEntityDataPacket(pos.immutable(), type, data);
    }

    /** The tag key that carries the number of a 1.16/1.17 block entity data packet ({@link #dataPacket}); 0 when absent. */
    private static final String TYPE_KEY = "legacyconnector:packet_type";

    /**
     * {@code packet.getType()} with 1.17's int result: the number the packet was built with ({@link #dataPacket}). 1.18's packet names the block entity
     * type instead; the number rides in its tag (only when it is not 0, so most packets' tags are untouched). 0 for a packet built without one.
     */
    public static int getType(ClientboundBlockEntityDataPacket packet) {
        CompoundTag tag = packet.getTag();
        return tag != null ? tag.getInt(TYPE_KEY) : 0;
    }

    /** {@code packet.getTag()}: what the mod put in, without the number that rides in it. */
    public static CompoundTag getTag(ClientboundBlockEntityDataPacket packet) {
        CompoundTag tag = packet.getTag();
        if (tag == null || !tag.contains(TYPE_KEY)) return tag;
        CompoundTag own = tag.copy();
        own.remove(TYPE_KEY);
        return own;
    }

    private static BlockEntityType<?> loadedType(Level hint, BlockPos pos) {
        if (hint instanceof ServerLevel server) return typeIn(server, pos);
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) return null;
        for (ServerLevel level : server.getAllLevels()) {
            BlockEntityType<?> type = typeIn(level, pos);
            if (type != null) return type;
        }
        return null;
    }

    private static BlockEntityType<?> typeIn(ServerLevel level, BlockPos pos) {
        LevelChunk chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        if (chunk == null) return null;
        BlockEntity at = chunk.getBlockEntity(pos, LevelChunk.EntityCreationType.CHECK);
        return at == null ? null : at.getType();
    }
}
