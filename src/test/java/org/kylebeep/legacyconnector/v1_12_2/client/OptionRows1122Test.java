package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.function.Consumer;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import legacyconnector.v1_12_2.net.minecraft.client.gui.GuiButton;
import legacyconnector.v1_12_2.net.minecraftforge.client.event.GuiScreenEvent;
import legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.OptionsList;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.event.ScreenEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.RunningGame;
import org.kylebeep.legacyconnector.client.LegacyWidgets;

/** The options of a screen are a list that scrolls today: a mod's button in the old grid of them is a row of that list, not a button on top of it. */
class OptionRows1122Test {
    private static final class Options extends OptionsSubScreen implements org.kylebeep.legacyconnector.core.client.LegacyScreenView {
        final OptionsList rows;
        private Object view;

        @Override
        public Object legacyconnector$view() {
            return view;
        }

        @Override
        public void legacyconnector$view(Object view) {
            this.view = view;
        }

        Options(RunningGame game) {
            super(null, null, Component.literal("options"));
            width = 400;
            height = 300;
            rows = new OptionsList(game.minecraft, 400, this);
            rows.updateSizeAndPosition(400, 234, 33);
            rows.addSmall(own("Music"), own("Records"));
            add(rows);
            add(Button.builder(Component.literal("Done"), b -> {}).bounds(100, 273, 200, 20).build());
        }

        private static AbstractWidget own(String text) {
            return Button.builder(Component.literal(text), b -> {}).width(150).build();
        }

        @Override
        protected void addOptions() {
        }

        void add(AbstractWidget w) {
            children.add(w);
            renderables.add(w);
            narratables.add(w);
        }

        void initEvents() {
            ScreenEvents1122.onInit(new ScreenEvent.Init.Post(this, children, w -> add((AbstractWidget) w), w -> children.remove(w)));
        }

        void frame() {
            ScreenEvents1122.follow(this);
        }

        /** The mod's buttons standing on the screen itself. */
        List<String> onTop() {
            return children.stream().filter(c -> c instanceof LegacyWidgets.Added).map(Options::text).toList();
        }

        /** The texts of the rows. */
        List<List<String>> inRows() {
            return rows.children().stream().map(r -> r.children().stream().map(Options::text).toList()).toList();
        }

        private static String text(Object widget) {
            return widget instanceof LegacyWidgets.Added a ? ((GuiButton) a.mcc$button()).displayString : ((AbstractWidget) widget).getMessage().getString();
        }
    }

    /** The mod's listener. */
    public static final class Handler {
        Consumer<List<GuiButton>> init = e -> {};

        @SubscribeEvent
        @SuppressWarnings("unchecked")
        public void init(GuiScreenEvent.InitGuiEvent.Post e) {
            init.accept((List<GuiButton>) (List<?>) e.getButtonList());
        }
    }

    private final Handler mod = new Handler();
    private RunningGame game;

    @BeforeAll
    static void boot(@org.junit.jupiter.api.io.TempDir java.nio.file.Path gameDir) {
        GameForTests.boot();
        if (net.neoforged.fml.loading.FMLPaths.GAMEDIR.get() == null) net.neoforged.fml.loading.FMLPaths.loadAbsolutePaths(gameDir);
    }

    @BeforeEach
    void listen() throws ReflectiveOperationException {
        game = new RunningGame();
        MinecraftForge.EVENT_BUS.register(mod);
    }

    @AfterEach
    void drop() throws ReflectiveOperationException {
        MinecraftForge.EVENT_BUS.unregister(mod);
        game.close();
    }

    @Test
    void aButtonInTheOldGridIsARowBelowTheGames() {
        mod.init = buttons -> buttons.add(new GuiButton(50, 205, 158, 150, 20, "Volume"));
        Options options = new Options(game);
        options.initEvents();
        options.frame();
        options.frame();
        assertEquals(List.of(), options.onTop());
        assertEquals(List.of(List.of("Music", "Records"), List.of("Volume")), options.inRows());
    }

    @Test
    void twoShareARowAndAWideOneHasItsOwn() {
        mod.init = buttons -> {
            buttons.add(new GuiButton(50, 45, 158, 150, 20, "One"));
            buttons.add(new GuiButton(51, 45, 206, 310, 20, "Wide"));
            buttons.add(new GuiButton(52, 205, 158, 150, 20, "Two"));
        };
        Options options = new Options(game);
        options.initEvents();
        assertEquals(List.of(List.of("Music", "Records"), List.of("Wide"), List.of("One", "Two")), options.inRows());
    }

    @Test
    void aButtonBesideTheListStaysWhereTheModPutIt() {
        mod.init = buttons -> buttons.add(new GuiButton(50, 4, 6, 40, 20, "Top"));
        Options options = new Options(game);
        options.initEvents();
        options.frame();
        assertEquals(List.of("Top"), options.onTop());
        assertEquals(1, options.inRows().size());
    }

    /** The old button draws and is pressed by its own coordinates. */
    @Test
    void theButtonGoesWhereItsRowIs() throws ReflectiveOperationException {
        GuiButton volume = new GuiButton(50, 205, 158, 150, 20, "Volume");
        mod.init = buttons -> buttons.add(volume);
        Options options = new Options(game);
        options.initEvents();
        AbstractWidget widget = (AbstractWidget) options.rows.children().get(1).children().get(0);
        widget.setPosition(45, 62);
        volume.visible = false; // placed, not drawn
        var draw = widget.getClass().getDeclaredMethod("renderWidget", GuiGraphics.class, int.class, int.class, float.class);
        draw.setAccessible(true);
        draw.invoke(widget, null, 0, 0, 0F);
        assertEquals(45, volume.x);
        assertEquals(62, volume.y);
        assertEquals(45, widget.getX());
        assertEquals(62, widget.getY());
    }

    /** A mod may add its button from a tick handler, with no init event. */
    @Test
    void aButtonAddedOnceTheScreenIsOpenIsARowToo() {
        List<List<GuiButton>> list = new java.util.ArrayList<>();
        mod.init = list::add;
        Options options = new Options(game);
        options.initEvents();
        options.frame();
        assertEquals(1, options.inRows().size());
        list.get(0).add(new GuiButton(50, 205, 158, 150, 20, "Volume"));
        options.frame();
        options.frame();
        assertEquals(List.of(), options.onTop());
        assertEquals(List.of(List.of("Music", "Records"), List.of("Volume")), options.inRows());
    }

    @Test
    void aButtonTheModTakesOutIsGoneFromItsRow() {
        GuiButton volume = new GuiButton(50, 205, 158, 150, 20, "Volume");
        List<List<GuiButton>> list = new java.util.ArrayList<>();
        mod.init = buttons -> {
            buttons.add(volume);
            list.add(buttons);
        };
        Options options = new Options(game);
        options.initEvents();
        AbstractWidget widget = (AbstractWidget) options.rows.children().get(1).children().get(0);
        options.frame();
        assertTrue(widget.visible);
        list.get(0).remove(volume);
        options.frame();
        assertFalse(widget.visible);
        list.get(0).add(volume);
        options.frame();
        assertTrue(widget.visible);
        assertEquals(List.of(), options.onTop());
    }
}
