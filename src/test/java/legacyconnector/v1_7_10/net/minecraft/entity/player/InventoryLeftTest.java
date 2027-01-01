package legacyconnector.v1_7_10.net.minecraft.entity.player;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** The inventory a left player keeps is filled without Inventory.setItem, whose hooks of other mods read the player it has none of (#659). */
class InventoryLeftTest {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    /** An inventory with a mod's hook on setItem that needs the player. */
    private static final class Hooked extends Inventory {
        private boolean hooked;

        Hooked() {
            super(null);
        }

        @Override
        public void setItem(int slot, ItemStack stack) {
            if (hooked) throw new NullPointerException("the hook read the player");
            super.setItem(slot, stack);
        }
    }

    @Test
    void theSlotsStayAsTheyAre() throws Exception {
        Hooked before = new Hooked();
        before.setItem(3, new ItemStack(Items.STICK, 5));
        before.setItem(37, new ItemStack(Items.IRON_CHESTPLATE));
        before.setItem(40, new ItemStack(Items.SHIELD));
        before.selected = 3;
        before.hooked = true;

        InventoryPlayer old = new InventoryPlayer(null);
        var field = InventoryPlayer.class.getDeclaredField("mcc$inv");
        field.setAccessible(true);
        field.set(old, before);
        old.mcc$left();

        Inventory after = (Inventory) field.get(old);
        assertNotSame(before, after);
        for (int slot : new int[] {3, 37, 40}) assertEquals(before.getItem(slot).getItem(), after.getItem(slot).getItem());
        assertEquals(5, after.getItem(3).getCount());
        assertEquals(3, after.selected);
    }
}
