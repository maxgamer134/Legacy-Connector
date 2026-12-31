package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicIntegerArray;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The notes the loader listed (the form {@code CoremodStatics} writes) reach the game's copy of a coremod's class. */
class CoremodStaticStateTest {
    static final class Notes {
        static int patched;
        static String last = "none";
        static TimeUnit unit;
        static boolean[] flags = new boolean[2];
        static Map<String, List<Integer>> made;
        static final List<String> SEEN = new ArrayList<>(List.of("own"));
        static final AtomicInteger COUNT = new AtomicInteger();
        static final AtomicIntegerArray COUNTS = new AtomicIntegerArray(3);
    }

    static final class Started {
        static int patched;
    }

    static final class Partly {
        static int first;
        static final Object SECOND = new Object();
    }

    private static String line(Class<?> type, String field, String desc, String value) {
        return String.join("\t", type.getName(), field, desc, value);
    }

    @Test
    void theNotesAreWritten() {
        List<String> seen = Notes.SEEN;
        boolean[] flags = Notes.flags;
        assertEquals(List.of(Notes.class.getName()), CoremodStaticState.write(List.of(
                line(Notes.class, "patched", "I", "[\"I\",\"11\"]"),
                line(Notes.class, "last", "Ljava/lang/String;", "[\"T\",\"a\\tb\"]"),
                line(Notes.class, "unit", "Ljava/util/concurrent/TimeUnit;", "[\"E\",\"java.util.concurrent.TimeUnit\",\"DAYS\"]"),
                line(Notes.class, "flags", "[Z", "[\"[\",\"boolean\",[\"Z\",\"false\"],[\"Z\",\"true\"]]"),
                line(Notes.class, "made", "Ljava/util/Map;", "[\"map\",\"java.util.TreeMap\",[\"T\",\"k\"],[\"list\",\"java.util.ArrayList\",[\"I\",\"5\"],[\"null\"]]]"),
                line(Notes.class, "SEEN", "Ljava/util/List;", "[\"list\",\"java.util.ArrayList\",[\"T\",\"x\"],[\"T\",\"y\"]]"),
                line(Notes.class, "COUNT", "Ljava/util/concurrent/atomic/AtomicInteger;", "[\"AI\",\"4\"]"),
                line(Notes.class, "COUNTS", "Ljava/util/concurrent/atomic/AtomicIntegerArray;", "[\"AI[\",\"0\",\"1\",\"2\"]")), Class::forName));
        assertEquals(11, Notes.patched);
        assertEquals("a\tb", Notes.last);
        assertEquals(TimeUnit.DAYS, Notes.unit);
        assertSame(flags, Notes.flags);
        assertArrayEquals(new boolean[] {false, true}, Notes.flags);
        assertEquals(TreeMap.class, Notes.made.getClass());
        assertEquals("{k=[5, null]}", Notes.made.toString());
        assertSame(seen, Notes.SEEN);
        assertEquals(List.of("x", "y"), Notes.SEEN);
        assertEquals(4, Notes.COUNT.get());
        assertEquals("[0, 1, 2]", Notes.COUNTS.toString());
    }

    /** At the start of the game: the files beside the hook lists the loader named, for the versions asked for. */
    @Test
    void theFilesBesideTheHookListsAreRead(@TempDir Path dir) throws Exception {
        Path old = dir.resolve("coremod-hooks-1.7.10.txt"), other = dir.resolve("coremod-hooks-1.12.2.txt");
        Files.writeString(dir.resolve("coremod-state-1.7.10.txt"), line(Started.class, "patched", "I", "[\"I\",\"7\"]") + "\n");
        Files.writeString(dir.resolve("coremod-state-1.12.2.txt"), line(Started.class, "patched", "I", "[\"I\",\"12\"]") + "\n");
        String property = "legacyconnector.coremodHooks", before = System.getProperty(property);
        System.setProperty(property, old + File.pathSeparator + other);
        try {
            CoremodStaticState.apply("1.6.4"::equals, Class::forName);
            assertEquals(0, Started.patched);
            CoremodStaticState.apply("1.12.2"::equals, Class::forName);
            assertEquals(12, Started.patched);
            CoremodStaticState.apply("1.7.10"::equals, Class::forName);
            assertEquals(7, Started.patched);
        } finally {
            if (before == null) System.clearProperty(property);
            else System.setProperty(property, before);
        }
    }

    @Test
    void aClassGetsAllOfItsNotesOrNone() {
        assertEquals(List.of(), CoremodStaticState.write(List.of(line(Partly.class, "first", "I", "[\"I\",\"1\"]"),
                line(Partly.class, "SECOND", "Ljava/lang/Object;", "[\"T\",\"x\"]"), "absent.Type\tf\tI\t[\"I\",\"1\"]", "broken"), Class::forName));
        assertEquals(0, Partly.first);
    }
}
