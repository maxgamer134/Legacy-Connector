package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** A registry asked with entity.getClass() is asked with the entity. */
class EntityInstanceRegistry1122Test implements Opcodes {
    private static final String P = LegacyVersion.V1_12_2.linkPrefix() + "net/minecraft";
    private static final String NAME = "L" + P + "/util/ResourceLocation;";

    /** {@code return <owner>.<name>(entity.getClass())}, with something between the two calls or nothing. */
    private static ClassNode asking(String owner, String name, String result, boolean between) {
        var m = new MethodNode(ACC_PUBLIC, "m", "(Ljava/lang/Object;)Ljava/lang/Object;", null, null);
        m.instructions.add(new VarInsnNode(ALOAD, 1));
        m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, "java/lang/Object", "getClass", "()Ljava/lang/Class;", false));
        if (between) m.instructions.add(new InsnNode(NOP));
        m.instructions.add(new MethodInsnNode(INVOKESTATIC, owner, name, "(Ljava/lang/Class;)" + result, false));
        m.instructions.add(new InsnNode(ARETURN));
        var c = new ClassNode();
        c.version = V1_8;
        c.name = "mod/Names";
        c.superName = "java/lang/Object";
        c.methods.add(m);
        return c;
    }

    private static MethodInsnNode call(ClassNode c, int index) {
        return (MethodInsnNode) c.methods.get(0).instructions.get(index);
    }

    @Test
    void theNameOfAnEntitysClassIsTheEntitys() {
        var c = asking(P + "/entity/EntityList", "getKey", NAME, false);
        assertEquals(1, EntityInstanceRegistry1122.apply(c, LegacyVersion.V1_12_2));
        assertEquals("mcc$getKeyForInstance", call(c, 1).name);
        assertEquals("(Ljava/lang/Object;)" + NAME, call(c, 1).desc);
    }

    @Test
    void theEntryToo() {
        String registry = P + "forge/fml/common/registry/EntityRegistry";
        String entry = "L" + P + "forge/fml/common/registry/EntityEntry;";
        var c = asking(registry, "getEntry", entry, false);
        assertEquals(1, EntityInstanceRegistry1122.apply(c, LegacyVersion.V1_12_2));
        assertEquals("mcc$getEntryForInstance", call(c, 1).name);
    }

    /** 1.8 to 1.10 asked EntityList.getEntityStringFromClass, a call that goes to the helper by then. */
    @Test
    void theOldNameToo() {
        var c = asking("org/kylebeep/legacyconnector/v1_9_4/bridge/Redirects194", "getEntityStringFromClass", "Ljava/lang/String;", false);
        assertEquals(1, EntityInstanceRegistry1122.apply(c, LegacyVersion.V1_12_2));
        assertEquals("mcc$getEntityStringForInstance", call(c, 1).name);
        assertEquals("(Ljava/lang/Object;)Ljava/lang/String;", call(c, 1).desc);
    }

    @Test
    void otherCallsStay() {
        var apart = asking(P + "/entity/EntityList", "getKey", NAME, true);
        assertEquals(0, EntityInstanceRegistry1122.apply(apart, LegacyVersion.V1_12_2));
        assertEquals("getKey", call(apart, 3).name);
        assertEquals(0, EntityInstanceRegistry1122.apply(asking(P + "/entity/EntityList", "getID", "I", false), LegacyVersion.V1_12_2));
        assertEquals(0, EntityInstanceRegistry1122.apply(asking(P + "/entity/EntityList", "getKey", NAME, false), LegacyVersion.V1_7_10));
    }
}
