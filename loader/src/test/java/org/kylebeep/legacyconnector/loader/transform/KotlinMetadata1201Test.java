package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.jar.JarOutputStream;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.kylebeep.legacyconnector.loader.LegacyJar;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.kylebeep.legacyconnector.loader.shim.ShimIndex;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;

/** A Kotlin class of a Forge jar through the whole translation: its metadata names the parent the class file has, so kotlin-reflect finds it. */
class KotlinMetadata1201Test {
    private static final String EVENT = "net/minecraftforge/eventbus/api/Event";

    @ParameterizedTest
    @EnumSource(value = LegacyVersion.class, names = {"V1_20_1", "V1_19_2", "V1_18_2", "V1_16_5"})
    void theMetadataNamesTheParentOfTheClassFile(LegacyVersion source, @TempDir Path dir) throws Exception {
        ClassWriter w = new ClassWriter(0);
        w.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC, "x/OwnEvent", null, EVENT, null);
        var meta = w.visitAnnotation("Lkotlin/Metadata;", true);
        var d2 = meta.visitArray("d2");
        for (String s : List.of("Lx/OwnEvent;", "L" + EVENT + ";", "kotlin/Unit", "name")) d2.visit(null, s);
        d2.visitEnd();
        meta.visitEnd();
        w.visitEnd();
        Path input = dir.resolve("in.jar");
        try (var out = new JarOutputStream(Files.newOutputStream(input))) {
            out.putNextEntry(new JarEntry("x/OwnEvent.class"));
            out.write(w.toByteArray());
        }
        LegacyJar legacy = new LegacyJar(input);
        legacy.version = LegacyVersion.V1_20_1;
        if (source != LegacyVersion.V1_20_1) legacy.sourceVersion = source;
        Forge1201Transformer t = new Forge1201Transformer(ShimIndex.empty());
        t.useSourceOf(legacy);
        Path output = dir.resolve("out.jar");
        t.transform(legacy, output, Map.of());
        ClassNode node = new ClassNode();
        try (var jar = new JarFile(output.toFile()); var in = jar.getInputStream(jar.getEntry("x/OwnEvent.class"))) {
            new ClassReader(in.readAllBytes()).accept(node, 0);
        }
        assertNotEquals(EVENT, node.superName, "the parent has a new name");
        AnnotationNode kotlin = node.visibleAnnotations.stream().filter(a -> a.desc.equals("Lkotlin/Metadata;")).findFirst().orElseThrow();
        assertEquals(List.of("Lx/OwnEvent;", "L" + node.superName + ";", "kotlin/Unit", "name"), kotlin.values.get(1));
    }
}
