package org.kylebeep.legacyconnector.mixin;

import net.minecraft.client.gui.screens.worldselection.OptimizeWorldScreen;
import org.kylebeep.legacyconnector.core.UnreadWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** "Optimize World" writes {@code level.dat} of a world nobody opened ({@link UnreadWorld}). */
@Mixin(OptimizeWorldScreen.class)
public abstract class OptimizeWorldScreenUnreadMixin {
    @Inject(method = "create", at = @At("HEAD"))
    private static void legacyconnector$unread(CallbackInfoReturnable<OptimizeWorldScreen> cir) {
        UnreadWorld.optimizing();
    }
}
