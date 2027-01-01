package org.kylebeep.legacyconnector.v1_7_10.bridge;

import com.google.common.collect.Multimap;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.entity.SharedMonsterAttributes;
import legacyconnector.v1_7_10.net.minecraft.entity.ai.attributes.AttributeModifier;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemArmor;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.ItemAttributeModifierEvent;
import org.kylebeep.legacyconnector.core.degraded.LegacyCall;
import org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHosts;

/**
 * Attribute modifiers an item says for the stack at hand ({@code Item.getAttributeModifiers}). 1.7.10 asked whenever the stack in the hand or in an armour slot
 * had changed, and put all of them on the one who held it; the item's own component has one answer, made when it was registered, with the damage alone for a
 * held item.
 */
public final class HeldModifiers1710 {
    private HeldModifiers1710() {}

    private static final EquipmentSlotGroup[] WORN = {EquipmentSlotGroup.HEAD, EquipmentSlotGroup.CHEST, EquipmentSlotGroup.LEGS, EquipmentSlotGroup.FEET};
    /** Before the number, the modifiers {@link ItemBridge} gave a worn piece for the stack it was registered with. */
    static final String WORN_ID = "legacy_armor_attr_";

    public static void register() {
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, ItemAttributeModifierEvent.class, HeldModifiers1710::onModifiers);
    }

    /** Where an item's modifiers count: armour in its own slot (held in the hand it gives nothing, as today's), anything else in the main hand. */
    static EquipmentSlotGroup slot(Item item) {
        return item instanceof ItemArmor armor && armor.armorType >= 0 && armor.armorType < WORN.length ? WORN[armor.armorType] : EquipmentSlotGroup.MAINHAND;
    }

    static void onModifiers(ItemAttributeModifierEvent event) {
        var modern = event.getItemStack();
        Item item = modern.isEmpty() ? null : ItemBridge.legacyItemOf(modern);
        if (item == null || !LegacyHosts.overrides(item.getClass(), "getAttributeModifiers", ItemStack.class)
                && !LegacyHosts.overrides(item.getClass(), "getItemAttributeModifiers")) return;
        var written = modern.getComponentsPatch().get(DataComponents.ATTRIBUTE_MODIFIERS);
        if (written != null && written.isPresent()) return; // modifiers on the stack stand in place of the item's
        try {
            Multimap<?, ?> said = item.getAttributeModifiers(ItemStack.mcc$wrap(modern));
            if (said != null) apply(event, item, said);
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("getAttributeModifiers", item, e, null);
        }
    }

    private static void apply(ItemAttributeModifierEvent event, Item item, Multimap<?, ?> said) {
        EquipmentSlotGroup slot = slot(item);
        boolean held = slot == EquipmentSlotGroup.MAINHAND;
        if (!held) event.removeIf(e -> e.modifier().id().getNamespace().equals("legacyconnector") && e.modifier().id().getPath().startsWith(WORN_ID));
        double hit = 0;
        boolean hits = false;
        for (Map.Entry<?, ?> entry : said.entries()) {
            if (!(entry.getKey() instanceof String name) || !(entry.getValue() instanceof AttributeModifier modifier)) continue;
            var attribute = SharedMonsterAttributes.mcc$named(name);
            if (attribute == null) continue;
            if (held && attribute == Attributes.ATTACK_DAMAGE && modifier.getOperation() == 0) {
                hit += modifier.getAmount();
                hits = true;
            } else {
                event.replaceModifier(attribute, modifier.mcc$modern(), slot);
            }
        }
        if (!held) return;
        var base = event.getModifiers().stream().filter(e -> e.modifier().is(net.minecraft.world.item.Item.BASE_ATTACK_DAMAGE_ID)).findFirst().orElse(null);
        if (!hits) {
            // the stack says no damage where the item said one when it was registered; a number that came from elsewhere (getDamageVsEntity) stays
            if (base != null && ItemBridge.saysDamage(item)) event.removeModifier(Attributes.ATTACK_DAMAGE, net.minecraft.world.item.Item.BASE_ATTACK_DAMAGE_ID);
            return;
        }
        double amount = hit > 0 && ItemBridge.countsWithTheHand(item) ? Math.max(0, hit - 1) : hit;
        if (base != null && (float) base.modifier().amount() == (float) amount) return;
        event.replaceModifier(Attributes.ATTACK_DAMAGE, new net.minecraft.world.entity.ai.attributes.AttributeModifier(net.minecraft.world.item.Item.BASE_ATTACK_DAMAGE_ID,
                amount, net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE), slot);
    }
}
