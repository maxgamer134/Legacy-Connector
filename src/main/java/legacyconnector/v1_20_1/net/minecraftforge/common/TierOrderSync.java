package legacyconnector.v1_20_1.net.minecraftforge.common;

import java.util.List;
import java.util.Objects;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/**
 * Forge's {@code forge:tier_sorting} channel: the server told its clients the order of the tiers when they joined and when the data packs were read again,
 * since a data pack may give the order. A game of one's own shares the registry and is told nothing.
 */
public final class TierOrderSync {
    static final CustomPacketPayload.Type<Order> TYPE = new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath("legacyconnector", "tier_sorting"));

    private TierOrderSync() {}

    record Order(List<ResourceLocation> tiers) implements CustomPacketPayload {
        static final StreamCodec<FriendlyByteBuf, Order> CODEC = ResourceLocation.STREAM_CODEC.apply(ByteBufCodecs.list()).map(Order::new, Order::tiers).cast();

        @Override
        public Type<Order> type() {
            return TYPE;
        }
    }

    static Order current() {
        return new Order(TierSortingRegistry.getSortedTiers().stream().map(TierSortingRegistry::getName).filter(Objects::nonNull).toList());
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").optional().playToClient(TYPE, Order.CODEC, (order, context) -> TierSortingRegistry.follow(order.tiers()));
    }

    public static void onDatapackSync(OnDatapackSyncEvent event) {
        Order order = current();
        event.getRelevantPlayers().filter(TierOrderSync::told).forEach(player -> PacketDistributor.sendToPlayer(player, order));
    }

    private static boolean told(ServerPlayer player) {
        return !player.connection.getConnection().isMemoryConnection() && player.connection.hasChannel(TYPE);
    }

    /** The client's own order until the server's arrives, not the one of the server before. */
    public static final class Client {
        private Client() {}

        public static void onLogin(net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingIn event) {
            if (!event.getConnection().isMemoryConnection()) TierSortingRegistry.sort(null);
        }
    }
}
