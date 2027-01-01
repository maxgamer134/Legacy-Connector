package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_7_10.net.minecraft.client.entity.EntityPlayerSP;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityFishHook;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemBlock;
import legacyconnector.v1_7_10.net.minecraft.util.MovementInput;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** What 1.7.10's RenderPlayer did and RenderBiped did not, and the sneak key a mod writes. */
class HeldByWhom1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void onlyAPlayerHoldsAnyItemAsABlock() throws Exception {
        var mob = Allocated.of(Zombie.class);
        var player = Allocated.of(LocalPlayer.class);
        Item item = new Item();
        Item block = new ItemBlock(legacyconnector.v1_7_10.net.minecraft.init.Blocks.stone);
        assertTrue(ThirdPersonPose.asBlock(player, item, true));
        assertFalse(ThirdPersonPose.asBlock(mob, item, true), "RenderBiped asks for an ItemBlock first");
        assertTrue(ThirdPersonPose.asBlock(mob, block, true));
        assertFalse(ThirdPersonPose.asBlock(player, item, false));
        assertTrue(ThirdPersonPose.asBlock(null, item, true), "a renderer of a mod that names no holder");
    }

    @Test
    void whoseHookIsOutHoldsAStick() throws Exception {
        var player = Allocated.of(EntityPlayerSP.class);
        var rod = new ItemStack(Items.DIAMOND);
        assertSame(rod, HookStick1710.shown(player, rod));
        EntityPlayer.mcc$set$fishEntity(player, Allocated.of(EntityFishHook.class));
        assertEquals(Items.STICK, HookStick1710.shown(player, rod).getItem());
        assertSame(rod, HookStick1710.held(Allocated.of(LocalPlayer.class), rod), "what is no item of an old mod stays");
        assertSame(rod, HookStick1710.held(Allocated.of(Zombie.class), rod));
    }

    @Test
    void aSneakKeyAModWroteCountsAtOnce() throws Exception {
        var player = Allocated.of(EntityPlayerSP.class);
        var input = new MovementInput();
        Allocated.set(player, EntityPlayerSP.class, "movementInput", input);
        assertFalse(player.isSneaking());
        input.sneak = true;
        assertTrue(player.isSneaking(), "written by a mod since the keys were read");
        Allocated.set(player, EntityPlayerSP.class, "mcc$sneakRead", true);
        assertFalse(player.isSneaking(), "read from the keys: the game's own answer, which is no here");
    }
}
