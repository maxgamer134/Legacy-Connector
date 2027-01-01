package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** The button a mod adds when a screen opens goes through the helper that knows which options screens were a grid in the mod's version. */
class OptionRowCallsTest implements Opcodes {
    private static final String EVENT = "net/neoforged/neoforge/client/event/ScreenEvent$Init";

    private static String called(String version, String owner, String widget) {
        return called(version, owner, "addListener", widget);
    }

    private static String called(String version, String owner, String name, String widget) {
        ClassNode n = new ClassNode();
        n.version = V17;
        n.access = ACC_PUBLIC;
        n.name = "test/Buttons";
        n.superName = "java/lang/Object";
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "opened", "(L" + owner + ";L" + widget + ";)V", null, null);
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new VarInsnNode(ALOAD, 1));
        m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, owner, name, "(L" + widget + ";)V", false));
        m.instructions.add(new InsnNode(RETURN));
        n.methods.add(m);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(n);
        Mc1201Migration.apply(n, h, Mc1201Tables.forSource(version));
        MethodInsnNode call = (MethodInsnNode) m.instructions.getLast().getPrevious();
        assertEquals(INVOKESTATIC, call.getOpcode(), version);
        return call.owner.substring(call.owner.lastIndexOf('/') + 1) + "." + call.name;
    }

    @Test
    void theHelperKnowsTheVersion() {
        String any = "net/minecraft/client/gui/components/events/GuiEventListener";
        for (String owner : new String[] {EVENT, EVENT + "$Post"}) {
            assertEquals("InPlaceOptionRows.addUpTo1201", called("1.20.1", owner, any));
            assertEquals("InPlaceOptionRows.addUpTo1192", called("1.19.2", owner, any));
            assertEquals("InPlaceOptionRows.addUpTo1192", called("1.18.2", owner, any));
            assertEquals("InPlaceOptionRows.addUpTo1192", called("1.17.1", owner, any));
            assertEquals("Render1165.addListener", called("1.16.5", owner, "net/minecraft/client/gui/components/AbstractWidget"));
            assertEquals("InPlaceOptionRows.addUpTo1192", called("1.13.2", owner, "addButton", "net/minecraft/client/gui/components/Button"));
        }
    }
}
