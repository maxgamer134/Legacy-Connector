package org.kylebeep.legacyconnector.compat.mekanism;

import java.util.function.Supplier;
import legacyconnector.v1_20_1.net.minecraftforge.network.NetworkEvent;
import net.minecraft.network.FriendlyByteBuf;

/** Mekanism 10.4's {@code IMekanismPacket} (1.20.1), which add-ons implement for messages of their own. */
public interface IMekanismPacket {
    void handle(NetworkEvent.Context context);

    void encode(FriendlyByteBuf buffer);

    static <PACKET extends IMekanismPacket> void handle(PACKET message, Supplier<NetworkEvent.Context> ctx) {
        if (message != null) {
            NetworkEvent.Context context = ctx.get();
            context.enqueueWork(() -> message.handle(context));
            context.setPacketHandled(true);
        }
    }
}
