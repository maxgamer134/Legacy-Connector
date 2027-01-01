package org.kylebeep.legacyconnector.v1_12_2.bridge;

import legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityArrow;
import legacyconnector.v1_12_2.net.minecraft.item.ItemArrow;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Item;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Mods' arrows (1.12 {@code ItemArrow} subclasses) as ammo of the vanilla bow and crossbow. 1.12's bow took any {@code ItemArrow} and let the
 * item make the arrow ({@code createArrow}); the modern bow takes {@code #minecraft:arrows} (the items join it, {@link ToolTags1122}) and
 * asks only an {@code ArrowItem}, so {@code ProjectileWeaponItem.createProjectile} asks here first. The arrow then gets what 1.12's bow
 * gave it: critical at full draw, Power, Punch, Flame, and creative-only pickup when the shooter is in creative or the arrow is infinite.
 */
public final class Arrows1122 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Arrows");

    private Arrows1122() {}

    /** The mod's arrow item a stack holds, or null (vanilla's own arrows stay vanilla). */
    static ItemArrow arrowItem(ItemStack ammo) {
        if (ammo == null || !(ammo.getItem() instanceof Legacy1122Item hosted) || !(hosted.legacy() instanceof ItemArrow arrow)) return null;
        return arrow;
    }

    /** True for a mod's arrow item (the item tag {@code minecraft:arrows}). */
    public static boolean isModArrow(legacyconnector.v1_12_2.net.minecraft.item.Item item) {
        return item instanceof ItemArrow;
    }

    /** The projectile the mod's arrow item makes for this shot, or null to let the weapon make its own. */
    public static Projectile create(Level level, LivingEntity shooter, ItemStack weapon, ItemStack ammo, boolean critical) {
        ItemArrow item = arrowItem(ammo);
        if (item == null || level == null || shooter == null) return null;
        try {
            var world = WorldBridge1122.wrap(level);
            if (!(EntityBridge1122.wrap(shooter) instanceof EntityLivingBase legacyShooter)) return null;
            var bow = Stacks1122.fromModern(weapon == null ? ItemStack.EMPTY : weapon);
            var stack = Stacks1122.fromModern(ammo);
            EntityArrow arrow = item.createArrow(world, stack, legacyShooter);
            if (arrow == null) return null;
            if (critical) arrow.setIsCritical(true);
            int power = enchantment(legacyconnector.v1_12_2.net.minecraft.init.Enchantments.POWER, bow);
            if (power > 0) arrow.setDamage(arrow.getDamage() + power * 0.5D + 0.5D);
            int punch = enchantment(legacyconnector.v1_12_2.net.minecraft.init.Enchantments.PUNCH, bow);
            if (punch > 0) arrow.setKnockbackStrength(punch);
            if (enchantment(legacyconnector.v1_12_2.net.minecraft.init.Enchantments.FLAME, bow) > 0) arrow.setFire(100);
            boolean creative = shooter instanceof net.minecraft.world.entity.player.Player p && p.getAbilities().instabuild;
            if (creative || legacyShooter instanceof EntityPlayer p2 && item.isInfinite(stack, bow, p2)) EntityArrow.mcc$set$pickupStatus(arrow, EntityArrow.PickupStatus.CREATIVE_ONLY);
            return EntityBridge1122.host(world, arrow) instanceof Projectile projectile ? projectile : null;
        } catch (RuntimeException | LinkageError e) {
            LOG.warn("The arrow of {} could not be made: {}", item.getClass().getName(), e.toString());
            return null;
        }
    }

    /** The mod's own answer whether its arrow is used up (1.12's {@code ItemArrow.isInfinite}), or false. */
    public static boolean infinite(ItemStack ammo, ItemStack weapon, LivingEntity shooter) {
        ItemArrow item = arrowItem(ammo);
        if (item == null) return Boolean.TRUE.equals(changed(ammo, weapon, shooter));
        if (!(EntityBridge1122.wrap(shooter) instanceof EntityPlayer player)) return false;
        try {
            return item.isInfinite(Stacks1122.fromModern(ammo), Stacks1122.fromModern(weapon == null ? ItemStack.EMPTY : weapon), player);
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    /** How many of one of the game's own arrows a shot takes: {@code used}, but one where a coremod's {@code isInfinite} says no although the bow has Infinity. */
    public static int used(int used, ItemStack ammo, ItemStack weapon, LivingEntity shooter) {
        return used == 0 && Boolean.FALSE.equals(changed(ammo, weapon, shooter)) ? 1 : used;
    }

    /** What an {@code ItemArrow.isInfinite} that a coremod changed says of one of the game's own arrows; null without such a change, or for a mob. */
    private static Boolean changed(ItemStack ammo, ItemStack weapon, LivingEntity shooter) {
        if (!CoremodGetters1122.ARROW.any() || ammo == null || !(ammo.getItem() instanceof net.minecraft.world.item.ArrowItem)) return null;
        var stack = Stacks1122.view(ammo);
        if (stack == null || !(stack.getItem() instanceof ItemArrow item) || !CoremodGetters1122.ARROW.of(item.getClass())
                || !(EntityBridge1122.wrap(shooter) instanceof EntityPlayer player)) return null;
        try {
            return item.isInfinite(stack, Stacks1122.fromModern(weapon == null ? ItemStack.EMPTY : weapon), player);
        } catch (RuntimeException | LinkageError e) {
            return org.kylebeep.legacyconnector.core.degraded.LegacyCall.failed("isInfinite", item, e, null);
        }
    }

    private static int enchantment(legacyconnector.v1_12_2.net.minecraft.enchantment.Enchantment enchantment, legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack) {
        return enchantment == null ? 0 : legacyconnector.v1_12_2.net.minecraft.enchantment.EnchantmentHelper.getEnchantmentLevel(enchantment, stack);
    }
}
