package testmod1710;

import com.google.common.collect.HashMultimap;
import com.google.common.collect.Multimap;
import java.util.UUID;
import legacyconnector.v1_7_10.net.minecraft.entity.ai.attributes.AttributeModifier;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemArmor;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;

/** Mod items that say attribute modifiers for the stack they are asked about. */
public final class Charms1710 {
    private Charms1710() {}

    public static final UUID SPEED = new UUID(5, 6);
    public static final UUID HIT = new UUID(7, 8);

    /** Quick while its stack has more than one, and hits by the number of the stack. */
    public static class Charm extends Item {
        @Override
        public Multimap getAttributeModifiers(ItemStack stack) {
            Multimap<String, AttributeModifier> out = HashMultimap.create();
            int count = ItemStack.mcc$get$stackSize(stack);
            out.put("generic.attackDamage", new AttributeModifier(HIT, "hit", 2 + count, 0));
            if (count > 1) out.put("generic.movementSpeed", new AttributeModifier(SPEED, "quick", 0.5, 2));
            return out;
        }
    }

    /** Strong while worn. */
    public static class Plate extends ItemArmor {
        public Plate() {
            super(ArmorMaterial.IRON, 0, 1);
        }

        @Override
        public Multimap getItemAttributeModifiers() {
            Multimap<String, AttributeModifier> out = HashMultimap.create();
            out.put("generic.attackDamage", new AttributeModifier(HIT, "strong", 4, 0));
            return out;
        }
    }
}
