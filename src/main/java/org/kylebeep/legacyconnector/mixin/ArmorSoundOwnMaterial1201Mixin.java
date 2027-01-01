package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.Holder;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import org.kylebeep.legacyconnector.v1_20_1.migrate.ArmorCompat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 1.16.5 to 1.20.1 took the equip sound from {@code getMaterial()}: a mod's piece that overrides it sounds like the material it names ({@link ArmorCompat#askedHolder}). */
@Mixin(ArmorItem.class)
public abstract class ArmorSoundOwnMaterial1201Mixin {
    @WrapOperation(method = "getEquipSound", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ArmorItem;getMaterial()Lnet/minecraft/core/Holder;"))
    private Holder<ArmorMaterial> legacyconnector$ownMaterial(ArmorItem item, Operation<Holder<ArmorMaterial>> original) {
        return ArmorCompat.askedHolder(item, original.call(item));
    }
}
