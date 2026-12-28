package org.kylebeep.legacyconnector.mixin;

import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.Identifier;
import org.kylebeep.legacyconnector.v1_7_10.client.LegacyGuiSheets;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A legacy vanilla GUI sheet asked for by name is composed before the lookup finds nothing ({@link LegacyGuiSheets}). */
@Mixin(TextureManager.class)
public abstract class TextureManagerLegacySheetsMixin {
    @Inject(method = "getTexture(Lnet/minecraft/resources/Identifier;)Lnet/minecraft/client/renderer/texture/AbstractTexture;", at = @At("HEAD"))
    private void legacyconnector$composeLegacySheet(Identifier location, CallbackInfoReturnable<?> cir) {
        LegacyGuiSheets.ensure(location);
    }
}
