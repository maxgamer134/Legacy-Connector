package org.kylebeep.legacyconnector.v1_12_2.bridge;

import legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_12_2.net.minecraft.entity.ai.attributes.IAttribute;
import legacyconnector.v1_12_2.net.minecraft.entity.ai.attributes.IAttributeInstance;
import legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.living.LivingEquipmentChangeEvent;
import org.kylebeep.legacyconnector.core.degraded.LegacyCall;
import org.kylebeep.legacyconnector.v1_12_2.entity.Hosts1122;

/**
 * Modifiers an item says for an attribute a mod made itself. 1.12.2 put all of a held or worn stack's modifiers into the holder's map by name; the item's
 * component carries those of today's attributes and has no place for one that only the old map holds.
 */
public final class OwnModifiers1122 {
    private OwnModifiers1122() {}

    static void register(IEventBus bus) {
        bus.addListener(EventPriority.LOWEST, LivingEquipmentChangeEvent.class, OwnModifiers1122::changed);
    }

    /** The old stack's modifiers go, the new one's come, after the event mods hear, as 1.12.2 did for each slot that had changed. */
    public static void changed(LivingEquipmentChangeEvent event) {
        EntityEquipmentSlot slot = EntityEvents1122.equipmentSlot(event.getSlot());
        if (slot == null) return;
        put(event.getEntity(), slot, event.getFrom(), false);
        put(event.getEntity(), slot, event.getTo(), true);
    }

    private static void put(LivingEntity entity, EntityEquipmentSlot slot, net.minecraft.world.item.ItemStack modern, boolean on) {
        if (modern.isEmpty()) return;
        ItemStack stack = Stacks1122.fromModern(modern);
        Item item = stack.getItem();
        if (!Hosts1122.overrides(item.getClass(), "getAttributeModifiers", EntityEquipmentSlot.class, ItemStack.class)
                && !Hosts1122.overrides(item.getClass(), "getItemAttributeModifiers", EntityEquipmentSlot.class)) return;
        try {
            var said = stack.getAttributeModifiers(slot);
            if (said == null) return;
            EntityLivingBase holder = null;
            for (var entry : said.entries()) {
                if (entry.getValue() == null || IAttribute.mcc$modernByName(entry.getKey()) != null) continue;
                if (holder == null && (holder = EntityBridge1122.wrap(entity) instanceof EntityLivingBase living ? living : null) == null) return;
                IAttributeInstance instance = holder.getAttributeMap().getAttributeInstanceByName(entry.getKey());
                if (instance == null) continue;
                instance.removeModifier(entry.getValue());
                if (on) instance.applyModifier(entry.getValue());
            }
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("getAttributeModifiers", item, e, null);
        }
    }
}
