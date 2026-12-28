package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import legacyconnector.v1_7_10.net.minecraft.client.gui.GuiHopper;
import legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.GuiBeacon;
import legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.GuiChest;
import legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.GuiContainer;
import legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.GuiCrafting;
import legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.GuiFurnace;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.FurnaceMenu;
import net.minecraft.world.inventory.HopperMenu;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** The game's windows as 1.7.10 mods see them: a mod that draws over the slot under the mouse finds it in {@code inventorySlots} from {@code guiLeft} and {@code guiTop}. */
class GameWindows1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static final class Window extends AbstractContainerScreen<AbstractContainerMenu> {
        Window(AbstractContainerMenu menu, int height) {
            super(menu, new Inventory(null), Component.literal("window"));
            this.imageHeight = height;
            this.leftPos = 72;
            this.topPos = 37;
        }

        void point(Slot slot) {
            hoveredSlot = slot;
        }

        @Override
        protected void renderBg(GuiGraphicsExtractor graphics, float partialTick, int mouseX, int mouseY) {
        }
    }

    private static GuiContainer view(Window window) {
        GuiContainer view = ModernViews1710.windowOf(window);
        assertSame(window, ModernViews1710.modernOf(view));
        ModernViews1710.follow(view, window);
        assertEquals(72, view.mcc$guiLeft());
        assertEquals(37, view.mcc$guiTop());
        assertEquals(window.getYSize(), view.mcc$ySize());
        var slots = window.getMenu().slots;
        assertEquals(slots.size(), view.inventorySlots.inventorySlots.size());
        for (int i = 0; i < slots.size(); i++) {
            Slot shown = slots.get(i);
            assertSame(view.inventorySlots.getSlot(i), view.mcc$slotAt(72 + shown.x + 8, 37 + shown.y + 8), "slot " + i);
            assertEquals(shown.getItem().getCount(), view.inventorySlots.getSlot(i).getStack() == null ? 0 : view.inventorySlots.getSlot(i).getStack().mcc$count());
        }
        return view;
    }

    @Test
    void aChest() {
        SimpleContainer chest = new SimpleContainer(27);
        chest.setItem(13, new ItemStack(Items.STICK, 3));
        Window window = new Window(ChestMenu.threeRows(7, new Inventory(null), chest), 168);
        GuiContainer view = assertInstanceOf(GuiChest.class, view(window));
        assertNull(view.mcc$hovered.get());
        window.point(window.getMenu().slots.get(13));
        assertEquals(3, view.mcc$hovered.get().getStack().mcc$count());
    }

    @Test
    void aFurnace() {
        SimpleContainer furnace = new SimpleContainer(3);
        furnace.setItem(1, new ItemStack(Items.COAL, 5));
        var inventory = new Inventory(net.minecraft.world.entity.player.Player.class.cast(someone()));
        assertInstanceOf(GuiFurnace.class, view(new Window(new FurnaceMenu(2, inventory, furnace, new SimpleContainerData(4)), 166)));
    }

    /** A player object without a world: the furnace's menu asks its player for one. */
    private static Object someone() {
        try {
            var f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
            f.setAccessible(true);
            return ((sun.misc.Unsafe) f.get(null)).allocateInstance(net.minecraft.server.level.ServerPlayer.class);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    @Test
    void theOthers() {
        assertInstanceOf(GuiCrafting.class, view(new Window(new CraftingMenu(1, new Inventory(null)), 166)));
        assertInstanceOf(GuiHopper.class, view(new Window(new HopperMenu(5, new Inventory(null)), 133)));
        assertInstanceOf(GuiBeacon.class, view(new Window(new net.minecraft.world.inventory.BeaconMenu(6, new Inventory(null)), 219)));
    }
}
