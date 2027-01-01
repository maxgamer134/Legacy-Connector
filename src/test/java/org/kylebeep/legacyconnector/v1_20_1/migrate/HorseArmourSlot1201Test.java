package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_20_1.LegacyHorseSlots1201;

/** The horse's armour under the slot number it had up to 1.20.1 ({@code AbstractHorse.getSlot(401)}). */
class HorseArmourSlot1201Test {
    /** A horse with what the mixin adds, which unit tests do not have. */
    private static class Steed extends Horse implements LegacyHorseSlots1201 {
        boolean wears = true;
        int updates;

        Steed() {
            super(EntityType.HORSE, BLOCKS);
        }

        @Override
        public boolean canUseSlot(EquipmentSlot slot) {
            return wears;
        }

        @Override
        public SimpleContainer lc$modernInventory() {
            return inventory;
        }

        @Override
        public void lc$setModernInventory(SimpleContainer modern) {
            inventory = modern;
        }

        @Override
        public SimpleContainer lc$legacyInventory() {
            return HorseInventory1201.view(this, inventory);
        }

        @Override
        public int lc$legacyInventorySize() {
            return getInventorySize() + 1;
        }

        @Override
        public void lc$updateContainerEquipment() {
            updates++;
        }
    }

    private static net.minecraft.world.level.Level BLOCKS;

    @BeforeAll
    static void boot() throws ReflectiveOperationException {
        GameForTests.living();
        BLOCKS = BlocksLevel.of(Map.of());
    }

    @Test
    void theArmourIsSetAndReadByItsOldNumber() {
        Steed horse = new Steed();
        assertSame(SlotAccess.NULL, new Horse(EntityType.HORSE, BLOCKS).getSlot(401), "the game's own answer, without the mixin");
        SlotAccess slot = HorseInventory1201.armourSlot(horse);
        assertNotSame(SlotAccess.NULL, slot);
        assertTrue(slot.get().isEmpty());
        assertTrue(slot.set(new ItemStack(Items.IRON_HORSE_ARMOR)));
        assertEquals(1, horse.updates);
        assertTrue(horse.getBodyArmorItem().is(Items.IRON_HORSE_ARMOR));
        assertTrue(slot.get().is(Items.IRON_HORSE_ARMOR));
        assertTrue(horse.getSlot(400).get().isEmpty(), "the saddle's slot is another");
        assertFalse(slot.set(new ItemStack(Items.SADDLE)), "no armour");
        assertTrue(horse.getBodyArmorItem().is(Items.IRON_HORSE_ARMOR));
        assertTrue(slot.set(ItemStack.EMPTY));
        assertTrue(horse.getBodyArmorItem().isEmpty());
    }

    @Test
    void aHorseThatWearsNoneHasNoSuchSlot() {
        Steed horse = new Steed();
        horse.wears = false;
        assertSame(SlotAccess.NULL, HorseInventory1201.armourSlot(horse));
    }

    /** The numbers that kept their meaning: the saddle, a donkey's chest and what is in it. */
    @Test
    void theOtherNumbersAreTheGamesOwn() throws ReflectiveOperationException {
        var donkey = new net.minecraft.world.entity.animal.horse.Donkey(EntityType.DONKEY, BLOCKS);
        assertTrue(donkey.getSlot(400).set(new ItemStack(Items.SADDLE)));
        assertFalse(donkey.getSlot(400).set(new ItemStack(Items.STICK)));
        assertSame(SlotAccess.NULL, donkey.getSlot(500));
        assertTrue(donkey.getSlot(499).set(new ItemStack(Items.CHEST)));
        assertTrue(donkey.getSlot(499).get().is(Items.CHEST));
        assertTrue(donkey.getSlot(500).set(new ItemStack(Items.STICK, 3)));
        assertTrue(donkey.getSlot(514).set(new ItemStack(Items.DIRT)));
        assertSame(SlotAccess.NULL, donkey.getSlot(515));
        var inventory = net.minecraft.world.entity.animal.horse.AbstractHorse.class.getDeclaredField("inventory");
        inventory.setAccessible(true);
        // the first of the chest, which 1.20.1's inventory counted as 2
        SimpleContainer seen = HorseInventory1201.view(donkey, (SimpleContainer) inventory.get(donkey));
        assertEquals(3, seen.getItem(2).getCount());
        // and was a SimpleContainer itself, unlike a mod's own
        assertSame(SimpleContainer.class, HorseInventory1201.classOf(seen));
        assertSame(SimpleContainer.class, HorseInventory1201.classOf(new SimpleContainer(1)));
        SimpleContainer own = new SimpleContainer(1) {};
        assertSame(own.getClass(), HorseInventory1201.classOf(own));
    }
}
