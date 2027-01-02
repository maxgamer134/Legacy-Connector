package org.kylebeep.legacyconnector.loader.resource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/** Sheets whose names are put together around a number, and pictures a jar drew into free places of the game's own sheets (#937). */
class NumberedSheetsTest {
    private static byte[] sheet(int tile) throws IOException {
        BufferedImage image = new BufferedImage(256, 256, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) image.setRGB(tile % 16 * 16 + x, tile / 16 * 16 + y, 0xFF336699);
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, "png", out);
        return out.toByteArray();
    }

    private static ClassNode with(MethodNode method) {
        ClassNode node = new ClassNode();
        node.name = "mod/Thing";
        node.superName = "java/lang/Object";
        node.methods.add(method);
        return node;
    }

    private static ClassNode handedToTheRuntime() {
        return handedToTheRuntime("/gui/items");
    }

    private static ClassNode handedToTheRuntime(String name) {
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, "getTextureFile", "()Ljava/lang/String;", null, null);
        m.instructions.add(new LdcInsnNode(name));
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "mod/Thing", "number", "()I", false));
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "org/kylebeep/legacyconnector/v1_6_4/bridge/EditedMembers", "sheetFile", "(Ljava/lang/String;I)Ljava/lang/String;", false));
        m.instructions.add(new InsnNode(Opcodes.ARETURN));
        return with(m);
    }

    private static ClassNode putTogether() {
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, "file", "(I)Ljava/lang/String;", null, null);
        m.instructions.add(new TypeInsnNode(Opcodes.NEW, "java/lang/StringBuilder"));
        m.instructions.add(new InsnNode(Opcodes.DUP));
        m.instructions.add(new LdcInsnNode("/terrain"));
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, "java/lang/StringBuilder", "<init>", "(Ljava/lang/String;)V", false));
        m.instructions.add(new VarInsnNode(Opcodes.ILOAD, 1));
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "java/lang/StringBuilder", "append", "(I)Ljava/lang/StringBuilder;", false));
        m.instructions.add(new LdcInsnNode(".png"));
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "java/lang/StringBuilder", "append", "(Ljava/lang/String;)Ljava/lang/StringBuilder;", false));
        return with(m);
    }

    @Test
    void everyNumberOfTheNameIsCut() throws IOException {
        Map<String, byte[]> other = new LinkedHashMap<>();
        for (String name : new String[] {"gui/items1.png", "gui/items12.png", "terrain2.png", "gui/items_old.png", "terrain.png"}) other.put(name, sheet(3));
        ByteArrayOutputStream frame = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB), "png", frame);
        other.put("terrain7.png", frame.toByteArray());
        SheetCutter cutter = new SheetCutter();
        cutter.scan(List.of(handedToTheRuntime(), putTogether()));
        assertTrue(cutter.found());
        var out = cutter.cut(other).keySet();
        String at = "assets/legacy147/textures/blocks/";
        assertTrue(out.containsAll(List.of(at + "gui_items1_png/3.png", at + "gui_items12_png/3.png", at + "terrain2_png/3.png")), out.toString());
        assertTrue(out.stream().noneMatch(n -> n.contains("items_old") || n.contains("terrain_png") || n.contains("terrain7")), out.toString());
    }

    /** PonySocks for 1.4.7 hands over the full path of a picture: the mod was not translated at all. */
    @Test
    void aWholeFileNameIsNoPrefixOfItself() throws IOException {
        SheetCutter cutter = new SheetCutter();
        cutter.scan(List.of(handedToTheRuntime("/gui/thing.png"), handedToTheRuntime("/gui/thin")));
        cutter.cut(new LinkedHashMap<>(Map.of("gui/thing.png", sheet(3), "gui/thin.png", sheet(3))));
    }

    @Test
    void aFolderOrTheRootIsNoSheetNameAndCaseDoesNotCount() throws IOException {
        SheetCutter cutter = new SheetCutter();
        cutter.scan(List.of(handedToTheRuntime("/"), handedToTheRuntime("/Anim/"), handedToTheRuntime(""), handedToTheRuntime("/Gui/Items")));
        var out = cutter.cut(new LinkedHashMap<>(Map.of("1.png", sheet(3), "anim/2.png", sheet(3), "gui/ITEMS4.png", sheet(3)))).keySet();
        assertEquals(Set.of("assets/legacy147/textures/blocks/gui_items4_png/3.png"), out);
    }

    @Test
    void aPictureInAFreePlaceOfTheGamesSheetIsCut() throws IOException {
        // place 193 of the items sheet was empty in every version of the game; the table of originals calls it the leather overlay all the same
        var out = OldGameTextures.replacements(new LinkedHashMap<>(Map.of("gui/items.png", sheet(193))), new ArrayList<>());
        assertEquals(Set.of("assets/legacy147/textures/blocks/gui_items_png/193.png"), out.keySet());
        assertEquals(OldGameTextures.BLANK_TILE, OldGameTextures.hash(new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB)));
    }
}
