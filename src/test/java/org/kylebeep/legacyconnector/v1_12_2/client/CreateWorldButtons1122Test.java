package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.client.gui.GuiButton;
import legacyconnector.v1_12_2.net.minecraft.client.gui.GuiCreateWorld;
import legacyconnector.v1_12_2.net.minecraft.client.resources.I18n;
import legacyconnector.v1_12_2.net.minecraftforge.client.event.GuiScreenEvent;
import legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.event.ScreenEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.client.ButtonPlacement;
import org.kylebeep.legacyconnector.client.LegacyWidgets;
import org.kylebeep.legacyconnector.core.client.LegacyScreenView;

/** A mod's button beside one of GuiCreateWorld's old ones on today's create-world screen with its tabs (#749). */
class CreateWorldButtons1122Test {
    /** Today's create-world screen: two buttons at the bottom, and a tab's controls. */
    private static final class Shown extends Screen implements LegacyScreenView {
        final CycleButton<Integer> mode = CycleButton.<Integer>builder(i -> Component.literal("Survival")).withValues(0, 1).create(95, 74, 210, 20, Component.translatable("selectWorld.gameMode"));
        final CycleButton<Integer> difficulty = CycleButton.<Integer>builder(i -> Component.literal("Easy")).withValues(0, 1).create(95, 102, 210, 20, Component.translatable("options.difficulty"));
        final CycleButton<Boolean> commands = CycleButton.onOffBuilder(true).create(95, 130, 210, 20, Component.translatable("selectWorld.allowCommands.new"));
        final CycleButton<Integer> type = CycleButton.<Integer>builder(i -> Component.literal("Normal")).withValues(0, 1).create(45, 40, 150, 20, Component.translatable("selectWorld.mapType"));
        final Button customize = Button.builder(Component.translatable("selectWorld.customizeType"), b -> {}).bounds(205, 40, 150, 20).build();
        final StringWidget structuresName = new StringWidget(45, 120, 200, 20, Component.translatable("selectWorld.mapFeatures"), null);
        final CycleButton<Boolean> structures = CycleButton.onOffBuilder(true).displayOnlyValue().create(311, 120, 44, 20, Component.empty());
        final Button wide = Button.builder(Component.translatable("selectWorld.gameRules"), b -> {}).bounds(95, 150, 210, 50).build();
        final List<AbstractWidget> game = List.of(mode, difficulty, commands), world = List.of(type, customize, structuresName, structures), more = List.of(wide);
        private Object view;

        @Override
        public Object legacyconnector$view() {
            return view;
        }

        @Override
        public void legacyconnector$view(Object view) {
            this.view = view;
        }

        List<?> list() {
            return ((GuiCreateWorld) view).mcc$buttons();
        }

        Shown() {
            super(Component.literal("create"));
            width = 400;
            height = 240;
            add(Button.builder(Component.translatable("selectWorld.create"), b -> {}).bounds(46, 212, 150, 20).build());
            add(Button.builder(Component.translatable("gui.cancel"), b -> {}).bounds(204, 212, 150, 20).build());
            game.forEach(this::add);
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

        /** As TabManager does. */
        void tab(List<AbstractWidget> from, List<AbstractWidget> to) {
            from.forEach(this::remove);
            to.forEach(this::add);
        }

        void initEvents() {
            ScreenEvents1122.onInit(new ScreenEvent.Init.Post(this, children, w -> add((AbstractWidget) w), w -> remove((AbstractWidget) w)));
        }

        void frame() {
            ScreenEvents1122.follow(this);
        }
    }

    /** Puts its button one row above the one between the pages, and hides it when that one is not "More World Options..." (Parasites). */
    public static final class Mod {
        GuiButton mine;
        final java.util.ArrayList<String> heard = new java.util.ArrayList<>();
        boolean looks = true;

        @SubscribeEvent
        public void init(GuiScreenEvent.InitGuiEvent.Post e) {
            if (e.getGui() instanceof GuiCreateWorld) layout(e.getButtonList());
        }

        @SubscribeEvent
        public void pressed(GuiScreenEvent.ActionPerformedEvent.Post e) {
            heard.add(e.getButton().id + " " + e.getButton().displayString);
            layout(e.getButtonList());
        }

        @SuppressWarnings({"unchecked", "rawtypes"})
        private void layout(List buttons) {
            GuiButton more = null;
            mine = null;
            for (Object o : buttons) {
                GuiButton b = (GuiButton) o;
                if (b.id == 50001) mine = b;
                if (b.displayString.startsWith(I18n.format("selectWorld.moreWorldOptions"))) more = b;
            }
            if (mine == null) buttons.add(mine = new GuiButton(50001, 0, 0, 150, 20, "Options..."));
            mine.visible = mine.enabled = more != null;
            if (more == null) return;
            mine.x = more.x;
            mine.y = more.y - 24;
            mine.width = more.width;
        }
    }

    private final Mod mod = new Mod();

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

    private static Shown opened() throws Exception {
        Shown screen = new Shown();
        screen.legacyconnector$view(new ModernScreens1122.CreateWorldView(screen));
        screen.initEvents();
        screen.frame();
        return screen;
    }

    private static List<String> list(Shown screen) {
        List<String> out = new java.util.ArrayList<>();
        for (Object o : screen.list()) out.add(((GuiButton) o).id + " " + ((GuiButton) o).displayString);
        return out;
    }

    private void free(Shown screen) {
        int[] at = {mod.mine.x, mod.mine.y, mod.mine.width, mod.mine.height};
        for (var child : screen.children()) {
            if (child instanceof AbstractWidget w && !(w instanceof LegacyWidgets.Added)) {
                assertFalse(ButtonPlacement.overlaps(at, new int[] {w.getX(), w.getY(), w.getWidth(), w.getHeight()}), w.getMessage().getString());
            }
        }
        assertTrue(at[0] >= 0 && at[1] >= 0 && at[0] + at[2] <= screen.width && at[1] + at[3] <= screen.height);
    }

    private static boolean shown(Shown screen) {
        return screen.children().stream().anyMatch(c -> c instanceof LegacyWidgets.Added a && a.mcc$shown());
    }

    @Test
    void theOldNineAreThereInTheirOrderWithTheirTexts() throws Exception {
        Shown screen = opened();
        var ids = screen.list().stream().map(o -> ((GuiButton) o).id).toList();
        assertEquals(List.of(0, 1, 2, 3, 4, 7, 5, 6, 8), ids.subList(0, 9));
        String on = Component.translatable("options.on").getString();
        List<String> texts = list(screen);
        assertEquals("3 " + I18n.format("selectWorld.moreWorldOptions"), texts.get(3));
        assertEquals("6 " + I18n.format("selectWorld.allowCommands") + " " + on, texts.get(7));
        screen.tab(screen.game, screen.world);
        screen.frame();
        texts = list(screen);
        assertEquals("3 " + I18n.format("gui.done"), texts.get(3));
        assertEquals("4 " + I18n.format("selectWorld.mapFeatures") + " " + on, texts.get(4));
    }

    @Test
    void aButtonBesideTheOneBetweenThePagesIsSeenOnTheMainPageOnly() throws Exception {
        Shown screen = opened();
        assertTrue(mod.mine.visible);
        assertTrue(shown(screen));
        free(screen);
        GuiButton first = mod.mine;
        screen.tab(screen.game, screen.world);
        screen.frame();
        assertFalse(shown(screen), "the old second page");
        for (var c : screen.children()) if (c instanceof LegacyWidgets.Added) assertFalse(((AbstractWidget) c).visible, "nor as a widget");
        assertEquals(List.of("3 " + I18n.format("gui.done")), mod.heard);
        screen.tab(screen.world, screen.more);
        screen.frame();
        assertFalse(shown(screen));
        assertEquals(1, mod.heard.size(), "one old page: no press");
        screen.tab(screen.more, screen.game);
        screen.frame();
        assertTrue(shown(screen));
        assertSame(first, mod.mine);
        for (var c : screen.children()) if (c instanceof LegacyWidgets.Added) assertTrue(((AbstractWidget) c).visible);
        assertEquals(2, mod.heard.size());
        free(screen);
        for (AbstractWidget w : screen.game) assertTrue(w.visible && w.active);
    }

    /** A button that is no control of today's is not pressed, drawn or in anybody's way: only the mod's own widget was added. */
    @Test
    void whatTodaysScreenLacksAddsNoWidget() throws Exception {
        Shown screen = opened();
        assertEquals(1, screen.children().stream().filter(c -> c instanceof LegacyWidgets.Added).count());
        assertEquals(6, screen.children().size());
    }

    /** Switches buttons off or on in the events, as told. */
    public static final class Switches {
        final java.util.Set<Integer> off = new java.util.HashSet<>();
        boolean each;

        @SubscribeEvent
        public void init(GuiScreenEvent.InitGuiEvent.Post e) {
            set(e.getButtonList());
        }

        @SubscribeEvent
        public void pressed(GuiScreenEvent.ActionPerformedEvent.Post e) {
            if (each) set(e.getButtonList());
        }

        @SuppressWarnings("rawtypes")
        void set(List buttons) {
            for (Object o : buttons) if (off.contains(((GuiButton) o).id)) ((GuiButton) o).enabled = false;
        }
    }

    private interface Told {
        void run(Switches mod) throws Exception;
    }

    private static void switched(Told told, Integer... off) throws Exception {
        Switches mod = new Switches();
        mod.off.addAll(List.of(off));
        MinecraftForge.EVENT_BUS.register(mod);
        try {
            told.run(mod);
        } finally {
            MinecraftForge.EVENT_BUS.unregister(mod);
        }
    }

    private static GuiButton button(Shown screen, int id) {
        for (Object o : screen.list()) if (((GuiButton) o).id == id) return (GuiButton) o;
        throw new AssertionError("no button " + id);
    }

    /** The old page change wrote nothing for these: switched off while the first page is shown, they are off on the second, and after every change of a setting there. */
    @Test
    void whatAModSwitchedOffStaysOffOnTheOtherPage() throws Exception {
        switched(mod -> {
            Shown screen = opened();
            screen.tab(screen.game, screen.world);
            screen.frame();
            assertFalse(screen.structures.active, "structures");
            assertFalse(screen.type.active, "world type");
            assertFalse(screen.customize.active, "customize");
            assertFalse(button(screen, 4).enabled);
            // today's screen writes its controls anew at every change
            screen.structures.active = screen.type.active = screen.customize.active = true;
            screen.frame();
            assertFalse(screen.structures.active || screen.type.active || screen.customize.active);
            screen.tab(screen.world, screen.game);
            screen.frame();
            assertTrue(screen.mode.active && screen.commands.active, "the others are not touched");
            screen.tab(screen.game, screen.world);
            screen.frame();
            assertFalse(screen.structures.active, "the second time too");
        }, 4, 5, 8);
    }

    @Test
    void whatAModSwitchesOnAgainIsOnAgain() throws Exception {
        switched(mod -> {
            Shown screen = opened();
            screen.tab(screen.game, screen.world);
            screen.frame();
            assertFalse(screen.structures.active || screen.type.active);
            button(screen, 4).enabled = true; // in view
            screen.frame();
            assertTrue(screen.structures.active);
            screen.tab(screen.world, screen.game);
            screen.frame();
            button(screen, 5).enabled = true; // out of view
            screen.tab(screen.game, screen.world);
            screen.frame();
            assertTrue(screen.type.active && button(screen, 5).enabled);
        }, 4, 5);
    }

    /** What today's screen itself does not allow stays so, and comes back with it. */
    @Test
    void withoutAModTheButtonSaysWhatTodaysScreenSays() throws Exception {
        Shown screen = opened();
        screen.customize.active = false;
        screen.tab(screen.game, screen.world);
        screen.frame();
        assertFalse(button(screen, 8).enabled || screen.customize.active);
        screen.customize.active = true;
        screen.frame();
        assertTrue(button(screen, 8).enabled && screen.customize.active);
    }

    /** The old screen made new buttons with each size: one a mod leaves alone then is as the screen has it. */
    @Test
    void aNewListStartsWithoutWhatWasSwitchedOff() throws Exception {
        switched(mod -> {
            Shown screen = opened();
            assertFalse(screen.commands.active);
            mod.off.clear();
            screen.initEvents();
            screen.frame();
            assertTrue(screen.commands.active && button(screen, 6).enabled);
        }, 6);
    }

    /** A press of the game mode wrote Allow Cheats and Bonus Chest anew, before the mods heard of it. */
    @Test
    void theGameModesPressWritesItsTwo() throws Exception {
        switched(mod -> {
            Shown screen = opened();
            assertFalse(screen.commands.active);
            press(screen);
            assertTrue(screen.commands.active && button(screen, 6).enabled && button(screen, 7).enabled);
            assertFalse(button(screen, 4).enabled, "not this one");
            mod.each = true;
            press(screen);
            screen.frame();
            assertFalse(screen.commands.active || button(screen, 7).enabled, "what a mod does after the press counts");
        }, 4, 6, 7);
    }

    /** The press as the game does it: today's screen writes Allow Commands itself. */
    private static void press(Shown screen) throws Exception {
        double x = screen.mode.getX() + 5, y = screen.mode.getY() + 5;
        ScreenEvents1122.onMousePressed(new ScreenEvent.MouseButtonPressed.Pre(screen, x, y, 0));
        screen.commands.active = true;
        var held = net.minecraft.client.Minecraft.class.getDeclaredField("instance");
        held.setAccessible(true);
        var before = held.get(null);
        var game = Allocated.of(net.minecraft.client.Minecraft.class);
        game.screen = screen;
        held.set(null, game);
        try {
            var after = ScreenEvents1122.class.getDeclaredMethod("onMousePressedPost", ScreenEvent.MouseButtonPressed.Post.class);
            after.setAccessible(true);
            after.invoke(null, new ScreenEvent.MouseButtonPressed.Post(screen, x, y, 0, true));
        } finally {
            held.set(null, before);
        }
    }

    /** 1.12.2 switched it on again at every page change. */
    @Test
    void theGameModesOwnButtonAtAPageChange() throws Exception {
        switched(mod -> {
            Shown screen = opened();
            assertFalse(screen.mode.active);
            screen.tab(screen.game, screen.world);
            screen.frame();
            screen.tab(screen.world, screen.game);
            screen.frame();
            assertTrue(screen.mode.active);
        }, 2);
    }

    /** Keeps the game mode's button from doing anything, and listens to nothing else. */
    public static final class Presses {
        int heard;

        @SubscribeEvent
        public void pressed(GuiScreenEvent.ActionPerformedEvent.Pre e) {
            if (e.getButton().id != 2) return;
            heard++;
            e.setCanceled(true);
        }
    }

    @Test
    void aModThatOnlyAnswersPressesHearsThem() throws Exception {
        MinecraftForge.EVENT_BUS.unregister(mod);
        Presses presses = new Presses();
        MinecraftForge.EVENT_BUS.register(presses);
        try {
            Shown screen = opened();
            var press = new ScreenEvent.MouseButtonPressed.Pre(screen, screen.mode.getX() + 5, screen.mode.getY() + 5, 0);
            ScreenEvents1122.onMousePressed(press);
            assertEquals(1, presses.heard);
            assertTrue(press.isCanceled());
        } finally {
            MinecraftForge.EVENT_BUS.unregister(presses);
        }
    }
}
