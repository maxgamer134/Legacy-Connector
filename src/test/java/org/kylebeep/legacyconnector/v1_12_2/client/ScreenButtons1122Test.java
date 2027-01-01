package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import legacyconnector.v1_12_2.net.minecraft.client.gui.GuiButton;
import legacyconnector.v1_12_2.net.minecraftforge.client.event.GuiScreenEvent;
import legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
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
import org.kylebeep.legacyconnector.client.LegacyWidgets;
import org.kylebeep.legacyconnector.core.client.LegacyScreenView;

/** A screen's own buttons, as 1.12.2 mods see them, stay that screen's: they never come back as buttons a mod added, in whatever order screens open. */
class ScreenButtons1122Test {
    /** A game screen; it keeps its stand-in as the mixin has every screen do. */
    private static final class Shown extends Screen implements LegacyScreenView {
        private Object view;

        Shown(String... buttons) {
            super(Component.literal("screen"));
            width = 400;
            height = 300;
            for (int i = 0; i < buttons.length; i++) add(button(buttons[i], 20 + 30 * i));
        }

        void add(AbstractWidget w) {
            children.add(w);
            renderables.add(w);
            narratables.add(w);
        }

        void remove(AbstractWidget w) {
            children.remove(w);
            renderables.remove(w);
            narratables.remove(w);
        }

        @Override
        public Object legacyconnector$view() {
            return view;
        }

        @Override
        public void legacyconnector$view(Object view) {
            this.view = view;
        }

        /** The init events of the screen, after its own init. */
        void initEvents() {
            ScreenEvents1122.onInit(new ScreenEvent.Init.Post(this, children, w -> add((AbstractWidget) w), w -> remove((AbstractWidget) w)));
        }

        void frame() {
            ScreenEvents1122.follow(this);
        }

        List<GuiButton> list() {
            return ((legacyconnector.v1_12_2.net.minecraft.client.gui.GuiScreen) view).mcc$buttons();
        }

        /** The texts of the widgets that stand for a mod's buttons. */
        List<String> modButtons() {
            assertEquals(children, renderables);
            return children.stream().filter(c -> c instanceof LegacyWidgets.Added).map(c -> ((GuiButton) ((LegacyWidgets.Added) c).mcc$button()).displayString).toList();
        }

        void press(double x, double y) {
            ScreenEvents1122.onMousePressed(new ScreenEvent.MouseButtonPressed.Pre(this, x, y, 0));
        }
    }

    private static Button button(String text, int y) {
        return Button.builder(Component.literal(text), b -> {}).bounds(100, y, 200, 20).build();
    }

    /** The mod's listener. */
    public static final class Handler {
        Consumer<GuiScreenEvent.InitGuiEvent.Post> init = e -> {};
        final List<String> pressed = new ArrayList<>();

        @SubscribeEvent
        public void init(GuiScreenEvent.InitGuiEvent.Post e) {
            init.accept(e);
        }

        @SubscribeEvent
        public void press(GuiScreenEvent.ActionPerformedEvent.Pre e) {
            pressed.add(e.getButton().displayString);
        }
    }

    private final Handler mod = new Handler();

    @BeforeAll
    static void boot(@org.junit.jupiter.api.io.TempDir java.nio.file.Path gameDir) {
        GameForTests.boot();
        if (net.neoforged.fml.loading.FMLPaths.GAMEDIR.get() == null) net.neoforged.fml.loading.FMLPaths.loadAbsolutePaths(gameDir);
    }

    @BeforeEach
    void listen() {
        MinecraftForge.EVENT_BUS.register(mod);
    }

    @AfterEach
    void drop() {
        MinecraftForge.EVENT_BUS.unregister(mod);
    }

    /** The world list without worlds opens world creation from its own init, so its init events come last (#816). */
    @Test
    void aScreenOpenedFromTheInitOfAnotherKeepsItsButtonsOnce() {
        Shown list = new Shown("Play", "Create"), create = new Shown("Game Mode", "Difficulty");
        create.initEvents();
        list.initEvents();
        create.frame();
        create.frame();
        assertEquals(List.of(), create.modButtons());
        assertEquals(2, create.children().size());
        create.press(150, 25);
        assertEquals(List.of("Game Mode"), mod.pressed);
    }

    /** The game does not set a screen up again when it returns to it (world creation after its game rules). */
    @Test
    void aScreenShownAgainWithoutAnInitKeepsItsButtonsOnce() {
        Shown create = new Shown("Game Mode"), rules = new Shown("Done", "Cancel");
        create.initEvents();
        create.frame();
        rules.initEvents();
        rules.frame();
        create.frame();
        assertEquals(List.of(), create.modButtons());
        assertEquals(List.of(), rules.modButtons());
    }

    @Test
    void whatTheModAddsIsThereOnceInEveryOrder() {
        mod.init = e -> e.getButtonList().add(new GuiButton(77, 0, 0, 50, 20, "Mod"));
        Shown list = new Shown("Play"), create = new Shown("Game Mode");
        create.initEvents();
        list.initEvents();
        create.frame();
        assertEquals(List.of("Mod"), create.modButtons());
        assertEquals(List.of("Mod"), list.modButtons());
        create.list().add(new GuiButton(78, 0, 40, 50, 20, "Late"));
        create.frame();
        assertEquals(List.of("Mod", "Late"), create.modButtons());
        create.list().removeIf(b -> b.id == 77);
        create.frame();
        assertEquals(List.of("Late"), create.modButtons());
    }

    /** A modern screen may take what it draws for a Button (#817); ours is still none of the screen's own. */
    @Test
    void whatTheModAddsIsAButtonAndNotMirrored() {
        mod.init = e -> e.getButtonList().add(new GuiButton(77, 0, 0, 50, 20, "Mod"));
        Shown map = new Shown("Zoom");
        map.initEvents();
        Button added = (Button) map.children().get(1);
        assertFalse(added.keyPressed(257, 0, 0), "1.12.2 pressed no button by key");
        map.initEvents(); // the buttons are placed anew with ours still there
        assertEquals(List.of("Zoom", "Mod"), map.list().stream().map(b -> b.displayString).toList());
    }

    /** A screen that empties its lists makes its widgets anew when it is drawn without any (JourneyMap's map). */
    @Test
    void aScreenThatEmptiedItsListsFillsThemFirst() {
        mod.init = e -> e.getButtonList().add(new GuiButton(77, 0, 0, 50, 20, "Mod"));
        Shown map = new Shown("Zoom");
        AbstractWidget zoom = (AbstractWidget) map.children().get(0);
        map.initEvents();
        for (var w : List.copyOf(map.children())) map.remove((AbstractWidget) w);
        map.frame();
        assertEquals(List.of(), map.children(), "it would keep what it finds");
        map.add(zoom);
        map.frame();
        assertEquals(List.of("Mod"), map.modButtons());
        for (var w : List.copyOf(map.children())) map.remove((AbstractWidget) w);
        map.frame();
        map.frame();
        assertEquals(List.of("Mod"), map.modButtons(), "one that stays empty shows the mod's alone");
    }

    @Test
    void aGameButtonTheModReplacesStaysAway() {
        mod.init = e -> {
            e.getButtonList().removeIf(b -> b.displayString.equals("Game Mode"));
            e.getButtonList().add(new GuiButton(77, 100, 20, 200, 20, "Own Mode"));
        };
        Shown create = new Shown("Game Mode", "Difficulty");
        AbstractWidget mode = (AbstractWidget) create.children().get(0), difficulty = (AbstractWidget) create.children().get(1);
        create.initEvents();
        new Shown("Play").initEvents();
        create.frame();
        assertEquals(List.of("Own Mode"), create.modButtons());
        assertFalse(mode.visible);
        assertTrue(difficulty.visible);
    }

    /** A screen of the game a mod made itself and opened: the mod's object has the buttons of the screen that is shown for it, and its size. */
    @Test
    void theObjectTheModMadeHasTheButtonsShown() throws ReflectiveOperationException {
        var made = new legacyconnector.v1_12_2.net.minecraft.client.gui.GuiScreen() {};
        var twin = ScreenEvents1122.class.getDeclaredMethod("twin", Screen.class, legacyconnector.v1_12_2.net.minecraft.client.gui.GuiScreen.class);
        twin.setAccessible(true);
        Shown options = new Shown("Done");
        twin.invoke(null, options, made);
        options.initEvents();
        assertEquals(List.of("Done"), made.mcc$buttons().stream().map(b -> b.displayString).toList(), "without a listener of the init events");
        assertEquals(400, made.width);
        assertEquals(300, made.height);
        mod.init = e -> e.getButtonList().add(new GuiButton(77, 0, 0, 50, 20, "Mod"));
        options.initEvents();
        assertEquals(List.of("Done", "Mod"), made.mcc$buttons().stream().map(b -> b.displayString).toList());
        made.mcc$buttons().removeIf(b -> b.id == 77);
        options.frame();
        assertEquals(List.of(), options.modButtons(), "it is the one list");
    }

    /** World creation takes the widgets of a tab off the screen and puts the next tab's on, without an init. */
    @Test
    void theButtonsOfAnotherTabAreNotPressed() {
        Shown create = new Shown("Game Mode");
        AbstractWidget mode = (AbstractWidget) create.children().get(0), type = button("World Type", 20);
        create.initEvents();
        create.remove(mode);
        create.add(type);
        create.frame();
        assertEquals(List.of(), create.modButtons());
        create.press(150, 25);
        assertEquals(List.of(), mod.pressed, "the button of the hidden tab lies in the same place");
        create.remove(type);
        create.add(mode);
        create.frame();
        assertEquals(List.of(), create.modButtons());
        create.press(150, 25);
        assertEquals(List.of("Game Mode"), mod.pressed);
    }
}
