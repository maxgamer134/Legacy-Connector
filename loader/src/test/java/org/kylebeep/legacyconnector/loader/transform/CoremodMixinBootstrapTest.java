package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/** {@link CoremodMixinBootstrap}: a coremod plugin that starts Mixin runs through where the plugins are asked, with and without a copy of Mixin in its jar. */
class CoremodMixinBootstrapTest implements Opcodes {
    private static final String MIXINS = "org/spongepowered/asm/mixin/Mixins", ENV = "org/spongepowered/asm/mixin/MixinEnvironment";

    @Test
    void aPluginThatStartsMixinAndAddsConfigsRunsThrough() throws Exception {
        MethodVisitor[] m = new MethodVisitor[1];
        ClassWriter w = type("mod/Plugin", m);
        MethodVisitor c = m[0];
        c.visitMethodInsn(INVOKESTATIC, "org/spongepowered/asm/launch/MixinBootstrap", "init", "()V", false);
        c.visitMethodInsn(INVOKESTATIC, "com/llamalad7/mixinextras/MixinExtrasBootstrap", "init", "()V", false);
        c.visitLdcInsn("mixins.mod.json");
        c.visitMethodInsn(INVOKESTATIC, MIXINS, "addConfiguration", "(Ljava/lang/String;)V", false);
        c.visitLdcInsn("mixins.late.json");
        c.visitInsn(ACONST_NULL);
        c.visitMethodInsn(INVOKESTATIC, MIXINS, "addConfiguration", "(Ljava/lang/String;Lorg/spongepowered/asm/mixin/extensibility/IMixinConfigSource;)V", false);
        c.visitInsn(ICONST_0);
        c.visitTypeInsn(ANEWARRAY, "java/lang/String");
        c.visitMethodInsn(INVOKESTATIC, MIXINS, "addConfigurations", "([Ljava/lang/String;)V", false);
        c.visitMethodInsn(INVOKESTATIC, ENV, "getDefaultEnvironment", "()L" + ENV + ";", false);
        c.visitLdcInsn("searge");
        c.visitMethodInsn(INVOKEVIRTUAL, ENV, "setObfuscationContext", "(Ljava/lang/String;)V", false);
        c.visitInsn(RETURN);
        c.visitMaxs(3, 1);
        c.visitEnd();
        byte[] out = CoremodMixinBootstrap.quiet(w.toByteArray());
        assertFalse(new String(out, StandardCharsets.ISO_8859_1).contains("setObfuscationContext"));
        java.util.Set<String> noted = StagedMixins.note();
        assertDoesNotThrow(() -> define("mod.Plugin", out, StagedMixins.class.getClassLoader()).getDeclaredConstructor().newInstance());
        assertEquals(java.util.Set.of("mixins.mod.json", "mixins.late.json"), noted, "what the plugin registers is known");
    }

    @Test
    void aPluginThatFindsMixinByReflectionMeetsTheStandIn() throws Exception {
        MethodVisitor[] m = new MethodVisitor[1];
        ClassWriter w = type("mod/ReflectivePlugin", m);
        m[0].visitInsn(RETURN);
        m[0].visitMaxs(1, 1);
        m[0].visitEnd();
        MethodVisitor c = w.visitMethod(ACC_PUBLIC | ACC_STATIC, "mixins", "()Ljava/lang/Class;", null, null);
        c.visitCode();
        c.visitLdcInsn("org.spongepowered.asm.mixin.Mixins");
        c.visitMethodInsn(INVOKESTATIC, "java/lang/Class", "forName", "(Ljava/lang/String;)Ljava/lang/Class;", false);
        c.visitInsn(ARETURN);
        c.visitMaxs(1, 0);
        c.visitEnd();
        Class<?> found = (Class<?>) define("mod.ReflectivePlugin", CoremodMixinBootstrap.quiet(w.toByteArray()), StagedMixins.class.getClassLoader()).getMethod("mixins").invoke(null);
        assertSame(StagedMixins.class, found);
        assertDoesNotThrow(() -> found.getDeclaredMethod("addConfiguration", String.class).invoke(null, "mixins.mod.json"));
        var requests = new java.util.ArrayList<StagedMixinRegistrations.Request>();
        var jar = java.nio.file.Path.of("mod.jar");
        StagedMixinRegistrations.begin(jar, requests);
        try {
            found.getDeclaredMethod("addConfiguration", String.class).invoke(null, "mixins.mod.json");
        } finally {
            StagedMixinRegistrations.end();
        }
        assertEquals(java.util.List.of(new StagedMixinRegistrations.Request(jar, "mixins.mod.json")), requests);
    }

    @Test
    void aBundledCopysClassLoaderCheckPasses() throws Exception {
        String name = "org/spongepowered/asm/service/mojang/MixinServiceLaunchWrapper";
        ClassWriter w = new ClassWriter(0);
        w.visit(V1_8, ACC_PUBLIC, name, null, "java/lang/Object", null);
        MethodVisitor c = w.visitMethod(ACC_PUBLIC | ACC_STATIC, "checkEnv", "(Ljava/lang/Object;)V", null, null);
        c.visitCode();
        c.visitTypeInsn(NEW, "java/lang/IllegalStateException");
        c.visitInsn(DUP);
        c.visitMethodInsn(INVOKESPECIAL, "java/lang/IllegalStateException", "<init>", "()V", false);
        c.visitInsn(ATHROW);
        c.visitMaxs(2, 1);
        c.visitEnd();
        Class<?> cls = define(name.replace('/', '.'), CoremodMixinBootstrap.quiet(w.toByteArray()));
        assertDoesNotThrow(() -> cls.getMethod("checkEnv", Object.class).invoke(null, "x"));
    }

    @Test
    void aClassWithoutMixinCallsStays() {
        MethodVisitor[] m = new MethodVisitor[1];
        ClassWriter w = type("mod/Other", m);
        m[0].visitInsn(RETURN);
        m[0].visitMaxs(1, 1);
        m[0].visitEnd();
        byte[] b = w.toByteArray();
        assertSame(b, CoremodMixinBootstrap.quiet(b));
    }

    private static ClassWriter type(String name, MethodVisitor[] constructor) {
        ClassWriter w = new ClassWriter(0);
        w.visit(V1_8, ACC_PUBLIC, name, null, "java/lang/Object", null);
        MethodVisitor c = w.visitMethod(ACC_PUBLIC, "<init>", "()V", null, null);
        c.visitCode();
        c.visitVarInsn(ALOAD, 0);
        c.visitMethodInsn(INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        constructor[0] = c;
        return w;
    }

    private static Class<?> define(String name, byte[] bytes) throws Exception {
        return define(name, bytes, null);
    }

    private static Class<?> define(String name, byte[] bytes, ClassLoader parent) throws Exception {
        return new ClassLoader(parent) {
            @Override
            protected Class<?> findClass(String n) throws ClassNotFoundException {
                if (!n.equals(name)) throw new ClassNotFoundException(n);
                return defineClass(n, bytes, 0, bytes.length);
            }
        }.loadClass(name);
    }
}
