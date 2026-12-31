package org.kylebeep.legacyconnector.v1_12_2.bridge;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import legacyconnector.v1_12_2.net.minecraft.inventory.SlotCrafting;
import legacyconnector.v1_12_2.net.minecraft.inventory.SlotFurnaceOutput;
import legacyconnector.v1_12_2.net.minecraft.inventory.SlotMerchantResult;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.FurnaceResultSlot;
import net.minecraft.world.inventory.MerchantResultSlot;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.kylebeep.legacyconnector.core.network.LegacyNetwork;
import org.kylebeep.legacyconnector.core.network.LegacyPayload;
import org.kylebeep.legacyconnector.v1_12_2.gui.LegacyMenu1122;
import org.kylebeep.legacyconnector.v1_12_2.gui.LegacySlot1122;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * JEI 4's (1.12.2) recipe transfer packet. A plugin's own transfer handler matches the recipe against the open container on the client and
 * sends JEI's packet: which container slot fills which input of the recipe, the grid and inventory slots, all or one set, whole sets only. JEI 4's
 * server moved the items; the modern JEI has no server side for a legacy packet, so the layer carries it and moves them the same way: it
 * takes one item per filled grid slot from the given slots (as many sets as fit with all or one), clears the grid into the inventory, fills
 * the grid, and puts back or drops what no slot takes. The server checks the request against the player's open container: it hosts a 1.12.2
 * container or is one of the game's own that JEI 4 filled, every slot exists in it once, sources come from the given slots only, the player may take and place there, and the container
 * must still be usable.
 */
public final class RecipeTransfer1122 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/JEI1122");
    static final String FAMILY = "1.12.2-jei-transfer";
    /** No container has more slots than this; a larger request is not a real one. */
    private static final int MAX_SLOTS = 1024;

    /** A unit test reads here what a server would get. */
    static java.util.function.Consumer<LegacyPayload> sender = payload -> net.neoforged.neoforge.network.PacketDistributor.sendToServer(payload);

    private RecipeTransfer1122() {}

    public static void install() {
        LegacyNetwork.registerReceiver(FAMILY, RecipeTransfer1122::receive);
    }

    /** Client: sends a legacy plugin's transfer request to the server. */
    public static void send(Map<Integer, Integer> recipeMap, List<Integer> craftingSlots, List<Integer> inventorySlots, boolean maxTransfer,
            boolean requireCompleteSets) {
        if (recipeMap == null || craftingSlots == null || inventorySlots == null) return;
        try {
            var payload = new LegacyPayload(FAMILY, "", 0, encode(recipeMap, craftingSlots, inventorySlots, maxTransfer, requireCompleteSets));
            sender.accept(payload);
        } catch (IOException | RuntimeException e) {
            LOG.debug("Could not send a 1.12.2 JEI recipe transfer: {}", e.toString());
        }
    }

    static byte[] encode(Map<Integer, Integer> recipeMap, List<Integer> craftingSlots, List<Integer> inventorySlots, boolean maxTransfer,
            boolean requireCompleteSets) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        out.writeInt(recipeMap.size());
        for (var e : recipeMap.entrySet()) {
            out.writeInt(e.getKey());
            out.writeInt(e.getValue());
        }
        writeList(out, craftingSlots);
        writeList(out, inventorySlots);
        out.writeBoolean(maxTransfer);
        out.writeBoolean(requireCompleteSets);
        return bytes.toByteArray();
    }

    private static void writeList(DataOutputStream out, List<Integer> list) throws IOException {
        out.writeInt(list.size());
        for (Integer i : list) out.writeInt(i == null ? -1 : i);
    }

    /** A decoded request. */
    record Request(Map<Integer, Integer> recipeMap, List<Integer> craftingSlots, List<Integer> inventorySlots, boolean maxTransfer,
            boolean requireCompleteSets) {
    }

    static Request decode(byte[] data) throws IOException {
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(data));
        int n = in.readInt();
        if (n < 0 || n > MAX_SLOTS) throw new IOException("bad slot count " + n);
        Map<Integer, Integer> map = new LinkedHashMap<>();
        for (int i = 0; i < n; i++) map.put(in.readInt(), in.readInt());
        List<Integer> crafting = readList(in);
        List<Integer> inventory = readList(in);
        return new Request(map, crafting, inventory, in.readBoolean(), in.readBoolean());
    }

    private static List<Integer> readList(DataInputStream in) throws IOException {
        int n = in.readInt();
        if (n < 0 || n > MAX_SLOTS) throw new IOException("bad slot count " + n);
        List<Integer> out = new ArrayList<>(n);
        for (int i = 0; i < n; i++) out.add(in.readInt());
        return out;
    }

    private static void receive(LegacyPayload payload, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer player)) return;
        Request request;
        try {
            request = decode(payload.data());
        } catch (IOException e) {
            LOG.debug("Dropping a malformed 1.12.2 JEI recipe transfer from {}: {}", player.getGameProfile().getName(), e.toString());
            return;
        }
        context.enqueueWork(() -> {
            var menu = player.containerMenu;
            if (!accepts(menu) || !player.isAlive() || !menu.stillValid(player)) return;
            if (transfer(player, menu, request) > 0) menu.broadcastChanges();
        });
    }

    /**
     * The menus a legacy plugin's transfer handler runs for: those that host a 1.12.2 container, and the game's own ones JEI 4 filled, which number
     * their slots as 1.12.2 did.
     */
    static boolean accepts(AbstractContainerMenu menu) {
        return menu instanceof LegacyMenu1122 || menu instanceof net.minecraft.world.inventory.InventoryMenu || menu instanceof net.minecraft.world.inventory.CraftingMenu
                || menu instanceof net.minecraft.world.inventory.FurnaceMenu || menu instanceof net.minecraft.world.inventory.BrewingStandMenu
                || menu instanceof net.minecraft.world.inventory.AnvilMenu;
    }

    /** Moves the items of a request in {@code menu}; the number of sets put into the grid (0: nothing changed). */
    static int transfer(Player player, AbstractContainerMenu menu, Request r) {
        return transfer(player, menu, r, menu instanceof LegacyMenu1122 legacy && legacy.mcc$handlesClicks());
    }

    /**
     * Every item is moved the way the player could move it by hand: taken out of its slot ({@link Slot#safeTake}) or, with {@code byClicks} (the mod's
     * container handles the clicks itself), with a click on it; only what a slot really gave is put into another one, and what none takes goes
     * back to the player. So the items a player and the container hold are the same before and after, whatever the request names.
     */
    static int transfer(Player player, AbstractContainerMenu menu, Request r, boolean byClicks) {
        if (player != null && player.isSpectator()) return 0;
        int size = menu.slots.size();
        Set<Integer> crafting = distinct(r.craftingSlots(), size), inventory = distinct(r.inventorySlots(), size);
        if (crafting == null || inventory == null || !Collections.disjoint(crafting, inventory)) return 0;
        for (int i : crafting) if (!usable(player, menu.getSlot(i))) return 0;
        Set<Integer> sources = new LinkedHashSet<>(crafting);
        for (int i : inventory) if (usable(player, menu.getSlot(i))) sources.add(i);
        // the item each grid slot needs: one of what the named source slot holds
        Map<Integer, ItemStack> required = new TreeMap<>();
        for (var e : r.recipeMap().entrySet()) {
            // JEI 4 numbered the inputs: the first goes into the first of the crafting slots, whatever number that has in the container
            int input = e.getKey(), source = e.getValue();
            if (input < 0 || input >= r.craftingSlots().size() || !sources.contains(source)) return 0;
            int grid = r.craftingSlots().get(input);
            ItemStack stack = menu.getSlot(source).getItem();
            if (stack.isEmpty()) return 0;
            required.put(grid, stack.copyWithCount(1));
        }
        if (required.isEmpty()) return 0;

        // what the source slots hold, taken from as sets are counted
        Map<Integer, ItemStack> pool = new HashMap<>();
        for (int i : sources) pool.put(i, menu.getSlot(i).getItem().copy());
        int limit = 1;
        if (r.maxTransfer()) {
            limit = Integer.MAX_VALUE;
            for (var e : required.entrySet()) limit = Math.min(limit, Math.min(e.getValue().getMaxStackSize(), menu.getSlot(e.getKey()).getMaxStackSize(e.getValue())));
        }
        int sets = 0;
        while (sets < limit) {
            Map<Integer, ItemStack> before = copy(pool);
            boolean complete = true;
            for (ItemStack t : required.values()) {
                if (!take(pool, sources, t)) {
                    complete = false;
                    break;
                }
            }
            if (!complete) {
                pool.clear();
                pool.putAll(before);
                break;
            }
            sets++;
        }
        Map<Integer, Integer> wanted = new TreeMap<>();
        if (sets > 0) {
            for (int grid : required.keySet()) wanted.put(grid, sets);
        } else {
            if (r.requireCompleteSets()) return 0;
            // a partial set: every grid slot whose item is there gets one
            for (var e : required.entrySet()) if (take(pool, sources, e.getValue())) wanted.put(e.getKey(), 1);
            if (wanted.isEmpty()) return 0;
        }

        ItemStack carried = menu.getCarried();
        menu.setCarried(ItemStack.EMPTY);
        List<ItemStack> bag = new ArrayList<>();
        try {
            // the grid is emptied, an inventory slot gives what the sets need of it
            for (int i : sources) {
                int count = menu.getSlot(i).getItem().getCount() - (crafting.contains(i) ? 0 : pool.get(i).getCount());
                if (count > 0) takeOut(player, menu, i, count, byClicks, bag);
            }
            for (var e : wanted.entrySet()) {
                ItemStack stack = collect(bag, required.get(e.getKey()), e.getValue());
                if (!stack.isEmpty()) keep(bag, putIn(player, menu, e.getKey(), stack, byClicks));
            }
            for (ItemStack rest : bag) putBack(player, menu, inventory, rest, byClicks);
        } finally {
            keep(bag, menu.getCarried());
            menu.setCarried(carried);
            if (player != null) for (ItemStack rest : bag) if (!rest.isEmpty()) player.getInventory().placeItemBackInInventory(rest);
        }
        return Math.max(sets, 1);
    }

    /** The slot numbers without order lost; null when one does not exist or is named twice. */
    private static Set<Integer> distinct(List<Integer> slots, int size) {
        Set<Integer> out = new LinkedHashSet<>();
        for (int i : slots) if (i < 0 || i >= size || !out.add(i)) return null;
        return out;
    }

    /** Whether the player may take the slot's item and put it back: no output slot, no slot that only shows an item. */
    private static boolean usable(Player player, Slot slot) {
        if (slot.isFake() || slot instanceof ResultSlot || slot instanceof FurnaceResultSlot || slot instanceof MerchantResultSlot) return false;
        if (slot instanceof LegacySlot1122 s && (s.legacy() instanceof SlotCrafting || s.legacy() instanceof SlotFurnaceOutput || s.legacy() instanceof SlotMerchantResult)) return false;
        ItemStack stack = slot.getItem();
        return stack.isEmpty() || slot.mayPickup(player) && slot.mayPlace(stack);
    }

    private static boolean take(Map<Integer, ItemStack> pool, Set<Integer> sources, ItemStack wanted) {
        for (int i : sources) {
            ItemStack have = pool.get(i);
            if (have == null || have.isEmpty() || !ItemStack.isSameItemSameComponents(have, wanted)) continue;
            have.shrink(1);
            return true;
        }
        return false;
    }

    /** Takes {@code count} items out of a slot into {@code bag}: what the slot gives, which may be less. */
    private static void takeOut(Player player, AbstractContainerMenu menu, int index, int count, boolean byClicks, List<ItemStack> bag) {
        if (!byClicks) {
            keep(bag, menu.getSlot(index).safeTake(count, Integer.MAX_VALUE, player));
            return;
        }
        menu.clicked(index, 0, ClickType.PICKUP, player);
        ItemStack taken = menu.getCarried();
        menu.setCarried(ItemStack.EMPTY);
        if (taken.isEmpty()) return;
        keep(bag, taken.split(count));
        if (!taken.isEmpty()) keep(bag, putIn(player, menu, index, taken, true));
    }

    /** Puts a stack into a slot; what the slot (or the click) leaves over. */
    private static ItemStack putIn(Player player, AbstractContainerMenu menu, int index, ItemStack stack, boolean byClicks) {
        if (!byClicks) return menu.getSlot(index).safeInsert(stack);
        menu.setCarried(stack);
        menu.clicked(index, 0, ClickType.PICKUP, player);
        ItemStack rest = menu.getCarried();
        menu.setCarried(ItemStack.EMPTY);
        return rest;
    }

    private static void keep(List<ItemStack> bag, ItemStack stack) {
        if (!stack.isEmpty()) bag.add(stack);
    }

    /** Up to {@code count} items like {@code wanted} out of {@code bag}, as one stack. */
    private static ItemStack collect(List<ItemStack> bag, ItemStack wanted, int count) {
        ItemStack out = ItemStack.EMPTY;
        for (ItemStack s : bag) {
            int missing = count - out.getCount();
            if (missing <= 0) break;
            if (s.isEmpty() || !ItemStack.isSameItemSameComponents(s, wanted)) continue;
            ItemStack part = s.split(missing);
            if (out.isEmpty()) out = part;
            else out.grow(part.getCount());
        }
        return out;
    }

    /** Merges into the inventory slots: stacks of the same item first, then empty slots; {@code stack} keeps what did not fit. */
    private static void putBack(Player player, AbstractContainerMenu menu, Set<Integer> inventory, ItemStack stack, boolean byClicks) {
        for (boolean empty : new boolean[] {false, true}) {
            for (int i : inventory) {
                if (stack.isEmpty()) return;
                Slot slot = menu.getSlot(i);
                ItemStack in = slot.getItem();
                if (in.isEmpty() != empty || !empty && !ItemStack.isSameItemSameComponents(in, stack) || !usable(player, slot) || !slot.mayPlace(stack)) continue;
                if (!empty && in.getCount() >= slot.getMaxStackSize(in)) continue;
                ItemStack rest = putIn(player, menu, i, stack.copy(), byClicks);
                // a click may hand back another item than it was given (the mod's own handling): that one is the player's now
                if (!rest.isEmpty() && !ItemStack.isSameItemSameComponents(rest, stack)) {
                    stack.setCount(0);
                    if (player != null) player.getInventory().placeItemBackInInventory(rest);
                    return;
                }
                stack.setCount(rest.getCount());
            }
        }
    }

    private static Map<Integer, ItemStack> copy(Map<Integer, ItemStack> pool) {
        Map<Integer, ItemStack> out = new HashMap<>();
        for (var e : pool.entrySet()) out.put(e.getKey(), e.getValue().copy());
        return out;
    }
}
