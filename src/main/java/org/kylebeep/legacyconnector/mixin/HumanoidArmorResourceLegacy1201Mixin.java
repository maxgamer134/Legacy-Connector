package org.kylebeep.legacyconnector.mixin;

import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import org.kylebeep.legacyconnector.v1_20_1.migrate.ArmorTexture1201;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyArmorResource;
import org.spongepowered.asm.mixin.Mixin;

/** Forge's {@code getArmorResource} of the armor layer, put back for mods' injections (priority: before their mixins); see {@link ArmorTexture1201}. */
@Mixin(value = HumanoidArmorLayer.class, priority = 100)
public abstract class HumanoidArmorResourceLegacy1201Mixin implements LegacyArmorResource {
    @Override
    public ResourceLocation getArmorResource(Entity entity, ItemStack stack, EquipmentSlot slot, String type) {
        return ArmorTexture1201.answer(this, entity, stack, slot, type);
    }
}
