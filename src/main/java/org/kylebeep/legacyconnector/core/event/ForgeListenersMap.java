package org.kylebeep.legacyconnector.core.event;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Enumeration;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Function;

/**
 * Forge's {@code EventBus.listeners}: each registered object with the entries of its handlers. The layer's bus dispatches from lists of its own, so
 * this map is brought up to date only when someone uses it: registering and posting cost nothing more. As in Forge, what a mod takes out of it stays
 * out and changes no dispatch.
 */
public final class ForgeListenersMap<T> extends ConcurrentHashMap<Object, ArrayList<T>> {
    private static final long serialVersionUID = 1L;

    private final transient ReflectiveEventBus bus;
    private final transient Function<ReflectiveEventBus.Handled, T> entry;
    /** The registrations entered so far: object to the bus's mark for that registration. */
    private final transient Map<Object, Object> entered = new IdentityHashMap<>();
    /** The objects {@link #fill} gave an entry. One without an entry now was taken out by a mod, in whichever way (also through an iterator). */
    private final transient Set<Object> filled = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
    private transient volatile long seen = -1;

    public ForgeListenersMap(ReflectiveEventBus bus, Function<ReflectiveEventBus.Handled, T> entry) {
        this.bus = bus;
        this.entry = entry;
    }

    private void fill() {
        long now = bus.changes();
        if (seen == now) return;
        Map<Object, Object> live = bus.registrations();
        synchronized (entered) {
            entered.keySet().removeIf(owner -> {
                if (live.containsKey(owner)) return false;
                ForgeListenersMap.super.remove(owner);
                filled.remove(owner);
                return true;
            });
            live.forEach((owner, mark) -> {
                if (entered.put(owner, mark) == mark) return;
                filled.remove(owner);
                ArrayList<T> handlers = new ArrayList<>();
                for (var handled : bus.annotatedHandlers(owner)) handlers.add(entry.apply(handled));
                if (handlers.isEmpty()) return;
                ForgeListenersMap.super.put(owner, handlers);
                filled.add(owner);
            });
            seen = now;
        }
    }

    /** The bus unregisters {@code owner}: its entry as it stands, taken out. Does not bring the map up to date (mods unregister often). */
    public ArrayList<T> take(Object owner) {
        synchronized (entered) {
            entered.remove(owner);
            filled.remove(owner);
        }
        return super.remove(owner);
    }

    /** The bus is emptied, and this map with it. */
    public void reset() {
        synchronized (entered) {
            entered.clear();
            filled.clear();
            seen = -1;
        }
        super.clear();
    }

    /** Whether a mod removed the object's entry: Forge's {@code unregister} then finds no handlers to take off, so the object goes on hearing. */
    public boolean isTakenOut(Object owner) {
        synchronized (entered) {
            return filled.contains(owner) && !super.containsKey(owner);
        }
    }

    @Override
    public ArrayList<T> get(Object key) {
        fill();
        return super.get(key);
    }

    @Override
    public ArrayList<T> getOrDefault(Object key, ArrayList<T> other) {
        fill();
        return super.getOrDefault(key, other);
    }

    @Override
    public boolean containsValue(Object value) {
        fill();
        return super.containsValue(value);
    }

    @Override
    public KeySetView<Object, ArrayList<T>> keySet() {
        fill();
        return super.keySet();
    }

    @Override
    public Enumeration<Object> keys() {
        fill();
        return super.keys();
    }

    @Override
    public Collection<ArrayList<T>> values() {
        fill();
        return super.values();
    }

    @Override
    public Enumeration<ArrayList<T>> elements() {
        fill();
        return super.elements();
    }

    @Override
    public Set<Map.Entry<Object, ArrayList<T>>> entrySet() {
        fill();
        return super.entrySet();
    }

    @Override
    public void forEach(BiConsumer<? super Object, ? super ArrayList<T>> action) {
        fill();
        super.forEach(action);
    }

    @Override
    public int size() {
        fill();
        return super.size();
    }

    @Override
    public long mappingCount() {
        fill();
        return super.mappingCount();
    }

    @Override
    public boolean isEmpty() {
        fill();
        return super.isEmpty();
    }

    @Override
    public ArrayList<T> put(Object key, ArrayList<T> value) {
        fill();
        return super.put(key, value);
    }

    @Override
    public ArrayList<T> putIfAbsent(Object key, ArrayList<T> value) {
        fill();
        return super.putIfAbsent(key, value);
    }

    @Override
    public ArrayList<T> computeIfAbsent(Object key, Function<? super Object, ? extends ArrayList<T>> make) {
        fill();
        return super.computeIfAbsent(key, make);
    }

    @Override
    public ArrayList<T> compute(Object key, BiFunction<? super Object, ? super ArrayList<T>, ? extends ArrayList<T>> make) {
        fill();
        return super.compute(key, make);
    }

    @Override
    public ArrayList<T> remove(Object key) {
        fill();
        return super.remove(key);
    }

    /** A mod's; the bus has {@link #reset}. */
    @Override
    public void clear() {
        fill();
        super.clear();
    }

    @Override
    public boolean remove(Object key, Object value) {
        fill();
        return super.remove(key, value);
    }

    @Override
    public String toString() {
        fill();
        return super.toString();
    }
}
