package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.client.Minecraft;
import legacyconnector.v1_7_10.net.minecraft.client.gui.GuiIngame;
import legacyconnector.v1_7_10.net.minecraftforge.client.GuiIngameForge;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

/** A 1.7.10 mod's own HUD in {@code Minecraft.ingameGUI}: which one is drawn in place of the game's, and what is asked of it in which order. */
class ReplacedHud1710Test {
    private static final String FORGE = "legacyconnector/v1_7_10/net/minecraftforge/client/GuiIngameForge";

    @BeforeAll
    static void boot() {
        org.kylebeep.legacyconnector.GameForTests.boot();
    }

    /** Overrides one part, as a mod that moves the food row does. */
    private static final class FoodHud extends GuiIngameForge {
        FoodHud() {
            super(null);
        }

        @Override
        public void renderFood(int width, int height) {}
    }

    private static final class PlainHud extends GuiIngame {
        PlainHud() {
            super(null);
        }
    }

    @Test
    void aModsHudReplacesTheGamesAndTheGamesOwnDoesNot() {
        assertTrue(ReplacedHud1710.replaces(new FoodHud()), "one overridden part is enough");
        assertTrue(ReplacedHud1710.replaces(new PlainHud()));
        assertFalse(ReplacedHud1710.replaces(null));
        assertFalse(ReplacedHud1710.replaces(new GuiIngame(null)));
        assertFalse(ReplacedHud1710.replaces(new GuiIngameForge(null)));
        assertFalse(ReplacedHud1710.leavesOut(VanillaGuiLayers.HOTBAR), "outside of a mod's HUD every layer is drawn");
        for (var part : org.kylebeep.legacyconnector.core.client.CameraOverlays.Part.values()) assertFalse(ReplacedHud1710.leavesOut(part), part.name());
    }

    /** 1.7.10: a field mods write, holding Forge's HUD (mods cast it). */
    @Test
    void theFieldIsAsInTheOriginal() throws ReflectiveOperationException {
        var field = Minecraft.class.getDeclaredField("ingameGUI");
        assertEquals(java.lang.reflect.Modifier.PUBLIC, field.getModifiers() & (java.lang.reflect.Modifier.PUBLIC | java.lang.reflect.Modifier.FINAL));
        assertEquals(GuiIngame.class, field.getType());
        assertEquals(GuiIngameForge.class, Minecraft.getMinecraft().ingameGUI.getClass());
    }

    private static ClassNode forge() throws java.io.IOException {
        var node = new ClassNode();
        try (var in = GuiIngameForge.class.getClassLoader().getResourceAsStream(FORGE + ".class")) {
            new ClassReader(in).accept(node, 0);
        }
        return node;
    }

    /** The parts GuiIngameForge.renderGameOverlay calls, in the order of its bytecode, each through a call a subclass can take over. */
    @Test
    void thePartsAreAskedInTheOriginalsOrder() throws java.io.IOException {
        List<String> calls = new ArrayList<>();
        for (var m : forge().methods) {
            if (!m.name.equals("mcc$overlay")) continue;
            for (var insn : m.instructions) {
                if (!(insn instanceof MethodInsnNode c) || !c.owner.equals(FORGE)) continue;
                if (c.name.startsWith("render") || c.name.equals("renderScoreboard")) {
                    calls.add(c.name);
                    if (!c.name.equals("renderHelmet")) assertEquals(Opcodes.INVOKEVIRTUAL, c.getOpcode(), c.name); // private in the original
                }
            }
        }
        assertEquals(List.of("renderVignette", "renderHelmet", "renderPortal", "renderCrosshairs", "renderBossHealth", "renderHealth", "renderArmor", "renderFood",
                "renderHealthMount", "renderAir", "renderHotbar", "renderJumpBar", "renderExperience", "renderSleepFade", "renderToolHightlight", "renderHUDText",
                "renderRecordOverlay", "renderScoreboard", "renderChat", "renderPlayerList"), calls);
    }

    /** What a mod's subclass overrides: the names and shapes of the original, none of them final or private. */
    @Test
    void everyPartCanBeOverridden() throws java.io.IOException {
        var open = new java.util.HashSet<String>();
        for (var m : forge().methods) if ((m.access & (Opcodes.ACC_PRIVATE | Opcodes.ACC_FINAL | Opcodes.ACC_STATIC)) == 0) open.add(m.name + m.desc);
        for (String name : new String[] {"renderCrosshairs", "renderArmor", "renderAir", "renderHealth", "renderFood", "renderSleepFade", "renderExperience", "renderJumpBar",
                "renderToolHightlight", "renderHUDText", "renderChat", "renderPlayerList", "renderHealthMount"}) assertTrue(open.contains(name + "(II)V"), name);
        for (String name : new String[] {"renderHotbar", "renderPortal", "renderRecordOverlay"}) assertTrue(open.contains(name + "(IIF)V"), name);
        assertTrue(open.contains("renderBossHealth()V"));
    }
}
