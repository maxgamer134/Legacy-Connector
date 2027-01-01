package org.kylebeep.legacyconnector.mixin;

import net.minecraft.server.level.ServerPlayer;
import org.kylebeep.legacyconnector.v1_16_5.migrate.PlayerListeners1165;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** The listener a server's player adds to the menu it opens tells whose it is ({@link PlayerListeners1165}). */
@Mixin(targets = "net.minecraft.server.level.ServerPlayer$2")
public abstract class PlayerListener1165Mixin implements PlayerListeners1165.Owned {
    @Shadow
    @Final
    ServerPlayer this$0;

    @Override
    public ServerPlayer legacyconnector$player() {
        return this$0;
    }
}
