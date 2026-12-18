package org.kylepitcock.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.server.PlayerAdvancements;
import net.minecraft.server.level.ServerPlayer;
import org.kylepitcock.legacyconnector.mixinplugin.CoremodHook;
import org.kylepitcock.legacyconnector.v1_12_2.bridge.CoremodSitesGame1122b;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Coremod hook sites (generic, {@code CoremodSitesGame1122b}): 1.12.2's PlayerAdvancements.grantCriterion (last thing) is 1.21's award; its
 * shouldBeVisible is decided per node by AdvancementVisibilityEvaluator, for the player whose tree updateTreeVisibility updates. A no-op without hooks.
 */
@CoremodHook
@Mixin(PlayerAdvancements.class)
public abstract class AdvancementHook1122Mixin {
    @Shadow
    private ServerPlayer player;

    @Shadow
    public abstract AdvancementProgress getOrStartProgress(AdvancementHolder advancement);

    @Inject(method = "award", at = @At("RETURN"), require = 0)
    private void legacyconnector$coremodCriterionAwarded(AdvancementHolder advancement, String criterion, CallbackInfoReturnable<Boolean> cir) {
        if (CoremodSitesGame1122b.CRITERION_AWARDED.listed()) CoremodSitesGame1122b.criterionAwarded(player, advancement, getOrStartProgress(advancement));
    }

    @WrapOperation(method = "updateTreeVisibility", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/advancements/AdvancementVisibilityEvaluator;evaluateVisibility(Lnet/minecraft/advancements/AdvancementNode;"
                    + "Ljava/util/function/Predicate;Lnet/minecraft/server/advancements/AdvancementVisibilityEvaluator$Output;)V"), require = 0)
    private void legacyconnector$coremodVisibilityOwner(net.minecraft.advancements.AdvancementNode root, java.util.function.Predicate<?> done,
            net.minecraft.server.advancements.AdvancementVisibilityEvaluator.Output output, Operation<Void> original) {
        if (!CoremodSitesGame1122b.VISIBILITY.listed()) {
            original.call(root, done, output);
            return;
        }
        CoremodSitesGame1122b.evaluatingFor((PlayerAdvancements) (Object) this, player);
        try {
            original.call(root, done, output);
        } finally {
            CoremodSitesGame1122b.evaluatingFor(null, null);
        }
    }
}
