package org.kylebeep.legacyconnector.v1_12_2.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.inventory.ContainerRepair;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;

/** An anvil window a mod opens over the old {@code ContainerRepair}: taking the result uses up what the repair needed, the rest of the material stays. */
class AnvilMaterial1122Test {
    private Player player;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
    }

    private LegacyMenu1122 anvil(ItemStack left, ItemStack right) throws ReflectiveOperationException {
        player = AServerPlayer.source(BlocksLevel.of(Map.of()).withServer().withWorldData());
        player.experienceLevel = 30;
        var legacy = (EntityPlayer) EntityBridge1122.wrap(player);
        var inventory = EntityPlayer.mcc$get$inventory(legacy);
        var menu = new LegacyMenu1122(null, 1, player.getInventory(), new ContainerRepair(inventory, legacy.getEntityWorld(), new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(0, 0, 0), legacy), null);
        menu.getSlot(0).set(left);
        menu.getSlot(1).set(right);
        return menu;
    }

    private static ItemStack worn(Item item, int damage) {
        var stack = new ItemStack(item);
        stack.set(DataComponents.DAMAGE, damage);
        return stack;
    }

    /** A pickaxe of 250 uses with 100 gone: one ingot gives back 62, the second the other 38. */
    @Test
    void theRestOfTheMaterialStays() throws ReflectiveOperationException {
        for (int ingots : new int[] {1, 2, 5, 64}) {
            for (var how : new ClickType[] {ClickType.PICKUP, ClickType.QUICK_MOVE}) {
                String what = ingots + " " + how;
                var menu = anvil(worn(Items.IRON_PICKAXE, 100), new ItemStack(Items.IRON_INGOT, ingots));
                assertEquals(ingots == 1 ? 38 : 0, menu.getSlot(2).getItem().getDamageValue(), what);
                menu.clicked(2, 0, how, player);
                assertEquals(Math.max(0, ingots - 2), menu.getSlot(1).getItem().getCount(), what);
                assertEquals(true, menu.getSlot(0).getItem().isEmpty(), what);
                assertEquals(1, player.getInventory().countItem(Items.IRON_PICKAXE) + menu.getCarried().getCount(), what);
                assertEquals(ingots == 1 ? 29 : 28, player.experienceLevel, what);
            }
        }
    }

    /** ContainerRepair.updateRepairOutput asked Forge's event once a change, with both items and the name typed. */
    @Test
    void theEventHasTheNameAndIsAskedOnce() throws ReflectiveOperationException {
        var asked = new java.util.ArrayList<String>();
        var menu = anvil(worn(Items.IRON_PICKAXE, 100), new ItemStack(Items.IRON_INGOT, 5));
        try (var events = new org.kylebeep.legacyconnector.GameEvents().on(net.neoforged.neoforge.event.AnvilUpdateEvent.class,
                e -> {
                    // Forge asked only with something in the second place, and so does what passes the event on
                    if (!e.getRight().isEmpty()) asked.add(e.getLeft().getCount() + " " + e.getRight().getCount() + " " + e.getName());
                })) {
            ((ContainerRepair) menu.legacy()).updateItemName("Digger");
        }
        assertEquals(java.util.List.of("1 5 Digger"), asked);
    }

    /** What a repair needed is not kept for the next work: a tool on the right is used up. */
    @Test
    void aToolOnTheRightIsUsedUp() throws ReflectiveOperationException {
        var menu = anvil(worn(Items.IRON_PICKAXE, 100), new ItemStack(Items.IRON_INGOT, 5));
        menu.clicked(2, 0, ClickType.QUICK_MOVE, player);
        menu.getSlot(1).set(worn(Items.IRON_PICKAXE, 200));
        menu.getSlot(0).set(worn(Items.IRON_PICKAXE, 200));
        assertEquals(120, menu.getSlot(2).getItem().getDamageValue());
        menu.clicked(2, 0, ClickType.QUICK_MOVE, player);
        assertEquals(true, menu.getSlot(1).getItem().isEmpty());
    }
}
