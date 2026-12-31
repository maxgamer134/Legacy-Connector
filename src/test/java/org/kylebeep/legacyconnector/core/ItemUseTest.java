package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.Map;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;

class ItemUseTest {
    @BeforeAll
    static void boot() throws Exception {
        org.kylebeep.legacyconnector.GameForTests.living();
    }

    @Test
    void theModsLengthCounts() throws Exception {
        LivingEntity eater = EntityType.COW.create(BlocksLevel.of(Map.of()).withWorldData());
        ItemStack apple = new ItemStack(Items.APPLE);
        eater.setItemInHand(InteractionHand.MAIN_HAND, apple);
        ItemUse.start(eater, InteractionHand.MAIN_HAND, 0);
        assertFalse(eater.isUsingItem());
        ItemUse.start(eater, InteractionHand.MAIN_HAND, 500);
        assertEquals(500, eater.getUseItemRemainingTicks());
        ItemUse.start(eater, InteractionHand.MAIN_HAND, 9);
        assertEquals(500, eater.getUseItemRemainingTicks());
        ItemStack bread = new ItemStack(Items.BREAD);
        eater.setItemInHand(InteractionHand.OFF_HAND, bread);
        ItemUse.start(eater, InteractionHand.OFF_HAND, 32);
        assertSame(bread, eater.getUseItem());
        assertEquals(32, eater.getUseItemRemainingTicks());
    }

    /** A cow whose use is announced as the game announces it, to the layer and then to a mod that sets 10. */
    static class Announced extends net.minecraft.world.entity.animal.Cow {
        int told;

        Announced(net.minecraft.world.level.Level level) {
            super(EntityType.COW, level);
        }

        @Override
        public void startUsingItem(InteractionHand hand) {
            ItemStack stack = getItemInHand(hand);
            var event = new net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent.Start(this, stack, hand, stack.getUseDuration(this));
            ItemUse.modsLength(event);
            told = event.getDuration();
            setLivingEntityFlag(1, true);
            useItem = stack;
            useItemRemaining = 10;
        }
    }

    @Test
    void aHandlersAnswerCounts() throws Exception {
        var eater = new Announced(BlocksLevel.of(Map.of()).withWorldData());
        eater.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.SHIELD));
        ItemUse.start(eater, InteractionHand.MAIN_HAND, 20);
        assertEquals(20, eater.told);
        assertEquals(10, eater.getUseItemRemainingTicks());
    }
}
