package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import org.kylebeep.legacyconnector.core.client.CameraOverlays;
import org.kylebeep.legacyconnector.core.client.CameraOverlays.Part;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The parts of the camera layer that were overlays of their own in Forge up to 1.20.1: their events come between them, and one a mod cancelled is not drawn. */
@Mixin(Gui.class)
public abstract class GuiCameraOverlaysMixin {
    /** The spyglass' zoom, worked out in every frame. */
    @Inject(method = "renderCameraOverlays", at = @At(value = "INVOKE", ordinal = 0, target = "Lnet/minecraft/client/DeltaTracker;getGameTimeDeltaTicks()F"), require = 0)
    private void legacyconnector$toSpyglass(GuiGraphicsExtractor graphics, DeltaTracker delta, CallbackInfo ci) {
        CameraOverlays.reach(Part.SPYGLASS);
    }

    /** The helmet is looked at in first person without a spyglass; otherwise the frost comes next. */
    @Inject(method = "renderCameraOverlays", at = @At(value = "INVOKE", ordinal = 0, target = "Lnet/minecraft/world/entity/player/Inventory;getArmor(I)Lnet/minecraft/world/item/ItemStack;"), require = 0)
    private void legacyconnector$toHelmet(GuiGraphicsExtractor graphics, DeltaTracker delta, CallbackInfo ci) {
        CameraOverlays.reach(Part.HELMET);
    }

    /** How frozen the player is. */
    @Inject(method = "renderCameraOverlays", at = @At(value = "INVOKE", ordinal = 0, target = "Lnet/minecraft/client/player/LocalPlayer;getTicksFrozen()I"), require = 0)
    private void legacyconnector$toFrost(GuiGraphicsExtractor graphics, DeltaTracker delta, CallbackInfo ci) {
        CameraOverlays.reach(Part.FROSTBITE);
    }

    /** The portal's strength between two ticks. */
    @Inject(method = "renderCameraOverlays", at = @At(value = "INVOKE", ordinal = 0, target = "Lnet/minecraft/client/DeltaTracker;getGameTimeDeltaPartialTick(Z)F"), require = 0)
    private void legacyconnector$toPortal(GuiGraphicsExtractor graphics, DeltaTracker delta, CallbackInfo ci) {
        CameraOverlays.reach(Part.PORTAL);
    }

    @WrapOperation(method = "renderCameraOverlays", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/Gui;renderVignette(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/world/entity/Entity;)V"), require = 0)
    private void legacyconnector$vignette(Gui self, GuiGraphicsExtractor graphics, Entity camera, Operation<Void> original) {
        if (!CameraOverlays.cancelled(Part.VIGNETTE)) original.call(self, graphics, camera);
    }

    @WrapOperation(method = "renderCameraOverlays", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/Gui;renderSpyglassOverlay(Lnet/minecraft/client/gui/GuiGraphicsExtractor;F)V"), require = 0)
    private void legacyconnector$spyglass(Gui self, GuiGraphicsExtractor graphics, float scale, Operation<Void> original) {
        if (!CameraOverlays.cancelled(Part.SPYGLASS)) original.call(self, graphics, scale);
    }

    @WrapOperation(method = "renderCameraOverlays", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/client/gui/Gui;renderTextureOverlay(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/resources/Identifier;F)V"), require = 0)
    private void legacyconnector$pumpkin(Gui self, GuiGraphicsExtractor graphics, Identifier texture, float alpha, Operation<Void> original) {
        if (!CameraOverlays.cancelled(Part.HELMET)) original.call(self, graphics, texture, alpha);
    }

    @WrapOperation(method = "renderCameraOverlays", at = @At(value = "INVOKE",
            target = "Lnet/neoforged/neoforge/client/extensions/common/IClientItemExtensions;renderHelmetOverlay(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/DeltaTracker;)V"), require = 0)
    private void legacyconnector$helmet(IClientItemExtensions item, ItemStack stack, Player player, GuiGraphicsExtractor graphics, DeltaTracker partialTick,
            Operation<Void> original) {
        if (!CameraOverlays.cancelled(Part.HELMET)) original.call(item, stack, player, graphics, partialTick);
    }

    @WrapOperation(method = "renderCameraOverlays", at = @At(value = "INVOKE", ordinal = 1,
            target = "Lnet/minecraft/client/gui/Gui;renderTextureOverlay(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/resources/Identifier;F)V"), require = 0)
    private void legacyconnector$frost(Gui self, GuiGraphicsExtractor graphics, Identifier texture, float alpha, Operation<Void> original) {
        if (!CameraOverlays.cancelled(Part.FROSTBITE)) original.call(self, graphics, texture, alpha);
    }

    @WrapOperation(method = "renderCameraOverlays", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/Gui;renderPortalOverlay(Lnet/minecraft/client/gui/GuiGraphicsExtractor;F)V"), require = 0)
    private void legacyconnector$portal(Gui self, GuiGraphicsExtractor graphics, float alpha, Operation<Void> original) {
        if (!CameraOverlays.cancelled(Part.PORTAL)) original.call(self, graphics, alpha);
    }
}
