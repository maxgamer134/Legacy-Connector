package org.kylebeep.legacyconnector.mixin;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.renderer.texture.HttpTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * Reaches {@code HttpTexture.processLegacySkin}, a static method until 1.16 that 1.21.1 declares as an instance method, for
 * {@code ClientCompat.processLegacySkin}: a legacy mod's static invoker of the old method calls that helper.
 */
@Mixin(HttpTexture.class)
public interface HttpTextureLegacySkinAccess {
    @Invoker("processLegacySkin")
    NativeImage legacyconnector$processLegacySkin(NativeImage image);

    /** Whether the downloaded picture has arrived; before, the texture holds the default skin. */
    @Accessor("uploaded")
    boolean legacyconnector$uploaded();
}
