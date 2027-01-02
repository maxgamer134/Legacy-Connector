package legacyconnector.v1_20_4.net.neoforged.neoforge.network.handling;

import io.netty.channel.ChannelHandlerContext;
import java.util.Optional;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** NeoForge 20.4's context of a configuration payload over the 21.1 one. */
public final class ConfigurationPayloadContext {
    private final IPayloadContext context;

    public ConfigurationPayloadContext(IPayloadContext context) {
        this.context = context;
    }

    public Optional<Player> player() {
        // 1.21.1 answers the client's player here too, where 20.4 had none before the world was joined
        return context.protocol() == ConnectionProtocol.CONFIGURATION ? Optional.empty() : Optional.ofNullable(context.player());
    }

    public PacketFlow flow() {
        return context.flow();
    }

    public ConnectionProtocol protocol() {
        return context.protocol();
    }

    public IReplyHandler replyHandler() {
        return new PlayPayloadContext(context).replyHandler();
    }

    public IPacketHandler packetHandler() {
        return new PlayPayloadContext(context).packetHandler();
    }

    public ISynchronizedWorkHandler workHandler() {
        return new PlayPayloadContext(context).workHandler();
    }

    public ITaskCompletedHandler taskCompletedHandler() {
        return context::finishCurrentTask;
    }

    public ChannelHandlerContext channelHandlerContext() {
        return context.channelHandlerContext();
    }
}
