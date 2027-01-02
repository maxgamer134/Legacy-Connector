package org.kylebeep.legacyconnector.v1_18_2.client.gui;

import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.network.chat.Component;
import org.kylebeep.legacyconnector.v1_18_2.migrate.LegacyChatType1182;

/**
 * 1.16 to 1.18.2's {@code Gui.chatListeners}: the listeners of each kind of chat message, which mods added their own to (a villager's voice). The layer's
 * Gui has the field again ({@code GuiChatListeners1182Mixin}) and the chat tells the listeners of what it shows.
 */
public final class ChatListeners1182 {
    private ChatListeners1182() {}

    private static final Map<LegacyChatType1182, List<ChatListener1182>> BY_TYPE = new EnumMap<>(LegacyChatType1182.class);
    private static boolean reported;

    static {
        for (LegacyChatType1182 type : LegacyChatType1182.values()) BY_TYPE.put(type, new CopyOnWriteArrayList<>());
    }

    /** The map the Gui's field holds. */
    public static Map<LegacyChatType1182, List<ChatListener1182>> byType() {
        return BY_TYPE;
    }

    /** Tells the listeners of {@code type}; one that fails does not stop the chat. */
    public static void heard(LegacyChatType1182 type, Component message, UUID sender) {
        for (ChatListener1182 listener : BY_TYPE.get(type)) {
            try {
                listener.handle(type, message, sender);
            } catch (RuntimeException | LinkageError e) {
                if (!reported) LogUtils.getLogger().warn("Legacy Connector: a mod's chat listener failed (logged once)", e);
                reported = true;
            }
        }
    }
}
