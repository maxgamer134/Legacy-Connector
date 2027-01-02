package org.kylebeep.legacyconnector.fabric.v1_16_5;

import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.v1_17_1.migrate.Tag1171;

/**
 * Fabric API 1.16.5's {@code DynamicAttributeTool} (gone in 1.18): a tool that says itself how fast and how hard it mines for a kind of tool, with Fabric's
 * own defaults. A tool that writes the speed here and not in the game's {@code getDestroySpeed} gets that method from {@link DynamicTools1165}.
 */
public interface LegacyDynamicAttributeTool {
    default int getMiningLevel(Tag1171<Item> tag, BlockState state, ItemStack stack, LivingEntity user) {
        return 0;
    }

    default float getMiningSpeedMultiplier(Tag1171<Item> tag, BlockState state, ItemStack stack, LivingEntity user) {
        return 1.0F;
    }

    default Multimap<Holder<Attribute>, AttributeModifier> getDynamicModifiers(EquipmentSlot slot, ItemStack stack, LivingEntity user) {
        return ImmutableMultimap.of();
    }
}
