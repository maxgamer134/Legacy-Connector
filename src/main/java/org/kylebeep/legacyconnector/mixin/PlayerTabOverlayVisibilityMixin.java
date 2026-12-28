package org.kylebeep.legacyconnector.mixin;

import net.minecraft.util.Util;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import org.kylebeep.legacyconnector.core.TabListVisibility;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Records when the player list opens, as the 1.19.2 {@code visibilityId} field did ({@link TabListVisibility}). */
@Mixin(PlayerTabOverlay.class)
public abstract class PlayerTabOverlayVisibilityMixin implements TabListVisibility.Holder {
    @Shadow
    private boolean visible;

    @Unique
    private long legacyconnector$visibilityId;

    @Inject(method = "setVisible", at = @At("HEAD"))
    private void legacyconnector$recordOpened(boolean visible, CallbackInfo ci) {
        if (visible && !this.visible) legacyconnector$visibilityId = Util.getMillis();
    }

    @Override
    public long legacyconnector$visibilityId() {
        return legacyconnector$visibilityId;
    }
}
