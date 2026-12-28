package org.kylebeep.legacyconnector.core;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import org.kylebeep.legacyconnector.util.Declared;

/**
 * Plain items a legacy version lacked that mods added themselves (mutton, rabbit hide, prismarine shards, copper ingots, ...): such a mod
 * item stands for the modern vanilla item, so every vanilla use (smoker and campfire recipes, wolves, other mods' recipes and tags) takes it
 * and the world holds one kind of it; the vanilla item reads back to legacy code as the mod's own item, so the mod's checks still match.
 * One instance per legacy version (1.12.2, Beta 1.7.3; 1.2.5 to 1.7.10 use {@code v1_7_10.bridge.VanillaEquivalents}, the same rule).
 * <p>
 * A mod item qualifies when its version's bridge finds it plain (no subtypes, no damage, no block, a food without an effect) and
 * {@link #plain} holds for its class, and its name ({@link #nameKeys}) is the name of a plain modern vanilla item (class exactly
 * {@link Item}: no tool, block or item with code of its own) that the version had no counterpart of.
 *
 * @param <L> the version's legacy item class
 */
public final class LaterVanillaItems<L> {
    private final Predicate<Item> hadCounterpart;
    private final Set<String> cosmetic;
    private volatile Map<L, Item> modern = Map.of();
    private volatile Map<Item, L> legacy = Map.of();
    private Map<String, Item> newVanilla;

    /**
     * @param hadCounterpart whether the version had this modern vanilla item (then a mod's item of that name is its own)
     * @param cosmetic method names a mod item class may declare and still be plain: looks, names, tooltips, creative listing, eating
     */
    public LaterVanillaItems(Predicate<Item> hadCounterpart, Set<String> cosmetic) {
        this.hadCounterpart = hadCounterpart;
        this.cosmetic = cosmetic;
    }

    /** Called when a mod registers a plain item under {@code name}; the vanilla item it now stands for, or null. */
    public synchronized Item consider(L item, String name) {
        if (item == null || name == null || modern.containsKey(item)) return null;
        Item found = null;
        for (String key : nameKeys(name)) {
            found = newVanilla().get(key);
            if (found != null) break;
        }
        if (found == null || !plain(item.getClass(), cosmetic)) return null;
        Map<L, Item> next = new IdentityHashMap<>(modern);
        next.put(item, found);
        modern = next;
        if (!legacy.containsKey(found)) {
            Map<Item, L> back = new IdentityHashMap<>(legacy);
            back.put(found, item);
            legacy = back;
        }
        return found;
    }

    /** The vanilla item a mod item stands for, or null. Lock free: asked on every stack conversion. */
    public Item modern(L item) {
        Map<L, Item> now = modern;
        return now.isEmpty() || item == null ? null : now.get(item);
    }

    /** The mod item legacy code sees for a vanilla item one stands for (the first registered), or null. */
    public L legacy(Item vanilla) {
        Map<Item, L> now = legacy;
        return now.isEmpty() || vanilla == null ? null : now.get(vanilla);
    }

    /** Every mod item standing for a vanilla item, with that item (a snapshot). */
    public Map<L, Item> all() {
        return modern;
    }

    /**
     * The registry or translation name as keys: "lotr:item.muttonRaw" -> muttonraw, mutton; "itemRabbitHide" -> itemrabbithide,
     * rabbithide; cooked forms also as cooked + name ("muttonCooked" -> cookedmutton).
     */
    public static List<String> nameKeys(String name) {
        String key = name.toLowerCase(Locale.ROOT);
        int colon = key.indexOf(':');
        if (colon >= 0) key = key.substring(colon + 1);
        if (key.startsWith("item.")) key = key.substring("item.".length());
        key = key.replace("_", "").replace(".", "");
        List<String> out = new ArrayList<>(4);
        out.add(key);
        if (key.startsWith("item") && key.length() > 4) out.add(key.substring(4));
        for (String k : List.copyOf(out)) {
            if (k.endsWith("raw") && k.length() > 3) out.add(k.substring(0, k.length() - 3));
            if (k.startsWith("raw") && k.length() > 3) out.add(k.substring(3));
            if (k.endsWith("cooked") && k.length() > 6) out.add("cooked" + k.substring(0, k.length() - 6));
        }
        return out;
    }

    private Map<String, Item> newVanilla() {
        if (newVanilla != null) return newVanilla;
        Map<String, Item> out = new HashMap<>();
        for (var e : BuiltInRegistries.ITEM.entrySet()) {
            Identifier id = e.getKey().identifier();
            Item item = e.getValue();
            if (!"minecraft".equals(id.getNamespace()) || item.getClass() != Item.class) continue;
            if (hadCounterpart.test(item)) continue;
            out.put(id.getPath().replace("_", ""), item);
        }
        newVanilla = out;
        return out;
    }

    /**
     * True when the mod's classes between {@code cls} and the layer's own item classes ({@code legacyconnector.*}) declare only methods
     * named in {@code cosmetic}: anything else (right click, use on blocks, ticking in the inventory, ...) is the mod's own behaviour.
     */
    public static boolean plain(Class<?> cls, Set<String> cosmetic) {
        for (Class<?> c = cls; c != null && c != Object.class; c = c.getSuperclass()) {
            if (c.getName().startsWith("legacyconnector.")) return true;
            try {
                for (java.lang.reflect.Method m : Declared.methods(c)) {
                    if (m.isSynthetic() || m.isBridge() || java.lang.reflect.Modifier.isStatic(m.getModifiers())) continue;
                    if (m.getName().startsWith("mcc$")) continue;
                    if (!cosmetic.contains(m.getName())) return false;
                }
            } catch (LinkageError e) {
                return false;
            }
        }
        return false; // no layer class in the hierarchy: not a legacy item
    }
}
