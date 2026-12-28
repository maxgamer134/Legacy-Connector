package org.kylebeep.legacyconnector.v1_12_2.bridge;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.ChunkDataEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.ChunkWatchEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.kylebeep.legacyconnector.core.network.LegacyNetwork;
import org.kylebeep.legacyconnector.core.network.LegacyPayload;
import org.slf4j.LoggerFactory;

/**
 * Fluids held by blocks that have no waterlogged state on 1.21.1. 1.12.2 fluid-in-block code (a bridged library's API, its coremod hooks in
 * {@code BlockDoor}) keeps water inside doors; a 1.21.1 {@link DoorBlock} has no {@code WATERLOGGED} property, and giving it one would change every
 * door's states and models. So the water is kept beside the block: each {@link LevelChunk} carries a small map (block position to source fluid
 * state, {@link Holder}, added by {@code LevelChunkHeldFluidHook1122r9DMixin}), and the game reads it where it reads a block's fluid:
 * {@code LevelChunk.getFluidState} (so {@code Level.getFluidState}: fluid ticks and spreading, entity swimming and pushing, drowning, camera fog,
 * {@code destroyBlock}/{@code removeBlock} leaving the water behind), the chunk renderer's region and section compile (vanilla), and Sodium's
 * meshing task and level slice (compat mixins). Saved with the chunk ({@link ChunkDataEvent}), sent to the players that see the chunk (a
 * {@link LegacyPayload} of family {@value #FAMILY}, after the chunk itself and on every change).
 *
 * <p>Cost: a chunk without held fluids has a null map, and every read first checks {@link #any()} (false until a fluid is held anywhere in this
 * game): nothing is looked up then. A lookup is one hash get; maps are copied on write (writes are rare), so render and worker threads read
 * them without locks.</p>
 *
 * <p>What is held: a source fluid that gives no light (water; a held lava would not light its block, the light engine reads block states) in a
 * block {@link #accepts} (doors). The water leaves with its block: a different block at the position drops it (the game's own
 * {@code destroyBlock} and {@code removeBlock} turn it into a water block first, as for waterlogged blocks). A change of the block's state
 * (a door opening) gives the fluid a tick, as 1.21.1's waterloggables do. Light passing through the water and buckets are not covered.</p>
 */
public final class HeldFluids1122 {
    private HeldFluids1122() {}

    /** The payload family of the client copies. */
    public static final String FAMILY = "1.12.2-held-fluids";
    /** The key of the chunk's saved list. */
    private static final String NBT = "legacyconnector:held_fluids";
    private static final int FULL = 0, CHANGES = 1;

    /** Whether any fluid was ever held in this game (on either side): until then every read is skipped. */
    private static volatile boolean any;
    private static boolean installed;

    /** A level chunk with held fluids (implemented by the mixin; the map is replaced, never changed, once published). */
    public interface Holder {
        Long2ObjectMap<FluidState> legacyconnector$heldFluids();

        void legacyconnector$heldFluids(Long2ObjectMap<FluidState> map);
    }

    public static boolean any() {
        return any;
    }

    /**
     * The blocks whose fluid is kept here: doors (1.21.1 {@link DoorBlock}s, which have no waterlogged state; 1.12.2 fluid-in-block code filled
     * them). A block that is waterloggable keeps its water in its own state instead.
     */
    public static boolean accepts(BlockState state) {
        return state != null && state.getBlock() instanceof DoorBlock && !state.hasProperty(BlockStateProperties.WATERLOGGED)
                && state.getFluidState().isEmpty();
    }

    // ------------------------------------------------------------------ reads

    private static Long2ObjectMap<FluidState> map(LevelChunk chunk) {
        return chunk instanceof Holder holder ? holder.legacyconnector$heldFluids() : null;
    }

    /** The fluid held at a position of a chunk, or null. */
    public static FluidState held(LevelChunk chunk, int x, int y, int z) {
        Long2ObjectMap<FluidState> map = map(chunk);
        return map == null ? null : map.get(BlockPos.asLong(x, y, z));
    }

    /**
     * Any thread: the fluid held at a position of a level, or null. Only a loaded chunk is asked (a server answers only on its own thread, as
     * {@code getChunkNow} does; a client from any thread).
     */
    public static FluidState at(Level level, BlockPos pos) {
        if (!any || level == null || pos == null) return null;
        LevelChunk chunk;
        try {
            chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        } catch (RuntimeException e) {
            return null;
        }
        return chunk == null ? null : held(chunk, pos.getX(), pos.getY(), pos.getZ());
    }

    // ------------------------------------------------------------------ writes

    /**
     * Keeps a source fluid in the block at a position: false when the block is not one {@link #accepts}, the fluid is not a source or gives
     * light, or it is already there. The level's thread only.
     */
    public static boolean hold(Level level, BlockPos pos, FluidState fluid) {
        if (level == null || pos == null || fluid == null || fluid.isEmpty() || level.isOutsideBuildHeight(pos)) return false;
        FluidState source = source(fluid);
        if (source == null || source.createLegacyBlock().getLightEmission() > 0) return false;
        BlockPos at = pos.immutable();
        if (!accepts(level.getBlockState(at))) return false;
        LevelChunk chunk = level.getChunkAt(at);
        if (!put(chunk, at.asLong(), source)) return false;
        changed(level, chunk, at, source);
        return true;
    }

    /** Takes the held fluid out of the block at a position: false when there was none. The level's thread only. */
    public static boolean drain(Level level, BlockPos pos) {
        if (!any || level == null || pos == null || level.isOutsideBuildHeight(pos)) return false;
        BlockPos at = pos.immutable();
        LevelChunk chunk = level.getChunkAt(at);
        if (!remove(chunk, at.asLong())) return false;
        changed(level, chunk, at, null);
        return true;
    }

    /** The source state of a fluid (its own default state when it is a source), or null for a flowing fluid without one. */
    private static FluidState source(FluidState fluid) {
        if (fluid == null || fluid.isEmpty()) return null;
        Fluid type = fluid.getType();
        if (type instanceof FlowingFluid flowing) {
            if (!fluid.isSource()) return null;
            return flowing.getSource(false);
        }
        FluidState state = type.defaultFluidState();
        return state.isSource() ? state : null;
    }

    private static boolean put(LevelChunk chunk, long key, FluidState fluid) {
        if (!(chunk instanceof Holder holder)) return false;
        Long2ObjectMap<FluidState> old = holder.legacyconnector$heldFluids();
        if (old != null && fluid.equals(old.get(key))) return false;
        Long2ObjectOpenHashMap<FluidState> copy = old == null ? new Long2ObjectOpenHashMap<>() : new Long2ObjectOpenHashMap<>(old);
        copy.put(key, fluid);
        any = true;
        holder.legacyconnector$heldFluids(copy);
        org.kylebeep.legacyconnector.core.OldSaving.unsaved(chunk, true);
        return true;
    }

    private static boolean remove(LevelChunk chunk, long key) {
        if (!(chunk instanceof Holder holder)) return false;
        Long2ObjectMap<FluidState> old = holder.legacyconnector$heldFluids();
        if (old == null || !old.containsKey(key)) return false;
        Long2ObjectOpenHashMap<FluidState> copy = new Long2ObjectOpenHashMap<>(old);
        copy.remove(key);
        holder.legacyconnector$heldFluids(copy.isEmpty() ? null : copy);
        org.kylebeep.legacyconnector.core.OldSaving.unsaved(chunk, true);
        return true;
    }

    /** After a held fluid came or went: the fluid's tick and the neighbours' update (server), the copies of the players, the client's mesh. */
    private static void changed(Level level, LevelChunk chunk, BlockPos pos, FluidState now) {
        if (level.isClientSide()) {
            if (net.neoforged.fml.loading.FMLEnvironment.getDist().isClient()) Client.dirty(pos);
            return;
        }
        if (now != null) level.scheduleTick(pos, now.getType(), now.getType().getTickDelay(level));
        level.updateNeighborsAt(pos, level.getBlockState(pos).getBlock());
        if (level instanceof ServerLevel server) send(server, chunk.getPos(), CHANGES, List.of(new Entry(pos.asLong(), now)));
    }

    /**
     * {@code LevelChunk.setBlockState} changed the block at a position holding a fluid ({@code old} is the state before, null when nothing changed):
     * another block drops the fluid (both sides do it on their own, so nothing is sent); a new state of the same block gives the fluid a tick.
     */
    public static void blockChanged(LevelChunk chunk, BlockPos pos, BlockState now, BlockState old) {
        if (old == null || now == null) return;
        Long2ObjectMap<FluidState> map = map(chunk);
        if (map == null) return;
        long key = pos.asLong();
        FluidState fluid = map.get(key);
        if (fluid == null) return;
        if (!now.is(old.getBlock()) || !accepts(now)) {
            remove(chunk, key);
            return;
        }
        Level level = chunk.getLevel();
        if (level != null && !level.isClientSide()) level.scheduleTick(pos.immutable(), fluid.getType(), fluid.getType().getTickDelay(level));
    }

    // ------------------------------------------------------------------ saving and the client copies

    /** Registers the save/load, chunk-sent and client listeners and the payload receiver (once; both sides). */
    public static synchronized void install() {
        if (installed) return;
        installed = true;
        LegacyNetwork.registerReceiver(FAMILY, (payload, context) -> {
            if (!context.flow().isClientbound()) return;
            byte[] data = payload.data();
            context.enqueueWork(() -> {
                var player = context.player();
                if (player != null) receive(player.level(), data);
            });
        });
        var bus = NeoForge.EVENT_BUS;
        bus.addListener(ChunkDataEvent.Load.class, HeldFluids1122::onLoad);
        bus.addListener(ChunkDataEvent.Save.class, HeldFluids1122::onSave);
        bus.addListener(ChunkWatchEvent.Sent.class, HeldFluids1122::onSent);
        bus.addListener(ChunkEvent.Load.class, HeldFluids1122::onChunkLoad);
    }

    private static void onLoad(ChunkDataEvent.Load event) {
        // a full chunk is read as the level chunk itself (wrapped in an ImposterProtoChunk afterwards); a proto chunk never held fluids
        if (!(event.getChunk() instanceof LevelChunk chunk) || !(chunk instanceof Holder holder)) return;
        CompoundTag data = event.getData();
        if (data == null || !org.kylebeep.legacyconnector.core.OldNbt.contains(data, NBT, Tag.TAG_LIST)) return;
        ListTag list = org.kylebeep.legacyconnector.core.OldNbt.list(data, NBT, Tag.TAG_COMPOUND);
        Long2ObjectOpenHashMap<FluidState> map = new Long2ObjectOpenHashMap<>();
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompoundOrEmpty(i);
            FluidState fluid = decode(entry.getStringOr("fluid", ""));
            long key = entry.getLongOr("pos", 0L);
            if (fluid == null || !accepts(chunk.getBlockState(BlockPos.of(key)))) continue;
            map.put(key, fluid);
        }
        if (map.isEmpty()) return;
        any = true;
        holder.legacyconnector$heldFluids(map);
    }

    private static void onSave(ChunkDataEvent.Save event) {
        if (!(event.getChunk() instanceof LevelChunk chunk)) return;
        Long2ObjectMap<FluidState> map = map(chunk);
        if (map == null || map.isEmpty()) return;
        ListTag list = new ListTag();
        for (Long2ObjectMap.Entry<FluidState> e : map.long2ObjectEntrySet()) {
            String id = encode(e.getValue());
            if (id == null) continue;
            CompoundTag entry = new CompoundTag();
            entry.putLong("pos", e.getLongKey());
            entry.putString("fluid", id);
            list.add(entry);
        }
        if (!list.isEmpty()) event.getData().put(NBT, list);
    }

    /** A player got a chunk: its held fluids follow (the payload comes after the chunk on the same connection). */
    private static void onSent(ChunkWatchEvent.Sent event) {
        Long2ObjectMap<FluidState> map = map(event.getChunk());
        if (map == null || map.isEmpty()) return;
        List<Entry> entries = new ArrayList<>(map.size());
        for (Long2ObjectMap.Entry<FluidState> e : map.long2ObjectEntrySet()) entries.add(new Entry(e.getLongKey(), e.getValue()));
        byte[] data = encode(event.getChunk().getPos(), FULL, entries);
        if (data != null) PacketDistributor.sendToPlayer(event.getPlayer(), new LegacyPayload(FAMILY, "", FULL, data));
    }

    /** Client: a chunk (re)loaded from the server starts without held fluids; the server's copy follows it. */
    private static void onChunkLoad(ChunkEvent.Load event) {
        if (event.getLevel() == null || !event.getLevel().isClientSide()) return;
        if (event.getChunk() instanceof LevelChunk chunk && chunk instanceof Holder holder && holder.legacyconnector$heldFluids() != null) {
            holder.legacyconnector$heldFluids(null);
        }
    }

    private record Entry(long pos, FluidState fluid) {}

    private static void send(ServerLevel level, ChunkPos chunk, int kind, List<Entry> entries) {
        byte[] data = encode(chunk, kind, entries);
        if (data != null) PacketDistributor.sendToPlayersTrackingChunk(level, chunk, new LegacyPayload(FAMILY, "", kind, data));
    }

    private static byte[] encode(ChunkPos chunk, int kind, List<Entry> entries) {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream(16 + entries.size() * 24);
            DataOutputStream out = new DataOutputStream(bytes);
            out.writeByte(kind);
            out.writeInt(chunk.x());
            out.writeInt(chunk.z());
            out.writeInt(entries.size());
            for (Entry e : entries) {
                out.writeLong(e.pos());
                String id = e.fluid() == null ? "" : encode(e.fluid());
                out.writeUTF(id == null ? "" : id);
            }
            out.flush();
            return bytes.toByteArray();
        } catch (IOException e) {
            return null;
        }
    }

    /** Client: applies the server's copy of a chunk (kind FULL) or changes to it. */
    private static void receive(Level level, byte[] data) {
        if (level == null || data == null) return;
        try {
            DataInputStream in = new DataInputStream(new ByteArrayInputStream(data));
            int kind = in.readByte();
            int cx = in.readInt(), cz = in.readInt(), count = in.readInt();
            if (count < 0 || count > 65536) return;
            LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
            if (!(chunk instanceof Holder holder)) return;
            Long2ObjectMap<FluidState> old = holder.legacyconnector$heldFluids();
            Long2ObjectOpenHashMap<FluidState> map = kind == FULL || old == null ? new Long2ObjectOpenHashMap<>() : new Long2ObjectOpenHashMap<>(old);
            List<BlockPos> touched = new ArrayList<>(count);
            if (kind == FULL && old != null) for (long key : old.keySet()) touched.add(BlockPos.of(key));
            for (int i = 0; i < count; i++) {
                long key = in.readLong();
                String id = in.readUTF();
                BlockPos pos = BlockPos.of(key);
                if ((pos.getX() >> 4) != cx || (pos.getZ() >> 4) != cz) continue;
                FluidState fluid = id.isEmpty() ? null : decode(id);
                if (fluid == null) map.remove(key);
                else map.put(key, fluid);
                touched.add(pos);
            }
            if (!map.isEmpty()) any = true;
            holder.legacyconnector$heldFluids(map.isEmpty() ? null : map);
            if (net.neoforged.fml.loading.FMLEnvironment.getDist().isClient()) for (BlockPos pos : touched) Client.dirty(pos);
        } catch (IOException | RuntimeException e) {
            LoggerFactory.getLogger("LegacyConnector/HeldFluids").debug("Dropped a held-fluid update: {}", e.toString());
        }
    }

    private static String encode(FluidState fluid) {
        if (fluid == null || fluid.isEmpty()) return null;
        Identifier id = BuiltInRegistries.FLUID.getKey(fluid.getType());
        return id == null ? null : id.toString();
    }

    private static FluidState decode(String id) {
        Identifier key = id == null ? null : Identifier.tryParse(id);
        if (key == null || !BuiltInRegistries.FLUID.containsKey(key)) return null;
        Fluid fluid = BuiltInRegistries.FLUID.getValue(key);
        if (fluid == null || fluid == Fluids.EMPTY) return null;
        return source(fluid.defaultFluidState());
    }

    /** Client-only: a changed held fluid redraws its section (Sodium follows the same call). */
    private static final class Client {
        static void dirty(BlockPos pos) {
            var renderer = net.minecraft.client.Minecraft.getInstance().levelRenderer;
            if (renderer != null) renderer.setBlocksDirty(pos.getX() - 1, pos.getY() - 1, pos.getZ() - 1, pos.getX() + 1, pos.getY() + 1, pos.getZ() + 1);
        }
    }
}
