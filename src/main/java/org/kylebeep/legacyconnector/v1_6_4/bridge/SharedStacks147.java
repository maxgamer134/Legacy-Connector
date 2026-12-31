package org.kylebeep.legacyconnector.v1_6_4.bridge;

import legacyconnector.v1_6_4.net.minecraft.util.Ids;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/**
 * Stacks a 1.4.7 GUI changes on the client in single-player creative mode. 1.4.7's {@code Packet107CreativeSetSlot} carried the client's own stack
 * object and the connection to the integrated server handed packets over as objects, so a stack taken from the creative inventory was one object on both
 * sides: a GUI without a container that wrote the held stack's tag (a design chosen from a list) had written the server's stack. 1.5.2 copies the stack
 * in that packet, so nothing of the kind worked there. Here the two sides have a stack each and the server's came back over the client's at the next
 * inventory update; the slots such a GUI changed are therefore sent to the server when it closes, as the creative inventory sends its own. 1.3.2 was the
 * same (its creative packet kept the stack object too), and {@code Ids.versionOf} answers 1.4.7 for its mods, which are hosted as such. Mods of 1.2.5 and older
 * had one world and one inventory in survival too: {@link SharedStacks125}.
 */
public final class SharedStacks147 {
    private SharedStacks147() {}

    /** The open GUI and, per inventory slot, the stack object and what it said when the GUI opened. */
    private static Object gui;
    private static ItemStack[] stacks;
    private static ItemStack[] before;
    private static long generation;

    static {
        org.kylebeep.legacyconnector.core.WorldStateReset.onClientLogout(() -> {
            generation++;
            clear();
        });
    }

    /** A legacy GUI opens ({@code legacy}: the mod's GuiScreen). */
    public static void opened(Object legacy) {
        if (gui != null) closed(gui); // one GUI opening another: the first one's changes go out now
        if (Mc125Host.singleWorld(legacy)) return;
        Minecraft mc = Minecraft.getInstance();
        if (legacy == null || mc.player == null || mc.gameMode == null || !mc.hasSingleplayerServer() || !mc.player.isCreative()) return;
        if (!"1.4.7".equals(Ids.versionOf(legacy.getClass()))) return;
        Inventory inv = mc.player.getInventory();
        gui = legacy;
        stacks = new ItemStack[inv.getContainerSize()];
        before = new ItemStack[stacks.length];
        for (int i = 0; i < stacks.length; i++) {
            stacks[i] = inv.getItem(i);
            before[i] = stacks[i].copy();
        }
    }

    /** The GUI closes: sends the stacks it changed. */
    public static void closed(Object legacy) {
        if (legacy == null || legacy != gui) return;
        ItemStack[] seen = stacks, was = before;
        clear();
        // the closing event comes before the GUI's own onGuiClosed, where many GUIs write what was entered: looked at when that has run
        long started = generation;
        Minecraft.getInstance().tell(() -> {
            if (started == generation) send(seen, was);
        });
    }

    private static void send(ItemStack[] seen, ItemStack[] was) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.gameMode == null || !mc.player.isCreative()) return;
        Inventory inv = mc.player.getInventory();
        for (int i = 0; i < seen.length && i < inv.getContainerSize(); i++) {
            int slot = menuSlot(i);
            if (slot >= 0 && changedInPlace(inv.getItem(i), seen[i], was[i])) mc.gameMode.handleCreativeModeItemAdd(inv.getItem(i).copy(), slot);
        }
    }

    private static void clear() {
        gui = null;
        stacks = before = null;
    }

    /** Still the same stack object, but saying something else: client code wrote it (an update from the server puts another object in the slot). */
    static boolean changedInPlace(ItemStack now, ItemStack seen, ItemStack was) {
        return now == seen && !now.isEmpty() && !ItemStack.matches(now, was);
    }

    /** The slot of the player's own menu that shows an inventory slot: hotbar 36-44, main 9-35, armour 5-8 (head first), off hand 45; -1 for none. */
    static int menuSlot(int inventorySlot) {
        if (inventorySlot < 0 || inventorySlot > 40) return -1;
        if (inventorySlot < 9) return 36 + inventorySlot;
        if (inventorySlot < 36) return inventorySlot;
        return inventorySlot == 40 ? 45 : 44 - inventorySlot;
    }
}
