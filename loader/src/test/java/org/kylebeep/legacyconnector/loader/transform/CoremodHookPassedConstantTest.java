package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * A constant a transformer pushes as an argument of its own hook (an id that tells one hook method which place called it) is no constant of the patched method:
 * the hook is keyed by where it sits, and the constant goes with it. A hook that adjusts a constant of the method keeps the constant's key.
 */
class CoremodHookPassedConstantTest {
    /** Classes of both versions; the scan is the same for both. */
    private static final String[] OWNERS = {"net/minecraft/tileentity/TileEntityFurnace", "net/minecraft/inventory/ContainerWorkbench"};
    private static final String METHOD = "func_100000_x";

    private static ClassNode node(String owner, String desc, Consumer<MethodNode> body) {
        ClassNode n = new ClassNode();
        n.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC, owner, null, "java/lang/Object", null);
        MethodNode m = (MethodNode) n.visitMethod(Opcodes.ACC_PUBLIC, METHOD, desc, null, null);
        body.accept(m);
        return n;
    }

    private static CoremodHookDiscovery.Hook one(String owner, String desc, Consumer<MethodNode> before, Consumer<MethodNode> after) {
        List<CoremodHookDiscovery.Hook> hooks = CoremodHookDiscovery.hooks(node(owner, desc, before), node(owner, desc, after));
        assertEquals(1, hooks.size(), hooks.toString());
        return hooks.getFirst();
    }

    private static void call(MethodNode m, String name, String desc) {
        m.visitMethodInsn(Opcodes.INVOKESTATIC, "mod/Hooks", name, desc, false);
    }

    private static void game(MethodNode m) {
        m.visitVarInsn(Opcodes.ALOAD, 1);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "net/minecraft/world/World", "func_100001_y", "()V", false);
    }

    @Test
    void aHookGivenAnIdAtTheHeadIsAtTheHead() {
        for (String owner : OWNERS) {
            var h = one(owner, "(Lnet/minecraft/world/World;)V", m -> {
                game(m);
                m.visitInsn(Opcodes.RETURN);
            }, m -> {
                m.visitVarInsn(Opcodes.ALOAD, 0);
                m.visitInsn(Opcodes.ICONST_3);
                call(m, "at", "(Ljava/lang/Object;I)V");
                game(m);
                m.visitInsn(Opcodes.RETURN);
            });
            assertEquals(owner + "." + METHOD + "(Lnet/minecraft/world/World;)V#head", h.site());
            assertEquals("3", h.pushed());
            assertEquals(owner + "." + METHOD + "(Lnet/minecraft/world/World;)V#const:3", h.raw(), "places written for the old key keep the hook");
        }
    }

    @Test
    void aHookGivenAnIdAtTheEndIsAtTheEnd() {
        var h = one(OWNERS[1], "(Lnet/minecraft/world/World;)Z", m -> {
            game(m);
            m.visitVarInsn(Opcodes.ILOAD, 2);
            m.visitInsn(Opcodes.IRETURN);
        }, m -> {
            game(m);
            m.visitVarInsn(Opcodes.ILOAD, 2);
            m.visitIntInsn(Opcodes.BIPUSH, 12);
            call(m, "filter", "(ZI)Z");
            m.visitInsn(Opcodes.IRETURN);
        });
        assertEquals(OWNERS[1] + "." + METHOD + "(Lnet/minecraft/world/World;)Z#tail", h.site());
        assertEquals("12", h.pushed());
    }

    /** The method goes on with the same constant, so the diff starts the edit with the call and ends it with the constant. */
    @Test
    void theSameConstantRightAfterTheInsertionDoesNotHideTheArgument() {
        var h = one(OWNERS[0], "(Lnet/minecraft/world/World;)Z", m -> {
            game(m);
            m.visitInsn(Opcodes.ICONST_1);
            m.visitInsn(Opcodes.IRETURN);
        }, m -> {
            game(m);
            m.visitInsn(Opcodes.ICONST_1);
            call(m, "at", "(I)V");
            m.visitInsn(Opcodes.ICONST_1);
            m.visitInsn(Opcodes.IRETURN);
        });
        assertEquals(OWNERS[0] + "." + METHOD + "(Lnet/minecraft/world/World;)Z#after:invokevirtual net/minecraft/world/World.func_100001_y()V", h.site());
        assertEquals("1", h.pushed());
    }

    @Test
    void severalConstantsAndTextsAreKept() {
        var h = one(OWNERS[0], "(Lnet/minecraft/world/World;)V", m -> {
            game(m);
            m.visitInsn(Opcodes.RETURN);
        }, m -> {
            m.visitVarInsn(Opcodes.ALOAD, 0);
            m.visitInsn(Opcodes.ICONST_M1);
            m.visitLdcInsn(0.5F);
            m.visitLdcInsn("a\tb c");
            call(m, "at", "(Ljava/lang/Object;IFLjava/lang/String;)V");
            game(m);
            m.visitInsn(Opcodes.RETURN);
        });
        assertEquals("-1 0.5 \"a%09b+c", h.pushed());
    }

    @Test
    void aHookThatAdjustsTheMethodsNumberKeepsItsKey() {
        var h = one(OWNERS[0], "()D", m -> {
            m.visitLdcInsn(0.08D);
            m.visitInsn(Opcodes.DRETURN);
        }, m -> {
            m.visitLdcInsn(0.08D);
            call(m, "adjust", "(D)D");
            m.visitInsn(Opcodes.DRETURN);
        });
        assertEquals(OWNERS[0] + "." + METHOD + "()D#const:0.08", h.site());
        assertEquals("", h.pushed());
        // the number dropped and given to the hook once more
        h = one(OWNERS[0], "()D", m -> {
            m.visitLdcInsn(0.08D);
            m.visitInsn(Opcodes.DRETURN);
        }, m -> {
            m.visitLdcInsn(0.08D);
            m.visitInsn(Opcodes.POP2);
            m.visitVarInsn(Opcodes.ALOAD, 0);
            m.visitLdcInsn(0.08D);
            call(m, "adjust", "(Ljava/lang/Object;D)D");
            m.visitInsn(Opcodes.DRETURN);
        });
        assertEquals(OWNERS[0] + "." + METHOD + "()D#const:0.08", h.site());
        assertEquals("", h.pushed());
    }

    /** The transformer rewrote the code around the method's number: the number is only moved, and a place offers the current one. */
    @Test
    void aNumberTheEditOnlyMovedIsNotPassed() {
        var h = one(OWNERS[0], "()D", m -> {
            m.visitLdcInsn(0.08D);
            m.visitVarInsn(Opcodes.ALOAD, 0);
            m.visitFieldInsn(Opcodes.GETFIELD, OWNERS[0], "field_100002_z", "D");
            m.visitInsn(Opcodes.DMUL);
            m.visitInsn(Opcodes.DRETURN);
        }, m -> {
            m.visitVarInsn(Opcodes.ALOAD, 0);
            m.visitFieldInsn(Opcodes.GETFIELD, OWNERS[0], "field_100002_z", "D");
            m.visitLdcInsn(0.08D);
            call(m, "adjust", "(D)D");
            m.visitInsn(Opcodes.DMUL);
            m.visitInsn(Opcodes.DRETURN);
        });
        assertEquals(OWNERS[0] + "." + METHOD + "()D#const:0.08", h.site());
        assertEquals("", h.pushed());
    }
}
