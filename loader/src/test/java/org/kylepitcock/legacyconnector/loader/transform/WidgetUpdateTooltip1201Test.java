package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * 1.20.1's {@code AbstractWidget.render} called the private {@code updateTooltip()} every frame, and mods widen it with an access transformer to override
 * it; 1.21.1 has no such method. An override marks its class {@code LegacyTooltipUpdater} (the runtime calls it after render), and its
 * {@code super.updateTooltip()} goes to the helper that does what 1.20.1's did. A private method of the same name overrode nothing and stays as it is.
 */
class WidgetUpdateTooltip1201Test implements Opcodes {
    private static final String WIDGET = "net/minecraft/client/gui/components/AbstractWidget";
    private static final String MIGRATE = "org/kylepitcock/legacyconnector/v1_20_1/migrate/";

    private static ClassNode widget(int access, boolean callsSuper) {
        ClassNode n = new ClassNode();
        n.version = V17;
        n.access = ACC_PUBLIC;
        n.name = "test/VeinTypeButton";
        n.superName = WIDGET;
        MethodNode m = new MethodNode(access, "updateTooltip", "()V", null, null);
        if (callsSuper) {
            m.instructions.add(new VarInsnNode(ALOAD, 0));
            m.instructions.add(new MethodInsnNode(INVOKESPECIAL, WIDGET, "updateTooltip", "()V", false));
        }
        m.instructions.add(new InsnNode(RETURN));
        m.maxLocals = 1;
        m.maxStack = 1;
        n.methods.add(m);
        return n;
    }

    private static void apply(ClassNode n) {
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(n);
        Mc1201Migration.apply(n, h);
    }

    @Test
    void anOverrideIsMarkedAndItsSuperCallGoesToTheHelper() {
        ClassNode n = widget(ACC_PROTECTED, true);
        apply(n);
        assertTrue(n.interfaces.contains(MIGRATE + "LegacyTooltipUpdater"), n.interfaces.toString());
        MethodNode m = n.methods.stream().filter(x -> x.name.equals("updateTooltip")).findFirst().orElseThrow();
        assertEquals(ACC_PUBLIC, m.access & (ACC_PUBLIC | ACC_PROTECTED | ACC_PRIVATE), "the interface method is public");
        MethodInsnNode call = null;
        for (AbstractInsnNode in : m.instructions) {
            if (in instanceof MethodInsnNode c && c.name.equals("updateTooltip")) call = c;
        }
        // (the super call is also marked by SuperCalls.enter/exit around the helper, as every redirected super call of the overridden method)
        assertEquals(INVOKESTATIC, call.getOpcode());
        assertEquals(MIGRATE + "Members1201ClientCompat", call.owner);
        assertEquals("(L" + WIDGET + ";)V", call.desc);
    }

    @Test
    void aPrivateMethodOfThatNameIsNotMarked() {
        ClassNode n = widget(ACC_PRIVATE, false);
        apply(n);
        assertFalse(n.interfaces.contains(MIGRATE + "LegacyTooltipUpdater"), n.interfaces.toString());
    }
}
