package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.animal.equine.AbstractChestedHorse;
import org.kylebeep.legacyconnector.v1_20_1.LoadGuard1201;
import org.kylebeep.legacyconnector.v1_20_1.migrate.HorseSlots1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * The chest of a mod's horse is saved with the slot numbers of 1.20.1 (from 2; 1.21.1 counts from 0). Such horses save and load the same list again
 * themselves with the old numbers, so with the new ones every item came back twice, in two places ({@link HorseSlots1201}).
 */
@Mixin(AbstractChestedHorse.class)
public abstract class ChestedHorseLegacySlots1201Mixin {
    @ModifyArg(method = "addAdditionalSaveData", at = @At(value = "INVOKE", target = "Lnet/minecraft/nbt/CompoundTag;putByte(Ljava/lang/String;B)V"),
            index = 1, require = 0)
    private byte legacyconnector$savedSlot(byte slot) {
        return LoadGuard1201.hostedModOf(this.getClass()) == null ? slot : HorseSlots1201.saved(slot);
    }

    @ModifyExpressionValue(method = "readAdditionalSaveData", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/nbt/CompoundTag;getByte(Ljava/lang/String;)B"), require = 0)
    private byte legacyconnector$loadedSlot(byte slot, CompoundTag compound) {
        return LoadGuard1201.hostedModOf(this.getClass()) == null ? slot : HorseSlots1201.loaded(slot, org.kylebeep.legacyconnector.core.OldNbt.list(compound, "Items", 10));
    }
}
