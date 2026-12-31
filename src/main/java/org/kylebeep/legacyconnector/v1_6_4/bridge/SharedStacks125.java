package org.kylebeep.legacyconnector.v1_6_4.bridge;

import java.util.function.BooleanSupplier;
import legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/**
 * Stacks the client code of a mod for Minecraft 1.2.5 or older changes in the player's inventory in single player. There was one world and one player: a GUI that
 * wrote the held stack, a mod key that swapped two slots and an in-game tick hook that used up an item all changed the only inventory there was. Here they change the client's
 * copy and the server's comes back over it. What such code changed is therefore written to the server's player: for a GUI when it has closed (sent earlier, the
 * server's answer would replace the stack object the GUI holds), for a key and a tick hook after the call.
 *
 * <p>A slot counts only while the server's still holds what the client's held before: a slot the server changed meanwhile keeps the server's stack.
 */
public final class SharedStacks125 {
    private SharedStacks125() {}

    /** The stack objects of the client's inventory and copies of them, before mod code ran. */
    private record Before(ItemStack[] seen, ItemStack[] was) {
        static Before take(Inventory inv) {
            ItemStack[] seen = new ItemStack[inv.getContainerSize()], was = new ItemStack[seen.length];
            for (int i = 0; i < seen.length; i++) {
                seen[i] = inv.getItem(i);
                was[i] = seen[i].copy();
            }
            return new Before(seen, was);
        }
    }

    /** Taken when the first GUI of such a mod opened; GUIs that follow it without a gap go on with it. */
    private static Before session;
    /** Whether a GUI of this session had slots: its clicks change the client's inventory too, and the server does them itself. */
    private static boolean slots;

    /** A legacy GUI opens ({@code legacy}: the mod's GuiScreen). */
    public static void opened(Object legacy) {
        if (!Mc125Host.singleWorld(legacy) || !singlePlayer()) return;
        if (session == null) {
            session = Before.take(Minecraft.getInstance().player.getInventory());
            slots = false;
        }
        slots |= legacy instanceof GuiContainer;
    }

    /** The GUI closes. Its {@code onGuiClosed}, where many write what was entered, runs after this event, and another GUI may follow. */
    public static void closed(Object legacy) {
        if (session == null || !Mc125Host.singleWorld(legacy)) return;
        Minecraft.getInstance().tell(() -> {
            if (session == null || Mc125Host.singleWorld(org.kylebeep.legacyconnector.v1_7_10.client.ClientGui.currentLegacyScreen())) return;
            Before before = session;
            session = null;
            send(before, slots);
        });
    }

    /** Runs client code of {@code mod} (a key, a tick hook) and passes on what it changed. */
    public static boolean during(Object mod, BooleanSupplier code) {
        if (!Mc125Host.singleWorld(mod) || !singlePlayer()) return code.getAsBoolean();
        Before before = Before.take(Minecraft.getInstance().player.getInventory());
        OneWorld125.enter();
        try {
            return code.getAsBoolean();
        } finally {
            OneWorld125.exit();
            send(before, false);
        }
    }

    public static void during(Object mod, Runnable code) {
        during(mod, () -> {
            code.run();
            return true;
        });
    }

    private static boolean singlePlayer() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && mc.isSameThread() && mc.getSingleplayerServer() != null;
    }

    private static void send(Before before, boolean slots) {
        if (!singlePlayer()) return;
        Minecraft mc = Minecraft.getInstance();
        Inventory inv = mc.player.getInventory();
        var server = mc.getSingleplayerServer();
        var id = mc.player.getUUID();
        for (int i = 0; i < before.seen.length && i < inv.getContainerSize(); i++) {
            ItemStack now = inv.getItem(i), was = before.was[i];
            if (!written(now, before.seen[i], was, slots)) continue;
            ItemStack sent = now.copy();
            int slot = i;
            server.execute(() -> {
                var player = server.getPlayerList().getPlayer(id);
                if (player != null && player.isAlive() && ItemStack.matches(player.getInventory().getItem(slot), was)) player.getInventory().setItem(slot, sent);
            });
        }
    }

    /** Whether client code changed the slot. In a GUI with slots only a stack written in place counts: its clicks move stacks and change their size. */
    static boolean written(ItemStack now, ItemStack seen, ItemStack was, boolean slots) {
        if (ItemStack.matches(now, was)) return false;
        return !slots || now == seen && now.getItem() == was.getItem() && now.getCount() == was.getCount();
    }
}
