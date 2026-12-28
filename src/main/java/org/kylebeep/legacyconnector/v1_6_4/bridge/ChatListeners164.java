package org.kylebeep.legacyconnector.v1_6_4.bridge;

import com.mojang.brigadier.StringReader;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import legacyconnector.v1_6_4.cpw.mods.fml.common.network.IChatListener;
import legacyconnector.v1_6_4.net.minecraft.network.packet.Packet3Chat;
import legacyconnector.v1_6_4.net.minecraft.util.Ids;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP;
import legacyconnector.v1_7_10.net.minecraft.network.INetHandler;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.ChatType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.PlayerChatMessage;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.CommandEvent;
import net.neoforged.neoforge.event.ServerChatEvent;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * FML's chat listeners of 1.4.7 to 1.6.4 ({@code NetworkRegistry.registerChatListener}). The old handlers asked them first, before Forge's own chat
 * event, in registration order, each getting what the one before returned; so they run on NeoForge's chat events ahead of the ones that post the
 * legacy events. The server's packet held chat and commands alike ("/help"), the modern game has one event for each: a listener may turn one into
 * the other. The events are only listened to once a mod registers a listener. A listener that throws ended the connection in the old game; here it is
 * logged and the packet goes on unchanged by it.
 */
public final class ChatListeners164 {
    private ChatListeners164() {}

    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Network164");
    private static final List<IChatListener> LISTENERS = new CopyOnWriteArrayList<>();
    /** A command run or a line said in place of one a listener rewrote: the line passed the listeners already. */
    private static final ThreadLocal<Boolean> REPLACING = new ThreadLocal<>();

    public static synchronized void register(IChatListener listener) {
        boolean first = LISTENERS.isEmpty();
        LISTENERS.add(listener);
        if (!first) return;
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, ChatListeners164::onChat);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, ChatListeners164::onCommand);
        if (FMLEnvironment.getDist() != null && FMLEnvironment.getDist().isClient()) ChatListenersClient164.listen();
    }

    /** The words of a chat event as the game goes on with them: a listener's or another mod's, else what the player typed. */
    public static String text(ServerChatEvent e) {
        return e.getMessage().getString();
    }

    private static void onChat(ServerChatEvent e) {
        if (REPLACING.get() != null) return;
        String before = e.getRawText();
        String after = server(e.getPlayer(), before);
        if (after == null) {
            e.setCanceled(true);
        } else if (after.startsWith("/")) {
            e.setCanceled(true);
            ServerPlayer player = e.getPlayer();
            REPLACING.set(Boolean.TRUE);
            try {
                player.server.getCommands().performPrefixedCommand(player.createCommandSourceStack(), after);
            } finally {
                REPLACING.remove();
            }
        } else if (!after.equals(before)) {
            e.setMessage(Component.literal(after));
        }
    }

    private static void onCommand(CommandEvent e) {
        CommandSourceStack source = e.getParseResults().getContext().getSource();
        // only what a player's client sent was a packet: a command block's or the console's line has no player as its source
        if (REPLACING.get() != null || !(source.source instanceof ServerPlayer player)) return;
        String line = e.getParseResults().getReader().getString();
        String before = line.startsWith("/") ? line : "/" + line;
        String after = server(player, before);
        if (after == null) {
            e.setCanceled(true);
        } else if (after.equals(before)) {
            return;
        } else if (after.startsWith("/")) {
            e.setParseResults(player.server.getCommands().getDispatcher().parse(new StringReader(after.substring(1)), source));
        } else {
            e.setCanceled(true);
            chat(player, after);
        }
    }

    /** A line of chat a listener made of a command: the old server went on with it as with any other. */
    private static void chat(ServerPlayer player, String line) {
        Component shown = shown(player, line);
        if (shown == null) return;
        player.server.getPlayerList().broadcastChatMessage(PlayerChatMessage.unsigned(player.getUUID(), line).withUnsignedContent(shown), player, ChatType.bind(ChatType.CHAT, player));
    }

    /** What Forge's chat event leaves of such a line; null when a mod drops it. The listeners are not asked again. */
    static Component shown(ServerPlayer player, String line) {
        REPLACING.set(Boolean.TRUE);
        try {
            return net.neoforged.neoforge.common.CommonHooks.onServerChatSubmittedEvent(player, line, Component.literal(line));
        } finally {
            REPLACING.remove();
        }
    }

    private static String server(ServerPlayer player, String line) {
        return serverLine(EntityBridge.wrap(player) instanceof EntityPlayerMP mp ? EntityPlayerMP.mcc$get$playerNetServerHandler(mp) : null, line);
    }

    /** What the listeners leave of a line a player sent: null when they dropped it. */
    static String serverLine(INetHandler handler, String line) {
        Packet3Chat packet = new Packet3Chat(line);
        for (IChatListener l : LISTENERS) {
            try {
                packet = l.serverChat(handler, packet);
            } catch (RuntimeException | LinkageError ex) {
                LOG.error("The chat listener {} failed", l.getClass().getName(), ex);
            }
        }
        return packet == null ? null : packet.message;
    }

    /** A message to the client in the two forms its packet could hold. */
    interface Received {
        /** 1.6.4: the message component as json. */
        String json();

        /** 1.4.7 and 1.5.2: the text. */
        String text();

        Received ofJson(String json);

        Received ofText(String text);
    }

    /** What the listeners leave of a message to this client: {@code message} itself when none changed it, null when they dropped it. */
    static Received clientMessage(INetHandler handler, Received message) {
        Received now = message;
        for (IChatListener l : LISTENERS) {
            String version = Ids.versionOf(l.getClass());
            boolean json = version == null || "1.6.4".equals(version);
            String before = now == null ? null : json ? now.json() : now.text();
            Packet3Chat packet;
            try {
                packet = l.clientChat(handler, now == null ? null : new Packet3Chat(before));
            } catch (RuntimeException | LinkageError ex) {
                LOG.error("The chat listener {} failed", l.getClass().getName(), ex);
                continue;
            }
            if (packet == null || packet.message == null) now = null;
            else if (!packet.message.equals(before)) now = json ? message.ofJson(packet.message) : message.ofText(packet.message);
        }
        return now;
    }

    /** For tests, which add and remove listeners without the event bus. */
    static List<IChatListener> listeners() {
        return LISTENERS;
    }
}
