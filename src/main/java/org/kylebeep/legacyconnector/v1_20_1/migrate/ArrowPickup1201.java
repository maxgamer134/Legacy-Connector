package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import org.kylebeep.legacyconnector.util.LegacyCallers;

/**
 * 1.20.1 and older asked an arrow for its item ({@code getPickupItem()}) when it was picked up; 1.21.1 asks in the constructor and again while it loads
 * ({@code getDefaultPickupItem()}, which a translated arrow answers with its {@code getPickupItem()}). A mod's arrow whose item is a field that its own
 * constructor or loading sets afterwards has none at those moments.
 */
public final class ArrowPickup1201 {
    private ArrowPickup1201() {}

    /** The item for 1.21.1's field: a translated arrow that cannot answer yet has an empty one; its own method still answers at pickup. */
    public static ItemStack early(Class<?> arrow, Supplier<ItemStack> item) {
        return LegacyCallers.fromTranslatedJar(arrow) ? orEmpty(item) : item.get();
    }

    /**
     * A bow's or crossbow's shot whose ammunition is not used up (Infinity, creative, the outer arrows of Multishot). 1.20.1's weapon then set the arrow's pickup
     * to {@code CREATIVE_ONLY}, whatever entity the arrow item had made. 1.21.1 marks the ammunition instead, and only an arrow whose constructor is handed
     * that very stack learns of it: a translated mod's arrow could be picked up, one more each shot. The mark stays off the stack a translated item gets, which
     * the mod may keep as the arrow's item.
     */
    public static Projectile shot(ItemStack weapon, ItemStack ammo, Function<ItemStack, Projectile> make) {
        if (!ammo.has(DataComponents.INTANGIBLE_PROJECTILE)) return make.apply(ammo);
        boolean item = LegacyCallers.fromTranslatedJar(ammo.getItem().getClass());
        ItemStack handed = ammo;
        if (item) {
            handed = ammo.copy();
            handed.remove(DataComponents.INTANGIBLE_PROJECTILE);
        }
        Projectile made = make.apply(handed);
        if (made != null && (item || LegacyCallers.fromTranslatedJar(made.getClass()) || LegacyCallers.fromTranslatedJar(weapon.getItem().getClass()))) notUsedUp(made);
        return made;
    }

    static void notUsedUp(Projectile made) {
        if (made instanceof AbstractArrow arrow) arrow.pickup = AbstractArrow.Pickup.CREATIVE_ONLY;
    }

    static ItemStack orEmpty(Supplier<ItemStack> item) {
        try {
            ItemStack stack = item.get();
            return stack == null ? ItemStack.EMPTY : stack;
        } catch (NullPointerException notSetYet) {
            return ItemStack.EMPTY;
        }
    }
}
