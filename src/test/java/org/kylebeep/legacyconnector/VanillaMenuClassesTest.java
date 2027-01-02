package org.kylebeep.legacyconnector;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Each window of the game is, to legacy mods, the class their version had for it. Classes only: the views themselves need a running client. */
class VanillaMenuClassesTest {
    private static final String GUI = "org.kylebeep.legacyconnector.v1_7_10.gui.";
    private static final String V17 = "legacyconnector.v1_7_10.net.minecraft.";
    private static final String V112 = "legacyconnector.v1_12_2.net.minecraft.";

    private static Class<?> load(String name) throws ClassNotFoundException {
        return Class.forName(name, false, VanillaMenuClassesTest.class.getClassLoader());
    }

    private static void is(String view, String legacy) throws ClassNotFoundException {
        assertTrue(load(legacy).isAssignableFrom(load(view)), view + " is no " + legacy);
    }

    @Test
    void theCreativeMenuIsRecognisedByItsRealName() throws ClassNotFoundException {
        String name = load("net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen$ItemPickerMenu").getName();
        assertTrue(name.endsWith("CreativeModeInventoryScreen$ItemPickerMenu"), name);
    }

    @Test
    void theCreativeMenuIsTheCreativeContainer() throws ClassNotFoundException {
        is(GUI + "CreativeContainer1710", V17 + "client.gui.inventory.ContainerCreative");
        is(GUI + "CreativeContainer1710", V17 + "client.gui.inventory.GuiContainerCreative$ContainerCreative");
        is("org.kylebeep.legacyconnector.v1_12_2.gui.ModernCreativeContainer1122", V112 + "client.gui.inventory.GuiContainerCreative$ContainerCreative");
    }

    @Test
    void theHorseWindowHasItsScreen() throws ClassNotFoundException {
        is("org.kylebeep.legacyconnector.v1_7_10.client.ModernViews1710$Horse", V17 + "client.gui.inventory.GuiScreenHorseInventory");
    }

    /** Every typed 1.7.10 view is the container class it stands for. */
    @Test
    void theOtherWindowsKeepTheirContainers() throws ClassNotFoundException {
        String[][] views = {{"Inventory", "ContainerPlayer"}, {"Chest", "ContainerChest"}, {"Workbench", "ContainerWorkbench"}, {"Furnace", "ContainerFurnace"},
                {"Dispenser", "ContainerDispenser"}, {"Brewing", "ContainerBrewingStand"}, {"Enchantment", "ContainerEnchantment"}, {"Repair", "ContainerRepair"},
                {"Trading", "ContainerMerchant"}, {"Beacon", "ContainerBeacon"}, {"Hopper", "ContainerHopper"}, {"Horse", "ContainerHorseInventory"}};
        for (String[] v : views) is(GUI + "ModernContainers1710$" + v[0], V17 + "inventory." + v[1]);
        assertEquals(12, views.length);
    }
}
