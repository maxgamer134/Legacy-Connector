package org.kylebeep.legacyconnector.mixinplugin.late.armor.mixins;

import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;

/** A mod that replaces Forge's method on purpose. */
@Mixin(value = HumanoidArmorLayer.class, priority = 999)
public abstract class OldModArmorOverwriteMixin {
    /** @author test @reason the mod changes it for all armour */
    @Overwrite(remap = false)
    public ResourceLocation getArmorResource(Entity entity, ItemStack stack, EquipmentSlot slot, String type) {
        return ResourceLocation.withDefaultNamespace("copy");
    }
}
