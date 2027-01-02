package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

class FreeBrewTest {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static NonNullList<ItemStack> stand(int warts) {
        NonNullList<ItemStack> items = NonNullList.withSize(5, ItemStack.EMPTY);
        items.set(0, new ItemStack(Items.GLASS_BOTTLE));
        items.set(3, new ItemStack(Items.NETHER_WART, warts));
        return items;
    }

    @Test
    void onlyWhatTheModLeftBrewsWithoutFuel() {
        var filled = FreeBrew.snapshot(stand(3));
        assertTrue(FreeBrew.starts(filled, stand(3), 0, 0));
        assertFalse(FreeBrew.starts(null, stand(3), 0, 0), "filled by hand or by a hopper");
        assertFalse(FreeBrew.starts(filled, stand(2), 0, 0), "one brew later, or a hand took some");
        var more = stand(3);
        more.set(1, new ItemStack(Items.GLASS_BOTTLE));
        assertFalse(FreeBrew.starts(filled, more, 0, 0), "a hand added a bottle");
        assertFalse(FreeBrew.starts(filled, stand(3), 100, 0), "already brewing");
    }

    @Test
    void aPlayersClickInAModsWindowIsByHand() {
        class Counting extends net.minecraft.world.SimpleContainer implements FreeBrew.Stand {
            int fed;

            @Override
            public void legacyconnector$fed() {
                fed++;
            }
        }
        var container = new Counting();
        FreeBrew.byHand(() -> FreeBrew.fed(container, 3, new ItemStack(Items.NETHER_WART)));
        assertEquals(0, container.fed);
        FreeBrew.fed(container, 3, new ItemStack(Items.NETHER_WART));
        assertEquals(1, container.fed, "the mod's machine, once the click is over");
    }

    @Test
    void aStandWithFuelKeepsTheGamesRule() {
        var filled = FreeBrew.snapshot(stand(1));
        assertFalse(FreeBrew.starts(filled, stand(1), 0, 5));
        var powder = stand(1);
        powder.set(4, new ItemStack(Items.BLAZE_POWDER));
        assertFalse(FreeBrew.starts(filled, powder, 0, 0));
    }
}
