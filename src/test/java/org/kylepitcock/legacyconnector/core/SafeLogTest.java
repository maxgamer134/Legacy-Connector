package org.kylepitcock.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import org.apache.logging.log4j.LogManager;
import org.junit.jupiter.api.Test;

/**
 * A thread whose log4j recursion depth went negative (mod code caught a StackOverflowError inside a log call) throws "Recursion depth became
 * negative" from every later log call. During mod loading one thread runs every mod, so the next mod's own warning failed its preInit and the
 * layer's warning then failed the whole registry event (a 1.7.10 pack: Artifice's config warning, then LegacyLifecycle.onRegister).
 */
class SafeLogTest {
    @Test
    void aBrokenThreadIsRepairedAndLogsAgain() {
        LogManager.getLogger("SafeLogTest").warn("first log call on this thread creates log4j's counter");
        int[] depth = SafeLog.depthForTest();
        assumeTrue(depth != null && depth.length > 0, "log4j's recursion counter is not reachable here");
        assertFalse(SafeLog.repairAfter("nothing"), "a healthy thread is left alone");

        depth[0] = -1; // what a StackOverflowError caught between the counter's decrement and its increment leaves
        assertTrue(SafeLog.repairAfter("a mod (preInit)"), "the broken counter is found");
        assertEquals(0, SafeLog.depthForTest()[0], "and put back to 0");
        assertFalse(SafeLog.repairAfter("a mod (init)"), "only once");
        assertDoesNotThrow(() -> LogManager.getLogger("SafeLogTest").warn("logging works again"));
    }

    @Test
    void theCounterIsReachable() {
        LogManager.getLogger("SafeLogTest").warn("first log call on this thread creates log4j's counter");
        assertNotNull(SafeLog.depthForTest(), "log4j's AbstractLogger recursion holder moved: SafeLog can no longer repair a broken thread");
    }
}
