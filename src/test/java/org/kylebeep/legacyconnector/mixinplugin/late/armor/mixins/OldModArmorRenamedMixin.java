package org.kylebeep.legacyconnector.mixinplugin.late.armor.mixins;

import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;

/** The same copy as the loader hands it over ({@code MixinAddedMembers1201}). */
@Mixin(value = HumanoidArmorLayer.class, priority = 999)
public abstract class OldModArmorRenamedMixin {
    public ResourceLocation getArmorResource$lc$OldModArmorCopyMixin(Entity entity, ItemStack stack, EquipmentSlot slot, String type) {
        return ResourceLocation.withDefaultNamespace("copy");
    }
}
