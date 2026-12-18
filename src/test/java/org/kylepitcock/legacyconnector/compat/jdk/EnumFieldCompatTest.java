package org.kylepitcock.legacyconnector.compat.jdk;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Legacy writes of Enum.ordinal / Enum.name and of an enum's values array, as redirected by the loader into ReflectionCompat. */
class EnumFieldCompatTest {
    enum Reordered { A, B, C }

    enum Renamed { FIRST }

    enum Swapped { X, Y }

    enum Checked { ONE }

    private static final class Holder {
        @SuppressWarnings("unused")
        private static final String TEXT = new String("text");
    }

    @Test
    void legacyOrdinalSequenceWorksWithoutOpeningJavaBase() throws Exception {
        Field ordinal = ReflectionCompat.getDeclaredField(Enum.class, "ordinal");
        assertDoesNotThrow(() -> ReflectionCompat.setAccessible(ordinal, true));
        ReflectionCompat.set(ordinal, Reordered.C, 0);
        ReflectionCompat.setInt(ordinal, Reordered.A, 2);
        assertEquals(0, Reordered.C.ordinal());
        assertEquals(2, Reordered.A.ordinal());
        assertEquals(2, ReflectionCompat.getInt(ordinal, Reordered.A));
        assertEquals(0, ReflectionCompat.get(ordinal, Reordered.C));
        assertEquals(1, Reordered.B.ordinal());
    }

    @Test
    void nameCanBeWritten() throws Exception {
        Field name = ReflectionCompat.getDeclaredField(Enum.class, "name");
        ReflectionCompat.setAccessible(name, true);
        ReflectionCompat.set(name, Renamed.FIRST, "SECOND");
        assertEquals("SECOND", Renamed.FIRST.name());
        assertEquals("SECOND", ReflectionCompat.get(name, Renamed.FIRST));
    }

    @Test
    void writesAreCheckedLikeFieldSet() throws Exception {
        Field ordinal = Enum.class.getDeclaredField("ordinal");
        Field name = Enum.class.getDeclaredField("name");
        assertTrue(EnumFieldCompat.isEnumInternal(ordinal));
        assertThrows(NullPointerException.class, () -> ReflectionCompat.setInt(ordinal, null, 1));
        assertThrows(IllegalArgumentException.class, () -> ReflectionCompat.setInt(ordinal, "not an enum", 1));
        assertThrows(IllegalArgumentException.class, () -> ReflectionCompat.set(ordinal, Checked.ONE, 1L));
        assertThrows(IllegalArgumentException.class, () -> ReflectionCompat.set(ordinal, Checked.ONE, "1"));
        assertThrows(IllegalArgumentException.class, () -> ReflectionCompat.set(name, Checked.ONE, 7));
        ReflectionCompat.set(ordinal, Checked.ONE, (short) 0);
        assertEquals(0, Checked.ONE.ordinal());
        assertEquals("ONE", Checked.ONE.name());
    }

    @Test
    void replacedValuesArrayDropsCachedConstants() throws Exception {
        assertArrayEquals(new Swapped[] {Swapped.X, Swapped.Y}, Swapped.class.getEnumConstants());
        assertSame(Swapped.X, Enum.valueOf(Swapped.class, "X"));
        Field values = null;
        for (Field f : Swapped.class.getDeclaredFields()) {
            if (Modifier.isStatic(f.getModifiers()) && f.getType() == Swapped[].class) values = f;
        }
        assertTrue(EnumFieldCompat.isValuesArray(values));
        Field ordinal = ReflectionCompat.getDeclaredField(Enum.class, "ordinal");
        ReflectionCompat.setAccessible(ordinal, true);
        ReflectionCompat.setInt(ordinal, Swapped.Y, 0);
        ReflectionCompat.setInt(ordinal, Swapped.X, 1);
        ReflectionCompat.setAccessible(values, true);
        ReflectionCompat.set(values, null, new Swapped[] {Swapped.Y, Swapped.X});

        assertArrayEquals(new Swapped[] {Swapped.Y, Swapped.X}, Swapped.values());
        assertArrayEquals(new Swapped[] {Swapped.Y, Swapped.X}, Swapped.class.getEnumConstants());
        List<Swapped> iterated = new ArrayList<>(EnumSet.allOf(Swapped.class));
        assertEquals(List.of(Swapped.Y, Swapped.X), iterated);
        assertSame(Swapped.X, Enum.valueOf(Swapped.class, "X"));
    }

    @Test
    void forcedAccessProbeMatchesThisJvm() {
        assertTrue(ReflectionCompat.canForceAccess());
    }

    @Test
    void unsafeFallbackRefusesWrongTargetsAndValues() throws Exception {
        // a raw write into an object of another class or of a wrong-typed reference would corrupt the heap
        Field size = ArrayList.class.getDeclaredField("size");
        assertThrows(Exception.class, () -> ReflectionCompat.setInt(size, new Object(), 5));
        Field text = Holder.class.getDeclaredField("TEXT");
        assertThrows(IllegalAccessException.class, () -> ReflectionCompat.set(text, null, 5));
        text.setAccessible(true);
        assertEquals("text", text.get(null));
        assertFalse(EnumFieldCompat.isValuesArray(text));
    }
}
