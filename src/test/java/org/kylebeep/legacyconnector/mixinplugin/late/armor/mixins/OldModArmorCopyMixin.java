package org.kylebeep.legacyconnector.mixinplugin.late.armor.mixins;

import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;

/** A mod's own copy of Forge's method, as it stands in the mod's jar. */
@Mixin(value = HumanoidArmorLayer.class, priority = 999)
public abstract class OldModArmorCopyMixin {
    public ResourceLocation getArmorResource(Entity entity, ItemStack stack, EquipmentSlot slot, String type) {
        return ResourceLocation.withDefaultNamespace("copy");
    }
}
