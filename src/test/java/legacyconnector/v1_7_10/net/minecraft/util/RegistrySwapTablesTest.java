package legacyconnector.v1_7_10.net.minecraft.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.google.common.collect.BiMap;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * 1.7.10 mods replace another mod's registry entry by writing the registry's raw tables: the id map's object -> id and id -> object
 * tables and the registry's object -> name view. Those writes reach the layer's swap bookkeeping.
 */
class RegistrySwapTablesTest {
    private static final class Entry {
        final String label;

        Entry(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    private static RegistryNamespaced registry(Map<String, Object> byName, List<Object> byId) {
        Map<Object, String> names = new java.util.IdentityHashMap<>();
        byName.forEach((n, o) -> names.put(o, n));
        return new RegistryNamespaced(byName::get, names::get, id -> id >= 0 && id < byId.size() ? byId.get(id) : null,
                o -> byId.indexOf(o), () -> byId.iterator());
    }

    @Test
    void swapThroughTheRawTablesTakesOverNameAndId() {
        Entry original = new Entry("original");
        Entry replacement = new Entry("replacement");
        Map<String, Object> byName = new HashMap<>();
        byName.put("mod:node", original);
        List<Object> byId = new ArrayList<>(List.of(new Entry("zero"), original));
        RegistryNamespaced registry = registry(byName, byId);
        ObjectIntIdentityMap ids = registry.underlyingIntegerMap;

        int id = ids.func_148747_b(original);
        assertEquals(1, id);
        ids.field_148749_a.put(replacement, id);
        ids.field_148748_b.set(id, replacement);
        ((BiMap<Object, Object>) registry.field_148758_b).forcePut(replacement, registry.field_148758_b.get(original));
        ids.field_148749_a.remove(original);

        assertSame(original, RegistryNamespaced.replacedBy(replacement), "the replacement stands for the original");
        assertEquals("mod:node", RegistryNamespaced.replacementName(replacement));
        assertSame(replacement, registry.getObject("mod:node"));
        assertSame(replacement, ids.func_148745_a(id));
        assertEquals(id, ids.func_148747_b(replacement));
        assertEquals("mod:node", registry.field_148758_b.get(replacement));
    }

    @Test
    void assigningAFreeIdIsNoSwap() {
        Entry fresh = new Entry("fresh");
        RegistryNamespaced registry = registry(new HashMap<>(), new ArrayList<>());
        registry.underlyingIntegerMap.field_148748_b.set(7, fresh);
        assertSame(fresh, registry.underlyingIntegerMap.func_148745_a(7));
        assertEquals(null, RegistryNamespaced.replacedBy(fresh));
    }
}
