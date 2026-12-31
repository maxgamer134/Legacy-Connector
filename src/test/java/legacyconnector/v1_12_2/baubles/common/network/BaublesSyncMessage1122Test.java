package legacyconnector.v1_12_2.baubles.common.network;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.netty.buffer.Unpooled;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.network.NetworkRegistry;
import legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.Side;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** Baubles' network channel and its slot sync message: player entity id, slot as a byte, the stack. */
class BaublesSyncMessage1122Test {
    @BeforeAll
    static void bootstrap() {
        GameForTests.boot();
    }

    private static final class Wearer extends EntityPlayer {
        Wearer() {
            super(null, null);
        }

        @Override public int getEntityId() {
            return 77;
        }
    }

    /** The channel is made with the class, under the name "baubles", for both sides. */
    @Test
    void theChannelExists() {
        assertNotNull(PacketHandler.INSTANCE);
        assertTrue(NetworkRegistry.INSTANCE.hasChannel("baubles", Side.CLIENT));
        assertTrue(NetworkRegistry.INSTANCE.hasChannel("baubles", Side.SERVER));
    }

    @Test
    void theMessageTakesThePlayersIdTheSlotAndTheStack() {
        var stack = ItemStack.EMPTY;
        var message = new PacketSync(new Wearer(), 5, stack);
        assertEquals(77, message.playerId);
        assertEquals((byte) 5, message.slot);
        assertSame(stack, message.bauble);

        var buffer = Unpooled.buffer();
        message.toBytes(buffer);
        assertEquals(77, buffer.getInt(0));
        assertEquals(5, buffer.getByte(4));

        var read = new PacketSync();
        read.fromBytes(buffer);
        assertEquals(77, read.playerId);
        assertEquals((byte) 5, read.slot);
        assertTrue(read.bauble.isEmpty());
    }
}
