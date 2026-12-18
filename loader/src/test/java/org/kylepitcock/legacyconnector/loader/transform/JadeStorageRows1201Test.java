package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Jade 11 storage extensions in a 1.20.1 plugin: the plugin's provider gets Jade 15's getGroups(accessor), answered from its own
 * getGroups(player, level, target, showDetails); its calls of Jade 11's default providers and Forge helpers go through JadeCompat.
 */
class JadeStorageRows1201Test implements Opcodes {
    private static final String COMPAT = "org/kylepitcock/legacyconnector/v1_20_1/migrate/JadeCompat";
    private static final String OLD = "(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/server/level/ServerLevel;Ljava/lang/Object;Z)Ljava/util/List;";

    private static ClassNode provider() {
        ClassNode c = new ClassNode();
        c.version = V17;
        c.access = ACC_PUBLIC;
        c.name = "test/StorageProvider";
        c.superName = "java/lang/Object";
        c.interfaces.add("snownee/jade/api/view/IServerExtensionProvider");
        MethodNode m = new MethodNode(ACC_PUBLIC, "getGroups", OLD, null, null);
        m.instructions.add(new InsnNode(ACONST_NULL));
        m.instructions.add(new InsnNode(ARETURN));
        c.methods.add(m);
        return c;
    }

    private static void migrate(ClassNode c) {
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(c);
        Mc1201Migration.apply(c, h);
    }

    @Test
    void providerGetsJade15GetGroups() {
        ClassNode c = provider();
        migrate(c);
        MethodNode bridge = c.methods.stream().filter(m -> m.name.equals("getGroups") && m.desc.equals("(Lsnownee/jade/api/Accessor;)Ljava/util/List;"))
                .findFirst().orElseThrow(() -> new AssertionError("no getGroups(Accessor)"));
        assertTrue(c.interfaces.contains("org/kylepitcock/legacyconnector/v1_20_1/migrate/JadeServerExtension1201"), c.interfaces.toString());
        boolean callsHelper = false;
        for (AbstractInsnNode in : bridge.instructions) {
            if (in instanceof MethodInsnNode call && call.owner.equals(COMPAT) && call.name.equals("serverGroups")) {
                // library types reach a self: helper as Object; JadeCompat.serverGroups(Object, Object) must have exactly this descriptor
                assertEquals("(Ljava/lang/Object;Ljava/lang/Object;)Ljava/util/List;", call.desc);
                callsHelper = true;
            }
        }
        assertTrue(callsHelper, "the bridge calls JadeCompat.serverGroups");
        assertTrue(c.methods.stream().anyMatch(m -> m.name.equals("getGroups") && m.desc.equals(OLD)), "the plugin's own method stays");
    }

    private static MethodInsnNode migratedCall(String owner, String name, String desc, int opcode, int args) {
        ClassNode c = new ClassNode();
        c.version = V17;
        c.access = ACC_PUBLIC;
        c.name = "test/Caller";
        c.superName = "java/lang/Object";
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "call", "()V", null, null);
        for (int i = 0; i < args; i++) m.instructions.add(new InsnNode(ACONST_NULL));
        m.instructions.add(new MethodInsnNode(opcode, owner, name, desc, opcode == INVOKEINTERFACE));
        m.instructions.add(new InsnNode(POP));
        m.instructions.add(new InsnNode(RETURN));
        c.methods.add(m);
        migrate(c);
        for (AbstractInsnNode in : m.instructions) if (in instanceof MethodInsnNode call) return call;
        throw new AssertionError("no call left");
    }

    @Test
    void defaultItemGroupsGoThroughTheHelper() {
        MethodInsnNode call = migratedCall("snownee/jade/addon/universal/ItemStorageProvider", "getGroups", OLD, INVOKEVIRTUAL, 0);
        assertEquals(COMPAT, call.owner);
        assertEquals("itemGroups", call.name);
    }

    @Test
    void fluidStackTagGoesThroughTheHelper() {
        MethodInsnNode call = migratedCall("snownee/jade/util/JadeForgeUtils", "fromFluidStack",
                "(Lnet/neoforged/neoforge/fluids/FluidStack;J)Lnet/minecraft/nbt/CompoundTag;", INVOKESTATIC, 0);
        assertEquals(COMPAT, call.owner);
        assertEquals("fluidTag", call.name);
    }
}
