package org.kylebeep.legacyconnector.core.network;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Re-checks the light of a block whose emission changed while its block state did not (a lamp following the redstone beside it).
 * The server checks its own light engine at once, but 1.21.1 sends light packets only to players at the edge of their view distance:
 * everyone else computes light from the block changes they receive, and this block did not change. So the client is told to check the
 * position too, two ticks later, after the block changes that caused it have been sent.
 */
public final class LightRecheck {
    private static final String FAMILY = "light";
    private static final int DELAY = 2;
    private static final Map<ServerLevel, Map<BlockPos, Long>> PENDING = new ConcurrentHashMap<>();
    private static volatile boolean installed;

    private LightRecheck() {}

    public static synchronized void install() {
        if (installed) return;
        installed = true;
        LegacyNetwork.registerReceiver(FAMILY, (payload, context) -> {
            if (!context.flow().isClientbound()) return;
            context.enqueueWork(() -> apply(context.player().level(), payload.data()));
        });
        NeoForge.EVENT_BUS.addListener(LevelTickEvent.Post.class, event -> {
            if (event.getLevel() instanceof ServerLevel level) flush(level);
        });
        // a level's pending checks go with it: keyed by the level object, they kept every world of a session (and its chunks) alive
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.level.LevelEvent.Unload.class, event -> {
            if (event.getLevel() instanceof ServerLevel level) PENDING.remove(level);
        });
    }

    /** Server thread only (other threads and client levels check their own light engine and need nothing sent). */
    public static void check(Level level, BlockPos pos) {
        level.getChunkSource().getLightEngine().checkBlock(pos);
        if (level instanceof ServerLevel server && server.getServer().isSameThread()) {
            PENDING.computeIfAbsent(server, k -> new HashMap<>()).put(pos.immutable(), server.getGameTime() + DELAY);
        }
    }

    /**
     * A legacy write of a block light value. The modern engine keeps no values of others, but mods write one when the light their block gives has changed (a
     * tank filled with lava): when the block gives exactly that light and the engine does not have it yet, the position is checked. Anything else is dropped,
     * so tools that write the light of whole chunks cost nothing.
     */
    public static void written(Level level, BlockPos pos, int value) {
        if (level instanceof ServerLevel server && !server.getServer().isSameThread() || level.isOutsideBuildHeight(pos) || !level.isLoaded(pos)) return;
        if (level.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, pos) == value || level.getBlockState(pos).getLightEmission(level, pos) != value) return;
        check(level, pos);
    }

    private static void flush(ServerLevel level) {
        Map<BlockPos, Long> pending = PENDING.get(level);
        if (pending == null || pending.isEmpty()) return;
        long now = level.getGameTime();
        Map<ChunkPos, List<BlockPos>> due = new HashMap<>();
        for (var it = pending.entrySet().iterator(); it.hasNext(); ) {
            var entry = it.next();
            if (entry.getValue() > now && entry.getValue() <= now + DELAY) continue;
            due.computeIfAbsent(ChunkPos.containing(entry.getKey()), k -> new ArrayList<>()).add(entry.getKey());
            it.remove();
        }
        due.forEach((chunk, positions) -> PacketDistributor.sendToPlayersTrackingChunk(level, chunk,
                new LegacyPayload(FAMILY, "", 0, encode(positions))));
    }

    static byte[] encode(List<BlockPos> positions) {
        ByteBuffer buffer = ByteBuffer.allocate(positions.size() * Long.BYTES);
        for (BlockPos pos : positions) buffer.putLong(pos.asLong());
        return buffer.array();
    }

    private static void apply(Level level, byte[] data) {
        ByteBuffer buffer = ByteBuffer.wrap(data);
        while (buffer.remaining() >= Long.BYTES) level.getChunkSource().getLightEngine().checkBlock(BlockPos.of(buffer.getLong()));
    }
}
