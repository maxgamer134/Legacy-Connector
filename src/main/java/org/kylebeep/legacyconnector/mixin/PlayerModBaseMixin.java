package org.kylebeep.legacyconnector.mixin;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import org.kylebeep.legacyconnector.core.ModBaseValues;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A player keeps the marks of base values old mods set ({@link ModBaseValues}) over a logout. */
@Mixin(Player.class)
public abstract class PlayerModBaseMixin {
    @Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
    private void legacyconnector$saveMarks(CompoundTag tag, CallbackInfo ci) {
        ModBaseValues.save(((Player) (Object) this).getAttributes(), tag);
    }

    @Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
    private void legacyconnector$loadMarks(CompoundTag tag, CallbackInfo ci) {
        ModBaseValues.load(((Player) (Object) this).getAttributes(), tag);
    }
}
