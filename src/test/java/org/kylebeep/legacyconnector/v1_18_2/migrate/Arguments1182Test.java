package org.kylebeep.legacyconnector.v1_18_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import io.netty.buffer.Unpooled;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** 1.16 to 1.18's {@code ArgumentTypes.serialize/deserialize} and the late argument form, written and read back. */
class Arguments1182Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static FriendlyByteBuf buf() {
        return new FriendlyByteBuf(Unpooled.buffer());
    }

    @Test
    void aGameArgumentRoundTrips() {
        FriendlyByteBuf buf = buf();
        Arguments1182.serialize(buf, IntegerArgumentType.integer(1, 5));
        buf.writeInt(0x5EED);
        ArgumentType<?> read = Arguments1182.deserialize(buf);
        IntegerArgumentType integer = assertInstanceOf(IntegerArgumentType.class, read);
        assertEquals(1, integer.getMinimum());
        assertEquals(5, integer.getMaximum());
        assertEquals(0x5EED, buf.readInt(), "the argument's data is read to its end");
        assertTrue(Arguments1182.isTypeRegistered(IntegerArgumentType.integer()));
    }

    private static final class LateArgument implements ArgumentType<String> {
        @Override
        public String parse(StringReader reader) {
            return reader.readUnquotedString();
        }
    }

    @Test
    void theIdOfAnArgument() {
        ArgumentType<String> unknown = StringReader::readString;
        assertEquals(ResourceLocation.parse("brigadier:integer"), Arguments1182.getId(IntegerArgumentType.integer()));
        assertNull(Arguments1182.getId(unknown));
        assertNull(Arguments1182.getId(new LateArgument()));
        Arguments1182.register("somemod:late", LateArgument.class, null);
        assertEquals(ResourceLocation.parse("somemod:late"), Arguments1182.getId(new LateArgument()));
    }

    /** A mod's argument type no info knows: 1.18.2 wrote no data for it and read it back as null. */
    @Test
    void anUnknownArgumentIsWrittenWithoutDataAndReadAsNull() {
        ArgumentType<String> unknown = StringReader::readString;
        FriendlyByteBuf buf = buf();
        Arguments1182.serialize(buf, unknown);
        buf.writeInt(0x5EED);
        assertNull(Arguments1182.deserialize(buf));
        assertEquals(0x5EED, buf.readInt());
        assertFalse(Arguments1182.isTypeRegistered(unknown));
    }

    /** A mod's argument with its own 1.18.2 serializer, registered after the registry event (common setup). */
    static final class Pair implements ArgumentType<Integer> {
        final int a;
        final int b;

        Pair(int a, int b) {
            this.a = a;
            this.b = b;
        }

        @Override
        public Integer parse(StringReader reader) {
            return a + b;
        }
    }

    static final class PairSerializer implements ArgumentSerializer1182<Pair> {
        @Override
        public void serializeToNetwork(Pair argument, FriendlyByteBuf buf) {
            buf.writeVarInt(argument.a);
            buf.writeVarInt(argument.b);
        }

        @Override
        public Pair deserializeFromNetwork(FriendlyByteBuf buf) {
            return new Pair(buf.readVarInt(), buf.readVarInt());
        }

        @Override
        public void serializeToJson(Pair argument, JsonObject json) {
            json.addProperty("a", argument.a);
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    @Test
    void aLateArgumentRoundTripsAndAClientWithoutItStepsOverItsData() throws Exception {
        var registered = Arguments1182.class.getDeclaredField("registered");
        registered.setAccessible(true);
        registered.set(null, true);
        Arguments1182.register("legacytest:pair", Pair.class, new PairSerializer());
        var lateField = Arguments1182.class.getDeclaredField("LATE_INFO");
        lateField.setAccessible(true);
        Arguments1182.LateInfo late = (Arguments1182.LateInfo) lateField.get(null);
        var context = Arguments1182.buildContext();

        FriendlyByteBuf buf = buf();
        late.serializeToNetwork(late.unpack(new Pair(300, 4)), buf);
        buf.writeInt(0x5EED);
        Pair read = assertInstanceOf(Pair.class, late.deserializeFromNetwork(buf).instantiate(context));
        assertEquals(300, read.a);
        assertEquals(4, read.b);
        assertEquals(0x5EED, buf.readInt());

        // the same bytes on a side where the mod did not register the type: the data is skipped, the node takes a word
        FriendlyByteBuf again = buf();
        late.serializeToNetwork(late.unpack(new Pair(300, 4)), again);
        again.writeInt(0x5EED);
        var byId = Arguments1182.class.getDeclaredField("LATE_BY_ID");
        byId.setAccessible(true);
        Map<ResourceLocation, ?> map = (Map<ResourceLocation, ?>) byId.get(null);
        Object kept = map.remove(ResourceLocation.parse("legacytest:pair"));
        try {
            assertInstanceOf(StringArgumentType.class, late.deserializeFromNetwork(again).instantiate(context));
            assertEquals(0x5EED, again.readInt());
        } finally {
            ((Map) map).put(ResourceLocation.parse("legacytest:pair"), kept);
            registered.set(null, false);
        }
    }

    /** An id the loader found: its entry waits, the mod's call in common setup binds its serializer to it and maps the class to it. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    @Test
    void anExpectedIdTakesTheModsLateCall() throws Exception {
        var registered = Arguments1182.class.getDeclaredField("registered");
        registered.setAccessible(true);
        var expectedField = Arguments1182.class.getDeclaredField("EXPECTED");
        expectedField.setAccessible(true);
        Map<ResourceLocation, Arguments1182.Info> expected = (Map<ResourceLocation, Arguments1182.Info>) expectedField.get(null);
        final class Triple implements ArgumentType<Integer> {
            @Override
            public Integer parse(StringReader reader) {
                return 3;
            }
        }
        Arguments1182.Info waiting = new Arguments1182.Info(null);
        ResourceLocation id = ResourceLocation.parse("legacytest:triple");
        expected.put(id, waiting);
        registered.set(null, true);
        try {
            ArgumentSerializer1182<Triple> serializer = new ArgumentSerializer1182<>() {
                @Override
                public void serializeToNetwork(Triple argument, FriendlyByteBuf buf) {
                    buf.writeByte(7);
                }

                @Override
                public Triple deserializeFromNetwork(FriendlyByteBuf buf) {
                    buf.readByte();
                    return new Triple();
                }

                @Override
                public void serializeToJson(Triple argument, JsonObject json) {
                }
            };
            Arguments1182.register("legacytest:triple", Triple.class, serializer);
            assertTrue(Arguments1182.isTypeRegistered(new Triple()));
            var template = net.minecraft.commands.synchronization.ArgumentTypeInfos.unpack((ArgumentType) new Triple());
            assertTrue((Object) template.type() == waiting, "the class maps to the entry registered under its own id");
            FriendlyByteBuf buf = buf();
            ((net.minecraft.commands.synchronization.ArgumentTypeInfo) waiting).serializeToNetwork(template, buf);
            assertEquals(1, buf.readableBytes(), "the mod's own data, no id prefix");
            assertInstanceOf(Triple.class, waiting.deserializeFromNetwork(buf).instantiate(Arguments1182.buildContext()));
            assertFalse(waiting.bind(serializer), "bound once");
        } finally {
            expected.remove(id);
            registered.set(null, false);
        }
    }
}
