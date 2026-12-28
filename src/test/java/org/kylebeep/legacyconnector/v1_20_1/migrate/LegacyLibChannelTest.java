package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

/** The shared channel of the 1.20.1 libraries writes a packet when it is sent and gives the receiver its own copy, as Forge's {@code SimpleChannel} did. */
class LegacyLibChannelTest {
    static final class Note {
        String text;

        Note(String text) {
            this.text = text;
        }
    }

    @org.junit.jupiter.api.BeforeAll
    static void boot() {
        org.kylebeep.legacyconnector.GameForTests.boot(); // the channel's registries are the game's, whichever test runs first
    }

    private static Identifier register(String path, AtomicInteger written) {
        Identifier id = Identifier.fromNamespaceAndPath("lib_channel_test", path);
        LegacyLibChannel.registerServerbound(id, Note.class, (n, buf) -> {
            written.incrementAndGet();
            buf.writeUtf(n.text);
        }, buf -> new Note(buf.readUtf()), (player, n) -> {});
        return id;
    }

    @Test
    void thePacketIsWrittenWhenItIsSent() {
        AtomicInteger written = new AtomicInteger();
        Identifier id = register("sent", written);
        Note note = new Note("before");
        LegacyLibChannel.Payload p = LegacyLibChannel.wrap(id, note);
        assertEquals(1, written.get(), "the encoder ran on the sender's thread");
        byte[] bytes = p.sent().clone();
        note.text = "after";
        assertArrayEquals(bytes, p.sent());
        assertEquals("before", ((Note) LegacyLibChannel.received(p, RegistryAccess.EMPTY)).text, "a later change of the object is not sent");
        assertEquals(1, written.get(), "it is not written again");
    }

    @Test
    void theReceiverGetsItsOwnCopy() {
        Identifier id = register("copy", new AtomicInteger());
        Note note = new Note("one");
        LegacyLibChannel.Payload p = LegacyLibChannel.wrap(id, note);
        Object first = LegacyLibChannel.received(p, RegistryAccess.EMPTY), second = LegacyLibChannel.received(p, RegistryAccess.EMPTY);
        assertNotSame(note, first);
        assertNotSame(first, second, "two players do not share the object");
        assertEquals("one", ((Note) second).text);
    }

    @Test
    void anUnknownPacketIsRefused() {
        assertThrows(IllegalArgumentException.class,
                () -> LegacyLibChannel.wrap(Identifier.fromNamespaceAndPath("lib_channel_test", "never_registered"), new Note("x")));
    }
}
