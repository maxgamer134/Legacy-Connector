package org.kylebeep.legacyconnector.v1_12_2.bridge;

import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.inventory.ClickType;
import legacyconnector.v1_12_2.net.minecraft.inventory.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import org.kylebeep.legacyconnector.v1_12_2.entity.MenuView1122;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Site;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesWorld;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;
import org.kylebeep.legacyconnector.v1_7_10.gui.LegacyMenu;

/**
 * The start of a click in a container and of throwing the held stack, where coremods keep a slot locked: 1.7.10 and 1.12.2 ran every window's clicks through
 * {@code Container.slotClick} and the drop key through {@code EntityPlayer.dropItem}. The modern game's windows and its drop key ask here (mixins that are
 * applied only when a coremod hooks one of the methods); so do the shim's own methods where they do not go through the modern ones.
 */
public final class CoremodSitesClicks {
    private CoremodSitesClicks() {}

    static final String CLICK = "net/minecraft/inventory/Container.func_184996_a(IILnet/minecraft/inventory/ClickType;Lnet/minecraft/entity/player/EntityPlayer;)Lnet/minecraft/item/ItemStack;#",
            DROP = "net/minecraft/entity/player/EntityPlayer.func_71040_bB(Z)Lnet/minecraft/entity/item/EntityItem;#";

    /** Container.slotClick, at the start: true cancels the click. Values: container, slot, button, kind, player. */
    public static final Site SLOT_CLICK = CoremodSites.site("container click (1.12.2)", new Class<?>[] {Container.class, int.class, int.class, ClickType.class, EntityPlayer.class},
            CLICK + "head", CLICK + "after:aload 0").returns(boolean.class);

    /** EntityPlayer.dropItem(boolean), at the start: true keeps the stack. Values: player, whether the whole stack is meant. */
    public static final Site DROP_HELD = CoremodSites.site("held stack thrown (1.12.2)", new Class<?>[] {EntityPlayer.class, boolean.class},
            DROP + "head", DROP + "after:aload 0").returns(boolean.class);

    static void touch() {
    }

    /** A click in any window of the modern game, the player's own inventory included. */
    public static boolean clickRefused(AbstractContainerMenu menu, int slot, int button, net.minecraft.world.inventory.ClickType kind, Player player) {
        if (SLOT_CLICK.listed() && SLOT_CLICK.active() && EntityBridge1122.wrap(player) instanceof EntityPlayer p
                && clickRefused(MenuView1122.of(menu), slot, button, ClickType.mcc$of(kind), p)) return true;
        if (!CoremodSitesWorld.SLOT_CLICK.listed() || !CoremodSitesWorld.SLOT_CLICK.active()) return false;
        // a container of a mod's own has asked already
        if (menu instanceof LegacyMenu || player.containerMenu instanceof LegacyMenu open && open.mcc$clicking()) return false;
        if (!(EntityBridge.wrap(player) instanceof legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer p)) return false;
        var container = menu == player.inventoryMenu ? legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer.mcc$get$inventoryContainer(p)
                : org.kylebeep.legacyconnector.v1_7_10.gui.ModernContainers1710.of(menu);
        return CoremodSitesWorld.slotClickCanceled(container, slot, button, LegacyMenu.mcc$mode(kind), player);
    }

    /** The shim's own click, of a container no window shows. */
    public static boolean clickRefused(Container container, int slot, int button, ClickType kind, EntityPlayer player) {
        return container != null && SLOT_CLICK.listed() && SLOT_CLICK.active() && SLOT_CLICK.cancels(container, slot, button, kind, player);
    }

    /** The drop key, at the server. */
    public static boolean dropRefused(Player player, boolean all) {
        if (DROP_HELD.listed() && EntityBridge1122.wrap(player) instanceof EntityPlayer p && dropRefused(p, all)) return true;
        return CoremodSitesWorld.DROP_HELD.listed() && EntityBridge.wrap(player) instanceof legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer p
                && CoremodSitesWorld.dropRefused(p, all);
    }

    /** The shim's own {@code dropItem(boolean)}. */
    public static boolean dropRefused(EntityPlayer player, boolean all) {
        return DROP_HELD.listed() && DROP_HELD.active() && DROP_HELD.cancels(player, all);
    }
}
