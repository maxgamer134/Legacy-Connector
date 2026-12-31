package org.kylebeep.legacyconnector.compat.curios;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** Which of Curios' "equip" and "unequip" calls reach a bauble. */
class WornToldTest {
    private static final String SLOT = "ring:0";
    private final WornTold told = new WornTold();
    private final Object wearer = new Object();

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void aBaublePutOnAndTakenOffByHandIsCalledOnceEach() {
        var ring = new ItemStack(Items.STICK);
        assertTrue(told.putOn(wearer, SLOT, ring));
        var copy = ring.copy();
        assertSame(ring, told.takenOff(wearer, SLOT, ItemStack.EMPTY, copy), "the object that was worn, not Curios' copy");
        assertTrue(told.putOn(wearer, SLOT, ring), "put on again");
    }

    @Test
    void aWornStackThatOnlyChangedItselfIsNotTakenOff() {
        var ring = new ItemStack(Items.IRON_HOE);
        told.putOn(wearer, SLOT, ring);
        var copy = ring.copy();
        ring.setDamageValue(3);
        assertNull(told.takenOff(wearer, SLOT, ring, copy));
        assertFalse(told.putOn(wearer, SLOT, ring));

        // the change was written back as another object
        var written = ring.copy();
        told.replaced(wearer, SLOT, ring, written);
        assertNull(told.takenOff(wearer, SLOT, written, copy));
        assertFalse(told.putOn(wearer, SLOT, written));
    }

    @Test
    void whatCodePutInOrTookOutIsNotCalledAgain() {
        var first = new ItemStack(Items.STICK);
        var second = new ItemStack(Items.STONE);
        told.putOn(wearer, SLOT, first);
        told.settle(wearer, SLOT, second);
        assertNull(told.takenOff(wearer, SLOT, second, first.copy()));
        assertFalse(told.putOn(wearer, SLOT, second));

        told.settle(wearer, SLOT, ItemStack.EMPTY);
        assertNull(told.takenOff(wearer, SLOT, ItemStack.EMPTY, second.copy()));
        assertTrue(told.putOn(wearer, SLOT, first), "a player puts one on afterwards");
    }

    @Test
    void codeEmptiesTheSlotAndThePlayerFillsItInTheSameTick() {
        var first = new ItemStack(Items.STICK);
        var second = new ItemStack(Items.STONE);
        told.putOn(wearer, SLOT, first);
        told.settle(wearer, SLOT, ItemStack.EMPTY);
        assertNull(told.takenOff(wearer, SLOT, second, first.copy()));
        assertTrue(told.putOn(wearer, SLOT, second));
    }

    @Test
    void whatAPlayerComesInWithIsNotPutOnAgain() {
        var ring = new ItemStack(Items.STICK);
        told.settle(wearer, SLOT, ring);
        assertFalse(told.putOn(wearer, SLOT, ring));
        assertSame(ring, told.told(wearer, SLOT));
        assertTrue(told.told(wearer, "ring:1").isEmpty());
        assertSame(ring, told.takenOff(wearer, SLOT, ItemStack.EMPTY, ring.copy()), "taking it off is called");
    }

    @Test
    void aNewPlayerObjectOfAClientKnowsWhatTheOldOneWore() {
        var ring = new ItemStack(Items.STICK);
        told.settle(wearer, SLOT, ring);
        var next = new Object();
        told.move(wearer, next);
        assertSame(ring, told.told(next, SLOT));
        assertTrue(told.told(wearer, SLOT).isEmpty());
    }

    @Test
    void aChangeBeforeTheBaubleWasCalledDoesNotSwallowTheCall() {
        var ring = new ItemStack(Items.STICK);
        var written = ring.copy();
        told.replaced(wearer, SLOT, ring, written);
        assertTrue(told.putOn(wearer, SLOT, written));
    }

    @Test
    void aStackNobodyWasCalledForIsCalledWithCuriosCopy() {
        var copy = new ItemStack(Items.STICK);
        assertSame(copy, told.takenOff(wearer, SLOT, ItemStack.EMPTY, copy));
        // and one that used itself up
        var ring = new ItemStack(Items.STICK);
        told.putOn(wearer, SLOT, ring);
        ring.shrink(1);
        assertSame(copy, told.takenOff(wearer, SLOT, ring, copy));
    }

    @Test
    void twoWearersThatAreEqualAreTwo() {
        var one = new String("player");
        var other = new String("player");
        var ring = new ItemStack(Items.STICK);
        assertTrue(told.putOn(one, SLOT, ring));
        assertTrue(told.putOn(other, SLOT, ring));
    }
}
