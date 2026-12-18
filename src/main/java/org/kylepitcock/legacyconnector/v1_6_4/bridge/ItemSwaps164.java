package org.kylepitcock.legacyconnector.v1_6_4.bridge;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import org.kylepitcock.legacyconnector.v1_7_10.bridge.ItemBridge;

/**
 * Item replacements of the numeric-id versions (1.2.5 to 1.6.4) between mods' items, the item side of {@link BlockSwaps164}. A mod replaced an item by
 * clearing its id ({@code Item.itemsList[id] = null}) and constructing its own item there, or by storing an item object into {@code itemsList} (BuildCraft
 * 1.4.7 and LogisticsPipes put their own ItemBlock in place of the one the block got at registration). The id table reports both ({@code Ids.claimItem},
 * {@code Ids.reconcileItems}); the replacement then runs in the replaced item's modern items ({@link ItemBridge#adoptModItem}), when its mod registers it
 * ({@link #adoptOnRegister}: no modern item of its own) or after postInit ({@link #flush}). A replaced vanilla item is {@link VanillaReplacements}' case.
 * Never called with the id table's or the item bridge's lock held.
 */
public final class ItemSwaps164 {
    /** Replacement to the item whose id it took, until the swap is carried out. */
    private static final Map<Item, Item> PENDING = new IdentityHashMap<>();
    /** Replacements whose swap is done: their registration registers nothing more. */
    private static final Map<Item, Item> DONE = new IdentityHashMap<>();

    private ItemSwaps164() {}

    /** {@code replacement} took the id of {@code original}, another mod's item (called from the id table, under its lock: only records). */
    public static synchronized void replaced(Item original, Item replacement) {
        if (original == replacement || DONE.containsKey(replacement)) return;
        Item first = PENDING.remove(original); // a chain: the last replacement takes the first item's place
        PENDING.put(replacement, first != null ? first : original);
    }

    /** The item {@code replacement} is waiting to take the place of, or null. */
    public static synchronized Item pendingOriginal(Item replacement) {
        return PENDING.get(replacement);
    }

    /** From the item bridge's registration, before it registers anything: true when {@code item} now runs in another item's place. */
    public static boolean adoptOnRegister(Item item) {
        Item original;
        synchronized (ItemSwaps164.class) {
            if (DONE.containsKey(item)) return true;
            original = PENDING.get(item);
        }
        return original != null && adopt(item, original);
    }

    /** After postInit: items stored into {@code itemsList} directly, then every swap not carried out at registration. Returns how many were. */
    public static int flush() {
        legacyconnector.v1_6_4.net.minecraft.util.Ids.inEachSpace(legacyconnector.v1_6_4.net.minecraft.util.Ids::reconcileItems);
        List<Map.Entry<Item, Item>> pending;
        synchronized (ItemSwaps164.class) {
            pending = new ArrayList<>(PENDING.entrySet());
        }
        int n = 0;
        for (var e : pending) if (adopt(e.getKey(), e.getValue())) n++;
        return n;
    }

    private static boolean adopt(Item replacement, Item original) {
        boolean done = original.mcc$vanilla == null && ItemBridge.adoptModItem(replacement, original);
        synchronized (ItemSwaps164.class) {
            PENDING.remove(replacement);
            // the replaced item never became a modern item (cleared before its mod registered it): the replacement registers as its own
            if (done) DONE.put(replacement, original);
        }
        return done;
    }
}
