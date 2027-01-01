package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** Registry calls 1.21.1 removed (the lifecycle is part of the registration info now) go to helpers, also when called on a subclass. */
class RegistryRows1201Test implements Opcodes {
    private static final String DESC = "(Ljava/lang/Object;)Lcom/mojang/serialization/Lifecycle;";

    private static MethodInsnNode translate(String owner, int opcode, boolean itf) {
        ClassNode c = new ClassNode();
        c.version = V17;
        c.access = ACC_PUBLIC;
        c.name = "test/Mod";
        c.superName = "java/lang/Object";
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "levels", "(L" + owner + ";Ljava/lang/Object;)Lcom/mojang/serialization/Lifecycle;", null, null);
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new VarInsnNode(ALOAD, 1));
        m.instructions.add(new MethodInsnNode(opcode, owner, "lifecycle", DESC, itf));
        m.instructions.add(new InsnNode(ARETURN));
        c.methods.add(m);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(c);
        Mc1201Migration.apply(c, h);
        // a redirected call is a new instruction: the one before the return
        return (MethodInsnNode) m.instructions.getLast().getPrevious();
    }

    @Test
    void theInterfaceCallGoesToTheHelper() {
        MethodInsnNode call = translate("net/minecraft/core/Registry", INVOKEINTERFACE, true);
        assertEquals(INVOKESTATIC, call.getOpcode());
        assertEquals("org/kylebeep/legacyconnector/v1_20_1/migrate/Round11Compat", call.owner);
        assertEquals("lifecycle", call.name);
        assertEquals("(Lnet/minecraft/core/Registry;Ljava/lang/Object;)Lcom/mojang/serialization/Lifecycle;", call.desc);
    }

    /** {@code registerMapping(id, key, value, lifecycle)} (gone in 1.21.1) registers through the helper, on the interface and on the class. */
    @Test
    void registerMappingGoesToTheHelper() {
        // the interface's own answers a Holder, which is what a mod that holds a WritableRegistry calls
        registerMappingGoesToTheHelper("Lnet/minecraft/core/Holder$Reference;");
        registerMappingGoesToTheHelper("Lnet/minecraft/core/Holder;");
    }

    private static void registerMappingGoesToTheHelper(String answer) {
        String desc = "(ILnet/minecraft/resources/ResourceKey;Ljava/lang/Object;Lcom/mojang/serialization/Lifecycle;)" + answer;
        for (String owner : new String[] {"net/minecraft/core/WritableRegistry", "net/minecraft/core/MappedRegistry"}) {
            boolean itf = owner.endsWith("WritableRegistry");
            ClassNode c = new ClassNode();
            c.version = V17;
            c.access = ACC_PUBLIC;
            c.name = "test/Mod";
            c.superName = "java/lang/Object";
            MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "add", "(L" + owner + ";)V", null, null);
            m.instructions.add(new VarInsnNode(ALOAD, 0));
            m.instructions.add(new InsnNode(ICONST_0));
            m.instructions.add(new InsnNode(ACONST_NULL));
            m.instructions.add(new InsnNode(ACONST_NULL));
            m.instructions.add(new InsnNode(ACONST_NULL));
            m.instructions.add(new MethodInsnNode(itf ? INVOKEINTERFACE : INVOKEVIRTUAL, owner, "registerMapping", desc, itf));
            m.instructions.add(new InsnNode(POP));
            m.instructions.add(new InsnNode(RETURN));
            c.methods.add(m);
            Mc1201Hierarchy h = new Mc1201Hierarchy();
            h.add(c);
            Mc1201Migration.apply(c, h);
            MethodInsnNode call = (MethodInsnNode) m.instructions.getLast().getPrevious().getPrevious();
            assertEquals(INVOKESTATIC, call.getOpcode(), owner);
            assertEquals("registerMapping", call.name, owner);
            assertEquals("(Lnet/minecraft/core/WritableRegistry;ILnet/minecraft/resources/ResourceKey;Ljava/lang/Object;Lcom/mojang/serialization/Lifecycle;)"
                    + "Lnet/minecraft/core/Holder$Reference;", call.desc, owner);
        }
    }

    @Test
    void aCallOnTheMappedRegistryGoesThereToo() {
        MethodInsnNode call = translate("net/minecraft/core/MappedRegistry", INVOKEVIRTUAL, false);
        assertEquals(INVOKESTATIC, call.getOpcode());
        assertEquals("lifecycle", call.name);
    }

    /** A particle's name asked of the game's own registry: the layer's effect swirls answer their old names (EffectParticles1201). A super call stays. */
    @Test
    void namesAreAskedThroughTheHelper() {
        String helper = "org/kylebeep/legacyconnector/v1_20_1/migrate/EffectParticles1201", id = "Lnet/minecraft/resources/ResourceLocation;";
        String[][] calls = {{"getKey", "(Ljava/lang/Object;)" + id, "registryKey"}, {"getResourceKey", "(Ljava/lang/Object;)Ljava/util/Optional;", "registryResourceKey"},
                {"getOptional", "(" + id + ")Ljava/util/Optional;", "registryGetOptional"}};
        for (String owner : new String[] {"net/minecraft/core/Registry", "net/minecraft/core/DefaultedRegistry", "net/minecraft/core/MappedRegistry"}) {
            boolean itf = !owner.endsWith("MappedRegistry");
            for (String[] row : calls) {
                MethodInsnNode call = call(owner, itf ? INVOKEINTERFACE : INVOKEVIRTUAL, itf, row[0], row[1]);
                assertEquals(helper + "." + row[2] + "(Lnet/minecraft/core/Registry;" + row[1].substring(1), call.owner + "." + call.name + call.desc, owner);
                assertEquals(INVOKESTATIC, call.getOpcode());
            }
        }
        assertEquals("net/minecraft/core/MappedRegistry", call("net/minecraft/core/MappedRegistry", INVOKESPECIAL, false, "getKey", calls[0][1]).owner);
    }

    private static MethodInsnNode call(String owner, int opcode, boolean itf, String name, String desc) {
        ClassNode c = new ClassNode();
        c.version = V17;
        c.access = ACC_PUBLIC;
        c.name = "test/Mod";
        c.superName = opcode == INVOKESPECIAL ? owner : "java/lang/Object";
        MethodNode m = new MethodNode(ACC_PUBLIC, "ask", "(L" + owner + ";" + desc.substring(1), null, null);
        m.instructions.add(new VarInsnNode(ALOAD, opcode == INVOKESPECIAL ? 0 : 1));
        m.instructions.add(new VarInsnNode(ALOAD, 2));
        m.instructions.add(new MethodInsnNode(opcode, owner, name, desc, itf));
        m.instructions.add(new InsnNode(ARETURN));
        c.methods.add(m);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(c);
        Mc1201Migration.apply(c, h);
        for (var insn : m.instructions) if (insn instanceof MethodInsnNode call) return call;
        throw new AssertionError("no call left");
    }
}
