package org.kylebeep.legacyconnector.core.network;

import com.google.common.collect.MapMaker;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.Channel;
import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.ChannelPipeline;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.network.Connection;
import net.minecraft.network.codec.StreamDecoder;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.neoforged.neoforge.common.NeoForgeConfig;
import net.neoforged.neoforge.network.payload.SplitPacketPayload;

/**
 * Forge 1.7.10 to 1.12.2 kept a handler named {@code fml:packet_handler} right before the game's own {@code packet_handler}, on both ends of a
 * connection, and mods put theirs before or after it by that name. The one here does with the message of a mod's channel what Forge's did: the handlers
 * a mod put between the two get it as an {@code FMLProxyPacket}, or as the game's own payload packet when no mod registered the channel at this end, on
 * the network's thread, and may keep it. A message that came in parts they get once, whole, as from Forge 1.12.2's. What they pass on goes the usual way.
 * Every other message going by is today's, so a handler typed for the old packet classes passes it on too.
 *
 * <p>A handler put before {@code fml:packet_handler} gets the same message as the game's own payload packet, whoever registered the channel: Forge's
 * handler, which made the {@code FMLProxyPacket}, came after it. A packet of a mod's own class that reaches the game's end is handled there by the packet
 * itself, as the old game did with every packet.
 */
public final class FmlPipeline {
    public static final String NAME = "fml:packet_handler";
    private static final String GAME = "packet_handler", BACK = "legacyconnector:packet_handler", PAYLOADS = "legacyconnector:payloads";

    private FmlPipeline() {}

    /** One version's {@code FMLProxyPacket} and payload packets. */
    public interface Form {
        /** Null when the version has no packet for it (larger than its payload packet takes). */
        Object packet(Channel channel, boolean toClient, String name, byte[] data);

        /** The game's own payload packet, whoever registered the channel; null when the message is larger than it takes. */
        Object payloadPacket(boolean toClient, String name, byte[] data);

        /** Lets a packet of this version do its work at the game's end, on the thread that version did it on. False for anything else. */
        boolean process(Connection connection, Object packet);

        /** What is left to read in a packet of this version, or null for anything else. */
        byte[] data(Object packet);

        LegacyPayload payload(Object packet);

        boolean toClient(Object packet);
    }

    /** {@code discriminated}: the payloads of this family have the first byte of the message apart. */
    private record Family(Form form, boolean discriminated) {}

    private static final Map<String, Family> FAMILIES = new ConcurrentHashMap<>();

    public static void form(String family, boolean discriminated, Form form) {
        FAMILIES.put(family, new Family(form, discriminated));
    }

    /** The first byte of NeoForge's parts. */
    private static final byte FIRST = 1, LAST = 2;

    /** Whether the packet that begins in this part is a message of a mods' channel: its number, then the name of its payload. */
    static boolean ofMods(byte[] first) {
        String name = LegacyPayload.TYPE.id().toString();
        int at = 1;
        while (at < first.length && first[at] < 0) at++;
        at++;
        if (at + 1 + name.length() > first.length || first[at] != name.length()) return false;
        return name.equals(new String(first, at + 1, name.length(), StandardCharsets.UTF_8));
    }

    /** Puts the handler in, once; nothing happens while the connection has no channel or no packet handler yet. */
    public static void ensure(Channel channel) {
        if (channel == null) return;
        var pipeline = channel.pipeline();
        synchronized (pipeline) {
            if (pipeline.get(NAME) == null && pipeline.get(GAME) != null) {
                Forth payloads = new Forth(null);
                pipeline.addBefore(GAME, PAYLOADS, payloads);
                pipeline.addBefore(GAME, NAME, new Forth(payloads));
            }
        }
    }

    /** A message as it came, for the packet the mods' handlers were given for it. */
    private record Sent(Object message, LegacyPayload payload, byte[] data) {}

    private static final class Forth extends ChannelDuplexHandler {
        /** By identity; a packet that a handler keeps is forgotten with it. */
        private final Map<Object, Sent> sent = new MapMaker().weakKeys().makeMap();

        /** The one that stands before the handlers in front of {@link #NAME}; null in that one itself. */
        private final Forth payloads;

        Forth(Forth payloads) {
            this.payloads = payloads;
        }

        /** The parts of a mods' channel message so far, null outside one. */
        private List<Object> parts;
        private long size;

        @Override
        public void channelRead(ChannelHandlerContext ctx, Object message) throws Exception {
            if (payloads != null) message = original(payloads.sent, message);
            if (message instanceof ClientboundCustomPayloadPacket c && c.payload() instanceof SplitPacketPayload part) {
                part(ctx, message, part.payload());
                return;
            }
            pass(ctx, message);
        }

        /**
         * NeoForge joins the parts of a large packet on the game's thread and hands it to the game past every handler. Only a message for the mods'
         * handlers is joined here; the parts of any other go on as they are. The server takes no message of that size, so its end joins none.
         */
        private void part(ChannelHandlerContext ctx, Object message, byte[] data) {
            byte state = data.length == 0 ? 0 : data[0];
            if (state == FIRST) {
                release(ctx);
                if (ofMods(data) && between(ctx.pipeline())) {
                    parts = new ArrayList<>();
                    size = 0;
                }
            }
            if (parts == null) {
                ctx.fireChannelRead(message);
                return;
            }
            parts.add(message);
            size += data.length;
            if (size > 1048576L && size > NeoForgeConfig.COMMON.splitPacketMaxSizeLimitMb.getAsInt() * 1048576L) {
                release(ctx); // NeoForge refuses it
                return;
            }
            if (state != LAST) return;
            Object whole;
            try {
                whole = ctx.pipeline().get(GAME) instanceof Connection connection ? joined(connection.getInboundProtocol().codec()) : null;
            } catch (RuntimeException e) {
                whole = null; // NeoForge says what is wrong with it
            }
            if (whole == null) {
                release(ctx);
                return;
            }
            parts = null;
            pass(ctx, whole);
        }

        private void release(ChannelHandlerContext ctx) {
            if (parts == null) return;
            List<Object> held = parts;
            parts = null;
            held.forEach(ctx::fireChannelRead);
        }

        private Object joined(StreamDecoder<ByteBuf, ? extends Packet<?>> codec) {
            ByteBuf whole = Unpooled.buffer((int) size);
            try {
                for (Object part : parts) {
                    byte[] data = ((SplitPacketPayload) ((ClientboundCustomPayloadPacket) part).payload()).payload();
                    whole.writeBytes(data, 1, data.length - 1);
                }
                return codec.decode(whole);
            } finally {
                whole.release();
            }
        }

        private void pass(ChannelHandlerContext ctx, Object message) {
            var payload = message instanceof ClientboundCustomPayloadPacket c ? c.payload() : message instanceof ServerboundCustomPayloadPacket s ? s.payload() : null;
            Object packet = payload instanceof LegacyPayload p ? packet(ctx, message, p) : null;
            if (packet != null) ctx.fireChannelRead(packet);
            else if (payloads == null || message instanceof Packet<?> || between(ctx.pipeline())) ctx.fireChannelRead(message);
            else toGame(ctx, message);
        }

        private Object packet(ChannelHandlerContext ctx, Object message, LegacyPayload payload) {
            Family family = FAMILIES.get(payload.version());
            if (family == null || !between(ctx.pipeline())) return null;
            byte[] data = payload.data();
            if (family.discriminated) {
                data = new byte[payload.data().length + 1];
                data[0] = (byte) payload.discriminator();
                System.arraycopy(payload.data(), 0, data, 1, payload.data().length);
            }
            boolean toClient = message instanceof ClientboundCustomPayloadPacket;
            Object packet = payloads == null ? family.form.payloadPacket(toClient, payload.channel(), data) : family.form.packet(ctx.channel(), toClient, payload.channel(), data);
            if (packet == null) return null;
            sent.put(packet, new Sent(message, payload, data));
            return packet;
        }

        /**
         * Whether a mod's handler stands between this one and the next of the layer's or the game's. Before the game's, {@link Back} is the last of them
         * then, wherever the mod put its own.
         */
        private boolean between(ChannelPipeline pipeline) {
            String end = payloads == null ? NAME : GAME;
            boolean after = false, others = false;
            Object last = null;
            for (var e : pipeline) {
                if (e.getValue() == this) {
                    after = true;
                } else if (after) {
                    if (e.getKey().equals(end)) break;
                    last = e.getValue();
                    others |= !(last instanceof Back);
                }
            }
            if (payloads != null && others && !(last instanceof Back)) {
                if (pipeline.get(BACK) != null) pipeline.remove(BACK);
                pipeline.addBefore(GAME, BACK, new Back(sent));
            }
            return others;
        }
    }

    /** Hands the game its own message again for the packet that came through. */
    private static final class Back extends ChannelInboundHandlerAdapter {
        private final Map<Object, Sent> sent;

        Back(Map<Object, Sent> sent) {
            this.sent = sent;
        }

        @Override
        public void channelRead(ChannelHandlerContext ctx, Object message) {
            toGame(ctx, original(sent, message));
        }
    }

    /** Today's message for a packet that a mod's handlers passed on: the one it was made from, or a new one when they changed it or made it themselves. */
    private static Object original(Map<Object, Sent> sent, Object packet) {
        if (packet instanceof Packet<?>) return packet;
        Sent was = sent.remove(packet);
        for (Family family : FAMILIES.values()) {
            byte[] data = family.form.data(packet);
            if (data == null) continue;
            if (was != null && Arrays.equals(was.data, data)) return was.message;
            // a mod read from it, wrote to it or passes on one of its own
            LegacyPayload now;
            if (was == null) now = family.form.payload(packet);
            else if (!FAMILIES.get(was.payload.version()).discriminated) now = new LegacyPayload(was.payload.version(), was.payload.channel(), 0, data);
            else if (data.length == 0) return was.message;
            else now = new LegacyPayload(was.payload.version(), was.payload.channel(), data[0] == (byte) was.payload.discriminator() ? was.payload.discriminator() : data[0] & 255,
                        Arrays.copyOfRange(data, 1, data.length));
            boolean toClient = was == null ? family.form.toClient(packet) : was.message instanceof ClientboundCustomPayloadPacket;
            return toClient ? new ClientboundCustomPayloadPacket(now) : new ServerboundCustomPayloadPacket(now);
        }
        return packet;
    }

    /** What the game's handler gets. It knows no packet of a mod's own class; the old game's let every packet do its work itself. */
    private static void toGame(ChannelHandlerContext ctx, Object message) {
        if (!(message instanceof Packet<?>) && ctx.pipeline().get(GAME) instanceof Connection connection) {
            for (Family family : FAMILIES.values()) if (family.form.process(connection, message)) return;
        }
        ctx.fireChannelRead(message);
    }
}
