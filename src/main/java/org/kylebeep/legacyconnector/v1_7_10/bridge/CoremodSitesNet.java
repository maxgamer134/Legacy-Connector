package org.kylebeep.legacyconnector.v1_7_10.bridge;

import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Site;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Places of 1.7.10's coremod sites on the play connection (fourth part of the catalog): the server sends a player the world info; on the client the
 * connection joins a game and closes, block change, multi block change and chunk data packets arrive, the local player respawns, and a model part
 * is drawn. The same places as 1.12.2's ({@code CoremodSitesModern1122.Client}), keyed by 1.7.10's methods and offering 1.7.10 views: the
 * connection is the shim's {@code NetHandlerPlayClient}, the packets are 1.7.10 packet objects built from what the 1.21 packet changed (after it
 * was applied, on the game thread). Every place is keyed by the 1.7.10 method; no mod is known here.
 */
public final class CoremodSitesNet {
    private CoremodSitesNet() {}

    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Coremods");

    /** Registers the places (the start report). */
    public static void touch() {
        if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) Client.touch();
    }

    /** ServerConfigurationManager.updateTimeAndWeatherForPlayer (the server sends a player the world info), first thing. Values: the player, the world. */
    public static final Site WORLD_INFO_SENT = CoremodSites.site("world info sent to a player",
            new Class<?>[] {legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP.class, legacyconnector.v1_7_10.net.minecraft.world.WorldServer.class},
            "net/minecraft/server/management/ServerConfigurationManager.func_72354_b(Lnet/minecraft/entity/player/EntityPlayerMP;"
                    + "Lnet/minecraft/world/WorldServer;)V#after:aload 1").returns(void.class);

    /** {@link #WORLD_INFO_SENT}, from 1.21's {@code PlayerList.sendLevelInfo}. */
    public static void worldInfoSent(net.minecraft.server.level.ServerPlayer player, net.minecraft.server.level.ServerLevel level) {
        if (!WORLD_INFO_SENT.listed() || !WORLD_INFO_SENT.active()) return;
        try {
            if (EntityBridge.wrap(player) instanceof legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP legacy
                    && legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level) instanceof legacyconnector.v1_7_10.net.minecraft.world.WorldServer world) {
                WORLD_INFO_SENT.fire(legacy, world);
            }
        } catch (RuntimeException | LinkageError e) {
            LOG.debug("World info place failed: {}", e.toString());
        }
    }

    /** Client places: client classes are named only inside methods; initialised on the client. */
    public static final class Client {
        private Client() {}

        static void touch() {}

        private static final String NH = "net/minecraft/client/network/NetHandlerPlayClient.";
        private static final Class<?> NET_CLIENT = legacyconnector.v1_7_10.net.minecraft.client.network.NetHandlerPlayClient.class;
        private static final Class<?> MODEL_PART = legacyconnector.v1_7_10.net.minecraft.client.model.ModelRenderer.class;

        /** NetHandlerPlayClient.handleJoinGame, first thing (on the game thread). Value: the connection. */
        public static final Site JOIN_START = CoremodSites.site("joined a game (start)", new Class<?>[] {NET_CLIENT},
                NH + "func_147282_a(Lnet/minecraft/network/play/server/S01PacketJoinGame;)V#after:aload 0").returns(void.class);
        /** NetHandlerPlayClient.cleanup (the connection closes), first thing. Value: the connection. */
        public static final Site CONNECTION_CLOSED = CoremodSites.site("play connection closed", new Class<?>[] {NET_CLIENT},
                NH + "func_147296_c()V#after:aload 0").returns(void.class);
        /** NetHandlerPlayClient.handleBlockChange. Value: the packet (a view of the modern one). */
        public static final Site BLOCK_CHANGED = CoremodSites.site("block change packet",
                new Class<?>[] {legacyconnector.v1_7_10.net.minecraft.network.play.server.S23PacketBlockChange.class, NET_CLIENT},
                NH + "func_147234_a(Lnet/minecraft/network/play/server/S23PacketBlockChange;)V#head", NH + "func_147234_a(Lnet/minecraft/network/play/server/S23PacketBlockChange;)V#tail").returns(void.class);
        /** NetHandlerPlayClient.handleChunkData, after the chunk was read or last thing. Values: the packet, the connection. */
        public static final Site CHUNK_DATA = CoremodSites.site("chunk data packet",
                new Class<?>[] {legacyconnector.v1_7_10.net.minecraft.network.play.server.S21PacketChunkData.class, NET_CLIENT},
                NH + "func_147263_a(Lnet/minecraft/network/play/server/S21PacketChunkData;)V#after:aload 1", NH + "func_147263_a(Lnet/minecraft/network/play/server/S21PacketChunkData;)V#tail").returns(void.class);
        /** NetHandlerPlayClient.handleMultiBlockChange. Value: the packet. */
        public static final Site MULTI_BLOCK_CHANGED = CoremodSites.site("multi block change packet",
                new Class<?>[] {legacyconnector.v1_7_10.net.minecraft.network.play.server.S22PacketMultiBlockChange.class, NET_CLIENT},
                NH + "func_147287_a(Lnet/minecraft/network/play/server/S22PacketMultiBlockChange;)V#after:aload 1", NH + "func_147287_a(Lnet/minecraft/network/play/server/S22PacketMultiBlockChange;)V#tail").returns(void.class);
        /** EntityClientPlayerMP.respawnPlayer (the death screen's respawn), first thing. Value: the player. */
        public static final Site RESPAWN = CoremodSites.site("local player respawns",
                new Class<?>[] {legacyconnector.v1_7_10.net.minecraft.client.entity.EntityClientPlayerMP.class},
                "net/minecraft/client/entity/EntityClientPlayerMP.func_71004_bE()V#after:aload 0").returns(void.class);
        /** ModelRenderer.render and renderWithRotation, first thing (the part may be hidden; the hook checks). Value: the part. */
        public static final Site MODEL_PART_DRAWN = CoremodSites.site("model part drawn", new Class<?>[] {MODEL_PART},
                "net/minecraft/client/model/ModelRenderer.func_78785_a(F)V#after:aload 0",
                "net/minecraft/client/model/ModelRenderer.func_78791_b(F)V#after:aload 0").returns(void.class);

        private static legacyconnector.v1_7_10.net.minecraft.client.network.NetHandlerPlayClient connection() {
            return legacyconnector.v1_7_10.net.minecraft.client.network.NetHandlerPlayClient.INSTANCE;
        }

        private static legacyconnector.v1_7_10.net.minecraft.world.World world() {
            var level = net.minecraft.client.Minecraft.getInstance().level;
            return level == null ? null : legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level);
        }

        public static void joinStart() {
            if (JOIN_START.listed() && JOIN_START.active()) JOIN_START.fire(connection());
        }

        public static void connectionClosed() {
            if (CONNECTION_CLOSED.listed() && CONNECTION_CLOSED.active()) CONNECTION_CLOSED.fire(connection());
        }

        public static void blockChanged(net.minecraft.core.BlockPos pos) {
            if (!BLOCK_CHANGED.listed() || !BLOCK_CHANGED.active()) return;
            try {
                var world = world();
                if (world != null) BLOCK_CHANGED.fire(new legacyconnector.v1_7_10.net.minecraft.network.play.server.S23PacketBlockChange(
                        pos.getX(), pos.getY(), pos.getZ(), world), connection());
            } catch (RuntimeException | LinkageError e) {
                LOG.debug("Block change packet view failed: {}", e.toString());
            }
        }

        public static void chunkData(int chunkX, int chunkZ) {
            if (!CHUNK_DATA.listed() || !CHUNK_DATA.active()) return;
            try {
                var world = world();
                var chunk = world == null ? null : world.getChunkFromChunkCoords(chunkX, chunkZ);
                if (chunk != null) CHUNK_DATA.fire(new legacyconnector.v1_7_10.net.minecraft.network.play.server.S21PacketChunkData(chunk, true, 65535), connection());
            } catch (RuntimeException | LinkageError e) {
                LOG.debug("Chunk data packet view failed: {}", e.toString());
            }
        }

        /** The changed positions of one section (1.21 sends a section, 1.7.10 a chunk column). */
        public static void multiBlockChanged(java.util.List<net.minecraft.core.BlockPos> changed) {
            if (!MULTI_BLOCK_CHANGED.listed() || changed.isEmpty() || !MULTI_BLOCK_CHANGED.active()) return;
            try {
                var world = world();
                var first = changed.get(0);
                var chunk = world == null ? null : world.getChunkFromChunkCoords(first.getX() >> 4, first.getZ() >> 4);
                if (chunk == null) return;
                short[] offsets = new short[changed.size()];
                for (int i = 0; i < offsets.length; i++) {
                    var p = changed.get(i);
                    // 1.7.10's packed chunk-local position: x << 12 | z << 8 | y (0-255)
                    offsets[i] = (short) ((p.getX() & 15) << 12 | (p.getZ() & 15) << 8 | (p.getY() & 255));
                }
                MULTI_BLOCK_CHANGED.fire(new legacyconnector.v1_7_10.net.minecraft.network.play.server.S22PacketMultiBlockChange(offsets.length, offsets, chunk), connection());
            } catch (RuntimeException | LinkageError e) {
                LOG.debug("Multi block change packet view failed: {}", e.toString());
            }
        }

        public static void respawning(net.minecraft.client.player.LocalPlayer player) {
            if (!RESPAWN.listed() || !RESPAWN.active()) return;
            try {
                if (EntityBridge.wrap(player) instanceof legacyconnector.v1_7_10.net.minecraft.client.entity.EntityClientPlayerMP legacy) RESPAWN.fire(legacy);
            } catch (RuntimeException | LinkageError e) {
                LOG.debug("Respawn place failed: {}", e.toString());
            }
        }

        /** {@link #MODEL_PART_DRAWN}, from the shim's ModelRenderer. */
        public static void modelPartDrawn(legacyconnector.v1_7_10.net.minecraft.client.model.ModelRenderer part) {
            if (MODEL_PART_DRAWN.listed() && MODEL_PART_DRAWN.active()) MODEL_PART_DRAWN.fire(part);
        }
    }
}
