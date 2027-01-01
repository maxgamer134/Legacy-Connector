package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;

/** A jar mod's copy of the game's WorldProvider ({@code k} in 1.0) with a line for its own dimension: the dimension survives the copy. */
class EditedDimensionsTest {
    private static final Set<String> GAME = Set.of("k", "aau", "ua", "ig");

    private static byte[] type(String name, String of, java.util.function.Consumer<ClassWriter> body) {
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(Opcodes.V1_4, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, name, null, of, null);
        MethodVisitor m = w.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        m.visitCode();
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitMethodInsn(Opcodes.INVOKESPECIAL, of, "<init>", "()V", false);
        m.visitInsn(Opcodes.RETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();
        body.accept(w);
        w.visitEnd();
        return w.toByteArray();
    }

    private static void make(MethodVisitor m, String type) {
        m.visitTypeInsn(Opcodes.NEW, type);
        m.visitInsn(Opcodes.DUP);
        m.visitMethodInsn(Opcodes.INVOKESPECIAL, type, "<init>", "()V", false);
    }

    private static void line(MethodVisitor m, int jump, int id, String provider) {
        Label next = new Label();
        m.visitVarInsn(Opcodes.ILOAD, 0);
        m.visitIntInsn(Opcodes.BIPUSH, id);
        m.visitJumpInsn(jump, next);
        make(m, provider);
        m.visitInsn(Opcodes.ARETURN);
        m.visitLabel(next);
    }

    private static Map<String, byte[]> jar(int jump, int id) {
        Map<String, byte[]> classes = new LinkedHashMap<>();
        classes.put("k", type("k", "java/lang/Object", w -> {
            MethodVisitor m = w.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "a", "(I)Lk;", null, null);
            m.visitCode();
            line(m, jump, id, "WorldProviderWood");
            line(m, Opcodes.IF_ICMPNE, -1, "aau");
            m.visitInsn(Opcodes.ACONST_NULL);
            m.visitInsn(Opcodes.ARETURN);
            m.visitMaxs(0, 0);
            m.visitEnd();
        }));
        classes.put("WorldProviderWood", type("WorldProviderWood", "k", w -> {}));
        classes.put("mod_Wood", type("mod_Wood", "BaseMod", w -> {}));
        return classes;
    }

    private static List<Object> entries(Map<String, byte[]> classes) {
        ClassNode node = new ClassNode();
        new ClassReader(classes.get("EditedDimensions_mod_Wood")).accept(node, 0);
        List<Object> out = new ArrayList<>();
        for (var i : node.methods.get(0).instructions) {
            if (i instanceof LdcInsnNode l) out.add(l.cst instanceof Type t ? t.getClassName() : l.cst);
            else if (i.getOpcode() == Opcodes.ACONST_NULL) out.add("none");
            else if (i instanceof MethodInsnNode c) out.add(c.name);
        }
        return out;
    }

    @Test
    void theModsLineRegistersTheDimensionWhenTheModIsMade() {
        var classes = jar(Opcodes.IF_ICMPNE, 7);
        var notes = EditedDimensions.apply(classes, GAME::contains, "ua"::equals);
        assertEquals(List.of("Registered the dimension(s) this jar wrote into Minecraft's own table: {7=WorldProviderWood}"), notes);
        assertEquals(List.of(7, "WorldProviderWood", "none", "register"), entries(classes));
        ClassNode mod = new ClassNode();
        new ClassReader(classes.get("mod_Wood")).accept(mod, 0);
        List<String> calls = new ArrayList<>();
        for (var i : mod.methods.get(0).instructions) if (i instanceof MethodInsnNode c) calls.add(c.owner + "." + c.name);
        assertEquals(List.of("BaseMod.<init>", "EditedDimensions_mod_Wood.enter"), calls);
    }

    /** The server's copy of 1.1: {@code if (from == 7 || to == 7) new TeleporterWood() else new Teleporter()}. */
    @Test
    void theTeleporterOfTheServersCopyGoesWithIt() {
        var classes = jar(Opcodes.IF_ICMPNE, 7);
        classes.put("TeleporterWood", type("TeleporterWood", "ua", w -> {}));
        classes.put("ig", type("ig", "java/lang/Object", w -> {
            MethodVisitor m = w.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "a", "(I)Lua;", null, null);
            m.visitCode();
            line(m, Opcodes.IF_ICMPNE, 7, "TeleporterWood");
            make(m, "ua");
            m.visitInsn(Opcodes.ARETURN);
            m.visitMaxs(0, 0);
            m.visitEnd();
        }));
        EditedDimensions.apply(classes, GAME::contains, "ua"::equals);
        assertEquals(List.of(7, "WorldProviderWood", "TeleporterWood", "register"), entries(classes));
    }

    /** The server's method also makes the provider, and two dimensions with a teleporter each. */
    @Test
    void eachDimensionGetsItsOwnTeleporterAndNothingElse() {
        for (boolean second : new boolean[] {false, true}) {
            var classes = jar(Opcodes.IF_ICMPNE, 7);
            classes.put("ATeleporter", type("ATeleporter", "ua", w -> {}));
            classes.put("TeleporterWood", type("TeleporterWood", "ua", w -> {}));
            classes.put("ig", type("ig", "java/lang/Object", w -> {
                MethodVisitor m = w.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "a", "(I)Ljava/lang/Object;", null, null);
                m.visitCode();
                line(m, Opcodes.IF_ICMPNE, 7, "WorldProviderWood");
                make(m, "k");
                m.visitInsn(Opcodes.POP);
                if (second) line(m, Opcodes.IF_ICMPNE, 7, "TeleporterWood");
                if (second) line(m, Opcodes.IF_ICMPNE, 8, "ATeleporter");
                make(m, "ua");
                m.visitInsn(Opcodes.ARETURN);
                m.visitMaxs(0, 0);
                m.visitEnd();
            }));
            EditedDimensions.apply(classes, GAME::contains, "ua"::equals);
            assertEquals(List.of(7, "WorldProviderWood", second ? "TeleporterWood" : "none", "register"), entries(classes));
        }
    }

    /** The way a jar takes, with 1.4.7's own names: which class is the game's teleporter is read from them. Two dimensions, each with a teleporter. */
    @Test
    void theRenamerKnowsTheGamesTeleporter() throws java.io.IOException {
        var names = org.kylebeep.legacyconnector.loader.mapping.NotchNames.get("1.4.7");
        String provider = names.notchClass("net/minecraft/src/WorldProvider"), teleporter = names.notchClass("net/minecraft/src/Teleporter");
        assertEquals("net/minecraft/src/Teleporter", names.mcpClass(teleporter));
        var table = Notch125To147.parse(new java.io.BufferedReader(new java.io.StringReader("C\tc\tk\t" + provider + "\nC\tc\tua\t" + teleporter + "\nC\tc\tig\t"
                + names.notchClass("net/minecraft/src/ServerConfigurationManager") + "\n")))[0];
        var classes = jar(Opcodes.IF_ICMPNE, 7);
        classes.put("k", type("k", "java/lang/Object", w -> {
            MethodVisitor m = w.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "a", "(I)Lk;", null, null);
            m.visitCode();
            line(m, Opcodes.IF_ICMPNE, 7, "WorldProviderWood");
            line(m, Opcodes.IF_ICMPNE, 8, "WorldProviderSky");
            m.visitInsn(Opcodes.ACONST_NULL);
            m.visitInsn(Opcodes.ARETURN);
            m.visitMaxs(0, 0);
            m.visitEnd();
        }));
        classes.put("WorldProviderSky", type("WorldProviderSky", "k", w -> {}));
        classes.put("TeleporterWood", type("TeleporterWood", "ua", w -> {}));
        classes.put("ATeleporter", type("ATeleporter", "ua", w -> {}));
        classes.put("ig", type("ig", "java/lang/Object", w -> {
            MethodVisitor m = w.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "a", "(I)Lua;", null, null);
            m.visitCode();
            line(m, Opcodes.IF_ICMPNE, 7, "TeleporterWood");
            line(m, Opcodes.IF_ICMPNE, 8, "ATeleporter");
            make(m, "ua");
            m.visitInsn(Opcodes.ARETURN);
            m.visitMaxs(0, 0);
            m.visitEnd();
        }));
        Notch125To147.apply(table, names, classes);
        assertEquals(List.of(7, "WorldProviderWood", "TeleporterWood", "register", 8, "WorldProviderSky", "ATeleporter", "register"), entries(classes));
    }

    /** {@code return mod_Wood.provider(id)}: named in the report. */
    @Test
    void aProviderTheModsOwnCodeGivesIsReported() {
        var classes = jar(Opcodes.IF_ICMPNE, 7);
        classes.put("k", type("k", "java/lang/Object", w -> {
            MethodVisitor m = w.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "a", "(I)Lk;", null, null);
            m.visitCode();
            m.visitVarInsn(Opcodes.ILOAD, 0);
            m.visitMethodInsn(Opcodes.INVOKESTATIC, "mod_Wood", "provider", "(I)Lk;", false);
            m.visitInsn(Opcodes.ARETURN);
            m.visitMaxs(0, 0);
            m.visitEnd();
        }));
        assertEquals(List.of("World providers a modified Minecraft class of this jar makes that could not be taken over: mod_Wood.provider"),
                EditedDimensions.apply(classes, GAME::contains, "ua"::equals));
    }

    /** Another condition than {@code id == number}, or one of the game's own three: nothing is guessed, the report names the provider. */
    @Test
    void whatIsNotThatLineIsReported() {
        for (var classes : List.of(jar(Opcodes.IF_ICMPEQ, 7), jar(Opcodes.IF_ICMPNE, 1))) {
            byte[] mod = classes.get("mod_Wood");
            assertEquals(List.of("World providers a modified Minecraft class of this jar makes that could not be taken over: WorldProviderWood"), EditedDimensions.apply(classes, GAME::contains, "ua"::equals));
            assertNull(classes.get("EditedDimensions_mod_Wood"));
            assertArrayEquals(mod, classes.get("mod_Wood"));
        }
    }

    @Test
    void aJarWithoutTheCopyIsLeftAlone() {
        var classes = jar(Opcodes.IF_ICMPNE, 7);
        classes.remove("k");
        assertEquals(List.of(), EditedDimensions.apply(classes, GAME::contains, "ua"::equals));
        assertEquals(Set.of("WorldProviderWood", "mod_Wood"), classes.keySet());
    }
}
