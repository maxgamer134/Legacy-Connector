package org.kylebeep.legacyconnector;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/** What classes of the layer hold for the whole game and tests before this one left there: gone for a test, and there again when it is closed. */
public final class EmptiedForTest implements AutoCloseable {
    private final List<Runnable> back = new ArrayList<>();

    /** A static map or collection. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public EmptiedForTest and(Class<?> owner, String field) {
        try {
            var f = owner.getDeclaredField(field);
            f.setAccessible(true);
            Object held = f.get(null);
            if (held instanceof Map map) {
                List<Map.Entry> before = new ArrayList<>();
                for (Object e : map.entrySet()) before.add(new java.util.AbstractMap.SimpleEntry((Map.Entry) e));
                map.clear();
                back.add(() -> {
                    map.clear();
                    for (Map.Entry e : before) map.put(e.getKey(), e.getValue());
                });
            } else if (held instanceof Collection all) {
                List<Object> before = new ArrayList<>(all);
                all.clear();
                back.add(() -> {
                    all.clear();
                    all.addAll(before);
                });
            } else throw new AssertionError(owner + "." + field + " is neither a map nor a collection");
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
        return this;
    }

    /** The places of an array from {@code first} on. */
    public <T> EmptiedForTest from(T[] array, int first) {
        T[] before = java.util.Arrays.copyOfRange(array, first, array.length);
        java.util.Arrays.fill(array, first, array.length, null);
        back.add(() -> System.arraycopy(before, 0, array, first, before.length));
        return this;
    }

    @Override
    public void close() {
        back.forEach(Runnable::run);
        back.clear();
    }
}
