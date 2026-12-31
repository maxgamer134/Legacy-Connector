package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.jar.JarOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.loader.LegacyJar;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.kylebeep.legacyconnector.loader.shim.ClassInfo;
import org.kylebeep.legacyconnector.loader.shim.ShimIndex;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;

/** A particle below another particle class of a mod keeps the layer's class above it, which draws it: also when that class is in another mod's jar. */
class LaterParent1201Test implements Opcodes {
    private static final String WORLD = "(Lnet/minecraft/world/World;DDD)V";

    private static byte[] particle(String name, String superName) {
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(V1_8, ACC_PUBLIC | ACC_SUPER, name, null, superName, null);
        var init = w.visitMethod(ACC_PUBLIC, "<init>", WORLD, null, null);
        init.visitVarInsn(ALOAD, 0);
        init.visitVarInsn(ALOAD, 1);
        for (int slot = 2; slot < 8; slot += 2) init.visitVarInsn(DLOAD, slot);
        init.visitMethodInsn(INVOKESPECIAL, superName, "<init>", WORLD, false);
        init.visitInsn(RETURN);
        init.visitMaxs(0, 0);
        return w.toByteArray();
    }

    private static LegacyJar jar(Path file, Map<String, byte[]> classes) throws Exception {
        try (var out = new JarOutputStream(Files.newOutputStream(file))) {
            for (var e : classes.entrySet()) {
                out.putNextEntry(new JarEntry(e.getKey() + ".class"));
                out.write(e.getValue());
            }
        }
        LegacyJar legacy = new LegacyJar(file);
        legacy.version = LegacyVersion.V1_20_1;
        legacy.sourceVersion = LegacyVersion.V1_13_2;
        return legacy;
    }

    private static ClassNode read(Path file, String name) throws Exception {
        try (var jar = new JarFile(file.toFile()); var in = jar.getInputStream(jar.getJarEntry(name + ".class"))) {
            ClassNode n = new ClassNode();
            new ClassReader(in.readAllBytes()).accept(n, 0);
            return n;
        }
    }

    private static List<String> added(ClassNode n) {
        return n.methods.stream().map(m -> m.name).filter(m -> !m.equals("<init>")).sorted().toList();
    }

    @Test
    void aParticleBelowAnotherModsParticle(@TempDir Path dir) throws Exception {
        LegacyJar library = jar(dir.resolve("library.jar"), Map.of("y/Still", particle("y/Still", "net/minecraft/client/particle/Particle")));
        Forge1201Transformer t = new Forge1201Transformer(ShimIndex.empty());
        Map<String, ClassInfo> peers = new HashMap<>();
        for (ClassInfo c : t.scan(library)) peers.put(c.name, c);
        assertEquals(Particle1132Pass.STAND_IN, peers.get("y/Still").superName);
        LegacyJar legacy = jar(dir.resolve("in.jar"), Map.of("x/Own", particle("x/Own", "y/Still")));
        t.useSourceOf(legacy);
        Path output = dir.resolve("out.jar");
        var result = t.transform(legacy, output, peers);
        assertEquals(List.of(), added(read(output, "x/Own")), "the layer's class draws it and names the sheet; " + result.notes);
    }

    @Test
    void aParticleBeforeItsBaseClassInTheJar(@TempDir Path dir) throws Exception {
        Map<String, byte[]> classes = new LinkedHashMap<>();
        classes.put("x/Own", particle("x/Own", "x/Still"));
        classes.put("x/Still", particle("x/Still", "net/minecraft/client/particle/Particle"));
        LegacyJar legacy = jar(dir.resolve("in.jar"), classes);
        Forge1201Transformer t = new Forge1201Transformer(ShimIndex.empty());
        t.useSourceOf(legacy);
        Path output = dir.resolve("out.jar");
        var result = t.transform(legacy, output, Map.of());
        assertEquals(Particle1132Pass.STAND_IN, read(output, "x/Still").superName, result.notes.toString());
        assertEquals(List.of(), added(read(output, "x/Own")), result.notes.toString());
    }

    @Test
    void onlyInTheVersionsThePassesServe() {
        assertEquals(Carver1165Pass.STAND_IN, above(Carver1165Pass.CARVER, "1.16.5"));
        assertEquals(Carver1165Pass.CARVER, above(Carver1165Pass.CARVER, "1.18.2"));
        assertEquals(Particle1132Pass.STAND_IN, above(Particle1132Pass.PARTICLE, "1.13.2"));
        assertEquals(Particle1132Pass.PARTICLE, above(Particle1132Pass.PARTICLE, "1.14.4"));
        String other = "net/minecraft/client/particle/TerrainParticle";
        assertEquals(other, above(other, "1.13.2"));
    }

    private static String above(String superName, String source) {
        return Forge1201Transformer.withLaterParent(new ClassInfo("mod/A", superName, List.of(), ACC_PUBLIC), source).superName;
    }
}
