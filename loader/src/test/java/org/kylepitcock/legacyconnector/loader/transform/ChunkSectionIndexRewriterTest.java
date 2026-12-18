package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.kylepitcock.legacyconnector.loader.LegacyVersion;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** {@code chunk.getBlockStorageArray()[i]} goes through the bounds-safe helper; other arrays stay. */
class ChunkSectionIndexRewriterTest implements Opcodes {
    private static final String CHUNK = "legacyconnector/v1_12_2/net/minecraft/world/chunk/Chunk";
    private static final String EBS = "legacyconnector/v1_12_2/net/minecraft/world/chunk/storage/ExtendedBlockStorage";

    private static int aaloads(MethodNode m) {
        int n = 0;
        for (AbstractInsnNode i = m.instructions.getFirst(); i != null; i = i.getNext()) if (i.getOpcode() == AALOAD) n++;
        return n;
    }

    private static ClassNode cls(MethodNode m) {
        ClassNode c = new ClassNode();
        c.version = V1_8;
        c.name = "mod/Boom";
        c.superName = "java/lang/Object";
        c.methods.add(m);
        return c;
    }

    private static MethodNode direct(boolean viaLocal) {
        MethodNode m = new MethodNode(ACC_PUBLIC, "m", "(L" + CHUNK + ";I)Ljava/lang/Object;", null, null);
        m.maxStack = 4;
        m.maxLocals = 4;
        m.instructions.add(new VarInsnNode(ALOAD, 1));
        m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, CHUNK, "getBlockStorageArray", "()[L" + EBS + ";", false));
        if (viaLocal) {
            m.instructions.add(new VarInsnNode(ASTORE, 3));
            m.instructions.add(new VarInsnNode(ALOAD, 3));
        }
        m.instructions.add(new VarInsnNode(ILOAD, 2));
        m.instructions.add(new InsnNode(ICONST_4));
        m.instructions.add(new InsnNode(ISHR));
        m.instructions.add(new InsnNode(AALOAD));
        m.instructions.add(new InsnNode(ARETURN));
        return m;
    }

    @Test
    void rewritesDirectRead() {
        MethodNode m = direct(false);
        assertEquals(1, ChunkSectionIndexRewriter.apply(cls(m), LegacyVersion.V1_12_2));
        assertEquals(0, aaloads(m));
    }

    @Test
    void rewritesReadThroughLocal() {
        MethodNode m = direct(true);
        assertEquals(1, ChunkSectionIndexRewriter.apply(cls(m), LegacyVersion.V1_12_2));
        assertEquals(0, aaloads(m));
    }

    /** Two reads in one method (a mod checking a section, then writing into it): each gets its cast back to the section class. */
    @Test
    void everyReadOfAMethodIsCast() {
        MethodNode m = new MethodNode(ACC_PUBLIC, "m", "(L" + CHUNK + ";I)V", null, null);
        m.maxStack = 4;
        m.maxLocals = 4;
        m.instructions.add(new VarInsnNode(ALOAD, 1));
        m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, CHUNK, "getBlockStorageArray", "()[L" + EBS + ";", false));
        m.instructions.add(new VarInsnNode(ASTORE, 3));
        for (int k = 0; k < 2; k++) {
            m.instructions.add(new VarInsnNode(ALOAD, 3));
            m.instructions.add(new VarInsnNode(ILOAD, 2));
            m.instructions.add(new InsnNode(AALOAD));
            m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, EBS, "isEmpty", "()Z", false));
            m.instructions.add(new InsnNode(POP));
        }
        m.instructions.add(new InsnNode(RETURN));
        assertEquals(2, ChunkSectionIndexRewriter.apply(cls(m), LegacyVersion.V1_12_2));
        int casts = 0;
        for (AbstractInsnNode i = m.instructions.getFirst(); i != null; i = i.getNext())
            if (i.getOpcode() == CHECKCAST && EBS.equals(((org.objectweb.asm.tree.TypeInsnNode) i).desc)) casts++;
        assertEquals(2, casts);
    }
}
