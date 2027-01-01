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
import java.util.List;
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

    /** 1.12.2 made the gold block of {@code Block} and the diamond of {@code Item}; stone and coal had classes of their own, which the one view of both does not know. */
    @Test
    void plainBlocksAndItems() {
        for (legacyconnector.v1_12_2.net.minecraft.block.Block b : List.of(Blocks.GOLD_BLOCK, Blocks.COBBLESTONE, Blocks.PURPUR_BLOCK)) {
            assertSame(legacyconnector.v1_12_2.net.minecraft.block.Block.class, GameClasses.standsFor(b.getClass()), b.toString());
        }
        for (Item i : List.of(Items.DIAMOND, Items.SPECKLED_MELON, Items.NETHERBRICK, Items.CHORUS_FRUIT_POPPED, Items.IRON_HORSE_ARMOR, Items.TOTEM_OF_UNDYING)) {
            assertSame(Item.class, GameClasses.standsFor(i.getClass()), i.toString());
        }
        for (Object o : List.of(Blocks.STONE, Blocks.BEDROCK, Items.COAL, Items.CLOCK)) {
            assertFalse(GameClasses.same(o.getClass(), o instanceof Item ? Item.class : legacyconnector.v1_12_2.net.minecraft.block.Block.class), o.toString());
        }
    }

    /** {@code Potion.registerPotions} of 1.12.2 made speed of {@code Potion}; strength, healing and five more had classes of their own. */
    @Test
    void plainEffects() {
        Class<?> potion = legacyconnector.v1_12_2.net.minecraft.potion.Potion.class;
        for (var p : List.of(legacyconnector.v1_12_2.net.minecraft.init.MobEffects.SPEED, legacyconnector.v1_12_2.net.minecraft.init.MobEffects.POISON,
                legacyconnector.v1_12_2.net.minecraft.init.MobEffects.UNLUCK)) assertSame(potion, GameClasses.standsFor(p.getClass()), p.getName());
        for (var p : List.of(legacyconnector.v1_12_2.net.minecraft.init.MobEffects.STRENGTH, legacyconnector.v1_12_2.net.minecraft.init.MobEffects.WEAKNESS,
                legacyconnector.v1_12_2.net.minecraft.init.MobEffects.INSTANT_HEALTH, legacyconnector.v1_12_2.net.minecraft.init.MobEffects.INSTANT_DAMAGE,
                legacyconnector.v1_12_2.net.minecraft.init.MobEffects.SATURATION, legacyconnector.v1_12_2.net.minecraft.init.MobEffects.HEALTH_BOOST,
                legacyconnector.v1_12_2.net.minecraft.init.MobEffects.ABSORPTION)) assertSame(p.getClass(), GameClasses.standsFor(p.getClass()), p.getName());
    }

    /** A view the old game's object was more special than, or that nothing was exactly of. */
    @Test
    void noStandIns() {
        for (Class<?> c : new Class<?>[] {Items.COAL.getClass(), EntityBridge1122.AnimalView.class, EntityBridge1122.ArrowView.class, ScreenEvents1122.View.class,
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
