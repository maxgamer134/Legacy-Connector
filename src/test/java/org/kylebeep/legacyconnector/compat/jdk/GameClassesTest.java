package org.kylebeep.legacyconnector.compat.jdk;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_12_2.net.minecraft.block.BlockWorkbench;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemSword;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Dispensers1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.client.ScreenEvents1122;
import org.kylebeep.legacyconnector.v1_7_10.bridge.DispenserBridge;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;

/** Which game class an object of the layer stands for. */
class GameClassesTest {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void standIns() {
        assertSame(ItemSword.class, GameClasses.standsFor(Items.DIAMOND_SWORD.getClass()));
        assertSame(legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityVillager.class, GameClasses.standsFor(EntityBridge.VillagerView.class));
        // the constant's class is an anonymous one within Blocks
        assertSame(BlockWorkbench.class, GameClasses.standsFor(Blocks.CRAFTING_TABLE.getClass()));
        assertEquals("net.minecraft.block.BlockWorkbench", LegacyClassNames.getName(Blocks.CRAFTING_TABLE.getClass()));
    }

    /** A view the old game's object was more special than, or that nothing was exactly of. */
    @Test
    void noStandIns() {
        for (Class<?> c : new Class<?>[] {Items.DIAMOND.getClass(), EntityBridge1122.AnimalView.class, EntityBridge1122.ArrowView.class, ScreenEvents1122.View.class,
                Dispensers1122.ModernBehavior.class, DispenserBridge.ModernBehavior.class, Item.class, ItemSword.class, String.class, int.class, int[].class, Runnable.class}) {
            assertSame(c, GameClasses.standsFor(c), c.getName());
        }
    }

    @Test
    void twoStandInsAreTheSameOnlyAsOneClass() {
        Class<?> sword = Items.DIAMOND_SWORD.getClass();
        assertTrue(GameClasses.same(sword, ItemSword.class));
        assertTrue(GameClasses.same(ItemSword.class, sword));
        assertTrue(GameClasses.same(null, null));
        assertFalse(GameClasses.same(sword, null));
        assertFalse(GameClasses.same(sword, Item.class));
        assertTrue(GameClasses.equal("a", new String("a")));
        assertTrue(GameClasses.equalOrNull(null, null));
        assertFalse(GameClasses.equalOrNull(null, sword));
    }
}
