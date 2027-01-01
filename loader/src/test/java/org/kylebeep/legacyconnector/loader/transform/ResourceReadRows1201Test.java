package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** A mod's own resource reads go through the helper that maps 1.20.1 data folders, also when called on the resource manager. */
class ResourceReadRows1201Test implements Opcodes {
    private static final String RL = "Lnet/minecraft/resources/ResourceLocation;";

    private static MethodInsnNode translate(String owner, String name, String returns, boolean itf) {
        ClassNode c = new ClassNode();
        c.version = V17;
        c.access = ACC_PUBLIC;
        c.name = "test/Mod";
        c.superName = "java/lang/Object";
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "read", "(L" + owner + ";" + RL + ")" + returns, null, null);
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new VarInsnNode(ALOAD, 1));
        m.instructions.add(new MethodInsnNode(itf ? INVOKEINTERFACE : INVOKEVIRTUAL, owner, name, "(" + RL + ")" + returns, itf));
        m.instructions.add(new InsnNode(ARETURN));
        c.methods.add(m);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(c);
        Mc1201Migration.apply(c, h);
        return (MethodInsnNode) m.instructions.getLast().getPrevious();
    }

    @Test
    void readsOnTheResourceManagerGoToTheHelper() {
        String rm = "net/minecraft/server/packs/resources/ResourceManager";
        String rp = "Lnet/minecraft/server/packs/resources/ResourceProvider;";
        MethodInsnNode get = translate(rm, "getResource", "Ljava/util/Optional;", true);
        assertEquals(INVOKESTATIC, get.getOpcode());
        assertEquals("org/kylebeep/legacyconnector/v1_20_1/migrate/PackPaths1201", get.owner);
        assertEquals("(" + rp + RL + ")Ljava/util/Optional;", get.desc);
        MethodInsnNode orThrow = translate(rm, "getResourceOrThrow", "Lnet/minecraft/server/packs/resources/Resource;", true);
        assertEquals("getResourceOrThrow", orThrow.name);
        assertEquals(INVOKESTATIC, orThrow.getOpcode());
        MethodInsnNode stack = translate(rm, "getResourceStack", "Ljava/util/List;", true);
        assertEquals("(Lnet/minecraft/server/packs/resources/ResourceManager;" + RL + ")Ljava/util/List;", stack.desc);
    }

    @Test
    void aTagLoaderOfTheModsOwnIsMadeForTodaysFolder() {
        String loader = "net/minecraft/tags/TagLoader", desc = "(Ljava/util/function/Function;Ljava/lang/String;)V";
        ClassNode c = new ClassNode();
        c.version = V17;
        c.access = ACC_PUBLIC;
        c.name = "test/Mod";
        c.superName = "java/lang/Object";
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "make", "(Ljava/util/function/Function;Ljava/lang/String;)L" + loader + ";", null, null);
        m.instructions.add(new org.objectweb.asm.tree.TypeInsnNode(NEW, loader));
        m.instructions.add(new InsnNode(DUP));
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new VarInsnNode(ALOAD, 1));
        m.instructions.add(new MethodInsnNode(INVOKESPECIAL, loader, "<init>", desc, false));
        m.instructions.add(new InsnNode(ARETURN));
        c.methods.add(m);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(c);
        Mc1201Migration.apply(c, h);
        java.util.List<String> calls = new java.util.ArrayList<>();
        for (var in : m.instructions) if (in instanceof MethodInsnNode call) calls.add(call.owner.substring(call.owner.lastIndexOf('/') + 1) + "." + call.name + call.desc);
        assertEquals(java.util.List.of("PackPaths1201.modernFolder(Ljava/lang/String;)Ljava/lang/String;", "TagLoader.<init>" + desc), calls);
    }
}
