package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityHopper;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.data.TestComponents;
import testmod1122.HandlerAndInventory;

/** {@code TileEntityHopper.pullItems} of 1.12.2: with no inventory above it takes the dropped items there. */
class HopperPickup1122Test {
    @BeforeAll
    static void game() {
        GameForTests.living();
        TestComponents.bindLegacyMeta();
    }

    /** A mod's hopper with free space above. */
    private static HandlerAndInventory.Hopper in(BlocksLevel level) {
        var hopper = new HandlerAndInventory.Hopper();
        hopper.setWorld(WorldBridge1122.wrap(level));
        hopper.setPos(new BlockPos(1, 64, 1));
        return hopper;
    }

    private static ItemEntity drop(BlocksLevel level, double x, double y, double z, int count) {
        var item = new ItemEntity(level, x, y, z, new ItemStack(Items.BREAD, count));
        level.added.add(item);
        return item;
    }

    @Test
    void whatLiesAboveIsTakenAndWhatLiesBesideIsNot() throws ReflectiveOperationException {
        var level = BlocksLevel.of(new HashMap<>(Map.of())).withWorldData().withServer();
        var hopper = in(level);
        assertFalse(TileEntityHopper.pullItems(hopper), "nothing there");
        var beside = drop(level, 4.5, 65.0, 1.5, 7);
        assertFalse(TileEntityHopper.pullItems(hopper));
        var above = drop(level, 1.5, 65.0, 1.5, 3);
        assertTrue(TileEntityHopper.pullItems(hopper));
        assertEquals(3, hopper.getStackInSlot(0).getCount());
        assertTrue(above.isRemoved());
        assertFalse(beside.isRemoved());
    }

    @Test
    void whatDoesNotFitStaysOnTheGround() throws ReflectiveOperationException {
        var level = BlocksLevel.of(new HashMap<>(Map.of())).withWorldData().withServer();
        var hopper = in(level);
        for (int i = 0; i < hopper.getSizeInventory(); i++) hopper.setInventorySlotContents(i, Stacks1122.fromModern(new ItemStack(i == 0 ? Items.BREAD : Items.STICK, i == 0 ? 62 : 64)));
        var above = drop(level, 1.5, 65.0, 1.5, 5);
        assertFalse(TileEntityHopper.pullItems(hopper));
        assertEquals(64, hopper.getStackInSlot(0).getCount());
        assertFalse(above.isRemoved());
        assertEquals(3, above.getItem().getCount());
    }
}
