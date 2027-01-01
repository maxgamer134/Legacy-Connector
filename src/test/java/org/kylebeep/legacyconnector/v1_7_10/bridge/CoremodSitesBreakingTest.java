package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** The client's half of breaking one part of a block: what a hook is told and what its answer does. The server's half runs in {@code RemovalHooks1710MixinTest}. */
class CoremodSitesBreakingTest {
    static final List<String> TOLD = new ArrayList<>();
    static boolean answer;

    public static class Hooks {
        public static boolean onBreak(int x, int y, int z) {
            TOLD.add("break " + x + " " + y + " " + z);
            return answer;
        }

        public static void onClick() {
            TOLD.add("click");
        }

        public static boolean endsClick(int x, int y, int z, int side) {
            TOLD.add("click " + x + " " + y + " " + z + " " + side);
            return answer;
        }
    }

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @BeforeEach
    void forget() {
        TOLD.clear();
    }

    private static final BlockPos AT = new BlockPos(3, 64, -5);

    @Test
    void aYesKeepsTheClientFromTakingTheWholeBlockAway() throws Exception {
        assertFalse(CoremodSitesBreaking.Client.removed(AT), "no hook");
        HookAt.with(CoremodSitesBreaking.Client.REMOVED, Hooks.class, "onBreak", "(III)Z", "", () -> {
            answer = true;
            assertTrue(CoremodSitesBreaking.Client.removed(AT));
            answer = false;
            assertFalse(CoremodSitesBreaking.Client.removed(AT));
        });
        assertEquals(List.of("break 3 64 -5", "break 3 64 -5"), TOLD);
    }

    @Test
    void theClickIsToldAndMayBeEnded() throws Exception {
        assertFalse(CoremodSitesBreaking.Client.clicked(AT, Direction.EAST), "no hook");
        HookAt.with(CoremodSitesBreaking.Client.CLICKED, Hooks.class, "onClick", "()V", "", () -> assertFalse(CoremodSitesBreaking.Client.clicked(AT, Direction.EAST)));
        answer = true;
        HookAt.with(CoremodSitesBreaking.Client.CLICKED, Hooks.class, "endsClick", "(IIII)Z", "", () -> assertTrue(CoremodSitesBreaking.Client.clicked(AT, Direction.EAST)));
        assertEquals(List.of("click", "click 3 64 -5 5"), TOLD);
    }
}
