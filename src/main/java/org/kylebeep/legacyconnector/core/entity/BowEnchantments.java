package org.kylebeep.legacyconnector.core.entity;

import java.util.function.Predicate;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.ItemEnchantments;

/**
 * The enchantments of an old bow on the arrow it shoots. The bow's own code (1.7.10 to 1.12.2) applies Power, Punch, Flame and Infinity by hand and knows no
 * others; those a modern mod adds act through the arrow's weapon, as on the game's bow. The four are left out there, so none acts twice.
 */
public final class BowEnchantments {
    private BowEnchantments() {}

    /** Gives the arrow what the old code left out; an arrow that has its weapon already keeps it. */
    public static void apply(ItemStack bow, AbstractArrow arrow) {
        if (arrow.firedFromWeapon != null || !(arrow.level() instanceof ServerLevel level)) return;
        ItemStack weapon = bow.copy();
        if (!keepOthers(weapon)) return;
        arrow.firedFromWeapon = weapon;
        int pierced = EnchantmentHelper.getPiercingCount(level, weapon, arrow.pickupItemStack);
        if (pierced > 0) arrow.setPierceLevel((byte) pierced);
        EnchantmentHelper.onProjectileSpawned(level, weapon, arrow, item -> arrow.firedFromWeapon = null);
    }

    /** The same for an arrow a mod's own bow code spawns while its shooter lets the bow go ({@code old}: whether the stack is such a bow). */
    public static void fromBowInUse(AbstractArrow arrow, Predicate<ItemStack> old) {
        if (!(arrow.getOwner() instanceof LivingEntity shooter)) return;
        ItemStack used = shooter.getUseItem();
        if (!used.isEmpty() && old.test(used)) apply(used, arrow);
    }

    /** Takes the four enchantments the old code applies itself off the stack; false when no other is left. */
    static boolean keepOthers(ItemStack weapon) {
        ItemEnchantments all = weapon.get(DataComponents.ENCHANTMENTS);
        if (all == null || all.isEmpty()) return false;
        var rest = new ItemEnchantments.Mutable(all);
        rest.removeIf(e -> e.is(Enchantments.POWER) || e.is(Enchantments.PUNCH) || e.is(Enchantments.FLAME) || e.is(Enchantments.INFINITY));
        ItemEnchantments kept = rest.toImmutable();
        weapon.set(DataComponents.ENCHANTMENTS, kept);
        return !kept.isEmpty();
    }
}
