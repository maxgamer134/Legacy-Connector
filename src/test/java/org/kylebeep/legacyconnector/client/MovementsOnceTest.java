package org.kylebeep.legacyconnector.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.fml.loading.FMLPaths;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.client.LegacyContainerScreen1122;
import org.kylebeep.legacyconnector.v1_12_2.client.LegacyScreen1122;
import org.kylebeep.legacyconnector.v1_7_10.client.LegacyContainerScreen;
import org.kylebeep.legacyconnector.v1_7_10.client.LegacyHostedScreen;
import org.kylebeep.legacyconnector.v1_7_10.client.LegacyScreen;
import org.kylebeep.legacyconnector.vb1_7_3.client.LegacyB173PlainScreen;

/**
 * One movement of the mouse is one event of an old screen: GuiScreen.handleInput called handleMouseInput once for each Mouse.next(). The game tells a
 * screen of a movement with a button held twice, mouseMoved and then mouseDragged.
 */
class MovementsOnceTest {
    @BeforeAll
    static void boot(@TempDir Path dir) {
        GameForTests.boot();
        if (FMLPaths.GAMEDIR.get() == null) FMLPaths.loadAbsolutePaths(dir);
    }

    private final List<String> calls = new ArrayList<>();

    private final class Old1710 extends legacyconnector.v1_7_10.net.minecraft.client.gui.GuiScreen {
        @Override
        public void handleMouseInput() {
            calls.add("event " + legacyconnector.v1_7_10.org.lwjgl.input.Mouse.getEventButton());
            super.handleMouseInput();
        }

        @Override
        public void mouseClicked(int x, int y, int button) {}

        @Override
        public void mouseClickMove(int x, int y, int button, long time) {
            calls.add("drag " + x + " " + y + " " + button);
        }
    }

    private final class Old1122 extends legacyconnector.v1_12_2.net.minecraft.client.gui.GuiScreen {
        @Override
        public void mouseClicked(int x, int y, int button) {}

        @Override
        public void mouseClickMove(int x, int y, int button, long time) {
            calls.add("drag " + x + " " + y + " " + button);
        }
    }

    private final class OldBeta extends legacyconnector.vb1_7_3.net.minecraft.client.gui.screen.Screen {
        @Override
        public void mouseReleased(int x, int y, int button) {
            calls.add("movedOrUp " + x + " " + y + " " + button);
        }
    }

    /** As MouseHandler does it for one movement with the left button held. */
    private static void drag(Screen host) {
        host.mouseMoved(5, 6);
        try {
            host.mouseDragged(5, 6, 0, 1, 1);
        } catch (NullPointerException e) {
            // the game's part of a container screen made without a game, after the old screen had its call
        }
    }

    @Test
    void aDragIsOneEvent() {
        var old = new Old1710();
        old.mcc$mouseClicked(4, 6, 0);
        calls.clear();
        drag(new LegacyScreen(old));
        assertEquals(List.of("event -1", "drag 5 6 0"), calls);
    }

    @Test
    void aMovementWithoutAButtonIsOneToo() {
        new LegacyScreen(new Old1710()).mouseMoved(5, 6);
        assertEquals(List.of("event -1"), calls);
    }

    @Test
    void in1122() {
        var old = new Old1122();
        old.mcc$mouseClicked(4, 6, 1);
        drag(new LegacyScreen1122(old));
        assertEquals(List.of("drag 5 6 1"), calls);
    }

    private <T> T host(Class<T> type, Object old) throws ReflectiveOperationException {
        T host = Allocated.of(type);
        for (var f : type.getDeclaredFields()) {
            if (!java.lang.reflect.Modifier.isStatic(f.getModifiers()) && f.getName().equals("legacy")) Allocated.set(host, type, "legacy", old);
        }
        return host;
    }

    @Test
    void aScreenWithSlotsOfItsOwnHearsMovementsOfAFreeMouseAndDragsOnce() throws ReflectiveOperationException {
        var old = new Old1710();
        var host = host(LegacyHostedScreen.class, old);
        host.mouseMoved(1, 2);
        assertEquals(List.of("event -1"), calls);
        old.mcc$mouseClicked(4, 6, 0);
        calls.clear();
        drag(host);
        assertEquals(List.of("event -1", "drag 5 6 0"), calls);
    }

    /** Only these screens' mouseMoved may reach the old window. */
    @Test
    void theContainerScreensDragsStayTheGames() throws Exception {
        for (Class<?> type : List.of(LegacyContainerScreen.class, LegacyContainerScreen1122.class)) {
            var node = new org.objectweb.asm.tree.ClassNode();
            try (var in = type.getClassLoader().getResourceAsStream(type.getName().replace('.', '/') + ".class")) {
                new org.objectweb.asm.ClassReader(in).accept(node, 0);
            }
            for (var m : node.methods) {
                boolean moved = m.name.equals("mouseMoved") || m.name.startsWith("lambda$mouseMoved"), dragged = m.name.equals("mouseDragged") || m.name.startsWith("lambda$mouseDragged");
                if (!moved && !dragged) continue;
                for (var insn : m.instructions) {
                    if (insn instanceof org.objectweb.asm.tree.MethodInsnNode call && call.name.startsWith("mcc$mouse")) {
                        calls.add((moved ? "moved " : "dragged ") + call.name);
                    }
                }
            }
        }
        assertEquals(List.of("moved mcc$mouseMoved", "moved mcc$mouseMoved"), calls);
    }

    /** Beta 1.7.3's handleMouseInput: whatever is no press goes to mouseMovedOrUp with the event's button, -1 for a movement. */
    @Test
    void betaHasItsMovements() {
        drag(new LegacyB173PlainScreen(new OldBeta()));
        assertEquals(List.of("movedOrUp 5 6 -1"), calls);
    }
}
