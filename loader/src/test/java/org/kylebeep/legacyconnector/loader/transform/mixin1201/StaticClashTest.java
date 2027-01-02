package org.kylebeep.legacyconnector.loader.transform.mixin1201;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

class StaticClashTest {
    private static MethodNode method(int access, String name) {
        MethodNode m = new MethodNode(access, name, "()V", null, null);
        m.instructions.add(new InsnNode(Opcodes.RETURN));
        return m;
    }

    /** An added instance method over a static one of the game is renamed with its calls; shadows and methods of the same kind stay. */
    @Test
    void anAddedMethodOfTheOtherKindIsRenamed() {
        ClassNode mixin = new ClassNode();
        mixin.name = "mod/mixin/ThingMixin";
        MethodNode added = method(Opcodes.ACC_PUBLIC, "process");
        MethodNode shadow = method(Opcodes.ACC_PUBLIC, "shadowed");
        shadow.visibleAnnotations = new ArrayList<>(List.of(new AnnotationNode("Lorg/spongepowered/asm/mixin/Shadow;")));
        MethodNode same = method(Opcodes.ACC_PUBLIC, "tick");
        MethodNode caller = method(Opcodes.ACC_PUBLIC, "run");
        caller.instructions.insert(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, mixin.name, "process", "()V", false));
        mixin.methods.addAll(List.of(added, shadow, same, caller));
        List<String> notes = new ArrayList<>();
        int n = StaticClash.apply(mixin, List.of("game/Thing"),
                (owner, method) -> method.equals("process()V") || method.equals("shadowed()V") ? Boolean.TRUE : method.equals("tick()V") ? Boolean.FALSE : null,
                notes);
        assertEquals(1, n);
        assertEquals("process$legacyconnector", added.name);
        assertEquals("shadowed", shadow.name);
        assertEquals("tick", same.name);
        assertEquals("process$legacyconnector", ((MethodInsnNode) caller.instructions.getFirst()).name);
        assertEquals(1, notes.size());
    }

    /** A shadow follows the game's staticness, and the calls get or lose the receiver. */
    @Test
    void shadowsThatChangedStaticnessAreFollowed() {
        ClassNode mixin = new ClassNode();
        mixin.name = "mod/mixin/ThingMixin";
        MethodNode gained = new MethodNode(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC, "gained", "(IJ)V", null, null);
        MethodNode lost = new MethodNode(Opcodes.ACC_PROTECTED | Opcodes.ACC_ABSTRACT, "lost", "(I)V", null, null);
        for (MethodNode m : List.of(gained, lost)) {
            m.visibleAnnotations = new ArrayList<>(List.of(new AnnotationNode("Lorg/spongepowered/asm/mixin/Shadow;")));
        }
        MethodNode caller = method(Opcodes.ACC_PUBLIC, "run");
        caller.instructions.clear();
        caller.instructions.add(new InsnNode(Opcodes.ICONST_1));
        caller.instructions.add(new InsnNode(Opcodes.LCONST_0));
        MethodInsnNode toInstance = new MethodInsnNode(Opcodes.INVOKESTATIC, mixin.name, "gained", "(IJ)V", false);
        caller.instructions.add(toInstance);
        caller.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        caller.instructions.add(new InsnNode(Opcodes.ICONST_2));
        MethodInsnNode toStatic = new MethodInsnNode(Opcodes.INVOKEVIRTUAL, mixin.name, "lost", "(I)V", false);
        caller.instructions.add(toStatic);
        caller.instructions.add(new InsnNode(Opcodes.RETURN));
        caller.maxLocals = 1;
        caller.maxStack = 3;
        mixin.methods.addAll(List.of(gained, lost, caller));
        int n = StaticClash.shadows(mixin, List.of("game/Thing"), (owner, method) -> method.startsWith("lost"), new ArrayList<>());
        assertEquals(2, n);
        assertEquals(Opcodes.INVOKEVIRTUAL, toInstance.getOpcode());
        assertEquals(Opcodes.INVOKESTATIC, toStatic.getOpcode());
        assertEquals(0, gained.access & Opcodes.ACC_STATIC);
        assertEquals(Opcodes.ACC_STATIC, lost.access & (Opcodes.ACC_STATIC | Opcodes.ACC_ABSTRACT));
        assertEquals(5, caller.maxLocals);
        // the receiver goes under the first argument; the dropped one is popped
        assertEquals(Opcodes.ALOAD, toInstance.getPrevious().getPrevious().getPrevious().getOpcode());
        assertEquals(Opcodes.POP, toStatic.getPrevious().getPrevious().getOpcode());
    }
}
