package org.kylepitcock.legacyconnector.loader.tools;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * The mixin target check over translated jars (1.16.5: docs/wiki/Legacy-1.16.5-Estimate.md): an injection whose name finds no member of the indexed
 * 1.21.1 class is unresolved; when the jar's refmap maps that name to one that exists (a 1.16 mod written with MCP names), it is counted as "refmap
 * would resolve". The transformer's own drop counts are read from mixin-dropped.txt, and the index may be several jars and class folders.
 */
class Mixin1201TriageTest {
    @TempDir
    Path tmp;

    @AfterEach
    void reset() {
        Mixin1201Triage.reset();
    }

    private static byte[] bytes(ClassNode n) {
        ClassWriter w = new ClassWriter(0);
        n.accept(w);
        return w.toByteArray();
    }

    private static ClassNode target() {
        ClassNode n = new ClassNode();
        n.version = Opcodes.V17;
        n.access = Opcodes.ACC_PUBLIC;
        n.name = "net/minecraft/world/entity/LivingEntity";
        n.superName = "java/lang/Object";
        n.methods.add(new MethodNode(Opcodes.ACC_PUBLIC, "aiStep", "()V", null, null));
        n.methods.add(new MethodNode(Opcodes.ACC_PUBLIC, "tick", "()V", null, null));
        return n;
    }

    private static AnnotationNode inject(String method) {
        AnnotationNode a = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/Inject;");
        a.values = new ArrayList<>(List.of("method", new ArrayList<>(List.of(method))));
        return a;
    }

    private static ClassNode mixin() {
        ClassNode n = new ClassNode();
        n.version = Opcodes.V17;
        n.access = Opcodes.ACC_PUBLIC;
        n.name = "dev/example/mixin/LivingMixin";
        n.superName = "java/lang/Object";
        AnnotationNode m = new AnnotationNode("Lorg/spongepowered/asm/mixin/Mixin;");
        m.values = new ArrayList<>(List.of("value", new ArrayList<>(List.of(Type.getObjectType("net/minecraft/world/entity/LivingEntity")))));
        n.invisibleAnnotations = new ArrayList<>(List.of(m));
        String[][] handlers = {{"onTick", "tick"}, {"onLivingTick", "livingTick"}, {"onGone", "nothingLikeThis"}};
        for (String[] h : handlers) {
            MethodNode mn = new MethodNode(Opcodes.ACC_PRIVATE, h[0], "()V", null, null);
            mn.visibleAnnotations = new ArrayList<>(List.of(inject(h[1])));
            n.methods.add(mn);
        }
        return n;
    }

    private Path jar(String name, boolean dropped) throws Exception {
        Path j = tmp.resolve(name);
        try (ZipOutputStream z = new ZipOutputStream(Files.newOutputStream(j))) {
            put(z, "dev/example/mixin/LivingMixin.class", bytes(mixin()));
            put(z, "example.mixins.json", "{\"package\":\"dev.example.mixin\",\"refmap\":\"example.refmap.json\",\"mixins\":[\"LivingMixin\"]}".getBytes(StandardCharsets.UTF_8));
            put(z, "example.refmap.json", ("{\"mappings\":{\"dev/example/mixin/LivingMixin\":{\"livingTick\":\"Lnet/minecraft/world/entity/LivingEntity;aiStep()V\","
                    + "\"nothingLikeThis\":\"Lnet/minecraft/world/entity/LivingEntity;stillMissing()V\"}}}").getBytes(StandardCharsets.UTF_8));
            if (dropped) put(z, "META-INF/legacyconnector/mixin-dropped.txt",
                    "2 mixin injection(s), 1 injection point(s) and 3 mixin class(es) were dropped at translation (...)\nx\n".getBytes(StandardCharsets.UTF_8));
        }
        return j;
    }

    private static void put(ZipOutputStream z, String name, byte[] data) throws Exception {
        z.putNextEntry(new ZipEntry(name));
        z.write(data);
        z.closeEntry();
    }

    @Test
    void unresolvedNamesAndRefmapFallback() throws Exception {
        Path index = tmp.resolve("classes/net/minecraft/world/entity");
        Files.createDirectories(index);
        try (OutputStream o = Files.newOutputStream(index.resolve("LivingEntity.class"))) {
            o.write(bytes(target()));
        }
        for (Path p : Mixin1201Triage.indexEntries(tmp.resolve("classes") + "," + tmp.resolve("absent.jar"))) Mixin1201Triage.loadIndex(p);
        Mixin1201Triage.Stats st = new Mixin1201Triage.Stats();
        Mixin1201Triage.triage(jar("mod.jar", true), st);
        assertEquals(1, st.mixins);
        assertEquals(3, st.memberChecks);
        assertEquals(2, st.memberMissing);
        assertEquals(1, st.refmapResolvable);
        assertEquals(2, st.missingByKind.get("Inject"));
        assertEquals(3, st.droppedClasses);
        assertEquals(2, st.droppedInjections);
        assertTrue(st.machine.contains("@JAR\tmod.jar\t1\t3\t2\t1\t0\t2\t1\t3"), st.machine.toString());
        assertTrue(st.machine.contains("@MISS\tmod.jar\tInject\tnet/minecraft/world/entity/LivingEntity.livingTick\ttrue\t"), st.machine.toString());
        assertTrue(st.machine.contains("@MISS\tmod.jar\tInject\tnet/minecraft/world/entity/LivingEntity.nothingLikeThis\tfalse\t"), st.machine.toString());
    }

    @Test
    void parsesHelpers() {
        assertArrayEquals(new int[] {5, 0, 1}, Mixin1201Triage.droppedCounts("5 mixin injection(s), 0 injection point(s) and 1 mixin class(es) were dropped"));
        assertArrayEquals(new int[] {0, 0, 0}, Mixin1201Triage.droppedCounts(null));
        assertEquals("aiStep", Mixin1201Triage.refmapMember("Lnet/minecraft/A;aiStep()V"));
        assertEquals("level", Mixin1201Triage.refmapMember("Lnet/minecraft/A;level:Lnet/minecraft/L;"));
        assertEquals("tick", Mixin1201Triage.refmapMember("tick()V"));
    }
}
