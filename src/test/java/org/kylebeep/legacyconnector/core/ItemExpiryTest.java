package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_20_1.ForgeApi1201;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.event.entity.item.ItemExpireEvent;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

class ItemExpiryTest {
    @Test
    void aKeptItemLivesAtLeastOneTick() {
        assertEquals(1200, ItemExpiry.needed(1200, 6000, 6000, 0));
        assertEquals(1, ItemExpiry.needed(0, 6000, 6000, 0));
        assertEquals(1001, ItemExpiry.needed(0, 6000, 5000, 0));
        assertEquals(0, ItemExpiry.needed(0, 6000, 6000, 1));
    }

    /** An item as it is when its time is up; made without a world. */
    public static class Dropped extends net.minecraft.world.entity.item.ItemEntity {
        public Dropped(net.minecraft.world.level.Level level) {
            super(net.minecraft.world.entity.EntityType.ITEM, level);
        }

        @Override
        public net.minecraft.world.item.ItemStack getItem() {
            return new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIRT);
        }
    }

    private static ItemExpireEvent expiring(int age) throws ReflectiveOperationException {
        GameForTests.boot();
        var item = Allocated.of(Dropped.class);
        item.lifespan = age;
        Allocated.set(item, net.minecraft.world.entity.item.ItemEntity.class, "age", age);
        return new ItemExpireEvent(item);
    }

    /** Forge 1.20.1, {@code ForgeEventFactory.onItemExpire}: the extra life begins as the item's lifespan and counts only for a cancelled event. */
    @Test
    void extraLifeCountsOnlyWhenTheEventIsCancelled() throws ReflectiveOperationException {
        var event = expiring(6000);
        assertEquals(6000, ForgeApi1201.itemExpireExtraLife(event));
        ForgeApi1201.itemExpireSetExtraLife(event, 1200);
        assertEquals(0, event.getExtraLife(), "not cancelled: the item goes");
        assertFalse(ForgeApi1201.eventIsCanceled(event));
        ForgeApi1201.eventSetCanceled(event, true);
        assertTrue(ForgeApi1201.eventIsCanceled(event));
        assertEquals(1200, event.getExtraLife());
        ForgeApi1201.itemExpireSetExtraLife(event, 300);
        assertEquals(300, event.getExtraLife(), "said after the cancel");
        event.addExtraLife(50); // a modern mod's handler
        ForgeApi1201.eventSetCanceled(event, false);
        assertEquals(50, event.getExtraLife());
    }

    /** Forge 1.20.1: {@code int hook = onItemExpire(this, item); if (hook < 0) discard();} and the hook answers a cancelled event's extra life. */
    @Test
    void aLifeBelowNothingEndsTheItemThoughCancelled() throws ReflectiveOperationException {
        var event = expiring(6000);
        assertTrue(ForgeApi1201.eventIsCancelable(event));
        ForgeApi1201.eventSetCanceled(event, true);
        ForgeApi1201.itemExpireSetExtraLife(event, -1);
        assertEquals(0, event.getExtraLife());
        ForgeApi1201.itemExpireSetExtraLife(event, 0);
        assertEquals(1, event.getExtraLife(), "asked again on the next tick");
    }

    @Test
    void cancellingAloneGivesTheLifespanAgain() throws ReflectiveOperationException {
        var event = expiring(6000);
        ForgeApi1201.eventSetCanceled(event, true);
        assertEquals(6000, event.getExtraLife());
    }

    @Test
    void aKeptItemAtTheEndOfItsNumbersStaysForGood() throws ReflectiveOperationException {
        var event = expiring(Short.MAX_VALUE - 1);
        ForgeApi1201.eventSetCanceled(event, true);
        assertEquals(-32768, event.getEntity().getAge());
        assertEquals(Short.MAX_VALUE, ItemExpiry.needed(Integer.MAX_VALUE, 6000, 6000, 0));
    }

    @Test
    void aBigMushroomIsNoTree() {
        GameForTests.boot();
        assertTrue(Saplings.growsTree(Blocks.OAK_SAPLING.defaultBlockState()));
        assertFalse(Saplings.growsTree(Blocks.RED_MUSHROOM.defaultBlockState()));
        assertFalse(Saplings.growsTree(Blocks.CRIMSON_FUNGUS.defaultBlockState()));
    }
}
