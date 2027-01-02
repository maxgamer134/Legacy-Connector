package legacyconnector.v1_7_10.net.minecraft.util;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.function.IntFunction;
import java.util.function.ToIntFunction;

/**
 * Object <-> numeric id map of a legacy registry (its methods kept their SRG names in 1.7.10). Backed by the
 * registry's ids; ids mods assign themselves are recorded on top (modern registries cannot be renumbered).
 */
public class ObjectIntIdentityMap implements IObjectIntIterable {
    private final IntFunction<Object> byId;
    private final ToIntFunction<Object> idOf;
    private final Map<Object, Integer> overrides = new IdentityHashMap<>();
    private final List<Object> byOverride = new ArrayList<>();
    /** Told when an object is put at an id another object holds (a mod swapping a registry entry); set by the owning registry. */
    java.util.function.BiConsumer<Object, Object> onSwap = (old, replacement) -> {};
    /** The object -> id table (unnamed field of 1.7.10's map), live: reads and writes go through this map's ids. */
    public final IdentityHashMap<Object, Integer> field_148749_a = new IdView();
    /** The id -> object table (unnamed field of 1.7.10's map), live: {@code set(id, object)} assigns the id. */
    public final List<Object> field_148748_b = new ListView();

    public ObjectIntIdentityMap() {
        this(id -> null, o -> -1);
    }

    public ObjectIntIdentityMap(IntFunction<Object> byId, ToIntFunction<Object> idOf) {
        this.byId = byId;
        this.idOf = idOf;
    }

    /** put(object, id) */
    public void func_148746_a(Object object, int id) {
        Object old = object == null ? null : func_148745_a(id);
        overrides.put(object, id);
        while (byOverride.size() <= id) byOverride.add(null);
        byOverride.set(id, object);
        if (old != null && old != object) onSwap.accept(old, object);
    }

    /** getId(object) */
    public int func_148747_b(Object object) {
        Integer id = overrides.get(object);
        return id != null ? id : idOf.applyAsInt(object);
    }

    /** getById(id) */
    public Object func_148745_a(int id) {
        if (id >= 0 && id < byOverride.size() && byOverride.get(id) != null) return byOverride.get(id);
        return byId.apply(id);
    }

    /** contains(id) */
    public boolean func_148744_b(int id) {
        return func_148745_a(id) != null;
    }

    private final class IdView extends IdentityHashMap<Object, Integer> {
        @Override
        public Integer get(Object key) {
            int id = func_148747_b(key);
            return id < 0 ? null : id;
        }

        @Override
        public boolean containsKey(Object key) {
            return get(key) != null;
        }

        @Override
        public Integer put(Object key, Integer value) {
            Integer old = get(key);
            if (value != null) func_148746_a(key, value);
            return old;
        }

        @Override
        public Integer remove(Object key) {
            // the registry's own ids cannot be taken back; ids a mod assigned are
            Integer old = get(key);
            Integer own = overrides.remove(key);
            if (own != null && own < byOverride.size() && byOverride.get(own) == key) byOverride.set(own, null);
            return old;
        }
    }

    private final class ListView extends java.util.AbstractList<Object> {
        @Override
        public Object get(int id) {
            return func_148745_a(id);
        }

        @Override
        public Object set(int id, Object object) {
            Object old = func_148745_a(id);
            if (object != null) func_148746_a(object, id);
            return old;
        }

        @Override
        public int size() {
            return Math.max(byOverride.size(), 4096);
        }
    }

    @Override
    public Iterator<Object> iterator() {
        List<Object> all = new ArrayList<>();
        for (Object o : byOverride) if (o != null) all.add(o);
        return all.iterator();
    }
}
