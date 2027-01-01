package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * The fog of Darkness and Blindness names its effect: a {@code MobEffect} in 1.20.1, a {@code Holder} in 1.21.1. A mixin that adds its own
 * {@code isEnabled} to one of them asks itself for the effect, through the interface it implements; without the effect the fog never came.
 */
class EffectFogCalls1201Test implements Opcodes {
    private static final String FOG = "net/minecraft/client/renderer/FogRenderer$MobEffectFogFunction";
    private static final String OLD = "()Lnet/minecraft/world/effect/MobEffect;";

    @Test
    void aMixinAsksItsOwnFogForTheEffect() {
        ClassNode n = mixin();
        MethodNode enabled = method(n, "isEnabled", INVOKEVIRTUAL, n.name);
        assertAsksForTheHolder(n, enabled, n.name);
    }

    @Test
    void anotherClassAsksTheInterface() {
        ClassNode n = mixin();
        MethodNode other = method(n, "ask", INVOKEINTERFACE, FOG);
        assertAsksForTheHolder(n, other, FOG);
    }

    @Test
    void aFogOfTheModsOwnKeepsItsMethod() {
        ClassNode n = mixin();
        MethodNode own = new MethodNode(ACC_PUBLIC, "getMobEffect", OLD, null, null);
        own.instructions.add(new InsnNode(ACONST_NULL));
        own.instructions.add(new InsnNode(ARETURN));
        own.maxStack = own.maxLocals = 1;
        n.methods.add(own);
        MethodNode enabled = method(n, "isEnabled", INVOKEVIRTUAL, n.name);
        apply(n);
        assertEquals(List.of(n.name + ".getMobEffect" + OLD), calls(enabled));
    }

    private static void assertAsksForTheHolder(ClassNode n, MethodNode m, String owner) {
        apply(n);
        assertEquals(List.of(owner + ".getMobEffect()Lnet/minecraft/core/Holder;",
                "org/kylebeep/legacyconnector/v1_20_1/migrate/HolderCompat.valueOf(Lnet/minecraft/core/Holder;)Ljava/lang/Object;"), calls(m));
        assertTrue(m.instructions.getLast().getPrevious() instanceof TypeInsnNode t && t.desc.equals("net/minecraft/world/effect/MobEffect"), "the mod gets its effect");
    }

    private static ClassNode mixin() {
        ClassNode n = new ClassNode();
        n.version = V17;
        n.access = ACC_PUBLIC | ACC_ABSTRACT;
        n.name = "test/FogMixin";
        n.superName = "java/lang/Object";
        n.interfaces = new ArrayList<>(List.of(FOG));
        return n;
    }

    private static MethodNode method(ClassNode n, String name, int opcode, String owner) {
        MethodNode m = new MethodNode(ACC_PUBLIC, name, OLD, null, null);
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new MethodInsnNode(opcode, owner, "getMobEffect", OLD, opcode == INVOKEINTERFACE));
        m.instructions.add(new InsnNode(ARETURN));
        m.maxStack = m.maxLocals = 1;
        n.methods.add(m);
        return m;
    }

    private static void apply(ClassNode n) {
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(n);
        Mc1201Migration.apply(n, h);
    }

    private static List<String> calls(MethodNode m) {
        List<String> out = new ArrayList<>();
        for (AbstractInsnNode in : m.instructions) if (in instanceof MethodInsnNode c) out.add(c.owner + "." + c.name + c.desc);
        return out;
    }
}
