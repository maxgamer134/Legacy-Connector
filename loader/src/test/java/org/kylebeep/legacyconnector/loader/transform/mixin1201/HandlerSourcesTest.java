package org.kylebeep.legacyconnector.loader.transform.mixin1201;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.objectweb.asm.Opcodes.*;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TryCatchBlockNode;
import org.objectweb.asm.tree.VarInsnNode;

class HandlerSourcesTest {
    /** A guard around a hook's body that hands the caught error to a report, straight off the stack or through a local. */
    private static ClassNode guarded(boolean throughLocal) {
        ClassNode n = new ClassNode();
        n.name = "mod/HookMixin";
        MethodNode m = new MethodNode(ACC_PRIVATE | ACC_STATIC, "hook", "()V", null, null);
        m.visibleAnnotations = List.of(new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/Inject;"));
        LabelNode start = new LabelNode(), end = new LabelNode(), handler = new LabelNode();
        m.instructions.add(start);
        m.instructions.add(new MethodInsnNode(INVOKESTATIC, "mod/Hooks", "run", "()V"));
        m.instructions.add(end);
        m.instructions.add(new InsnNode(RETURN));
        m.instructions.add(handler);
        if (throughLocal) {
            m.instructions.add(new VarInsnNode(ASTORE, 0));
            m.instructions.add(new VarInsnNode(ALOAD, 0));
        }
        m.instructions.add(new MethodInsnNode(INVOKESTATIC, "mod/Hooks", "report", "(Ljava/lang/Throwable;)V"));
        m.instructions.add(new InsnNode(RETURN));
        m.tryCatchBlocks.add(new TryCatchBlockNode(start, end, handler, "java/lang/Throwable"));
        m.maxStack = 1;
        m.maxLocals = 1;
        n.methods.add(m);
        return n;
    }

    @Test
    void aCaughtErrorPassedStraightOnIsFound() {
        assertEquals("mod/Hooks.report(Ljava/lang/Throwable;)V", HandlerSources.unsourced(guarded(false)).get("mod/HookMixin.hook"));
        assertTrue(HandlerSources.unsourced(guarded(true)).isEmpty());
    }
}
