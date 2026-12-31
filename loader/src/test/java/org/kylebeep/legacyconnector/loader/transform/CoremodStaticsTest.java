package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.CleanupMode;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** A transformer that counts what it is shown in static fields: the count is listed for the game's copy of its class, and nothing it did not change. */
class CoremodStaticsTest {
    private static final String NAME = "my/Transformer", LIST = "Ljava/util/List;";

    private static byte[] counting() {
        ClassNode c = new ClassNode();
        new ClassReader(CoremodShownOnceTest.transformer()).accept(c, 0);
        c.fields.add(new FieldNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "count", "I", null, null));
        c.fields.add(new FieldNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "untouched", "I", null, null));
        c.fields.add(new FieldNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC | Opcodes.ACC_FINAL, "seen", LIST, null, null));
        MethodNode init = new MethodNode(Opcodes.ACC_STATIC, "<clinit>", "()V", null, null);
        init.visitIntInsn(Opcodes.BIPUSH, 7);
        init.visitFieldInsn(Opcodes.PUTSTATIC, NAME, "untouched", "I");
        init.visitTypeInsn(Opcodes.NEW, "java/util/ArrayList");
        init.visitInsn(Opcodes.DUP);
        init.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/util/ArrayList", "<init>", "()V", false);
        init.visitFieldInsn(Opcodes.PUTSTATIC, NAME, "seen", LIST);
        init.visitInsn(Opcodes.RETURN);
        init.visitMaxs(2, 0);
        c.methods.add(init);
        InsnList note = new InsnList();
        note.add(new FieldInsnNode(Opcodes.GETSTATIC, NAME, "count", "I"));
        note.add(new InsnNode(Opcodes.ICONST_1));
        note.add(new InsnNode(Opcodes.IADD));
        note.add(new FieldInsnNode(Opcodes.PUTSTATIC, NAME, "count", "I"));
        note.add(new FieldInsnNode(Opcodes.GETSTATIC, NAME, "seen", LIST));
        note.add(new VarInsnNode(Opcodes.ALOAD, 1));
        note.add(new MethodInsnNode(Opcodes.INVOKEINTERFACE, "java/util/List", "add", "(Ljava/lang/Object;)Z", true));
        note.add(new InsnNode(Opcodes.POP));
        for (MethodNode m : c.methods) if (m.name.equals("transform")) m.instructions.insert(note);
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        c.accept(w);
        return w.toByteArray();
    }

    @Test
    void whatATransformerCountedIsListed(@TempDir(cleanup = CleanupMode.NEVER) Path dir) throws Exception {
        var transformers = CoremodShownOnceTest.load(dir, counting());
        Path file = dir.resolve("coremod-state-1.12.2.txt");
        Files.writeString(file, "from an earlier start");
        transformers.statics().begin();
        transformers.statics().write(file);
        assertFalse(Files.exists(file), "nothing changed yet");
        CoremodHookScan.changes(transformers, CoremodShownOnceTest.oldClasses(), "1.12.2", c -> {});
        transformers.statics().write(file);
        List<String> lines = Files.readAllLines(file);
        assertEquals(2, lines.size(), lines.toString());
        assertTrue(lines.get(0).startsWith("my.Transformer\tcount\tI\t[\"I\",\""), lines.toString());
        assertTrue(lines.get(1).startsWith("my.Transformer\tseen\t" + LIST + "\t[\"list\",\"java.util.ArrayList\",[\"T\","), lines.toString());
        assertTrue(lines.get(1).endsWith("[\"T\",\"qa\"],[\"T\",\"qb\"],[\"T\",\"net.minecraft.test.Other\"],[\"T\",\"qb\"]]"), lines.toString());
        System.clearProperty(CoremodShownOnceTest.ASKED);
    }

    @Test
    void aClassWithoutStaticStateStaysAsItIs() {
        byte[] plain = CoremodShownOnceTest.transformer();
        assertArrayEquals(plain, CoremodStatics.mark(plain));
        ClassWriter w = new ClassWriter(0);
        w.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC, "my/Constants", null, "java/lang/Object", null);
        w.visitField(Opcodes.ACC_STATIC | Opcodes.ACC_FINAL, "NUMBER", "I", null, 3).visitEnd();
        w.visitField(Opcodes.ACC_STATIC | Opcodes.ACC_FINAL, "TEXT", "Ljava/lang/String;", null, "x").visitEnd();
        MethodVisitor m = w.visitMethod(Opcodes.ACC_STATIC, "none", "()V", null, null);
        m.visitInsn(Opcodes.RETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();
        byte[] constants = w.toByteArray();
        assertArrayEquals(constants, CoremodStatics.mark(constants));
    }

    /** Values that cannot be written down leave the whole class out: half of its notes could contradict the other half. */
    @Test
    void aClassWithAnotherKindOfNoteIsLeftOut() {
        CoremodStatics statics = new CoremodStatics();
        Notes.number = 1;
        Notes.other = null;
        statics.initialised(Notes.class);
        Notes.number = 2;
        assertEquals(1, statics.changed().size());
        Notes.other = new Thread("a note");
        assertEquals(List.of(), statics.changed());
        statics.begin();
        Notes.number = 3;
        assertEquals(1, statics.changed().size(), "the thread is what it was");
    }

    private static final class Notes {
        static int number;
        static Object other;
    }
}
