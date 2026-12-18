package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.jar.JarOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylepitcock.legacyconnector.loader.LegacyJar;
import org.kylepitcock.legacyconnector.loader.LegacyVersion;
import org.kylepitcock.legacyconnector.loader.shim.ShimIndex;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/** Data generation classes that run-time code builds keep their code, with their super chain (GTCEu's run-time block-state provider). */
class RuntimeProviders1201Test implements Opcodes {
    private static final String BSP = "net/neoforged/neoforge/client/model/generators/BlockStateProvider";
    private static final String GATHER = "net/neoforged/neoforge/data/event/GatherDataEvent";

    private static ClassNode cls(String name, String superName) {
        ClassNode n = new ClassNode();
        n.version = V17;
        n.access = ACC_PUBLIC;
        n.name = name;
        n.superName = superName;
        return n;
    }

    /** A provider with a no-argument constructor calling its super's, and one instance method using a data generation type. */
    private static ClassNode provider(String name, String superName) {
        ClassNode n = cls(name, superName);
        MethodNode init = new MethodNode(ACC_PUBLIC, "<init>", "()V", null, null);
        init.instructions.add(new VarInsnNode(ALOAD, 0));
        init.instructions.add(new MethodInsnNode(INVOKESPECIAL, superName, "<init>", "()V", false));
        init.instructions.add(new InsnNode(RETURN));
        init.maxStack = 1;
        init.maxLocals = 1;
        n.methods.add(init);
        MethodNode run = new MethodNode(ACC_PUBLIC, "run", "()V", null, null);
        run.instructions.add(new VarInsnNode(ALOAD, 0));
        run.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, BSP, "models", "()Lnet/neoforged/neoforge/client/model/generators/BlockModelProvider;", false));
        run.instructions.add(new InsnNode(POP));
        run.instructions.add(new InsnNode(RETURN));
        run.maxStack = 1;
        run.maxLocals = 1;
        n.methods.add(run);
        return n;
    }

    /** A class whose method {@code name desc} builds {@code target}. */
    private static ClassNode builder(String name, String method, String desc, String target) {
        ClassNode n = cls(name, "java/lang/Object");
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, method, desc, null, null);
        m.instructions.add(new TypeInsnNode(NEW, target));
        m.instructions.add(new InsnNode(DUP));
        m.instructions.add(new MethodInsnNode(INVOKESPECIAL, target, "<init>", "()V", false));
        m.instructions.add(new InsnNode(POP));
        m.instructions.add(new InsnNode(RETURN));
        m.maxStack = 2;
        m.maxLocals = 2;
        n.methods.add(m);
        return n;
    }

    private static MethodNode find(ClassNode n, String name) {
        for (MethodNode m : n.methods) if (m.name.equals(name)) return m;
        return null;
    }

    /**
     * A block's model callback taking the kept provider's base (Registrate's {@code RegistrateBlockstateProvider}) runs when the run-time provider runs:
     * it keeps its body when all it uses of the jar is kept. One that also builds a model builder the jar does not keep stays empty (kept alone that
     * builder may not link, and its fallback throws: GTCEu's MachineModelBuilder over NeoForge's changed CustomLoaderBuilder crashed the game).
     */
    @Test
    void callbacksTakingAKeptProviderKeepTheirBodyUnlessTheyNeedAShell() {
        String reg = "reg/providers/RegistrateBlockstateProvider";
        ClassNode runtime = provider("gt/data/RuntimeBlockStateProvider", reg);
        ClassNode plugin = builder("gt/kjs/Plugin", "<clinit>", "()V", "gt/data/RuntimeBlockStateProvider");
        ClassNode modelBuilder = provider("gt/data/MachineModelBuilder", "net/neoforged/neoforge/client/model/generators/ModelBuilder");
        ClassNode models = builder("gt/common/Models", "machineModel", "(Lreg/providers/DataGenContext;L" + reg + ";)V", "gt/data/MachineModelBuilder");
        MethodNode plain = find(builder("gt/common/Blocks", "crossModel", "(Lreg/providers/DataGenContext;L" + reg + ";)V", "java/lang/Object"), "crossModel");
        models.methods.add(plain);

        Datagen1201.Stats stats = Datagen1201.apply(List.of(runtime, plugin, modelBuilder, models), s -> false, s -> false);

        assertTrue(plain.instructions.size() > 2, "a callback using only kept code keeps its body");
        assertEquals(1, find(models, "machineModel").instructions.size(), "one needing a shell stays empty");
        assertFalse(stats.kept.contains("gt/data/MachineModelBuilder"));
    }

    @Test
    void aProviderBuiltAtRunTimeKeepsItsCodeAndItsSuperChain() {
        ClassNode base = provider("gt/data/GTBlockstateProvider", BSP);
        ClassNode runtime = provider("gt/data/RuntimeBlockStateProvider", "gt/data/GTBlockstateProvider");
        ClassNode plugin = builder("gt/kjs/Plugin", "<clinit>", "()V", "gt/data/RuntimeBlockStateProvider");

        Datagen1201.Stats stats = Datagen1201.apply(List.of(base, runtime, plugin), s -> false, s -> false);

        assertEquals(Set.of("gt/data/GTBlockstateProvider", "gt/data/RuntimeBlockStateProvider"), stats.kept);
        assertEquals(0, stats.classes, "nothing is shelled");
        assertEquals(BSP, base.superName, "the kept base keeps the game's provider as its super class");
        assertTrue(find(runtime, "run").instructions.size() > 2, "the kept class's methods keep their code");
        assertTrue(find(base, "run").instructions.size() > 2, "so do the super class's");
    }

    @Test
    void aProviderBuiltOnlyByDataGenerationStaysAShell() {
        ClassNode gen = provider("m/data/ModBlockStates", BSP);
        ClassNode gather = builder("m/data/Gather", "gather", "(L" + GATHER + ";)V", "m/data/ModBlockStates");
        ClassNode factory = builder("m/data/Factory", "make", "(Lnet/minecraft/data/PackOutput;)V", "m/data/ModBlockStates");

        Datagen1201.Stats stats = Datagen1201.apply(List.of(gen, gather, factory), s -> false, s -> false);

        assertTrue(stats.kept.isEmpty(), stats.kept.toString());
        assertEquals(1, stats.classes);
        assertEquals("java/lang/Object", gen.superName);
        assertEquals(null, find(gen, "run"), "the shell has no instance methods");
    }

    @Test
    void anotherJarsProviderBaseIsKeptThroughTheModSet() {
        // jar A (GTCEu): its run-time provider extends Registrate's provider, a class of jar B (the nested Registrate)
        ClassNode runtime = provider("gt/data/RuntimeBlockStateProvider", "reg/providers/RegistrateBlockstateProvider");
        ClassNode plugin = builder("gt/kjs/Plugin", "<clinit>", "()V", "gt/data/RuntimeBlockStateProvider");
        List<String> factsA = Datagen1201.facts(List.of(runtime, plugin));
        // jar B: Registrate, whose own code builds its provider only for data generation
        ClassNode reg = provider("reg/providers/RegistrateBlockstateProvider", BSP);
        ClassNode type = builder("reg/providers/ProviderType", "lambda$static$0", "(Ljava/lang/Object;L" + GATHER + ";)Ljava/lang/Object;", "reg/providers/RegistrateBlockstateProvider");
        List<String> factsB = Datagen1201.facts(List.of(reg, type));

        assertTrue(factsA.contains("N gt/data/RuntimeBlockStateProvider"), factsA.toString());
        assertTrue(factsB.stream().noneMatch(f -> f.startsWith("N ")), factsB.toString());
        Set<String> kept = RuntimeProviders1201.closure(List.of(factsA, factsB));
        assertTrue(kept.contains("reg/providers/RegistrateBlockstateProvider"), kept.toString());

        Datagen1201.Stats withSet = Datagen1201.apply(List.of(reg, type), s -> false, kept::contains);
        assertEquals(Set.of("reg/providers/RegistrateBlockstateProvider"), withSet.kept);
        assertEquals(BSP, reg.superName);

        // a mod set without jar A: Registrate's provider stays a shell
        ClassNode reg2 = provider("reg/providers/RegistrateBlockstateProvider", BSP);
        ClassNode type2 = builder("reg/providers/ProviderType", "lambda$static$0", "(Ljava/lang/Object;L" + GATHER + ";)Ljava/lang/Object;", "reg/providers/RegistrateBlockstateProvider");
        Set<String> alone = RuntimeProviders1201.closure(List.of(Datagen1201.facts(List.of(reg2, type2))));
        Datagen1201.Stats without = Datagen1201.apply(List.of(reg2, type2), s -> false, alone::contains);
        assertTrue(without.kept.isEmpty());
        assertEquals("java/lang/Object", reg2.superName);
    }

    @Test
    void aKeptProviderThatDoesNotLinkFallsBackToAShellWhoseConstructorThrows(@TempDir Path temp) throws Exception {
        // the kept provider calls a method 1.21.1's BlockStateProvider does not have: a hard gap
        ClassNode broken = provider("gt/data/RuntimeBlockStateProvider", "net/minecraftforge/client/model/generators/BlockStateProvider");
        MethodNode run = find(broken, "run");
        run.instructions.clear();
        run.instructions.add(new VarInsnNode(ALOAD, 0));
        run.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, "net/minecraftforge/client/model/generators/BlockStateProvider", "legacyConnectorTestNoSuchMethod", "()V", false));
        run.instructions.add(new InsnNode(RETURN));
        for (AbstractInsnNode in : find(broken, "<init>").instructions) {
            if (in instanceof MethodInsnNode mi) mi.owner = "net/minecraftforge/client/model/generators/BlockStateProvider";
        }
        ClassNode plugin = builder("gt/kjs/Plugin", "<clinit>", "()V", "gt/data/RuntimeBlockStateProvider");
        Path input = temp.resolve("in.jar");
        Path output = temp.resolve("out.jar");
        try (var jar = new JarOutputStream(Files.newOutputStream(input))) {
            for (ClassNode n : List.of(broken, plugin)) {
                ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
                n.accept(w);
                jar.putNextEntry(new JarEntry(n.name + ".class"));
                jar.write(w.toByteArray());
            }
        }
        LegacyJar legacy = new LegacyJar(input);
        legacy.version = LegacyVersion.V1_20_1;
        var result = new Forge1201Transformer(ShimIndex.empty()).transform(legacy, output);

        assertTrue(result.notes.stream().anyMatch(n -> n.startsWith("Loss: data generation class gt.data.RuntimeBlockStateProvider")), result.notes.toString());
        try (var jar = new JarFile(output.toFile())) {
            ClassNode out = new ClassNode();
            new ClassReader(jar.getInputStream(jar.getJarEntry("gt/data/RuntimeBlockStateProvider.class")).readAllBytes()).accept(out, 0);
            assertEquals("java/lang/Object", out.superName, "a shell");
            assertEquals(null, find(out, "run"));
            MethodNode init = find(out, "<init>");
            assertFalse(init == null, "the constructor stays, so the code that builds it links");
            assertTrue(init.instructions.getLast().getOpcode() == ATHROW, "and throws a named exception");
        }
    }

    @Test
    void aKeptProviderWithOneUnlinkedMethodKeepsTheRestAndThatMethodAnswersTheDefault(@TempDir Path temp) throws Exception {
        ClassNode kept = provider("gt/data/RuntimeBlockStateProvider", "lib/SomeBase");
        MethodNode broken = new MethodNode(ACC_PUBLIC, "extra", "()I", null, null);
        broken.instructions.add(new MethodInsnNode(INVOKESTATIC, "net/minecraft/world/level/block/Block", "legacyConnectorTestNoSuchMethod", "()I", false));
        broken.instructions.add(new InsnNode(IRETURN));
        broken.maxStack = 1;
        broken.maxLocals = 1;
        kept.methods.add(broken);
        find(kept, "run").instructions.clear();
        find(kept, "run").instructions.add(new InsnNode(RETURN));
        ClassNode plugin = builder("gt/kjs/Plugin", "<clinit>", "()V", "gt/data/RuntimeBlockStateProvider");
        Path input = temp.resolve("in.jar");
        Path output = temp.resolve("out.jar");
        try (var jar = new JarOutputStream(Files.newOutputStream(input))) {
            for (ClassNode n : List.of(kept, plugin)) {
                ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
                n.accept(w);
                jar.putNextEntry(new JarEntry(n.name + ".class"));
                jar.write(w.toByteArray());
            }
        }
        LegacyJar legacy = new LegacyJar(input);
        legacy.version = LegacyVersion.V1_20_1;
        var result = new Forge1201Transformer(ShimIndex.empty()).transform(legacy, output);

        assertTrue(result.notes.stream().anyMatch(n -> n.startsWith("Loss: gt.data.RuntimeBlockStateProvider.extra()I")), result.notes.toString());
        try (var jar = new JarFile(output.toFile())) {
            ClassNode out = new ClassNode();
            new ClassReader(jar.getInputStream(jar.getJarEntry("gt/data/RuntimeBlockStateProvider.class")).readAllBytes()).accept(out, 0);
            assertEquals("lib/SomeBase", out.superName, "not a shell");
            assertFalse(find(out, "run") == null, "the linking methods stay");
            MethodNode extra = find(out, "extra");
            assertEquals(ICONST_0, extra.instructions.getFirst().getOpcode(), "the unlinked method answers the default value");
        }
    }

    @Test
    void classesNestedInAKeptProviderAreNotShells() {
        ClassNode outer = provider("gt/data/GTBlockstateProvider", BSP);
        ClassNode record = cls("gt/data/GTBlockstateProvider$BlockStateGeneratorWrapper", "java/lang/Record");
        record.interfaces.add("net/neoforged/neoforge/client/model/generators/IGeneratedBlockState");
        MethodNode gen = new MethodNode(ACC_PUBLIC, "generator", "()Ljava/lang/Object;", null, null);
        gen.instructions.add(new InsnNode(ACONST_NULL));
        gen.instructions.add(new InsnNode(ARETURN));
        record.methods.add(gen);
        ClassNode plugin = builder("gt/kjs/Plugin", "<clinit>", "()V", "gt/data/GTBlockstateProvider");

        Datagen1201.Stats stats = Datagen1201.apply(List.of(outer, record, plugin), s -> false, s -> false);

        assertFalse(stats.shells.contains(record.name), stats.shells.toString());
        assertFalse(find(record, "generator") == null);
    }

    @Test
    void anItemOfAnotherJarsItemClassImplementingARecipeProviderInterfaceIsRunTimeCode() {
        // Industrial Foregoing: IFCustomItem extends Titanium's BasicItem, implements Titanium's IRecipeProvider and declares one method of its own
        ClassNode item = cls("ifo/item/IFCustomItem", "ti/item/BasicItem");
        item.interfaces.add("ti/api/IRecipeProvider");
        MethodNode own = new MethodNode(ACC_PUBLIC, "getCreatorModId", "(Lnet/minecraft/world/item/ItemStack;)Ljava/lang/String;", null, null);
        own.instructions.add(new InsnNode(ACONST_NULL));
        own.instructions.add(new InsnNode(ARETURN));
        item.methods.add(own);

        Datagen1201.Stats stats = Datagen1201.apply(List.of(item), s -> false, s -> false);

        assertEquals(0, stats.classes, stats.shells.toString());
        assertEquals("ti/item/BasicItem", item.superName);
    }

    @Test
    void enumConstantBodiesOfAProvidersEnumAreNotRunTimeConstructions() {
        // TConstruct's AbstractToolItemModelProvider$AmmoType: its <clinit> builds the constant bodies $1 and $2
        ClassNode provider = provider("tc/data/AbstractToolItemModelProvider", BSP);
        ClassNode ammo = builder("tc/data/AbstractToolItemModelProvider$AmmoType", "<clinit>", "()V", "tc/data/AbstractToolItemModelProvider$AmmoType$1");
        ammo.access |= ACC_ENUM;
        ClassNode body = cls("tc/data/AbstractToolItemModelProvider$AmmoType$1", "tc/data/AbstractToolItemModelProvider$AmmoType");

        Datagen1201.Stats stats = Datagen1201.apply(List.of(provider, ammo, body), s -> false, s -> false);

        assertTrue(stats.kept.isEmpty(), stats.kept.toString());
    }

    @Test
    void aDataGenerationClassThatKeptCodeUsesIsKept() {
        // GTCEu: RuntimeBlockStateProvider's constructor hands RuntimeExistingFileHelper.INSTANCE (an ExistingFileHelper) to its super constructor
        ClassNode helper = cls("gt/data/RuntimeExistingFileHelper", "net/neoforged/neoforge/common/data/ExistingFileHelper");
        helper.fields.add(new org.objectweb.asm.tree.FieldNode(ACC_PUBLIC | ACC_STATIC | ACC_FINAL, "INSTANCE", "Lgt/data/RuntimeExistingFileHelper;", null, null));
        ClassNode runtime = provider("gt/data/RuntimeBlockStateProvider", BSP);
        MethodNode init = find(runtime, "<init>");
        init.instructions.insertBefore(init.instructions.getFirst(), new org.objectweb.asm.tree.FieldInsnNode(GETSTATIC, helper.name, "INSTANCE", "L" + helper.name + ";"));
        init.instructions.insert(init.instructions.getFirst(), new InsnNode(POP));
        ClassNode plugin = builder("gt/kjs/Plugin", "<clinit>", "()V", "gt/data/RuntimeBlockStateProvider");

        Datagen1201.Stats stats = Datagen1201.apply(List.of(helper, runtime, plugin), s -> false, s -> false);

        assertTrue(stats.kept.contains(helper.name), stats.kept.toString());
        assertEquals("net/neoforged/neoforge/common/data/ExistingFileHelper", helper.superName, "not a shell");
    }

    @Test
    void aShellKeepsAnInterfaceOfItsJarThatAKeptClassKeeps() {
        // Registrate: RegistrateBlockstateProvider (kept) and RegistrateItemModelProvider (a shell) both implement RegistrateProvider, which ProviderType's
        // lambdas return them as
        ClassNode iface = cls("reg/providers/RegistrateProvider", "java/lang/Object");
        iface.access = ACC_PUBLIC | ACC_INTERFACE | ACC_ABSTRACT;
        iface.interfaces.add("net/minecraft/data/DataProvider");
        ClassNode kept = provider("reg/providers/RegistrateBlockstateProvider", BSP);
        kept.interfaces.add(iface.name);
        ClassNode items = provider("reg/providers/RegistrateItemModelProvider", "net/neoforged/neoforge/client/model/generators/ItemModelProvider");
        items.interfaces.add(iface.name);

        Datagen1201.Stats stats = Datagen1201.apply(List.of(iface, kept, items), s -> false, kept.name::equals);

        assertTrue(stats.kept.contains(iface.name), stats.kept.toString());
        assertTrue(stats.shells.contains(items.name));
        assertEquals(List.of(iface.name), items.interfaces, "the shell still implements it");
    }

    @Test
    void methodsThatKeptCodeCallsAreNotEmptied() {
        // LibX: a kept tag provider base reads DatagenContext.output(), a method whose types look like data generation
        ClassNode context = cls("lib/DatagenContext", "java/lang/Object");
        MethodNode output = new MethodNode(ACC_PUBLIC, "output", "()Lnet/minecraft/data/PackOutput;", null, null);
        output.instructions.add(new org.objectweb.asm.tree.InsnNode(ACONST_NULL));
        output.instructions.add(new org.objectweb.asm.tree.InsnNode(ARETURN));
        context.methods.add(output);
        MethodNode unused = new MethodNode(ACC_PUBLIC, "unused", "()Lnet/minecraft/data/PackOutput;", null, null);
        unused.instructions.add(new org.objectweb.asm.tree.InsnNode(ACONST_NULL));
        unused.instructions.add(new org.objectweb.asm.tree.InsnNode(ARETURN));
        context.methods.add(unused);
        ClassNode kept = provider("lib/CommonTagsProviderBase", BSP);
        MethodNode use = new MethodNode(ACC_PUBLIC, "use", "(Llib/DatagenContext;)V", null, null);
        use.instructions.add(new org.objectweb.asm.tree.VarInsnNode(ALOAD, 1));
        use.instructions.add(new org.objectweb.asm.tree.MethodInsnNode(INVOKEVIRTUAL, context.name, "output", "()Lnet/minecraft/data/PackOutput;", false));
        use.instructions.add(new org.objectweb.asm.tree.InsnNode(POP));
        use.instructions.add(new org.objectweb.asm.tree.InsnNode(RETURN));
        kept.methods.add(use);

        Datagen1201.Stats stats = Datagen1201.apply(List.of(context, kept), s -> false, kept.name::equals);

        assertFalse(stats.emptied.contains("lib/DatagenContext.output()Lnet/minecraft/data/PackOutput;"), stats.emptied.toString());
        assertTrue(stats.emptied.contains("lib/DatagenContext.unused()Lnet/minecraft/data/PackOutput;"), stats.emptied.toString());
    }
}
