package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collections;
import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AClientLevel;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.data.TestComponents;
import org.kylebeep.legacyconnector.util.RegistryAsItWas;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Item;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Registered1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyItemAdapter;
import testmod1122.Asked1122;
import testmod1710.Asked1710;

/** The last use of a mod's tool on the client: its player hears it break once and sees its particles, though the hand is empty when the server's word comes. */
class BrokenOnClientTest {
    private static final byte MAIN_HAND_BROKE = 47, OFF_HAND_BROKE = 48;
    private RegistryAsItWas items;

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
        GameForTests.living();
        TestComponents.bindLegacyMeta();
        TestComponents.bindForgeCaps1122();
    }

    @BeforeEach
    void open() throws Exception {
        items = RegistryAsItWas.open(BuiltInRegistries.ITEM);
        new EnchantmentWorld("minecraft:unbreaking").join();
    }

    @AfterEach
    void close() throws Exception {
        EnchantmentWorld.leave();
        items.restore();
    }

    private static final class By1122 extends legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving {
        By1122() {
            super((legacyconnector.v1_12_2.net.minecraft.world.World) null);
        }
    }

    private static final class By1710 extends legacyconnector.v1_7_10.net.minecraft.entity.EntityLiving {
        By1710() {
            super((legacyconnector.v1_7_10.net.minecraft.world.World) null);
        }
    }

    /** A 1.12.2 pickaxe at its last use, or two of them, in a hand. */
    private static ItemStack worn1122(LivingEntity by, InteractionHand hand, int count) {
        var pick = new Asked1122.Pick();
        var stack = new ItemStack(Holder.direct(new Legacy1122Item(pick, 0, Registered1122.properties(pick))), count);
        by.setItemInHand(hand, stack);
        var view = Stacks1122.view(stack);
        view.setItemDamage(pick.getMaxDamage());
        Stacks1122.flushViews();
        return stack;
    }

    private static void hit1122(LivingEntity by, ItemStack stack) throws Exception {
        var legacy = Allocated.of(By1122.class);
        legacy.mcc$entity = by;
        Stacks1122.view(stack).damageItem(1, legacy);
        Stacks1122.flushViews();
    }

    @Test
    void aToolOf1122IsHeardAndSeenOnce() throws Exception {
        var level = AClientLevel.of();
        var me = level.player();
        var stack = worn1122(me, InteractionHand.MAIN_HAND, 1);
        hit1122(me, stack);
        assertTrue(stack.isEmpty(), "used up");
        assertEquals(List.of("entity.item.break"), level.heard);
        assertEquals(Collections.nCopies(5, "Legacy1122Item"), level.thrown, "thrown before the stack was empty");
        assertTrue(BrokenOnClient.passesOver(me, MAIN_HAND_BROKE), "the server's word about the same break");
        assertFalse(BrokenOnClient.passesOver(me, MAIN_HAND_BROKE), "the next one is another break");
    }

    @Test
    void theServersWordIsPassedOverThoughTheHandHoldsAnother() throws Exception {
        var level = AClientLevel.of();
        var me = level.player();
        var stack = worn1122(me, InteractionHand.OFF_HAND, 2);
        hit1122(me, stack);
        assertEquals(1, stack.getCount());
        assertFalse(BrokenOnClient.passesOver(me, MAIN_HAND_BROKE), "the other hand");
        assertFalse(BrokenOnClient.passesOver(me, (byte) 30));
        assertTrue(BrokenOnClient.passesOver(me, OFF_HAND_BROKE));
    }

    /** Unbreaking is rolled on each side: the server may have spared the tool. Its next break is told then. */
    @Test
    void aBreakTheServerDidNotHaveIsForgotten() throws Exception {
        var level = AClientLevel.of();
        var me = level.player();
        level.action = 7;
        hit1122(me, worn1122(me, InteractionHand.MAIN_HAND, 1));
        level.legacyconnector$broken().done(6);
        level.legacyconnector$broken().done(7);
        assertFalse(BrokenOnClient.passesOver(me, MAIN_HAND_BROKE));
        hit1122(me, worn1122(me, InteractionHand.MAIN_HAND, 1));
        level.legacyconnector$broken().done(6);
        assertTrue(BrokenOnClient.passesOver(me, MAIN_HAND_BROKE), "an earlier action's end is not this one's");
    }

    @Test
    void aToolThatLastsIsSilent() throws Exception {
        var level = AClientLevel.of();
        var me = level.player();
        var stack = worn1122(me, InteractionHand.MAIN_HAND, 1);
        Stacks1122.view(stack).setItemDamage(3);
        Stacks1122.flushViews();
        hit1122(me, stack);
        assertEquals(1, stack.getCount());
        assertEquals(List.of(), level.heard);
        assertEquals(List.of(), level.thrown);
        assertFalse(BrokenOnClient.passesOver(me, MAIN_HAND_BROKE));
    }

    /** 1.7.10's server left the tool's holder out: his own client has to be asked, for a mod's pickaxe without an onBlockDestroyed of its own as well. */
    @Test
    void aToolOf1710IsAskedAndHeardOnTheClient() throws Exception {
        var pick = new Asked1710.Pick();
        var host = new LegacyItemAdapter(pick, 0, new net.minecraft.world.item.Item.Properties().durability(pick.getMaxDamage() + 1));
        pick.mcc$variants.put(0, host);
        assertEquals(MinedOnClient.When.AFTER_REMOVAL, host.mcc$minedOnClient());
        var plain = new legacyconnector.v1_7_10.net.minecraft.item.Item();
        assertEquals(MinedOnClient.When.NEVER, new LegacyItemAdapter(plain, 0, new net.minecraft.world.item.Item.Properties()).mcc$minedOnClient());
        var level = AClientLevel.of();
        var me = level.player();
        var stack = new ItemStack(Holder.direct(host));
        me.setItemInHand(InteractionHand.MAIN_HAND, stack);
        var view = legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(stack);
        view.setItemDamage(pick.getMaxDamage());
        var by = new By1710();
        by.mcc$entity = me;
        view.damageItem(1, by);
        assertTrue(stack.isEmpty(), "used up");
        assertEquals(List.of("entity.item.break"), level.heard);
        assertEquals(Collections.nCopies(5, "LegacyItemAdapter"), level.thrown);
    }
}
