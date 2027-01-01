package org.kylebeep.legacyconnector.v1_16_5.migrate;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerListener;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.item.ItemStack;

/**
 * Up to 1.16.5 {@code ServerPlayer} implemented {@code ContainerListener}: it was added to the menu it opened and sent its client every slot and number it
 * heard of. 1.17 split that into a listener object (advancements only) and the menu's synchronizer (the sending). Old mods' menus look for the player among
 * their listeners, tell it numbers they keep themselves, and mods that open a menu by hand add the player to it. The loader sends those places here
 * ({@code PlayerListener1165Pass}, {@code mc-calls.tsv}). A parameter typed as a listener may hold a player: the JVM does not check interface types.
 */
public final class PlayerListeners1165 {
    private PlayerListeners1165() {}

    /** The player's own listener ({@code PlayerListener1165Mixin}). */
    public interface Owned {
        ServerPlayer legacyconnector$player();
    }

    /** The player that is, or whose listener is, the object; else null. */
    private static ServerPlayer player(Object o) {
        if (o instanceof ServerPlayer p) return p;
        return o instanceof Owned l ? l.legacyconnector$player() : null;
    }

    public static boolean isServerPlayer(Object o) {
        return player(o) != null;
    }

    public static ServerPlayer asServerPlayer(Object o) {
        ServerPlayer p = player(o);
        return p != null ? p : (ServerPlayer) o;
    }

    public static boolean isPlayer(Object o) {
        return o instanceof Player || player(o) != null;
    }

    public static Player asPlayer(Object o) {
        ServerPlayer p = player(o);
        return p != null ? p : (Player) o;
    }

    public static boolean isListener(Object o) {
        return o instanceof ContainerListener || o instanceof ServerPlayer;
    }

    public static ContainerListener asListener(Object o) {
        return o instanceof ServerPlayer p ? p.containerListener : (ContainerListener) o;
    }

    /** For a menu's own super call ({@code mc-calls.tsv}), whose argument is typed as a listener. */
    public static ContainerListener listenerOf(ContainerListener listener) {
        return asListener((Object) listener);
    }

    /** {@code menu.addSlotListener(player)} was how a menu came to be sent to the player: 1.21.1 adds its listener and its synchronizer together. */
    public static void addSlotListener(AbstractContainerMenu menu, ContainerListener listener) {
        ServerPlayer p = player(listener);
        if (p != null) p.initMenu(menu);
        else menu.addSlotListener(listener);
    }

    public static void removeSlotListener(AbstractContainerMenu menu, ContainerListener listener) {
        menu.removeSlotListener(asListener(listener));
    }

    public static void setContainerData(ContainerListener listener, AbstractContainerMenu menu, int id, int value) {
        ServerPlayer p = player(listener);
        if (p != null) Level1165.setContainerData(p, menu, id, value);
        else listener.dataChanged(menu, id, value);
    }

    /** 1.16.5's player told the advancements and sent the slot, both unless it is the result of a crafting grid. */
    public static void slotChanged(ContainerListener listener, AbstractContainerMenu menu, int slot, ItemStack stack) {
        ServerPlayer p = player(listener);
        asListener(listener).slotChanged(menu, slot, stack);
        if (p != null && !(menu.getSlot(slot) instanceof ResultSlot)) Level1165.slotChanged(p, menu, slot, stack);
    }
}
