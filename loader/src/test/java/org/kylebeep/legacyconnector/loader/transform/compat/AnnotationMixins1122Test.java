package org.kylebeep.legacyconnector.loader.transform.compat;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.loader.LegacyJar;
import org.kylebeep.legacyconnector.loader.LegacyModDecl;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.kylebeep.legacyconnector.loader.shim.ClassInfo;
import org.kylebeep.legacyconnector.loader.shim.ShimIndex;
import org.kylebeep.legacyconnector.loader.transform.LegacyJarTransformer;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;

/** The mixins mods name with an annotation reach the classes while they are translated: the mods themselves list them only once they are constructed. */
class AnnotationMixins1122Test implements Opcodes {
    private static final String ANNOTATION = "com/enderio/core/common/mixin/SimpleMixin";
    private static final String POWERED = "t/Powered", MIXIN = "t/PoweredMixin", BANK = "t/Bank";
    @TempDir Path dir;

    private static ClassWriter type(int access, String name, String... interfaces) {
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(V1_8, access, name, null, "java/lang/Object", interfaces);
        return w;
    }

    private static void constructor(ClassWriter w) {
        MethodVisitor m = w.visitMethod(ACC_PUBLIC, "<init>", "()V", null, null);
        m.visitCode();
        m.visitVarInsn(ALOAD, 0);
        m.visitMethodInsn(INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        m.visitInsn(RETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();
    }

    private static void text(ClassWriter w, String method, String value) {
        MethodVisitor m = w.visitMethod(ACC_PUBLIC, method, "()Ljava/lang/String;", null, null);
        m.visitCode();
        m.visitLdcInsn(value);
        m.visitInsn(ARETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();
    }

    private static void fill(AnnotationVisitor a, String target, String... needs) {
        a.visit("value", Type.getObjectType(target));
        if (needs.length > 0) {
            AnnotationVisitor list = a.visitArray("dependencies");
            for (String id : needs) list.visit(null, id);
            list.visitEnd();
        }
        a.visitEnd();
    }

    /** {@code String capability() { return this.base(); }}: with a branch, so that its frame names the mixin. */
    private static void capability(ClassWriter w, String self, boolean itf) {
        MethodVisitor m = w.visitMethod(ACC_PUBLIC, "capability", "()Ljava/lang/String;", null, null);
        m.visitCode();
        org.objectweb.asm.Label there = new org.objectweb.asm.Label();
        m.visitVarInsn(ALOAD, 0);
        m.visitJumpInsn(IFNONNULL, there);
        m.visitInsn(ACONST_NULL);
        m.visitInsn(ARETURN);
        m.visitLabel(there);
        m.visitFrame(F_NEW, 1, new Object[] {self}, 0, new Object[0]);
        m.visitVarInsn(ALOAD, 0);
        m.visitMethodInsn(itf ? INVOKEINTERFACE : INVOKEVIRTUAL, self, "base", "()Ljava/lang/String;", itf);
        m.visitInsn(ARETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();
    }

    private static byte[] powered() {
        ClassWriter w = type(ACC_PUBLIC | ACC_ABSTRACT | ACC_INTERFACE, POWERED);
        text(w, "base", "base");
        return w.toByteArray();
    }

    private static byte[] mixin(String target, String... needs) {
        ClassWriter w = type(ACC_PUBLIC | ACC_ABSTRACT, MIXIN, POWERED);
        fill(w.visitAnnotation("L" + ANNOTATION + ";", true), target, needs);
        constructor(w);
        capability(w, MIXIN, false);
        return w.toByteArray();
    }

    private static byte[] item(String name, String own, String... interfaces) {
        ClassWriter w = type(ACC_PUBLIC, name, interfaces);
        constructor(w);
        if (own != null) text(w, "capability", own);
        return w.toByteArray();
    }

    private static byte[] apply(byte[] target, Set<String> present, byte[]... mixins) {
        return AnnotationMixins1122.of(java.util.Arrays.stream(mixins).map(b -> {
            ClassNode node = new ClassNode();
            new ClassReader(b).accept(node, 0);
            return node;
        }).toList(), present::contains).apply(target);
    }

    private static Object capabilityOf(String name, byte[] item) throws Exception {
        Map<String, byte[]> classes = new HashMap<>(Map.of(POWERED, powered(), name, item));
        Class<?> c = new ClassLoader(AnnotationMixins1122Test.class.getClassLoader()) {
            @Override
            protected Class<?> findClass(String n) throws ClassNotFoundException {
                byte[] b = classes.get(n.replace('.', '/'));
                if (b == null) throw new ClassNotFoundException(n);
                return defineClass(n, b, 0, b.length);
            }
        }.loadClass(name.replace('/', '.'));
        return c.getMethod("capability").invoke(c.getConstructor().newInstance());
    }

    @Test
    void aClassThatListsTheInterfaceGetsTheMethodAndItRuns() throws Exception {
        assertEquals("base", capabilityOf(BANK, apply(item(BANK, null, POWERED), Set.of(), mixin(POWERED))));
        assertEquals("own", capabilityOf(BANK, apply(item(BANK, "own", POWERED), Set.of(), mixin(POWERED))), "the class's own method stays");
    }

    @Test
    void aNamedClassGetsInterfacesAndTheMethodsOfAnInterfaceMixin() throws Exception {
        ClassWriter w = type(ACC_PUBLIC | ACC_ABSTRACT | ACC_INTERFACE, MIXIN, POWERED);
        fill(w.visitAnnotation("L" + ANNOTATION + ";", true), BANK, "lib|API");
        capability(w, MIXIN, true);
        byte[] bank = item(BANK, null);
        assertSame(bank, apply(bank, Set.of("lib"), w.toByteArray()), "the API it needs is not there");
        byte[] changed = apply(bank, Set.of("lib|API"), w.toByteArray());
        assertArrayEquals(new String[] {POWERED}, new ClassReader(changed).getInterfaces());
        assertEquals("base", capabilityOf(BANK, changed));
    }

    @Test
    void severalOnOneMixin() throws Exception {
        ClassWriter w = type(ACC_PUBLIC | ACC_ABSTRACT, MIXIN, POWERED);
        AnnotationVisitor list = w.visitAnnotation("L" + ANNOTATION + "$SimpleMixinList;", true).visitArray("value");
        fill(list.visitAnnotation(null, "L" + ANNOTATION + ";"), "t/Other");
        fill(list.visitAnnotation(null, "L" + ANNOTATION + ";"), BANK);
        list.visitEnd();
        capability(w, MIXIN, false);
        assertEquals("base", capabilityOf(BANK, apply(item(BANK, null), Set.of(), w.toByteArray())));
        assertEquals("base", capabilityOf("t/Other", apply(item("t/Other", null), Set.of(), w.toByteArray())));
    }

    @Test
    void otherClassesInterfacesAndTheMixinsThemselvesStay() {
        byte[] other = item("t/Other", null), self = mixin(POWERED), itf = powered();
        assertSame(other, apply(other, Set.of(), mixin(POWERED)));
        assertSame(self, apply(self, Set.of(), self));
        assertSame(itf, apply(itf, Set.of(), mixin(POWERED)));
    }

    private LegacyJar jar(String id, String dependencies, byte[]... classes) throws Exception {
        Path file = dir.resolve(id + ".jar");
        try (var out = new JarOutputStream(Files.newOutputStream(file))) {
            for (byte[] c : classes) {
                out.putNextEntry(new JarEntry(new ClassReader(c).getClassName() + ".class"));
                out.write(c);
                out.closeEntry();
            }
        }
        LegacyJar jar = new LegacyJar(file);
        jar.version = LegacyVersion.V1_12_2;
        LegacyModDecl mod = new LegacyModDecl();
        mod.legacyId = id;
        mod.dependencies = dependencies;
        jar.mods.add(mod);
        return jar;
    }

    /** What the translation starts from, and what the other jars of the set are told about the class. */
    @Test
    void theJarsOfASetAreReadWithTheMembersAdded() throws Exception {
        ClassWriter api = type(ACC_ABSTRACT | ACC_INTERFACE | ACC_SYNTHETIC, "lib/api/package-info");
        AnnotationVisitor a = api.visitAnnotation("Lnet/minecraftforge/fml/common/API;", true);
        a.visit("provides", "lib|API");
        a.visitEnd();
        LegacyJar core = jar("core", "", type(ACC_PUBLIC | ACC_ABSTRACT | ACC_INTERFACE | ACC_ANNOTATION, ANNOTATION, "java/lang/annotation/Annotation").toByteArray());
        LegacyJar mod = jar("mod", "after:jei;required-after:Core@[1.0,)", powered(), mixin(POWERED, "lib|API", "Third"));
        LegacyJar addon = jar("addon", "required-after:mod", item(BANK, null, POWERED)), lib = jar("lib", "", api.toByteArray()), third = jar("third", "");
        assertTrue(bank(List.of(core, mod, addon, lib, third)).hasMethod("capability", "()Ljava/lang/String;"));
        assertFalse(bank(List.of(core, mod, addon, third)).hasMethod("capability", "()Ljava/lang/String;"), "without the API");
        assertFalse(bank(List.of(core, mod, addon, lib)).hasMethod("capability", "()Ljava/lang/String;"), "without the mod");
    }

    private static ClassInfo bank(List<LegacyJar> set) throws Exception {
        LegacyJarTransformer transformer = new LegacyJarTransformer(new ShimIndex(Map.of()), AnnotationMixins1122Test.class.getClassLoader())
                .presentMods(set.stream().flatMap(j -> j.mods.stream()).map(m -> m.legacyId).toList()).annotationMixins(set);
        for (LegacyJar jar : set) for (ClassInfo c : transformer.scan(jar, Set.of())) if (BANK.equals(c.originalName)) return c;
        throw new AssertionError("the class is gone");
    }
}
