package org.kylebeep.legacyconnector.v1_7_10.entity;

import java.util.Map;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ArrowItem;
import net.minecraft.world.item.ItemStack;

/**
 * Arrows a 1.7.10 bow shoots. 1.7.10 had one arrow item, so a mod's bow asks the inventory for {@code Items.arrow}
 * ({@code hasItem}, {@code consumeInventoryItem}) and then spawns a plain {@code EntityArrow}. Here every arrow the modern game has (tipped,
 * spectral, a modern mod's arrows: the {@code minecraft:arrows} tag) answers that question, found the way a modern bow finds its ammunition
 * (offhand first, then the inventory in slot order), and the arrow the bow spawns in the same tick is made from the arrow it used up
 * ({@link ArrowItem#createArrow}), so it carries its potion, glows or does what its mod made it do. Plain arrows keep the plain arrow.
 * Keyed by the 1.7.10 API (the vanilla arrow item), never by a mod.
 */
public final class ArrowAmmo1710 {
    private ArrowAmmo1710() {}

    /** The arrow a player used up last, with the game time it happened: the bow spawns its arrow in the same tick. */
    private record Used(ItemStack ammo, long time) {}

    /** By identity: {@code Entity.equals} compares the id, which the server's and the client's object of a player share. */
    private static final Map<Player, Used> USED = new com.google.common.collect.MapMaker().weakKeys().makeMap();

    /** Whether legacy code asked for the vanilla arrow (the one ammunition item 1.7.10 had). */
    public static boolean isArrowQuery(legacyconnector.v1_7_10.net.minecraft.item.Item item) {
        return item != null && item == legacyconnector.v1_7_10.net.minecraft.init.Items.arrow;
    }

    /** A stack a bow can shoot. */
    public static boolean isAmmo(ItemStack stack) {
        return !stack.isEmpty() && stack.is(ItemTags.ARROWS);
    }

    /** The main-inventory slot (0-35) of the first arrow of any kind, -1 for none. */
    public static int slot(Inventory inv) {
        for (int i = 0; i < 36; i++) if (isAmmo(inv.items.get(i))) return i;
        return -1;
    }

    /** Whether the player carries an arrow of any kind (offhand included, where modern players keep the arrows they mean to shoot). */
    public static boolean has(Inventory inv) {
        return isAmmo(inv.offhand.get(0)) || slot(inv) >= 0;
    }

    /** Uses up one arrow the way a modern bow picks it (offhand, then slot order) and remembers which; false when there is none. */
    public static boolean consume(Inventory inv) {
        ItemStack stack = isAmmo(inv.offhand.get(0)) ? inv.offhand.get(0) : null;
        if (stack == null) {
            int slot = slot(inv);
            if (slot < 0) return false;
            stack = inv.items.get(slot);
        }
        ItemStack one = stack.copyWithCount(1);
        stack.shrink(1);
        Player player = inv.player;
        if (player != null) {
            synchronized (USED) {
                USED.put(player, new Used(one, player.level().getGameTime()));
            }
        }
        return true;
    }

    /**
     * The modern arrow a legacy bow's plain arrow should be: made from the arrow the shooter used up this tick, when that was not a plain
     * arrow; null to keep the plain one. Position, flight, damage, critical hit, fire, pickup rule and the layer's own data come from the plain
     * arrow the bow set up. It gets no weapon here: the bow's code has put Power and Punch on the plain arrow already, the weapon would add them again.
     */
    public static AbstractArrow special(AbstractArrow plain, net.minecraft.world.entity.Entity shooter) {
        if (!(shooter instanceof Player player)) return null;
        Used used;
        synchronized (USED) {
            used = USED.get(player);
            if (used == null || used.time() != player.level().getGameTime()) return null;
            USED.remove(player);
        }
        ItemStack ammo = used.ammo();
        if (ammo.is(net.minecraft.world.item.Items.ARROW) || !(ammo.getItem() instanceof ArrowItem arrowItem)) return null;
        AbstractArrow made = arrowItem.createArrow(player.level(), ammo, player, null);
        if (made == null) return null;
        made.moveTo(plain.getX(), plain.getY(), plain.getZ(), plain.getYRot(), plain.getXRot());
        made.setDeltaMovement(plain.getDeltaMovement());
        made.setCritArrow(plain.isCritArrow());
        made.setBaseDamage(plain.getBaseDamage());
        made.setRemainingFireTicks(plain.getRemainingFireTicks());
        made.pickup = plain.pickup;
        made.setOwner(player);
        made.getPersistentData().merge(plain.getPersistentData());
        return made;
    }
}
