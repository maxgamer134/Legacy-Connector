package org.kylebeep.legacyconnector.loader.audit;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.objectweb.asm.Opcodes.*;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.loader.shim.ShimLiveness;
import org.kylebeep.legacyconnector.loader.transform.Audit1201;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;

/** The 1.20.1 lane audit on tiny synthetic jars: one test per finding kind. */
class Audit1201Test {
    private static final String RUNTIME = "org/kylebeep/legacyconnector/v1_20_1/migrate/SoftLink1201Runtime";
    private static final String FACADE_EVENT = "legacyconnector/v1_20_1/net/minecraftforge/event/FakeEvent";

    private static byte[] cls(String name, String sup, java.util.function.Consumer<ClassWriter> body) {
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS | ClassWriter.COMPUTE_FRAMES);
        cw.visit(V21, ACC_PUBLIC, name, null, sup, null);
        body.accept(cw);
        return cw.toByteArray();
    }

    private static Path jar(Path dir, String file, Map<String, byte[]> entries) throws IOException {
        Path p = dir.resolve(file);
        try (ZipOutputStream z = new ZipOutputStream(Files.newOutputStream(p))) {
            for (var e : entries.entrySet()) {
                z.putNextEntry(new ZipEntry(e.getKey()));
                z.write(e.getValue());
                z.closeEntry();
            }
        }
        return p;
    }

    private static boolean has(TranslationAudit.Result r, String kind, String memberPart) {
        var m = r.findings.get(kind);
        return m != null && m.keySet().stream().anyMatch(k -> k.contains(memberPart));
    }

    @Test
    void softLinkAndHotSoftLink(@TempDir Path dir) throws IOException {
        byte[] plain = cls("mod/Helper", "java/lang/Object", cw -> {
            MethodVisitor m = cw.visitMethod(ACC_PUBLIC | ACC_STATIC, "go", "()V", null, null);
            m.visitCode();
            m.visitLdcInsn("net/minecraft/Foo.gone()V @ mod/Helper");
            m.visitMethodInsn(INVOKESTATIC, RUNTIME, "fail", "(Ljava/lang/String;)V", false);
            m.visitInsn(RETURN);
            m.visitMaxs(0, 0);
            m.visitEnd();
        });
        byte[] hot = cls("mod/Mob", "net/minecraft/world/entity/Entity", cw -> {
            MethodVisitor m = cw.visitMethod(ACC_PUBLIC, "tick", "()V", null, null);
            m.visitCode();
            m.visitLdcInsn("net/minecraft/Foo.hot()V @ mod/Mob");
            m.visitMethodInsn(INVOKESTATIC, RUNTIME, "fail", "(Ljava/lang/String;)V", false);
            m.visitInsn(RETURN);
            m.visitMaxs(0, 0);
            m.visitEnd();
        });
        Path t = jar(dir, "t.jar", Map.of("mod/Helper.class", plain, "mod/Mob.class", hot));
        var r = Audit1201.run(null, t, ShimLiveness.empty(), null);
        assertTrue(has(r, TranslationAudit.SOFT_LINK, "Foo.gone()V  [throws]"), r.findings.toString());
        assertTrue(has(r, TranslationAudit.SOFT_HOT, "Foo.hot()V  [throws]"), r.findings.toString());
        assertFalse(has(r, TranslationAudit.SOFT_HOT, "Foo.gone"));
    }

    @Test
    void removedOverrideIsReportedAndForwardedOneIsNot(@TempDir Path dir) throws IOException {
        byte[] removed = cls("mod/Goals", "net/minecraft/world/entity/ai/goal/GoalSelector", cw -> {
            MethodVisitor m = cw.visitMethod(ACC_PUBLIC, "m_148097_", "(I)V", null, null);
            m.visitCode();
            m.visitInsn(RETURN);
            m.visitMaxs(0, 0);
            m.visitEnd();
        });
        Path o = jar(dir, "o.jar", Map.of("mod/Goals.class", removed));
        var r = Audit1201.run(o, null, ShimLiveness.empty(), null);
        assertTrue(has(r, TranslationAudit.OVERRIDE_REMOVED, "setNewGoalRate"), r.findings.toString());
    }

    @Test
    void anOverrideTheTranslatorWroteInTheNewFormIsNotReported(@TempDir Path dir) throws IOException {
        // the translator writes the 1.21.1 form beside the old one: the translated class overrides the method, so it is no loss
        String node = "Lnet/minecraft/world/level/pathfinder/Node;";
        java.util.function.BiFunction<String, String, byte[]> eval = (name, desc) -> cls("mod/Eval", "net/minecraft/world/level/pathfinder/WalkNodeEvaluator", cw -> {
            MethodVisitor m = cw.visitMethod(ACC_PUBLIC, name, desc, null, null);
            m.visitCode();
            m.visitInsn(ICONST_0);
            m.visitInsn(IRETURN);
            m.visitMaxs(0, 0);
            m.visitEnd();
        });
        Path o = jar(dir, "o.jar", Map.of("mod/Eval.class", eval.apply("m_77629_", "(" + node + node + node + node + ")Z")));
        Path t = jar(dir, "t.jar", Map.of("mod/Eval.class", eval.apply("isDiagonalValid", "(" + node + node + node + ")Z")));
        var r = Audit1201.run(o, t, ShimLiveness.empty(), null);
        assertFalse(has(r, TranslationAudit.OVERRIDE_REMOVED, "isDiagonalValid"), r.findings.toString());
    }

    @Test
    void reflectionNameWithoutMember(@TempDir Path dir) throws IOException {
        byte[] c = cls("mod/Refl", "java/lang/Object", cw -> {
            MethodVisitor m = cw.visitMethod(ACC_PUBLIC | ACC_STATIC, "go", "()V", null, null);
            m.visitCode();
            m.visitLdcInsn("m_99999999_");
            m.visitInsn(POP);
            m.visitInsn(RETURN);
            m.visitMaxs(0, 0);
            m.visitEnd();
        });
        Path o = jar(dir, "o.jar", Map.of("mod/Refl.class", c));
        var r = Audit1201.run(o, null, ShimLiveness.empty(), null);
        assertTrue(has(r, TranslationAudit.REFLECT_UNRESOLVED, "m_99999999_"), r.findings.toString());
    }

    @Test
    void eventsFacadeStubsMixinsAndData(@TempDir Path dir) throws IOException {
        byte[] handler = cls("mod/Events", "java/lang/Object", cw -> {
            MethodVisitor m = cw.visitMethod(ACC_PUBLIC, "onFake", "(L" + FACADE_EVENT + ";)V", null, null);
            AnnotationVisitor a = m.visitAnnotation("Lnet/neoforged/bus/api/SubscribeEvent;", true);
            a.visitEnd();
            m.visitCode();
            m.visitMethodInsn(INVOKESTATIC, "legacyconnector/v1_20_1/ForgeApi1201", "doNothing", "()V", false);
            m.visitInsn(RETURN);
            m.visitMaxs(0, 0);
            m.visitEnd();
        });
        ShimLiveness live = ShimLiveness.empty();
        live.built.add("legacyconnector/v1_20_1/net/minecraftforge/event/OtherEvent");   // something is posted, not the fake one
        live.stubs.put("legacyconnector/v1_20_1/ForgeApi1201.doNothing()V", "E");
        Path t = jar(dir, "t.jar", Map.of("mod/Events.class", handler,
                "META-INF/legacyconnector/mixin-dropped.txt", ("1 mixin injection(s) dropped\nmethod net/minecraft/Foo.bar()V target gone Overwrite;\n"
                        + "class mod/mixin/M (target net/minecraft/Gone)\nneutralised Mixin mod/mixin/N: method x answers a default: it used a @Shadow member\n")
                        .getBytes(StandardCharsets.UTF_8),
                "data/mod/recipes/a.json", "{\"type\":\"forge:conditional\"}".getBytes(StandardCharsets.UTF_8)));
        var r = Audit1201.run(null, t, live, null);
        assertTrue(has(r, TranslationAudit.EVENT_NEVER, "FakeEvent"), r.findings.toString());
        assertTrue(has(r, TranslationAudit.FACADE_STUB, "doNothing"), r.findings.toString());
        assertTrue(has(r, TranslationAudit.MIXIN_DROPPED, "net/minecraft/Foo.bar()V"), r.findings.toString());
        assertTrue(has(r, TranslationAudit.MIXIN_DROPPED, "class mod/mixin/M"), r.findings.toString());
        assertTrue(has(r, TranslationAudit.MIXIN_NEUTRALISED, "Mixin mod/mixin/N"), r.findings.toString());
        assertTrue(has(r, TranslationAudit.DATA_NOT_CONVERTED, "forge:conditional"), r.findings.toString());
        assertTrue(has(r, TranslationAudit.DATA_NOT_CONVERTED, "recipes"), r.findings.toString());
        live.built.add(FACADE_EVENT);
        assertFalse(has(Audit1201.run(null, t, live, null), TranslationAudit.EVENT_NEVER, "FakeEvent"));
    }
}
