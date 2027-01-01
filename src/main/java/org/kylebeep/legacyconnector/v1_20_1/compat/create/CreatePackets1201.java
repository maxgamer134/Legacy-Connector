package org.kylebeep.legacyconnector.v1_20_1.compat.create;

import com.simibubi.create.content.trains.station.TrainEditPacket;
import java.util.UUID;
import legacyconnector.v1_20_1.net.minecraftforge.network.NetworkEvent;
import legacyconnector.v1_20_1.net.minecraftforge.network.simple.LibraryChannel;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Create's own packets as add-ons made them, a {@code SimplePacketBase} each, for Create's channel ({@link LibraryChannel}). */
public final class CreatePackets1201 {
    private CreatePackets1201() {}

    /** The client's edit of a train; 1.21.1 has a class for each direction, and 1.20.1's other direction was a subclass already. */
    public static SimplePacketBase trainEdit(UUID id, String name, ResourceLocation icon, int mapColor) {
        return new Native(new TrainEditPacket.Serverbound(id, name, icon, mapColor));
    }

    static final class Native extends SimplePacketBase implements LibraryChannel.Carrier {
        private final CustomPacketPayload payload;

        Native(CustomPacketPayload payload) {
            this.payload = payload;
        }

        @Override
        public CustomPacketPayload payload() {
            return payload;
        }

        @Override
        public void write(FriendlyByteBuf buffer) {
            throw new UnsupportedOperationException("Create writes its own packet: " + payload.type().id());
        }

        @Override
        public boolean handle(NetworkEvent.Context context) {
            throw new UnsupportedOperationException("Create handles its own packet: " + payload.type().id());
        }
    }
}
