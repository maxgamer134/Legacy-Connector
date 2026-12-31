package org.kylebeep.legacyconnector.compat.jdk;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InvalidClassException;
import java.io.ObjectInputFilter;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** A hosted mod that sets its own filter merged with the one the stream already has, which is the layer's guard. */
class LegacyDeserializationMergeTest {
    @BeforeEach
    void enforce() {
        LegacyDeserialization.forcedMode = LegacyDeserialization.Mode.ENFORCE;
    }

    @AfterEach
    void reset() {
        LegacyDeserialization.forcedMode = null;
    }

    private static byte[] write(Object o) throws IOException {
        var out = new ByteArrayOutputStream();
        try (var s = new ObjectOutputStream(out)) {
            s.writeObject(o);
        }
        return out.toByteArray();
    }

    /** What a mod's own stream does: merge its filter with the stream's, when it has one, and set the result. */
    private static Object read(byte[] data, ObjectInputFilter own) throws IOException, ClassNotFoundException {
        try (ObjectInputStream s = LegacyDeserialization.objectInputStream(new ByteArrayInputStream(data))) {
            ObjectInputFilter current = s.getObjectInputFilter();
            LegacyDeserialization.setObjectInputFilter(s, current == null ? own : ObjectInputFilter.merge(own, current));
            return s.readObject();
        }
    }

    @Test
    void theMergedFilterEnds() throws Exception {
        List<String> value = new ArrayList<>(List.of("a", "b"));
        assertEquals(value, read(write(value), info -> ObjectInputFilter.Status.UNDECIDED));
        assertEquals(value, read(write(value), info -> ObjectInputFilter.Status.ALLOWED));
    }

    @Test
    void theModsRefusalStillCounts() throws Exception {
        byte[] data = write(new ArrayList<>(List.of("a")));
        assertThrows(InvalidClassException.class, () -> read(data,
                info -> info.serialClass() == ArrayList.class ? ObjectInputFilter.Status.REJECTED : ObjectInputFilter.Status.UNDECIDED));
    }

    @Test
    void theGuardStillRefuses() throws Exception {
        byte[] data = write(new java.net.InetSocketAddress(1));
        assertThrows(InvalidClassException.class, () -> read(data, info -> ObjectInputFilter.Status.UNDECIDED));
    }
}
