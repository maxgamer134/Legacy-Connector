package org.kylebeep.legacyconnector.v1_7_10.adapter;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;

/** EntityPlayer.isBlocking of 1.7.10: an item is in use and its use action is block, from the first tick on, whoever counts the ticks. */
class HeldUp1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.entities();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    /** The first tick of a use: nothing has counted it down yet, and nothing ever does for a machine's player. */
    private static EntityPlayer using(Item item) throws Exception {
        var player = AServerPlayer.of(BlocksLevel.of(Map.of()).withWorldData().withServer(), GameType.SURVIVAL);
        var stack = new ItemStack(item);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        Allocated.set(player, LivingEntity.class, "useItem", stack);
        Allocated.set(player, LivingEntity.class, "useItemRemaining", 72000);
        var flag = LivingEntity.class.getDeclaredMethod("setLivingEntityFlag", int.class, boolean.class);
        flag.setAccessible(true);
        flag.invoke(player, 1, true);
        return (EntityPlayer) EntityBridge.wrap(player);
    }

    @Test
    void aSwordAndAShieldBlockAtOnce() throws Exception {
        assertTrue(using(Items.IRON_SWORD).isBlocking(), "sword");
        assertTrue(using(Items.SHIELD).isBlocking(), "shield");
    }

    @Test
    void foodAndAnIdleSwordDoNot() throws Exception {
        assertFalse(using(Items.APPLE).isBlocking());
        var idle = AServerPlayer.of(BlocksLevel.of(Map.of()).withWorldData().withServer(), GameType.SURVIVAL);
        idle.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
        assertFalse(((EntityPlayer) EntityBridge.wrap(idle)).isBlocking());
    }
}
