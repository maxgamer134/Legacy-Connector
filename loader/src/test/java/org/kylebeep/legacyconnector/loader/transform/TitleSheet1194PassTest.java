package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.jar.JarOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.loader.LegacyJar;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.kylebeep.legacyconnector.loader.synth.ShimIndex;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** A mod of up to 1.19.4 that draws the game's logo gets the sheet in the layout of its version; 1.20.1's logo and a mod's own picture stay what they are. */
class TitleSheet1194PassTest {
    private static final String LOGO = TitleSheet1194Pass.LOGO, SHEET = TitleSheet1194Pass.SHEET;

    @TempDir
    Path dir;

    /** A title screen with the four ways to name a picture. */
    private static byte[] screen(String location) {
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC, "x/Menu", null, "java/lang/Object", null);
        var m = w.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "pictures", "()V", null, null);
        m.visitCode();
        for (String[] name : new String[][] {{LOGO}, {"minecraft", LOGO}, {"minecraft:" + LOGO}, {"x", LOGO}, {"textures/gui/title/edition.png"}}) {
            m.visitTypeInsn(Opcodes.NEW, location);
            m.visitInsn(Opcodes.DUP);
            for (String part : name) m.visitLdcInsn(part);
            m.visitMethodInsn(Opcodes.INVOKESPECIAL, location, "<init>", "(" + "Ljava/lang/String;".repeat(name.length) + ")V", false);
            m.visitInsn(Opcodes.POP);
        }
        m.visitInsn(Opcodes.RETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();
        w.visitEnd();
        return w.toByteArray();
    }

    private List<Object> translated(LegacyVersion source, String location) throws Exception {
        Path input = dir.resolve(source + "-in.jar"), output = dir.resolve(source + "-out.jar");
        try (var out = new JarOutputStream(Files.newOutputStream(input))) {
            out.putNextEntry(new JarEntry("x/Menu.class"));
            out.write(screen(location));
        }
        LegacyJar legacy = new LegacyJar(input);
        legacy.version = LegacyVersion.V1_20_1;
        legacy.sourceVersion = source;
        Forge1201Transformer t = new Forge1201Transformer(ShimIndex.empty());
        t.useSourceOf(legacy);
        t.transform(legacy, output, Map.of());
        List<Object> names = new ArrayList<>();
        try (var jar = new JarFile(output.toFile()); var in = jar.getInputStream(jar.getEntry("x/Menu.class"))) {
            ClassNode node = new ClassNode();
            new ClassReader(in.readAllBytes()).accept(node, 0);
            MethodNode m = node.methods.stream().filter(x -> x.name.equals("pictures")).findFirst().orElseThrow();
            for (AbstractInsnNode i : m.instructions) if (i instanceof LdcInsnNode c) names.add(c.cst);
        }
        return names;
    }

    private static final List<Object> OLD = List.of(SHEET, "minecraft", SHEET, "minecraft:" + SHEET, "x", LOGO, "textures/gui/title/edition.png");
    private static final List<Object> NOW = List.of(LOGO, "minecraft", LOGO, "minecraft:" + LOGO, "x", LOGO, "textures/gui/title/edition.png");

    @Test
    void olderModsNameTheSheetInTheirLayout() throws Exception {
        assertEquals(OLD, translated(LegacyVersion.V1_16_5, "net/minecraft/util/ResourceLocation"));
        assertEquals(OLD, translated(LegacyVersion.V1_18_2, "net/minecraft/resources/ResourceLocation"));
        assertEquals(OLD, translated(LegacyVersion.V1_19_2, "net/minecraft/resources/ResourceLocation"));
    }

    /** 1.20 made the logo one picture: a 1.20.1 mod draws it as the game does now. */
    @Test
    void aModOf1201KeepsTheGamesLogo() throws Exception {
        assertEquals(NOW, translated(LegacyVersion.V1_20_1, "net/minecraft/resources/ResourceLocation"));
    }
}
