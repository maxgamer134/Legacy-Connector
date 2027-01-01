package org.kylebeep.legacyconnector.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.OptionsList;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.options.MouseSettingsScreen;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.client.gui.screens.options.SkinCustomizationScreen;
import net.minecraft.client.gui.screens.options.SoundOptionsScreen;
import net.minecraft.client.gui.screens.options.controls.ControlsScreen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.event.ScreenEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.RunningGame;
import org.kylebeep.legacyconnector.v1_16_5.migrate.Render1165;

/** A button that a mod for 1.16.5 to 1.20.1 puts into the old grid of an options screen is a row of the list that is there now. */
class InPlaceOptionRowsTest {
    private RunningGame game;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @BeforeEach
    void start() throws ReflectiveOperationException {
        game = new RunningGame();
    }

    @AfterEach
    void stop() throws ReflectiveOperationException {
        game.close();
    }

    private static Button button(String text, int x, int y, int width) {
        return Button.builder(Component.literal(text), b -> {}).bounds(x, y, width, 20).build();
    }

    /** One screen with a row of its own, and what a mod adds to it in the event. */
    private final class Opened {
        final OptionsSubScreen screen;
        final OptionsList list;
        final List<GuiEventListener> standing = new ArrayList<>();
        final ScreenEvent.Init.Post post;

        Opened(OptionsSubScreen screen) {
            this.screen = screen;
            screen.width = 400;
            screen.height = 300;
            list = new OptionsList(game.minecraft, 400, screen);
            list.updateSizeAndPosition(400, 234, 33);
            list.addSmall(button("Music", 0, 0, 150), button("Records", 0, 0, 150));
            screen.children.add(list);
            post = new ScreenEvent.Init.Post(screen, screen.children, standing::add, standing::remove);
        }

        /** The texts of the rows, a row's two apart by a plus. */
        String rows() {
            List<String> out = new ArrayList<>();
            for (var row : list.children()) {
                List<String> texts = new ArrayList<>();
                for (var w : row.children()) texts.add(((AbstractWidget) w).getMessage().getString());
                out.add(String.join("+", texts));
            }
            return String.join(" ", out);
        }

        String standing() {
            List<String> out = new ArrayList<>();
            for (var w : standing) out.add(((AbstractWidget) w).getMessage().getString());
            return String.join(" ", out);
        }
    }

    /** The place of the twelfth button of 1.19.2's sound settings on a screen of 400 by 300. */
    private static Button twelfth(String text) {
        return button(text, 205, 148, 150);
    }

    @Test
    void theSoundSettingsWereAGridUpTo1192() {
        var sound = new Opened(new SoundOptionsScreen(null, null));
        InPlaceOptionRows.addUpTo1192(sound.post, twelfth("Machines"));
        assertEquals("Music+Records Machines", sound.rows());
        assertEquals("", sound.standing());
        var widget1165 = new Opened(new SoundOptionsScreen(null, null));
        Render1165.addListener(widget1165.post, twelfth("Machines"));
        assertEquals("Music+Records Machines", widget1165.rows());
        assertEquals("", widget1165.standing());
    }

    @Test
    void for1201TheyWereAListAlready() {
        var sound = new Opened(new SoundOptionsScreen(null, null));
        InPlaceOptionRows.addUpTo1201(sound.post, twelfth("Over the list"));
        assertEquals("Music+Records", sound.rows());
        assertEquals("Over the list", sound.standing());
    }

    @Test
    void skinAndControlsWereGridsUpTo1201() {
        for (OptionsSubScreen screen : List.of(new SkinCustomizationScreen(null, null), new ControlsScreen(null, null))) {
            var opened = new Opened(screen);
            InPlaceOptionRows.addUpTo1201(opened.post, twelfth("Cape"));
            InPlaceOptionRows.addUpTo1192(opened.post, twelfth("Tail"));
            assertEquals("Music+Records Cape+Tail", opened.rows());
            assertEquals("", opened.standing());
        }
    }

    @Test
    void twoShareARowAndAWideOneHasItsOwn() {
        var sound = new Opened(new SoundOptionsScreen(null, null));
        for (String text : List.of("A", "B", "C")) InPlaceOptionRows.addUpTo1192(sound.post, twelfth(text));
        InPlaceOptionRows.addUpTo1192(sound.post, button("Wide", 45, 172, 310));
        InPlaceOptionRows.addUpTo1192(sound.post, twelfth("D"));
        assertEquals("Music+Records A+B C Wide D", sound.rows());
        // the game's own lone button keeps its row
        var own = new Opened(new SoundOptionsScreen(null, null));
        own.list.addSmall(button("Subtitles", 0, 0, 150), null);
        InPlaceOptionRows.addUpTo1192(own.post, twelfth("A"));
        assertEquals("Music+Records Subtitles A", own.rows());
    }

    /** A mod that listens to the event of both halves adds its button before the list is there and after it. */
    @Test
    void aButtonAddedBeforeAndAfterIsOneRow() {
        var skin = new Opened(new SkinCustomizationScreen(null, null));
        var pre = new ScreenEvent.Init.Pre(skin.screen, skin.screen.children, skin.standing::add, skin.standing::remove);
        var first = twelfth("Patreon");
        InPlaceOptionRows.addUpTo1201(pre, first);
        InPlaceOptionRows.addUpTo1201(pre, button("Beside done", 305, 273, 80));
        assertEquals("Patreon Beside done", skin.standing());
        InPlaceOptionRows.listMade(skin.post);
        assertEquals("Music+Records Patreon", skin.rows());
        assertEquals("Beside done", skin.standing());
        first.setPosition(7, 9); // the list lays its rows out when it draws
        InPlaceOptionRows.addUpTo1201(skin.post, twelfth("Patreon"));
        assertEquals("Music+Records Patreon", skin.rows());
        InPlaceOptionRows.addUpTo1201(skin.post, twelfth("Another"));
        assertEquals("Music+Records Patreon+Another", skin.rows());
        assertSame(first, skin.list.children().get(1).children().get(0), "the one a click reached");
        InPlaceOptionRows.addUpTo1201(skin.post, button("Beside done", 305, 273, 80));
        assertEquals("Beside done Beside done", skin.standing(), "what stays on the screen stays as the mod had it");
    }

    @Test
    void theRestStaysWhereTheModPutIt() {
        var mouse = new Opened(new MouseSettingsScreen(null, null));
        InPlaceOptionRows.addUpTo1192(mouse.post, twelfth("Over the list"));
        assertEquals("Over the list", mouse.standing());
        assertEquals("Music+Records", mouse.rows());

        var sound = new Opened(new SoundOptionsScreen(null, null));
        InPlaceOptionRows.addUpTo1192(sound.post, button("Beside done", 305, 273, 80));
        var hidden = twelfth("Hidden");
        hidden.visible = false;
        InPlaceOptionRows.addUpTo1192(sound.post, hidden);
        InPlaceOptionRows.addUpTo1192(new ScreenEvent.Init.Pre(sound.screen, sound.screen.children, sound.standing::add, sound.standing::remove), twelfth("Early"));
        assertEquals("Beside done Hidden Early", sound.standing());
        assertEquals("Music+Records", sound.rows());
    }
}
