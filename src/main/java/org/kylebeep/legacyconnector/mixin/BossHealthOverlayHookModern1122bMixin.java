package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.BossHealthOverlay;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesModern1122b;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Coremod hook site (generic, {@code CoremodSitesModern1122b.Client.BOSS_BARS}): 1.12.2 coremods watch the height the boss bars reach, before each next
 * bar and after the last ({@code GuiBossOverlay.renderBossHealth}, 1.21's {@code BossHealthOverlay.render}; the height is the method's second int
 * local, 12 plus the bars drawn). A no-op without such a hook.
 */
@CoremodHook
@Mixin(BossHealthOverlay.class)
public abstract class BossHealthOverlayHookModern1122bMixin {
    @Inject(method = "render", at = @At(value = "INVOKE", target = "Ljava/util/Iterator;hasNext()Z"), require = 0)
    private void legacyconnector$coremodModernBossBars(GuiGraphicsExtractor graphics, CallbackInfo ci, @Local(ordinal = 1) int height) {
        if (CoremodSitesModern1122b.Client.BOSS_BARS.listed()) CoremodSitesModern1122b.Client.bossBars(height);
    }
}
