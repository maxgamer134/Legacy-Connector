package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.*;

import java.util.function.Consumer;
import legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.SubscribeEvent;
import legacyconnector.v1_7_10.net.minecraft.client.gui.GuiChat;
import legacyconnector.v1_7_10.net.minecraft.client.gui.GuiScreen;
import legacyconnector.v1_7_10.net.minecraftforge.client.event.GuiOpenEvent;
import legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.event.ScreenEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** GuiOpenEvent for the game's own screens. */
class OpenedScreens1710Test {
    /** The mod's handler. */
    public static final class Handler {
        final Consumer<GuiOpenEvent> code;

        Handler(Consumer<GuiOpenEvent> code) {
            this.code = code;
        }

        @SubscribeEvent
        public void open(GuiOpenEvent e) {
            code.accept(e);
        }
    }

    static final class Other extends Screen {
        Other() {
            super(Component.literal("other"));
        }
    }

    private Handler handler;

    @BeforeAll
    static void boot(@org.junit.jupiter.api.io.TempDir java.nio.file.Path gameDir) {
        GameForTests.boot();
        if (net.neoforged.fml.loading.FMLPaths.GAMEDIR.get() == null) net.neoforged.fml.loading.FMLPaths.loadAbsolutePaths(gameDir);
    }

    @AfterEach
    void drop() {
        if (handler != null) MinecraftForge.EVENT_BUS.unregister(handler);
    }

    private ScreenEvent.Opening open(Screen screen, Consumer<GuiOpenEvent> code) {
        MinecraftForge.EVENT_BUS.register(handler = new Handler(code));
        var e = new ScreenEvent.Opening(null, screen);
        ScreenEvents1710.onOpening(e);
        return e;
    }

    @Test
    void theChatIsAGuiChatWithItsWords() {
        ChatScreen chat = new ChatScreen("/");
        GuiScreen[] seen = new GuiScreen[1];
        var e = open(chat, o -> seen[0] = o.gui);
        assertSame(GuiChat.class, seen[0].getClass(), "handlers compare the class too");
        assertEquals("/", ((GuiChat) seen[0]).mcc$defaultText());
        assertSame(chat, e.getNewScreen(), "left alone");
        assertSame(chat, ModernViews1710.modernOf(seen[0]), "what a mod shows again later");
    }

    /** FMLClientHandler.showInGameModOptions and the button of the main menu opened a GuiModList. */
    @Test
    void theListOfModsIsAGuiModList() throws Exception {
        var back = new Other();
        var list = org.kylebeep.legacyconnector.Allocated.of(net.neoforged.neoforge.client.gui.ModListScreen.class);
        org.kylebeep.legacyconnector.Allocated.set(list, net.neoforged.neoforge.client.gui.ModListScreen.class, "parentScreen", back);
        GuiScreen[] seen = new GuiScreen[1];
        open(list, o -> seen[0] = o.gui);
        assertSame(legacyconnector.v1_7_10.cpw.mods.fml.client.GuiModList.class, seen[0].getClass());
        assertSame(list, ModernViews1710.modernOf(seen[0]));
        var shown = assertInstanceOf(legacyconnector.v1_7_10.cpw.mods.fml.client.GuiModList.class, ModernViews1710.viewOf(list));
        assertSame(list, ModernViews1710.modernOf(shown));
        assertSame(back, ModernViews1710.modernOf(shown.mcc$parent()));
    }

    /** The one old screen with the key list, Reset All and Done is two screens today. */
    @Test
    void bothControlsScreensAreTheOldOne() {
        for (Screen screen : new Screen[] {new net.minecraft.client.gui.screens.options.controls.KeyBindsScreen(null, null),
                new net.minecraft.client.gui.screens.options.controls.ControlsScreen(null, null)}) {
            GuiScreen named = ModernViews1710.opening(screen);
            assertSame(legacyconnector.v1_7_10.net.minecraft.client.gui.GuiControls.class, named.getClass());
            assertSame(screen, ModernViews1710.modernOf(named));
        }
    }

    @Test
    void aHandlerCanKeepItClosed() {
        assertTrue(open(new ChatScreen(""), o -> o.setCanceled(true)).isCanceled());
    }

    @Test
    void anotherScreenTakesItsPlace() {
        GuiScreen own = new GuiScreen() {}; // a mod's class: the game's own are looked up among the running client's screens
        var e = open(new ChatScreen(""), o -> o.gui = own);
        assertSame(own, ((LegacyScreen) e.getNewScreen()).legacy());
    }

    static class OwnOptions extends legacyconnector.v1_7_10.net.minecraft.client.gui.GuiOptions {
        OwnOptions() {
            super(null, null);
        }
    }

    static final class DrawnOptions extends OwnOptions {
        @Override
        public void drawScreen(int mouseX, int mouseY, float partialTicks) {}
    }

    @Test
    void aModsVersionOfAScreenTheLayerDoesNotDrawLeavesTheModernOne() {
        Other modern = new Other();
        var original = new legacyconnector.v1_7_10.net.minecraft.client.gui.GuiOptions(null, null);
        OwnOptions own = new OwnOptions();
        assertTrue(ModernViews1710.dresses(own, original, modern));
        assertSame(modern, ModernViews1710.modernOf(own));
        assertFalse(ModernViews1710.dresses(new DrawnOptions(), original, modern), "it draws itself");
        assertFalse(ModernViews1710.dresses(new GuiScreen(), original, modern));
        ModernViews1710.closed(modern);
    }

    /** The world list without worlds opens world creation from its own init and ends that init last (#816). */
    @Test
    void aLateInitOfAnotherScreenDoesNotTakeThePlaceOfTheOneShown() {
        Other list = new Other(), create = new Other();
        var original = new legacyconnector.v1_7_10.net.minecraft.client.gui.GuiOptions(null, null);
        OwnOptions shown = new OwnOptions();
        assertTrue(ModernViews1710.dresses(shown, original, create));
        var before = ModernViews1710.slot();
        assertTrue(ModernViews1710.dresses(new OwnOptions(), original, list));
        ModernViews1710.lateInit(before, list, create);
        assertEquals(before, ModernViews1710.slot());
        assertSame(shown, ModernViews1710.slot().view());

        assertTrue(ModernViews1710.dresses(new OwnOptions(), original, list));
        ModernViews1710.lateInit(before, list, list);
        assertSame(list, ModernViews1710.slot().screen(), "the screen that is shown keeps its own");
        ModernViews1710.closed(list);
    }

    /** A mod's version that draws around the game's. */
    static class AroundOptions extends OwnOptions {
        final java.util.List<String> drawn = new java.util.ArrayList<>();

        @Override
        public void initGui() {
            super.initGui();
        }

        @Override
        public void drawScreen(int mouseX, int mouseY, float partialTicks) {
            drawn.add("before");
            super.drawScreen(mouseX, mouseY, partialTicks);
            drawn.add("after " + mouseX);
        }
    }

    /** Below one that calls the game's, but does not itself. */
    static final class CoveredOptions extends AroundOptions {
        @Override
        public void initGui() {}

        @Override
        public void drawScreen(int mouseX, int mouseY, float partialTicks) {}
    }

    @Test
    void aModsVersionThatDrawsAroundTheGamesKeepsTheGames() {
        Other modern = new Other();
        var original = new legacyconnector.v1_7_10.net.minecraft.client.gui.GuiOptions(null, null);
        AroundOptions own = new AroundOptions();
        assertTrue(ModernViews1710.dresses(own, original, modern), "the game's buttons stay");
        assertTrue(ModernViews1710.compose(own, () -> own.drawn.add("game"), 7, 8, 0));
        assertEquals(java.util.List.of("before", "game", "after 7"), own.drawn);
        assertFalse(ModernViews1710.drawGame(own), "only while it is drawn");
        assertFalse(ModernViews1710.dresses(new CoveredOptions(), original, modern), "nothing of the game's was drawn");
        ModernViews1710.closed(modern);
    }

    @Test
    void aModsVersionThatFailsLeavesTheGames() {
        AroundOptions fails = new AroundOptions() {
            @Override
            public void drawScreen(int mouseX, int mouseY, float partialTicks) {
                if (mouseX == 1) super.drawScreen(mouseX, mouseY, partialTicks);
                throw new IllegalStateException("test");
            }
        };
        assertFalse(ModernViews1710.compose(fails, () -> {}, 0, 0, 0), "the game still has to draw its screen");
        assertTrue(ModernViews1710.compose(fails, () -> {}, 1, 0, 0), "it is drawn already");
        var fault = new IllegalStateException("the game's");
        assertSame(fault, assertThrows(IllegalStateException.class, () -> ModernViews1710.compose(new AroundOptions(), () -> {
            throw fault;
        }, 0, 0, 0)), "not the mod's fault");
    }

    @Test
    void whetherAModCallsTheGamesOwnIsRead() {
        assertTrue(SuperCalls.made(OwnOptions.class, "initGui", "()V"), "not overridden");
        assertTrue(SuperCalls.made(AroundOptions.class, "initGui", "()V"));
        assertFalse(SuperCalls.made(CoveredOptions.class, "initGui", "()V"));
    }

    @Test
    void aScreen1710HadNotIsAPlainOne() {
        Other other = new Other();
        GuiScreen[] seen = new GuiScreen[1];
        assertSame(other, open(other, o -> seen[0] = o.gui).getNewScreen());
        assertSame(other, ModernViews1710.modernOf(seen[0]));
        assertNull(ModernViews1710.modernOf(new GuiScreen()));
    }
}
