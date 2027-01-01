package org.kylebeep.legacyconnector.loader.shim;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.ByteArrayInputStream;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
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

    @Test
    void thePlacesOf1122AreKeptApart() throws Exception {
        StringWriter out = new StringWriter();
        new ShimIndex(Map.of(), Map.of(), Set.of(HEAL), Set.of(SPACE)).write(out);
        ShimIndex read = ShimIndex.read(new ByteArrayInputStream(out.toString().getBytes(StandardCharsets.UTF_8)));
        assertEquals(List.of(Set.of(HEAL), Set.of(SPACE), Set.of(HEAL, SPACE)), List.of(read.places(), read.places1122(), read.placesFor1122()));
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

    /** The methods asked at their start and end, one by one and in every class of a package. */
    @Test
    void theMethodsAskedPerClassAreTaken() {
        String asked = "org/kylebeep/legacyconnector/v1_12_2/bridge/CoremodAsked1122", method = "net/minecraft/world/biome/Biome.func_76738_d()Z",
                whole = "org/kylebeep/legacyconnector/v1_12_2/bridge/CoremodSitesWhole1122$Whole", fire = "net/minecraft/entity/Entity.func_70045_F()Z";
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC, "a/Sites", null, "java/lang/Object", null);
        var m = w.visitMethod(Opcodes.ACC_STATIC, "<clinit>", "()V", null, null);
        m.visitTypeInsn(Opcodes.NEW, asked + "$Method");
        m.visitLdcInsn("biome rains");
        m.visitLdcInsn(method);
        m.visitMethodInsn(Opcodes.INVOKESPECIAL, asked + "$Method", "<init>", "(Ljava/lang/String;Ljava/lang/String;)V", false);
        m.visitTypeInsn(Opcodes.NEW, whole);
        m.visitLdcInsn("fire immunity");
        m.visitLdcInsn(fire);
        m.visitMethodInsn(Opcodes.INVOKESPECIAL, whole, "<init>", "(Ljava/lang/String;Ljava/lang/String;)V", false);
        for (String s : new String[] {"container in reach", "net/minecraft/inventory/", "func_75145_c("}) m.visitLdcInsn(s);
        m.visitMethodInsn(Opcodes.INVOKESTATIC, asked, "family", "(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;)V", false);
        m.visitInsn(Opcodes.RETURN);
        m.visitMaxs(0, 0);
        Set<String> out = new HashSet<>();
        ShimIndexGenerator.places(w.toByteArray(), out);
        assertEquals(Set.of(fire + "#head", fire + "#head-cancel", fire + "#head-result", fire + "#tail", method + "#head", method + "#tail", "net/minecraft/inventory/*.func_75145_c(#head", "net/minecraft/inventory/*.func_75145_c(#tail"), out);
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
