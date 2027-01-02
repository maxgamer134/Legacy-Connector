package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

class CoremodAdditionMixinsTest {
    private static final String CHUNK = "net/minecraft/world/chunk/Chunk";

    private static ClassNode chunk() {
        ClassNode c = new ClassNode();
        c.name = CHUNK;
        c.methods.add(new MethodNode(Opcodes.ACC_PUBLIC, "func_76588_a", "()V", null, null));
        return c;
    }

    private static ClassNode extended() {
        ClassNode after = chunk();
        after.interfaces.add("mod/IExtraChunkData");
        after.fields.add(new FieldNode(Opcodes.ACC_PUBLIC, "extra", "[Ljava/lang/Object;", null, null));
        MethodNode get = new MethodNode(Opcodes.ACC_PUBLIC, "getExtra", "()[Ljava/lang/Object;", null, null);
        get.visitVarInsn(Opcodes.ALOAD, 0);
        get.visitFieldInsn(Opcodes.GETFIELD, CHUNK, "extra", "[Ljava/lang/Object;");
        get.visitInsn(Opcodes.ARETURN);
        get.visitMaxs(1, 1);
        after.methods.add(get);
        MethodNode set = new MethodNode(Opcodes.ACC_PUBLIC, "setExtra", "([Ljava/lang/Object;)V", null, null);
        set.visitVarInsn(Opcodes.ALOAD, 0);
        set.visitVarInsn(Opcodes.ALOAD, 1);
        set.visitFieldInsn(Opcodes.PUTFIELD, CHUNK, "extra", "[Ljava/lang/Object;");
        set.visitInsn(Opcodes.RETURN);
        set.visitMaxs(2, 2);
        after.methods.add(set);
        return after;
    }

    @Test
    void addedInterfaceAndAccessorsBecomeAMixinWithStateCalls() {
        ClassNode mixin = CoremodAdditionMixins.mixin(chunk(), extended(), "mcc_coremod/j1/", Set.of("mod/IExtraChunkData"), new HashSet<>());
        assertNotNull(mixin);
        assertEquals("mcc_coremod/j1/ChunkAdditions", mixin.name);
        assertEquals(List.of("mod/IExtraChunkData"), mixin.interfaces);
        assertEquals("Lorg/spongepowered/asm/mixin/Mixin;", mixin.invisibleAnnotations.get(0).desc);
        assertEquals(2, mixin.methods.size());
        assertTrue(mixin.fields.isEmpty());
        int calls = 0;
        for (MethodNode m : mixin.methods) {
            for (AbstractInsnNode insn : m.instructions) {
                assertTrue(!(insn instanceof FieldInsnNode), "field access left in " + m.name);
                if (insn instanceof MethodInsnNode call && call.owner.equals(CoremodAdditionMixins.STATE)) calls++;
            }
        }
        assertEquals(2, calls);
    }

    @Test
    void overrideTheShimDeclaresIsNotCopiedBesideAnInterface() {
        // a coremod adds an interface with its accessors and, beside them, an override of a game method the shim class implements itself
        ClassNode after = extended();
        MethodNode override = new MethodNode(Opcodes.ACC_PROTECTED, "func_76590_a", "()V", null, null);
        override.visitInsn(Opcodes.RETURN);
        after.methods.add(override);
        ClassNode mixin = CoremodAdditionMixins.mixin(chunk(), after, "mcc_coremod/j1/", Set.of("mod/IExtraChunkData"), new HashSet<>(), false, true,
                n -> n.equals("func_76590_a"));
        assertNotNull(mixin);
        assertEquals(List.of("mod/IExtraChunkData"), mixin.interfaces);
        assertEquals(2, mixin.methods.size());
        for (MethodNode m : mixin.methods) assertTrue(!m.name.equals("func_76590_a"), "the shim's own method would be overwritten");
    }

    @Test
    void interfaceOfNoJarClassIsLeftAlone() {
        assertNull(CoremodAdditionMixins.mixin(chunk(), extended(), "mcc_coremod/j1/", Set.of(), new HashSet<>()));
    }

    /** A coremod that adds a plain method (no interface) to a class: applied only for the coremod's own jar, and not where the shim has the method. */
    private static ClassNode withHelper() {
        ClassNode after = chunk();
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, "cofh_helper", "()Z", null, null);
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, CHUNK, "func_76588_a", "()V", false);
        m.visitInsn(Opcodes.ICONST_1);
        m.visitInsn(Opcodes.IRETURN);
        m.visitMaxs(1, 1);
        after.methods.add(m);
        return after;
    }

    @Test
    void methodWithoutInterfaceIsAppliedForTheTransformersOwnJar() {
        ClassNode mixin = CoremodAdditionMixins.mixin(chunk(), withHelper(), "mcc_coremod/j1/", Set.of(), new HashSet<>(), true, true, n -> false);
        assertNotNull(mixin);
        assertTrue(mixin.interfaces.isEmpty());
        assertEquals(1, mixin.methods.size());
        assertEquals("cofh_helper", mixin.methods.get(0).name);
        assertNull(CoremodAdditionMixins.mixin(chunk(), withHelper(), "mcc_coremod/j1/", Set.of(), new HashSet<>(), false, true, n -> false));
        assertNull(CoremodAdditionMixins.mixin(chunk(), withHelper(), "mcc_coremod/j1/", Set.of(), new HashSet<>(), true, false, n -> false));
        assertNull(CoremodAdditionMixins.mixin(chunk(), withHelper(), "mcc_coremod/j1/", Set.of(), new HashSet<>(), true, true, n -> n.equals("cofh_helper")));
    }

    @Test
    void secondPassOverTheSameClassAddsNothing() {
        Set<String> done = new HashSet<>();
        assertNotNull(CoremodAdditionMixins.mixin(chunk(), extended(), "mcc_coremod/j1/", Set.of("mod/IExtraChunkData"), done));
        assertNull(CoremodAdditionMixins.mixin(chunk(), extended(), "mcc_coremod/j1/", Set.of("mod/IExtraChunkData"), done));
    }
    /** A method a generated mixin adds to a Minecraft class resolves for the linker, so the mod's own calls of it are not stubbed as missing. */
    @Test
    void methodsAGeneratedMixinAddsResolve() {
        ClassNode before = chunk();
        ClassNode after = chunk();
        MethodNode added = new MethodNode(Opcodes.ACC_PUBLIC, "mod$rowSize", "()I", null, null);
        added.visitIntInsn(Opcodes.BIPUSH, 9);
        added.visitInsn(Opcodes.IRETURN);
        added.visitMaxs(1, 1);
        after.methods.add(added);
        ClassNode mixin = CoremodAdditionMixins.mixin(before, after, "mcc_coremod/j1/", Set.of(), new HashSet<>(), true, true, n -> false);
        assertNotNull(mixin);
        var hierarchy = new Hierarchy(org.kylebeep.legacyconnector.loader.shim.ShimIndex.empty(), getClass().getClassLoader());
        hierarchy.addLocal(org.kylebeep.legacyconnector.loader.shim.ClassInfo.of(chunk()));
        ClassNode sub = new ClassNode();
        sub.name = "mod/MyChunk";
        sub.superName = CHUNK;
        hierarchy.addLocal(org.kylebeep.legacyconnector.loader.shim.ClassInfo.of(sub));
        assertEquals(Hierarchy.Lookup.MISSING_MEMBER, hierarchy.resolveMethod("mod/MyChunk", "mod$rowSize", "()I"));
        assertEquals(1, CoremodAdditionMixins.registerAdded(List.of(mixin), hierarchy));
        assertEquals(Hierarchy.Lookup.FOUND, hierarchy.resolveMethod(CHUNK, "mod$rowSize", "()I"));
        assertEquals(Hierarchy.Lookup.FOUND, hierarchy.resolveMethod("mod/MyChunk", "mod$rowSize", "()I"));
        assertEquals(Integer.valueOf(Opcodes.ACC_PUBLIC), hierarchy.resolvedMethodAccess("mod/MyChunk", "mod$rowSize", "()I"));
        assertEquals(Hierarchy.Lookup.MISSING_MEMBER, hierarchy.resolveMethod(CHUNK, "mod$other", "()I"));
    }

    @Test
    void anotherJarsCallOfAnInterfaceAccessorLinks() {
        // Player API 1.6.4 adds IClientPlayer and its accessors to the client player; Smart Moving calls getMcField on the player class itself
        org.objectweb.asm.tree.ClassNode before = new org.objectweb.asm.tree.ClassNode();
        before.name = "net/minecraft/client/entity/EntityPlayerSP";
        before.superName = "java/lang/Object";
        org.objectweb.asm.tree.ClassNode after = new org.objectweb.asm.tree.ClassNode();
        after.name = before.name;
        after.superName = before.superName;
        after.interfaces.add("api/player/client/IClientPlayer");
        after.methods.add(new org.objectweb.asm.tree.MethodNode(org.objectweb.asm.Opcodes.ACC_PUBLIC, "getMcField", "()Lnet/minecraft/client/Minecraft;", null, null));
        after.methods.add(new org.objectweb.asm.tree.MethodNode(org.objectweb.asm.Opcodes.ACC_PRIVATE, "hidden", "()V", null, null));
        String owner = "legacyconnector/v1_7_10/net/minecraft/client/entity/EntityPlayerSP";
        try {
            CoremodAdditionMixins.record("1.6.4", java.util.List.of(new CoremodHookScan.Change("api.player.forge.PlayerAPITransformer", before.name, false, before, after)));
            org.junit.jupiter.api.Assertions.assertTrue(CoremodAdditionMixins.addedThroughInterface(owner, "getMcField()Llegacyconnector/v1_7_10/net/minecraft/client/Minecraft;"));
            org.junit.jupiter.api.Assertions.assertFalse(CoremodAdditionMixins.addedThroughInterface(owner, "hidden()V"));
            org.junit.jupiter.api.Assertions.assertFalse(CoremodAdditionMixins.addedThroughInterface("legacyconnector/v1_7_10/net/minecraft/client/Minecraft", "getMcField()Llegacyconnector/v1_7_10/net/minecraft/client/Minecraft;"));
        } finally {
            CoremodAdditionMixins.clear();
        }
        org.junit.jupiter.api.Assertions.assertFalse(CoremodAdditionMixins.addedThroughInterface(owner, "getMcField()Llegacyconnector/v1_7_10/net/minecraft/client/Minecraft;"));
    }

    /** A coremod's change to a client class is no mixin of a dedicated server: applied there, Mixin's frame computation loads the client's game. */
    @Test
    void mixinIntoAClientClassIsAClientMixin() {
        java.util.Map<String, ClassNode> nodes = new java.util.LinkedHashMap<>();
        ClassNode server = CoremodAdditionMixins.mixin(chunk(), extended(), "mcc_coremod/j1/", Set.of("mod/IExtraChunkData"), new HashSet<>());
        nodes.put(server.name, server);
        ClassNode screen = chunk();
        screen.name = "legacyconnector/v1_12_2/net/minecraft/client/gui/GuiScreen";
        ClassNode after = extended();
        after.name = screen.name;
        ClassNode client = CoremodAdditionMixins.mixin(screen, after, "mcc_coremod/j1/", Set.of("mod/IExtraChunkData"), new HashSet<>());
        nodes.put(client.name, client);
        String json = new String(CoremodAdditionMixins.config("mcc_coremod/j1/", nodes), java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(json.contains("\"mixins\":[\"ChunkAdditions\"]"), json);
        assertTrue(json.contains("\"client\":[\"GuiScreenAdditions\"]"), json);
    }
}
