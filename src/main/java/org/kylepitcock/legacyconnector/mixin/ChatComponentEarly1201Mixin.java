package org.kylepitcock.legacyconnector.mixin;

import java.util.Collection;
import java.util.List;
import net.minecraft.client.CommandHistory;
import net.minecraft.client.gui.components.ChatComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * A chat window made while mods load (a 1.20.1 mod's HUD overlay extending {@code Gui}, built from its item's {@code initializeClient}, which NeoForge
 * runs inside Minecraft's constructor): 1.21.1's chat window copies the command history, which Minecraft creates later in its constructor; 1.20.1's did not
 * read it. A history that does not exist yet is empty. Minecraft's own chat window is made after it, so nothing changes for it.
 */
@Mixin(ChatComponent.class)
public abstract class ChatComponentEarly1201Mixin {
    @Redirect(method = "<init>", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/CommandHistory;history()Ljava/util/Collection;"), require = 0)
    private Collection<String> legacyconnector$historyOrEmpty(CommandHistory history) {
        return history == null ? List.of() : history.history();
    }
}
