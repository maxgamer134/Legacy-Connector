package org.kylebeep.legacyconnector.compat.kubejs;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.minetweaker.MineTweakerImplementationAPI;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** The reload handlers of MineTweaker 3 add-ons, here around a run of translated scripts; CraftTweaker's own run needs a server. */
class MineTweakerReload1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void handlersRunAroundEveryRun() {
        List<String> seen = new ArrayList<>();
        var broken = MineTweakerImplementationAPI.onReloadEvent(e -> {
            throw new IllegalStateException("broken");
        });
        var before = MineTweakerImplementationAPI.onReloadEvent(e -> seen.add("before " + ZenAddons.running()));
        var after = MineTweakerImplementationAPI.onPostReload(e -> seen.add("after " + ZenAddons.running()));
        try {
            ZenAddons.beginRun();
            seen.add("scripts");
            ZenAddons.endRun();
            assertEquals(List.of("before true", "scripts", "after true"), seen);
            before.close();
            ZenAddons.beginRun();
            ZenAddons.endRun();
            assertEquals(List.of("before true", "scripts", "after true", "after true"), seen);
        } finally {
            broken.close();
            before.close();
            after.close();
        }
    }
}
