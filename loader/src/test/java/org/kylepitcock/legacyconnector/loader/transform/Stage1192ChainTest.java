package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.kylepitcock.legacyconnector.loader.LegacyJar;
import org.kylepitcock.legacyconnector.loader.LegacyVersion;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** Forward stage C (1.19.2 to 1.20.1) plumbing: per-jar chain selection, merged tables, the class-to-interface fix. */
class Stage1192ChainTest {
    @Test
    void jarSourceSelectsTheChain() {
        LegacyJar j = new LegacyJar(java.nio.file.Path.of("x.jar"));
        j.version = LegacyVersion.V1_20_1;
        assertEquals("1.20.1", Forge1201Transformer.sourceOf(j));
        j.sourceVersion = LegacyVersion.V1_19_2;
        assertEquals("1.19.2", Forge1201Transformer.sourceOf(j));
        assertSame(Mc1201Tables.get(), Mc1201Tables.forSource("1.20.1"));
        assertSame(Mc1201Tables.forSource("1.19.2"), Mc1201Tables.forSource("1.19.2"));
    }

    /** Calls 1.18.2 and 1.19.2 both made with shapes 1.19.4 changed are rows of the 1.19.2 table, so a 1.19.2 jar gets them, not only a 1.18.2 one. */
    @Test
    void callsSharedWith1182ReachA1192Jar() {
        String render = "net/minecraft/client/renderer/entity/ItemRenderer.renderStatic(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;"
                + "IILcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V";
        String font = "net/minecraft/client/gui/Font.drawInBatch(Ljava/lang/String;FFIZLorg/joml/Matrix4f;Lnet/minecraft/client/renderer/MultiBufferSource;ZII)I";
        String shaders = "net/neoforged/neoforge/client/event/RegisterShadersEvent.getResourceManager()Lnet/minecraft/server/packs/resources/ResourceManager;";
        for (String source : List.of("1.19.2", "1.18.2")) {
            Mc1201Tables t = Mc1201Tables.forSource(source);
            for (String key : List.of(render, font, shaders)) assertNotNull(t.calls.get(key), source + " chain lacks " + key);
        }
    }

    /** Third ATM8 batch: renames of 1.19.2 members and calls whose shape changed, as the 1.19.2 chain sees them. */
    @Test
    void thirdBatchRowsReachA1192Jar() {
        Mc1201Tables t = Mc1201Tables.forSource("1.19.2");
        assertEquals("DAMAGE_OTHER", t.members.get("net/minecraft/world/level/pathfinder/BlockPathTypes.DAMAGE_CACTUS:Lnet/minecraft/world/level/pathfinder/BlockPathTypes;"));
        assertEquals("DANGER_OTHER", t.members.get("net/minecraft/world/level/pathfinder/BlockPathTypes.DANGER_CACTUS:Lnet/minecraft/world/level/pathfinder/BlockPathTypes;"));
        assertEquals("getTarget", t.members.get("net/minecraft/world/entity/item/ItemEntity.getOwner()Ljava/util/UUID;"), "the owner who may pick the item up");
        for (String key : List.of("net/neoforged/neoforge/event/level/ChunkEvent$Load.<init>(Lnet/minecraft/world/level/chunk/ChunkAccess;)V",
                "net/neoforged/neoforge/event/PlayLevelSoundEvent$AtEntity.getSound()Lnet/minecraft/sounds/SoundEvent;",
                "net/neoforged/neoforge/client/event/ContainerScreenEvent$Render$Background.<init>(Lnet/minecraft/client/gui/screens/inventory/AbstractContainerScreen;Lcom/mojang/blaze3d/vertex/PoseStack;II)V")) {
            assertNotNull(t.calls.get(key), "1.19.2 chain lacks " + key);
        }
    }

    /** The pack section serializer of 1.19.2 is a stand-in, and the static that held it is read from the stand-in. */
    @Test
    void packSectionSerializerIsAStandIn() {
        Mc1201Tables t = Mc1201Tables.forSource("1.19.2");
        String standIn = "org/kylepitcock/legacyconnector/v1_19_2/migrate/PackMetadataSectionSerializer1192";
        assertEquals(standIn, t.classes.get("net/minecraft/server/packs/metadata/pack/PackMetadataSectionSerializer"));
        var f = t.fields.get("net/minecraft/server/packs/metadata/pack/PackMetadataSection.SERIALIZER:L" + standIn + ";");
        assertNotNull(f, "the SERIALIZER row is keyed by the stand-in type");
        assertEquals(standIn + ".instance", f.post());
    }

    private static Mc1201Tables tables(Map<String, String> classes, Map<String, String> members, Mc1201Tables.Call... calls) {
        Mc1201Tables t = new Mc1201Tables();
        t.classes.putAll(classes);
        t.members.putAll(members);
        for (Mc1201Tables.Call c : calls) t.calls.put(c.owner() + "." + c.name() + c.desc(), c);
        return t;
    }

    @Test
    void memberRenamesComposeAcrossStages() {
        Mc1201Tables c = tables(Map.of("a/Old", "a/New"), Map.of("a/Old.m()V", "n", "a/Keep.f:I", "g"));
        Mc1201Tables d = tables(Map.of(), Map.of("a/New.n()V", "o", "a/Keep.g:*", "h", "a/New.x(I)V", "y"));
        Map<String, String> m = Mc1201Tables.composeMembers(List.of(c, d));
        assertEquals("o", m.get("a/Old.m()V"));     // m -> n (C) -> o (D, class renamed by C)
        assertEquals("h", m.get("a/Keep.f:I"));     // field, D's row for any descriptor
        assertEquals("y", m.get("a/New.x(I)V"));    // D's own row
        assertEquals("y", m.get("a/Old.x(I)V"));    // ... also under the class name the 1.19.2 jar uses
    }

    @Test
    void stageCOwnRowsAreLoadedAndStageDRowsStay() {
        Mc1201Tables chain = Mc1201Tables.forSource("1.19.2");
        Mc1201Tables d = Mc1201Tables.load(ForwardStage.D_1201);
        Mc1201Tables c = Mc1201Tables.load(ForwardStage.C_1192);
        // every call and field rule of both stages is there; on the same key stage C wins (it runs first)
        for (var e : d.calls.entrySet()) assertTrue(chain.calls.containsKey(e.getKey()), e.getKey());
        for (var e : c.calls.entrySet()) assertEquals(e.getValue(), chain.calls.get(e.getKey()), e.getKey());
        for (var e : c.fields.entrySet()) assertEquals(e.getValue(), chain.fields.get(e.getKey()), e.getKey());
        for (var e : d.fields.entrySet()) assertTrue(chain.fields.containsKey(e.getKey()), e.getKey());
    }

    @Test
    void stageCHelpersNameClassesOfTheStagePackage() throws Exception {
        // mc-calls rows of stage C without a slash resolve to org/kylepitcock/legacyconnector/v1_19_2/migrate/
        for (var call : Mc1201Tables.load(ForwardStage.C_1192).calls.values()) {
            if (call.helper().startsWith("=")) continue;
            assertTrue(call.helper().contains("/"), call.toString());
        }
        try (InputStream in = ForwardStage.C_1192.open("mc-calls.tsv")) {
            assertNotNull(in);
        }
    }

    @Test
    void stageTablesKeepTheirSectionMarkers() throws Exception {
        // the five shared tables are edited in parallel by stage: every row of stage 1 must sit between its marker and the next one
        for (String f : List.of("mc-calls.tsv", "mc-bridges.tsv", "mc-fields.tsv", "forge-call-rewrites.tsv", "forge-members.tsv")) {
            List<String> markers = new ArrayList<>();
            try (InputStream in = ForwardStage.C_1192.open(f)) {
                assertNotNull(in, f);
                BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
                for (String l = r.readLine(); l != null; l = r.readLine()) {
                    if (l.startsWith("# stage ") || l.endsWith("= end")) markers.add(l);
                    if (!l.isBlank() && !l.startsWith("#")) assertFalse(markers.isEmpty(), f + ": row before the first stage marker: " + l);
                }
            }
            assertEquals(5, markers.size(), f + ": " + markers);
        }
    }

    @Test
    void registryCallsBecomeInterfaceCalls() {
        Set<String> itf = StageInterfaces.of("1.19.2");
        assertTrue(itf.contains("net/minecraft/core/Registry"));
        assertTrue(StageInterfaces.of("1.20.1").isEmpty());
        ClassNode node = new ClassNode();
        node.name = "x/Y";
        MethodNode m = new MethodNode(Opcodes.ACC_STATIC, "f", "()V", null, null);
        MethodInsnNode virtual = new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "net/minecraft/core/DefaultedRegistry", "getKey",
                "(Ljava/lang/Object;)Lnet/minecraft/resources/ResourceLocation;", false);
        MethodInsnNode stat = new MethodInsnNode(Opcodes.INVOKESTATIC, "net/minecraft/core/Registry", "register",
                "(Lnet/minecraft/core/Registry;Lnet/minecraft/resources/ResourceLocation;Ljava/lang/Object;)Ljava/lang/Object;", false);
        MethodInsnNode other = new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "net/minecraft/core/MappedRegistry", "size", "()I", false);
        Handle ref = new Handle(Opcodes.H_INVOKEVIRTUAL, "net/minecraft/core/Registry", "getKey", "(Ljava/lang/Object;)Lnet/minecraft/resources/ResourceLocation;", false);
        InvokeDynamicInsnNode indy = new InvokeDynamicInsnNode("apply", "()Ljava/util/function/Function;",
                new Handle(Opcodes.H_INVOKESTATIC, "java/lang/invoke/LambdaMetafactory", "metafactory", "()V", false),
                Type.getType("(Ljava/lang/Object;)Ljava/lang/Object;"), ref, Type.getType("(Ljava/lang/Object;)Ljava/lang/Object;"));
        m.instructions.add(virtual);
        m.instructions.add(stat);
        m.instructions.add(other);
        m.instructions.add(indy);
        m.instructions.add(new InsnNode(Opcodes.RETURN));
        node.methods.add(m);
        assertEquals(3, StageInterfaces.apply(node, "1.19.2"));
        assertEquals(Opcodes.INVOKEINTERFACE, virtual.getOpcode());
        assertTrue(virtual.itf);
        assertEquals(Opcodes.INVOKESTATIC, stat.getOpcode());
        assertTrue(stat.itf);
        assertFalse(other.itf);
        Handle fixed = (Handle) indy.bsmArgs[1];
        assertEquals(Opcodes.H_INVOKEINTERFACE, fixed.getTag());
        assertTrue(fixed.isInterface());
        assertEquals(0, StageInterfaces.apply(node, "1.19.2"));   // idempotent
    }

    /** ATM7 run 91: Repurposed Structures' own registry extends 1.18.2's abstract WritableRegistry and implements all of it. */
    @Test
    void aClassExtendingRegistryBecomesAMappedRegistryWithoutItsOwnStorageMethods() {
        // WritableRegistry has its own successor (LegacyWritableRegistry1192, which keeps a mod's 1.19.2 register override); the abstract Registry has this one
        String old = "net/minecraft/core/Registry", now = "net/minecraft/core/MappedRegistry";
        assertEquals(now, StageInterfaces.successors("1.19.2").get(old));
        ClassNode node = new ClassNode();
        node.version = Opcodes.V17;
        node.access = Opcodes.ACC_PUBLIC;
        node.name = "x/OwnRegistry";
        node.superName = old;
        String ctor = "(Lnet/minecraft/resources/ResourceKey;Lcom/mojang/serialization/Lifecycle;)V";
        MethodNode init = new MethodNode(Opcodes.ACC_PUBLIC, "<init>", ctor, null, null);
        MethodInsnNode superInit = new MethodInsnNode(Opcodes.INVOKESPECIAL, old, "<init>", ctor, false);
        init.instructions.add(superInit);
        node.methods.add(init);
        String[][] own = {
                {"get", "(Lnet/minecraft/resources/ResourceLocation;)Ljava/lang/Object;"},   // 1.21.1 MappedRegistry has it: retired
                {"iterator", "()Ljava/util/Iterator;"},                                     // likewise
                {"registerMapping", "(ILnet/minecraft/resources/ResourceKey;Ljava/lang/Object;Lcom/mojang/serialization/Lifecycle;)Lnet/minecraft/core/Holder;"},
                {"countAll", "()I"}};                                                        // the mod's own: stays
        for (String[] m : own) node.methods.add(new MethodNode(Opcodes.ACC_PUBLIC, m[0], m[1], null, null));
        MethodNode helper = new MethodNode(Opcodes.ACC_PRIVATE, "iterator", "()Ljava/util/Iterator;", null, null);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(node);

        StageInterfaces.apply(node, "1.19.2");
        assertEquals(now, node.superName);
        assertEquals(now, superInit.owner);
        assertFalse(superInit.itf);
        int retired = StageInterfaces.retireOverrides(node, h);

        assertEquals(2, retired);
        List<String> names = node.methods.stream().map(m -> m.name).toList();
        assertTrue(names.contains(StageInterfaces.RETIRED + "get") && names.contains(StageInterfaces.RETIRED + "iterator"), names.toString());
        assertTrue(names.contains("registerMapping") && names.contains("countAll") && names.contains("<init>"), names.toString());
        assertEquals(0, StageInterfaces.retireOverrides(node, h), "once");
        assertEquals("iterator", helper.name);
    }

    /** A 1.18.2 class that extends MappedRegistry itself keeps its overrides: it chose that class and only customises it. */
    @Test
    void aClassExtendingMappedRegistryKeepsItsOverrides() {
        ClassNode node = new ClassNode();
        node.name = "x/CustomMapped";
        node.superName = "net/minecraft/core/MappedRegistry";
        node.methods.add(new MethodNode(Opcodes.ACC_PUBLIC, "iterator", "()Ljava/util/Iterator;", null, null));
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(node);
        StageInterfaces.apply(node, "1.19.2");
        assertEquals(0, StageInterfaces.retireOverrides(node, h));
        assertEquals("iterator", node.methods.get(0).name);
    }

    @Test
    void aMethodReferenceToTheOldSuperClassNamesTheReceiversInterface() {
        // Registry.BLOCK::getOrCreateTag: javac names MappedRegistry (the declaring class), the captured receiver is a DefaultedRegistry
        String desc = "(Lnet/minecraft/tags/TagKey;)Lnet/minecraft/core/HolderSet$Named;";
        Handle metafactory = new Handle(Opcodes.H_INVOKESTATIC, "java/lang/invoke/LambdaMetafactory", "metafactory", "()V", false);
        Handle ref = new Handle(Opcodes.H_INVOKEVIRTUAL, "net/minecraft/core/MappedRegistry", "getOrCreateTag", desc, false);
        InvokeDynamicInsnNode bound = new InvokeDynamicInsnNode("apply", "(Lnet/minecraft/core/DefaultedRegistry;)Ljava/util/function/Function;",
                metafactory, Type.getType("(Ljava/lang/Object;)Ljava/lang/Object;"), ref, Type.getType(desc));
        // unbound: the receiver is the first parameter of the function
        InvokeDynamicInsnNode unbound = new InvokeDynamicInsnNode("apply", "()Ljava/util/function/BiFunction;", metafactory,
                Type.getType("(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;"), ref,
                Type.getType("(Lnet/minecraft/core/DefaultedRegistry;Lnet/minecraft/tags/TagKey;)Lnet/minecraft/core/HolderSet$Named;"));
        // a receiver typed as the class itself stays as it is
        InvokeDynamicInsnNode own = new InvokeDynamicInsnNode("apply", "(Lnet/minecraft/core/MappedRegistry;)Ljava/util/function/Function;",
                metafactory, Type.getType("(Ljava/lang/Object;)Ljava/lang/Object;"), ref, Type.getType(desc));
        ClassNode node = new ClassNode();
        node.name = "x/Serializer";
        MethodNode m = new MethodNode(Opcodes.ACC_STATIC, "f", "()V", null, null);
        m.instructions.add(bound);
        m.instructions.add(unbound);
        m.instructions.add(own);
        m.instructions.add(new InsnNode(Opcodes.RETURN));
        node.methods.add(m);
        assertEquals(2, StageInterfaces.apply(node, "1.19.2"));
        for (InvokeDynamicInsnNode indy : List.of(bound, unbound)) {
            Handle fixed = (Handle) indy.bsmArgs[1];
            assertEquals(Opcodes.H_INVOKEINTERFACE, fixed.getTag());
            assertEquals("net/minecraft/core/DefaultedRegistry", fixed.getOwner());
            assertEquals("getOrCreateTag", fixed.getName());
            assertEquals(desc, fixed.getDesc());
            assertTrue(fixed.isInterface());
        }
        assertSame(ref, own.bsmArgs[1]);
        assertEquals(0, StageInterfaces.apply(node, "1.19.2"));   // idempotent
    }

    @Test
    void aClassExtendingCraftingContainerExtendsTransientCraftingContainer() {
        String old = "net/minecraft/world/inventory/CraftingContainer";
        String now = "net/minecraft/world/inventory/TransientCraftingContainer";
        assertTrue(StageInterfaces.of("1.19.2").contains(old));
        assertEquals(now, StageInterfaces.successors("1.19.2").get(old));
        ClassNode node = new ClassNode();
        node.name = "x/MyGrid";
        node.superName = old;
        MethodNode init = new MethodNode(0, "<init>", "(Lnet/minecraft/world/inventory/AbstractContainerMenu;II)V", null, null);
        MethodInsnNode superInit = new MethodInsnNode(Opcodes.INVOKESPECIAL, old, "<init>", "(Lnet/minecraft/world/inventory/AbstractContainerMenu;II)V", false);
        MethodInsnNode superGet = new MethodInsnNode(Opcodes.INVOKESPECIAL, old, "getItem", "(I)Lnet/minecraft/world/item/ItemStack;", false);
        MethodInsnNode get = new MethodInsnNode(Opcodes.INVOKEVIRTUAL, old, "getContainerSize", "()I", false);
        init.instructions.add(superInit);
        init.instructions.add(superGet);
        init.instructions.add(get);
        init.instructions.add(new InsnNode(Opcodes.RETURN));
        node.methods.add(init);
        StageInterfaces.apply(node, "1.19.2");
        assertEquals(now, node.superName);
        assertEquals(now, superInit.owner);
        assertFalse(superInit.itf);
        assertEquals(now, superGet.owner);
        assertFalse(superGet.itf);
        assertEquals(Opcodes.INVOKEINTERFACE, get.getOpcode());   // a call on the old type itself is an interface call
        assertTrue(get.itf);
        assertEquals(0, StageInterfaces.apply(node, "1.19.2"));   // idempotent
    }

    @Test
    void aClassExtendingWritableRegistryExtendsTheWorkingStandIn() {
        String old = "net/minecraft/core/WritableRegistry";
        String now = "org/kylepitcock/legacyconnector/v1_19_2/migrate/LegacyWritableRegistry1192";
        String desc = "(Lnet/minecraft/resources/ResourceKey;Lcom/mojang/serialization/Lifecycle;)V";
        assertEquals(now, StageInterfaces.successors("1.19.2").get(old));
        ClassNode node = new ClassNode();
        node.name = "x/MyRegistry";
        node.superName = old;
        MethodNode init = new MethodNode(0, "<init>", desc, null, null);
        MethodInsnNode superInit = new MethodInsnNode(Opcodes.INVOKESPECIAL, old, "<init>", desc, false);
        init.instructions.add(superInit);
        init.instructions.add(new InsnNode(Opcodes.RETURN));
        node.methods.add(init);
        StageInterfaces.apply(node, "1.19.2");
        assertEquals(now, node.superName);
        assertEquals(now, superInit.owner);
        assertFalse(superInit.itf);
    }

    @Test
    void forgeMembersComposeAndTakeDescriptors() {
        Map<String, String> chain = Forge1201Transformer.forgeMembers("1.19.2");
        Map<String, String> d = Forge1201Transformer.forgeMembers("1.20.1");
        for (var e : d.entrySet()) assertEquals(e.getValue(), chain.get(e.getKey()), e.getKey());
    }
}
