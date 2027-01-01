package org.kylebeep.legacyconnector.mixin.embeddium;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.resources.ResourceLocation;
import org.kylebeep.legacyconnector.core.glsl.ExpFogSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** PACK COMPAT (Embeddium 1.0, mod id "embeddium"; not legacy code): {@code SodiumExpFogMixin} at Embeddium's place for it. */
@Pseudo
@Mixin(targets = "org.embeddedt.embeddium.impl.gl.shader.ShaderLoader", remap = false)
public abstract class EmbeddiumExpFogMixin {
    @ModifyReturnValue(method = "getShaderSource(Lnet/minecraft/resources/ResourceLocation;)Ljava/lang/String;", at = @At("RETURN"), remap = false,
            require = 0)
    private static String legacyconnector$expFog(String source, ResourceLocation name) {
        return ExpFogSource.transform(source, ExpFogSource.SODIUM_TERRAIN);
    }
}
