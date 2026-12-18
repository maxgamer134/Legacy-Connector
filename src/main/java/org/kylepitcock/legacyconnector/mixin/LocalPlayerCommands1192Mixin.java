package org.kylepitcock.legacyconnector.mixin;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import org.kylepitcock.legacyconnector.v1_19_2.migrate.ChatCommands1192;
import org.spongepowered.asm.mixin.Mixin;

/**
 * 1.19.2's {@code LocalPlayer.commandSigned} / {@code commandUnsigned}, put back so that 1.19.2 mods' injections into them still have a target ({@code E} rows
 * of {@code forward/1.20.1/mixin-targets.tsv}); the connection's command methods run through them ({@link ChatCommands1192}). Applied before mods' mixins.
 */
@Mixin(value = LocalPlayer.class, priority = 100)
public abstract class LocalPlayerCommands1192Mixin implements ChatCommands1192.Player {
    @Override
    public void commandSigned(String command, Component preview) {
        ChatCommands1192.sendSigned((LocalPlayer) (Object) this, command);
    }

    @Override
    public boolean commandUnsigned(String command) {
        return ChatCommands1192.sendUnsigned((LocalPlayer) (Object) this, command);
    }
}
