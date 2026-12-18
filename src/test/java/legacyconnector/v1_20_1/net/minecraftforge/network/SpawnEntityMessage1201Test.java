package legacyconnector.v1_20_1.net.minecraftforge.network;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.netty.buffer.Unpooled;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

/** Forge 1.20.1's spawn message, registered by a mod on its own channel with {@code encode}/{@code decode}: Forge's wire layout survives a round trip. */
class SpawnEntityMessage1201Test {
    @Test
    void decodeThenEncodeKeepsForgesLayout() {
        UUID uuid = new UUID(12L, 34L);
        FriendlyByteBuf in = new FriendlyByteBuf(Unpooled.buffer());
        in.writeVarInt(7);
        in.writeInt(42);
        in.writeLong(uuid.getMostSignificantBits());
        in.writeLong(uuid.getLeastSignificantBits());
        in.writeDouble(1.5);
        in.writeDouble(64.0);
        in.writeDouble(-3.25);
        in.writeByte(10);
        in.writeByte(-20);
        in.writeByte(30);
        in.writeShort(100);
        in.writeShort(-200);
        in.writeShort(300);
        byte[] wire = new byte[in.readableBytes()];
        in.getBytes(0, wire);

        PlayMessages$SpawnEntity msg = PlayMessages$SpawnEntity.decode(in);
        assertEquals(7, msg.getTypeId());
        assertEquals(42, msg.getEntityId());
        assertEquals(uuid, msg.getUuid());
        assertEquals(64.0, msg.getPosY());
        assertEquals((byte) -20, msg.getYaw());
        assertEquals(-200, msg.getVelY());

        FriendlyByteBuf out = new FriendlyByteBuf(Unpooled.buffer());
        PlayMessages$SpawnEntity.encode(msg, out);
        byte[] again = new byte[out.readableBytes()];
        out.getBytes(0, again);
        assertEquals(java.util.Arrays.toString(wire), java.util.Arrays.toString(again));
    }
}
