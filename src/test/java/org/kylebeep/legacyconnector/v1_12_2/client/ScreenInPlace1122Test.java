package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.inventory.Container;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.gui.LegacyMenu1122;

/** 1.12.2: the container of the screen that shows gets the id of the window the server opened, whoever chose the screen. */
class ScreenInPlace1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    public static class Own extends Container {
        @Override
        public boolean canInteractWith(EntityPlayer player) {
            return true;
        }
    }

    @Test
    void aHandlersScreenTakesTheWindowOver() throws ReflectiveOperationException {
        for (int id : new int[] {7, 0}) {
            var chest = Allocated.of(ChestMenu.class);
            Allocated.set(chest, AbstractContainerMenu.class, "containerId", id);
            var meant = Allocated.of(ContainerScreen.class);
            Allocated.set(meant, AbstractContainerScreen.class, "menu", chest);
            var player = Allocated.of(ServerPlayer.class);
            player.containerMenu = chest;
            var own = new Own();
            var menu = Allocated.of(ClientMenu1122.class);
            Allocated.set(menu, LegacyMenu1122.class, "legacy", own);
            Allocated.set(menu, ClientMenu1122.class, "owner", player);
            var shown = Allocated.of(LegacyContainerScreen1122.class);
            Allocated.set(shown, AbstractContainerScreen.class, "menu", menu);
            assertSame(shown, ScreenEvents1122.inPlaceOf(meant, shown));
            assertEquals(id, menu.containerId);
            assertEquals(id, own.windowId);
            assertSame(id == 0 ? chest : menu, player.containerMenu, "the clicks of a server's window go to it");
        }
    }

    /** A container that only shows the game's menu, as a mod's GuiMerchant has. */
    public static class Shown extends Own implements org.kylebeep.legacyconnector.v1_12_2.gui.ModernMenuView1122 {
        AbstractContainerMenu modern;

        @Override
        public AbstractContainerMenu mcc$modern() {
            return modern;
        }

        @Override
        public void mcc$sync() {}

        @Override
        public void mcc$tickListeners() {}
    }

    @Test
    void aViewOfTheWindowLeavesItOpen() throws ReflectiveOperationException {
        var chest = Allocated.of(ChestMenu.class);
        Allocated.set(chest, AbstractContainerMenu.class, "containerId", 7);
        var meant = Allocated.of(ContainerScreen.class);
        Allocated.set(meant, AbstractContainerScreen.class, "menu", chest);
        var player = Allocated.of(ServerPlayer.class);
        player.containerMenu = chest;
        var view = new Shown();
        view.modern = chest;
        var menu = Allocated.of(ClientMenu1122.class);
        Allocated.set(menu, LegacyMenu1122.class, "legacy", view);
        Allocated.set(menu, ClientMenu1122.class, "owner", player);
        var shown = Allocated.of(LegacyContainerScreen1122.class);
        Allocated.set(shown, AbstractContainerScreen.class, "menu", menu);
        assertSame(shown, ScreenEvents1122.inPlaceOf(meant, shown));
        assertSame(chest, player.containerMenu);
        view.modern = Allocated.of(ChestMenu.class);
        ScreenEvents1122.inPlaceOf(meant, shown);
        assertSame(menu, player.containerMenu, "another menu's view");
    }
}
