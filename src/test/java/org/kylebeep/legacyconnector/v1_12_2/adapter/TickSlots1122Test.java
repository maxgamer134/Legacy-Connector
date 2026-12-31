package org.kylebeep.legacyconnector.v1_12_2.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** {@code Item.onUpdate} is told 1.12.2's slot numbers: armour 0 to 3 and offhand 0, each counted in its own list. */
class TickSlots1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
    }

    @Test
    void armourAndOffhandCountFromNought() throws ReflectiveOperationException {
        List<String> told = new ArrayList<>();
        var item = new Item() {
            @Override
            public void onUpdate(ItemStack stack, World world, Entity entity, int slot, boolean selected) {
                told.add(slot + " " + selected);
            }
        };
        var level = BlocksLevel.of(Map.of());
        var player = AServerPlayer.source(level);
        player.getInventory().selected = 0;
        var callbacks = new ItemCallbacks1122(item);
        for (int slot : new int[] {0, 5, 36, 38, 39, 40}) {
            var stack = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STICK);
            player.getInventory().setItem(slot, stack);
            callbacks.update(stack, level, player, slot, slot == 0);
        }
        assertEquals(List.of("0 true", "5 false", "0 true", "2 false", "3 false", "0 true"), told);

        // 1.8.9 had no offhand and ticked the main inventory only (InventoryPlayer.decrementAnimations)
        told.clear();
        callbacks.mainSlotsOnly = true;
        for (int slot : new int[] {0, 5, 36, 38, 39, 40}) callbacks.update(player.getInventory().getItem(slot), level, player, slot, slot == 0);
        assertEquals(List.of("0 true", "5 false"), told);
    }
}
