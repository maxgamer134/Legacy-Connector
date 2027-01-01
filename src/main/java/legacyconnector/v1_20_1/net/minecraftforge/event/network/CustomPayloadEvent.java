package legacyconnector.v1_20_1.net.minecraftforge.event.network;

import io.netty.util.Attribute;
import io.netty.util.AttributeKey;
import java.util.concurrent.CompletableFuture;
import legacyconnector.v1_20_1.net.minecraftforge.network.NetworkDirection;
import legacyconnector.v1_20_1.net.minecraftforge.network.NetworkEvent;
import net.minecraft.network.Connection;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.Event;

/** Forge 48's (1.20.2) successor of {@code NetworkEvent}: the raw packet event, and the context a message handler gets. */
public class CustomPayloadEvent extends Event {
    private final ResourceLocation channel;
    private final FriendlyByteBuf payload;
    private final Context source;
    private final int loginIndex;

    public CustomPayloadEvent(ResourceLocation channel, FriendlyByteBuf payload, Context source, int loginIndex) {
        this.channel = channel;
        this.payload = payload;
        this.source = source;
        this.loginIndex = loginIndex;
    }

    public ResourceLocation getChannel() {
        return channel;
    }

    public FriendlyByteBuf getPayload() {
        return payload;
    }

    public Context getSource() {
        return source;
    }

    public int getLoginIndex() {
        return loginIndex;
    }

    public static class Context {
        private final NetworkEvent.Context legacy;

        public Context(NetworkEvent.Context legacy) {
            this.legacy = legacy;
        }

        public boolean isClientSide() {
            return legacy.getDirection().getReceptionSide() == net.neoforged.fml.LogicalSide.CLIENT;
        }

        public boolean isServerSide() {
            return !isClientSide();
        }

        public NetworkDirection getDirection() {
            return legacy.getDirection();
        }

        public Connection getConnection() {
            return legacy.getNetworkManager();
        }

        public <T> Attribute<T> attr(AttributeKey<T> key) {
            return getConnection().channel().attr(key);
        }

        public void setPacketHandled(boolean handled) {
            legacy.setPacketHandled(handled);
        }

        public boolean getPacketHandled() {
            return legacy.getPacketHandled();
        }

        public CompletableFuture<Void> enqueueWork(Runnable work) {
            return legacy.enqueueWork(work);
        }

        public ServerPlayer getSender() {
            return legacy.getSender();
        }

        /** 1.20.1's context of the same packet (not part of Forge's API). */
        public NetworkEvent.Context mcc$legacy() {
            return legacy;
        }
    }
}
