package org.kylepitcock.legacyconnector.compat.mods.ports;

import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLiving;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.world.World;

/** MOD-SPECIFIC: runtime side of the Simply Jetpacks fixes ({@code loader/.../compat/ports/SimplyJetpacksFixes}). */
public final class SimplyJetpacksHooks {
    private SimplyJetpacksHooks() {}

    /** Entity id of the client player the jetpack keys were last sent for (a respawn or dimension change makes a new player). */
    private static volatile int keyPlayer = Integer.MIN_VALUE;

    /**
     * Replaces {@code target.dropEquipment(true, 3)} when a jetpack is put on a zombie or skeleton: drops only the chest piece being
     * replaced (1.7.10 dropped copies of the whole gear, which the mob kept).
     */
    public static void dropReplacedChest(EntityLiving target, boolean recentlyHit, int looting) {
        if (target == null) return;
        var world = Entity.mcc$get$worldObj(target);
        if (world == null || world.isRemote) return;
        ItemStack chest = target.getEquipmentInSlot(3);
        if (chest != null && chest.mcc$count() > 0) target.entityDropItem(chest.copy(), 0.0F);
    }

    /** Whether a jetpack user steers by keys (players and every non-mob: they never fly on their own); mobs always "hold" fly. */
    public static boolean notMob(Object user) {
        return !(user instanceof EntityLiving);
    }

    /**
     * {@code lastFlyState} as the key handler compares it: the opposite of the current state once the client player changed, so the
     * held keys are sent to the new player at once.
     */
    public static boolean lastFlyState(boolean last, Object player, boolean now) {
        if (!(player instanceof Entity e)) return last;
        int id = e.getEntityId();
        if (id == keyPlayer) return last;
        keyPlayer = id;
        return !now;
    }

    /** The y below which emergency hover catches a falling user: 5 under the world's floor (1.7.10: -5, its floor being 0). */
    public static double voidY(Object user) {
        if (user instanceof Entity e && e.mcc$entity != null) return e.mcc$entity.level().getMinBuildHeight() - 5.0;
        return -5.0;
    }

    /**
     * PackBase.chargeInventory: equipment slot {@code slot} of the wearer for the charger loop, which now runs to 5: 0-4 are 1.7.10's held
     * item and armor, 5 the offhand 1.21 added (the charger's rule is "held items").
     */
    public static ItemStack chargeSlot(EntityLivingBase user, int slot) {
        if (user == null) return null;
        if (slot < 5) return user.getEquipmentInSlot(slot);
        return user.mcc$entity instanceof net.minecraft.world.entity.LivingEntity living ? ItemStack.mcc$wrap(living.getOffhandItem()) : null;
    }

    /** The world's build top (for the mob jetpack cut-off, 1.7.10's {@code getActualHeight()}, 256 in the overworld). */
    public static int buildTop(World world) {
        var level = world == null ? null : world.mcc$liveLevel();
        return level != null ? level.getMaxBuildHeight() : (world == null ? 256 : world.getActualHeight());
    }
}
