package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.client.gui.inventory.GuiContainer;
import legacyconnector.v1_12_2.net.minecraft.inventory.InventoryBasic;
import legacyconnector.v1_12_2.net.minecraft.inventory.Slot;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.RunningGame;
import org.kylebeep.legacyconnector.v1_12_2.gui.LegacyMenu1122;
import org.kylebeep.legacyconnector.v1_12_2.gui.LegacySlot1122;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;
import testmod1122.LostDefaults1122;

/** What a 1.12.2 screen says about an item is what is drawn, and a click on a slot goes through the screen that takes clicks itself. */
class OwnTooltipAndClicks1122Test {
    /** Notes the tooltips. */
    private static final class Recorder extends GuiGraphics {
        List<String> drawn;

        private Recorder() {
            super(null, null);
        }

        @Override
        public void renderComponentTooltip(Font font, List<Component> lines, int x, int y) {
            drawn.add("lines " + lines.stream().map(Component::getString).toList() + " at " + x + " " + y);
        }

        @Override
        public void renderTooltip(Font font, net.minecraft.world.item.ItemStack stack, int x, int y) {
            drawn.add("stack " + stack.getCount() + " at " + x + " " + y);
        }

        @Override
        public void flush() {}

        @Override
        public void setColor(float red, float green, float blue, float alpha) {}
    }

    /** Notes the clicks sent to the server. */
    private static final class Sent extends MultiPlayerGameMode {
        List<String> clicks;

        private Sent() {
            super(null, null);
        }

        @Override
        public void handleInventoryMouseClick(int window, int slot, int button, ClickType type, Player player) {
            clicks.add(window + ": " + slot + " " + button + " " + type);
        }
    }

    private Object threadBefore;
    private RunningGame game;
    private Recorder gui;
    private Sent sent;

    private static java.lang.reflect.Field renderThread() throws ReflectiveOperationException {
        var field = RenderSystem.class.getDeclaredField("renderThread");
        field.setAccessible(true);
        return field;
    }

    @BeforeEach
    void openAScreen() throws ReflectiveOperationException {
        GameForTests.boot();
        game = new RunningGame();
        sent = Allocated.of(Sent.class);
        sent.clicks = new ArrayList<>();
        Allocated.set(game.minecraft, Minecraft.class, "gameMode", sent);
        var player = Allocated.of(LocalPlayer.class);
        var menu = Allocated.of(LegacyMenu1122.class);
        Allocated.set(menu, AbstractContainerMenu.class, "carried", net.minecraft.world.item.ItemStack.EMPTY);
        Allocated.set(player, Player.class, "containerMenu", menu);
        Allocated.set(game.minecraft, Minecraft.class, "player", player);
        threadBefore = renderThread().get(null);
        renderThread().set(null, Thread.currentThread());
        gui = Allocated.of(Recorder.class);
        Allocated.set(gui, GuiGraphics.class, "pose", new PoseStack());
        gui.drawn = new ArrayList<>();
        RenderContext.beginGui(gui);
    }

    @AfterEach
    void closeIt() throws ReflectiveOperationException {
        renderThread().set(null, threadBefore); // on the render thread the end of a screen talks to the graphics driver
        if (gui != null) RenderContext.end();
        game.close();
    }

    private static ItemStack apples(int count) {
        return org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.fromModern(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.APPLE, count));
    }

    @Test
    void theScreensLinesAreDrawn() throws ReflectiveOperationException {
        Allocated.of(LostDefaults1122.LinedScreen.class).show(apples(3), 10, 20);
        assertEquals(List.of("lines [mine, of 3] at 10 20"), gui.drawn);
    }

    @Test
    void theScreensOwnDrawingIsCalledAndItsSuperDraws() throws ReflectiveOperationException {
        var screen = Allocated.of(LostDefaults1122.FramedScreen.class);
        Allocated.set(screen, LostDefaults1122.FramedScreen.class, "drawn", new ArrayList<String>());
        screen.show(apples(2), 10, 20);
        assertEquals(List.of("[mine, of 2] at 10 20"), screen.drawn);
        assertEquals(List.of("lines [mine, of 2] at 11 20"), gui.drawn);
    }

    @Test
    void aScreenThatSaysNothingLeavesTheTooltipToTheGame() throws ReflectiveOperationException {
        Allocated.of(LostDefaults1122.PlainScreen.class).show(apples(4), 10, 20);
        assertEquals(List.of("stack 4 at 10 20"), gui.drawn);
    }

    private static Slot slot(int number) {
        var inventory = new InventoryBasic("box", false, 9);
        inventory.setInventorySlotContents(5, apples(1));
        var slot = new Slot(inventory, 5, 0, 0);
        slot.slotNumber = number;
        return slot;
    }

    /** The tooltip of the slot under the mouse, which the hosting screen draws for any other window. */
    @Test
    void aWindowsLinesAreDrawnForTheSlotUnderTheMouse() {
        var hovered = slot(5);
        var window = new LostDefaults1122.Window(new LostDefaults1122.Box());
        window.mcc$attach(new GuiContainer.Host() {
            @Override
            public void mcc$renderContainer(int mouseX, int mouseY, float partialTicks) {}

            @Override
            public void mcc$renderTooltip(int mouseX, int mouseY) {
                gui.drawn.add("the game's");
            }

            @Override
            public Slot mcc$hoveredSlot() {
                return hovered;
            }

            @Override
            public AbstractContainerScreen<?> mcc$containerScreen() {
                return null;
            }
        });
        window.hover(7, 8);
        assertEquals(List.of("lines [window] at 7 8"), gui.drawn);
    }

    /** The modern screen that shows the window, made as the game makes it. */
    private LegacyContainerScreen1122 shown(GuiContainer window) throws ReflectiveOperationException {
        window.inventorySlots.windowId = 7;
        var menu = Allocated.of(LegacyMenu1122.class);
        Allocated.set(menu, LegacyMenu1122.class, "clientGui", window);
        Allocated.set(menu, AbstractContainerMenu.class, "containerId", 7);
        var screen = new LegacyContainerScreen1122(menu, Allocated.of(Inventory.class), Component.empty());
        Allocated.set(screen, Screen.class, "minecraft", game.minecraft);
        return screen;
    }

    private static void click(LegacyContainerScreen1122 screen, net.minecraft.world.inventory.Slot slot, int id, int button, ClickType type) throws ReflectiveOperationException {
        // as the mouse and key methods of the game's own screen do
        var clicked = AbstractContainerScreen.class.getDeclaredMethod("slotClicked", net.minecraft.world.inventory.Slot.class, int.class, int.class, ClickType.class);
        clicked.setAccessible(true);
        clicked.invoke(screen, slot, id, button, type);
    }

    private static net.minecraft.world.inventory.Slot modern(int number) {
        var slot = new LegacySlot1122(slot(number));
        slot.index = number;
        return slot;
    }

    @Test
    void aWindowThatTakesTheClicksGetsThemAll() throws ReflectiveOperationException {
        var window = new LostDefaults1122.Window(new LostDefaults1122.Box());
        var screen = shown(window);
        click(screen, modern(5), 5, 0, ClickType.PICKUP);
        click(screen, modern(6), 6, 2, ClickType.SWAP);
        click(screen, null, -999, 0, ClickType.THROW);
        assertEquals(List.of("slot 5 5 0 PICKUP", "slot 6 6 2 SWAP", "none -999 0 THROW"), window.clicks);
        assertEquals(List.of(), sent.clicks, "it kept them");
    }

    @Test
    void whatItPassesOnIsSentOnceAsItSays() throws ReflectiveOperationException {
        var window = new LostDefaults1122.Window(new LostDefaults1122.Box());
        window.passOn = true;
        click(shown(window), modern(5), 5, 0, ClickType.QUICK_MOVE);
        assertEquals(List.of("slot 5 5 0 QUICK_MOVE"), window.clicks);
        assertEquals(List.of("7: 5 1 QUICK_MOVE"), sent.clicks);
    }

    @Test
    void anyOtherWindowsClicksGoToTheGame() throws ReflectiveOperationException {
        click(shown(new LostDefaults1122.PlainWindow(new LostDefaults1122.Box())), modern(5), 5, 0, ClickType.PICKUP);
        assertEquals(List.of("7: 5 0 PICKUP"), sent.clicks);
    }
}
