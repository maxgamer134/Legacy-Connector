package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;

/**
 * A library's enum of armor materials became a class of {@code Holder<ArmorMaterial>} constants, and its armor items take the holder. An add-on reads the
 * constant with the enum's type and hands it to the item as an {@code ArmorMaterial}.
 */
class HolderConstants1201Test implements Opcodes {
    private static final String ARMOR = CallAdapter1201.ARMOR, HOLDER = "net/minecraft/core/Holder", COMPAT = Mc1201Tables.HELPER_PACKAGE + "ArmorCompat";
    @TempDir
    Path dir;

    @BeforeEach
    void library() throws Exception {
        ClassWriter mats = new ClassWriter(0);
        mats.visit(V21, ACC_PUBLIC, "lib/Mats", null, "java/lang/Object", null);
        mats.visitField(ACC_PUBLIC | ACC_STATIC, "COPPER", "L" + HOLDER + ";", "L" + HOLDER + "<Lnet/minecraft/world/item/ArmorMaterial;>;", null).visitEnd();
        mats.visitField(ACC_PUBLIC | ACC_STATIC, "BARE", "L" + HOLDER + ";", null, null).visitEnd();
        mats.visitField(ACC_PUBLIC | ACC_STATIC, "GLOW", "L" + HOLDER + ";", "L" + HOLDER + "<Llib/Effect;>;", null).visitEnd();
        mats.visitEnd();
        ClassWriter tank = new ClassWriter(0);
        tank.visit(V21, ACC_PUBLIC, "lib/Tank", null, "java/lang/Object", null);
        tank.visitMethod(ACC_PUBLIC | ACC_ABSTRACT, "<init>", "(L" + HOLDER + ";)V", null, null).visitEnd();
        tank.visitMethod(ACC_PUBLIC | ACC_STATIC | ACC_NATIVE, "sturdy", "(L" + HOLDER + ";)Z", null, null).visitEnd();
        tank.visitEnd();
        Path jar = dir.resolve("lib.jar");
        try (ZipOutputStream z = new ZipOutputStream(Files.newOutputStream(jar))) {
            z.putNextEntry(new ZipEntry("lib/Mats.class"));
            z.write(mats.toByteArray());
            z.putNextEntry(new ZipEntry("lib/Tank.class"));
            z.write(tank.toByteArray());
            z.closeEntry();
        }
        NativeClasses1201.setJars(List.of(jar));
    }

    @AfterEach
    void reset() {
        NativeClasses1201.setJars(List.of());
    }

    /** What the instructions became: calls as owner.name, casts as their type. */
    private static List<String> linked(AbstractInsnNode... code) {
        ClassNode c = new ClassNode();
        c.version = V17;
        c.access = ACC_PUBLIC;
        c.name = "addon/Content";
        c.superName = "java/lang/Object";
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "make", "()V", null, null);
        for (AbstractInsnNode in : code) m.instructions.add(in);
        m.instructions.add(new InsnNode(RETURN));
        m.maxStack = 4;
        c.methods.add(m);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(c);
        new SoftLink1201(List.of(c), h).apply(c);
        List<String> out = new ArrayList<>();
        for (AbstractInsnNode in : m.instructions) {
            if (in instanceof MethodInsnNode call) out.add(call.owner.substring(call.owner.lastIndexOf('/') + 1) + "." + call.name + call.desc.substring(0, call.desc.indexOf(')') + 1));
            if (in instanceof TypeInsnNode t && t.getOpcode() == CHECKCAST) out.add("cast " + t.desc);
        }
        return out;
    }

    private static FieldInsnNode read(String name, String type) {
        return new FieldInsnNode(GETSTATIC, "lib/Mats", name, "L" + type + ";");
    }

    @Test
    void theConstantIsReadAsTheMaterialItHolds() {
        assertEquals(List.of("ArmorCompat.material(L" + HOLDER + ";)", "cast " + ARMOR), linked(read("COPPER", "lib/Mats"), new TypeInsnNode(CHECKCAST, ARMOR), new InsnNode(POP)));
        assertEquals(List.of("ArmorCompat.material(L" + HOLDER + ";)"), linked(read("COPPER", ARMOR), new InsnNode(POP)), "a constant of the interface's type");
    }

    @Test
    void anItemTakesTheMaterialsEntryAndAQuestionRegistersNone() {
        assertEquals(List.of("ArmorCompat.material(L" + HOLDER + ";)", "ArmorCompat.holder(L" + ARMOR + ";)", "Tank.<init>(L" + HOLDER + ";)"),
                linked(new TypeInsnNode(NEW, "lib/Tank"), new InsnNode(DUP), read("COPPER", "lib/Mats"), new MethodInsnNode(INVOKESPECIAL, "lib/Tank", "<init>", "(L" + ARMOR + ";)V", false),
                        new InsnNode(POP)));
        assertEquals(List.of("ArmorCompat.material(L" + HOLDER + ";)", "ArmorCompat.lookup(L" + ARMOR + ";)", "Tank.sturdy(L" + HOLDER + ";)"),
                linked(read("COPPER", "lib/Mats"), new MethodInsnNode(INVOKESTATIC, "lib/Tank", "sturdy", "(L" + ARMOR + ";)Z", false), new InsnNode(POP)));
    }

    @Test
    void otherHoldersAreReadAsBefore() {
        assertEquals(List.of("HolderCompat.valueOf(L" + HOLDER + ";)", "cast lib/Mats"), linked(read("BARE", "lib/Mats"), new InsnNode(POP)), "the library does not say what it holds");
        assertEquals(List.of("HolderCompat.valueOf(L" + HOLDER + ";)", "cast lib/Effect"), linked(read("GLOW", "lib/Effect"), new InsnNode(POP)));
        assertEquals("net/minecraft/world/item/ArmorMaterial", NativeClasses1201.holds("lib/Mats", "COPPER"));
        assertNull(NativeClasses1201.holds("lib/Mats", "BARE"));
        assertNull(NativeClasses1201.holds("lib/Gone", "COPPER"));
        assertEquals("lib/Effect", NativeClasses1201.answer("native-holds", "lib/Mats GLOW"));
    }
}
