package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** A value a coremod multiplies with a factor it asks for, through a helper of its own: {@code multiply(0.5F, factor(partialTicks))}. */
class CoremodHelperFactorTest {
    private static ClassNode renderer(boolean patched) {
        ClassNode node = new ClassNode();
        node.name = "net/minecraft/client/renderer/EntityRenderer";
        MethodNode method = new MethodNode(Opcodes.ACC_PRIVATE, "func_78475_f", "(F)V", null, null);
        InsnList code = method.instructions;
        code.add(new VarInsnNode(Opcodes.FLOAD, 2));
        code.add(new LdcInsnNode(0.5F));
        if (patched) {
            code.add(new VarInsnNode(Opcodes.FLOAD, 1));
            code.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "example/Hooks", "factor", "(F)F", false));
            code.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "example/Helper", "multiply", "(FF)F", false));
        }
        code.add(new InsnNode(Opcodes.FMUL));
        code.add(new InsnNode(Opcodes.RETURN));
        node.methods = new java.util.ArrayList<>(List.of(method));
        return node;
    }

    @Test
    void theFactorIsNotTheValue() {
        var hooks = CoremodHookDiscovery.hooks(renderer(false), renderer(true));
        assertEquals("_own", hooks.stream().filter(h -> h.name().equals("factor")).findFirst().orElseThrow().combineOp());
        assertEquals("", hooks.stream().filter(h -> h.name().equals("multiply")).findFirst().orElseThrow().combineOp());
    }
}
