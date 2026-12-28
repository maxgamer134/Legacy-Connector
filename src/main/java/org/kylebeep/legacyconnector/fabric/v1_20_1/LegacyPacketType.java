package org.kylebeep.legacyconnector.fabric.v1_20_1;

import java.util.Objects;
import java.util.function.Function;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.Identifier;

/** Fabric API's {@code PacketType} (0.77 to 1.20.4), see {@link LegacyFabricPacket}. */
public final class LegacyPacketType<T extends LegacyFabricPacket> {
    private final Identifier id;
    private final Function<FriendlyByteBuf, T> constructor;

    private LegacyPacketType(Identifier id, Function<FriendlyByteBuf, T> constructor) {
        this.id = Objects.requireNonNull(id);
        this.constructor = Objects.requireNonNull(constructor);
    }

    public static <P extends LegacyFabricPacket> LegacyPacketType<P> create(Identifier id, Function<FriendlyByteBuf, P> constructor) {
        return new LegacyPacketType<>(id, constructor);
    }

    public Identifier getId() {
        return id;
    }

    public T read(FriendlyByteBuf buf) {
        try {
            return constructor.apply(buf);
        } catch (RuntimeException e) {
            throw new RuntimeException("Error while handling packet \"" + id + "\": " + e.getMessage(), e);
        }
    }
}
