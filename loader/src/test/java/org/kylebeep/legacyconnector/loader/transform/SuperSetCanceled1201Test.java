package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.objectweb.asm.Opcodes.*;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** {@code super.setCanceled} in a cancelable event's override sets the flag: the helper's virtual call would be the override again. */
class SuperSetCanceled1201Test {
    @Test
    void theSuperCallGoesToTheInterfaceDefault() {
        ClassNode node = new ClassNode();
        node.version = V17;
        node.access = ACC_PUBLIC;
        node.name = "test/HarvestEvent";
        node.superName = "net/neoforged/bus/api/Event";
        node.visibleAnnotations = new ArrayList<>(List.of(new AnnotationNode("Lnet/neoforged/bus/api/Cancelable;")));
        MethodNode m = new MethodNode(ACC_PUBLIC, "setCanceled", "(Z)V", null, null);
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new VarInsnNode(ILOAD, 1));
        m.instructions.add(new MethodInsnNode(INVOKESPECIAL, node.superName, "setCanceled", "(Z)V", false));
        m.instructions.add(new InsnNode(RETURN));
        m.maxLocals = 2;
        m.maxStack = 2;
        node.methods.add(m);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(node);

        ForgeApiRewrites1201.apply(node, name -> name.equals(node.name), null, h);

        List<String> calls = new ArrayList<>();
        for (var in : m.instructions) if (in instanceof MethodInsnNode c) calls.add(c.getOpcode() + " " + c.owner + " " + c.name + " " + c.itf);
        assertTrue(calls.contains(INVOKESPECIAL + " net/neoforged/bus/api/ICancellableEvent setCanceled true"), calls.toString());
        assertTrue(node.interfaces.contains("net/neoforged/bus/api/ICancellableEvent"), node.interfaces.toString());
    }
}
