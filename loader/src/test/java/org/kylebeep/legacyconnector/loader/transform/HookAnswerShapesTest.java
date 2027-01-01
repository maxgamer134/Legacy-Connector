package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.objectweb.asm.Label;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/** What a method returned on its hook's answer is listed the same however the coremod asks (a static method, its own object) and however it returns. */
class HookAnswerShapesTest {
    private static final String ITEM = "net/minecraft/entity/item/EntityItem", HANDLER = "mod/Handler", ASKED = "(L" + ITEM + ";)Z";

    enum Asked {
        STATIC(""), GETTER("instance:mod/Handler.get()Lmod/Handler; "), FIELD("instance:mod/Mod.handler:Lmod/Handler; ");

        final String op;

        Asked(String op) {
            this.op = op;
        }

        void call(MethodNode m) {
            if (this == GETTER) m.visitMethodInsn(Opcodes.INVOKESTATIC, HANDLER, "get", "()Lmod/Handler;", false);
            if (this == FIELD) m.visitFieldInsn(Opcodes.GETSTATIC, "mod/Mod", "handler", "Lmod/Handler;");
            m.visitVarInsn(Opcodes.ALOAD, 0);
            m.visitMethodInsn(this == STATIC ? Opcodes.INVOKESTATIC : Opcodes.INVOKEVIRTUAL, HANDLER, "mayNot", ASKED, false);
        }
    }

    private interface Use {
        void write(MethodNode m, Label stop);
    }

    private static CoremodHookDiscovery.Hook only(ClassNode[] both) {
        var hooks = CoremodHookDiscovery.hooks(both[0], both[1]);
        assertEquals(1, hooks.size(), hooks.toString());
        assertEquals("mayNot", hooks.getFirst().name());
        assertEquals(HANDLER, hooks.getFirst().owner());
        return hooks.getFirst();
    }

    private static MethodNode method(ClassNode[] both, int i, String name, String desc) {
        both[i] = new ClassNode();
        both[i].visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC, ITEM, null, "java/lang/Object", null);
        return (MethodNode) both[i].visitMethod(Opcodes.ACC_PUBLIC, name, desc, null, null);
    }

    /** {@code if (invulnerable()) return false; [stop]  age(); return true;} with the hook at the head. */
    private static String attacked(Asked asked, Use use) {
        ClassNode[] both = new ClassNode[2];
        for (int i = 0; i < 2; i++) {
            MethodNode m = method(both, i, "func_70097_a", "()Z");
            Label stop = new Label(), go = new Label();
            if (i == 1) {
                asked.call(m);
                use.write(m, stop);
            }
            m.visitVarInsn(Opcodes.ALOAD, 0);
            m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, ITEM, "func_85032_ar", "()Z", false);
            m.visitJumpInsn(Opcodes.IFEQ, go);
            m.visitLabel(stop);
            m.visitInsn(Opcodes.ICONST_0);
            m.visitInsn(Opcodes.IRETURN);
            m.visitLabel(go);
            m.visitVarInsn(Opcodes.ALOAD, 0);
            m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, ITEM, "func_70018_K", "()V", false);
            m.visitInsn(Opcodes.ICONST_1);
            m.visitInsn(Opcodes.IRETURN);
        }
        return only(both).combineOp();
    }

    private static Use returns(int over, int constant) {
        return (m, stop) -> {
            Label go = new Label();
            m.visitJumpInsn(over, go);
            m.visitInsn(constant);
            m.visitInsn(Opcodes.IRETURN);
            m.visitLabel(go);
        };
    }

    @ParameterizedTest
    @EnumSource(Asked.class)
    void aReturnOfItsOwn(Asked asked) {
        assertEquals(asked.op + "answers:true:0", attacked(asked, returns(Opcodes.IFEQ, Opcodes.ICONST_0)));
        assertEquals(asked.op + "answers:true:1", attacked(asked, returns(Opcodes.IFEQ, Opcodes.ICONST_1)));
    }

    @ParameterizedTest
    @EnumSource(Asked.class)
    void theConditionTheOtherWayRound(Asked asked) {
        assertEquals(asked.op + "answers:false:0", attacked(asked, returns(Opcodes.IFNE, Opcodes.ICONST_0)));
        assertEquals(asked.op + "answers:false:1", attacked(asked, returns(Opcodes.IFNE, Opcodes.ICONST_1)));
        // if (!hook ^ true) ...
        assertEquals(asked.op + "answers:false:0", attacked(asked, (m, stop) -> {
            m.visitInsn(Opcodes.ICONST_1);
            m.visitInsn(Opcodes.IXOR);
            returns(Opcodes.IFEQ, Opcodes.ICONST_0).write(m, stop);
        }));
    }

    @ParameterizedTest
    @EnumSource(Asked.class)
    void aJumpToAReturnTheMethodHas(Asked asked) {
        assertEquals(asked.op + "answers:true:0", attacked(asked, (m, stop) -> m.visitJumpInsn(Opcodes.IFNE, stop)));
        assertEquals(asked.op + "answers:false:0", attacked(asked, (m, stop) -> m.visitJumpInsn(Opcodes.IFEQ, stop)));
    }

    @ParameterizedTest
    @EnumSource(Asked.class)
    void theAnswerItselfAndItsOpposite(Asked asked) {
        assertEquals(asked.op + "answers:itself", attacked(asked, (m, stop) -> m.visitInsn(Opcodes.IRETURN)));
        for (boolean opposite : new boolean[] {false, true}) {
            assertEquals(asked.op + (opposite ? "answers:true:0,false:1" : "answers:itself"), attacked(asked, (m, stop) -> {
                Label no = new Label(), end = new Label();
                m.visitJumpInsn(opposite ? Opcodes.IFNE : Opcodes.IFEQ, no);
                m.visitInsn(Opcodes.ICONST_1);
                m.visitJumpInsn(Opcodes.GOTO, end);
                m.visitLabel(no);
                m.visitInsn(Opcodes.ICONST_0);
                m.visitLabel(end);
                m.visitInsn(Opcodes.IRETURN);
            }));
        }
    }

    /** An answer that decides something else than a return says nothing about it. */
    @ParameterizedTest
    @EnumSource(Asked.class)
    void anAnswerThatOnlyRunsSomething(Asked asked) {
        String op = attacked(asked, (m, stop) -> {
            Label go = new Label();
            m.visitJumpInsn(Opcodes.IFEQ, go);
            m.visitVarInsn(Opcodes.ALOAD, 0);
            m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, ITEM, "func_70106_y", "()V", false);
            m.visitLabel(go);
        });
        assertEquals(asked.op.trim(), op);
    }

    /** A method that only returns a constant: without the hook's return it goes on to its own. */
    @Test
    void theMethodsOwnConstantIsNoAnswer() {
        ClassNode[] both = new ClassNode[2];
        for (int i = 0; i < 2; i++) {
            MethodNode m = method(both, i, "func_1", "()Z");
            if (i == 1) {
                Asked.STATIC.call(m);
                returns(Opcodes.IFEQ, Opcodes.ICONST_0).write(m, null);
            }
            m.visitInsn(Opcodes.ICONST_1);
            m.visitInsn(Opcodes.IRETURN);
        }
        assertEquals("answers:true:0", only(both).combineOp());
    }

    /** In a method that returns nothing, or an object, the op says when the hook ends it: on true, or on false. */
    @ParameterizedTest
    @CsvSource({"V, true, true, ''", "V, false, true, ifne_return", "V, true, false, ''", "V, false, false, ifne_return",
        "Ljava/lang/Object;, true, false, ''", "Ljava/lang/Object;, false, false, ifne_return"})
    void aMethodThatReturnsNothingToDecide(String type, boolean on, boolean existing, String op) {
        for (Asked asked : Asked.values()) {
            ClassNode[] both = new ClassNode[2];
            for (int i = 0; i < 2; i++) {
                MethodNode m = method(both, i, "func_2", "()" + type);
                Label end = new Label(), go = new Label();
                if (i == 1) {
                    asked.call(m);
                    if (existing) {
                        m.visitJumpInsn(on ? Opcodes.IFNE : Opcodes.IFEQ, end);
                    } else {
                        m.visitJumpInsn(on ? Opcodes.IFEQ : Opcodes.IFNE, go);
                        if (!type.equals("V")) m.visitInsn(Opcodes.ACONST_NULL);
                        m.visitInsn(type.equals("V") ? Opcodes.RETURN : Opcodes.ARETURN);
                        m.visitLabel(go);
                    }
                }
                m.visitVarInsn(Opcodes.ALOAD, 0);
                m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, ITEM, "func_3", "()" + type, false);
                m.visitLabel(end);
                m.visitInsn(type.equals("V") ? Opcodes.RETURN : Opcodes.ARETURN);
            }
            assertEquals((asked.op + op).trim(), only(both).combineOp());
        }
    }
}
