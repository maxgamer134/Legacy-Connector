package org.kylebeep.legacyconnector.mixin;

import net.minecraft.client.multiplayer.chat.GuiMessage;
import org.kylebeep.legacyconnector.v1_18_2.migrate.ChatHud1182;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** The put-back work point of the 1.16-1.18.2 constructor and the line a message stands for ({@link ChatHud1182}). */
@Mixin(value = GuiMessage.class, priority = 100)
public abstract class GuiMessageLegacy1182Mixin implements ChatHud1182.Constructed, ChatHud1182.OwnLine {
    @Unique
    private GuiMessage.Line legacyconnector$line;

    @Override
    public void lc$constructed(int addedTime, Object text, int id) {
    }

    @Override
    public GuiMessage.Line lc$line() {
        return this.legacyconnector$line;
    }

    @Override
    public void lc$line(GuiMessage.Line line) {
        this.legacyconnector$line = line;
    }
}
