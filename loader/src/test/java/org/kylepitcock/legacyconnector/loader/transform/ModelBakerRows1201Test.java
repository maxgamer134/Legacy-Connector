package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** A 1.20.1 model's calls to its baker with a model location go through ModelBakerCalls1201 (#inventory reads models/item/...). */
class ModelBakerRows1201Test implements Opcodes {
    private static final String BAKER = "net/minecraft/client/resources/model/ModelBaker";
    private static final String RL = "Lnet/minecraft/resources/ResourceLocation;";
    private static final String STATE = "Lnet/minecraft/client/resources/model/ModelState;";

    private static MethodInsnNode migrated(String name, String args, String ret, int argCount) {
        ClassNode c = new ClassNode();
        c.version = V17;
        c.access = ACC_PUBLIC;
        c.name = "test/Model";
        c.superName = "java/lang/Object";
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "bake", "(L" + BAKER + ";" + args + ")V", null, null);
        for (int i = 0; i <= argCount; i++) m.instructions.add(new VarInsnNode(ALOAD, i));
        m.instructions.add(new MethodInsnNode(INVOKEINTERFACE, BAKER, name, "(" + args + ")" + ret, true));
        m.instructions.add(new InsnNode(POP));
        m.instructions.add(new InsnNode(RETURN));
        c.methods.add(m);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(c);
        Mc1201Migration.apply(c, h);
        for (AbstractInsnNode in : m.instructions) if (in instanceof MethodInsnNode call) return call;
        throw new AssertionError("no call left");
    }

    @Test
    void bakeWithALocationGoesThroughTheHelper() {
        MethodInsnNode call = migrated("bake", RL + STATE, "Lnet/minecraft/client/resources/model/BakedModel;", 2);
        assertEquals("org/kylepitcock/legacyconnector/v1_20_1/migrate/ModelBakerCalls1201", call.owner);
        assertEquals(INVOKESTATIC, call.getOpcode());
        assertEquals("(L" + BAKER + ";" + RL + STATE + ")Lnet/minecraft/client/resources/model/BakedModel;", call.desc);
    }

    @Test
    void getModelGoesThroughTheHelper() {
        MethodInsnNode call = migrated("getModel", RL, "Lnet/minecraft/client/resources/model/UnbakedModel;", 1);
        assertEquals("org/kylepitcock/legacyconnector/v1_20_1/migrate/ModelBakerCalls1201", call.owner);
        assertEquals("getModel", call.name);
    }
}
