package org.kylebeep.legacyconnector.mixinplugin.late;

import io.netty.buffer.ByteBuf;
import io.netty.channel.embedded.EmbeddedChannel;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.minecraft.SharedConstants;
import net.minecraft.network.CompressionDecoder;
import net.minecraft.network.CompressionEncoder;
import net.minecraft.network.Connection;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.PacketEncoder;
import net.minecraft.network.PacketListener;
import net.minecraft.network.ProtocolInfo;
import net.minecraft.network.Varint21FrameDecoder;
import net.minecraft.network.Varint21LengthFieldPrepender;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.BundlerInfo;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.loading.FMLLoader;
import net.neoforged.fml.loading.LoadingModList;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.NeoForgeConfig;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.payload.SplitPacketPayload;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyRawPayload;
import org.spongepowered.asm.launch.MixinBootstrap;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.mixin.Mixins;

/**
 * Sends a raw payload of 5 MiB, once of noise and once of bytes that shrink well ("even"), through NeoForge's packet splitter, the game's encoder, compression and frame length, and reads it back the same way.
 * With an argument the splitter has the layer's mixin of that config, else it is NeoForge's own. The game's other classes are untouched: a frame longer than
 * vanilla's is refused as vanilla refuses it. Prints a line per direction, without compression (single player) and with it.
 */
public final class SplitPacketRun {
    private static final String SPLITTER = "net.neoforged.neoforge.network.filters.GenericPacketSplitter";
    private static final ResourceLocation CHANNEL = ResourceLocation.fromNamespaceAndPath("test", "raw");
    private static final StreamCodec<ByteBuf, Packet<?>> CODEC = StreamCodec.of((buf, packet) -> {
        CustomPacketPayload payload = payload(packet);
        buf.writeBoolean(payload instanceof SplitPacketPayload);
        if (payload instanceof SplitPacketPayload split) SplitPacketPayload.STREAM_CODEC.encode(new FriendlyByteBuf(buf), split);
        else LegacyRawPayload.CODEC.encode(new FriendlyByteBuf(buf), (LegacyRawPayload) payload);
    }, buf -> new ClientboundCustomPayloadPacket(buf.readBoolean() ? SplitPacketPayload.STREAM_CODEC.decode(new FriendlyByteBuf(buf))
            : LegacyRawPayload.CODEC.decode(new FriendlyByteBuf(buf))));

    private SplitPacketRun() {}

    public static void main(String[] args) throws Exception {
        Class<?> splitter = args.length > 0 ? withMixin(args[0]) : Class.forName(SPLITTER);
        Field dist = FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, Dist.CLIENT);
        LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        loadConfig();
        byte[] data = new byte[5 * 1024 * 1024];
        new Random(1).nextBytes(data);
        byte[] even = new byte[data.length];
        for (int i = 0; i < even.length; i++) even[i] = (byte) (i % 15);
        for (PacketFlow flow : PacketFlow.values()) {
            for (boolean compressed : new boolean[] {false, true}) {
                String way = flow + (compressed ? " compressed" : " plain");
                System.out.println(way + ": " + trip(splitter, flow, compressed, data));
                System.out.println(way + " even: " + trip(splitter, flow, compressed, even));
            }
        }
    }

    private static String trip(Class<?> splitter, PacketFlow flow, boolean compressed, byte[] data) throws Exception {
        EmbeddedChannel out = new EmbeddedChannel();
        out.pipeline().addLast("prepender", new Varint21LengthFieldPrepender());
        if (compressed) out.pipeline().addLast("compress", new CompressionEncoder(256));
        out.pipeline().addLast("encoder", new PacketEncoder<>(protocol(flow))).addLast("neoforge:splitter", handler(splitter));
        LegacyRawPayload sent = new LegacyRawPayload(CHANNEL, data);
        try {
            out.writeOutbound(flow == PacketFlow.CLIENTBOUND ? new ClientboundCustomPayloadPacket(sent) : new ServerboundCustomPayloadPacket(sent));
        } catch (RuntimeException e) {
            Throwable cause = e;
            while (cause.getCause() != null) cause = cause.getCause();
            return "not sent, " + cause.getMessage();
        }
        EmbeddedChannel in = new EmbeddedChannel(new Varint21FrameDecoder(null));
        if (compressed) in.pipeline().addLast(new CompressionDecoder(256, true));
        for (ByteBuf frame; (frame = out.readOutbound()) != null;) in.writeInbound(frame);

        Object receiver = handler(splitter);
        Method received = splitter.getDeclaredMethod("receivedPacket", SplitPacketPayload.class, IPayloadContext.class);
        received.setAccessible(true);
        List<Packet<?>> whole = new ArrayList<>();
        Connection connection = new Connection(flow);
        Field inbound = Connection.class.getDeclaredField("inboundProtocol");
        inbound.setAccessible(true);
        inbound.set(connection, protocol(flow));
        IPayloadContext context = (IPayloadContext) Proxy.newProxyInstance(SplitPacketRun.class.getClassLoader(), new Class<?>[] {IPayloadContext.class},
                (proxy, method, a) -> switch (method.getName()) {
                    case "connection" -> connection;
                    case "enqueueWork" -> {
                        ((Runnable) a[0]).run();
                        yield null;
                    }
                    case "handle" -> {
                        whole.add((Packet<?>) a[0]);
                        yield null;
                    }
                    default -> throw new UnsupportedOperationException(method.toString());
                });
        int frames = 0;
        for (ByteBuf frame; (frame = in.readInbound()) != null; frames++) {
            Packet<?> packet = CODEC.decode(frame);
            if (!(payload(packet) instanceof SplitPacketPayload split)) {
                whole.add(packet); // sent in one piece
                continue;
            }
            if (!(boolean) received.invoke(receiver, split, context)) return "refused by the receiver";
        }
        if (whole.size() != 1) return whole.size() + " packets arrived of " + frames + " frames";
        LegacyRawPayload arrived = (LegacyRawPayload) payload(whole.get(0));
        String same = arrived.id().equals(CHANNEL) && Arrays.equals(arrived.data(), data) ? "whole" : "changed, " + (arrived.data().length - data.length) + " bytes more";
        return frames + " frames, " + same;
    }

    private static CustomPacketPayload payload(Packet<?> packet) {
        return packet instanceof ServerboundCustomPayloadPacket up ? up.payload() : ((ClientboundCustomPayloadPacket) packet).payload();
    }

    private static io.netty.channel.ChannelHandler handler(Class<?> splitter) throws Exception {
        var constructor = splitter.getDeclaredConstructor();
        constructor.setAccessible(true);
        return (io.netty.channel.ChannelHandler) constructor.newInstance();
    }

    private static ProtocolInfo<PacketListener> protocol(PacketFlow flow) {
        return new ProtocolInfo<>() {
            @Override
            public ConnectionProtocol id() {
                return ConnectionProtocol.PLAY;
            }

            @Override
            public PacketFlow flow() {
                return flow;
            }

            @Override
            @SuppressWarnings({"unchecked", "rawtypes"})
            public StreamCodec<ByteBuf, Packet<? super PacketListener>> codec() {
                return (StreamCodec) CODEC;
            }

            @Override
            public BundlerInfo bundlerInfo() {
                return null;
            }
        };
    }

    /** The largest size the receiver may put together, at NeoForge's default: no settings file is loaded here. */
    private static void loadConfig() throws Exception {
        Field cached = ModConfigSpec.ConfigValue.class.getDeclaredField("cachedValue");
        cached.setAccessible(true);
        cached.set(NeoForgeConfig.COMMON.splitPacketMaxSizeLimitMb, NeoForgeConfig.COMMON.splitPacketMaxSizeLimitMb.getDefault());
    }

    private static Class<?> withMixin(String config) throws Exception {
        MixinBootstrap.init();
        Method go = MixinEnvironment.class.getDeclaredMethod("gotoPhase", MixinEnvironment.Phase.class);
        go.setAccessible(true);
        go.invoke(null, MixinEnvironment.Phase.INIT);
        go.invoke(null, MixinEnvironment.Phase.DEFAULT);
        Mixins.addConfiguration(config);
        var transformer = FixtureMixinService.factory().createTransformer();
        if (MixinEnvironment.getDefaultEnvironment().getActiveTransformer() == null) MixinEnvironment.getDefaultEnvironment().setActiveTransformer(transformer);
        com.llamalad7.mixinextras.MixinExtrasBootstrap.init();
        ClassLoader game = new ClassLoader(SplitPacketRun.class.getClassLoader()) {
            @Override
            protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
                if (!name.startsWith(SPLITTER)) return super.loadClass(name, resolve);
                Class<?> known = findLoadedClass(name);
                if (known != null) return known;
                try (InputStream in = getParent().getResourceAsStream(name.replace('.', '/') + ".class")) {
                    byte[] bytes = in.readAllBytes();
                    if (name.equals(SPLITTER)) bytes = transformer.transformClassBytes(name, name, bytes);
                    return defineClass(name, bytes, 0, bytes.length);
                } catch (java.io.IOException e) {
                    throw new ClassNotFoundException(name, e);
                }
            }
        };
        return Class.forName(SPLITTER, true, game);
    }
}
