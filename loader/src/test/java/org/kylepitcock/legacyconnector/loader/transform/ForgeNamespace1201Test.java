package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Issue 577: a template-structure library initialised its own registries on the first {@code RegisterEvent} whose registry is in the {@code forge}
 * namespace; NeoForge's registries are under {@code neoforge}, so the registries stayed empty and every structure lost its pieces' behaviour.
 */
class ForgeNamespace1201Test implements Opcodes {
    private static final String LOC = "net/minecraft/resources/ResourceLocation";

    private static MethodNode method(ClassNode n, String name, boolean literalFirst, String literal, boolean objects) {
        MethodNode m = new MethodNode(ACC_STATIC, name, "(L" + LOC + ";)Z", null, null);
        if (literalFirst) m.instructions.add(new LdcInsnNode(literal));
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, LOC, "getNamespace", "()Ljava/lang/String;", false));
        if (!literalFirst) m.instructions.add(new LdcInsnNode(literal));
        if (objects) m.instructions.add(new MethodInsnNode(INVOKESTATIC, "java/util/Objects", "equals", "(Ljava/lang/Object;Ljava/lang/Object;)Z", false));
        else m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, "java/lang/String", "equals", "(Ljava/lang/Object;)Z", false));
        m.instructions.add(new InsnNode(IRETURN));
        m.maxStack = 2;
        m.maxLocals = 1;
        n.methods.add(m);
        return m;
    }

    private static long helperCalls(MethodNode m) {
        long c = 0;
        for (AbstractInsnNode i : m.instructions)
            if (i instanceof MethodInsnNode mi && mi.owner.equals(ForgeNamespace1201.HELPER) && mi.getOpcode() == INVOKESTATIC) c++;
        return c;
    }

    @Test
    void comparisonsWithTheForgeNamespaceGoThroughTheHelper() {
        ClassNode n = new ClassNode();
        n.version = V17;
        n.name = "m/Registries";
        n.superName = "java/lang/Object";
        MethodNode literalFirst = method(n, "a", true, "forge", false);
        MethodNode namespaceFirst = method(n, "b", false, "forge", false);
        MethodNode objects = method(n, "c", true, "forge", true);
        MethodNode other = method(n, "d", true, "minecraft", false);
        assertEquals(3, ForgeNamespace1201.apply(n));
        assertEquals(1, helperCalls(literalFirst));
        assertEquals(1, helperCalls(namespaceFirst));
        assertEquals(1, helperCalls(objects));
        assertEquals(0, helperCalls(other), "another namespace keeps its plain comparison");
    }
}
