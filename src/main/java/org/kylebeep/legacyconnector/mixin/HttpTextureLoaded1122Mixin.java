package org.kylebeep.legacyconnector.mixin;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.HttpTexture;
import org.kylebeep.legacyconnector.v1_12_2.client.GameSkins1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Tells {@link GameSkins1122} that a downloaded picture is on the graphics card: 1.12.2 mods that asked for it earlier get it then. The texture's own
 * {@code uploaded} does not say it: the game sets it for the default skin too.
 */
@Mixin(HttpTexture.class)
public abstract class HttpTextureLoaded1122Mixin implements GameSkins1122.Download {
    @Unique
    private boolean legacyconnector$arrived;

    @Override
    public boolean legacyconnector$arrived() {
        return legacyconnector$arrived;
    }

    @Inject(method = "upload", at = @At("TAIL"), require = 0)
    private void legacyconnector$pictureArrived(NativeImage image, CallbackInfo ci) {
        legacyconnector$arrived = true;
        GameSkins1122.loaded((AbstractTexture) (Object) this);
    }
}
