package org.kylebeep.legacyconnector.v1_18_2.migrate;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.event.ServerChatEvent;
import org.kylebeep.legacyconnector.core.ChatLines;

/**
 * {@code ServerChatEvent}'s component up to 1.18.2: the whole line, {@code chat.type.text} of the player's name and the words, and whatever a listener left
 * there was sent as it was. The later event holds the words alone and the game puts the name in front ({@link ChatLines}). Checked in the 1.16.5 and
 * 1.18.2 classes: 1.16.5 passed the words with their links made clickable, 1.18.2 as a plain string.
 */
public final class ChatEvent1182 {
    private ChatEvent1182() {}

    public static ServerChatEvent event(ServerPlayer player, String text, Component line) {
        return ChatLines.made(player, text, line);
    }

    /** 1.18.2's with the filtered text and line. */
    public static ServerChatEvent event(ServerPlayer player, String text, Component line, String filteredText, Component filteredLine) {
        return ChatLines.made(player, text, line);
    }

    private static boolean changed(ServerChatEvent event) {
        return !Component.literal(event.getRawText()).equals(event.getMessage());
    }

    private static Component line(ServerChatEvent event, boolean links) {
        Object words = changed(event) ? event.getMessage() : links ? CommonHooks.newChatWithLinks(event.getRawText()) : event.getRawText();
        return Component.translatable("chat.type.text", event.getPlayer().getDisplayName(), words);
    }

    public static Component getComponent(ServerChatEvent event) {
        return ChatLines.given(event, () -> line(event, false));
    }

    public static void setComponent(ServerChatEvent event, Component line) {
        ChatLines.set(event, () -> line(event, false), line);
    }

    /** Up to 1.16.5. */
    public static Component getLinkedComponent(ServerChatEvent event) {
        return ChatLines.given(event, () -> line(event, true));
    }

    public static void setLinkedComponent(ServerChatEvent event, Component line) {
        ChatLines.set(event, () -> line(event, true), line);
    }

    /** The line for players who have the text filter on. A server's filter is not asked for by the later event, so it is the same line. */
    public static Component getFilteredComponent(ServerChatEvent event) {
        return getComponent(event);
    }

    /** Only players with the text filter on were sent this one; the later game sends every player the one line, which {@link #setComponent} decides. */
    public static void setFilteredComponent(ServerChatEvent event, Component line) {}
}
