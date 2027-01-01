package org.kylebeep.legacyconnector.loader.transform.compat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Only a build that has the API's implementation and no hook class of its own gets the layer's hooks, after the handlers it has. */
class AppleCoreHooks1710Test {
    private static final String API = "squeek/applecore/api/AppleCoreAPI", IMPL = "squeek/applecore/api_impl/AppleCoreDispatcherImpl", HOOKS = "squeek/applecore/asm/Hooks";

    @Test
    void onlyABuildWithoutHooksOfItsOwn() {
        Map<String, byte[]> out = new HashMap<>(Map.of("list", "a\tb\tc\td\t\n".getBytes(StandardCharsets.UTF_8)));
        assertFalse(AppleCoreHooks1710.addTo(Set.of(API), out, "list"), "a mod that carries the API only");
        assertFalse(AppleCoreHooks1710.addTo(Set.of(API, IMPL, HOOKS), out, "list"), "an older build");
        assertEquals("a\tb\tc\td\t\n", new String(out.get("list"), StandardCharsets.UTF_8));
        assertTrue(AppleCoreHooks1710.addTo(Set.of(API, IMPL), out, "list"));
        String text = new String(out.get("list"), StandardCharsets.UTF_8);
        assertTrue(text.startsWith("a\tb\tc\td\t\nnet/minecraft/util/FoodStats.func_75118_a("));
        assertEquals(1 + 14 + 16, text.lines().count());
        text.lines().skip(1).forEach(l -> assertEquals(4, l.split("\t").length, l));
    }
}
