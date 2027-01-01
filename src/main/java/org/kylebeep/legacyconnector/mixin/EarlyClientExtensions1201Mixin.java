package org.kylebeep.legacyconnector.mixin;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import org.kylebeep.legacyconnector.v1_20_1.client.EarlyClientExtensions1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Asks hosted blocks, items and mob effects for their client extensions where Forge up to 1.20.1 did: {@link EarlyClientExtensions1201}. */
@Mixin({Item.class, Block.class, MobEffect.class})
public abstract class EarlyClientExtensions1201Mixin {
    @Inject(method = "<init>", at = @At("RETURN"))
    private void legacyconnector$askAsForgeDid(CallbackInfo ci) {
        EarlyClientExtensions1201.construct(this);
    }
}
