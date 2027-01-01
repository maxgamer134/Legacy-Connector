package testmod1122;

import com.google.common.collect.HashMultimap;
import com.google.common.collect.Multimap;
import java.util.UUID;
import legacyconnector.v1_12_2.net.minecraft.entity.ai.attributes.AttributeModifier;
import legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemArmor;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;

/** Items of a mod that change an attribute of its own. */
public final class Focus1122 {
    private Focus1122() {}

    public static final String NAME = "testmod.spellPower";

    private static Multimap<String, AttributeModifier> power(boolean here, UUID id, double amount) {
        Multimap<String, AttributeModifier> out = HashMultimap.create();
        if (here) out.put(NAME, new AttributeModifier(id, "power", amount, 0));
        return out;
    }

    /** Five more while held. */
    public static class Focus extends Item {
        @Override
        public Multimap<String, AttributeModifier> getAttributeModifiers(EntityEquipmentSlot slot, ItemStack stack) {
            return power(slot == EntityEquipmentSlot.MAINHAND, new UUID(11, 12), 5);
        }
    }

    /** Two more while worn. */
    public static class Robe extends ItemArmor {
        public Robe() {
            super(ArmorMaterial.IRON, 0, EntityEquipmentSlot.CHEST);
        }

        @Override
        public Multimap<String, AttributeModifier> getItemAttributeModifiers(EntityEquipmentSlot slot) {
            return power(slot == EntityEquipmentSlot.CHEST, new UUID(13, 14), 2);
        }
    }
}
