package org.kylebeep.legacyconnector.mixin;

import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.Gui;
import org.kylebeep.legacyconnector.v1_18_2.client.gui.ChatListener1182;
import org.kylebeep.legacyconnector.v1_18_2.client.gui.ChatListeners1182;
import org.kylebeep.legacyconnector.v1_18_2.migrate.LegacyChatType1182;
import org.spongepowered.asm.mixin.Mixin;

/** Gives the Gui its 1.18.2 {@code chatListeners} back ({@link ChatListeners1182}). Applied first, so that mods' mixins find the field. */
@Mixin(value = Gui.class, priority = 100)
public abstract class GuiChatListeners1182Mixin {
    private final Map<LegacyChatType1182, List<ChatListener1182>> chatListeners = ChatListeners1182.byType();
}
