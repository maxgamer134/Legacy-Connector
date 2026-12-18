package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * A recomputed frame must not make the verifier load a client-only class on the dedicated server: a dead pattern variable of two branches
 * ({@code level instanceof ClientLevel cl} / {@code level instanceof ServerLevel sl}) is TOP at the merge, not Level.
 */
class DeadLocalFrames1201Test {
    private static final String LEVEL = "net/minecraft/world/level/Level";
    private static final String CLIENT_LEVEL = "net/minecraft/client/multiplayer/ClientLevel";
    private static final String SERVER_LEVEL = "net/minecraft/server/level/ServerLevel";
    private static final String TILE = "test/deadlocal/TileManipulator";

    @Test
    void deadPatternVariableIsTopAtTheMerge() throws Exception {
        byte[] computed = tileClass(false);
        assertTrue(slotTypes(computed, 2).contains(LEVEL), "precondition: ASM merged the dead local to Level");
        byte[] cleaned = DeadLocalFrames.clean(computed);
        assertFalse(slotTypes(cleaned, 2).contains(LEVEL), "the dead local must be TOP at the merge");

        // the verifier of the cleaned class never asks for ClientLevel; the computed one did (that load failed on the dedicated server)
        assertTrue(verify(computed).contains(CLIENT_LEVEL.replace('/', '.')), "precondition: the merged frame needs ClientLevel");
        assertFalse(verify(cleaned).contains(CLIENT_LEVEL.replace('/', '.')), "the cleaned frames must not need ClientLevel");
    }

    @Test
    void liveMergedLocalKeepsItsType() {
        byte[] computed = tileClass(true);
        byte[] cleaned = DeadLocalFrames.clean(computed);
        assertTrue(slotTypes(cleaned, 2).contains(LEVEL), "a local read after the merge keeps its merged type");
    }

    /**
     * {@code void tick(Level level) { if (level instanceof ClientLevel cl) cl.client(); else { ServerLevel sl = (ServerLevel) level; sl.server(); } [l.common();] }}
     * with one shared slot for cl and sl, the way javac allocates pattern variables, written with computed frames.
     */
    private static byte[] tileClass(boolean readAfterMerge) {
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS) {
            @Override
            protected String getCommonSuperClass(String a, String b) {
                Set<String> levels = Set.of(LEVEL, CLIENT_LEVEL, SERVER_LEVEL);
                return levels.contains(a) && levels.contains(b) ? LEVEL : "java/lang/Object";
            }
        };
        cw.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, TILE, null, "java/lang/Object", null);
        MethodVisitor init = cw.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        init.visitCode();
        init.visitVarInsn(Opcodes.ALOAD, 0);
        init.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        init.visitInsn(Opcodes.RETURN);
        init.visitMaxs(0, 0);
        init.visitEnd();

        MethodVisitor mv = cw.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "tick", "(L" + LEVEL + ";)V", null, null);
        mv.visitCode();
        Label notClient = new Label(), merge = new Label();
        mv.visitVarInsn(Opcodes.ALOAD, 0);
        mv.visitTypeInsn(Opcodes.INSTANCEOF, CLIENT_LEVEL);
        mv.visitJumpInsn(Opcodes.IFEQ, notClient);
        mv.visitVarInsn(Opcodes.ALOAD, 0);
        mv.visitTypeInsn(Opcodes.CHECKCAST, CLIENT_LEVEL);
        mv.visitVarInsn(Opcodes.ASTORE, 1);
        mv.visitVarInsn(Opcodes.ALOAD, 1);
        mv.visitVarInsn(Opcodes.ASTORE, 2);
        mv.visitVarInsn(Opcodes.ALOAD, 2);
        mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, CLIENT_LEVEL, "client", "()V", false);
        mv.visitJumpInsn(Opcodes.GOTO, merge);
        mv.visitLabel(notClient);
        mv.visitVarInsn(Opcodes.ALOAD, 0);
        mv.visitTypeInsn(Opcodes.CHECKCAST, SERVER_LEVEL);
        mv.visitVarInsn(Opcodes.ASTORE, 2);
        mv.visitVarInsn(Opcodes.ALOAD, 2);
        mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, SERVER_LEVEL, "server", "()V", false);
        mv.visitLabel(merge);
        if (readAfterMerge) {
            // only reachable with slot 2 stored on every path in a real method; the frame merge is what matters here
            mv.visitVarInsn(Opcodes.ALOAD, 0);
            mv.visitVarInsn(Opcodes.ASTORE, 2);
            Label again = new Label();
            mv.visitLabel(again);
            mv.visitVarInsn(Opcodes.ALOAD, 2);
            mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, LEVEL, "common", "()V", false);
            mv.visitVarInsn(Opcodes.ALOAD, 0);
            mv.visitTypeInsn(Opcodes.INSTANCEOF, CLIENT_LEVEL);
            mv.visitJumpInsn(Opcodes.IFNE, again);
        }
        mv.visitInsn(Opcodes.RETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
        cw.visitEnd();
        return cw.toByteArray();
    }

    /** The types the frames of {@code tick} give local slot {@code slot}. */
    private static Set<Object> slotTypes(byte[] bytes, int slot) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, ClassReader.EXPAND_FRAMES);
        MethodNode tick = node.methods.stream().filter(m -> m.name.equals("tick")).findFirst().orElseThrow();
        Set<Object> out = new java.util.HashSet<>();
        for (AbstractInsnNode in : tick.instructions) {
            if (!(in instanceof FrameNode f) || f.local == null) continue;
            int s = 0;
            for (Object t : f.local) {
                if (s == slot) out.add(t);
                s += t == Opcodes.LONG || t == Opcodes.DOUBLE ? 2 : 1;
            }
        }
        return out;
    }

    /** Links (and so verifies) the class in a loader that defines Level and its two subclasses; the classes the verifier asked for. */
    private static Set<String> verify(byte[] tile) throws Exception {
        Map<String, byte[]> defs = new HashMap<>();
        defs.put(TILE, tile);
        defs.put(LEVEL, stub(LEVEL, "java/lang/Object", "common"));
        defs.put(CLIENT_LEVEL, stub(CLIENT_LEVEL, LEVEL, "client"));
        defs.put(SERVER_LEVEL, stub(SERVER_LEVEL, LEVEL, "server"));
        Set<String> requested = ConcurrentHashMap.newKeySet();
        ClassLoader loader = new ClassLoader(DeadLocalFrames1201Test.class.getClassLoader()) {
            @Override
            protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
                synchronized (getClassLoadingLock(name)) {
                    byte[] b = defs.get(name.replace('.', '/'));
                    if (b == null) return super.loadClass(name, resolve);
                    if (!name.equals(TILE.replace('/', '.'))) requested.add(name);
                    Class<?> c = findLoadedClass(name);
                    return c != null ? c : defineClass(name, b, 0, b.length);
                }
            }
        };
        Class.forName(TILE.replace('/', '.'), true, loader);
        return requested;
    }

    private static byte[] stub(String name, String superName, String method) {
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        cw.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, name, null, superName, null);
        MethodVisitor mv = cw.visitMethod(Opcodes.ACC_PUBLIC, method, "()V", null, null);
        mv.visitCode();
        mv.visitInsn(Opcodes.RETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
        cw.visitEnd();
        return cw.toByteArray();
    }
}
