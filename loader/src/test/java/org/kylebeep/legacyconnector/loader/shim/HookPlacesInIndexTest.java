package org.kylebeep.legacyconnector.loader.shim;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.ByteArrayInputStream;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;

/** The index names the run time's places for 1.7.10 hooks: read from the string constants of its classes. */
class HookPlacesInIndexTest {
    private static final String HEAL = "net/minecraft/entity/EntityLivingBase.func_70691_i(F)V#head-variable", SPACE = "net/minecraft/entity/Entity.a()V#cancel-after:aload 0";

    @Test
    void theKeysSurviveTheFile() throws Exception {
        StringWriter out = new StringWriter();
        new ShimIndex(Map.of(), Map.of(), Set.of(HEAL, SPACE)).write(out);
        assertEquals(Set.of(HEAL, SPACE), ShimIndex.read(new ByteArrayInputStream(out.toString().getBytes(StandardCharsets.UTF_8))).places());
    }

    /** A key at a method's start is made at run time of the method's name. */
    @Test
    void theStartsOfNamedMethodsAreTaken() {
        String method = "cpw/mods/fml/client/FMLClientHandler.a(I)V";
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC, "a/Sites", null, "java/lang/Object", null);
        var m = w.visitMethod(Opcodes.ACC_STATIC, "<clinit>", "()V", null, null);
        m.visitLdcInsn("net/minecraft/entity/Entity.other()V");
        m.visitInsn(Opcodes.POP);
        m.visitLdcInsn(method);
        m.visitLdcInsn("aload 0");
        m.visitMethodInsn(Opcodes.INVOKESTATIC, "a/Index", "heads", "(Ljava/lang/String;Ljava/lang/String;)V", false);
        m.visitInsn(Opcodes.RETURN);
        m.visitMaxs(0, 0);
        Set<String> out = new HashSet<>();
        ShimIndexGenerator.places(w.toByteArray(), out);
        assertEquals(Set.of(method + "#head", method + "#head-cancel"), out);
    }

    @Test
    void onlyKeysAreTaken() {
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC, "a/Sites", null, "java/lang/Object", null);
        var m = w.visitMethod(Opcodes.ACC_STATIC, "<clinit>", "()V", null, null);
        for (String s : new String[] {"heal amount", HEAL, "=" + SPACE, "net/minecraft/entity/Entity", "net/minecraft/entity/Entity.a()V"}) {
            m.visitLdcInsn(s);
            m.visitInsn(Opcodes.POP);
        }
        m.visitInsn(Opcodes.RETURN);
        m.visitMaxs(0, 0);
        Set<String> out = new HashSet<>();
        ShimIndexGenerator.places(w.toByteArray(), out);
        assertEquals(Set.of(HEAL, SPACE), out);
    }
}
