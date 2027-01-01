package org.kylebeep.legacyconnector.core.network;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.neoforged.neoforge.network.payload.SplitPacketPayload;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A mod's handler before the game's gets the messages of the mods' channels as Forge's packet, and the game gets what it passes on. */
class FmlPipelineTest {
    private final List<Object> game = new ArrayList<>();
    private final EmbeddedChannel channel = new EmbeddedChannel();

    @BeforeAll
    static void channels() {
        GameForTests.boot();
        legacyconnector.v1_7_10.cpw.mods.fml.common.network.NetworkRegistry.INSTANCE.newChannel("chat");
        legacyconnector.v1_12_2.net.minecraftforge.fml.common.network.NetworkRegistry.INSTANCE.newChannel("chat");
    }

    @BeforeEach
    void connection() throws ReflectiveOperationException {
        GameForTests.boot();
        for (String bridge : new String[] {"v1_7_10.bridge.NetworkBridge", "v1_12_2.bridge.NetworkBridge1122"}) Class.forName("org.kylebeep.legacyconnector." + bridge);
        channel.pipeline().addLast("packet_handler", new ChannelInboundHandlerAdapter() {
            @Override
            public void channelRead(ChannelHandlerContext ctx, Object message) {
                game.add(message);
            }
        });
        FmlPipeline.ensure(channel);
    }

    private static ClientboundCustomPayloadPacket message(String family, int discriminator, int... data) {
        byte[] bytes = new byte[data.length];
        for (int i = 0; i < data.length; i++) bytes[i] = (byte) data[i];
        return new ClientboundCustomPayloadPacket(new LegacyPayload(family, "chat", discriminator, bytes));
    }

    /** Keeps the messages of its channel that begin with 1. */
    private final class Keeps1710 extends SimpleChannelInboundHandler<legacyconnector.v1_7_10.net.minecraft.network.Packet> {
        final List<Object> kept = new ArrayList<>();

        Keeps1710() {
            super(false);
        }

        @Override
        protected void channelRead0(ChannelHandlerContext ctx, legacyconnector.v1_7_10.net.minecraft.network.Packet packet) {
            if (packet instanceof legacyconnector.v1_7_10.cpw.mods.fml.common.network.internal.FMLProxyPacket p && p.channel().equals("chat") && p.payload().getByte(0) == 1) kept.add(p);
            else ctx.fireChannelRead(packet);
        }
    }

    @Test
    void aHandlerKeepsItsAnswerAndTheGameGetsTheRest() {
        var keeps = new Keeps1710();
        channel.pipeline().addBefore("packet_handler", "mod", keeps);
        channel.writeInbound(message("1.7.10-fml", 0, 1, 5));
        assertEquals(1, keeps.kept.size());
        assertEquals(List.of(), game);

        var other = message("1.7.10-fml", 0, 2, 5);
        var newer = message("1.12.2-fml", 0, 1, 5);
        channel.writeInbound(other, newer, "anything");
        assertEquals(1, keeps.kept.size());
        assertEquals(3, game.size());
        assertSame(other, game.get(0));
        assertSame(newer, game.get(1));
        assertSame("anything", game.get(2));
    }

    @Test
    void aHandlerPutInLaterStillStandsBeforeTheGame() {
        channel.pipeline().addBefore("packet_handler", "first", new ChannelInboundHandlerAdapter());
        channel.writeInbound(message("1.7.10-fml", 0, 2));
        var keeps = new Keeps1710();
        channel.pipeline().addBefore("packet_handler", "mod", keeps);
        channel.writeInbound(message("1.7.10-fml", 0, 1));
        assertEquals(1, keeps.kept.size());
        assertEquals(1, game.size());
    }

    @Test
    void aMessageWithItsNumberApart() {
        var keeps = new Keeps1710();
        channel.pipeline().addBefore("packet_handler", "mod", keeps);
        channel.writeInbound(message("1.7.10", 1, 7, 8));
        assertArrayEquals(new byte[] {1, 7, 8}, ((legacyconnector.v1_7_10.cpw.mods.fml.common.network.internal.FMLProxyPacket) keeps.kept.get(0)).mcc$bytes());
        var other = message("1.7.10", 300, 7);
        channel.writeInbound(other);
        assertSame(other, game.get(0));
    }

    @Test
    void whatAHandlerPutsInItsPlace() {
        channel.pipeline().addBefore("packet_handler", "mod", new ChannelInboundHandlerAdapter() {
            @Override
            public void channelRead(ChannelHandlerContext ctx, Object message) {
                var p = (legacyconnector.v1_12_2.net.minecraftforge.fml.common.network.internal.FMLProxyPacket) message;
                if (p.payload().getByte(0) == 1) {
                    p.payload().setByte(1, 9);
                    ctx.fireChannelRead(p);
                } else {
                    var own = new legacyconnector.v1_12_2.net.minecraftforge.fml.common.network.internal.FMLProxyPacket(LegacyBuffers.wrap(new byte[] {4}), "other");
                    own.setTarget(p.getTarget());
                    ctx.fireChannelRead(own);
                }
            }
        });
        channel.writeInbound(message("1.12.2-fml", 0, 1, 5), new ServerboundCustomPayloadPacket(new LegacyPayload("1.12.2-fml", "chat", 0, new byte[] {2})));
        var first = (LegacyPayload) ((ClientboundCustomPayloadPacket) game.get(0)).payload();
        assertArrayEquals(new byte[] {1, 9}, first.data());
        var second = (LegacyPayload) ((ServerboundCustomPayloadPacket) game.get(1)).payload();
        assertEquals("other", second.channel());
        assertArrayEquals(new byte[] {4}, second.data());
    }

    @Test
    void aChannelNobodyRegisteredComesAsTheGamesPacket() {
        List<Object> seen = new ArrayList<>();
        channel.pipeline().addBefore("packet_handler", "mod", new ChannelInboundHandlerAdapter() {
            @Override
            public void channelRead(ChannelHandlerContext ctx, Object message) {
                seen.add(message);
                ctx.fireChannelRead(message);
            }
        });
        var older = new ClientboundCustomPayloadPacket(new LegacyPayload("1.7.10-fml", "nobody's", 0, new byte[] {1, 5}));
        var newer = new ServerboundCustomPayloadPacket(new LegacyPayload("1.12.2-fml", "nobody's", 0, new byte[] {1, 5}));
        channel.writeInbound(older, newer);
        assertArrayEquals(new byte[] {1, 5}, ((legacyconnector.v1_7_10.net.minecraft.network.play.server.S3FPacketCustomPayload) seen.get(0)).func_149168_d());
        assertEquals("nobody's", ((legacyconnector.v1_12_2.net.minecraft.network.play.client.CPacketCustomPayload) seen.get(1)).getChannelName());
        assertSame(older, game.get(0));
        assertSame(newer, game.get(1));
    }

    private static ClientboundCustomPayloadPacket part(int state, byte[] whole, int from, int to) {
        byte[] data = new byte[to - from + 1];
        data[0] = (byte) state;
        System.arraycopy(whole, from, data, 1, to - from);
        return new ClientboundCustomPayloadPacket(new SplitPacketPayload(data));
    }

    /** As NeoForge writes a packet: its number, the payload's name, the payload. */
    private static byte[] written(net.minecraft.resources.ResourceLocation name, LegacyPayload payload) {
        var buf = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        buf.writeVarInt(300);
        buf.writeResourceLocation(name);
        LegacyPayload.CODEC.encode(buf, payload);
        return java.util.Arrays.copyOf(buf.array(), buf.readableBytes());
    }

    @Test
    void thePartsOfAMessageAreToldFromOthers() {
        var payload = new LegacyPayload("1.12.2-fml", "chat", 0, new byte[] {1, 5});
        byte[] ours = written(LegacyPayload.TYPE.id(), payload), other = written(SplitPacketPayload.TYPE.id(), payload);
        assertTrue(FmlPipeline.ofMods(((SplitPacketPayload) part(1, ours, 0, ours.length).payload()).payload()));
        assertFalse(FmlPipeline.ofMods(((SplitPacketPayload) part(1, other, 0, other.length).payload()).payload()));
        assertFalse(FmlPipeline.ofMods(new byte[] {1}));

        channel.pipeline().addBefore("packet_handler", "mod", new ChannelInboundHandlerAdapter());
        Object first = part(1, other, 0, 10), last = part(2, other, 10, other.length);
        channel.writeInbound(first, last);
        assertEquals(List.of(first, last), game);
    }

    @Test
    void aMessageInPartsComesOnceAndWhole() throws ReflectiveOperationException {
        var got = new ArrayList<Object>();
        var connection = new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.CLIENTBOUND) {
            @Override
            public net.minecraft.network.ProtocolInfo<?> getInboundProtocol() {
                return (net.minecraft.network.ProtocolInfo<?>) java.lang.reflect.Proxy.newProxyInstance(FmlPipelineTest.class.getClassLoader(),
                        new Class<?>[] {net.minecraft.network.ProtocolInfo.class}, (p, m, a) -> net.minecraft.network.codec.StreamCodec.of((b, v) -> {}, b -> {
                            var buf = new net.minecraft.network.FriendlyByteBuf((io.netty.buffer.ByteBuf) b);
                            buf.readVarInt();
                            buf.readResourceLocation();
                            return new ClientboundCustomPayloadPacket(LegacyPayload.CODEC.decode(buf));
                        }));
            }

            @Override
            public void channelRead(ChannelHandlerContext ctx, Object message) {
                game.add(message);
            }

            @Override
            public void channelActive(ChannelHandlerContext ctx) {}
        };
        channel.pipeline().replace("packet_handler", "packet_handler", connection);
        channel.pipeline().addBefore("packet_handler", "mod", new ChannelInboundHandlerAdapter() {
            @Override
            public void channelRead(ChannelHandlerContext ctx, Object message) {
                got.add(message);
                ctx.fireChannelRead(message);
            }
        });
        byte[] whole = written(LegacyPayload.TYPE.id(), new LegacyPayload("1.12.2-fml", "chat", 0, new byte[] {1, 5, 6, 7}));
        channel.writeInbound(part(1, whole, 0, 40), part(0, whole, 40, 41), part(2, whole, 41, whole.length));
        assertEquals(1, got.size());
        assertArrayEquals(new byte[] {1, 5, 6, 7}, ((legacyconnector.v1_12_2.net.minecraftforge.fml.common.network.internal.FMLProxyPacket) got.get(0)).mcc$bytes());
        assertEquals(1, game.size());
        assertArrayEquals(new byte[] {1, 5, 6, 7}, ((LegacyPayload) ((ClientboundCustomPayloadPacket) game.get(0)).payload()).data());
    }

    /** Forge's handler makes its packet out of the game's, so one that stands before it sees the game's, registered channel or not. */
    @Test
    void aHandlerBeforeForgesGetsTheGamesPacket() {
        List<Object> before = new ArrayList<>(), after = new ArrayList<>();
        channel.pipeline().addBefore(FmlPipeline.NAME, "first", new ChannelInboundHandlerAdapter() {
            @Override
            public void channelRead(ChannelHandlerContext ctx, Object message) {
                before.add(message);
                if (message instanceof legacyconnector.v1_7_10.net.minecraft.network.play.client.C17PacketCustomPayload c && c.getData()[0] == 1) return;
                ctx.fireChannelRead(message);
            }
        });
        var kept = new ServerboundCustomPayloadPacket(new LegacyPayload("1.7.10-fml", "nobody's", 0, new byte[] {1, 5}));
        var passed = new ServerboundCustomPayloadPacket(new LegacyPayload("1.7.10-fml", "nobody's", 0, new byte[] {2, 5}));
        channel.writeInbound(kept, passed);
        assertEquals(2, before.size());
        assertEquals("nobody's", ((legacyconnector.v1_7_10.net.minecraft.network.play.client.C17PacketCustomPayload) before.get(0)).getChannel());
        assertEquals(List.of(passed), game);

        channel.pipeline().addBefore("packet_handler", "second", new ChannelInboundHandlerAdapter() {
            @Override
            public void channelRead(ChannelHandlerContext ctx, Object message) {
                after.add(message);
                ctx.fireChannelRead(message);
            }
        });
        before.clear();
        game.clear();
        var older = message("1.7.10-fml", 0, 2, 6);
        var newer = message("1.12.2-fml", 0, 3, 6);
        channel.writeInbound(older, newer);
        assertArrayEquals(new byte[] {2, 6}, ((legacyconnector.v1_7_10.net.minecraft.network.play.server.S3FPacketCustomPayload) before.get(0)).func_149168_d());
        assertEquals("chat", ((legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketCustomPayload) before.get(1)).getChannelName());
        assertTrue(after.get(0) instanceof legacyconnector.v1_7_10.cpw.mods.fml.common.network.internal.FMLProxyPacket);
        assertTrue(after.get(1) instanceof legacyconnector.v1_12_2.net.minecraftforge.fml.common.network.internal.FMLProxyPacket);
        assertEquals(2, game.size());
        assertSame(older, game.get(0));
        assertSame(newer, game.get(1));
    }

    private static final List<String> WORK = new ArrayList<>();

    private static final class Own1710 extends legacyconnector.v1_7_10.net.minecraft.network.Packet {
        @Override
        public boolean hasPriority() {
            return true;
        }

        @Override
        public void processPacket(legacyconnector.v1_7_10.net.minecraft.network.INetHandler handler) {
            WORK.add("1.7.10 " + (handler != null));
        }
    }

    private static final class Own1122 implements legacyconnector.v1_12_2.net.minecraft.network.Packet<legacyconnector.v1_12_2.net.minecraft.network.INetHandler> {
        @Override
        public void readPacketData(legacyconnector.v1_12_2.net.minecraft.network.PacketBuffer buf) {}

        @Override
        public void writePacketData(legacyconnector.v1_12_2.net.minecraft.network.PacketBuffer buf) {}

        @Override
        public void processPacket(legacyconnector.v1_12_2.net.minecraft.network.INetHandler handler) {
            WORK.add("1.12.2");
            throw legacyconnector.v1_12_2.net.minecraft.network.ThreadQuickExitException.INSTANCE;
        }
    }

    /** A mod reads its message and passes on a packet of its own class; the game lets it do its work, with or without another handler in between. */
    @Test
    void aPacketOfAModsOwnClassDoesItsWorkAtTheGamesEnd() {
        WORK.clear();
        var connection = new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND) {
            @Override
            public boolean isConnected() {
                return true;
            }

            @Override
            public void channelRead(ChannelHandlerContext ctx, Object message) {
                game.add(message);
            }

            @Override
            public void channelActive(ChannelHandlerContext ctx) {}
        };
        channel.pipeline().replace("packet_handler", "packet_handler", connection);
        legacyconnector.v1_7_10.net.minecraft.network.NetworkManager.mcc$of(connection).setNetHandler(new legacyconnector.v1_7_10.net.minecraft.network.INetHandler() {});
        channel.pipeline().addBefore(FmlPipeline.NAME, "mod", new ChannelInboundHandlerAdapter() {
            @Override
            public void channelRead(ChannelHandlerContext ctx, Object message) {
                if (message instanceof legacyconnector.v1_7_10.net.minecraft.network.play.client.C17PacketCustomPayload) ctx.fireChannelRead(new Own1710());
                else if (message instanceof legacyconnector.v1_12_2.net.minecraft.network.play.client.CPacketCustomPayload) ctx.fireChannelRead(new Own1122());
                else ctx.fireChannelRead(message);
            }
        });
        Object older = new ServerboundCustomPayloadPacket(new LegacyPayload("1.7.10-fml", "nobody's", 0, new byte[] {1}));
        Object newer = new ServerboundCustomPayloadPacket(new LegacyPayload("1.12.2-fml", "nobody's", 0, new byte[] {1}));
        channel.writeInbound(older, newer, "anything");
        assertEquals(List.of("1.7.10 true", "1.12.2"), WORK);
        assertEquals(List.of("anything"), game);

        channel.pipeline().addBefore("packet_handler", "other", new ChannelInboundHandlerAdapter());
        channel.writeInbound(older, newer);
        assertEquals(List.of("1.7.10 true", "1.12.2", "1.7.10 true", "1.12.2"), WORK);
        assertEquals(List.of("anything"), game);
    }

    @Test
    void withoutAModsHandlerNothingIsMade() {
        var message = message("1.7.10-fml", 0, 1);
        channel.writeInbound(message);
        assertSame(message, game.get(0));
        assertNull(channel.pipeline().get("legacyconnector:packet_handler"));
    }

    @Test
    void aMessageTooLongForTheGamesPacketGoesByAsItIs() {
        List<Object> seen = new ArrayList<>();
        channel.pipeline().addBefore("packet_handler", "mod", new ChannelInboundHandlerAdapter() {
            @Override
            public void channelRead(ChannelHandlerContext ctx, Object message) {
                seen.add(message);
                ctx.fireChannelRead(message);
            }
        });
        for (String family : new String[] {"1.7.10-fml", "1.12.2-fml"}) {
            seen.clear();
            game.clear();
            var large = new ClientboundCustomPayloadPacket(new LegacyPayload(family, "nobody's", 0, new byte[family.startsWith("1.7") ? 2097051 : 1048577]));
            var toServer = new ServerboundCustomPayloadPacket(new LegacyPayload(family, "nobody's", 0, new byte[32768]));
            channel.writeInbound(large, toServer);
            assertEquals(List.of(large, toServer), seen, family);
            assertEquals(List.of(large, toServer), game, family);
        }
    }

    public static final class Note implements legacyconnector.v1_7_10.cpw.mods.fml.common.network.simpleimpl.IMessage {
        @Override
        public void fromBytes(io.netty.buffer.ByteBuf from) {}

        @Override
        public void toBytes(io.netty.buffer.ByteBuf to) {}
    }

    /** A packet a mod makes itself for a channel of messages: the first byte is the message's number, as Forge's codec read it. */
    @Test
    void aPacketOfAModsOwnOnAChannelOfMessages() {
        legacyconnector.v1_7_10.cpw.mods.fml.common.network.NetworkRegistry.INSTANCE.newSimpleChannel("notes").registerMessage(
                (Note message, legacyconnector.v1_7_10.cpw.mods.fml.common.network.simpleimpl.MessageContext context) -> null, Note.class, 3,
                legacyconnector.v1_7_10.cpw.mods.fml.relauncher.Side.CLIENT);
        channel.pipeline().addBefore("packet_handler", "mod", new ChannelInboundHandlerAdapter() {
            @Override
            public void channelRead(ChannelHandlerContext ctx, Object message) {
                ctx.fireChannelRead(new legacyconnector.v1_7_10.cpw.mods.fml.common.network.internal.FMLProxyPacket(LegacyBuffers.wrap(new byte[] {3, 9}), "notes"));
            }
        });
        channel.writeInbound(new ClientboundCustomPayloadPacket(new LegacyPayload("1.7.10", "notes", 3, new byte[] {5})));
        var now = (LegacyPayload) ((ClientboundCustomPayloadPacket) game.get(0)).payload();
        assertEquals("1.7.10", now.version());
        assertEquals(3, now.discriminator());
        assertArrayEquals(new byte[] {9}, now.data());
    }
}
