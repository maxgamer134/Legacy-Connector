package org.kylebeep.legacyconnector.core.drive;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class LogOnceTest {
    private static Throwable thrown(String message, int line) {
        RuntimeException e = new RuntimeException(message);
        e.setStackTrace(new StackTraceElement[] {new StackTraceElement("a.B", "c", "B.java", line)});
        return e;
    }

    @Test
    void theSameExceptionFromTheSamePlaceIsWrittenOnce() {
        LogOnce once = new LogOnce();
        assertTrue(once.first(LogOnce.key("l", thrown("x", 1), "")));
        assertFalse(once.first(LogOnce.key("l", thrown("x", 1), "")));
        assertFalse(once.first(LogOnce.key("l", thrown("x", 1), "")));
        assertTrue(once.first(LogOnce.key("l", thrown("x", 2), "")));
        assertEquals("DRIVE log: 2 repeats of 1 exceptions were counted and not written", once.summary());
    }

    @Test
    void theBusMessageIsReadByItsFirstLines() {
        String trace = "Exception caught\n".repeat(12);
        assertEquals(LogOnce.key("b", null, trace + "Event: @1"), LogOnce.key("b", null, trace + "Event: @2"));
        assertNotEquals(LogOnce.key("b", null, "one"), LogOnce.key("b", null, "two"));
    }
}
