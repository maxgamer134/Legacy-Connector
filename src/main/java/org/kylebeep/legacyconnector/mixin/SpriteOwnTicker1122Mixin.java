package org.kylebeep.legacyconnector.mixin;

import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.Identifier;
import org.kylebeep.legacyconnector.v1_12_2.client.OwnSpriteTicks1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A 1.7.10 or 1.12.2 sprite class that redraws its sprite each tick does it alone: the game does not play the frames of that sprite. */
@Mixin(TextureAtlasSprite.class)
public abstract class SpriteOwnTicker1122Mixin {
    @Shadow
    public abstract SpriteContents contents();

    @Shadow
    public abstract Identifier atlasLocation();

    @Inject(method = "createTicker()Lnet/minecraft/client/renderer/texture/TextureAtlasSprite$Ticker;", at = @At("HEAD"), cancellable = true)
    private void legacyconnector$ownTicks1122(CallbackInfoReturnable<TextureAtlasSprite.Ticker> cir) {
        if (OwnSpriteTicks1122.ownsTicks(atlasLocation(), contents().name())
                || org.kylebeep.legacyconnector.v1_7_10.client.OwnSpriteTicks1710.ownsTicks(atlasLocation(), contents().name())) cir.setReturnValue(null);
    }
}
