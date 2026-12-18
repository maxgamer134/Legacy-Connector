package legacyconnector.v1_20_1.net.minecraftforge.common.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Forge's LazyOptional listeners: the field has Forge's name and type (mods' mixins shadow it), and invalidation tells each listener once. */
class LazyOptionalListenersTest {
    @Test
    void listenersFieldIsForgesSet() throws Exception {
        assertEquals(Set.class, LazyOptional.class.getDeclaredField("listeners").getType());
    }

    @Test
    void invalidateTellsEachListenerOnce() {
        LazyOptional<String> opt = LazyOptional.of(() -> "x");
        List<String> seen = new ArrayList<>();
        opt.addListener(o -> seen.add("a"));
        opt.addListener(o -> {
            seen.add("b");
            o.addListener(o2 -> seen.add("late"));   // added while invalidating: told at once, as the handle is no longer present
        });
        opt.invalidate();
        opt.invalidate();
        assertFalse(opt.isPresent());
        assertEquals(3, seen.size());
        assertEquals(Set.of("a", "b", "late"), Set.copyOf(seen));
    }
}
