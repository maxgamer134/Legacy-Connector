package legacyconnector.v1_12_2.baubles.common.network;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.baubles.api.BaubleType;
import legacyconnector.v1_12_2.baubles.api.IBauble;
import legacyconnector.v1_12_2.baubles.api.cap.BaublesContainer;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** The wearer's client calls the bauble when the server says that it was put on or taken off. */
class BaublesWornMessage1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static final class Ring extends Item implements IBauble {
        final List<String> calls = new ArrayList<>();
        ItemStack with;

        @Override public BaubleType getBaubleType(ItemStack stack) { return BaubleType.RING; }
        @Override public void onEquipped(ItemStack stack, EntityLivingBase player) { calls.add("on"); with = stack; }
        @Override public void onUnequipped(ItemStack stack, EntityLivingBase player) { calls.add("off"); }
    }

    @Test
    void itIsPutOnWithTheSlotsStackAndTakenOff() {
        var ring = new Ring();
        var baubles = new BaublesContainer();
        PacketWorn.apply(new PacketWorn(1, true, new ItemStack(ring)), null, baubles);
        assertEquals(List.of("on"), ring.calls);
        assertSame(baubles.getStackInSlot(1), ring.with);
        PacketWorn.apply(new PacketWorn(1, false, new ItemStack(ring)), null, baubles);
        assertEquals(List.of("on", "off"), ring.calls);

        baubles.setEventBlock(true);
        PacketWorn.apply(new PacketWorn(2, true, new ItemStack(ring)), null, baubles);
        baubles.setEventBlock(false);
        PacketWorn.apply(new PacketWorn(9, true, new ItemStack(ring)), null, baubles);
        PacketWorn.apply(new PacketWorn(1, true, ItemStack.EMPTY), null, baubles);
        assertEquals(List.of("on", "off"), ring.calls);
    }

    @Test
    void theMessageGoesOverTheWire() {
        var buffer = Unpooled.buffer();
        new PacketWorn(6, true, ItemStack.EMPTY).toBytes(buffer);
        var read = new PacketWorn();
        read.fromBytes(buffer);
        assertEquals(6, read.slot);
        assertEquals(true, read.on);
        assertEquals(true, read.bauble.isEmpty());
    }
}
