package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.objectweb.asm.Label;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** {@link FrameCounters}: which counters are a time counted in drawn frames, and that nothing else is touched. */
class FrameCountersTest implements Opcodes {
    private static final String HUD = "(Llegacyconnector/v1_7_10/net/minecraftforge/client/event/RenderGameOverlayEvent;)V", C = "mod/Overlay";

    /** A class with a counter, a second field, and the methods {@code body} adds. */
    private static ClassNode mod(String type, Consumer<ClassNode> body) {
        ClassNode node = new ClassNode();
        node.visit(V1_7, ACC_PUBLIC, C, null, "java/lang/Object", null);
        node.visitField(ACC_STATIC, "counter", type, null, null).visitEnd();
        node.visitField(ACC_STATIC, "list", "[I", null, null).visitEnd();
        body.accept(node);
        return node;
    }

    private static void method(ClassNode node, String name, String desc, Consumer<MethodNode> code) {
        MethodNode m = (MethodNode) node.visitMethod(ACC_STATIC, name, desc, null, null);
        code.accept(m);
        m.visitInsn(RETURN);
        m.visitMaxs(6, 6);
    }

    private static void add(MethodNode m, int by) {
        m.visitFieldInsn(GETSTATIC, C, "counter", "I");
        m.visitInsn(ICONST_1);
        m.visitInsn(by < 0 ? ISUB : IADD);
        m.visitFieldInsn(PUTSTATIC, C, "counter", "I");
    }

    private static void set(MethodNode m, int to) {
        m.visitIntInsn(BIPUSH, to);
        m.visitFieldInsn(PUTSTATIC, C, "counter", "I");
    }

    /** {@code if (!(counter op number)) then}: {@code jump} leads past {@code then}. */
    private static void when(MethodNode m, int number, int jump, Runnable then) {
        Label past = new Label();
        m.visitFieldInsn(GETSTATIC, C, "counter", "I");
        if (number != 0) m.visitIntInsn(BIPUSH, number);
        m.visitJumpInsn(jump, past);
        then.run();
        m.visitLabel(past);
    }

    private static Set<String> taken(ClassNode node) {
        Map<String, ClassNode> nodes = new LinkedHashMap<>(Map.of(node.name, node));
        return FrameCounters.apply(nodes, FrameCounters.drawn(nodes, new Hierarchy(null, FrameCountersTest.class.getClassLoader(), Map.of(), LegacyVersion.V1_7_10)));
    }

    private static long calls(ClassNode node) {
        long n = 0;
        for (MethodNode m : node.methods) for (AbstractInsnNode i : m.instructions) if (i instanceof MethodInsnNode c && c.owner.equals(FrameCounters.STEPS)) n++;
        return n;
    }

    /** The shape of issue 910: the ticks set ten, a method the HUD handler calls takes one off and ends at zero. A long. */
    @Test
    void aTimeLeftThatTheTicksSet() {
        ClassNode node = mod("J", n -> {
            method(n, "onTick", "()V", m -> { m.visitLdcInsn(10L); m.visitFieldInsn(PUTSTATIC, C, "counter", "J"); });
            method(n, "overlay", HUD, m -> m.visitMethodInsn(INVOKESTATIC, C, "draw", "()V", false));
            method(n, "draw", "()V", m -> {
                m.visitFieldInsn(GETSTATIC, C, "counter", "J");
                m.visitInsn(LCONST_1);
                m.visitInsn(LSUB);
                m.visitFieldInsn(PUTSTATIC, C, "counter", "J");
                Label past = new Label();
                m.visitFieldInsn(GETSTATIC, C, "counter", "J");
                m.visitInsn(LCONST_0);
                m.visitInsn(LCMP);
                m.visitJumpInsn(IFGT, past);
                m.visitInsn(LCONST_0);
                m.visitFieldInsn(PUTSTATIC, C, "counter", "J");
                m.visitLabel(past);
            });
        });
        assertEquals(Set.of("Overlay.counter"), taken(node));
        assertEquals(1, calls(node));
    }

    @Test
    void aTimePassedThatStartsAnew() {
        assertEquals(Set.of("Overlay.counter"), taken(mod("I", n -> method(n, "overlay", HUD, m -> {
            add(m, 1);
            when(m, 100, IF_ICMPLE, () -> set(m, 0));
        }))));
        // zero after the step is met once: the step stands behind the question for more than zero
        assertEquals(Set.of("Overlay.counter"), taken(mod("I", n -> {
            method(n, "start", "()V", m -> set(m, 50));
            method(n, "overlay", HUD, m -> when(m, 0, IFLE, () -> {
                add(m, -1);
                when(m, 0, IFNE, () -> m.visitMethodInsn(INVOKESTATIC, "java/lang/System", "gc", "()V", false));
            }));
        })));
    }

    /** The oldest message goes when its time is up. */
    @Test
    void aMessageLeavesItsList() {
        assertEquals(Set.of("Overlay.counter"), taken(mod("I", n -> {
            n.visitField(ACC_STATIC, "messages", "Ljava/util/List;", null, null).visitEnd();
            method(n, "overlay", HUD, m -> {
                add(m, 1);
                when(m, 100, IF_ICMPLE, () -> {
                    m.visitFieldInsn(GETSTATIC, C, "messages", "Ljava/util/List;");
                    m.visitInsn(ICONST_0);
                    m.visitMethodInsn(INVOKEINTERFACE, "java/util/List", "remove", "(I)Ljava/lang/Object;", true);
                    m.visitInsn(POP);
                    set(m, 0);
                });
            });
        })));
    }

    private static void left(String why, Consumer<ClassNode> body) {
        ClassNode node = mod("I", body);
        assertEquals(Set.of(), taken(node), why);
        assertEquals(0, calls(node), why);
    }

    @Test
    void whatIsNoTimeIsLeft() {
        Consumer<MethodNode> time = m -> { add(m, 1); when(m, 100, IF_ICMPLE, () -> set(m, 0)); };
        left("set back in each frame", n -> method(n, "overlay", HUD, m -> { set(m, 0); time.accept(m); }));
        left("counted in a loop", n -> method(n, "overlay", HUD, m -> {
            Label again = new Label();
            m.visitLabel(again);
            time.accept(m);
            m.visitFieldInsn(GETSTATIC, C, "list", "[I");
            m.visitJumpInsn(IFNULL, again);
        }));
        left("the method that counts is called in a loop", n -> {
            method(n, "overlay", HUD, m -> {
                Label again = new Label();
                m.visitLabel(again);
                m.visitMethodInsn(INVOKESTATIC, C, "count", "()V", false);
                m.visitFieldInsn(GETSTATIC, C, "list", "[I");
                m.visitJumpInsn(IFNULL, again);
            });
            method(n, "count", "()V", time);
        });
        left("both ways: a page or a depth", n -> method(n, "overlay", HUD, m -> { time.accept(m); when(m, 5, IF_ICMPLE, () -> add(m, -1)); }));
        left("a place in a list", n -> method(n, "overlay", HUD, m -> {
            time.accept(m);
            m.visitFieldInsn(GETSTATIC, C, "list", "[I");
            m.visitFieldInsn(GETSTATIC, C, "counter", "I");
            m.visitInsn(IALOAD);
            m.visitInsn(POP);
        }));
        left("asked for one certain number: met again in the frames that do not count", n -> method(n, "overlay", HUD, m -> {
            time.accept(m);
            when(m, 20, IF_ICMPNE, () -> m.visitMethodInsn(INVOKESTATIC, "java/lang/System", "gc", "()V", false));
        }));
        left("never set back: a number of frames", n -> method(n, "overlay", HUD, m -> { add(m, 1); when(m, 5, IF_ICMPLE, () -> { }); }));
        left("a clock beside it", n -> method(n, "overlay", HUD, m -> {
            m.visitMethodInsn(INVOKESTATIC, "java/lang/System", "nanoTime", "()J", false);
            m.visitInsn(POP2);
            time.accept(m);
        }));
        left("a key press", n -> method(n, "overlay", HUD, m -> {
            m.visitMethodInsn(INVOKESTATIC, "org/lwjgl/input/Keyboard", "getEventKeyState", "()Z", false);
            m.visitInsn(POP);
            time.accept(m);
        }));
        left("the ticks count it too", n -> {
            method(n, "onTick", "()V", m -> m.visitMethodInsn(INVOKESTATIC, C, "count", "()V", false));
            method(n, "overlay", HUD, m -> m.visitMethodInsn(INVOKESTATIC, C, "count", "()V", false));
            method(n, "count", "()V", time);
        });
        left("once for each tick: the time is noted down", n -> {
            n.visitField(ACC_STATIC, "now", "J", null, null).visitEnd();
            n.visitField(ACC_STATIC, "last", "J", null, null).visitEnd();
            method(n, "overlay", HUD, m -> changed(m, () -> time.accept(m)));
        });
        left("once for each tick: called so", n -> {
            n.visitField(ACC_STATIC, "now", "J", null, null).visitEnd();
            n.visitField(ACC_STATIC, "last", "J", null, null).visitEnd();
            method(n, "overlay", HUD, m -> changed(m, () -> m.visitMethodInsn(INVOKESTATIC, C, "count", "()V", false)));
            method(n, "count", "()V", time);
        });
        left("once for each tick: a flag of the ticks, and a return without it", n -> {
            n.visitField(ACC_STATIC, "ticked", "Z", null, null).visitEnd();
            method(n, "overlay", HUD, m -> {
                Label on = new Label();
                m.visitFieldInsn(GETSTATIC, C, "ticked", "Z");
                m.visitJumpInsn(IFNE, on);
                m.visitInsn(RETURN);
                m.visitLabel(on);
                m.visitInsn(ICONST_0);
                m.visitFieldInsn(PUTSTATIC, C, "ticked", "Z");
                time.accept(m);
            });
        });
        left("once for each press, asked behind two other questions", n -> {
            n.visitField(ACC_STATIC, "changed", "Z", null, null).visitEnd();
            n.visitField(ACC_STATIC, "shown", "Z", null, null).visitEnd();
            method(n, "overlay", HUD, m -> {
                Label past = new Label();
                m.visitFieldInsn(GETSTATIC, C, "changed", "Z");
                m.visitJumpInsn(IFNE, past);
                m.visitFieldInsn(GETSTATIC, C, "shown", "Z");
                m.visitJumpInsn(IFEQ, past);
                time.accept(m);
                m.visitInsn(ICONST_1);
                m.visitFieldInsn(PUTSTATIC, C, "changed", "Z");
                m.visitLabel(past);
            });
        });
        left("once for each game tick, followed step by step", n -> {
            n.visitField(ACC_STATIC, "last", "I", null, null).visitEnd();
            method(n, "overlay", HUD, m -> {
                Label past = new Label();
                m.visitFieldInsn(GETSTATIC, C, "last", "I");
                m.visitMethodInsn(INVOKESTATIC, "mod/Ticks", "now", "()I", false);
                m.visitJumpInsn(IF_ICMPGE, past);
                m.visitFieldInsn(GETSTATIC, C, "last", "I");
                m.visitInsn(ICONST_1);
                m.visitInsn(IADD);
                m.visitFieldInsn(PUTSTATIC, C, "last", "I");
                time.accept(m);
                m.visitLabel(past);
            });
        });
        left("a list grows by it", n -> {
            method(n, "grow", "()V", m -> {
                m.visitTypeInsn(NEW, "java/util/ArrayList");
                m.visitInsn(DUP);
                m.visitMethodInsn(INVOKESPECIAL, "java/util/ArrayList", "<init>", "()V", false);
                m.visitLdcInsn("part");
                m.visitMethodInsn(INVOKEVIRTUAL, "java/util/ArrayList", "add", "(Ljava/lang/Object;)Z", false);
                m.visitInsn(POP);
                set(m, 0);
            });
            method(n, "begin", "()V", m -> m.visitMethodInsn(INVOKESTATIC, C, "grow", "()V", false)); // run by others too
            method(n, "overlay", HUD, m -> {
                add(m, 1);
                when(m, 20, IF_ICMPLE, () -> m.visitMethodInsn(INVOKESTATIC, C, "grow", "()V", false));
            });
        });
        left("something is looked up by it", n -> method(n, "overlay", HUD, m -> {
            time.accept(m);
            m.visitFieldInsn(GETSTATIC, C, "counter", "I");
            m.visitMethodInsn(INVOKESTATIC, "mod/Places", "at", "(I)Lmod/Place;", false);
            m.visitInsn(POP);
        }));
        left("so many things are drawn", n -> {
            method(n, "start", "()V", m -> set(m, 12));
            method(n, "overlay", HUD, m -> {
                when(m, 9, IF_ICMPLT, () -> add(m, -1));
                Label again = new Label(), end = new Label();
                m.visitInsn(ICONST_0);
                m.visitVarInsn(ISTORE, 1);
                m.visitLabel(again);
                m.visitVarInsn(ILOAD, 1);
                m.visitFieldInsn(GETSTATIC, C, "counter", "I");
                m.visitJumpInsn(IF_ICMPGE, end);
                m.visitIincInsn(1, 1);
                m.visitJumpInsn(GOTO, again);
                m.visitLabel(end);
            });
        });
        left("a click takes from it too", n -> {
            method(n, "clicked", "()V", m -> { set(m, 9); add(m, -1); });
            method(n, "overlay", HUD, m -> when(m, 0, IFLE, () -> add(m, -1)));
        });
        left("not drawn at all", n -> method(n, "onTick", "()V", time));
    }

    /** The same number stands in two or three frames then, and what runs at it once would run in each. */
    @Test
    void whatIsAskedForOneNumberInAnyFormIsLeft() {
        Consumer<MethodNode> time = m -> { add(m, 1); when(m, 100, IF_ICMPLE, () -> set(m, 0)); };
        Consumer<MethodNode> read = m -> m.visitFieldInsn(GETSTATIC, C, "counter", "I"), sound = m -> m.visitMethodInsn(INVOKESTATIC, "java/lang/System", "gc", "()V", false);
        left("by a switch", n -> method(n, "overlay", HUD, m -> {
            time.accept(m);
            Label at = new Label(), past = new Label();
            read.accept(m);
            m.visitTableSwitchInsn(20, 20, past, at);
            m.visitLabel(at);
            sound.accept(m);
            m.visitLabel(past);
        }));
        left("by a switch with far numbers, on a copy", n -> method(n, "overlay", HUD, m -> {
            time.accept(m);
            Label at = new Label(), past = new Label();
            read.accept(m);
            m.visitVarInsn(ISTORE, 2);
            m.visitVarInsn(ILOAD, 2);
            m.visitLookupSwitchInsn(past, new int[] {5, 90}, new Label[] {at, at});
            m.visitLabel(at);
            sound.accept(m);
            m.visitLabel(past);
        }));
        left("on a copy of a copy", n -> method(n, "overlay", HUD, m -> {
            time.accept(m);
            read.accept(m);
            m.visitVarInsn(ISTORE, 2);
            m.visitVarInsn(ILOAD, 2);
            m.visitVarInsn(ISTORE, 3);
            asked(m, () -> m.visitVarInsn(ILOAD, 3), 20, sound);
        }));
        left("on the new value of a step", n -> method(n, "overlay", HUD, m -> {
            time.accept(m);
            read.accept(m);
            m.visitInsn(ICONST_1);
            m.visitInsn(IADD);
            m.visitInsn(DUP);
            m.visitFieldInsn(PUTSTATIC, C, "counter", "I");
            m.visitVarInsn(ISTORE, 2);
            asked(m, () -> m.visitVarInsn(ILOAD, 2), 20, sound);
        }));
        left("one less, every tenth", n -> method(n, "overlay", HUD, m -> {
            time.accept(m);
            Label past = new Label();
            read.accept(m);
            m.visitInsn(ICONST_1);
            m.visitInsn(ISUB);
            m.visitVarInsn(ISTORE, 2);
            m.visitVarInsn(ILOAD, 2);
            m.visitIntInsn(BIPUSH, 10);
            m.visitInsn(IREM);
            m.visitJumpInsn(IFNE, past);
            sound.accept(m);
            m.visitLabel(past);
        }));
        left("through a method that answers with it", n -> {
            MethodNode get = (MethodNode) n.visitMethod(ACC_STATIC, "time", "()I", null, null);
            read.accept(get);
            get.visitInsn(IRETURN);
            get.visitMaxs(6, 6);
            method(n, "overlay", HUD, m -> {
                time.accept(m);
                asked(m, () -> m.visitMethodInsn(INVOKESTATIC, C, "time", "()I", false), 20, sound);
            });
        });
        // a copy that is asked for more or less, and a variable that holds something else by then, say nothing
        assertEquals(Set.of("Overlay.counter"), taken(mod("I", n -> method(n, "overlay", HUD, m -> {
            time.accept(m);
            Label past = new Label();
            read.accept(m);
            m.visitVarInsn(ISTORE, 2);
            m.visitVarInsn(ILOAD, 2);
            m.visitIntInsn(BIPUSH, 20);
            m.visitJumpInsn(IF_ICMPLT, past);
            sound.accept(m);
            m.visitLabel(past);
            m.visitInsn(ICONST_3);
            m.visitVarInsn(ISTORE, 2);
            asked(m, () -> m.visitVarInsn(ILOAD, 2), 20, sound);
        }))));
    }

    private static void asked(MethodNode m, Runnable value, int number, Consumer<MethodNode> then) {
        Label past = new Label();
        value.run();
        m.visitIntInsn(BIPUSH, number);
        m.visitJumpInsn(IF_ICMPNE, past);
        then.accept(m);
        m.visitLabel(past);
    }

    /** {@code if (now != last) { last = now; then }}. */
    private static void changed(MethodNode m, Runnable then) {
        Label past = new Label();
        m.visitFieldInsn(GETSTATIC, C, "now", "J");
        m.visitFieldInsn(GETSTATIC, C, "last", "J");
        m.visitInsn(LCMP);
        m.visitJumpInsn(IFEQ, past);
        m.visitFieldInsn(GETSTATIC, C, "now", "J");
        m.visitFieldInsn(PUTSTATIC, C, "last", "J");
        then.run();
        m.visitLabel(past);
    }

    /** A flag that stays up for the whole of an animation is no such thing. */
    @Test
    void aFlagThatEndsWithTheTimeStaysATime() {
        assertEquals(Set.of("Overlay.counter"), taken(mod("I", n -> {
            n.visitField(ACC_STATIC, "opening", "Z", null, null).visitEnd();
            method(n, "overlay", HUD, m -> {
                Label past = new Label();
                m.visitFieldInsn(GETSTATIC, C, "opening", "Z");
                m.visitJumpInsn(IFEQ, past);
                add(m, 1);
                when(m, 20, IF_ICMPLE, () -> {
                    set(m, 0);
                    m.visitInsn(ICONST_0);
                    m.visitFieldInsn(PUTSTATIC, C, "opening", "Z");
                });
                m.visitLabel(past);
            });
        })));
    }
}
