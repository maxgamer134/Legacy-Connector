package org.kylebeep.legacyconnector.v1_7_10.entity;

import java.util.List;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.util.ObfuscationReflectionHelper;

/**
 * The armour points of what is worn right now. 1.7.10 added up the worn pieces whenever it was asked; the game keeps them in an attribute and brings that up
 * to date once a tick, so a mob that was just dressed counted as naked until then. This adds what the attribute does not have yet.
 */
public final class WornArmour1710 {
    private static final EquipmentSlot[] SLOTS = {EquipmentSlot.FEET, EquipmentSlot.LEGS, EquipmentSlot.CHEST, EquipmentSlot.HEAD};
    /** The pieces the attribute counts, by {@link EquipmentSlot#getIndex()}. */
    private static final java.lang.reflect.Field COUNTED = ObfuscationReflectionHelper.findField(LivingEntity.class, "lastArmorItemStacks");

    private WornArmour1710() {}

    public static int points(LivingEntity wearer) {
        return points(wearer, wearer.getArmorValue());
    }

    /** {@code counted}: what the game answers for {@code wearer} now. */
    public static int points(LivingEntity wearer, int counted) {
        // a client is sent the attribute and keeps no list of what it counts
        if (wearer.level() == null || wearer.level().isClientSide()) return counted;
        AttributeInstance armour = null, now = null;
        List<ItemStack> last = counted(wearer);
        for (EquipmentSlot slot : SLOTS) {
            ItemStack before = last.get(slot.getIndex()), worn = wearer.getItemBySlot(slot);
            if (before == worn || !wearer.equipmentHasChanged(before, worn)) continue;
            if (now == null) {
                armour = wearer.getAttribute(Attributes.ARMOR);
                if (armour == null) return counted;
                now = new AttributeInstance(Attributes.ARMOR, changed -> {});
                now.replaceFrom(armour);
                for (EquipmentSlot s : SLOTS) { // all that is taken off first, as the game does
                    ItemStack off = last.get(s.getIndex());
                    if (!off.isEmpty() && wearer.equipmentHasChanged(off, wearer.getItemBySlot(s))) remove(now, off, s);
                }
            }
            add(now, worn, slot);
        }
        return now == null ? counted : counted + Mth.floor(now.getValue()) - Mth.floor(armour.getValue());
    }

    private static void remove(AttributeInstance now, ItemStack stack, EquipmentSlot slot) {
        stack.forEachModifier(slot, (attribute, modifier) -> {
            if (attribute.equals(Attributes.ARMOR)) now.removeModifier(modifier.id());
        });
    }

    private static void add(AttributeInstance now, ItemStack stack, EquipmentSlot slot) {
        if (stack.isEmpty()) return;
        stack.forEachModifier(slot, (attribute, modifier) -> {
            if (attribute.equals(Attributes.ARMOR)) now.addOrUpdateTransientModifier(modifier);
        });
    }

    @SuppressWarnings("unchecked")
    private static List<ItemStack> counted(LivingEntity wearer) {
        try {
            return (List<ItemStack>) COUNTED.get(wearer);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e); // findField opened it
        }
    }
}
