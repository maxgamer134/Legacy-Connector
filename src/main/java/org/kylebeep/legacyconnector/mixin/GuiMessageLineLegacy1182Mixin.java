package org.kylebeep.legacyconnector.mixin;

import net.minecraft.client.multiplayer.chat.GuiMessage;
import org.kylebeep.legacyconnector.v1_18_2.migrate.ChatHud1182;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** The one message that stands for this line in 1.18.2 mods' eyes ({@link ChatHud1182}). */
@Mixin(value = GuiMessage.Line.class, priority = 100)
public abstract class GuiMessageLineLegacy1182Mixin implements ChatHud1182.OwnMessage {
    @Unique
    private GuiMessage legacyconnector$message;

    @Override
    public GuiMessage lc$message() {
        return this.legacyconnector$message;
    }

    @Override
    public void lc$message(GuiMessage message) {
        this.legacyconnector$message = message;
    }
}
