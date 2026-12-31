package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

class HandledClicks1165PassTest {
    private static final String SCREEN = "Lnet/neoforged/neoforge/client/event/ScreenEvent";

    private static MethodNode method(int access, String name, String desc) {
        MethodNode method = new MethodNode(access, name, desc, null, null);
        method.instructions.add(new InsnNode(Opcodes.RETURN));
        return method;
    }

    /** The slot of the event the guard asks about, -1 without a guard. */
    private static int guarded(MethodNode method) {
        return method.instructions.getFirst() instanceof VarInsnNode load && load.getNext() instanceof MethodInsnNode ask && ask.name.equals("clickHandled") ? load.var : -1;
    }

    @Test
    void listenersOfTheEventsAfterAClickAreGuarded() {
        ClassNode node = new ClassNode();
        node.methods.add(method(Opcodes.ACC_PUBLIC, "pressed", "(" + SCREEN + "$MouseButtonPressed$Post;)V"));
        node.methods.add(method(Opcodes.ACC_STATIC, "released", "(" + SCREEN + "$MouseButtonReleased$Post;)V"));
        node.methods.add(method(Opcodes.ACC_STATIC, "lambda$1", "(JLjava/lang/Object;" + SCREEN + ";)V"));
        node.methods.add(method(Opcodes.ACC_PUBLIC, "before", "(" + SCREEN + "$MouseButtonPressed$Pre;)V"));
        node.methods.add(method(Opcodes.ACC_PUBLIC, "drawn", "(" + SCREEN + "$Render$Post;)V"));
        node.methods.add(method(Opcodes.ACC_PUBLIC, "<init>", "(" + SCREEN + ";)V"));
        node.methods.add(new MethodNode(Opcodes.ACC_ABSTRACT, "none", "(" + SCREEN + ";)V", null, null));
        assertEquals(3, HandledClicks1165Pass.apply(node));
        assertEquals(java.util.List.of(1, 0, 3, -1, -1, -1), node.methods.subList(0, 6).stream().map(HandledClicks1165PassTest::guarded).toList());
    }
}
