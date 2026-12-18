package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Forge 1.20.1's {@code CustomLoaderBuilder(loaderId, parent, existingFileHelper)} is gone; NeoForge's constructor also takes {@code allowInlineElements},
 * which the Forge one passed as false. A model builder subclass's super call gets the extra argument.
 */
class CustomLoaderBuilderRow1201Test implements Opcodes {
    private static final String GEN = "net/neoforged/neoforge/client/model/generators/";
    private static final String BUILDER = GEN + "CustomLoaderBuilder";
    private static final String ARGS = "Lnet/minecraft/resources/ResourceLocation;L" + GEN + "ModelBuilder;Lnet/neoforged/neoforge/common/data/ExistingFileHelper;";

    @Test
    void theSuperCallPassesFalseForInlineElements() {
        ClassNode sub = new ClassNode();
        sub.version = V17;
        sub.access = ACC_PUBLIC;
        sub.name = "test/MachineModelBuilder";
        sub.superName = BUILDER;
        MethodNode init = new MethodNode(ACC_PUBLIC, "<init>", "(" + ARGS + ")V", null, null);
        sub.methods.add(init);
        init.instructions.add(new VarInsnNode(ALOAD, 0));
        init.instructions.add(new VarInsnNode(ALOAD, 1));
        init.instructions.add(new VarInsnNode(ALOAD, 2));
        init.instructions.add(new VarInsnNode(ALOAD, 3));
        init.instructions.add(new MethodInsnNode(INVOKESPECIAL, BUILDER, "<init>", "(" + ARGS + ")V", false));
        init.instructions.add(new InsnNode(RETURN));
        init.maxLocals = 4;
        init.maxStack = 4;

        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(sub);
        Mc1201Migration.apply(sub, h);

        MethodInsnNode call = null;
        for (AbstractInsnNode in : init.instructions) {
            if (in instanceof MethodInsnNode c && c.owner.equals(BUILDER) && c.name.equals("<init>")) call = c;
        }
        assertNotNull(call);
        assertEquals("(" + ARGS + "Z)V", call.desc);
        AbstractInsnNode before = call.getPrevious();
        assertEquals(ICONST_0, before.getOpcode());
    }
}
