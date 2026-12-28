package org.kylebeep.legacyconnector.vb1_7_3;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import legacyconnector.vb1_7_3.net.minecraft.client.Minecraft;
import legacyconnector.vb1_7_3.net.minecraft.entity.player.ServerPlayerEntity;
import legacyconnector.vb1_7_3.net.minecraft.network.packet.Packet;
import legacyconnector.vb1_7_3.net.minecraft.server.command.CommandOutput;
import legacyconnector.vb1_7_3.net.minecraft.server.command.ServerCommandHandler;
import legacyconnector.vb1_7_3.net.minecraft.src.BaseModMp;
import legacyconnector.vb1_7_3.net.minecraft.src.ModLoaderMp;
import legacyconnector.vb1_7_3.net.minecraft.src.Packet230ModLoader;
import legacyconnector.vb1_7_3.net.minecraft.world.World;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.kylebeep.legacyconnector.core.network.LegacyNetwork;
import org.kylebeep.legacyconnector.core.network.LegacyPayload;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * ModLoaderMP's connection on the native one: its packets, the join, the server tick and the commands of a mod's server build. The host of a
 * single player game shares the mods' classes with its server and had no ModLoaderMP connection in Beta: nothing is sent to it.
 */
public final class ModLoaderMpB173 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/b1.7.3");
    static final String FAMILY = "b1.7.3-mp";
    /** What a packet to a client may hold; the way to the server has the layer's common limit. */
    private static final int MAX_BYTES = 1 << 20;
    private static final java.util.Set<String> REPORTED = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private static boolean installed;
    private static long clock = Long.MIN_VALUE;

    private ModLoaderMpB173() {}

    public static synchronized void install() {
        if (installed) return;
        installed = true;
        LegacyNetwork.registerReceiver(FAMILY, ModLoaderMpB173::receive);
        if (ContentB173.loadedMods().stream().noneMatch(BaseModMp.class::isInstance) && !ContentB173.hasClientHooks()) return;
        var bus = net.neoforged.neoforge.common.NeoForge.EVENT_BUS;
        bus.addListener((net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player && remote(player))
                run("a player joining", "a player joining", player, () -> ModLoaderMp.HandleAllLogins((ServerPlayerEntity) EntityViewsB173.wrap(player)));
        });
        bus.addListener((net.neoforged.neoforge.event.tick.ServerTickEvent.Post event) -> {
            // the hook of a mod's server build, which the layer loads on a dedicated server only
            if (!event.getServer().isDedicatedServer()) return;
            long now = event.getServer().overworld().getGameTime();
            boolean advanced = now != clock;
            clock = now;
            scoped("the server tick", World.mcc$wrap(event.getServer().overworld()), null,
                    () -> ContentB173.serverTick(legacyconnector.vb1_7_3.net.minecraft.server.MinecraftServer.mcc$instance(), advanced));
        });
        bus.addListener((net.neoforged.neoforge.event.level.ChunkWatchEvent.Sent event) -> {
            if (!remote(event.getPlayer())) return;
            for (var tile : event.getChunk().getBlockEntities().values())
                if (tile instanceof LegacyB173BlockEntity host) sendTile(host, java.util.List.of(event.getPlayer()));
        });
        bus.addListener(ModLoaderMpB173::command);
    }

    private static boolean remote(ServerPlayer player) {
        return player.server.isDedicatedServer() || !player.server.isSingleplayerOwner(player.getGameProfile());
    }

    private static byte[] bytes(Packet packet) {
        try {
            var bytes = new ByteArrayOutputStream();
            try (var out = new DataOutputStream(bytes)) { packet.write(out); }
            return bytes.size() <= MAX_BYTES ? bytes.toByteArray() : null;
        } catch (IOException | RuntimeException error) {
            if (REPORTED.add("write " + packet.getClass().getName())) LOG.warn("b1.7.3 packet {} could not be written: {}", packet.getClass().getName(), error.toString());
            return null;
        }
    }

    /** From a server to a player who joined it. */
    public static void toClient(ServerPlayer player, Packet packet) {
        if (!(packet instanceof Packet230ModLoader)) {
            if (REPORTED.add("type " + packet.getClass().getName())) LOG.warn("b1.7.3 packet {} has no way to a client; it is not sent", packet.getClass().getName());
            return;
        }
        if (!remote(player) || player.connection == null || !player.connection.hasChannel(LegacyPayload.TYPE)) return;
        byte[] data = bytes(packet);
        if (data != null) net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(player, new LegacyPayload(FAMILY, "packet", 0, data));
    }

    /** From a client to the server it joined; in single player there is none. */
    public static void toServer(Packet230ModLoader packet) {
        if (!net.neoforged.fml.loading.FMLEnvironment.getDist().isClient() || net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer() != null
                || MenusB173.localPlayer() == null) return;
        byte[] data = bytes(packet);
        if (data != null) net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(new LegacyPayload(FAMILY, "packet", 0, data));
    }

    /** The packet a tile entity makes of itself ({@code createUpdatePacket}), to the players who see it, as Beta sent it with the chunk and on a change. */
    static void tileChanged(LegacyB173BlockEntity host) {
        if (!(host.getLevel() instanceof net.minecraft.server.level.ServerLevel level)) return;
        var watching = level.getChunkSource().chunkMap.getPlayers(net.minecraft.world.level.ChunkPos.containing(host.getBlockPos()), false);
        if (watching.stream().anyMatch(ModLoaderMpB173::remote)) sendTile(host, watching);
    }

    private static void sendTile(LegacyB173BlockEntity host, java.util.List<ServerPlayer> players) {
        var tile = host.legacy();
        if (tile == null) return;
        Packet packet;
        try { packet = tile.createUpdatePacket(); }
        catch (RuntimeException | LinkageError error) {
            if (REPORTED.add("tile " + tile.getClass().getName())) LOG.warn("b1.7.3 tile entity {} could not make its update packet", tile.getClass().getName(), error);
            return;
        }
        if (packet != null) for (var player : players) toClient(player, packet);
    }

    /** The screen of the mod that registered a server's window id, made with the client's player; null when it makes none with these slots. */
    static legacyconnector.vb1_7_3.net.minecraft.client.gui.screen.ingame.HandledScreen screen(int id, Player player, int slots) {
        try (var views = EntityViewsB173.readOnly(); var context = Minecraft.mcc$context(World.mcc$wrap(player.level()), PlayerViewB173.of(player))) {
            var screen = ModLoaderMp.mcc$screen(id);
            if (screen instanceof legacyconnector.vb1_7_3.net.minecraft.client.gui.screen.ingame.HandledScreen handled && handled.container != null
                    && handled.container.slots.size() == slots) return handled;
            MenusB173.trace("window id {}: {}", id, screen == null ? "no mod makes a screen for it" : screen.getClass().getName() + " does not fit the server's " + slots + " slots");
        } catch (RuntimeException | LinkageError error) {
            LOG.warn("The screen of b1.7.3 window id {} could not be made", id, error);
        }
        return null;
    }

    private static void receive(LegacyPayload payload, net.neoforged.neoforge.network.handling.IPayloadContext context) {
        if (!"packet".equals(payload.channel()) || payload.data().length > MAX_BYTES) return;
        context.enqueueWork(() -> {
            var packet = new Packet230ModLoader();
            try {
                packet.read(new DataInputStream(new ByteArrayInputStream(payload.data())));
            } catch (IOException | RuntimeException error) {
                if (REPORTED.add("read")) LOG.warn("A ModLoaderMP packet could not be read: {}", error.toString());
                return;
            }
            var player = context.player();
            run("packet of mod id " + packet.modId, "packet type " + packet.packetType + " of mod id " + packet.modId, player, () -> {
                if (player instanceof ServerPlayer) ModLoaderMp.HandleAllPackets(packet, (ServerPlayerEntity) EntityViewsB173.wrap(player));
                else ModLoaderMp.HandleAllPackets(packet);
            });
        });
    }

    private static void run(String key, String what, Player player, Runnable action) {
        scoped(key, what, World.mcc$wrap(player.level()), player, action);
    }

    private static void scoped(String what, World world, Player player, Runnable action) {
        scoped(what, what, world, player, action);
    }

    /** {@code key}: what a failure is reported once for. Nothing a client chooses freely goes into it, or it could fill the log and the set. */
    private static void scoped(String key, String what, World world, Player player, Runnable action) {
        try (var views = EntityViewsB173.callbackScope()) {
            var view = player == null ? null : (PlayerViewB173) EntityViewsB173.wrap(player);
            try (var minecraft = Minecraft.mcc$context(world, view)) {
                action.run();
                if (view != null) view.writeBack();
            } catch (RuntimeException | LinkageError error) {
                if (REPORTED.add(key)) LOG.warn("A ModLoaderMP hook failed on {} (logged once)", what, error);
            }
        } finally {
            EntityViewsB173.flush();
            BlockEntityViewsB173.flush();
        }
    }

    /** Beta's console, and the operators' commands which went to it: the mods are asked for what the game's own commands do not know. */
    private static void command(net.neoforged.neoforge.event.CommandEvent event) {
        var parse = event.getParseResults();
        var source = parse.getContext().getSource();
        if (!source.hasPermission(3)) return;
        String command = parse.getReader().getString();
        if (command.startsWith("/")) command = command.substring(1);
        boolean help = command.equalsIgnoreCase("help") || command.equals("?");
        if (!help && !parse.getContext().getNodes().isEmpty()) return;
        var player = source.getEntity() instanceof ServerPlayer entity ? entity : null;
        String name = player == null ? "CONSOLE" : player.getGameProfile().getName();
        var output = new CommandOutput() {
            @Override public void sendMessage(String message) { source.sendSuccess(() -> Component.literal(String.valueOf(message)), false); }
            @Override public String getName() { return name; }
        };
        String typed = command;
        scoped("command", "command " + typed.split(" ")[0], World.mcc$wrap(source.getLevel()), player, () -> {
            if (help) ModLoaderMp.getCommandInfo(output);
            else if (ModLoaderMp.handleCommand(typed, name, output, ServerCommandHandler.mcc$instance())) event.setCanceled(true);
        });
    }
}
