package org.kylebeep.legacyconnector.core.registry;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.IntSupplier;
import net.minecraft.core.registries.BuiltInRegistries;

/**
 * Names nothing is registered under. The old games answered such a name with one look into a map, and mods count on it: Thaumcraft asks both registries for every
 * item's unlocalized name, once per aspect entry, which is never the name of anything. Here each question went through every way a name can be written,
 * under the bridge's lock. Remembered only until either bridge or a registry of the game gets another name. Also while mods register: a recipe setup asks
 * both registries for every ingredient of every combination it tries, millions of times, and most of those names are no block's.
 */
public final class AbsentNames<K> {
    /** A mod may ask for any text a player types: when so many are remembered it starts again, and longer ones are looked for each time. */
    public static final int MOST = 1 << 14, LONGEST = 128;

    /** What was registered when the names were asked. */
    private record Known<K>(int names, int items, int blocks, Set<K> absent) {}

    private final IntSupplier names;
    private volatile Known<K> known;

    /** {@code names}: moves on with every name a bridge gets. */
    public AbsentNames(IntSupplier names) {
        this.names = names;
    }

    private boolean current(Known<K> k) {
        return k.names == names.getAsInt() && k.items == BuiltInRegistries.ITEM.size() && k.blocks == BuiltInRegistries.BLOCK.size();
    }

    /** Mods register no more: what a bridge holds under a name is complete, and is handed out without its lock. */
    public static boolean closed() {
        return LegacyRegistrar.isClosed(BuiltInRegistries.ITEM) && LegacyRegistrar.isClosed(BuiltInRegistries.BLOCK);
    }

    public boolean has(K name) {
        Known<K> k = known;
        return k != null && k.absent.contains(name) && current(k);
    }

    /** Before a name is looked for: what to hand to {@link #add} when it is not found. */
    public Object asking() {
        Known<K> k = known;
        if (k != null && current(k) && k.absent.size() < MOST) return k;
        return new Known<K>(names.getAsInt(), BuiltInRegistries.ITEM.size(), BuiltInRegistries.BLOCK.size(), ConcurrentHashMap.newKeySet());
    }

    /** How many are remembered. */
    public int count() {
        Known<K> k = known;
        return k == null ? 0 : k.absent.size();
    }

    @SuppressWarnings("unchecked")
    public void add(K name, Object asked) {
        if (name.toString().length() > LONGEST) return;
        Known<K> k = (Known<K>) asked;
        if (!current(k)) return;
        k.absent.add(name);
        known = k;
    }
}
