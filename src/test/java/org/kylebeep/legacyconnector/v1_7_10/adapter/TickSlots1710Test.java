package org.kylebeep.legacyconnector.v1_7_10.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** 1.7.10's {@code Item.onUpdate}: the main inventory by its slots, never worn armour, nor the offhand, which 1.7.10 had not. */
class TickSlots1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
    }

    @Test
    void onlyTheMainInventoryTicks() throws ReflectiveOperationException {
        List<String> told = new ArrayList<>();
        var item = new Item() {
            @Override
            public void onUpdate(ItemStack stack, World world, Entity entity, int slot, boolean held) {
                told.add(slot + " " + held);
            }
        };
        var level = BlocksLevel.of(Map.of());
        var player = AServerPlayer.source(level);
        for (int slot : new int[] {0, 5, 36, 39, 40}) {
            var stack = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STICK);
            player.getInventory().setItem(slot, stack);
            ItemCallbacks.inventoryTick(item, stack, level, player, slot, slot == 0);
        }
        assertEquals(List.of("0 true", "5 false"), told);
    }
}
