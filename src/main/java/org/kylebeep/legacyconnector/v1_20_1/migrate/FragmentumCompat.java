package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.function.Function;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;

/**
 * Fragmentum 5.6 for 1.20.1 to its 1.21.1 build: a packet's {@code PacketPayload.Info} was made of the payload class, an encoder, a decoder and a handler;
 * 1.21.1 takes the class, a payload type, a {@code StreamCodec} and a log4j {@code BiConsumer} handler, and the payload answers its type through
 * {@code info()}. The loader keeps the mod's {@code new Info(...)} and calls the 1.21.1 constructor with arguments made here ({@code lib-calls.tsv},
 * an {@code =args} row), so the library's own registrar and senders run unchanged.
 */
public final class FragmentumCompat {
    private FragmentumCompat() {}

    private static final Map<Class<?>, CustomPacketPayload.Type<?>> TYPES = new ConcurrentHashMap<>();
    private static final Map<Identifier, Class<?>> CLASSES = new ConcurrentHashMap<>();

    /**
     * The payload type of a payload class: {@code legacyconnector:fragmentum/<class>}, lower case with every character an id cannot hold made {@code _}
     * (1.20.1 numbered packets per mod channel, which 1.21.1 does not have). Two classes whose names fold to one id get a counter, in the order their
     * {@code Info} is made (the same on both sides: the mod's own code makes them). One class always answers the same type.
     */
    @SuppressWarnings("unchecked")
    public static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> payloadType(Class<?> payload) {
        CustomPacketPayload.Type<?> known = TYPES.get(payload);
        if (known != null) return (CustomPacketPayload.Type<T>) known;
        synchronized (TYPES) {
            known = TYPES.get(payload);
            if (known != null) return (CustomPacketPayload.Type<T>) known;
            String base = "fragmentum/" + clean(payload.getName());
            Identifier id = Identifier.fromNamespaceAndPath("legacyconnector", base);
            for (int n = 2; CLASSES.containsKey(id); n++) id = Identifier.fromNamespaceAndPath("legacyconnector", base + "_" + n);
            CustomPacketPayload.Type<T> type = new CustomPacketPayload.Type<>(id);
            TYPES.put(payload, type);
            CLASSES.put(id, payload);
            return type;
        }
    }

    /** The mod's encoder ({@code (payload, buf)}) and decoder as one codec; the 1.21.1 buffer is a {@code FriendlyByteBuf}, as the mod's code expects. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static StreamCodec<RegistryFriendlyByteBuf, Object> codec(BiConsumer encoder, Function decoder) {
        BiConsumer<Object, FriendlyByteBuf> enc = encoder;
        Function<FriendlyByteBuf, Object> dec = decoder;
        return StreamCodec.of((buf, value) -> enc.accept(value, buf), dec::apply);
    }

    /** The mod's handler ({@code (player, payload)}) as the log4j {@code BiConsumer} the 1.21.1 {@code Info} takes. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static org.apache.logging.log4j.util.BiConsumer<Player, Object> handler(BiConsumer handler) {
        BiConsumer<Player, Object> h = handler;
        return h::accept;
    }

    private static String clean(String s) {
        StringBuilder b = new StringBuilder(s.length());
        for (char c : s.toLowerCase(Locale.ROOT).toCharArray()) b.append(Identifier.validPathChar(c) ? c : '_');
        return b.toString();
    }
}
