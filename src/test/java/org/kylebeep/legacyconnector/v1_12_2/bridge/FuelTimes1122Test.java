package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;

import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityFurnace;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.GameRegistry;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.data.TestComponents;

/** Burn times 1.12.2 mods read while they load; the numbers are those of the original's TileEntityFurnace. */
class FuelTimes1122Test {
    @BeforeAll
    static void game() throws Exception {
        GameForTests.boot();
        TestComponents.bindLegacyMeta();
        // one handler for the whole class (a mod cannot take one back): blaze powder, which was no fuel, and rods, which were
        GameRegistry.registerFuelHandler(stack -> {
            Item item = Stacks1122.toModern(stack).getItem();
            return item == Items.BLAZE_POWDER ? 1234 : item == Items.BLAZE_ROD ? 4321 : 0;
        });
    }

    private static int time(Item item) {
        return TileEntityFurnace.getItemBurnTime(Stacks1122.fromModern(new net.minecraft.world.item.ItemStack(item)));
    }

    @Test
    void theUsualFuelsAreThere() {
        assertEquals(1600, time(Items.COAL));
        assertEquals(16000, time(Items.COAL_BLOCK));
        assertEquals(20000, time(Items.LAVA_BUCKET));
        assertEquals(300, time(Items.OAK_PLANKS));
        assertEquals(150, time(Items.OAK_SLAB));
        assertEquals(100, time(Items.WHITE_WOOL));
        assertEquals(67, time(Items.WHITE_CARPET));
        assertEquals(200, time(Items.WOODEN_PICKAXE));
        assertEquals(0, time(Items.IRON_INGOT));
    }

    @Test
    void aHandlerIsAskedBeforeTheTable() {
        assertEquals(1234, time(Items.BLAZE_POWDER));
        assertEquals(4321, time(Items.BLAZE_ROD));
    }

    @Test
    void theOlderFurnacesAskedTheHandlersLast() {
        for (String version : new String[] {"1.8.9", "1.9.4", "1.10.2"}) {
            assertEquals(true, GameRegistry.mcc$askedLast(version, true), version);
            assertEquals(true, GameRegistry.mcc$askedLast(version, false), version);
        }
        assertEquals(true, GameRegistry.mcc$askedLast("1.11.2", true));
        assertEquals(false, GameRegistry.mcc$askedLast("1.11.2", false));
        assertEquals(false, GameRegistry.mcc$askedLast("1.12.2", true));
        assertEquals(false, GameRegistry.mcc$askedLast("", true));
    }

    @Test
    void nothingIsNoFuel() {
        assertEquals(0, TileEntityFurnace.getItemBurnTime(ItemStack.EMPTY));
    }
}
