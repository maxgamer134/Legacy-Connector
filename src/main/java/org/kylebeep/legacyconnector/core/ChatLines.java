package org.kylebeep.legacyconnector.core;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.ChatType;
import net.minecraft.network.chat.ChatTypeDecoration;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.OutgoingChatMessage;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.ServerChatEvent;

/**
 * What legacy mods make of a player's line of chat. Up to 1.18.2 Forge's {@code ServerChatEvent} held the whole line, name included
 * ({@code chat.type.text} of the player and the words), and whatever a mod left there went to everyone. The modern event holds the words only and
 * the game puts the name in front. So new words go into the event; another line is sent as it is once all mods had the event, and the game's own is
 * dropped. That line carries no signature: it is not what the player wrote. It still arrives as a player's chat, not as a word of the system, which mods
 * from 1.8 on tell apart ({@code ChatType.CHAT}): with a chat type of its own that adds nothing to the text.
 */
public final class ChatLines {
    private ChatLines() {}

    private static final String KEY = "chat.type.text";
    private static final ChatTypeDecoration BARE = new ChatTypeDecoration("%s", List.of(ChatTypeDecoration.Parameter.CONTENT), Style.EMPTY);
    private static final ChatType LINE_TYPE = new ChatType(BARE, BARE);
    private static final Map<ServerChatEvent, Component> LINES = Collections.synchronizedMap(new WeakHashMap<>());
    private static final AtomicBoolean LISTENING = new AtomicBoolean();

    /** Called where a legacy version starts to listen to chat. */
    public static void listen() {
        if (LISTENING.compareAndSet(false, true)) NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, ChatLines::send);
    }

    /** The line handed to the mods of 1.13.2 to 1.18.2, as it was made and as it is: they may add to it in place, without setting it. */
    private static final Map<ServerChatEvent, Component[]> GIVEN = Collections.synchronizedMap(new WeakHashMap<>());

    /** The line of an event a mod of up to 1.18.2 made and posts itself: it sends what is left of it itself. */
    private static final Map<ServerChatEvent, Component> OWN = Collections.synchronizedMap(new WeakHashMap<>());

    /** {@code new ServerChatEvent(player, text, line)} of those versions: the event holds the words, the line is what {@code getComponent} answers. */
    public static ServerChatEvent made(ServerPlayer player, String text, Component line) {
        Component words = line != null && line.getContents() instanceof TranslatableContents t && KEY.equals(t.getKey()) && t.getArgs().length == 2
                ? t.getArgs()[1] instanceof Component c ? c : Component.literal(String.valueOf(t.getArgs()[1])) : Component.literal(text);
        ServerChatEvent event = new ServerChatEvent(player, text, words);
        if (line != null) OWN.put(event, line);
        return event;
    }

    /** The whole line as {@code ServerChatEvent.getComponent()} answered it up to 1.18.2: what another mod left, else {@code made}, the same object each time. */
    public static Component given(ServerChatEvent event, java.util.function.Supplier<Component> made) {
        Component line = line(event);
        if (line != null) return line;
        Component[] given = GIVEN.get(event);
        if (given == null) {
            Component live = made.get(); // two of their own: a mod may write into the arguments of the one it gets
            GIVEN.put(event, given = new Component[] {made.get(), live});
        }
        return given[1];
    }

    /** {@code setComponent(left)} of those versions. */
    public static void set(ServerChatEvent event, java.util.function.Supplier<Component> made, Component left) {
        if (left != null && OWN.replace(event, left) != null) return;
        Component[] given = GIVEN.remove(event);
        Component was = given != null ? given[0] : LINES.containsKey(event) ? null : made.get();
        answer(event, was == null ? line(event) : was, left);
    }

    /** The line a mod of another legacy version put in place of the game's, null when none did. */
    public static Component line(ServerChatEvent event) {
        Component own = OWN.get(event);
        return own != null ? own : LINES.get(event);
    }

    /** What the mods of one version left of the line they were given; null: nothing is to be sent. */
    public static void answer(ServerChatEvent event, Component given, Component left) {
        if (left == null) {
            event.setCanceled(true);
        } else if (!left.equals(given) && OWN.replace(event, left) == null) {
            Component words = LINES.containsKey(event) ? null : words(given, left);
            if (words != null) event.setMessage(words);
            else LINES.put(event, left);
        }
    }

    /** The words of a line that differs from the one given in nothing else, null when it does. */
    static Component words(Component given, Component left) {
        if (!(given.getContents() instanceof TranslatableContents a) || !(left.getContents() instanceof TranslatableContents b)) return null;
        if (!KEY.equals(a.getKey()) || !KEY.equals(b.getKey()) || a.getArgs().length != 2 || b.getArgs().length != 2) return null;
        if (!left.getSiblings().isEmpty() || !left.getStyle().equals(given.getStyle()) || !a.getArgs()[0].equals(b.getArgs()[0])) return null;
        return b.getArgs()[1] instanceof Component c ? c : Component.literal(String.valueOf(b.getArgs()[1])).withStyle(Style.EMPTY);
    }

    static ChatType.Bound bound(Component name) {
        return new ChatType.Bound(Holder.direct(LINE_TYPE), name, Optional.empty());
    }

    /** On the client: whether a message is a player's line that a mod of the server wrote anew. The event itself calls it one of the system, as nobody signed it. */
    public static boolean isLine(ChatType.Bound type) {
        return type != null && type.chatType().value().equals(LINE_TYPE);
    }

    /** On the client: the message as the server's mod wrote it, without the chat type's wrapping. */
    public static Component received(ChatType.Bound type, Component message) {
        return isLine(type) && message.getSiblings().isEmpty() && message.getContents() instanceof TranslatableContents t && t.getKey().equals(BARE.translationKey())
                && t.getArgs().length == 1 && t.getArgs()[0] instanceof Component line ? line : message;
    }

    private static void send(ServerChatEvent event) {
        if (OWN.containsKey(event)) return;
        Component[] given = GIVEN.remove(event);
        if (given != null && !event.isCanceled() && !LINES.containsKey(event)) answer(event, given[0], given[1]);
        Component line = LINES.remove(event);
        if (line == null || event.isCanceled()) return;
        event.setCanceled(true);
        ServerPlayer player = event.getPlayer();
        player.server.sendSystemMessage(line); // the console
        ChatType.Bound type = bound(player.getDisplayName());
        // not to a player who hid chat, as with any other line of a player
        for (ServerPlayer p : player.server.getPlayerList().getPlayers()) p.sendChatMessage(new OutgoingChatMessage.Disguised(line), false, type);
        if (player.connection != null) player.connection.detectRateSpam();
    }
}
