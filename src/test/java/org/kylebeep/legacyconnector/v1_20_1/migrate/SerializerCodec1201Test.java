package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** The codec made of a 1.20.1 entity data serializer's write and read: the game called the two through the interface, wherever the class has them from. */
class SerializerCodec1201Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    /** The two methods as 1.20.1's interface named them. */
    public interface Old<T> {
        void write(FriendlyByteBuf buf, T value);

        T read(FriendlyByteBuf buf);
    }

    public static class Words implements Old<String> {
        @Override
        public void write(FriendlyByteBuf buf, String value) {
            buf.writeUtf(value);
        }

        @Override
        public String read(FriendlyByteBuf buf) {
            return buf.readUtf();
        }
    }

    public static class Inherited extends Words {
    }

    /** One of the two is the class's own, and another write with a value of its own beside it is none of the game's. */
    public static class Loud extends Words {
        public void write(FriendlyByteBuf buf, Integer value) {
            throw new AssertionError("not the serializer's");
        }

        @Override
        public String read(FriendlyByteBuf buf) {
            return super.read(buf) + "!";
        }
    }

    public interface Numbers extends Old<Integer> {
        @Override
        default void write(FriendlyByteBuf buf, Integer value) {
            buf.writeVarInt(value);
        }

        @Override
        default Integer read(FriendlyByteBuf buf) {
            return buf.readVarInt();
        }
    }

    static class Hidden implements Numbers {
    }

    @SuppressWarnings("unchecked")
    private static Object throughTheWire(Object serializer, Object value) {
        StreamCodec<FriendlyByteBuf, Object> codec = MiscCompat.serializerCodec(serializer);
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        codec.encode(buf, value);
        Object back = codec.decode(buf);
        assertEquals(0, buf.readableBytes());
        return back;
    }

    @Test
    void theClassHasBothItself() {
        assertEquals("a word", throughTheWire(new Words(), "a word"));
    }

    @Test
    void aBaseClassHasThem() {
        assertEquals("a word", throughTheWire(new Inherited(), "a word"));
        assertEquals("a word!", throughTheWire(new Loud(), "a word"));
    }

    @Test
    void anInterfaceHasThem() {
        assertEquals(300, throughTheWire(new Hidden(), 300));
    }

    @Test
    void aClassWithoutThemIsTold() {
        assertThrows(IllegalStateException.class, () -> MiscCompat.serializerCodec(new Object()));
    }
}
