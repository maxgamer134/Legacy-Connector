package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.*;

import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class IsEdibleBuildsNoStack1201Test {
    @BeforeAll static void boot() {
        org.kylebeep.legacyconnector.GameForTests.boot();
        if (BuiltInRegistries.ITEM instanceof net.minecraft.core.MappedRegistry<?> r) r.unfreeze(); // as CodeNamesTest
    }

    @Test
    void noStackIsBuilt() {
        var asked = new AtomicInteger();
        Item item = new Item(new Item.Properties()) {
            @Override public Item asItem() { asked.incrementAndGet(); return this; }
        };
        asked.set(0);
        assertFalse(MiscCompat.isEdible(item));
        assertEquals(0, asked.get());
        assertTrue(MiscCompat.isEdible(Items.APPLE));
    }

    @Test
    void anItemWithItsOwnDefaultStackIsStillAskedThroughIt() {
        Item item = new Item(new Item.Properties()) {
            @Override public ItemStack getDefaultInstance() {
                ItemStack s = new ItemStack(this);
                s.set(DataComponents.FOOD, new FoodProperties.Builder().nutrition(1).build());
                return s;
            }
        };
        assertTrue(MiscCompat.isEdible(item));
    }
}
