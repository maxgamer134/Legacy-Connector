package legacyconnector.v1_20_4.net.neoforged.neoforge.network.handling;

import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** NeoForge 20.4's context of a play payload over the 21.1 one. */
public final class PlayPayloadContext {
    private final IPayloadContext context;

    public PlayPayloadContext(IPayloadContext context) {
        this.context = context;
    }

    public Optional<Player> player() {
        return Optional.ofNullable(context.player());
    }

    public Optional<Level> level() {
        return player().map(Player::level);
    }

    public PacketFlow flow() {
        return context.flow();
    }

    public ConnectionProtocol protocol() {
        return context.protocol();
    }

    public IReplyHandler replyHandler() {
        return new IReplyHandler() {
            @Override
            public void send(CustomPacketPayload payload) {
                context.reply(payload);
            }

            @Override
            public void disconnect(Component reason) {
                context.disconnect(reason);
            }
        };
    }

    public IPacketHandler packetHandler() {
        return new IPacketHandler() {
            @Override
            public void handle(Packet<?> packet) {
                context.handle(packet);
            }

            @Override
            public void handle(CustomPacketPayload payload) {
                context.handle(payload);
            }

            @Override
            public void disconnect(Component reason) {
                context.disconnect(reason);
            }
        };
    }

    public ISynchronizedWorkHandler workHandler() {
        return new ISynchronizedWorkHandler() {
            @Override
            public void execute(Runnable task) {
                context.enqueueWork(task);
            }

            @Override
            public CompletableFuture<Void> submitAsync(Runnable task) {
                return context.enqueueWork(task);
            }

            @Override
            public <T> CompletableFuture<T> submitAsync(Supplier<T> task) {
                return context.enqueueWork(task);
            }
        };
    }
}
