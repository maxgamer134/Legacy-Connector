package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonParser;
import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.Optional;
import net.minecraft.advancements.criterion.MinMaxBounds;
import net.minecraft.network.chat.Component;
import net.minecraft.util.GsonHelper;
import org.junit.jupiter.api.Test;

/** A 1.20.1-style range class (constructor, nullable fields, fromJson/fromReader with the 1.20.1 factories) on the stand-in. */
class LegacyMinMaxBoundsTest {
    /** As a 1.20.1 mod writes one. */
    static final class Longs extends LegacyMinMaxBounds<Long> {
        static final Longs ANY = new Longs(null, null);

        Longs(Long min, Long max) {
            super(min, max);
        }

        static Longs fromJson(JsonElement json) {
            return LegacyMinMaxBounds.<Long, Longs>fromJson(json, ANY, (e, name) -> GsonHelper.convertToLong(e, name), Longs::new);
        }

        static Longs fromReader(StringReader reader) throws CommandSyntaxException {
            return LegacyMinMaxBounds.<Long, Longs>fromReader(reader, (r, lo, hi) -> new Longs(lo, hi), Long::parseLong,
                    () -> new com.mojang.brigadier.exceptions.DynamicCommandExceptionType(v -> Component.literal("bad " + v)), v -> v);
        }

        boolean matches(long v) {
            return (min == null || min <= v) && (max == null || v <= max);
        }
    }

    @Test
    void isA1211BoundsWithOptionalAccessors() {
        Longs b = new Longs(2L, null);
        MinMaxBounds<Long> asModern = assertInstanceOf(MinMaxBounds.class, b);
        assertEquals(Optional.of(2L), asModern.min());
        assertEquals(Optional.empty(), asModern.max());
        assertEquals(2L, b.getMin());
        assertNull(b.getMax());
        assertTrue(Longs.ANY.isAny());
    }

    @Test
    void readsJsonAs1201Did() {
        assertSame(Longs.ANY, Longs.fromJson(null));
        assertSame(Longs.ANY, Longs.fromJson(JsonNull.INSTANCE));
        Longs point = Longs.fromJson(JsonParser.parseString("7"));
        assertEquals(7L, point.getMin());
        assertEquals(7L, point.getMax());
        Longs range = Longs.fromJson(JsonParser.parseString("{\"min\": 3}"));
        assertEquals(3L, range.getMin());
        assertNull(range.getMax());
        assertTrue(range.matches(100));
        assertEquals("{\"min\":3}", range.serializeToJson().toString());
        assertEquals("7", point.serializeToJson().toString());
        assertTrue(Longs.ANY.serializeToJson().isJsonNull());
    }

    @Test
    void readsCommandRanges() throws Exception {
        Longs r = Longs.fromReader(new StringReader("1..5"));
        assertEquals(1L, r.getMin());
        assertEquals(5L, r.getMax());
        Longs open = Longs.fromReader(new StringReader("..4"));
        assertNull(open.getMin());
        assertEquals(4L, open.getMax());
    }
}
