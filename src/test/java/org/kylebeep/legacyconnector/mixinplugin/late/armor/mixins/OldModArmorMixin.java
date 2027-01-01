package org.kylebeep.legacyconnector.mixinplugin.late.armor.mixins;

import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A 1.16.5 to 1.20.1 mod that names its armour's texture in Forge's own method of the armor layer, as the loader hands it over. */
@Mixin(HumanoidArmorLayer.class)
public abstract class OldModArmorMixin {
    @Inject(method = "getArmorResource", at = @At("HEAD"), cancellable = true, remap = false)
    private void oldmod$texture(Entity entity, ItemStack stack, EquipmentSlot slot, String type, CallbackInfoReturnable<ResourceLocation> cir) {
        cir.setReturnValue(ResourceLocation.withDefaultNamespace("oldmod"));
    }
}
