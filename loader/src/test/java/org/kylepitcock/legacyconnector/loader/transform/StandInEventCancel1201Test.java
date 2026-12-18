package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Forge's Event had isCanceled/setCanceled/isCancelable itself. A forward stage's stand-in event that extends NeoForge's Event directly
 * (RenderLevelLast1182, Forge 1.18's RenderLevelLastEvent) has none of them: Draconic Evolution's render handler asked isCanceled() and the first world
 * frame crashed with NoSuchMethodError. Such calls go to the same helpers as for NeoForge's events; other members and non-event stand-ins are left alone.
 */
class StandInEventCancel1201Test implements Opcodes {
    private static final String RENDER_LEVEL_LAST = "org/kylepitcock/legacyconnector/v1_18_2/client/RenderLevelLast1182";

    private static MethodInsnNode call(String owner, String name, String desc) {
        ClassNode n = new ClassNode();
        n.version = V17;
        n.access = ACC_PUBLIC;
        n.name = "test/Handler";
        n.superName = "java/lang/Object";
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "on", "(L" + owner + ";)V", null, null);
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        if (desc.startsWith("(Z")) m.instructions.add(new InsnNode(ICONST_1));
        MethodInsnNode c = new MethodInsnNode(INVOKEVIRTUAL, owner, name, desc, false);
        m.instructions.add(c);
        if (desc.endsWith(")Z")) m.instructions.add(new InsnNode(POP));
        m.instructions.add(new InsnNode(RETURN));
        n.methods.add(m);
        ForgeApiRewrites1201.apply(n);
        // the rewrite may put a new instruction in the call's place
        for (org.objectweb.asm.tree.AbstractInsnNode i : m.instructions) if (i instanceof MethodInsnNode mi) return mi;
        throw new AssertionError("no call left");
    }

    @Test
    void theStandInsCancelFlagIsForgesEvents() {
        MethodInsnNode c = call(RENDER_LEVEL_LAST, "isCanceled", "()Z");
        assertEquals(INVOKESTATIC, c.getOpcode());
        assertEquals("legacyconnector/v1_20_1/ForgeApi1201.eventIsCanceled(Ljava/lang/Object;)Z", c.owner + "." + c.name + c.desc);
        c = call(RENDER_LEVEL_LAST, "setCanceled", "(Z)V");
        assertEquals("eventSetCanceled", c.name);
        c = call(RENDER_LEVEL_LAST, "isCancelable", "()Z");
        assertEquals("eventIsCancelable", c.name);
    }

    @Test
    void otherMembersAndNonEventStandInsAreLeftAlone() {
        MethodInsnNode c = call(RENDER_LEVEL_LAST, "getPartialTick", "()F");
        assertEquals(RENDER_LEVEL_LAST, c.owner);
        // a stand-in that is not an event (FluidAttributes1182 extends Object) keeps a method of that name
        c = call("org/kylepitcock/legacyconnector/v1_18_2/fluids/FluidAttributes1182", "isCanceled", "()Z");
        assertEquals(INVOKEVIRTUAL, c.getOpcode());
        assertTrue(Mc1201Hierarchy.standInEvent(RENDER_LEVEL_LAST));
        assertTrue(Mc1201Hierarchy.standInEvent("org/kylepitcock/legacyconnector/v1_16_5/migrate/UseHoeEvent1165"), "a stand-in over a NeoForge event class");
        assertFalse(Mc1201Hierarchy.standInEvent("org/kylepitcock/legacyconnector/v1_18_2/fluids/FluidAttributes1182"));
    }
}
