package org.kylebeep.legacyconnector.core.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/**
 * The player behind a machine (CoFH's FakePlayerCore.tickItemInUse, Integrated Tunnels' updateActiveHandSimulated) counts the use of an item down itself and ends
 * it through onItemUseFinish: the food has to be eaten then, in 1.7.10 as in 1.12.2.
 */
class ItemUseTest {
    static Level world;
    static ItemStack hand;
    static boolean using;
    static List<String> done;

    /** The game's side of the machine's player: made without its constructor, so it answers from the fields above. */
    static final class Eater extends Player {
        Eater() {
            super(null, null, 0.0F, null);
        }

        @Override public Level level() { return world; }
        @Override public boolean isSpectator() { return false; }
        @Override public boolean isCreative() { return false; }
        @Override public boolean isUsingItem() { return using; }
        @Override public InteractionHand getUsedItemHand() { return InteractionHand.MAIN_HAND; }
        @Override public ItemStack getItemInHand(InteractionHand h) { return hand; }
        @Override public void setItemInHand(InteractionHand h, ItemStack stack) { hand = stack; }
        @Override protected void triggerItemUseEffects(ItemStack stack, int amount) { done.add("effects " + amount); }

        @Override public ItemStack eat(Level in, ItemStack food, FoodProperties values) {
            done.add("ate " + values.nutrition());
            food.shrink(1);
            return food;
        }

        @Override public void stopUsingItem() {
            using = false;
            done.add("stopped");
        }

        @Override public void releaseUsingItem() {
            using = false;
            done.add("let go");
        }
    }

    static final class Machine1122 extends legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer {
        Machine1122() {
            super(null, null);
        }

        @Override public boolean isSpectator() { return false; }
        @Override public boolean isCreative() { return false; }

        void finish() { onItemUseFinish(); }
        void crumbs(legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack) { updateItemUse(stack, 5); }
    }

    static final class Machine1710 extends legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer {
        Machine1710() {
            super(null, null);
        }

        void finish() { onItemUseFinish(); }
    }

    @BeforeAll
    static void boot() throws ReflectiveOperationException {
        GameForTests.boot();
        world = BlocksLevel.of(Map.of());
    }

    Eater eater;

    @BeforeEach
    void takesAnApple() throws ReflectiveOperationException {
        hand = new ItemStack(Items.APPLE, 3);
        using = true;
        done = new ArrayList<>();
        eater = Allocated.of(Eater.class);
        ItemUse.using(eater, hand);
        assertSame(hand, eater.getUseItem());
    }

    @Test
    void aMachinesPlayerOf1122Eats() throws ReflectiveOperationException {
        var machine = Allocated.of(Machine1122.class);
        Allocated.set(machine, legacyconnector.v1_12_2.net.minecraft.entity.Entity.class, "mcc$entity", eater);
        machine.finish();
        assertEquals(List.of("effects 16", "ate 4", "stopped"), done);
        assertEquals(2, hand.getCount());
        machine.finish();
        assertEquals(3, done.size(), "nothing is in use any more");
    }

    @Test
    void aMachinesPlayerOf1710Eats() throws ReflectiveOperationException {
        var machine = Allocated.of(Machine1710.class);
        Allocated.set(machine, legacyconnector.v1_7_10.net.minecraft.entity.Entity.class, "mcc$entity", eater);
        machine.finish();
        assertEquals(List.of("effects 16", "ate 4", "stopped"), done);
        assertEquals(2, hand.getCount());
    }

    @Test
    void anEqualStackInTheHandIsEatenToo() {
        hand = hand.copy();
        ItemUse.complete(eater);
        assertTrue(done.contains("ate 4"), done.toString());
        assertEquals(2, hand.getCount());
    }

    @Test
    void anotherItemInTheHandIsNot() {
        hand = new ItemStack(Items.STONE);
        ItemUse.complete(eater);
        assertEquals(List.of("let go"), done);
    }

    @Test
    void oneTickEndsAUseWhoseTimeIsUp() throws ReflectiveOperationException {
        Allocated.set(eater, net.minecraft.world.entity.LivingEntity.class, "useItemRemaining", 1);
        ItemUse.step(eater);
        assertTrue(done.contains("ate 4"), done.toString());
    }
}
