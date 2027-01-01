package org.kylebeep.legacyconnector.v1_8_9.bridge;

import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.ChunkWatchEvent;
import org.kylebeep.legacyconnector.util.LegacyCallers;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockEntity;
import org.kylebeep.legacyconnector.v1_12_2.adapter.LegacyOverrideLookup1122;

/**
 * 1.8.9 had no update tag: after a chunk it sent the {@code getDescriptionPacket} of every tile entity in it (EntityPlayerMP.sendTileEntityUpdate), the same packet
 * as on a block update. So a tile entity of a 1.8.9 mod puts nothing into the chunk, and its packet, of whatever kind, follows the chunk here.
 */
public final class TileDescriptions189 {
    private static final ClassValue<Boolean> DESCRIBES = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            String version = LegacyCallers.sourceVersion(type);
            return version.equals("1.8") || version.startsWith("1.8.")
                    || LegacyOverrideLookup1122.declaredBelow(type, java.util.Set.of(TileEntity.class), "mcc$getDescriptionPacket");
        }
    };

    private TileDescriptions189() {}

    public static void install() {
        NeoForge.EVENT_BUS.addListener((ChunkWatchEvent.Sent event) -> send(event.getChunk(), event.getPlayer()));
    }

    /** Whether the tile entities of the class tell clients about themselves by their description packet only. */
    public static boolean describesItself(Class<?> type) {
        return DESCRIBES.get(type);
    }

    static void send(LevelChunk chunk, ServerPlayer player) {
        for (var packet : packets(chunk.getBlockEntities().values())) player.connection.send(packet);
    }

    /** The packets of those among them that describe themselves. */
    static java.util.List<net.minecraft.network.protocol.Packet<?>> packets(java.util.Collection<? extends net.minecraft.world.level.block.entity.BlockEntity> tiles) {
        java.util.List<net.minecraft.network.protocol.Packet<?>> out = new java.util.ArrayList<>();
        for (var tile : java.util.List.copyOf(tiles)) { // asking a tile entity may make another
            if (!(tile instanceof Legacy1122BlockEntity host)) continue;
            TileEntity te = host.legacy();
            if (te == null || !describesItself(te.getClass())) continue;
            var packet = host.getUpdatePacket();
            if (packet != null) out.add(packet);
        }
        return out;
    }
}
