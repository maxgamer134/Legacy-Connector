package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.CleanupMode;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.loader.LegacyJar;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.commons.Remapper;
import org.objectweb.asm.tree.ClassNode;

/**
 * The scan shows a class under its obfuscated and its deobfuscated name, since it cannot know which one a coremod expects. A transformer that patched the class under
 * one name is not asked about it again: it would find nothing and log a failure (Fisk's Superheroes: "Patching Class ItemBow FAILED!", twice for every class).
 */
class CoremodShownOnceTest {
    static final String ASKED = "legacyconnector.test.shownOnce";

    private static ClassWriter type(String name, String iface) {
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        w.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC, name, null, "java/lang/Object", iface == null ? null : new String[] {iface});
        MethodVisitor c = w.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        c.visitCode();
        c.visitVarInsn(Opcodes.ALOAD, 0);
        c.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        c.visitInsn(Opcodes.RETURN);
        c.visitMaxs(0, 0);
        c.visitEnd();
        return w;
    }

    private static final String PLUGIN_AT = "legacyconnector.test.pluginAt";

    /** Puts the location of the running class's code source on the stack, as text. */
    private static void location(MethodVisitor m) {
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/Object", "getClass", "()Ljava/lang/Class;", false);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/Class", "getProtectionDomain", "()Ljava/security/ProtectionDomain;", false);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/security/ProtectionDomain", "getCodeSource", "()Ljava/security/CodeSource;", false);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/security/CodeSource", "getLocation", "()Ljava/net/URL;", false);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/net/URL", "toString", "()Ljava/lang/String;", false);
    }

    private static byte[] plugin() {
        return plugin(null);
    }

    private static byte[] plugin(String accessTransformer) {
        ClassWriter w = type("my/Plugin", "net/minecraftforge/fml/relauncher/IFMLLoadingPlugin");
        MethodVisitor m = w.visitMethod(Opcodes.ACC_PUBLIC, "getASMTransformerClass", "()[Ljava/lang/String;", null, null);
        m.visitCode();
        m.visitInsn(Opcodes.ICONST_1);
        m.visitTypeInsn(Opcodes.ANEWARRAY, "java/lang/String");
        m.visitInsn(Opcodes.DUP);
        m.visitInsn(Opcodes.ICONST_0);
        m.visitLdcInsn("my.Transformer");
        m.visitInsn(Opcodes.AASTORE);
        m.visitInsn(Opcodes.ARETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();
        for (String[] s : new String[][] {{"getModContainerClass", "()Ljava/lang/String;"}, {"getSetupClass", "()Ljava/lang/String;"}, {"getAccessTransformerClass", "()Ljava/lang/String;"}}) {
            m = w.visitMethod(Opcodes.ACC_PUBLIC, s[0], s[1], null, null);
            m.visitCode();
            if (accessTransformer != null && s[0].equals("getAccessTransformerClass")) m.visitLdcInsn(accessTransformer);
            else m.visitInsn(Opcodes.ACONST_NULL);
            m.visitInsn(Opcodes.ARETURN);
            m.visitMaxs(0, 0);
            m.visitEnd();
        }
        m = w.visitMethod(Opcodes.ACC_PUBLIC, "injectData", "(Ljava/util/Map;)V", null, null);
        m.visitCode();
        m.visitLdcInsn(PLUGIN_AT);
        location(m);
        m.visitMethodInsn(Opcodes.INVOKESTATIC, "java/lang/System", "setProperty", "(Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;", false);
        m.visitInsn(Opcodes.POP);
        m.visitInsn(Opcodes.RETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();
        w.visitEnd();
        return w.toByteArray();
    }

    /** Notes each name it is asked about, and adds a field to the class {@code qa} only. */
    static byte[] transformer() {
        ClassWriter w = type("my/Transformer", "net/minecraft/launchwrapper/IClassTransformer");
        MethodVisitor m = w.visitMethod(Opcodes.ACC_PUBLIC, "transform", "(Ljava/lang/String;Ljava/lang/String;[B)[B", null, null);
        m.visitCode();
        m.visitLdcInsn(ASKED);
        m.visitLdcInsn(ASKED);
        m.visitLdcInsn("");
        m.visitMethodInsn(Opcodes.INVOKESTATIC, "java/lang/System", "getProperty", "(Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;", false);
        m.visitVarInsn(Opcodes.ALOAD, 1);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/String", "concat", "(Ljava/lang/String;)Ljava/lang/String;", false);
        m.visitLdcInsn(" ");
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/String", "concat", "(Ljava/lang/String;)Ljava/lang/String;", false);
        m.visitMethodInsn(Opcodes.INVOKESTATIC, "java/lang/System", "setProperty", "(Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;", false);
        m.visitInsn(Opcodes.POP);
        Label other = new Label();
        m.visitLdcInsn("qa");
        m.visitVarInsn(Opcodes.ALOAD, 1);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/String", "equals", "(Ljava/lang/Object;)Z", false);
        m.visitJumpInsn(Opcodes.IFEQ, other);
        m.visitTypeInsn(Opcodes.NEW, "org/objectweb/asm/ClassWriter");
        m.visitInsn(Opcodes.DUP);
        m.visitInsn(Opcodes.ICONST_0);
        m.visitMethodInsn(Opcodes.INVOKESPECIAL, "org/objectweb/asm/ClassWriter", "<init>", "(I)V", false);
        m.visitVarInsn(Opcodes.ASTORE, 4);
        m.visitTypeInsn(Opcodes.NEW, "org/objectweb/asm/ClassReader");
        m.visitInsn(Opcodes.DUP);
        m.visitVarInsn(Opcodes.ALOAD, 3);
        m.visitMethodInsn(Opcodes.INVOKESPECIAL, "org/objectweb/asm/ClassReader", "<init>", "([B)V", false);
        m.visitVarInsn(Opcodes.ALOAD, 4);
        m.visitInsn(Opcodes.ICONST_0);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "org/objectweb/asm/ClassReader", "accept", "(Lorg/objectweb/asm/ClassVisitor;I)V", false);
        m.visitVarInsn(Opcodes.ALOAD, 4);
        m.visitInsn(Opcodes.ICONST_1);
        m.visitLdcInsn("added");
        m.visitLdcInsn("I");
        m.visitInsn(Opcodes.ACONST_NULL);
        m.visitInsn(Opcodes.ACONST_NULL);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "org/objectweb/asm/ClassWriter", "visitField", "(ILjava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/Object;)Lorg/objectweb/asm/FieldVisitor;", false);
        m.visitInsn(Opcodes.POP);
        m.visitVarInsn(Opcodes.ALOAD, 4);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "org/objectweb/asm/ClassWriter", "toByteArray", "()[B", false);
        m.visitInsn(Opcodes.ARETURN);
        m.visitLabel(other);
        m.visitVarInsn(Opcodes.ALOAD, 3);
        m.visitInsn(Opcodes.ARETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();
        w.visitEnd();
        return w.toByteArray();
    }

    /** Notes whether its class loader has the obfuscated class {@code qb} as a file. */
    private static byte[] reader() {
        ClassWriter w = type("my/Transformer", "net/minecraft/launchwrapper/IClassTransformer");
        MethodVisitor m = w.visitMethod(Opcodes.ACC_PUBLIC, "transform", "(Ljava/lang/String;Ljava/lang/String;[B)[B", null, null);
        m.visitCode();
        m.visitLdcInsn(ASKED);
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/Object", "getClass", "()Ljava/lang/Class;", false);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/Class", "getClassLoader", "()Ljava/lang/ClassLoader;", false);
        m.visitLdcInsn("qb.class");
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/ClassLoader", "getResourceAsStream", "(Ljava/lang/String;)Ljava/io/InputStream;", false);
        m.visitMethodInsn(Opcodes.INVOKESTATIC, "java/util/Objects", "nonNull", "(Ljava/lang/Object;)Z", false);
        m.visitMethodInsn(Opcodes.INVOKESTATIC, "java/lang/String", "valueOf", "(Z)Ljava/lang/String;", false);
        m.visitMethodInsn(Opcodes.INVOKESTATIC, "java/lang/System", "setProperty", "(Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;", false);
        m.visitInsn(Opcodes.POP);
        m.visitVarInsn(Opcodes.ALOAD, 3);
        m.visitInsn(Opcodes.ARETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();
        w.visitEnd();
        return w.toByteArray();
    }

    @Test
    void aTransformerThatPatchedAClassIsNotAskedAgain(@TempDir(cleanup = CleanupMode.NEVER) Path dir) throws Exception {
        var transformers = load(dir, transformer());
        assertEquals(1, transformers.names().size());
        System.clearProperty(ASKED); // what loading the coremod asked
        var changes = CoremodHookScan.changes(transformers, oldClasses(), "1.12.2", c -> {});
        assertEquals(List.of("net/minecraft/test/Patched"), changes.stream().map(CoremodHookScan.Change::className).toList());
        assertEquals("qa qb net.minecraft.test.Other qb", System.clearProperty(ASKED).strip());
    }

    /** A class of Forge's own names Minecraft's by their obfuscated names in its jar: what a coremod changed is listed in the deobfuscated ones. */
    @Test
    void aClassOfForgesOwnIsShownLikeMinecrafts(@TempDir(cleanup = CleanupMode.NEVER) Path dir) throws Exception {
        String gen = "net/minecraftforge/event/terraingen/TerrainGen", shown = gen.replace('/', '.');
        ClassNode c = new ClassNode();
        new ClassReader(transformer()).accept(c, 0);
        for (var m : c.methods) for (var i : m.instructions) if (i instanceof org.objectweb.asm.tree.LdcInsnNode l && "qa".equals(l.cst)) l.cst = shown;
        ClassWriter patches = new ClassWriter(0);
        c.accept(patches);
        ClassWriter w = type(gen, null);
        w.visitField(Opcodes.ACC_PUBLIC, "world", "Lqa;", null, null).visitEnd();
        w.visitEnd();
        Path jar = dir.resolve("forge.jar");
        try (var zip = new java.util.zip.ZipOutputStream(java.nio.file.Files.newOutputStream(jar))) {
            zip.putNextEntry(new java.util.zip.ZipEntry(gen + ".class"));
            zip.write(w.toByteArray());
        }
        var transformers = load(dir, patches.toByteArray());
        System.clearProperty(ASKED);
        var changes = CoremodHookScan.forgeChanges(transformers, ForgeBinPatches.of(jar), oldClasses(), "1.12.2");
        assertEquals(shown, System.clearProperty(ASKED).strip(), "shown once");
        assertEquals(List.of(gen), changes.stream().map(CoremodHookScan.Change::className).toList());
        assertEquals("Lnet/minecraft/test/Patched;", changes.getFirst().before().fields.getFirst().desc);
        assertEquals(List.of("world", "added"), changes.getFirst().after().fields.stream().map(f -> f.name).toList());
    }

    /** The old game's sound library is not in its jar: the stand-in the game runs is shown under the library's name. */
    @Test
    void aClassOfTheSoundLibraryIsShown(@TempDir(cleanup = CleanupMode.NEVER) Path dir) throws Exception {
        String config = "paulscode/sound/SoundSystemConfig", standIn = LegacyVersion.V1_12_2.shimPrefix() + config, shown = config.replace('/', '.');
        ClassNode c = new ClassNode();
        new ClassReader(transformer()).accept(c, 0);
        for (var m : c.methods) for (var i : m.instructions) if (i instanceof org.objectweb.asm.tree.LdcInsnNode l && "qa".equals(l.cst)) l.cst = shown;
        ClassWriter patches = new ClassWriter(0);
        c.accept(patches);
        ClassWriter w = type(standIn, null);
        w.visitField(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC, "self", "L" + standIn + ";", null, null).visitEnd();
        w.visitEnd();
        Path file = dir.resolve("runtime").resolve(standIn + ".class");
        Files.createDirectories(file.getParent());
        Files.write(file, w.toByteArray());
        var transformers = load(dir, patches.toByteArray());
        System.clearProperty(ASKED);
        var classes = new java.util.HashMap<String, org.kylebeep.legacyconnector.loader.shim.ClassInfo>();
        for (String name : new String[] {standIn, LegacyVersion.V1_7_10.shimPrefix() + config, LegacyVersion.V1_12_2.shimPrefix() + "org/lwjgl/Sys"}) {
            classes.put(name, new org.kylebeep.legacyconnector.loader.shim.ClassInfo(name, "java/lang/Object", List.of(), Opcodes.ACC_PUBLIC));
        }
        var changes = CoremodHookScan.libraryChanges(transformers, new org.kylebeep.legacyconnector.loader.shim.ShimIndex(classes), oldClasses(), "1.12.2");
        assertEquals(shown, System.clearProperty(ASKED).strip(), "shown once, and nothing else");
        assertEquals(List.of(config), changes.stream().map(CoremodHookScan.Change::className).toList());
        assertEquals("L" + config + ";", changes.getFirst().before().fields.getFirst().desc);
        assertEquals(List.of("self", "added"), changes.getFirst().after().fields.stream().map(f -> f.name).toList());
    }

    @Test
    void aTransformerReadsMinecraftsClassesUnderTheirObfuscatedNames(@TempDir(cleanup = CleanupMode.NEVER) Path dir) throws Exception {
        var transformers = load(dir, reader());
        System.clearProperty(ASKED);
        CoremodHookScan.changes(transformers, oldClasses(), "1.12.2", c -> {});
        assertEquals("true", System.clearProperty(ASKED));
        transformers.applyToVanilla("qa", "net.minecraft.test.Patched", oldClasses().classes().get("qa"), false, "1.12.2", true, (name, result) -> {});
        assertEquals("false", System.clearProperty(ASKED), "only while they are shown");
    }

    /** Notes what FML's remapper calls the method {@code a} of the obfuscated class {@code qa}, and its class. */
    private static byte[] asker() {
        String remapper = "net/minecraftforge/fml/common/asm/transformers/deobf/FMLDeobfuscatingRemapper";
        ClassWriter w = type("my/Transformer", "net/minecraft/launchwrapper/IClassTransformer");
        MethodVisitor m = w.visitMethod(Opcodes.ACC_PUBLIC, "transform", "(Ljava/lang/String;Ljava/lang/String;[B)[B", null, null);
        m.visitCode();
        m.visitLdcInsn(ASKED);
        m.visitFieldInsn(Opcodes.GETSTATIC, remapper, "INSTANCE", "L" + remapper + ";");
        m.visitLdcInsn("qa");
        m.visitLdcInsn("a");
        m.visitLdcInsn("(Lqb;)V");
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, remapper, "mapMethodName", "(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;", false);
        m.visitFieldInsn(Opcodes.GETSTATIC, remapper, "INSTANCE", "L" + remapper + ";");
        m.visitLdcInsn("(Lqb;)V");
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, remapper, "mapMethodDesc", "(Ljava/lang/String;)Ljava/lang/String;", false);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/String", "concat", "(Ljava/lang/String;)Ljava/lang/String;", false);
        m.visitMethodInsn(Opcodes.INVOKESTATIC, "java/lang/System", "setProperty", "(Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;", false);
        m.visitInsn(Opcodes.POP);
        m.visitVarInsn(Opcodes.ALOAD, 3);
        m.visitInsn(Opcodes.ARETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();
        w.visitEnd();
        return w.toByteArray();
    }

    @Test
    void fmlsRemapperKnowsTheNamesBehindTheObfuscatedOnes(@TempDir(cleanup = CleanupMode.NEVER) Path dir) throws Exception {
        var transformers = load(dir, asker());
        CoremodHookScan.changes(transformers, oldClasses(), "1.12.2", c -> {});
        assertEquals("func_1_a(Lnet/minecraft/test/Other;)V", System.clearProperty(ASKED));
        transformers.applyToVanilla("qa", "net.minecraft.test.Patched", oldClasses().classes().get("qa"), false, "1.12.2", true, (name, result) -> {});
        assertEquals("a(Lqb;)V", System.clearProperty(ASKED), "a mod's own classes have SRG names already");
    }

    private static final String URLS = "legacyconnector.test.urls";

    /** Notes where its own class came from, and the last URL of the loader behind the launch class loader (LaunchWrapper's: the JVM's class path). */
    private static byte[] locator() {
        ClassWriter w = type("my/Transformer", "net/minecraft/launchwrapper/IClassTransformer");
        MethodVisitor m = w.visitMethod(Opcodes.ACC_PUBLIC, "transform", "(Ljava/lang/String;Ljava/lang/String;[B)[B", null, null);
        m.visitCode();
        m.visitLdcInsn(ASKED);
        location(m);
        // the test reads the URLs: a cast to URLClassLoader and Method.invoke are redirected to the runtime, which is not on the loader's test class path
        m.visitMethodInsn(Opcodes.INVOKESTATIC, "java/lang/System", "getProperties", "()Ljava/util/Properties;", false);
        m.visitLdcInsn(URLS);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/util/Properties", "get", "(Ljava/lang/Object;)Ljava/lang/Object;", false);
        m.visitTypeInsn(Opcodes.CHECKCAST, "java/util/function/Function");
        m.visitFieldInsn(Opcodes.GETSTATIC, "net/minecraft/launchwrapper/Launch", "classLoader", "Lnet/minecraft/launchwrapper/LaunchClassLoader;");
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/Object", "getClass", "()Ljava/lang/Class;", false);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/Class", "getClassLoader", "()Ljava/lang/ClassLoader;", false);
        m.visitMethodInsn(Opcodes.INVOKEINTERFACE, "java/util/function/Function", "apply", "(Ljava/lang/Object;)Ljava/lang/Object;", true);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/Object", "toString", "()Ljava/lang/String;", false);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/String", "concat", "(Ljava/lang/String;)Ljava/lang/String;", false);
        m.visitMethodInsn(Opcodes.INVOKESTATIC, "java/lang/System", "setProperty", "(Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;", false);
        m.visitInsn(Opcodes.POP);
        m.visitVarInsn(Opcodes.ALOAD, 3);
        m.visitInsn(Opcodes.ARETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();
        w.visitEnd();
        return w.toByteArray();
    }

    @Test
    void aCoremodFindsItsJarAndTheMinecraftJar(@TempDir(cleanup = CleanupMode.NEVER) Path dir) throws Exception {
        java.util.function.Function<ClassLoader, String> urls = loader -> List.of(((java.net.URLClassLoader) loader).getURLs()).toString();
        System.getProperties().put(URLS, urls);
        var transformers = load(dir, locator());
        assertEquals(dir.resolve("my.jar"), Path.of(java.net.URI.create(System.clearProperty(PLUGIN_AT))), "FML kept plugins from the transformers: the jar itself");
        CoremodHookScan.changes(transformers, oldClasses(), "1.12.2", c -> {});
        String said = System.clearProperty(ASKED);
        assertNotNull(said, "the transformer ran through");
        assertTrue(said.startsWith("jar:file:") && said.contains("my.jar!/my/Transformer.class["), said);
        assertTrue(said.endsWith("/client-old.jar]"), said);
        transformers.applyToVanilla("qa", "net.minecraft.test.Patched", oldClasses().classes().get("qa"), false, "1.12.2", true, (name, result) -> {});
        assertFalse(System.clearProperty(ASKED).contains("client-old.jar"), "only while Minecraft's classes are shown");
        System.getProperties().remove(URLS);
    }

    /** FML ran the class named there as a transformer behind its deobfuscation (Astral Sorcery's patches of Minecraft all come from one). */
    @Test
    void theAccessTransformerClassIsATransformerToo(@TempDir(cleanup = CleanupMode.NEVER) Path dir) throws Exception {
        ClassWriter rules = new ClassWriter(0);
        String fml = "net/minecraftforge/fml/common/asm/transformers/AccessTransformer";
        rules.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC, "my/Rules", null, fml, null);
        MethodVisitor c = rules.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        c.visitCode();
        c.visitVarInsn(Opcodes.ALOAD, 0);
        c.visitMethodInsn(Opcodes.INVOKESPECIAL, fml, "<init>", "()V", false);
        c.visitInsn(Opcodes.RETURN);
        c.visitMaxs(1, 1);
        c.visitEnd();
        rules.visitEnd();
        ClassWriter renamed = new ClassWriter(0);
        new ClassReader(transformer()).accept(new org.objectweb.asm.commons.ClassRemapper(renamed, new org.objectweb.asm.commons.SimpleRemapper("my/Transformer", "my/Late")), 0);
        var transformers = load(Files.createDirectories(dir.resolve("a")), plugin("my.Late"), asker(), "my/Late", renamed.toByteArray());
        assertEquals(List.of("my.Transformer", "my.Late"), List.copyOf(transformers.names()));
        System.clearProperty(ASKED);
        var changes = CoremodHookScan.changes(transformers, oldClasses(), "1.12.2", x -> {});
        System.clearProperty(ASKED);
        assertEquals(List.of("my.Late"), changes.stream().map(CoremodHookScan.Change::transformer).toList(), "it saw the class once, in SRG names");
        assertEquals(1, load(Files.createDirectories(dir.resolve("b")), plugin("my.Rules"), transformer(), "my/Rules", rules.toByteArray()).names().size(), "a rules file is no patch");
    }

    @Test
    void aWriterTakesMethodsBeforeItsClassIsRead() {
        byte[] old = type("my/Player", "java/lang/Runnable").toByteArray();
        ClassReader reader = new ClassReader(old);
        ClassWriter w = new CompatClassWriter(reader, ClassWriter.COMPUTE_MAXS);
        MethodVisitor m = w.visitMethod(Opcodes.ACC_PUBLIC, "added", "(Z)Z", null, null);
        m.visitCode();
        var end = new org.objectweb.asm.Label();
        m.visitVarInsn(Opcodes.ILOAD, 1);
        m.visitJumpInsn(Opcodes.IFEQ, end);
        m.visitInsn(Opcodes.ICONST_1);
        m.visitInsn(Opcodes.IRETURN);
        m.visitLabel(end);
        m.visitFrame(Opcodes.F_SAME, 0, null, 0, null);
        m.visitInsn(Opcodes.ICONST_0);
        m.visitInsn(Opcodes.IRETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();
        reader.accept(w, 0);
        ClassReader result = new ClassReader(w.toByteArray());
        assertEquals("my/Player", result.getClassName());
        assertEquals(List.of("java/lang/Runnable"), List.of(result.getInterfaces()));
        ClassNode node = new ClassNode();
        result.accept(node, 0);
        assertEquals(reader.readUnsignedShort(6), node.version & 0xFFFF, "the class's own version, not the placeholder's");
        assertTrue(node.methods.stream().anyMatch(x -> x.name.equals("added")));
    }

    static LegacyCoreModTransformers load(Path dir, byte[] transformer) throws Exception {
        return load(dir, plugin(), transformer, null, null);
    }

    private static LegacyCoreModTransformers load(Path dir, byte[] plugin, byte[] transformer, String more, byte[] moreClass) throws Exception {
        Path file = dir.resolve("my.jar");
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(file))) {
            zip.putNextEntry(new ZipEntry("my/Plugin.class"));
            zip.write(plugin);
            zip.putNextEntry(new ZipEntry("my/Transformer.class"));
            zip.write(transformer);
            if (more != null) {
                zip.putNextEntry(new ZipEntry(more + ".class"));
                zip.write(moreClass);
            }
        }
        LegacyJar jar = new LegacyJar(file);
        jar.version = LegacyVersion.V1_12_2;
        jar.coreModClass = "my.Plugin";
        Path cache = Files.createDirectories(dir.resolve("cache"));
        return LegacyCoreModTransformers.load(List.of(jar), cache, dir, "CLIENT", Files.createDirectories(dir.resolve("runtime")), LegacyVersion.V1_12_2);
    }

    static CoremodHookScan.OldClasses oldClasses() {
        var classes = new TreeMap<String, byte[]>();
        for (String name : new String[] {"qa", "qb"}) {
            ClassWriter w = type(name, null);
            w.visitEnd();
            classes.put(name, w.toByteArray());
        }
        Remapper srg = new Remapper() {
            @Override
            public String map(String name) {
                return name.equals("qa") ? "net/minecraft/test/Patched" : name.equals("qb") ? "net/minecraft/test/Other" : name;
            }

            @Override
            public String mapMethodName(String owner, String name, String desc) {
                return owner.equals("qa") && name.equals("a") && desc.equals("(Lqb;)V") ? "func_1_a" : name;
            }
        };
        return new CoremodHookScan.OldClasses(classes, srg, Path.of("client-old.jar"));
    }
}
