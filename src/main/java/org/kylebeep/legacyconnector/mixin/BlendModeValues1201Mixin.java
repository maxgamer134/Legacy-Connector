package org.kylebeep.legacyconnector.mixin;

import com.mojang.blaze3d.shaders.BlendMode;
import org.kylebeep.legacyconnector.v1_20_1.migrate.Blend1201;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** The values of a blend mode a 1.20.1 mod made itself, for {@link Blend1201#apply}. */
@Mixin(BlendMode.class)
public abstract class BlendModeValues1201Mixin implements Blend1201.Values {
    @Shadow private static BlendMode lastApplied;
    @Shadow @Final private int srcColorFactor;
    @Shadow @Final private int srcAlphaFactor;
    @Shadow @Final private int dstColorFactor;
    @Shadow @Final private int dstAlphaFactor;
    @Shadow @Final private int blendFunc;
    @Shadow @Final private boolean separateBlend;
    @Shadow @Final private boolean opaque;

    @Override
    public Blend1201.Mode legacyconnector$mode1201() {
        return new Blend1201.Mode(opaque, separateBlend, srcColorFactor, dstColorFactor, srcAlphaFactor, dstAlphaFactor, blendFunc);
    }

    @Override
    public void legacyconnector$forgetLast1201() {
        lastApplied = null;
    }
}
