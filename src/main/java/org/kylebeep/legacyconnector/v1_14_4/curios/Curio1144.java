package org.kylebeep.legacyconnector.v1_14_4.curios;

import com.google.common.collect.HashMultimap;
import com.google.common.collect.Multimap;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.ItemStack;
import top.theillusivec4.curios.api.type.capability.ICurio;

/** Curios 1.x's {@code ICurio}, what a 1.14 or 1.15 mod attaches to a stack. Curios 9 sees it through {@link CurioAdapter1144}. */
public interface Curio1144 {
    default void onCurioTick(String identifier, int index, LivingEntity entity) {
        onCurioTick(identifier, entity);
    }

    default void onCurioTick(String identifier, LivingEntity entity) {}

    default void onEquipped(String identifier, LivingEntity entity) {}

    default void onUnequipped(String identifier, LivingEntity entity) {}

    default boolean canEquip(String identifier, LivingEntity entity) {
        return true;
    }

    default boolean canUnequip(String identifier, LivingEntity entity) {
        return true;
    }

    default List<Component> getTagsTooltip(List<Component> lines) {
        return lines;
    }

    default Multimap<String, AttributeModifier> getAttributeModifiers(String identifier) {
        return HashMultimap.create();
    }

    default void playEquipSound(LivingEntity entity) {
        entity.level().playSound(null, entity.blockPosition(), SoundEvents.ARMOR_EQUIP_GENERIC.value(), SoundSource.NEUTRAL, 1.0F, 1.0F);
    }

    default boolean canRightClickEquip() {
        return false;
    }

    default void onCurioBreak(ItemStack stack, LivingEntity entity) {}

    default boolean shouldSyncToTracking(String identifier, LivingEntity entity) {
        return false;
    }

    default CompoundTag getSyncTag() {
        return new CompoundTag();
    }

    default void readSyncTag(CompoundTag tag) {}

    default ICurio.DropRule getDropRule(LivingEntity entity) {
        return ICurio.DropRule.DEFAULT;
    }
}
