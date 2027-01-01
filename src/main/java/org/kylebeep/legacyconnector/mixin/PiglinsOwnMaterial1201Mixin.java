package org.kylebeep.legacyconnector.mixin;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterials;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.extensions.IItemExtension;
import org.kylebeep.legacyconnector.v1_20_1.migrate.ArmorCompat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Forge 1.16.5 to 1.20.1 asked {@code getMaterial()} whether piglins take a piece for gold: a mod's override counts ({@link ArmorCompat#askedHolder}). */
@Mixin(IItemExtension.class)
public interface PiglinsOwnMaterial1201Mixin {
    @Inject(method = "makesPiglinsNeutral", at = @At("RETURN"), cancellable = true, require = 0)
    private void legacyconnector$ownMaterial(ItemStack stack, LivingEntity wearer, CallbackInfoReturnable<Boolean> cir) {
        if (stack.getItem() instanceof ArmorItem armor && ArmorCompat.hasOwnMaterial(armor)) {
            cir.setReturnValue(ArmorCompat.askedHolder(armor) == ArmorMaterials.GOLD);
        }
    }
}
