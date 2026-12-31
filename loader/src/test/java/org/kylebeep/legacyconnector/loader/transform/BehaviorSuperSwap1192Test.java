package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;

/** A mod's subclass of a brain behavior that is a factory today moves onto the layer's stand-in; other uses of the factory class stay. */
class BehaviorSuperSwap1192Test {

    private static final String STROLL = "net/minecraft/world/entity/ai/behavior/RandomStroll";
    private static final String STAND_IN = "org/kylebeep/legacyconnector/v1_19_2/migrate/LegacyRandomStroll1192";
    private static final String CHECK = "(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/PathfinderMob;)Z";

    private static ClassNode subclass(String superName) {
        ClassNode node = new ClassNode();
        node.name = "mod/StrollTask";
        node.superName = superName;
        MethodNode init = new MethodNode(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        init.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, STROLL, "<init>", "(F)V", false));
        MethodNode check = new MethodNode(Opcodes.ACC_PROTECTED, "checkExtraStartConditions", CHECK, null, null);
        check.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, STROLL, "checkExtraStartConditions", CHECK, false));
        check.instructions.add(new FieldInsnNode(Opcodes.GETFIELD, STROLL, "maxHorizontalDistance", "I"));
        // not the superclass: another stroll made with the old constructor, which its own row turns into the factory
        MethodNode other = new MethodNode(Opcodes.ACC_STATIC, "other", "()V", null, null);
        other.instructions.add(new TypeInsnNode(Opcodes.NEW, STROLL));
        other.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, STROLL, "stroll", "(F)Lnet/minecraft/world/entity/ai/behavior/OneShot;", false));
        node.methods.addAll(List.of(init, check, other));
        return node;
    }

    private static List<String> owners(ClassNode node, String method) {
        List<String> out = new ArrayList<>();
        for (MethodNode m : node.methods) {
            if (!m.name.equals(method)) continue;
            for (AbstractInsnNode in : m.instructions) {
                if (in instanceof MethodInsnNode call) out.add(call.owner);
                else if (in instanceof FieldInsnNode field) out.add(field.owner);
                else if (in instanceof TypeInsnNode type) out.add(type.desc);
            }
        }
        return out;
    }

    @Test
    void theSuperclassAndItsSuperCallsMove() {
        ClassNode node = subclass(STROLL);
        Mc1201Migration.Counts counts = new Mc1201Migration.Counts();
        Mc1201Migration.swapBehaviorSuper(node, counts);
        assertEquals(STAND_IN, node.superName);
        assertEquals(List.of(STAND_IN), owners(node, "<init>"));
        assertEquals(List.of(STAND_IN, STAND_IN), owners(node, "checkExtraStartConditions"), "the super call and the inherited field");
        assertEquals(1, counts.standInSuperCalls.size(), "the call rows leave the super call alone");
    }

    @Test
    void aStrollMadeElsewhereStays() {
        ClassNode node = subclass(STROLL);
        Mc1201Migration.swapBehaviorSuper(node, new Mc1201Migration.Counts());
        assertEquals(List.of(STROLL, STROLL), owners(node, "other"));
    }

    /** 1.20.1: the class was a factory already, which a mod's own factory extends for its static methods. */
    @Test
    void aFactoryOfTheModsOwnVersionStays() {
        ClassNode node = subclass(STROLL);
        node.methods.getFirst().instructions.clear();
        node.methods.getFirst().instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, STROLL, "<init>", "()V", false));
        Mc1201Migration.Counts counts = new Mc1201Migration.Counts();
        Mc1201Migration.swapBehaviorSuper(node, counts);
        assertEquals(STROLL, node.superName);
        assertEquals(List.of(STROLL), owners(node, "<init>"));
        assertEquals(0, counts.standInSuperCalls.size());
    }

    @Test
    void aClassWithAnotherSuperclassIsLeftAlone() {
        ClassNode node = subclass("java/lang/Object");
        Mc1201Migration.swapBehaviorSuper(node, new Mc1201Migration.Counts());
        assertEquals("java/lang/Object", node.superName);
        assertEquals(List.of(STROLL), owners(node, "<init>"));
    }
}
