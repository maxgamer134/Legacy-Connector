package org.kylebeep.legacyconnector.v1_20_1.compat.create;

import legacyconnector.v1_20_1.net.minecraftforge.network.NetworkEvent;
import net.minecraft.network.FriendlyByteBuf;

/** Create's 1.20.1 packet base, which add-ons extend for packets on a channel of their own. Create 6 for 1.21.1 has payload records instead. */
public abstract class SimplePacketBase {
    public SimplePacketBase() {}

    public abstract void write(FriendlyByteBuf buffer);

    public abstract boolean handle(NetworkEvent.Context context);
}
