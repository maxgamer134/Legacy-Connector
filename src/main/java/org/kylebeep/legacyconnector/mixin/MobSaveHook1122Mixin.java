package org.kylebeep.legacyconnector.mixin;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Mob;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesWhole1122.Saved;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Coremod hook sites {@code CoremodSitesWhole1122.Saved.MOB_WRITES/MOB_READS}: 1.12.2's {@code EntityLiving.writeEntityToNBT} and {@code readEntityFromNBT}.
 * Applied only when a coremod hooks one ({@code LegacyMixinPlugin.ONLY_WITH_HOOK}).
 */
@CoremodHook
@Mixin(Mob.class)
public abstract class MobSaveHook1122Mixin {
    @Inject(method = "addAdditionalSaveData", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$coremodWrite1122(CompoundTag tag, CallbackInfo ci) {
        if (Saved.starts(Saved.MOB_WRITES, (Mob) (Object) this, tag)) ci.cancel();
    }

    @Inject(method = "addAdditionalSaveData", at = @At("TAIL"), require = 0)
    private void legacyconnector$coremodWrite1122Ends(CompoundTag tag, CallbackInfo ci) {
        Saved.ends(Saved.MOB_WRITES, (Mob) (Object) this, tag);
    }

    @Inject(method = "readAdditionalSaveData", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$coremodRead1122(CompoundTag tag, CallbackInfo ci) {
        if (Saved.starts(Saved.MOB_READS, (Mob) (Object) this, tag)) ci.cancel();
    }

    @Inject(method = "readAdditionalSaveData", at = @At("TAIL"), require = 0)
    private void legacyconnector$coremodRead1122Ends(CompoundTag tag, CallbackInfo ci) {
        Saved.ends(Saved.MOB_READS, (Mob) (Object) this, tag);
    }
}
