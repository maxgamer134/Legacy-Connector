package org.kylebeep.legacyconnector.v1_20_1.migrate;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * A payload as 1.20.2 to 1.20.4 had it: an id and a method that writes it. 1.20.5 replaced both by a type and a stream codec. The loader gives mod classes of
 * those releases this interface in place of {@link CustomPacketPayload} ({@code Payload120Pass}).
 */
public interface LegacyPayload120 extends CustomPacketPayload {
    ResourceLocation id();

    void write(FriendlyByteBuf buffer);

    @Override
    default Type<? extends CustomPacketPayload> type() {
        return new Type<>(id());
    }

    /** The old {@code payload.id()} on a value whose static type is the game's interface. */
    static ResourceLocation idOf(CustomPacketPayload payload) {
        return payload instanceof LegacyPayload120 old ? old.id() : payload.type().id();
    }
}
