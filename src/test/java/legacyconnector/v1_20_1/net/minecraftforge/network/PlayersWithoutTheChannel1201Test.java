package legacyconnector.v1_20_1.net.minecraftforge.network;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import legacyconnector.v1_20_1.net.minecraftforge.network.simple.SimpleChannel;
import net.minecraft.network.Connection;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.BrandPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.registration.ChannelAttributes;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.network.OldModPayload;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyRawPayload;

/** A player whose game lacks the channel of a mod gets none of its messages and disturbs nobody; the others get every one. */
class PlayersWithoutTheChannel1201Test {
    @BeforeAll
    static void game() {
        GameForTests.boot();
    }

    /** A player's line that keeps what is sent over it. */
    private static final class Line extends Connection {
        final List<Packet<?>> sent = new ArrayList<>();

        Line(ResourceLocation... channels) {
            super(PacketFlow.SERVERBOUND);
            new io.netty.channel.embedded.EmbeddedChannel(this);
            ChannelAttributes.getOrCreateAdHocChannels(this).addAll(List.of(channels));
        }

        @Override
        public void send(Packet<?> packet) {
            sent.add(packet);
        }
    }

    private static SimpleChannel channel(String path) {
        SimpleChannel c = new SimpleChannel(ResourceLocation.fromNamespaceAndPath("lcwithout", path), () -> "1", v -> true, v -> true);
        c.registerMessage(0, String.class, (m, buf) -> buf.writeUtf(m), buf -> buf.readUtf(), (m, ctx) -> {}, Optional.empty());
        return c;
    }

    private static boolean leftOut(Packet<?> packet, Connection line) {
        return OldModPayload.leftOut(packet, line, ConnectionProtocol.PLAY);
    }

    @Test
    void aMessageGoesToThePlayersWhoHaveTheChannel() {
        SimpleChannel c = channel("to-one");
        Line with = new Line(ResourceLocation.fromNamespaceAndPath("lcwithout", "to-one")), without = new Line();
        c.sendTo("hello", without, NetworkDirection.PLAY_TO_CLIENT);
        c.sendTo("hello", with, NetworkDirection.PLAY_TO_CLIENT);
        assertEquals(0, without.sent.size());
        assertEquals(1, with.sent.size());
    }

    @Test
    void oneWithoutItInAListDoesNotKeepItFromTheOthers() {
        SimpleChannel c = channel("list");
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath("lcwithout", "list");
        Line first = new Line(id), without = new Line(), last = new Line(id);
        c.send(PacketDistributor.NMLIST.with(() -> List.of(first, without, last)), "hello");
        assertEquals(List.of(1, 0, 1), List.of(first.sent.size(), without.sent.size(), last.sent.size()));
    }

    @Test
    void everyKindOfMessageIsAskedAbout() {
        Line without = new Line();
        assertTrue(leftOut(channel("own-packet").toVanillaPacket("hello", NetworkDirection.PLAY_TO_CLIENT), without));
        assertTrue(leftOut(new ClientboundCustomPayloadPacket(new LegacyRawPayload(ResourceLocation.parse("lcwithout:raw"), new byte[1])), without));
        Line withRaw = new Line(LegacyRawPayload.TYPE.id());
        assertFalse(leftOut(new ClientboundCustomPayloadPacket(new LegacyRawPayload(ResourceLocation.parse("lcwithout:raw"), new byte[1])), withRaw));
    }

    @Test
    void packetsOfTheGameAreNotTouched() {
        Line without = new Line();
        assertFalse(leftOut(new ClientboundCustomPayloadPacket(new BrandPayload("x")), without));
        assertFalse(leftOut(new ServerboundCustomPayloadPacket(new BrandPayload("x")), without));
    }

    @Test
    void aServerWithoutTheChannelIsNotSentItsMessages() {
        SimpleChannel c = channel("to-server");
        Line with = new Line(ResourceLocation.fromNamespaceAndPath("lcwithout", "to-server")), without = new Line();
        assertTrue(leftOut(c.toVanillaPacket("hello", NetworkDirection.PLAY_TO_SERVER), without));
        assertFalse(leftOut(c.toVanillaPacket("hello", NetworkDirection.PLAY_TO_SERVER), with));
        c.sendTo("hello", without, NetworkDirection.PLAY_TO_SERVER);
        c.sendTo("hello", with, NetworkDirection.PLAY_TO_SERVER);
        assertEquals(List.of(0, 1), List.of(without.sent.size(), with.sent.size()));
    }
}
