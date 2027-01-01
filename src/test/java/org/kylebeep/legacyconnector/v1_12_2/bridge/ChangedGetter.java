package org.kylebeep.legacyconnector.v1_12_2.bridge;

import java.util.HashSet;
import java.util.Set;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.v1_7_10.bridge.HookedPlace;

/** A run in which a coremod changed a getter on some classes, as the loader's list says it at a start. */
public final class ChangedGetter {
    private ChangedGetter() {}

    /** {@code seen}: the classes whose answer is asked in {@code body}, which is remembered by class. */
    @SuppressWarnings("unchecked")
    public static void with(CoremodGetters1122.Getter getter, Class<?> changed, Set<Class<?>> seen, HookedPlace.Body body) throws Exception {
        var names = CoremodGetters1122.Getter.class.getDeclaredField("changed");
        var answers = CoremodGetters1122.Getter.class.getDeclaredField("answers");
        names.setAccessible(true);
        answers.setAccessible(true);
        var set = (Set<String>) names.get(getter);
        var before = new HashSet<>(set);
        boolean any = getter.any();
        var remembered = (ClassValue<Boolean>) answers.get(getter);
        try {
            set.add(changed.getName());
            Allocated.set(getter, CoremodGetters1122.Getter.class, "any", true);
            seen.forEach(remembered::remove);
            body.run();
        } finally {
            set.clear();
            set.addAll(before);
            Allocated.set(getter, CoremodGetters1122.Getter.class, "any", any);
            seen.forEach(remembered::remove);
        }
    }
}
