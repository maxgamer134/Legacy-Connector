package org.kylepitcock.legacyconnector.mixin;

import org.kylepitcock.legacyconnector.v1_12_2.bridge.SwapTarget1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** Holds the {@link org.kylepitcock.legacyconnector.v1_12_2.bridge.VanillaSwap1122} of a vanilla effect a 1.12.2 mod's object replaced in the registry. */
@Mixin(net.minecraft.world.effect.MobEffect.class)
public abstract class VanillaSwapEffect1122Mixin implements SwapTarget1122 {
    @Unique
    private volatile Object legacyconnector$swap;

    @Override
    public Object legacyconnector$swap1122() {
        return legacyconnector$swap;
    }

    @Override
    public void legacyconnector$setSwap1122(Object swap) {
        legacyconnector$swap = swap;
    }
}
