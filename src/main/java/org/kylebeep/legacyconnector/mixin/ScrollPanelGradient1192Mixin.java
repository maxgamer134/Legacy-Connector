package org.kylebeep.legacyconnector.mixin;

import com.mojang.blaze3d.vertex.Tesselator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.neoforged.neoforge.client.gui.widget.ScrollPanel;
import org.kylebeep.legacyconnector.v1_19_2.migrate.ScrollPanels1192;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A Forge 1.19.2 scroll panel's background: its own gradient while a world is open, as 1.19.2 drew it (ScrollPanels1192). */
@Mixin(value = ScrollPanel.class, remap = false)
public abstract class ScrollPanelGradient1192Mixin {
    @Shadow @Final protected int width;
    @Shadow @Final protected int height;
    @Shadow @Final protected int top;
    @Shadow @Final protected int left;

    @Inject(method = "drawBackground", at = @At("HEAD"), cancellable = true)
    private void legacyconnector$gradient1192(GuiGraphicsExtractor graphics, Tesselator tess, float partialTick, CallbackInfo ci) {
        int[] gradient = ScrollPanels1192.gradientOf(this);
        if (gradient == null || Minecraft.getInstance().level == null) return;
        graphics.fillGradient(left, top, left + width, top + height, gradient[0], gradient[1]);
        ci.cancel();
    }
}
