package org.kylebeep.legacyconnector.v1_7_10.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.Random;
import legacyconnector.v1_7_10.net.minecraft.enchantment.Enchantment;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import net.minecraft.core.Holder;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.EnchantmentWorld;
import org.kylebeep.legacyconnector.util.OpenItemRegistry;
import testmod1710.OwnWear1710;

/**
 * Forge 1.7.10's {@code ItemStack.attemptDamageItem} set the damage, read it again and broke the stack when that was past the maximum it gives now;
 * {@code isItemStackDamageable} asked for a maximum above 0 and no "Unbreakable" tag, nothing else.
 */
class OwnWear1710Test {
    @BeforeAll
    static void bootstrap() {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    @BeforeEach
    void enterWorld() {
        new EnchantmentWorld("minecraft:unbreaking").join();
    }

    @AfterEach
    void leaveWorld() {
        EnchantmentWorld.leave();
    }

    /** A stack a slot holds, of an item hosted as the layer registers it. */
    private static ItemStack held(Item legacy, int count) throws Exception {
        var properties = new net.minecraft.world.item.Item.Properties();
        if (legacy.isDamageable()) properties.durability(legacy.getMaxDamage() + 1);
        var registry = OpenItemRegistry.open();
        try {
            var host = new LegacyItemAdapter(legacy, 0, properties);
            legacy.mcc$variants.put(0, host);
            return ItemStack.mcc$wrap(new net.minecraft.world.item.ItemStack(Holder.direct(host), count));
        } finally {
            registry.restore();
        }
    }

    /** The use that breaks the stack, or 300 when none does. */
    private static int uses(ItemStack stack) {
        for (int use = 1; use < 300; use++) if (stack.attemptDamageItem(1, new Random(1))) return use;
        return 300;
    }

    @Test
    void aToolThatLeavesItsDamageToTheGameBreaksPastItsMaximum() throws Exception {
        assertEquals(101, uses(held(new OwnWear1710.Tool(), 1)));
        assertEquals(101, uses(held(new OwnWear1710.Tagged(), 1)));
        assertEquals(101, uses(held(new OwnWear1710.PerStack(), 1)));
    }

    @Test
    void theGamesOwnToolStillBreaks() {
        ItemStack sword = new ItemStack(Items.wooden_sword, 1, 0);
        int max = sword.getMaxDamage();
        assertEquals(max + 1, uses(sword));
        // worn to the maximum and hit for more than is left
        sword = new ItemStack(Items.wooden_sword, 1, max);
        assertFalse(sword.attemptDamageItem(0, new Random(1)));
        assertTrue(sword.attemptDamageItem(5, new Random(1)));
        // the write that went past it is not remembered for the next one
        sword.setItemDamage(max - 1);
        assertFalse(sword.attemptDamageItem(1, new Random(1)));
    }

    @Test
    void aToolThatStopsAtItsMaximumStays() throws Exception {
        for (Item tool : new Item[] {new OwnWear1710.Stopping(), new OwnWear1710.Modest()}) {
            ItemStack stack = held(tool, 1);
            assertEquals(300, uses(stack), tool.getClass().getName());
            assertEquals(100, stack.getItemDamage());
            assertFalse(stack.attemptDamageItem(Integer.MAX_VALUE, new Random(1)), tool.getClass().getName());
            assertFalse(stack.mcc$brokenByCrafting(), tool.getClass().getName());
        }
    }

    @Test
    void aToolThatPaysWithEnergyStaysWhenItIsEmpty() throws Exception {
        var tool = new OwnWear1710.Powered();
        tool.energy = 40;
        assertEquals(300, uses(held(tool, 1)));
        assertEquals(0, tool.energy);
        assertEquals(299, tool.asked);
    }

    /** 1.7.10 handed the item every point of a use; the item, not the stack's maximum, says how many it pays for. */
    @Test
    void aToolIsToldTheWholeAmount() throws Exception {
        var tool = new OwnWear1710.Paying();
        ItemStack stack = held(tool, 1);
        stack.attemptDamageItem(5000, new Random(1));
        assertEquals(5000, tool.paid);
        stack.addEnchantment(Enchantment.unbreaking, 1);
        tool.paid = 0;
        stack.attemptDamageItem(5000, new Random(1));
        assertTrue(tool.paid > 2000 && tool.paid < 3000, "paid " + tool.paid);
        assertTimeoutPreemptively(Duration.ofSeconds(20), () -> stack.attemptDamageItem(Integer.MAX_VALUE, new Random(1)));
    }

    @Test
    void aToolThatBecomesAnotherItemStaysThatItem() throws Exception {
        ItemStack worn = held(new OwnWear1710.Kinds(), 1);
        ItemStack stack = new ItemStack(held(new OwnWear1710.Turning(worn.getItem()), 1).getItem(), 1, 0);
        assertFalse(stack.attemptDamageItem(101, new Random(1)));
        assertEquals(worn.getItem(), stack.getItem());
    }

    /** 1.7.10 did not ask for subtypes: such a stack counts its wear in the same number, or where its class keeps it. */
    @Test
    void anItemWithSubtypesAndAMaximumWears() throws Exception {
        for (Item item : new Item[] {new OwnWear1710.PerStackKinds(), new OwnWear1710.TaggedKinds()}) {
            ItemStack stack = held(item, 1);
            assertTrue(stack.isItemStackDamageable(), item.getClass().getName());
            assertFalse(stack.attemptDamageItem(7, new Random(1)));
            assertEquals(7, stack.getItemDamage(), item.getClass().getName());
            assertTrue(stack.isItemDamaged() || item instanceof OwnWear1710.TaggedKinds);
            assertEquals(94, uses(stack), item.getClass().getName());
        }
        ItemStack kind = held(new OwnWear1710.Kinds(), 1);
        kind.setItemDamage(3);
        assertFalse(kind.isItemStackDamageable());
        assertFalse(kind.isItemDamaged());
        assertFalse(kind.attemptDamageItem(1, new Random(1)));
        assertEquals(3, kind.getItemDamage());
    }

    private static final class Wearer extends legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityZombie {
        private Wearer() {
            super((legacyconnector.v1_7_10.net.minecraft.world.World) null);
        }

        @Override
        public Random getRNG() {
            return new Random(1);
        }

        @Override
        public void renderBrokenItemStack(ItemStack stack) {}
    }

    /** After the break 1.7.10 wrote 0 into the stack's own number, without asking the item. */
    @Test
    void theNextOfAStackStartsWhole() throws Exception {
        EntityLivingBase wearer = Allocated.of(Wearer.class);
        ItemStack two = held(new OwnWear1710.PerStack(), 2);
        two.damageItem(101, wearer);
        assertEquals(1, two.mcc$count());
        assertEquals(0, two.getItemDamage());
        ItemStack last = held(new OwnWear1710.Tool(), 1);
        last.damageItem(101, wearer);
        assertEquals(0, last.mcc$count());
        assertEquals(0, last.getItemDamage());
        last.mcc$setCount(1);
        assertEquals(0, last.getItemDamage());
        var paying = new OwnWear1710.Tagged();
        ItemStack tagged = held(paying, 2);
        tagged.damageItem(101, wearer);
        assertEquals(1, tagged.mcc$count());
        assertEquals(101, tagged.getItemDamage());
    }
}
