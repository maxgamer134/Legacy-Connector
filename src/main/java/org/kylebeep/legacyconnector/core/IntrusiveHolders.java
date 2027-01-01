package org.kylebeep.legacyconnector.core;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.core.Holder;

/**
 * The map of objects a built-in registry made holders for and that were not registered yet ({@code MappedRegistry.unregisteredIntrusiveHolders}, an
 * {@code IdentityHashMap}): the freeze hook drops some of them ({@code MappedRegistryUnregisteredReportMixin}). Vanilla decides by the map's size whether
 * the freeze fails, so the map is rebuilt from the entries it really holds instead of being trimmed in place: pack run 51 froze with a size of -1 and no
 * entry ("Some intrusive holders were not registered: []"), a count that an unsynchronized write from another thread can leave behind.
 */
public final class IntrusiveHolders {
    private IntrusiveHolders() {}

    /** What {@link #rebuildWithout} saw: the entries it dropped, and the size the map reported before against the entries it really held. */
    public record Result(int dropped, int reportedSize, int entries) {
        public boolean countWasWrong() {
            return reportedSize != entries;
        }
    }

    /**
     * Hands a registry that opens again the holders it was closed without, save those bound since. Before 1.18.2 a block was no more than an object, so a
     * mod's hook of a game class could make the mod's blocks while the game built its own registries, long before the mod registered them.
     */
    public static <T> void putBack(Map<T, Holder.Reference<T>> pending, Map<T, Holder.Reference<T>> aside) {
        synchronized (pending) {
            aside.values().removeIf(Holder.Reference::isBound);
            aside.forEach(pending::putIfAbsent);
        }
    }

    /** Rebuilds {@code map} with the entries {@code drop} rejects; the map's count is right afterwards whatever it was before. */
    public static <K, V> Result rebuildWithout(Map<K, V> map, Predicate<? super K> drop) {
        synchronized (map) {
            int reported = map.size();
            Map<K, V> keep = new IdentityHashMap<>();
            int entries = 0, dropped = 0;
            for (Map.Entry<K, V> e : map.entrySet()) {
                entries++;
                if (drop.test(e.getKey())) dropped++;
                else keep.put(e.getKey(), e.getValue());
            }
            map.clear();
            map.putAll(keep);
            return new Result(dropped, reported, entries);
        }
    }
}
