package org.kylebeep.legacyconnector.mixin;

import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.block.LightningRodBlock;
import net.minecraft.world.phys.BlockHitResult;
import org.kylebeep.legacyconnector.v1_20_1.migrate.AskedOverrides1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 1.20.1's lightning rod asked a thrown trident's {@code isChanneling()}; 1.21.1's has no {@code onProjectileHit}, the enchantment's own data strikes it. */
@Mixin(Projectile.class)
public abstract class OldChannelingRod1201Mixin {
    @Inject(method = "onHitBlock", at = @At("TAIL"))
    private void legacyconnector$strikeRod(BlockHitResult result, CallbackInfo ci) {
        if (!((Object) this instanceof AskedOverrides1201.Channeling)) return;
        Projectile self = (Projectile) (Object) this;
        if (self.level().getBlockState(result.getBlockPos()).getBlock() instanceof LightningRodBlock) AskedOverrides1201.strikesRod(self, self.level(), result.getBlockPos());
    }
}
