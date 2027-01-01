package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import org.junit.jupiter.api.Test;

/** No call may reach the empty list or map the views themselves are. */
class CollectionViewsTest {
    @Test
    void everyCallIsPassedOn() {
        assertEquals(List.of("ensureCapacity", "trimToSize"), own(ArrayList.class, ArrayListView.class)); // room only, no content
        assertEquals(List.of(), own(HashMap.class, HashMapView.class));
    }

    private static List<String> own(Class<?> base, Class<?> view) {
        List<String> out = new ArrayList<>();
        for (Method m : base.getMethods()) {
            if (Modifier.isStatic(m.getModifiers()) || m.getDeclaringClass() != base) continue;
            try {
                if (view.getMethod(m.getName(), m.getParameterTypes()).getDeclaringClass() != view) out.add(m.getName());
            } catch (NoSuchMethodException e) {
                out.add(m.getName() + Arrays.toString(m.getParameterTypes()));
            }
        }
        out.sort(null);
        return out;
    }
}
