package org.kylebeep.legacyconnector.mixin.embeddium;

import org.kylebeep.legacyconnector.v1_7_10.client.OwnLight;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * PACK COMPAT (Embeddium 1.0, mod id "embeddium"; not legacy code): {@code SodiumOwnLightMixin} for Embeddium, whose chunks and items join a corner's own light
 * with the world's in this one method.
 */
@Pseudo
@Mixin(targets = "org.embeddedt.embeddium.impl.util.ModelQuadUtil", remap = false)
public abstract class EmbeddiumOwnLightMixin {
    @ModifyVariable(method = "mergeBakedLight(II)I", at = @At("HEAD"), argsOnly = true, ordinal = 1, remap = false, require = 0)
    private static int legacyconnector$ownLight(int world, int baked, int same) {
        return OwnLight.is(baked) ? baked : world;
    }
}
