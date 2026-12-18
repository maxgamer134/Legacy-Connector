package org.kylepitcock.legacyconnector.loader.transform.compat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylepitcock.legacyconnector.loader.transform.NativeClasses1201;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * Each WTHIT plugin of a translated jar is judged on its own against the installed native WTHIT: a plugin whose classes use only API the native build has
 * keeps its manifest entry; one that calls a method or names a class the native build lacks is left out.
 */
class WthitPlugins1201Test {
    private static final String REGISTRAR = "mcp/mobius/waila/api/IRegistrar";

    @TempDir
    Path dir;

    @BeforeEach
    void nativeWthit() throws IOException {
        ClassWriter cw = new ClassWriter(0);
        cw.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_INTERFACE | Opcodes.ACC_ABSTRACT, REGISTRAR, null, "java/lang/Object", null);
        cw.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT, "addComponent", "(Ljava/lang/Object;)V", null, null).visitEnd();
        cw.visitEnd();
        Path jar = dir.resolve("wthit.jar");
        try (OutputStream o = Files.newOutputStream(jar); ZipOutputStream z = new ZipOutputStream(o)) {
            z.putNextEntry(new ZipEntry(REGISTRAR + ".class"));
            z.write(cw.toByteArray());
            z.closeEntry();
        }
        NativeClasses1201.setJars(List.of(jar));
    }

    @AfterEach
    void reset() {
        NativeClasses1201.setJars(List.of());
    }

    /** A plugin class whose register(IRegistrar) calls {@code method} on the registrar, through a provider class of the jar. */
    private static Map<String, byte[]> plugin(String pluginName, String method, String typeUsed) {
        String provider = pluginName + "Provider";
        ClassWriter p = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        p.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, pluginName, null, "java/lang/Object", null);
        MethodVisitor mv = p.visitMethod(Opcodes.ACC_PUBLIC, "register", "(L" + REGISTRAR + ";)V", null, null);
        mv.visitCode();
        mv.visitVarInsn(Opcodes.ALOAD, 1);
        mv.visitMethodInsn(Opcodes.INVOKESTATIC, provider, "add", "(L" + REGISTRAR + ";)V", false);
        mv.visitInsn(Opcodes.RETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
        p.visitEnd();
        ClassWriter q = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        q.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, provider, null, "java/lang/Object", null);
        mv = q.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "add", "(L" + REGISTRAR + ";)V", null, null);
        mv.visitCode();
        mv.visitVarInsn(Opcodes.ALOAD, 0);
        mv.visitInsn(Opcodes.ACONST_NULL);
        mv.visitMethodInsn(Opcodes.INVOKEINTERFACE, REGISTRAR, method, "(Ljava/lang/Object;)V", true);
        if (typeUsed != null) mv.visitTypeInsn(Opcodes.NEW, typeUsed);
        mv.visitInsn(Opcodes.RETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
        q.visitEnd();
        Map<String, byte[]> out = new TreeMap<>();
        out.put(pluginName + ".class", p.toByteArray());
        out.put(provider + ".class", q.toByteArray());
        return out;
    }

    @Test
    void aPluginOnTheNativeApiIsKept() {
        assertNull(WthitPlugins1201.firstMissing(List.of("mod.a.Plugin"), plugin("mod/a/Plugin", "addComponent", null)));
    }

    @Test
    void aPluginCallingARemovedMethodIsLeftOut() {
        assertEquals("method " + REGISTRAR + ".addOverride(Ljava/lang/Object;)V",
                WthitPlugins1201.firstMissing(List.of("mod.b.Plugin"), plugin("mod/b/Plugin", "addOverride", null)));
    }

    @Test
    void aPluginNamingARemovedClassIsLeftOut() {
        assertEquals("class mcp/mobius/waila/api/IServerDataProvider",
                WthitPlugins1201.firstMissing(List.of("mod.c.Plugin"), plugin("mod/c/Plugin", "addComponent", "mcp/mobius/waila/api/IServerDataProvider")));
    }

    @Test
    void entryPointsOfBothManifestForms() {
        assertEquals(List.of("a.Plugin"), WthitPlugins1201.entryPoints(JsonParser.parseString("{\"initializer\":\"a.Plugin\",\"side\":\"*\"}")));
        assertEquals(List.of("b.Client"), WthitPlugins1201.entryPoints(JsonParser.parseString("{\"entrypoints\":{\"client\":\"b.Client\"}}")));
    }
}
