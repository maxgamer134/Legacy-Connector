package testmod1710;

import com.google.common.collect.HashMultimap;
import com.google.common.collect.Multimap;
import java.util.UUID;
import legacyconnector.v1_7_10.net.minecraft.entity.ai.attributes.AttributeModifier;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemArmor;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;

/** Items of a mod that change an attribute of its own. */
public final class Focus1710 {
    private Focus1710() {}

    public static final String NAME = "testmod.spellPower";

    private static Multimap power(boolean here, UUID id, double amount) {
        Multimap<String, AttributeModifier> out = HashMultimap.create();
        if (here) out.put(NAME, new AttributeModifier(id, "power", amount, 0));
        return out;
    }

    /** Five more while held. */
    public static class Focus extends Item {
        @Override
        public Multimap getAttributeModifiers(ItemStack stack) {
            return power(true, new UUID(11, 12), 5);
        }
    }

    /** Two more while worn. */
    public static class Robe extends ItemArmor {
        public Robe() {
            super(ArmorMaterial.IRON, 0, 1);
        }

        @Override
        public Multimap getItemAttributeModifiers() {
            return power(true, new UUID(13, 14), 2);
        }
    }
}
