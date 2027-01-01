package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.objectweb.asm.Opcodes.*;

import java.util.function.IntUnaryOperator;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.tree.ClassNode;

/** A mod's own array with an entry for each of the sixteen sections of an old chunk, used at heights below 0 and above 255. */
class SectionSlotsTest {
    public interface Kept {
        void put(int y, Object value);

        Object at(int y);

        Object atUnsigned(int y);

        /** How often a loop over the array's length runs, and what it meets. */
        String saved();
    }

    /** Keeps the array to itself. */
    public static class Own implements Kept {
        private Object[] parts = new Object[16];
        private final int[] counts = new int[16];

        @Override
        public void put(int y, Object value) {
            if (parts[y >> 4] == null) counts[y >> 4]++;
            parts[y >> 4] = value;
        }

        @Override
        public Object at(int y) {
            int part = y >> 4;
            if (part > parts.length) return null;
            return parts[y >> 4];
        }

        @Override
        public Object atUnsigned(int y) {
            return parts[y >>> 4];
        }

        @Override
        public String saved() {
            StringBuilder out = new StringBuilder();
            for (int i = 0; i < parts.length; i++) if (parts[i] != null) out.append(i).append('=').append(parts[i]).append('x').append(counts[i]).append(' ');
            return out + "of " + parts.length;
        }
    }

    /** Hands the array out: others know its length. */
    public static class Shared implements Kept {
        private final Object[] parts = new Object[16];

        public Object[] parts() {
            return parts;
        }

        @Override
        public void put(int y, Object value) {
            parts()[y >> 4] = value;
        }

        @Override
        public Object at(int y) {
            return parts()[y / 16];
        }

        @Override
        public Object atUnsigned(int y) {
            return parts()[y >>> 4];
        }

        @Override
        public String saved() {
            return "of " + parts().length;
        }
    }

    /** Knows that there is nothing outside. */
    public static class Catches implements IntUnaryOperator {
        private final int[] parts = new int[16];

        @Override
        public int applyAsInt(int y) {
            try {
                return parts[y >> 4];
            } catch (ArrayIndexOutOfBoundsException e) {
                return -1;
            }
        }
    }

    /** An array of another size: a wrong index stays a fault. */
    public static class Other implements IntUnaryOperator {
        private final int[] bits = new int[4];

        @Override
        public int applyAsInt(int n) {
            return bits[n >> 4];
        }
    }

    private static Object rewritten(Class<?> cls, boolean changes) throws Exception {
        ClassNode node = new ClassNode();
        try (var in = cls.getResourceAsStream(cls.getName().substring(cls.getName().lastIndexOf('.') + 1) + ".class")) {
            new ClassReader(in).accept(node, 0);
        }
        // as a class of the time: no nests
        node.nestHostClass = null;
        node.innerClasses.clear();
        assertEquals(changes, SectionSlots.apply(node) > 0);
        ClassWriter out = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(out);
        byte[] bytes = out.toByteArray();
        return new ClassLoader(SectionSlotsTest.class.getClassLoader()) {
            Class<?> define() {
                return defineClass(cls.getName(), bytes, 0, bytes.length);
            }
        }.define().getConstructor().newInstance();
    }

    @Test
    void anArrayTheModKeepsToItselfHasTheOtherHeightsToo() throws Exception {
        Kept mod = (Kept) rewritten(Own.class, true);
        for (int y : new int[] {-64, -1, 0, 255, 256, 319}) assertNull(mod.at(y), "y " + y);
        for (int y : new int[] {-64, -1, 0, 255, 256, 319}) mod.put(y, "at" + (y >> 4));
        for (int y : new int[] {-64, -49, -1, 15, 240, 271}) assertEquals("at" + (y >> 4), mod.at(y), "y " + y);
        assertEquals("at19", mod.atUnsigned(319));
        assertNull(mod.at(319)); // the mod's own comparison with its length of 16 still says no
        assertEquals("at-4", mod.atUnsigned(-64));
        // what the mod saves is what it always saved
        assertEquals("0=at0x1 15=at15x1 of 16", mod.saved());
    }

    @Test
    void anArrayOthersSeeStaysAsItIsAndHasNothingOutside() throws Exception {
        Kept mod = (Kept) rewritten(Shared.class, true);
        mod.put(-64, "lost");
        mod.put(300, "lost");
        mod.put(40, "kept");
        assertNull(mod.at(-64));
        assertNull(mod.atUnsigned(-64));
        assertNull(mod.at(300));
        assertEquals("kept", mod.at(40));
        assertEquals("of 16", mod.saved());
        assertEquals(16, ((Object[]) mod.getClass().getMethod("parts").invoke(mod)).length);
    }

    /** A method as a big renderer has it: many locals, each written at many places, and jumps between all of them. It is read in a moment, not in hours. */
    @Test
    void aLongMethodWithManyBranchesIsReadQuickly() {
        int locals = 120, rounds = 200;
        var m = new org.objectweb.asm.tree.MethodNode(ACC_STATIC, "draw", "([I)V", null, null);
        m.maxLocals = locals + 1;
        m.maxStack = 4;
        for (int l = 1; l <= locals; l++) {
            m.visitInsn(ICONST_0);
            m.visitVarInsn(ISTORE, l);
        }
        var start = new org.objectweb.asm.Label();
        m.visitLabel(start);
        for (int i = 0; i < rounds; i++) {
            for (int l = 1; l <= locals; l++) {
                m.visitVarInsn(ILOAD, l);
                m.visitInsn(ICONST_1);
                m.visitInsn(IADD);
                m.visitVarInsn(ISTORE, l);
                if (l % 20 == 0) {
                    m.visitVarInsn(ILOAD, l);
                    m.visitJumpInsn(IFEQ, start);
                }
            }
        }
        m.visitVarInsn(ALOAD, 0);
        m.visitVarInsn(ILOAD, 1);
        m.visitInsn(ICONST_4);
        m.visitInsn(ISHR);
        m.visitInsn(ICONST_0);
        m.visitInsn(IASTORE);
        m.visitInsn(RETURN);
        m.visitMaxs(4, locals + 1);
        var node = new ClassNode();
        node.version = V1_8;
        node.name = "madeup/BigRenderer";
        node.superName = "java/lang/Object";
        node.methods.add(m);
        // the array is an argument, whose size nobody knows here: nothing to change
        assertEquals(0, org.junit.jupiter.api.Assertions.assertTimeoutPreemptively(java.time.Duration.ofSeconds(20), () -> SectionSlots.apply(node)));
    }

    @Test
    void whoCatchesTheExceptionGetsIt() throws Exception {
        assertEquals(-1, ((IntUnaryOperator) rewritten(Catches.class, false)).applyAsInt(-64));
    }

    @Test
    void anArrayOfAnotherSizeKeepsItsFaults() throws Exception {
        var mod = (IntUnaryOperator) rewritten(Other.class, true);
        assertEquals(0, mod.applyAsInt(63));
        assertThrows(ArrayIndexOutOfBoundsException.class, () -> mod.applyAsInt(-1));
        assertThrows(ArrayIndexOutOfBoundsException.class, () -> mod.applyAsInt(64));
    }
}
