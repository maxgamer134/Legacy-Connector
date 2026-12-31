package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.inventory.InventoryBasic;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.org.lwjgl.input.Keyboard;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.RunningGame;
import org.kylebeep.legacyconnector.v1_7_10.gui.LegacyMenu;
import org.kylebeep.legacyconnector.v1_7_10.gui.LegacySlot;
import testmod1710.ClickedGui1710;

/** The methods 1.7.10's container window called on itself: for a click a mod plays on it, and while the window was drawn. */
class WindowCalls1710Test {
    private RunningGame game;
    private ClickedGui1710 gui;
    private LegacyMenu menu;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    @BeforeEach
    void open() throws ReflectiveOperationException {
        game = new RunningGame();
        gui = new ClickedGui1710();
        menu = Allocated.of(LegacyMenu.class);
        Allocated.set(menu, LegacyMenu.class, "clientGui", gui);
        var player = Allocated.of(LocalPlayer.class);
        Allocated.set(player, Player.class, "containerMenu", menu);
        Allocated.set(game.minecraft, Minecraft.class, "player", player);
        carry(0);
    }

    @AfterEach
    void close() throws ReflectiveOperationException {
        Keyboard.mcc$forceKey(42, false);
        game.close();
    }

    private void carry(int count) throws ReflectiveOperationException {
        Allocated.set(menu, AbstractContainerMenu.class, "carried",
                count == 0 ? net.minecraft.world.item.ItemStack.EMPTY : new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND, count));
    }

    @Test
    void aPressTheModPlaysClicksTheSlot() {
        gui.press(1, 0);
        gui.release(1, 0);
        gui.press(2, 1);
        gui.release(2, 1);
        assertEquals(List.of("1 0 0", "2 1 0"), gui.sent);
    }

    @Test
    void aCarriedStackIsPutDownOnTheRelease() throws ReflectiveOperationException {
        carry(5);
        gui.press(1, 1);
        assertEquals(List.of(), gui.sent);
        gui.release(1, 1);
        assertEquals(List.of("1 1 0"), gui.sent);
    }

    @Test
    void aDragSpreadsTheCarriedStack() throws ReflectiveOperationException {
        carry(5);
        gui.press(0, 1);
        gui.drag(0, 1);
        gui.drag(2, 1);
        gui.release(2, 1);
        assertEquals(List.of("-999 4 5", "0 5 5", "2 5 5", "-999 6 5"), gui.sent);
    }

    @Test
    void besideTheWindowTheStackIsThrown() throws ReflectiveOperationException {
        carry(5);
        gui.press(10, 0);
        gui.release(10, 0);
        assertEquals(List.of("-999 0 0"), gui.sent);
    }

    @Test
    void withShiftTheStackIsMoved() {
        Keyboard.mcc$forceKey(42, true);
        gui.press(1, 0);
        gui.release(1, 0);
        assertEquals(List.of("1 0 1"), gui.sent);
    }

    /** The hosting screen clicks the slot itself after the window had its event. */
    @Test
    void anEventOfTheHostingScreenIsNotClickedTwice() {
        gui.mcc$clicks.begin();
        gui.press(1, 0);
        assertTrue(gui.mcc$clicks.pressed(false));
        gui.mcc$clicks.begin();
        gui.release(1, 0);
        assertTrue(gui.mcc$clicks.released());
        assertEquals(List.of(), gui.sent);
        gui.press(1, 0);
        assertEquals(List.of("1 0 0"), gui.sent, "after the event");
    }

    @Test
    void thePlayersReleaseEndsAPressTheModNeverLetGo() throws ReflectiveOperationException {
        carry(5);
        gui.press(1, 0);
        gui.mcc$clicks.begin();
        gui.release(1, 0);
        gui.mcc$clicks.released();
        carry(0);
        gui.press(2, 0);
        assertEquals(List.of("2 0 0"), gui.sent);
    }

    @Test
    void aWindowThatIsNotOpenClicksNothing() throws ReflectiveOperationException {
        Allocated.set(menu, LegacyMenu.class, "clientGui", null);
        gui.press(1, 0);
        gui.release(1, 0);
        assertEquals(List.of(), gui.sent);
    }

    private LegacyContainerScreen hosting() throws ReflectiveOperationException {
        var screen = Allocated.of(LegacyContainerScreen.class);
        Allocated.set(screen, LegacyContainerScreen.class, "legacy", gui);
        return screen;
    }

    private static Slot hovered(LegacyContainerScreen screen) throws ReflectiveOperationException {
        var f = AbstractContainerScreen.class.getDeclaredField("hoveredSlot");
        f.setAccessible(true);
        return (Slot) f.get(screen);
    }

    @Test
    void aSlotThatCannotBeHoveredIsDrawnAndClickedButNotLit() throws ReflectiveOperationException {
        var inside = new InventoryBasic("box", false, 1);
        inside.setInventorySlotContents(0, new ItemStack(Items.diamond));
        var dark = new ClickedGui1710.DarkSlot(inside, 0);
        var slot = new LegacySlot(dark);
        assertTrue(slot.isActive());
        assertFalse(slot.isHighlightable());
        var screen = hosting();
        Allocated.set(screen, AbstractContainerScreen.class, "hoveredSlot", slot); // as the game does just before
        screen.renderSlotHighlight(null, slot, 0, 0, 0.0F);
        assertNull(hovered(screen));
        assertEquals(List.of(), gui.drawn);
        dark.dark = false;
        assertTrue(slot.isHighlightable());
    }

    @Test
    void theSlotBehindADarkOneStaysTheHoveredOne() throws ReflectiveOperationException {
        var inside = new InventoryBasic("box", false, 1);
        var dark = new LegacySlot(new ClickedGui1710.DarkSlot(inside, 0));
        var other = new Slot(new net.minecraft.world.SimpleContainer(1), 0, 0, 0);
        var screen = hosting();
        Allocated.set(screen, LegacyContainerScreen.class, "pointed", other);
        Allocated.set(screen, AbstractContainerScreen.class, "hoveredSlot", dark);
        screen.renderSlotHighlight(null, dark, 0, 0, 0.0F);
        assertSame(other, hovered(screen));
    }

    @Test
    void theLightOverASlotIsTheWindowsOwnGradient() {
        gui.mcc$highlight((legacyconnector.v1_7_10.net.minecraft.inventory.Slot) gui.inventorySlots.inventorySlots.get(1));
        assertEquals(List.of("gradient 26 18 42 34 80ffffff"), gui.drawn);
    }

    /** The hosting screen's hooks for the two are the game's own methods. */
    @Test
    void theHostingScreenAsksForTheBackgroundAndTheLight() throws ReflectiveOperationException {
        LegacyContainerScreen.class.getDeclaredMethod("renderTransparentBackground", GuiGraphics.class);
        for (String name : List.of("ownGradient", "ownBackground")) {
            var ask = LegacyContainerScreen.class.getDeclaredMethod(name);
            ask.setAccessible(true);
            assertTrue((boolean) ask.invoke(hosting()), name);
        }
        gui = null;
        var plain = Allocated.of(LegacyContainerScreen.class);
        Allocated.set(plain, LegacyContainerScreen.class, "legacy", new testmod1710.HoverGui1710());
        for (String name : List.of("ownGradient", "ownBackground")) {
            var ask = LegacyContainerScreen.class.getDeclaredMethod(name);
            ask.setAccessible(true);
            assertFalse((boolean) ask.invoke(plain), name);
        }
    }
}
