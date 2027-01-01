package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.core.pack.PictureLibrary;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;

/** A Java without its window library (usual on servers) must not end the layer: no static part that a server runs calls {@code java.awt} or {@code javax.imageio}. */
class PictureLibraryInitTest {
    /** Classes of a client's recipe screens and item pictures. */
    private static final Set<String> CLIENT = Set.of("legacyconnector/v1_12_2/mezz/jei/render/IngredientRenderer", "legacyconnector/v1_7_10/codechicken/nei/scroll/ScrollBar",
            "org/kylebeep/legacyconnector/compat/jei/Jei1122Host", "org/kylebeep/legacyconnector/v1_7_10/compat/dragonapi/DragonApiItemSprites");

    private static boolean picture(String owner) {
        return owner.startsWith("java/awt/") || owner.startsWith("javax/imageio/");
    }

    @Test
    void noStaticPartStartsIt() throws Exception {
        Path root = Path.of(PictureLibrary.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        var found = new TreeSet<String>();
        int[] read = {0};
        try (Stream<Path> files = Files.walk(root)) {
            for (Path p : (Iterable<Path>) files.filter(f -> f.toString().endsWith(".class"))::iterator) {
                byte[] bytes = Files.readAllBytes(p);
                String text = new String(bytes, StandardCharsets.ISO_8859_1);
                if (!text.contains("java/awt/") && !text.contains("javax/imageio/")) continue;
                read[0]++;
                var node = new ClassNode();
                new ClassReader(bytes).accept(node, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
                for (var m : node.methods) {
                    if (!m.name.equals("<clinit>")) continue;
                    for (var in : m.instructions) {
                        if (in instanceof MethodInsnNode call && picture(call.owner) || in instanceof FieldInsnNode field && picture(field.owner)) found.add(node.name.split("[$]")[0]);
                    }
                }
            }
        }
        assertTrue(read[0] > 20, "too few classes read: " + read[0]);
        assertEquals(new TreeSet<>(CLIENT), found);
    }
}
