package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

/** A hook as a line of the list the run time reads: empty columns between are kept, those at the end are not. */
class CoremodHookListLineTest {
    @Test
    void theLineOfTheList() {
        var plain = new CoremodHookDiscovery.Hook("a/B.c()V#head", "mod/Hooks", "x", "()V", List.of(), List.of());
        assertEquals("a/B.c()V#head\tmod/Hooks\tx\t()V\t", CoremodHookScan.line(plain, "", "1.7.10"));
        assertEquals("a/B.c()V#head\tmod/Hooks\tx\t()V\t\tB.f", CoremodHookScan.line(plain, "B.f", "1.7.10"));
        var moved = new CoremodHookDiscovery.Hook("a/B.c()V#head", "mod/Hooks", "x", "()V", List.of(), List.of(), "a/B.c()V#tail");
        assertEquals("a/B.c()V#head\tmod/Hooks\tx\t()V\t\t\ta/B.c()V#tail", CoremodHookScan.line(moved, "", "1.7.10"));
        var fuel = new CoremodHookDiscovery.Hook("a/B.c()Z#head", "mod/Hooks", "x", "()Z",
                List.of("invokestatic mod/Hooks.x()Z", "ifeq", "iconst_1", "ireturn"), List.of());
        assertEquals("a/B.c()Z#head\tmod/Hooks\tx\t()Z\tanswers:true:1", CoremodHookScan.line(fuel, "", "1.7.10"));
    }
}
