package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.function.Predicate;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.DiggerItem;
import net.minecraft.world.item.Equipable;
import net.minecraft.world.item.FishingRodItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.TridentItem;

/**
 * Stands in for 1.20.1's {@code EnchantmentCategory} (gone in 1.21.1, where an enchantment lists its supported items). Forge added {@code create(name, predicate)}
 * to the enum; mods used it for their own categories. It is an enum here too: mods keep categories in an {@code EnumSet} or {@code EnumMap}. What Fabric mods
 * added with Fabric-ASM is appended when the class is first used.
 */
public enum LegacyEnchantmentCategory {
    ARMOR {
        @Override
        public boolean canEnchant(Item i) {
            return i instanceof ArmorItem;
        }
    },
    ARMOR_FEET {
        @Override
        public boolean canEnchant(Item i) {
            return i instanceof ArmorItem a && a.getType() == ArmorItem.Type.BOOTS;
        }
    },
    ARMOR_LEGS {
        @Override
        public boolean canEnchant(Item i) {
            return i instanceof ArmorItem a && a.getType() == ArmorItem.Type.LEGGINGS;
        }
    },
    ARMOR_CHEST {
        @Override
        public boolean canEnchant(Item i) {
            return i instanceof ArmorItem a && a.getType() == ArmorItem.Type.CHESTPLATE;
        }
    },
    ARMOR_HEAD {
        @Override
        public boolean canEnchant(Item i) {
            return i instanceof ArmorItem a && a.getType() == ArmorItem.Type.HELMET;
        }
    },
    WEAPON {
        @Override
        public boolean canEnchant(Item i) {
            return i instanceof SwordItem;
        }
    },
    DIGGER {
        @Override
        public boolean canEnchant(Item i) {
            return i instanceof DiggerItem;
        }
    },
    FISHING_ROD {
        @Override
        public boolean canEnchant(Item i) {
            return i instanceof FishingRodItem;
        }
    },
    TRIDENT {
        @Override
        public boolean canEnchant(Item i) {
            return i instanceof TridentItem;
        }
    },
    BREAKABLE {
        @Override
        public boolean canEnchant(Item i) {
            return damageable(i);
        }
    },
    BOW {
        @Override
        public boolean canEnchant(Item i) {
            return i instanceof BowItem;
        }
    },
    WEARABLE {
        @Override
        public boolean canEnchant(Item i) {
            return wearable(i);
        }
    },
    CROSSBOW {
        @Override
        public boolean canEnchant(Item i) {
            return i instanceof CrossbowItem;
        }
    },
    VANISHABLE {
        @Override
        public boolean canEnchant(Item i) {
            return i instanceof LegacyVanishable || i instanceof BlockItem b && b.getBlock() instanceof LegacyVanishable
                    || wearable(i) || BREAKABLE.canEnchant(i);
        }
    };

    static {
        org.kylebeep.legacyconnector.fabric.v1_20_1.GoneEnums.Stand.categories();
    }

    /** Not one of 1.20.1's: the mace's own enchantments, as a mod of 1.20.1 made a category for a weapon of its own. The name is no mod's. */
    public static final LegacyEnchantmentCategory MACE = create("LEGACYCONNECTOR_MACE", i -> i instanceof net.minecraft.world.item.MaceItem);

    private final Predicate<Item> delegate;

    /**
     * A built-in category: its body answers. Each is a class of its own ({@code $1} to {@code $14}), in 1.20.1's order, as 1.20.1's were: a mod's mixin
     * into one category names that class.
     */
    LegacyEnchantmentCategory() {
        this.delegate = null;
    }

    /** A category {@link #create} adds. */
    LegacyEnchantmentCategory(Predicate<Item> delegate) {
        this.delegate = delegate;
    }

    private static boolean damageable(Item i) {
        return i.components().has(net.minecraft.core.component.DataComponents.MAX_DAMAGE);
    }

    private static boolean wearable(Item i) {
        return i instanceof Equipable || (i instanceof BlockItem b && b.getBlock() instanceof Equipable);
    }

    /** Forge's enum extension: a name that is there already, in any case, answers its category. */
    public static LegacyEnchantmentCategory create(String name, Predicate<Item> delegate) {
        return org.kylebeep.legacyconnector.core.LegacyEnums.create(LegacyEnchantmentCategory.class, name, new Class<?>[] {Predicate.class}, new Object[] {delegate});
    }

    /** A category a mod added: its test may read what is not there while the pack is written (item tags), so it is asked again in the world. */
    boolean added() {
        return ordinal() > VANISHABLE.ordinal();
    }

    public boolean canEnchant(Item item) {
        return delegate.test(item);
    }
}
