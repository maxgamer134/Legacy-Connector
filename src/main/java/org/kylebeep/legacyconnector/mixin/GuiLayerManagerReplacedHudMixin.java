package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.LayeredDraw;
import net.neoforged.neoforge.client.gui.GuiLayerManager;
import org.kylebeep.legacyconnector.v1_12_2.client.Hud1122;
import org.kylebeep.legacyconnector.v1_7_10.client.ReplacedHud1710;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * An old mod's own HUD in place of the game's (1.12.2 and 1.8.9: {@link Hud1122#drawLayers}, 1.7.10: {@link ReplacedHud1710#drawLayers}): between the events around the HUD, which other mods draw in, and
 * with the layers other mods registered. Nothing changes while no mod has put one in.
 */
@Mixin(GuiLayerManager.class)
public abstract class GuiLayerManagerReplacedHudMixin {
    @WrapOperation(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/neoforged/neoforge/client/gui/GuiLayerManager;renderInner(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/DeltaTracker;)V"), require = 0)
    private void legacyconnector$ownHud(GuiLayerManager self, GuiGraphics graphics, DeltaTracker partialTick, Operation<Void> original) {
        float partial = partialTick.getGameTimeDeltaPartialTick(false);
        ReplacedHud1710.drawLayers(graphics, partial,
                () -> Hud1122.drawLayers(graphics, partial, () -> original.call(self, graphics, partialTick)));
    }

    @WrapOperation(method = "renderInner", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/LayeredDraw$Layer;render(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/DeltaTracker;)V"), require = 0)
    private void legacyconnector$leftOut(LayeredDraw.Layer body, GuiGraphics graphics, DeltaTracker partialTick, Operation<Void> original,
            @Local GuiLayerManager.NamedLayer layer) {
        if (Hud1122.leavesOut(layer.name()) || ReplacedHud1710.leavesOut(layer.name())) return;
        Hud1122.beforeLayer();
        ReplacedHud1710.beforeLayer();
        original.call(body, graphics, partialTick);
    }
}
