package legacyconnector.v1_20_1.net.minecraftforge.network.simple;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.netty.buffer.Unpooled;
import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.core.degraded.Degraded;
import org.kylebeep.legacyconnector.core.degraded.LedgerSummary;

/** A packet a mod's code cannot write, read or handle is told once per cause, with its class, and counted; the exception goes on as before. */
class SimpleChannelFailureReportTest {
    record Msg(int value) {}

    private static final IPayloadContext CONTEXT = (IPayloadContext) java.lang.reflect.Proxy.newProxyInstance(SimpleChannelFailureReportTest.class.getClassLoader(),
            new Class<?>[] {IPayloadContext.class}, (p, m, a) -> switch (m.getName()) {
                case "flow" -> PacketFlow.CLIENTBOUND;
                case "protocol" -> ConnectionProtocol.PLAY;
                default -> null;
            });

    private static SimpleChannel channel(String path) {
        SimpleChannel c = new SimpleChannel(ResourceLocation.fromNamespaceAndPath("failures", path), () -> "1", v -> true, v -> true);
        c.registerMessage(1, Msg.class, (m, b) -> {
            if (m.value() < 0) throw new IllegalArgumentException("not written");
            b.writeInt(m.value());
        }, b -> {
            int value = b.readInt();
            if (value == 1) throw new IllegalStateException("not read", new NullPointerException("the\nentry"));
            return new Msg(value);
        }, (m, ctx) -> {
            if (m.value() == 2) throw new UnsupportedOperationException("not handled");
        }, Optional.empty());
        return c;
    }

    private static long[] counted(String channel, String step) {
        Predicate<String> keys = k -> k.contains("failures:" + channel) && k.contains(" " + step + " ");
        return Degraded.totals(Degraded.Category.PACKET_FAILED, keys);
    }

    private static SimpleChannel.Payload arrived(SimpleChannel c, int value) {
        return c.decode(new FriendlyByteBuf(Unpooled.buffer().writeByte(1).writeInt(value)));
    }

    @Test
    void eachStepIsReportedOnceAndCounted() {
        SimpleChannel c = channel("steps");
        for (int i = 0; i < 3; i++) {
            assertThrows(IllegalArgumentException.class, () -> c.wrap(new Msg(-1)));
            assertThrows(IllegalStateException.class, () -> arrived(c, 1));
            assertThrows(UnsupportedOperationException.class, () -> c.handle(arrived(c, 2), CONTEXT));
        }
        c.handle(arrived(c, 3), CONTEXT);
        for (String step : new String[] {"WRITE", "READ", "HANDLE"}) {
            assertEquals(1, counted("steps", step)[0], step);
            assertEquals(3, counted("steps", step)[1], step);
        }
    }

    /** Read on the game thread (single player, or a message with a direction): the same failure passes the handling step and is counted once. */
    @Test
    void aFailureIsNotCountedAgainOnItsWayUp() {
        SimpleChannel c = channel("local");
        assertThrows(IllegalStateException.class, () -> c.handle(c.wrap(new Msg(1)), CONTEXT));
        assertEquals(1, counted("local", "READ")[1]);
        assertEquals(0, counted("local", "HANDLE")[1]);
    }

    @Test
    void anUnknownIndexAndAnEmptyPayloadAreReportedAndTheConnectionStays() {
        SimpleChannel c = channel("index");
        c.arrive(c.decode(new FriendlyByteBuf(Unpooled.buffer().writeByte(9))), CONTEXT);
        assertEquals(1, counted("index", "READ")[1]);
        c.arrive(c.decode(new FriendlyByteBuf(Unpooled.buffer())), CONTEXT);
        assertEquals(2, counted("index", "READ")[1]);
        assertTrue(LedgerSummary.line(0).contains(" packet_failed="), LedgerSummary.line(0));
    }
}
