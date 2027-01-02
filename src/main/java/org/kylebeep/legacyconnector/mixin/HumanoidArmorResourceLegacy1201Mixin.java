package org.kylebeep.legacyconnector.mixin;

import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import org.kylebeep.legacyconnector.v1_20_1.migrate.ArmorTexture1201;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyArmorResource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** Forge's {@code getArmorResource} and the game's old {@code getArmorLocation} of the armor layer, put back for mods' injections (priority: before their mixins); see {@link ArmorTexture1201}. */
@Mixin(value = HumanoidArmorLayer.class, priority = 100)
public abstract class HumanoidArmorResourceLegacy1201Mixin implements LegacyArmorResource {
    @Unique
    private ResourceLocation legacyconnector$gameLocation;

    /** The method Fabric mods hook to give their armour its own texture; the body is what 1.21.1 chose for the piece. */
    private ResourceLocation getArmorLocation(ArmorItem item, boolean innerModel, String overlay) {
        return this.legacyconnector$gameLocation;
    }

    @Override
    public ResourceLocation legacyconnector$armorLocation(ArmorItem item, boolean innerModel, String overlay, ResourceLocation game) {
        ResourceLocation outer = this.legacyconnector$gameLocation;
        this.legacyconnector$gameLocation = game;
        try {
            ResourceLocation asked = this.getArmorLocation(item, innerModel, overlay);
            return asked != null ? asked : game;
        } finally {
            this.legacyconnector$gameLocation = outer;
        }
    }

    @Override
    public ResourceLocation getArmorResource(Entity entity, ItemStack stack, EquipmentSlot slot, String type) {
        return ArmorTexture1201.answer(this, entity, stack, slot, type);
    }
}
