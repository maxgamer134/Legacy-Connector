package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.function.Consumer;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

/** Which uses of the old world time read the clock that always runs, and which stay the time of day. */
class OldClockPassTest implements Opcodes {
    private static final String W = OldClockPass.WORLD, P = OldClockPass.PROVIDER, I = OldClockPass.INFO;

    private static void time(MethodVisitor m) {
        m.visitVarInsn(ALOAD, 0);
        m.visitMethodInsn(INVOKEVIRTUAL, W, "getWorldTime", "()J", false);
    }

    /** The name of the call the question became ("getWorldTime": it stayed). */
    private static String asked(boolean oneTime, Consumer<MethodVisitor> body) {
        ClassNode node = new ClassNode();
        node.visit(V1_5, ACC_PUBLIC, "example/Machine", null, "java/lang/Object", null);
        node.visitField(ACC_STATIC, "last", "I", null, null);
        node.visitField(ACC_STATIC, "then", "J", null, null);
        MethodVisitor m = node.visitMethod(ACC_STATIC, "tick", "(L" + W + ";L" + P + ";L" + I + ";)V", null, null);
        m.visitCode();
        body.accept(m);
        m.visitInsn(RETURN);
        m.visitMaxs(8, 12);
        m.visitEnd();
        OldClockPass.apply(node, null, oneTime);
        for (AbstractInsnNode n : node.methods.get(0).instructions) {
            if (n instanceof MethodInsnNode call && call.desc.endsWith(")J") && !call.owner.startsWith("java/")) {
                assertEquals(call.owner.equals(OldClockPass.CLOCK) ? "(Ljava/lang/Object;)J" : "()J", call.desc);
                return call.name;
            }
        }
        throw new AssertionError("no question");
    }

    private static String asked(Consumer<MethodVisitor> body) {
        return asked(false, body);
    }

    private static void compare(MethodVisitor m, long with, int jump) {
        Label not = new Label();
        m.visitLdcInsn(with);
        m.visitInsn(LCMP);
        m.visitJumpInsn(jump, not);
        m.visitInsn(ICONST_1);
        m.visitFieldInsn(PUTSTATIC, "example/Machine", "last", "I");
        m.visitLabel(not);
    }

    /** {@code int now = (int) (world.getWorldTime() & 65535); if (now != last) last = now;}: a machine that works when the clock has moved on. */
    @Test
    void aMachineThatWaitsForTheClock() {
        assertEquals("of", asked(m -> {
            time(m);
            m.visitLdcInsn(65535L);
            m.visitInsn(LAND);
            m.visitInsn(L2I);
            m.visitVarInsn(ISTORE, 3);
            m.visitVarInsn(ILOAD, 3);
            m.visitFieldInsn(GETSTATIC, "example/Machine", "last", "I");
            Label same = new Label();
            m.visitJumpInsn(IF_ICMPEQ, same);
            m.visitVarInsn(ILOAD, 3);
            m.visitFieldInsn(PUTSTATIC, "example/Machine", "last", "I");
            m.visitLabel(same);
        }));
    }

    @Test
    void everySoManyTicksAndStoredTimes() {
        assertEquals("of", asked(m -> {
            time(m);
            m.visitLdcInsn(20L);
            m.visitInsn(LREM);
            compare(m, 0, IFNE);
        }));
        assertEquals("of", asked(m -> {
            time(m);
            m.visitLdcInsn(100L);
            m.visitInsn(LADD);
            m.visitFieldInsn(PUTSTATIC, "example/Machine", "then", "J");
        }));
    }

    private static void dayTime(MethodVisitor m) {
        time(m);
        m.visitLdcInsn(24000L);
        m.visitInsn(LREM);
    }

    @Test
    void theTimeOfDayStays() {
        assertEquals("getWorldTime", asked(m -> {
            dayTime(m);
            compare(m, 12000, IFGE);
        }));
        // the hour: time % 24000 / 1000 == 6
        assertEquals("getWorldTime", asked(m -> {
            dayTime(m);
            m.visitLdcInsn(1000L);
            m.visitInsn(LDIV);
            compare(m, 6, IFNE);
        }));
        // the day: time / 24000 % 8, in whole numbers of another width
        assertEquals("getWorldTime", asked(m -> {
            time(m);
            m.visitInsn(L2I);
            m.visitIntInsn(SIPUSH, 24000);
            m.visitInsn(IDIV);
            m.visitIntInsn(BIPUSH, 8);
            m.visitInsn(IREM);
            m.visitFieldInsn(PUTSTATIC, "example/Machine", "last", "I");
        }));
    }

    @Test
    void whatIsHandedToTheSkyStays() {
        assertEquals("getWorldTime", asked(m -> {
            m.visitVarInsn(ALOAD, 0);
            time(m);
            m.visitLdcInsn(50L);
            m.visitInsn(LADD);
            m.visitMethodInsn(INVOKEVIRTUAL, W, "setWorldTime", "(J)V", false);
        }));
        assertEquals("getWorldTime", asked(m -> {
            m.visitVarInsn(ALOAD, 1);
            time(m);
            m.visitInsn(FCONST_1);
            m.visitMethodInsn(INVOKEVIRTUAL, P, "calculateCelestialAngle", "(JF)F", false);
            m.visitInsn(POP);
        }));
    }

    /** {@code world.getWorldTime() % 24000 == 1000}: once a day, and for ever again only with a clock that runs. */
    @Test
    void aMomentOfTheDayComesOnTheClock() {
        assertEquals("of", asked(m -> {
            dayTime(m);
            compare(m, 1000, IFNE);
        }));
    }

    @Test
    void oneNumberForBothIsTheClocks() {
        assertEquals("of", asked(m -> {
            time(m);
            m.visitVarInsn(LSTORE, 4);
            m.visitVarInsn(LLOAD, 4);
            m.visitLdcInsn(24000L);
            m.visitInsn(LREM);
            compare(m, 12000, IFGE);
            m.visitVarInsn(LLOAD, 4);
            m.visitFieldInsn(PUTSTATIC, "example/Machine", "then", "J");
        }));
    }

    @Test
    void theOtherPlacesThatTellTheTime() {
        for (String[] place : new String[][] {{P, "1", "ofProvider"}, {I, "2", "ofInfo"}}) {
            assertEquals(place[2], asked(m -> {
                m.visitVarInsn(ALOAD, Integer.parseInt(place[1]));
                m.visitMethodInsn(INVOKEVIRTUAL, place[0], "getWorldTime", "()J", false);
                m.visitFieldInsn(PUTSTATIC, "example/Machine", "then", "J");
            }));
        }
        ClassNode node = new ClassNode();
        node.visit(V1_5, ACC_PUBLIC, "example/Provider", null, P, null);
        MethodVisitor m = node.visitMethod(ACC_PUBLIC, "getWorldTime", "()J", null, null);
        m.visitCode();
        m.visitVarInsn(ALOAD, 0);
        m.visitMethodInsn(INVOKESPECIAL, P, "getWorldTime", "()J", false);
        m.visitInsn(LRETURN);
        m.visitMaxs(2, 1);
        m.visitEnd();
        assertEquals(1, OldClockPass.apply(node, null, false));
        assertEquals("ofProviderItself", ((MethodInsnNode) node.methods.get(0).instructions.get(1)).name);
    }

    private static void age(MethodVisitor m) {
        m.visitVarInsn(ALOAD, 0);
        m.visitMethodInsn(INVOKEVIRTUAL, W, "getTotalWorldTime", "()J", false);
    }

    /** Up to 1.2.5 the world's age was its time: it always runs, and only a question for the time of day goes to the sky. */
    @Test
    void oneNumberUpTo125() {
        assertEquals("day", asked(true, m -> {
            age(m);
            m.visitLdcInsn(24000L);
            m.visitInsn(LREM);
            compare(m, 12000, IFGE);
        }));
        assertEquals("getTotalWorldTime", asked(true, m -> {
            age(m);
            m.visitFieldInsn(PUTSTATIC, "example/Machine", "then", "J");
        }));
        assertEquals("getTotalWorldTime", asked(false, m -> {
            age(m);
            m.visitLdcInsn(24000L);
            m.visitInsn(LREM);
            compare(m, 12000, IFGE);
        }));
    }
}
