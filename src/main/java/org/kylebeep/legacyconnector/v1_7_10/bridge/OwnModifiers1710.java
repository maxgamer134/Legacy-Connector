package org.kylebeep.legacyconnector.v1_7_10.bridge;

import com.google.common.collect.Multimap;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.entity.SharedMonsterAttributes;
import legacyconnector.v1_7_10.net.minecraft.entity.ai.attributes.AttributeModifier;
import legacyconnector.v1_7_10.net.minecraft.entity.ai.attributes.IAttributeInstance;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemArmor;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingEquipmentChangeEvent;
import org.kylebeep.legacyconnector.core.degraded.LegacyCall;
import org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHosts;

/**
 * Modifiers an item says for an attribute a mod made itself. 1.7.10 put all of a held or worn stack's modifiers into the holder's map by name; today's game
 * puts those of its own attributes there ({@link HeldModifiers1710}) and has no place for one that only the old map holds.
 */
public final class OwnModifiers1710 {
    private OwnModifiers1710() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, LivingEquipmentChangeEvent.class, OwnModifiers1710::changed);
    }

    /** The old stack's modifiers go, the new one's come, as 1.7.10 did for each slot that had changed. */
    public static void changed(LivingEquipmentChangeEvent event) {
        EquipmentSlot slot = event.getSlot();
        if (slot == EquipmentSlot.OFFHAND || slot.getType() == EquipmentSlot.Type.ANIMAL_ARMOR) return; // slots 1.7.10 had not
        put(event.getEntity(), slot, event.getFrom(), false);
        put(event.getEntity(), slot, event.getTo(), true);
    }

    private static void put(LivingEntity entity, EquipmentSlot slot, net.minecraft.world.item.ItemStack modern, boolean on) {
        Item item = modern.isEmpty() ? null : ItemBridge.legacyItemOf(modern);
        if (item == null || slot == EquipmentSlot.MAINHAND && item instanceof ItemArmor // armour in the hand gives nothing, as HeldModifiers1710 has it
                || !LegacyHosts.overrides(item.getClass(), "getAttributeModifiers", ItemStack.class) && !LegacyHosts.overrides(item.getClass(), "getItemAttributeModifiers")) return;
        try {
            Multimap<?, ?> said = ItemStack.mcc$wrap(modern).getAttributeModifiers();
            if (said == null) return;
            EntityLivingBase holder = null;
            for (Map.Entry<?, ?> entry : said.entries()) {
                if (!(entry.getKey() instanceof String name) || !(entry.getValue() instanceof AttributeModifier modifier) || SharedMonsterAttributes.mcc$named(name) != null) continue;
                if (holder == null && (holder = EntityBridge.wrap(entity) instanceof EntityLivingBase living ? living : null) == null) return;
                IAttributeInstance instance = holder.getAttributeMap().getAttributeInstanceByName(name);
                if (instance == null) continue;
                instance.removeModifier(modifier);
                if (on) instance.applyModifier(modifier);
            }
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("getAttributeModifiers", item, e, null);
        }
    }
}
