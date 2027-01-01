package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.loader.LegacyJar;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.kylebeep.legacyconnector.loader.mapping.McpMappings;
import org.kylebeep.legacyconnector.loader.shim.ClassInfo;
import org.kylebeep.legacyconnector.loader.shim.ShimIndex;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/** The jar with the transformer gets the mixin for the code it put into a method, for the methods the shim class declares itself. */
class CoremodMethodEndsJarTest {
    private static final String TAG = "net/minecraft/nbt/NBTTagCompound", EMPTY = "func_82582_d", COPY = "func_74737_b";
    @TempDir Path temp;

    @AfterEach
    void forget() {
        CoremodAdditionMixins.clear();
    }

    private static ClassNode tag(boolean patched) {
        ClassNode c = new ClassNode();
        c.name = TAG;
        c.superName = "java/lang/Object";
        c.version = Opcodes.V1_8;
        for (String name : new String[] {EMPTY, COPY}) {
            MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, name, "()Z", null, null);
            if (patched) {
                m.visitIntInsn(Opcodes.BIPUSH, 7);
                m.visitMethodInsn(Opcodes.INVOKESTATIC, "my/Hooks", "enter", "(I)V", false);
            }
            m.visitVarInsn(Opcodes.ALOAD, 0); // something of its own that is still there: a method that keeps nothing counts as replaced
            m.visitFieldInsn(Opcodes.GETFIELD, TAG, "empty", "Z");
            m.visitInsn(Opcodes.IRETURN);
            m.visitMaxs(1, 1);
            c.methods.add(m);
        }
        return c;
    }

    private Map<String, byte[]> added(LegacyVersion version, String... classes) throws Exception {
        CoremodAdditionMixins.record(version.id(), List.of(new CoremodHookScan.Change("my.Transformer", TAG, false, tag(false), tag(true))));
        String readable = McpMappings.forVersion(version).method(EMPTY);
        ClassInfo info = new ClassInfo(version.shimPrefix() + TAG, "java/lang/Object", List.of(), Opcodes.ACC_PUBLIC);
        info.methods.put((readable != null ? readable : EMPTY) + "()Z", Opcodes.ACC_PUBLIC); // it does not declare the other one
        LegacyJar jar = new LegacyJar(Files.write(temp.resolve("my.jar"), new byte[0]));
        jar.version = version;
        jar.mods.add(null);
        Map<String, byte[]> in = new HashMap<>();
        for (String c : classes) in.put(c, new byte[0]);
        CoremodAdditionMixins.addTo(jar, in, new ShimIndex(Map.of(info.name, info)));
        for (String c : classes) in.remove(c);
        return in;
    }

    /** The run time learns which methods answer differently now: Forge's isInfinite with a call before its return. */
    @Test
    void theChangedMethodsAreListed() throws Exception {
        String arrow = "net/minecraft/item/ItemArrow";
        String desc = "(Lnet/minecraft/item/ItemStack;Lnet/minecraft/item/ItemStack;Lnet/minecraft/entity/player/EntityPlayer;)Z";
        ClassNode[] made = new ClassNode[2];
        for (int i = 0; i < 2; i++) {
            ClassNode c = made[i] = new ClassNode();
            c.name = arrow;
            c.superName = "net/minecraft/item/Item";
            c.version = Opcodes.V1_6;
            for (String name : new String[] {"isInfinite", "another"}) {
                MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, name, desc, null, null);
                m.visitVarInsn(Opcodes.ALOAD, 0);
                m.visitFieldInsn(Opcodes.GETFIELD, arrow, "endless", "Z");
                if (i == 1) m.visitMethodInsn(Opcodes.INVOKESTATIC, "my/Hooks", "infinite", "(Z)Z", false);
                m.visitInsn(Opcodes.IRETURN);
                m.visitMaxs(1, 4);
                c.methods.add(m);
            }
        }
        for (LegacyVersion version : List.of(LegacyVersion.V1_12_2, LegacyVersion.V1_7_10, LegacyVersion.V1_6_4)) {
            ClassInfo info = new ClassInfo(version.shimPrefix() + arrow, "java/lang/Object", List.of(), Opcodes.ACC_PUBLIC);
            info.methods.put("isInfinite" + desc.replace("net/minecraft/", version.linkPrefix() + "net/minecraft/"), Opcodes.ACC_PUBLIC); // it does not declare the other one
            Path list = temp.resolve("coremod-swaps-" + version.id() + ".txt");
            CoremodInPlaceSwaps.useShim(new ShimIndex(Map.of(info.name, info)));
            try {
                CoremodInPlaceSwaps.list(List.of(new CoremodHookScan.Change("my.Transformer", arrow, false, made[0], made[1])), list, version.id());
            } finally {
                CoremodInPlaceSwaps.useShim(null);
            }
            assertEquals(version == LegacyVersion.V1_6_4 ? List.of() : List.of("ends\t" + arrow + "\t-\tisInfinite/3\t-"),
                    Files.exists(list) ? Files.readAllLines(list) : List.of(), version.id());
        }
    }

    /** Of a class of Forge's own the code is taken as well, and nothing else: an added method stays out. */
    @Test
    void aClassOfForgesOwn() throws Exception {
        String gen = "net/minecraftforge/event/terraingen/TerrainGen", grow = "(Lnet/minecraft/world/World;Ljava/util/Random;III)Z";
        ClassNode[] made = new ClassNode[2];
        for (int i = 0; i < 2; i++) {
            ClassNode c = made[i] = new ClassNode();
            c.name = gen;
            c.superName = "java/lang/Object";
            c.version = Opcodes.V1_6;
            MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "saplingGrowTree", grow, null, null);
            if (i == 1) m.visitMethodInsn(Opcodes.INVOKESTATIC, "my/Hooks", "grows", "()V", false);
            m.visitInsn(Opcodes.ICONST_1);
            m.visitInsn(Opcodes.IRETURN);
            m.visitMaxs(1, 5);
            c.methods.add(m);
            if (i == 1) c.methods.add(new MethodNode(Opcodes.ACC_PUBLIC, "added", "()V", null, null));
        }
        LegacyVersion version = LegacyVersion.V1_7_10;
        CoremodAdditionMixins.recordForge(version.id(), List.of(new CoremodHookScan.Change("my.Transformer", gen, false, made[0], made[1])));
        ClassInfo info = new ClassInfo(version.shimPrefix() + gen, "java/lang/Object", List.of(), Opcodes.ACC_PUBLIC);
        info.methods.put("saplingGrowTree" + grow.replace("net/minecraft/", version.linkPrefix() + "net/minecraft/"), Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC);
        LegacyJar jar = new LegacyJar(Files.write(temp.resolve("forge.jar"), new byte[0]));
        jar.version = version;
        jar.mods.add(null);
        Map<String, byte[]> in = new HashMap<>(Map.of("my/Transformer", new byte[0]));
        CoremodAdditionMixins.addTo(jar, in, new ShimIndex(Map.of(info.name, info)));
        in.remove("my/Transformer");
        assertEquals(1, in.size(), in.keySet().toString());
        ClassNode mixin = new ClassNode();
        new ClassReader(in.values().iterator().next()).accept(mixin, 0);
        assertEquals(List.of("mcc$head$0$saplingGrowTree"), mixin.methods.stream().map(m -> m.name).toList());
    }

    /** A class of the sound library was shown as the run time has it: a method changed inside is taken whole, one changed at its start as before. */
    @Test
    void aMethodOfTheSoundLibraryChangedInside() throws Exception {
        assertEquals(List.of("mcc$head$0$stop", "mcc$api$play", "mcc$swap$play"), changedInside("paulscode/sound/libraries/SourceLWJGLOpenAL"));
        assertEquals(List.of("mcc$head$0$stop"), changedInside("net/minecraftforge/common/ForgeHooks"), "Forge's own class is not the run time's");
    }

    private List<String> changedInside(String type) throws Exception {
        LegacyVersion version = LegacyVersion.V1_12_2;
        ClassNode[] made = new ClassNode[2];
        for (int i = 0; i < 2; i++) {
            ClassNode c = made[i] = new ClassNode();
            c.name = type;
            c.superName = "java/lang/Object";
            c.version = Opcodes.V1_6;
            for (String name : new String[] {"play", "stop"}) {
                MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, name, "()V", null, null);
                if (i == 1 && name.equals("stop")) m.visitMethodInsn(Opcodes.INVOKESTATIC, "my/Hooks", "stops", "()V", false);
                m.visitVarInsn(Opcodes.ALOAD, 0);
                m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, type, "first", "()V", false);
                if (i == 1 && name.equals("play")) m.visitMethodInsn(Opcodes.INVOKESTATIC, "my/Hooks", "plays", "()V", false);
                m.visitVarInsn(Opcodes.ALOAD, 0);
                m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, type, "last", "()V", false);
                m.visitInsn(Opcodes.RETURN);
                m.visitMaxs(1, 1);
                c.methods.add(m);
            }
        }
        CoremodAdditionMixins.recordForge(version.id(), List.of(new CoremodHookScan.Change("my.Transformer", type, false, made[0], made[1])));
        ClassInfo info = new ClassInfo(version.shimPrefix() + type, "java/lang/Object", List.of(), Opcodes.ACC_PUBLIC);
        info.methods.put("play()V", Opcodes.ACC_PUBLIC);
        info.methods.put("stop()V", Opcodes.ACC_PUBLIC);
        LegacyJar jar = new LegacyJar(Files.write(temp.resolve("sound.jar"), new byte[0]));
        jar.version = version;
        jar.mods.add(null);
        Map<String, byte[]> in = new java.util.TreeMap<>(Map.of("my/Transformer", new byte[0]));
        CoremodAdditionMixins.addTo(jar, in, new ShimIndex(Map.of(info.name, info)));
        in.remove("my/Transformer");
        List<String> methods = new java.util.ArrayList<>();
        for (byte[] bytes : in.values()) {
            ClassNode mixin = new ClassNode();
            new ClassReader(bytes).accept(mixin, 0);
            for (MethodNode m : mixin.methods) methods.add(m.name);
        }
        return methods;
    }

    @Test
    void theJarWithTheTransformerGetsTheMixin() throws Exception {
        for (LegacyVersion version : new LegacyVersion[] {LegacyVersion.V1_12_2, LegacyVersion.V1_7_10}) {
            Map<String, byte[]> added = added(version, "my/Transformer", "my/Hooks");
            assertEquals(1, added.size(), added.keySet().toString());
            assertTrue(added.keySet().iterator().next().endsWith("/NBTTagCompoundEnds"), added.keySet().toString());
            ClassNode mixin = new ClassNode();
            new ClassReader(added.values().iterator().next()).accept(mixin, 0);
            assertEquals(List.of("mcc$head$0$" + EMPTY), mixin.methods.stream().map(m -> m.name).toList());
            String readable = McpMappings.forVersion(version).method(EMPTY);
            assertTrue(mixin.methods.getFirst().visibleAnnotations.getFirst().values.contains(List.of((readable != null ? readable : EMPTY) + "()Z")));
        }
        assertEquals(Map.of(), added(LegacyVersion.V1_12_2, "other/Type"));
    }
}
