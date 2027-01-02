package org.kylebeep.legacyconnector.loader.resource;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodNode;

class OldGuiLayoutsTest {
    private static final String SMITHING = "assets/minecraft/textures/gui/container/smithing.png";

    private static byte[] png(int width, int height) {
        return java.nio.ByteBuffer.allocate(24).put(new byte[] {(byte) 0x89, 'P', 'N', 'G'}).putInt(16, width).putInt(20, height).array();
    }

    @Test
    void theOldSmithingPictureStopsReplacingTheGames() {
        var files = Map.of(SMITHING, png(256, 256), "assets/minecraft/textures/gui/container/anvil.png", png(256, 256),
                "assets/legendaryswords/textures/item/a.png", png(16, 16));
        var moved = OldGuiLayouts.plan(files, "1.18.2", "legendaryswords");
        assertEquals(Map.of(SMITHING, "assets/minecraft/textures/legacyconnector_old/legendaryswords/gui/container/smithing.png"), moved);
        assertTrue(OldGuiLayouts.plan(files, "1.20.1", "x").isEmpty(), "today's layout stays");
    }

    @Test
    void eachPictureHasItsVersion() {
        var files = Map.of("assets/minecraft/textures/gui/container/inventory.png", png(256, 256),
                "assets/minecraft/textures/gui/container/enchanting_table.png", png(256, 256));
        assertEquals(2, OldGuiLayouts.plan(files, "1.7.10", "x").size());
        assertEquals(2, OldGuiLayouts.plan(files, "b1.7.3", "x").size());
        assertEquals(1, OldGuiLayouts.plan(files, "1.8.9", "x").size());
        assertTrue(OldGuiLayouts.plan(files, "1.12.2", "x").isEmpty());
        String villager = "assets/minecraft/textures/gui/container/villager.png";
        assertEquals(1, OldGuiLayouts.plan(Map.of(villager, png(256, 256)), "1.12.2", "x").size());
        assertTrue(OldGuiLayouts.plan(Map.of(villager, png(512, 256)), "1.12.2", "x").isEmpty());
    }

    @Test
    void theJarsOwnScreensStillFindTheirPicture() {
        var node = new ClassNode();
        var method = new MethodNode(Opcodes.ACC_STATIC, "m", "()V", null, null);
        var bare = new LdcInsnNode("textures/gui/container/smithing.png");
        var spaced = new LdcInsnNode("minecraft:textures/gui/container/Smithing.png");
        var other = new LdcInsnNode("textures/gui/container/anvil.png");
        method.instructions.add(bare);
        method.instructions.add(spaced);
        method.instructions.add(other);
        node.methods.add(method);
        var moved = OldGuiLayouts.plan(Map.of(SMITHING, png(256, 256)), "1.16.5", "Some Mod");
        assertEquals(2, OldGuiLayouts.rewrite(node, moved));
        assertEquals("textures/legacyconnector_old/some_mod/gui/container/smithing.png", bare.cst);
        assertEquals("minecraft:textures/legacyconnector_old/some_mod/gui/container/smithing.png", spaced.cst);
        assertEquals("textures/gui/container/anvil.png", other.cst);
    }
}
