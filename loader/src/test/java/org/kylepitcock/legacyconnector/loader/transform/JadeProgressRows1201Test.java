package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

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
 * Jade 11 progress bars in a 1.20.1 plugin: the calls Jade 15 lost go through JadeCompat (box styles are converted there). The calls are written as the
 * migration sees them, after lib-classes.tsv renamed IProgressStyle, BoxStyle/IBoxStyle and ProgressArrowElement.
 */
class JadeProgressRows1201Test implements Opcodes {
    private static final String UI = "snownee/jade/api/ui/";
    private static final String BOX = "org/kylepitcock/legacyconnector/v1_20_1/migrate/JadeBoxStyle1201";
    private static final String COMPAT = "org/kylepitcock/legacyconnector/v1_20_1/migrate/JadeCompat";

    private static MethodNode method(String desc) {
        return new MethodNode(ACC_PUBLIC | ACC_STATIC, "addTooltip", desc, null, null);
    }

    private static MethodInsnNode migrated(MethodNode m) {
        ClassNode c = new ClassNode();
        c.version = V17;
        c.access = ACC_PUBLIC;
        c.name = "test/Provider";
        c.superName = "java/lang/Object";
        c.methods.add(m);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(c);
        Mc1201Migration.apply(c, h);
        for (AbstractInsnNode in : m.instructions) if (in instanceof MethodInsnNode call && !call.owner.equals("java/lang/Object")) return call;
        throw new AssertionError("no call left");
    }

    @Test
    void progressWithABoxStyleGoesThroughTheConverter() {
        String desc = "(FLnet/minecraft/network/chat/Component;L" + UI + "ProgressStyle;L" + BOX + ";Z)L" + UI + "IElement;";
        MethodNode m = method("(L" + UI + "IElementHelper;FLnet/minecraft/network/chat/Component;L" + UI + "ProgressStyle;L" + BOX + ";Z)V");
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new VarInsnNode(FLOAD, 1));
        m.instructions.add(new VarInsnNode(ALOAD, 2));
        m.instructions.add(new VarInsnNode(ALOAD, 3));
        m.instructions.add(new VarInsnNode(ALOAD, 4));
        m.instructions.add(new VarInsnNode(ILOAD, 5));
        m.instructions.add(new MethodInsnNode(INVOKEINTERFACE, UI + "IElementHelper", "progress", desc, true));
        m.instructions.add(new InsnNode(POP));
        m.instructions.add(new InsnNode(RETURN));
        MethodInsnNode call = migrated(m);
        assertEquals(COMPAT, call.owner);
        assertEquals("progress", call.name);
        assertEquals(INVOKESTATIC, call.getOpcode());
    }

    @Test
    void verticalBecomesADirection() {
        MethodNode m = method("(L" + UI + "ProgressStyle;)V");
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new InsnNode(ICONST_1));
        m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, UI + "ProgressStyle", "vertical", "(Z)L" + UI + "ProgressStyle;", false));
        m.instructions.add(new InsnNode(POP));
        m.instructions.add(new InsnNode(RETURN));
        MethodInsnNode call = migrated(m);
        assertEquals(COMPAT, call.owner);
        assertEquals("vertical", call.name);
    }

    @Test
    void theFurnaceArrowIsBuiltByTheHelper() {
        MethodNode m = method("()V");
        m.instructions.add(new TypeInsnNode(NEW, UI + "IElement"));
        m.instructions.add(new InsnNode(DUP));
        m.instructions.add(new InsnNode(FCONST_1));
        m.instructions.add(new MethodInsnNode(INVOKESPECIAL, UI + "IElement", "<init>", "(F)V", false));
        m.instructions.add(new InsnNode(POP));
        m.instructions.add(new InsnNode(RETURN));
        MethodInsnNode call = migrated(m);
        assertEquals(COMPAT, call.owner);
        assertEquals("newProgressArrow", call.name);
        for (AbstractInsnNode in : m.instructions) {
            if (in.getOpcode() == NEW) throw new AssertionError("the NEW of the arrow element is left");
        }
    }
}
