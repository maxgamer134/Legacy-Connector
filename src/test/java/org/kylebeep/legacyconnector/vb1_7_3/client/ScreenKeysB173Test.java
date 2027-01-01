package org.kylebeep.legacyconnector.vb1_7_3.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import legacyconnector.vb1_7_3.net.minecraft.client.gui.screen.ingame.HandledScreen;
import legacyconnector.vb1_7_3.net.minecraft.screen.ScreenHandler;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.neoforged.bus.api.BusBuilder;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.ScreenEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_7_10.client.LegacyKeyPairing;
import org.kylebeep.legacyconnector.vb1_7_3.ContentB173;
import org.kylebeep.legacyconnector.vb1_7_3.HookInputB173;
import org.lwjgl.glfw.GLFW;

/**
 * Beta's screens and the mods' OnTickInGUI had one event for a key and its character. A keypad key without NumLock types nothing: it comes alone, once,
 * and the next character without a key of its own (an input method's) does not get its number.
 */
class ScreenKeysB173Test {
    private static final java.util.function.Consumer<CompoundTag> TO_SERVER = ServerGuiScreenB173.toServer;
    /** Keypad 5 with NumLock, keypad 5 without, a character alone, keypad 5 without and then the left arrow, Backspace, Control and C. */
    private static final List<String> EXPECTED = List.of("76 53", "76 0", "0 233", "76 0", "203 0", "14 8", "46 3");
    private final List<String> calls = new ArrayList<>();

    @BeforeAll
    static void boot(@TempDir Path dir) {
        GameForTests.boot();
        if (FMLPaths.GAMEDIR.get() == null) FMLPaths.loadAbsolutePaths(dir);
    }

    @AfterEach
    void restore() {
        ServerGuiScreenB173.toServer = TO_SERVER;
    }

    private static void play(Screen host, Runnable tick) {
        key(host, GLFW.GLFW_KEY_KP_5, 0);
        host.charTyped('5', 0);
        key(host, GLFW.GLFW_KEY_KP_5, 0);
        tick.run();
        host.charTyped('\u00e9', 0);
        key(host, GLFW.GLFW_KEY_KP_5, 0);
        key(host, GLFW.GLFW_KEY_LEFT, 0);
        key(host, GLFW.GLFW_KEY_BACKSPACE, 0);
        key(host, GLFW.GLFW_KEY_C, GLFW.GLFW_MOD_CONTROL);
        tick.run();
    }

    private static void key(Screen host, int key, int modifiers) {
        try {
            host.keyPressed(key, 0, modifiers);
        } catch (NullPointerException e) {
            // the game's part of a container screen made without a game, after the old screen had its call
        }
    }

    @Test
    void aPlainScreen() {
        var host = new LegacyB173PlainScreen(new legacyconnector.vb1_7_3.net.minecraft.client.gui.screen.Screen() {
            @Override
            public void keyPressed(char c, int code) {
                calls.add(code + " " + (int) c);
            }

            @Override
            public void mcc$tick(java.util.function.Supplier<Object> current) {}
        });
        play(host, host::tick);
        assertEquals(EXPECTED, calls);
    }

    private LegacyB173Screen container() throws ReflectiveOperationException {
        var host = Allocated.of(LegacyB173Screen.class);
        Allocated.set(host, LegacyB173Screen.class, "keys", new LegacyKeyPairing());
        return host;
    }

    @Test
    void aScreenWithSlots() throws ReflectiveOperationException {
        var handler = new ScreenHandler() {
            @Override
            public boolean canUse(legacyconnector.vb1_7_3.net.minecraft.entity.player.PlayerEntity player) {
                return true;
            }
        };
        var host = container();
        Allocated.set(host, LegacyB173Screen.class, "gui", new HandledScreen(handler) {
            @Override
            public void drawBackground(float delta) {}

            @Override
            public void keyPressed(char c, int code) {
                calls.add(code + " " + (int) c);
            }

            @Override
            public void mcc$tick(java.util.function.Supplier<Object> current) {}
        });
        play(host, host::containerTick);
        assertEquals(EXPECTED, calls);
    }

    private void readServer() {
        ServerGuiScreenB173.toServer = tag -> {
            if (tag.getString("action").equals("key")) calls.add(tag.getInt("key") + " " + tag.getInt("character"));
        };
    }

    @Test
    void aScreenOnTheServer() {
        readServer();
        var host = new ServerGuiScreenB173(new CompoundTag());
        play(host, host::tick);
        assertEquals(EXPECTED, calls);
    }

    /** A menu whose screen the client could not make: what is typed reaches the server's screen too, not only the keys that type nothing. */
    @Test
    void aScreenWithSlotsOnTheServer() throws ReflectiveOperationException {
        readServer();
        var host = container();
        var menu = Allocated.of(org.kylebeep.legacyconnector.vb1_7_3.LegacyB173Menu.class);
        Allocated.set(host, net.minecraft.client.gui.screens.inventory.AbstractContainerScreen.class, "menu", menu);
        host.remoteFrame(new CompoundTag());
        play(host, host::containerTick);
        assertEquals(EXPECTED, calls);
    }

    @Test
    void theHookOfAnOpenWindow() {
        var mod = new legacyconnector.vb1_7_3.net.minecraft.src.BaseMod() {
            @Override
            public String Version() {
                return "1";
            }
        };
        ContentB173.setTickHook(mod, true, false, true);
        try {
            var bus = BusBuilder.builder().build();
            ModTicksClientB173.installScreens(bus);
            var window = new Screen(net.minecraft.network.chat.Component.empty()) {};
            ModTicksClientB173.takeInput();
            bus.post(new ScreenEvent.KeyPressed.Pre(window, GLFW.GLFW_KEY_KP_5, 0, 0));
            bus.post(new ScreenEvent.CharacterTyped.Pre(window, '5', 0));
            bus.post(new ScreenEvent.KeyReleased.Pre(window, GLFW.GLFW_KEY_KP_5, 0, 0));
            bus.post(new ScreenEvent.KeyPressed.Pre(window, GLFW.GLFW_KEY_KP_5, 0, 0));
            bus.post(new ScreenEvent.KeyReleased.Pre(window, GLFW.GLFW_KEY_KP_5, 0, 0));
            bus.post(new ScreenEvent.CharacterTyped.Pre(window, '\u00e9', 0));
            assertEquals(List.of(event(76, true, '5'), event(76, false, '\0'), event(76, true, '\0'), event(76, false, '\0'), event(0, true, '\u00e9')),
                    ModTicksClientB173.takeInput());
        } finally {
            ContentB173.setTickHook(mod, false, false, true);
        }
    }

    private static HookInputB173.KeyEvent event(int key, boolean state, char character) {
        return new HookInputB173.KeyEvent(key, state, character, false);
    }
}
