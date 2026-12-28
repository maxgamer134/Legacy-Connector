package legacyconnector.v1_20_1.net.minecraftforge.network.simple;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.core.network.ReceiverOrderTest;

/** A Forge handler that queues on the game loop itself (not through {@code enqueueWork}) keeps the order it had on the network thread. */
class SimpleChannelOrderTest {
    private record Msg(int value) {}

    private static IPayloadContext context() {
        return (IPayloadContext) java.lang.reflect.Proxy.newProxyInstance(SimpleChannelOrderTest.class.getClassLoader(), new Class<?>[] {IPayloadContext.class},
                (p, m, a) -> switch (m.getName()) {
                    case "flow" -> PacketFlow.CLIENTBOUND;
                    case "protocol" -> ConnectionProtocol.PLAY;
                    case "enqueueWork" -> {
                        ((Runnable) a[0]).run();
                        yield CompletableFuture.completedFuture(null);
                    }
                    default -> throw new UnsupportedOperationException(m.getName());
                });
    }

    @Test
    void whatAHandlerQueuesRunsBeforeTheNextPacket() {
        List<String> order = new ArrayList<>();
        ReceiverOrderTest.Loop loop = new ReceiverOrderTest.Loop();
        SimpleChannel c = new SimpleChannel(Identifier.fromNamespaceAndPath("order", "main"), () -> "1", v -> true, v -> true);
        c.registerMessage(0, Msg.class, (m, b) -> b.writeInt(m.value()), b -> new Msg(b.readInt()), (m, ctx) -> {
            loop.execute(() -> order.add("spawn " + m.value()));
            order.add("handler " + m.value());
            ctx.get().setPacketHandled(true);
        });
        loop.schedule(() -> c.handle(c.wrap(new Msg(1)), context()));
        loop.schedule(() -> order.add("passengers"));
        loop.runQueued();
        assertEquals(List.of("handler 1", "spawn 1", "passengers"), order);
    }
}
