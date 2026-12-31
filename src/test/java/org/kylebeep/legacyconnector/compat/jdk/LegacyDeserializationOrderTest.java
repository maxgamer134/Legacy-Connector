package org.kylebeep.legacyconnector.compat.jdk;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InvalidClassException;
import java.io.ObjectInputFilter;
import java.io.ObjectInputFilter.Status;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BinaryOperator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** However a mod puts its own filter and the layer's together, the answer is the layer's refusals and the mod's, as when each is asked once. */
class LegacyDeserializationOrderTest {
    /** (the mod's filter, the one read from the stream) to the filter the mod sets; null: it sets none. */
    private static final Map<String, BinaryOperator<ObjectInputFilter>> ORDERS = new LinkedHashMap<>();

    static {
        ORDERS.put("the mod sets none", (own, found) -> null);
        ORDERS.put("own alone", (own, found) -> own);
        ORDERS.put("own first", ObjectInputFilter::merge);
        ORDERS.put("own last", (own, found) -> ObjectInputFilter.merge(found, own));
        ORDERS.put("found twice, own first", (own, found) -> ObjectInputFilter.merge(ObjectInputFilter.merge(own, found), found));
        ORDERS.put("found twice, own last", (own, found) -> ObjectInputFilter.merge(found, ObjectInputFilter.merge(found, own)));
        ORDERS.put("merged with itself", (own, found) -> ObjectInputFilter.merge(ObjectInputFilter.merge(own, found), ObjectInputFilter.merge(own, found)));
        ORDERS.put("found asked by hand", (own, found) -> info -> {
            Status s = own.checkInput(info);
            return s != Status.UNDECIDED ? s : found.checkInput(info);
        });
        ORDERS.put("the found one only", (own, found) -> found);
    }

    private record Info(Class<?> serialClass, long arrayLength, long depth, long references, long streamBytes) implements ObjectInputFilter.FilterInfo {}

    private static Info of(Class<?> type) {
        return new Info(type, -1, 1, 1, 10);
    }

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

    private static Object read(byte[] data, Status answer, BinaryOperator<ObjectInputFilter> order) throws IOException, ClassNotFoundException {
        try (ObjectInputStream s = LegacyDeserialization.objectInputStream(new ByteArrayInputStream(data))) {
            ObjectInputFilter set = order.apply(info -> answer, s.getObjectInputFilter());
            if (set != null) LegacyDeserialization.setObjectInputFilter(s, set);
            return s.readObject();
        }
    }

    private static List<byte[]> refused() throws IOException {
        List<byte[]> out = new ArrayList<>();
        var outside = new javax.management.BadAttributeValueExpException("x");
        out.add(write(outside));
        out.add(write(new ArrayList<>(List.of(1, outside))));
        out.add(write(new javax.management.BadAttributeValueExpException[] {outside}));
        out.add(write(new org.kylebeep.legacyconnector.compat.jdk.shadow.org.apache.commons.collections.functors.FakeTransformer()));
        out.add(write(new org.joml.Vector3f(1, 2, 3)));
        byte[] tooLong = write(new long[0]);
        tooLong[tooLong.length - 4] = 5; // the length is the last four bytes
        out.add(tooLong);
        return out;
    }

    @Test
    void whatIsRefusedStaysRefusedInEveryOrder() throws Exception {
        for (var order : ORDERS.entrySet()) {
            for (Status answer : Status.values()) {
                int i = 0;
                for (byte[] data : refused()) {
                    assertThrows(InvalidClassException.class, () -> read(data, answer, order.getValue()), order.getKey() + ", " + answer + ", data " + i++);
                }
            }
        }
    }

    @Test
    void whatIsAllowedIsReadInEveryOrder() throws Exception {
        List<Object> value = new ArrayList<>(List.of(1, new java.math.BigDecimal("1.5")));
        for (var order : ORDERS.entrySet()) {
            for (Status answer : List.of(Status.UNDECIDED, Status.ALLOWED)) assertEquals(value, read(write(value), answer, order.getValue()), order.getKey());
        }
        for (var order : ORDERS.entrySet()) {
            if (order.getKey().equals("the mod sets none") || order.getKey().equals("the found one only")) continue; // the mod's filter is not in it
            assertThrows(InvalidClassException.class, () -> read(write(value), Status.REJECTED, order.getValue()), order.getKey());
        }
    }

    /** Every answer of the mod's filter and of the one the stream had before, against the rule written out: exactly it, never more. */
    @Test
    void theAnswerIsTheRuleWrittenOut() {
        List<Status> before = new ArrayList<>(List.of(Status.values()));
        before.add(null); // no filter
        Info deep = new Info(ArrayList.class, -1, LegacyDeserialization.MAX_DEPTH + 1, 1, 10);
        for (var order : ORDERS.entrySet()) for (Status previous : before) for (Status own : Status.values()) {
            for (Info info : List.of(of(ArrayList.class), of(java.net.InetSocketAddress.class), of(null), deep)) {
                var guard = new LegacyDeserialization.Guard(LegacyDeserializationOrderTest.class, previous == null ? null : i -> previous, false);
                guard.modFilter = order.getValue().apply(i -> own, guard);
                boolean asked = guard.modFilter != null && guard.modFilter != guard;
                Status expected;
                if (previous == Status.REJECTED || asked && own == Status.REJECTED || info == deep || info.serialClass() == java.net.InetSocketAddress.class) expected = Status.REJECTED;
                else if (info.serialClass() != null || previous == Status.ALLOWED || asked && own == Status.ALLOWED) expected = Status.ALLOWED;
                else expected = Status.UNDECIDED;
                assertEquals(expected, guard.checkInput(info), order.getKey() + ", before " + previous + ", own " + own + ", " + info);
                assertEquals(expected, guard.checkInput(info), "asked a second time");
            }
        }
    }

    @Test
    void aFilterThatThrowsLeavesNothingBehind() {
        var guard = new LegacyDeserialization.Guard(LegacyDeserializationOrderTest.class, null, false);
        guard.modFilter = i -> {
            throw new IllegalStateException("the mod's");
        };
        assertThrows(IllegalStateException.class, () -> guard.checkInput(of(ArrayList.class)));
        guard.modFilter = i -> Status.ALLOWED;
        assertEquals(Status.REJECTED, guard.checkInput(of(java.net.InetSocketAddress.class)));
    }

    @Test
    void anotherThreadIsAnsweredInFullMeanwhile() throws Exception {
        var guard = new LegacyDeserialization.Guard(LegacyDeserializationOrderTest.class, null, false);
        Status[] seen = new Status[1];
        guard.modFilter = i -> {
            if (i.serialClass() != ArrayList.class) return Status.UNDECIDED;
            Thread other = new Thread(() -> seen[0] = guard.checkInput(of(java.net.InetSocketAddress.class)));
            other.start();
            try {
                other.join();
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
            return Status.UNDECIDED;
        };
        assertEquals(Status.ALLOWED, guard.checkInput(of(ArrayList.class)));
        assertEquals(Status.REJECTED, seen[0]);
    }

    @Test
    void aStreamTheModSetsNoFilterOnIsAskedByTheLayersAlone() throws Exception {
        try (ObjectInputStream s = LegacyDeserialization.objectInputStream(new ByteArrayInputStream(write(new ArrayList<>(List.of(1)))))) {
            assertNull(((LegacyDeserialization.Guard) s.getObjectInputFilter()).modFilter);
            assertEquals(List.of(1), s.readObject());
        }
    }
}
