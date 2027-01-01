package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityFurnace;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A coremod's hook first in TileEntityFurnace.isItemFuel: the method returns what the patched one did, in the old furnace and for the game's own. */
class CoremodFurnaceFuelTest {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    public static boolean isDiamond(ItemStack stack) {
        return stack != null && stack.getItem() == Items.diamond;
    }

    public static boolean isDiamond1122(legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack) {
        return stack.getItem() == legacyconnector.v1_12_2.net.minecraft.init.Items.DIAMOND;
    }

    private static AutoCloseable hook(String answer) throws Exception {
        return BiomeAmounts1710.hook(CoremodSitesHeads.FUEL, CoremodFurnaceFuelTest.class.getMethod("isDiamond", ItemStack.class),
                "(Lnet/minecraft/item/ItemStack;)Z", answer.isEmpty() ? "" : CoremodSites.ANSWERS + answer);
    }

    private static boolean fuel(legacyconnector.v1_7_10.net.minecraft.item.Item item) {
        return TileEntityFurnace.isItemFuel(new ItemStack(item));
    }

    @Test
    void returnTrueWhenTheHookSaysSo() throws Exception {
        assertFalse(fuel(Items.diamond));
        try (var hooked = hook("true:1")) {
            assertTrue(fuel(Items.diamond));
            assertTrue(fuel(Items.coal), "the method went on");
            assertFalse(fuel(Items.apple));
            assertTrue(new TileEntityFurnace().isItemValidForSlot(1, new ItemStack(Items.diamond)));
            assertEquals(Boolean.TRUE, CoremodSitesHeads.isFuel(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND)));
            assertNull(CoremodSitesHeads.isFuel(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COAL)));
            assertEquals(0, TileEntityFurnace.getItemBurnTime(new ItemStack(Items.diamond)), "as in 1.7.10 the burn time is not asked of the hook");
        }
        assertFalse(fuel(Items.diamond));
    }

    @Test
    void theOtherWaysToReturn() throws Exception {
        try (var hooked = hook("false:0")) {
            assertFalse(fuel(Items.coal));
            assertFalse(fuel(Items.diamond), "the method went on");
        }
        try (var hooked = hook("true:0")) {
            assertFalse(fuel(Items.diamond));
            assertTrue(fuel(Items.coal));
        }
        try (var hooked = hook("itself")) {
            assertTrue(fuel(Items.diamond));
            assertFalse(fuel(Items.coal));
        }
        try (var hooked = hook("")) {
            assertFalse(fuel(Items.diamond), "what the method returned is not known: nothing changes");
            assertTrue(fuel(Items.coal));
        }
    }

    /** What a shift-click on {@code stack} in the player's inventory leaves in the fuel slot. */
    private static legacyconnector.v1_12_2.net.minecraft.item.Item shiftClicked(legacyconnector.v1_12_2.net.minecraft.item.Item item) {
        var player = new legacyconnector.v1_12_2.net.minecraft.entity.player.InventoryPlayer(null);
        player.setInventorySlotContents(9, new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(item));
        var furnace = new legacyconnector.v1_12_2.net.minecraft.inventory.InventoryBasic("Furnace", false, 3);
        new legacyconnector.v1_12_2.net.minecraft.inventory.ContainerFurnace(player, furnace).transferStackInSlot(null, 3);
        var fuel = furnace.getStackInSlot(1);
        return fuel.isEmpty() ? null : fuel.getItem();
    }

    /** 1.12.2's ContainerFurnace.transferStackInSlot asks TileEntityFurnace.isItemFuel. */
    @Test
    void aShiftClickOf1122AsksToo() throws Exception {
        var diamond = legacyconnector.v1_12_2.net.minecraft.init.Items.DIAMOND;
        assertNull(shiftClicked(diamond));
        try (var hooked = BiomeAmounts1710.hook(CoremodSitesHeads.FUEL_1122,
                CoremodFurnaceFuelTest.class.getMethod("isDiamond1122", legacyconnector.v1_12_2.net.minecraft.item.ItemStack.class),
                "(Lnet/minecraft/item/ItemStack;)Z", CoremodSites.ANSWERS + "true:1")) {
            assertEquals(diamond, shiftClicked(diamond));
        }
    }

    /** As the copy of a mixin's handler answers: null, or the result it set. */
    public static Object[] setFor1122(legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack) {
        var item = stack.getItem();
        return item == legacyconnector.v1_12_2.net.minecraft.init.Items.DIAMOND ? new Object[] {true}
                : item == legacyconnector.v1_12_2.net.minecraft.init.Items.COAL ? new Object[] {false} : null;
    }

    @Test
    void aMixinsHandlerAnswersWithWhatItSet() throws Exception {
        try (var hooked = BiomeAmounts1710.hook(CoremodSitesHeads.FUEL_1122,
                CoremodFurnaceFuelTest.class.getMethod("setFor1122", legacyconnector.v1_12_2.net.minecraft.item.ItemStack.class),
                "(Lnet/minecraft/item/ItemStack;)[Ljava/lang/Object;", "")) {
            assertEquals(Boolean.TRUE, CoremodSitesHeads.isFuel(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND)));
            assertEquals(Boolean.FALSE, CoremodSitesHeads.isFuel(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COAL)));
            assertNull(CoremodSitesHeads.isFuel(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STICK)), "the method goes on");
        }
    }

    @Test
    void of1122() throws Exception {
        var diamond = new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(legacyconnector.v1_12_2.net.minecraft.init.Items.DIAMOND);
        var slot = new legacyconnector.v1_12_2.net.minecraft.inventory.SlotFurnaceFuel(new legacyconnector.v1_12_2.net.minecraft.inventory.InventoryBasic("Box", true, 1), 0, 0, 0);
        assertFalse(slot.isItemValid(diamond));
        try (var hooked = BiomeAmounts1710.hook(CoremodSitesHeads.FUEL_1122,
                CoremodFurnaceFuelTest.class.getMethod("isDiamond1122", legacyconnector.v1_12_2.net.minecraft.item.ItemStack.class),
                "(Lnet/minecraft/item/ItemStack;)Z", CoremodSites.ANSWERS + "true:1")) {
            assertTrue(slot.isItemValid(diamond));
            assertTrue(legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityFurnace.isItemFuel(diamond));
            assertEquals(Boolean.TRUE, CoremodSitesHeads.isFuel(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND)));
        }
    }
}
