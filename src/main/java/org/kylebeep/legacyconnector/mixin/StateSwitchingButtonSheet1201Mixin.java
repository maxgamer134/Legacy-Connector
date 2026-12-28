package org.kylebeep.legacyconnector.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.StateSwitchingButton;
import org.kylebeep.legacyconnector.v1_20_1.migrate.StateSheet1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A button a translated mod gave a texture region (1.20.1's {@code initTextureValues}) draws that region instead of sprites ({@link StateSheet1201}). */
@Mixin(StateSwitchingButton.class)
public abstract class StateSwitchingButtonSheet1201Mixin implements StateSheet1201.Slot {
    @Unique
    private StateSheet1201 legacyconnector$sheet;

    @Override
    public StateSheet1201 legacyconnector$sheet() {
        return legacyconnector$sheet;
    }

    @Override
    public void legacyconnector$setSheet(StateSheet1201 sheet) {
        legacyconnector$sheet = sheet;
    }

    @Inject(method = "renderWidget", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$drawSheet(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        if (legacyconnector$sheet != null && legacyconnector$sheet.draw(graphics, (StateSwitchingButton) (Object) this)) ci.cancel();
    }
}
