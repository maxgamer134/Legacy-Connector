package org.kylebeep.legacyconnector.fabric.v1_20_1;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.net.URI;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;
import org.kylebeep.legacyconnector.loader.transform.LayerDefaults1201;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/** Every default method a mixin of the layer gives a game class is in the loader's list, or a mod's default of that name breaks the class. */
class LayerDefaultsTest {
    @Test
    void theListHoldsEveryDefaultTheLayersMixinsAdd() throws Exception {
        String anchor = "org/kylebeep/legacyconnector/v1_20_1/migrate/ForgeStepHeight1201.class";
        URI at = LayerDefaultsTest.class.getClassLoader().getResource(anchor).toURI();
        Set<String> missing = new TreeSet<>();
        int[] mixins = {0};
        if (at.getScheme().equals("jar")) {
            try (FileSystem jar = FileSystems.newFileSystem(at, Map.of())) {
                scan(jar.getPath("/org/kylebeep/legacyconnector"), missing, mixins);
            }
        } else {
            Path root = Path.of(at);
            for (int i = 0; i < 3; i++) root = root.getParent();
            scan(root, missing, mixins);
        }
        assertTrue(mixins[0] > 50, "mixins read: " + mixins[0]);
        assertEquals(new TreeSet<String>(), missing);
    }

    private static void scan(Path root, Set<String> missing, int[] mixins) throws Exception {
        Set<String> listed = new HashSet<>(LayerDefaults1201.LIST.strip().lines().map(String::strip).toList());
        List<Path> files;
        try (Stream<Path> walk = Files.walk(root)) {
            files = walk.filter(f -> f.toString().endsWith(".class")).toList();
        }
        for (Path file : files) {
            ClassNode mixin = read(Files.newInputStream(file));
            List<String> targets = targets(mixin);
            if (targets.isEmpty()) continue;
            mixins[0]++;
            Set<String> own = new HashSet<>();
            for (MethodNode m : mixin.methods) if ((m.access & (Opcodes.ACC_ABSTRACT | Opcodes.ACC_STATIC)) == 0) own.add(m.name + m.desc);
            for (String iface : mixin.interfaces) {
                for (String method : defaults(iface, new HashSet<>())) {
                    for (String target : targets) if (!own.contains(method) && !listed.contains(target + " " + method)) missing.add(target + " " + method);
                }
            }
        }
    }

    /** The default methods of an interface of the layer and of its super interfaces; the game's own are seen by the loader itself. */
    private static Set<String> defaults(String name, Set<String> seen) throws Exception {
        Set<String> out = new TreeSet<>();
        if (!seen.add(name) || !name.startsWith("legacyconnector/") && !name.startsWith("org/kylebeep/")) return out;
        InputStream in = LayerDefaultsTest.class.getClassLoader().getResourceAsStream(name + ".class");
        if (in == null) return out;
        ClassNode node = read(in);
        for (MethodNode m : node.methods) {
            if ((m.access & (Opcodes.ACC_ABSTRACT | Opcodes.ACC_STATIC | Opcodes.ACC_PRIVATE | Opcodes.ACC_SYNTHETIC)) == 0) out.add(m.name + m.desc);
        }
        for (String parent : node.interfaces) out.addAll(defaults(parent, seen));
        return out;
    }

    private static ClassNode read(InputStream in) throws Exception {
        try (in) {
            ClassNode node = new ClassNode();
            new ClassReader(in).accept(node, ClassReader.SKIP_CODE);
            return node;
        }
    }

    private static List<String> targets(ClassNode node) {
        List<String> out = new ArrayList<>();
        for (List<AnnotationNode> list : java.util.Arrays.asList(node.visibleAnnotations, node.invisibleAnnotations)) {
            if (list == null) continue;
            for (AnnotationNode a : list) {
                if (!a.desc.equals("Lorg/spongepowered/asm/mixin/Mixin;") || a.values == null) continue;
                for (int i = 0; i + 1 < a.values.size(); i += 2) {
                    if (!(a.values.get(i + 1) instanceof List<?> values)) continue;
                    for (Object v : values) {
                        String name = v instanceof Type t ? t.getInternalName() : String.valueOf(v).replace('.', '/');
                        if (name.startsWith("net/minecraft/") || name.startsWith("net/neoforged/")) out.add(name);
                    }
                }
            }
        }
        return out;
    }
}
