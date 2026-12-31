package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.objectweb.asm.Label;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** {@link FrameFractions}: which constants get the part that belongs to the frame's time, and that nothing else is touched. */
class FrameFractionsTest implements Opcodes {
    private static final String HUD = "(Llegacyconnector/v1_7_10/net/minecraftforge/client/event/RenderGameOverlayEvent;)V", C = "mod/Overlay";

    private static ClassNode mod(Consumer<ClassNode> body) {
        ClassNode node = new ClassNode();
        node.visit(V1_7, ACC_PUBLIC, C, null, "java/lang/Object", null);
        for (String name : List.of("f", "to", "x")) node.visitField(ACC_STATIC, name, "F", null, null).visitEnd();
        node.visitField(ACC_STATIC, "d", "D", null, null).visitEnd();
        body.accept(node);
        return node;
    }

    private static ClassNode drawn(Consumer<MethodNode> code) {
        return mod(n -> method(n, "overlay", HUD, code));
    }

    private static void method(ClassNode node, String name, String desc, Consumer<MethodNode> code) {
        MethodNode m = (MethodNode) node.visitMethod(ACC_STATIC, name, desc, null, null);
        code.accept(m);
        m.visitInsn(RETURN);
        m.visitMaxs(8, 4);
    }

    private static void get(MethodNode m, String name) {
        m.visitFieldInsn(GETSTATIC, C, name, "F");
    }

    private static void put(MethodNode m, String name) {
        m.visitFieldInsn(PUTSTATIC, C, name, "F");
    }

    /** {@code f = f op k}. */
    private static void by(MethodNode m, int op, float k) {
        get(m, "f");
        m.visitLdcInsn(k);
        m.visitInsn(op);
        put(m, "f");
    }

    /** {@code f = f + (to - f) op k}. */
    private static void ease(MethodNode m, int op, float k) {
        get(m, "f");
        get(m, "to");
        get(m, "f");
        m.visitInsn(FSUB);
        m.visitLdcInsn(k);
        m.visitInsn(op);
        m.visitInsn(FADD);
        put(m, "f");
    }

    /** The fields taken and the helpers asked, in order. */
    private static String taken(ClassNode node) {
        Map<String, ClassNode> nodes = new LinkedHashMap<>(Map.of(node.name, node));
        var fields = FrameFractions.apply(nodes, FrameCounters.drawn(nodes, new Hierarchy(null, FrameFractionsTest.class.getClassLoader(), Map.of(), LegacyVersion.V1_7_10)));
        List<String> calls = new ArrayList<>();
        for (MethodNode m : node.methods) {
            for (AbstractInsnNode i : m.instructions) if (i instanceof MethodInsnNode c && c.owner.equals(FrameCounters.STEPS)) calls.add(c.name + c.desc.charAt(1));
        }
        return fields + " " + calls;
    }

    @Test
    void theFourShapes() {
        assertEquals("[Overlay.f] [partF]", taken(drawn(m -> by(m, FADD, 2.0F))), "an angle");
        assertEquals("[Overlay.f] [partF, partF]", taken(drawn(m -> {
            Label out = new Label(), end = new Label();
            get(m, "to");
            m.visitInsn(FCONST_0);
            m.visitInsn(FCMPL);
            m.visitJumpInsn(IFLE, out);
            by(m, FADD, 0.05F);
            m.visitJumpInsn(GOTO, end);
            m.visitLabel(out);
            by(m, FSUB, 0.05F);
            m.visitLabel(end);
        })), "fades in and out");
        assertEquals("[Overlay.f] [easeF]", taken(drawn(m -> ease(m, FMUL, 0.1F))));
        assertEquals("[Overlay.f] [easeByF]", taken(drawn(m -> ease(m, FDIV, 10.0F))));
        assertEquals("[Overlay.f] [fadeF]", taken(drawn(m -> by(m, FMUL, 0.95F))));
        assertEquals("[Overlay.d] [partD]", taken(drawn(m -> {
            m.visitFieldInsn(GETSTATIC, C, "d", "D");
            m.visitLdcInsn(0.5D);
            m.visitInsn(DADD);
            m.visitFieldInsn(PUTSTATIC, C, "d", "D");
        })));
        // f -= (f - to) * 0.1 and f = (float) (f + 0.05)
        assertEquals("[Overlay.f] [easeF]", taken(drawn(m -> {
            get(m, "f");
            get(m, "f");
            get(m, "to");
            m.visitInsn(FSUB);
            m.visitLdcInsn(0.1F);
            m.visitInsn(FMUL);
            m.visitInsn(FSUB);
            put(m, "f");
        })));
        assertEquals("[Overlay.f] [partD]", taken(drawn(m -> {
            get(m, "f");
            m.visitInsn(F2D);
            m.visitLdcInsn(0.05D);
            m.visitInsn(DADD);
            m.visitInsn(D2F);
            put(m, "f");
        })));
    }

    /** {@code if (f > 360) f -= 360}: only the growth is a part. */
    @Test
    void bringingRoundStaysWhole() {
        assertEquals("[Overlay.f] [partF]", taken(drawn(m -> {
            by(m, FADD, 2.0F);
            Label past = new Label();
            get(m, "f");
            m.visitLdcInsn(6.28F);
            m.visitInsn(FCMPL);
            m.visitJumpInsn(IFLE, past);
            by(m, FSUB, 6.28F);
            m.visitLabel(past);
        })));
    }

    @Test
    void whatCountsWithinAFrameIsLeft() {
        assertEquals("[] []", taken(drawn(m -> { m.visitInsn(FCONST_0); put(m, "f"); by(m, FADD, 12.0F); })), "a line's place on the screen");
        assertEquals("[] []", taken(drawn(m -> {
            Label again = new Label();
            m.visitLabel(again);
            by(m, FADD, 0.1F);
            get(m, "to");
            m.visitInsn(FCONST_0);
            m.visitInsn(FCMPL);
            m.visitJumpInsn(IFGT, again);
        })), "in a loop");
        assertEquals("[] []", taken(drawn(m -> { get(m, "to"); put(m, "f"); by(m, FMUL, 0.5F); })), "taken from another value in each frame");
        assertEquals("[] []", taken(mod(n -> method(n, "onTick", "()V", m -> by(m, FADD, 2.0F)))), "the ticks move it");
    }

    /** A value the block outline's event raises by a sum of its own and the end of the world's drawing lowers by a constant: the two belong together. */
    @Test
    void whatAnotherDrawingEventMovesIsLeft() {
        String outline = "(Llegacyconnector/v1_7_10/net/minecraftforge/client/event/DrawBlockHighlightEvent;)V", world = outline.replace("DrawBlockHighlightEvent", "RenderWorldLastEvent");
        Consumer<ClassNode> down = n -> method(n, "last", world, m -> by(m, FSUB, 0.005F));
        assertEquals("[Overlay.f] [partF]", taken(mod(down)));
        assertEquals("[] []", taken(mod(n -> {
            down.accept(n);
            method(n, "outline", outline, m -> {
                get(m, "f");
                m.visitLdcInsn(0.031F);
                get(m, "f");
                m.visitLdcInsn(10.0F);
                m.visitInsn(FDIV);
                m.visitInsn(FSUB);
                m.visitInsn(FADD);
                put(m, "f");
            });
        })));
    }

    @Test
    void whatFollowsTheMouseIsLeft() {
        assertEquals("[] []", taken(drawn(m -> {
            Label past = new Label();
            m.visitMethodInsn(INVOKESTATIC, "legacyconnector/lwjgl/input/Mouse", "getDY", "()I", false);
            m.visitJumpInsn(IFEQ, past);
            by(m, FADD, 1.0F);
            m.visitLabel(past);
        })));
        assertEquals("[] []", taken(drawn(m -> {
            Label past = new Label();
            m.visitInsn(ACONST_NULL);
            m.visitFieldInsn(GETFIELD, "legacyconnector/v1_7_10/net/minecraft/util/MouseHelper", "deltaX", "I");
            m.visitJumpInsn(IFEQ, past);
            by(m, FMUL, 0.25F);
            m.visitLabel(past);
        })));
    }

    @Test
    void whatIsAskedForOneNumberIsLeft() {
        for (int form = 0; form < 2; form++) {
            boolean copied = form == 1;
            assertEquals("[] []", taken(drawn(m -> {
                by(m, FADD, 1.0F);
                Label past = new Label();
                get(m, "f");
                if (copied) {
                    m.visitVarInsn(FSTORE, 2);
                    m.visitVarInsn(FLOAD, 2);
                    m.visitLdcInsn(20.0F);
                    m.visitInsn(FCMPL);
                    m.visitJumpInsn(IFNE, past);
                } else {
                    m.visitInsn(F2I);
                    m.visitIntInsn(BIPUSH, 20);
                    m.visitJumpInsn(IF_ICMPNE, past);
                }
                m.visitMethodInsn(INVOKESTATIC, "java/lang/System", "gc", "()V", false);
                m.visitLabel(past);
            })), copied ? "on a copy" : "as a whole number");
        }
    }

    @Test
    void aSpeedIsLeft() {
        assertEquals("[] []", taken(drawn(m -> {
            by(m, FMUL, 0.95F);
            get(m, "x");
            get(m, "f");
            m.visitInsn(FADD);
            put(m, "x");
        })), "x goes by f");
        assertEquals("[] []", taken(drawn(m -> { by(m, FADD, 0.1F); by(m, FMUL, 0.9F); })), "moved and drawn back");
        assertEquals("[] []", taken(drawn(m -> {
            by(m, FADD, 0.1F);
            Label past = new Label();
            get(m, "f");
            m.visitInsn(FCONST_1);
            m.visitInsn(FCMPL);
            m.visitJumpInsn(IFNE, past);
            m.visitInsn(FCONST_0);
            put(m, "f");
            m.visitLabel(past);
        })), "asked for one certain value");
    }
}
