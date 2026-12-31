package legacyconnector.v1_20_1.net.minecraftforge.network.simple;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import legacyconnector.v1_20_1.net.minecraftforge.network.NetworkDirection;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** {@code channel.toVanillaPacket(message, direction)}: a client's message (CoFH's buttons) goes to the server. */
class SimpleChannelVanillaPacketTest {
    public record Msg(int value) {}

    @BeforeAll
    static void game() {
        GameForTests.boot();
    }

    @Test
    void thePacketTravelsTheWayTheModNamed() {
        SimpleChannel channel = new SimpleChannel(ResourceLocation.fromNamespaceAndPath("vanillapacket", "main"), () -> "1", v -> true, v -> true);
        channel.registerMessage(0, Msg.class, (m, b) -> b.writeInt(m.value()), b -> new Msg(b.readInt()), (m, c) -> {});
        assertInstanceOf(ServerboundCustomPayloadPacket.class, channel.toVanillaPacket(new Msg(1), NetworkDirection.PLAY_TO_SERVER));
        assertInstanceOf(ServerboundCustomPayloadPacket.class, channel.toVanillaPacket(new Msg(1), NetworkDirection.LOGIN_TO_SERVER));
        assertInstanceOf(ClientboundCustomPayloadPacket.class, channel.toVanillaPacket(new Msg(1), NetworkDirection.PLAY_TO_CLIENT));
    }
}
