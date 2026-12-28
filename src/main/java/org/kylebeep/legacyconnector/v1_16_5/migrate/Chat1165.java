package org.kylebeep.legacyconnector.v1_16_5.migrate;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.network.chat.Component;

/**
 * 1.16's chat messages with an id (rendering and client, session mc1165-render, round 3): {@code addMessage(component, id)} replaced the previous message
 * of that id and {@code removeById(id)} took it away (status lines that update in place). 1.19 dropped the ids; the message objects the chat holds are
 * remembered per id here, so a later message or a removal finds them in the chat's own list.
 */
public final class Chat1165 {
    private Chat1165() {}

    private static final Map<ChatComponent, Map<Integer, List<GuiMessage>>> BY_ID = Collections.synchronizedMap(new WeakHashMap<>());

    /** {@code addMessage(component, id)}: id 0 is a plain message; another id first removes the earlier message of that id. */
    public static void addMessage(ChatComponent chat, Component message, int id) {
        if (id != 0) removeById(chat, id);
        chat.addMessage(message);
        if (id == 0 || chat.allMessages.isEmpty()) return;
        // the chat puts a new message first (and may drop the oldest past its limit)
        GuiMessage added = chat.allMessages.get(0);
        BY_ID.computeIfAbsent(chat, c -> new java.util.HashMap<>()).computeIfAbsent(id, i -> new ArrayList<>()).add(added);
    }

    /** {@code addMessage(component, id, tick, onlyTrim)} of 1.16 (the private one mods opened): the tick and the trim flag are the chat's own business now. */
    public static void addMessage(ChatComponent chat, Component message, int id, int tick, boolean onlyTrim) {
        addMessage(chat, message, id);
    }

    /** {@code removeById(id)}: removes the messages added with that id. */
    public static void removeById(ChatComponent chat, int id) {
        Map<Integer, List<GuiMessage>> ids = BY_ID.get(chat);
        List<GuiMessage> gone = ids != null ? ids.remove(id) : null;
        if (gone == null || gone.isEmpty()) return;
        boolean changed = chat.allMessages.removeIf(m -> gone.stream().anyMatch(g -> g == m));
        if (changed) chat.refreshTrimmedMessages();
    }
}
