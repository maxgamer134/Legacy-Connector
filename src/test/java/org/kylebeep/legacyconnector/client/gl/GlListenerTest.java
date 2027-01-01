package org.kylebeep.legacyconnector.client.gl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL43C;

/** The log keeps hearing the driver when the game or a mod sets its own listener after it, and that listener gets what it asked for. */
class GlListenerTest {
    private static final int HIGH = GL43C.GL_DEBUG_SEVERITY_HIGH, MEDIUM = GL43C.GL_DEBUG_SEVERITY_MEDIUM, LOW = GL43C.GL_DEBUG_SEVERITY_LOW, NOTE = GL43C.GL_DEBUG_SEVERITY_NOTIFICATION;
    private static final long OURS = 100, GAMES = 200, MODS = 300;

    /** What a context remembers about its messages. */
    private static final class Context implements GlListener.Driver {
        long function, user;
        final Map<Integer, Boolean> caps = new TreeMap<>(Map.of(GL43C.GL_DEBUG_OUTPUT, false, GL43C.GL_DEBUG_OUTPUT_SYNCHRONOUS, false));
        final Map<Integer, Boolean> levels = new TreeMap<>(Map.of(HIGH, true, MEDIUM, true, LOW, false, NOTE, true));

        @Override
        public long pointer(int name) {
            return name == GL43C.GL_DEBUG_CALLBACK_FUNCTION ? function : user;
        }

        @Override
        public boolean enabled(int cap) {
            return caps.get(cap);
        }

        @Override
        public void enable(int cap, boolean on) {
            caps.put(cap, on);
        }

        @Override
        public void level(int severity, boolean on) {
            levels.replaceAll((s, was) -> severity == GL11C.GL_DONT_CARE || s == severity ? on : was);
        }

        @Override
        public void listener(long function, long user) {
            this.function = function;
            this.user = user;
        }

        void assertTheLogHearsAll() {
            assertEquals(OURS, function);
            assertFalse(caps.containsValue(false), caps.toString());
            assertFalse(levels.containsValue(false), levels.toString());
        }
    }

    /** The calls of the game's GlDebug.enableDebugCallback(verbosity, false), as the driver and then the log get them. */
    private static void gameListens(Context c, GlListener log, long function, int verbosity) {
        c.enable(GL43C.GL_DEBUG_OUTPUT, true);
        if (log != null) log.switched(GL43C.GL_DEBUG_OUTPUT, true);
        int[] levels = {HIGH, MEDIUM, LOW, NOTE};
        for (int i = 0; i < levels.length; i++) {
            c.level(levels[i], i < verbosity);
            if (log != null) log.chose(GL11C.GL_DONT_CARE, GL11C.GL_DONT_CARE, levels[i], 0, i < verbosity);
        }
        c.listener(function, 7);
        if (log != null) log.set(function, 7);
    }

    @Test
    void aListenerSetAfterTheLogDoesNotSilenceIt() {
        Context c = new Context();
        gameListens(c, null, GAMES, 1);
        GlListener log = new GlListener(c, OURS, 1);
        c.assertTheLogHearsAll();
        gameListens(c, log, MODS, 2);
        c.assertTheLogHearsAll();
        assertEquals(MODS, log.function());
        assertEquals(7, log.user());
        assertTrue(log.passes(HIGH) && log.passes(MEDIUM));
        assertFalse(log.passes(LOW) || log.passes(NOTE));
    }

    @Test
    void switchingTheMessagesOffStopsThemForTheOthersOnly() {
        Context c = new Context();
        gameListens(c, null, GAMES, 1);
        GlListener log = new GlListener(c, OURS, 1);
        c.enable(GL43C.GL_DEBUG_OUTPUT, false);
        log.switched(GL43C.GL_DEBUG_OUTPUT, false);
        c.assertTheLogHearsAll();
        assertFalse(log.passes(HIGH));
        log.end();
        assertFalse(c.caps.get(GL43C.GL_DEBUG_OUTPUT));
    }

    @Test
    void theEndLeavesWhatTheOthersSetLast() {
        Context c = new Context(), without = new Context();
        gameListens(c, null, GAMES, 1);
        GlListener log = new GlListener(c, OURS, 1);
        gameListens(c, log, MODS, 2);
        log.end();
        gameListens(without, null, GAMES, 1);
        gameListens(without, null, MODS, 2);
        assertEquals(without.function, c.function);
        assertEquals(without.user, c.user);
        assertEquals(without.caps, c.caps);
        assertEquals(without.levels, c.levels);
    }

    @Test
    void theTableTellsTheLogAboutEveryCallThatCanTakeItsPlace() {
        for (String call : new String[] {"glDebugMessageCallback", "glDebugMessageControl", "glEnable", "glDisable"}) assertTrue(GlTable.index(call) >= 0);
    }
}
