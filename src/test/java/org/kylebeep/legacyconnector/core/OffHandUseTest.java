package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

class OffHandUseTest {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static ServerPlayer player() throws ReflectiveOperationException {
        ServerPlayer player = Allocated.of(ServerPlayer.class);
        var field = Player.class.getDeclaredField("inventory");
        field.setAccessible(true);
        Inventory inventory = new Inventory(player);
        field.set(player, inventory);
        inventory.setItem(0, new ItemStack(Items.STICK));
        inventory.offhand.set(0, new ItemStack(Items.TORCH));
        return player;
    }

    @Test
    void theOffHandsItemIsInTheSelectedSlotWhileItsCodeRunsAndNoWindowMayOpenThen() throws ReflectiveOperationException {
        ServerPlayer player = player();
        assertFalse(OffHandUse.running(player));
        OffHandUse.run(player, InteractionHand.OFF_HAND, () -> {
            assertTrue(OffHandUse.running(player), "a window asked for now is refused");
            assertEquals(Items.TORCH, player.getInventory().getSelected().getItem());
            return null;
        });
        assertFalse(OffHandUse.running(player), "later windows open");
        assertEquals(Items.STICK, player.getInventory().getSelected().getItem());
        assertEquals(Items.TORCH, player.getInventory().offhand.get(0).getItem());
    }

    @Test
    void theMainHandIsLeftAlone() throws ReflectiveOperationException {
        ServerPlayer player = player();
        OffHandUse.run(player, InteractionHand.MAIN_HAND, () -> {
            assertFalse(OffHandUse.running(player), "the main hand's window opens");
            assertEquals(Items.STICK, player.getInventory().getSelected().getItem());
            return null;
        });
    }
}
