package org.kylebeep.legacyconnector.mixin;

import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.server.PlayerAdvancements;
import net.minecraft.server.level.ServerPlayer;
import org.kylebeep.legacyconnector.core.EarnedUnseen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Old mods hear of every earned advancement, also of one without a display ({@link EarnedUnseen}). */
@Mixin(PlayerAdvancements.class)
public abstract class PlayerAdvancementsEarnedMixin {
    @Shadow
    private ServerPlayer player;

    @Inject(method = "award", at = @At(value = "INVOKE", target = "Ljava/util/Optional;ifPresent(Ljava/util/function/Consumer;)V", shift = At.Shift.AFTER))
    private void legacyconnector$earnedUnseen(AdvancementHolder advancement, String criterion, CallbackInfoReturnable<Boolean> cir) {
        EarnedUnseen.earned(player, advancement);
    }
}
