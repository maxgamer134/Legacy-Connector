package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.List;
import legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.SubscribeEvent;
import legacyconnector.v1_7_10.net.minecraft.client.gui.GuiButton;
import legacyconnector.v1_7_10.net.minecraft.client.gui.GuiScreen;
import legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.GuiContainer;
import legacyconnector.v1_7_10.net.minecraftforge.client.event.GuiScreenEvent;
import legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.event.ScreenEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.RunningGame;

/** A screen of the game a 1.7.10 mod made itself and opened: the mod's object has what the screen shown for it has, as the two were one. */
class MadeScreens1710Test {
    private static final class Shown extends Screen {
        Shown() {
            super(Component.literal("screen"));
            width = 400;
            height = 300;
            add(Button.builder(Component.literal("Done"), b -> {}).bounds(100, 200, 200, 20).build());
        }

        void add(AbstractWidget w) {
            children.add(w);
            renderables.add(w);
            narratables.add(w);
        }

        void initEvents() {
            ModernViews1710.onInit(new ScreenEvent.Init.Post(this, children, w -> add((AbstractWidget) w), w -> children.remove(w)));
        }
    }

    private static final class Made extends GuiScreen {
        Object font() {
            return fontRendererObj;
        }
    }

    public static final class Handler {
        @SubscribeEvent
        @SuppressWarnings("unchecked")
        public void init(GuiScreenEvent.InitGuiEvent.Post e) {
            e.buttonList.add(new GuiButton(77, 0, 0, 50, 20, "Mod"));
        }
    }

    private RunningGame game;

    @BeforeAll
    static void boot(@org.junit.jupiter.api.io.TempDir java.nio.file.Path gameDir) {
        GameForTests.boot();
        if (net.neoforged.fml.loading.FMLPaths.GAMEDIR.get() == null) net.neoforged.fml.loading.FMLPaths.loadAbsolutePaths(gameDir);
    }

    @BeforeEach
    void start() throws ReflectiveOperationException {
        game = new RunningGame();
    }

    @AfterEach
    void stop() throws ReflectiveOperationException {
        game.close();
    }

    private static List<String> texts(GuiScreen screen) {
        return ((List<?>) screen.mcc$buttons()).stream().map(b -> ((GuiButton) b).displayString).toList();
    }

    @Test
    void theObjectTheModMadeHasTheButtonsShown() {
        var made = new Made();
        var shown = new Shown();
        ModernViews1710.made(shown, made);
        shown.initEvents();
        assertEquals(List.of("Done"), texts(made), "without a listener of the init events");
        assertEquals("400 300", made.width + " " + made.height);
        assertNotNull(made.mc);
        assertSame(ModernViews1710.openView(shown).mcc$buttons(), made.mcc$buttons(), "it is the one list");
        var mod = new Handler();
        MinecraftForge.EVENT_BUS.register(mod);
        try {
            shown.width = 320;
            shown.initEvents();
        } finally {
            MinecraftForge.EVENT_BUS.unregister(mod);
        }
        assertEquals(List.of("Done", "Mod"), texts(made));
        assertEquals(320, made.width);
    }

    private static final class Window extends GuiContainer {
        Window(int x, int y, int left, int top) {
            super(null);
            xSize = x;
            ySize = y;
            guiLeft = left;
            guiTop = top;
        }

        @Override
        public void drawGuiContainerBackgroundLayer(float partial, int mouseX, int mouseY) {
        }

        String place() {
            return xSize + " " + ySize + " " + guiLeft + " " + guiTop;
        }
    }

    @Test
    void aWindowHasItsPlaceToo() {
        var made = new Window(176, 166, 0, 0);
        made.mcc$twinOf(new Window(195, 136, 30, 40));
        assertEquals("195 136 30 40", made.place());
    }
}
