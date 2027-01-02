package org.kylebeep.legacyconnector.v1_18_2.client.gui;

import java.util.UUID;
import net.minecraft.network.chat.Component;
import org.kylebeep.legacyconnector.v1_18_2.migrate.LegacyChatType1182;

/**
 * Minecraft 1.18.2's {@code ChatListener} (gone since 1.19), which a mod implements to hear chat (a villager's voice). The game no longer calls
 * it; a mod that calls its own listener keeps working, and its class loads again.
 */
public interface ChatListener1182 {
    void handle(LegacyChatType1182 type, Component message, UUID sender);
}
