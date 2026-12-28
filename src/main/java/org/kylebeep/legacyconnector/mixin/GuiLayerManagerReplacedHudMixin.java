package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.LayeredDraw;
import net.neoforged.neoforge.client.gui.GuiLayerManager;
import org.kylebeep.legacyconnector.v1_12_2.client.Hud1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * A 1.12.2 or 1.8.9 mod's own HUD in place of the game's (see {@link Hud1122#drawLayers}): between the events around the HUD, which other mods draw in, and
 * with the layers other mods registered. Nothing changes while no mod has put one in.
 */
@Mixin(GuiLayerManager.class)
public abstract class GuiLayerManagerReplacedHudMixin {
    @WrapOperation(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/neoforged/neoforge/client/gui/GuiLayerManager;renderInner(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/DeltaTracker;)V"), require = 0)
    private void legacyconnector$ownHud(GuiLayerManager self, GuiGraphicsExtractor graphics, DeltaTracker partialTick, Operation<Void> original) {
        Hud1122.drawLayers(graphics, partialTick.getGameTimeDeltaPartialTick(false), () -> original.call(self, graphics, partialTick));
    }

    @WrapOperation(method = "renderInner", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/LayeredDraw$Layer;render(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/DeltaTracker;)V"), require = 0)
    private void legacyconnector$leftOut(LayeredDraw.Layer body, GuiGraphicsExtractor graphics, DeltaTracker partialTick, Operation<Void> original,
            @Local GuiLayerManager.NamedLayer layer) {
        if (!Hud1122.leavesOut(layer.name())) original.call(body, graphics, partialTick);
    }
}
