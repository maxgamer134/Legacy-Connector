package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Label;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;

/** A method a transformer makes return while a field it added is set is listed as a hook that cancels, answered by that field. */
class CoremodHookAddedFieldTest {
    private static final String OWNER = "net/minecraft/client/model/ModelBiped";

    private static ClassNode node(boolean added, boolean asks) {
        ClassNode n = new ClassNode();
        n.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC, OWNER, null, "java/lang/Object", null);
        if (added) n.visitField(Opcodes.ACC_PUBLIC, "stay", "Z", null, null);
        var m = n.visitMethod(Opcodes.ACC_PUBLIC, "func_100000_x", "(F)V", null, null);
        if (asks) {
            Label on = new Label();
            m.visitVarInsn(Opcodes.ALOAD, 0);
            m.visitFieldInsn(Opcodes.GETFIELD, OWNER, "stay", "Z");
            m.visitJumpInsn(Opcodes.IFEQ, on);
            m.visitInsn(Opcodes.RETURN);
            m.visitLabel(on);
        }
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitVarInsn(Opcodes.FLOAD, 1);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, OWNER, "func_100001_y", "(F)V", false);
        m.visitInsn(Opcodes.RETURN);
        return n;
    }

    @Test
    void theFieldIsListedAsTheAnswer() {
        var hooks = CoremodHookDiscovery.hooks(node(false, false), node(true, true));
        assertEquals(1, hooks.size(), hooks.toString());
        var hook = hooks.getFirst();
        assertEquals(List.of(OWNER + ".func_100000_x(F)V#head-cancel", OWNER, "stay", "Z", "added-field"),
                List.of(hook.site(), hook.owner(), hook.name(), hook.desc(), hook.combineOp()));
    }

    @Test
    void aFieldOfTheGameIsNoHook() {
        assertEquals(List.of(), CoremodHookDiscovery.hooks(node(true, false), node(true, true)));
        assertEquals(List.of(), CoremodHookDiscovery.hooks(node(true, true), node(true, true)));
    }
}
