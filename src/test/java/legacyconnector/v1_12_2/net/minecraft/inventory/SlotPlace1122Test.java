package legacyconnector.v1_12_2.net.minecraft.inventory;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** {@code Slot.isHere}: the very same inventory object and the same index in it (not the slot's number in a container). */
class SlotPlace1122Test {
    @Test
    void sameInventoryAndSameIndex() {
        GameForTests.boot();
        var own = new InventoryBasic("own", false, 9);
        var other = new InventoryBasic("own", false, 9);
        var slot = new Slot(own, 3, 10, 20);
        slot.slotNumber = 30;
        assertTrue(slot.isHere(own, 3));
        assertFalse(slot.isHere(own, 4));
        assertFalse(slot.isHere(own, 30));
        assertFalse(slot.isHere(other, 3));
        assertFalse(slot.isHere(null, 3));
    }
}
