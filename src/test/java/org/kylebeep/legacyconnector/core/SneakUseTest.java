package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import org.junit.jupiter.api.Test;

class SneakUseTest {
    static class Player {
        boolean isSneaking() {
            return false;
        }
    }

    static class AsksOnClick {
        boolean onBlockActivated(Player player) {
            return !player.isSneaking();
        }
    }

    static class AsksElsewhere {
        boolean onBlockActivated(Player player) {
            return true;
        }

        boolean onEntityWalking(Player player) {
            return player.isSneaking();
        }
    }

    private static boolean asks(Class<?> type) throws IOException {
        try (var in = type.getClassLoader().getResourceAsStream(type.getName().replace('.', '/') + ".class")) {
            return SneakUse.rightClickAsksForSneak(in.readAllBytes());
        }
    }

    @Test
    void onlyARightClickThatReadsTheSneakKeyCounts() throws IOException {
        assertTrue(asks(AsksOnClick.class));
        assertFalse(asks(AsksElsewhere.class));
    }

    @Test
    void versionsBefore146() {
        assertTrue(SneakUse.beforeSneakSkipped("1.2.5"));
        assertTrue(SneakUse.beforeSneakSkipped("1.3.2"));
        assertTrue(SneakUse.beforeSneakSkipped("b1.7.3"));
        assertFalse(SneakUse.beforeSneakSkipped("1.4.7"));
        assertFalse(SneakUse.beforeSneakSkipped(""));
    }
}
