package org.kylebeep.legacyconnector.mixin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/** The mixins around the steps of chunk generation fit the game's classes, and are of the kind that runs once when a step moves to another thread. */
class ParallelStepMixinsTest {
    private static ClassNode read(String name) throws Exception {
        ClassNode node = new ClassNode();
        try (InputStream in = ParallelStepMixinsTest.class.getResourceAsStream("/" + name.replace('.', '/') + ".class")) {
            assertNotNull(in, name);
            new ClassReader(in).accept(node, ClassReader.SKIP_CODE);
        }
        return node;
    }

    private static List<AnnotationNode> annotations(MethodNode m) {
        List<AnnotationNode> out = new ArrayList<>();
        if (m.visibleAnnotations != null) out.addAll(m.visibleAnnotations);
        if (m.invisibleAnnotations != null) out.addAll(m.invisibleAnnotations);
        return out;
    }

    @SuppressWarnings("unchecked")
    private static List<String> targets(AnnotationNode a) {
        int at = a.values.indexOf("method");
        return (List<String>) a.values.get(at + 1);
    }

    private static final Set<String> STAGES = Set.of("generateStructureStarts", "generateStructureReferences", "generateBiomes", "generateNoise",
            "generateSurface", "generateCarvers", "generateFeatures", "initializeLight", "light", "generateSpawn");

    @Test
    void everyStageIsAskedOnceAndNoneIsWrapped() throws Exception {
        Set<String> tasks = new TreeSet<>();
        for (MethodNode m : read("net.minecraft.world.level.chunk.status.ChunkStatusTasks").methods) tasks.add(m.name);
        List<String> asked = new ArrayList<>();
        for (String mixin : List.of("ChunkStatusTasksLegacy1201Mixin", "ChunkStatusTasksLegacyGuardMixin")) {
            for (MethodNode m : read("org.kylebeep.legacyconnector.mixin." + mixin).methods) {
                for (AnnotationNode a : annotations(m)) {
                    assertFalse(a.desc.endsWith("/WrapMethod;"), m.name + " would run again on the thread the step moves to");
                    if (a.desc.endsWith("/Inject;")) asked.addAll(targets(a));
                }
            }
        }
        assertEquals(STAGES.size(), asked.size());
        assertEquals(new TreeSet<>(STAGES), new TreeSet<>(asked));
        assertTrue(tasks.containsAll(STAGES));
    }

    /** The call moves to another thread with its handlers; the variables a {@code @Local} stands for are closed by then, and the step would fail there. */
    @Test
    void noHandlerAroundAGeneratorCallAsksForVariablesOfTheStep() throws Exception {
        int seen = 0;
        Set<String> mixins = new TreeSet<>();
        for (String mixin : ownMixins()) {
            ClassNode node = read(mixin);
            if (!mixesInto(node, "net/minecraft/world/level/chunk/status/ChunkStatusTasks")) continue;
            mixins.add(mixin.substring(mixin.lastIndexOf('.') + 1));
            for (MethodNode m : node.methods) {
                if (annotations(m).stream().noneMatch(a -> a.desc.contains("/mixinextras/injector/"))) continue;
                seen++;
                for (var all : java.util.Arrays.asList(m.visibleParameterAnnotations, m.invisibleParameterAnnotations)) {
                    if (all == null) continue;
                    for (List<AnnotationNode> of : all) {
                        if (of != null) for (AnnotationNode a : of) assertFalse(a.desc.contains("/sugar/"), mixin + "." + m.name + " takes " + a.desc);
                    }
                }
            }
        }
        assertTrue(mixins.containsAll(Set.of("ChunkStatusTasksLegacy1201Mixin", "ChunkStatusTasksLegacyGuardMixin")), mixins.toString());
        assertTrue(seen >= 7, "handlers around a generator call: " + seen);
    }

    /** Every mixin the layer's configurations list. */
    private static Set<String> ownMixins() throws Exception {
        Set<String> out = new TreeSet<>();
        try (var files = java.nio.file.Files.newDirectoryStream(java.nio.file.Path.of("src/main/resources"), "*.mixins.json")) {
            for (var file : files) {
                var json = com.google.gson.JsonParser.parseString(java.nio.file.Files.readString(file)).getAsJsonObject();
                for (String side : List.of("mixins", "client", "server")) {
                    if (json.has(side)) for (var name : json.getAsJsonArray(side)) out.add(json.get("package").getAsString() + "." + name.getAsString());
                }
            }
        }
        return out;
    }

    private static boolean mixesInto(ClassNode node, String target) {
        List<AnnotationNode> of = new ArrayList<>();
        if (node.visibleAnnotations != null) of.addAll(node.visibleAnnotations);
        if (node.invisibleAnnotations != null) of.addAll(node.invisibleAnnotations);
        for (AnnotationNode a : of) {
            if (!a.desc.endsWith("/Mixin;") || a.values == null) continue;
            for (Object value : a.values) {
                if (value instanceof List<?> l && l.stream().anyMatch(t -> t instanceof org.objectweb.asm.Type type && type.getInternalName().equals(target)
                        || t instanceof String s && s.replace('.', '/').equals(target))) return true;
            }
        }
        return false;
    }

    /** What the layer says of its handlers names handlers that are there. */
    @Test
    void theHandlersNamedToTheOtherModExist() throws Exception {
        var known = Class.forName("org.kylebeep.legacyconnector.compat.generatoraccelerator.AcceleratorHooks").getDeclaredField("KNOWN");
        known.setAccessible(true);
        List<?> entries = (List<?>) known.get(null);
        assertEquals(4, entries.size());
        for (Object k : entries) {
            var mixin = k.getClass().getDeclaredMethod("mixin");
            var handler = k.getClass().getDeclaredMethod("handler");
            mixin.setAccessible(true);
            handler.setAccessible(true);
            assertTrue(read((String) mixin.invoke(k)).methods.stream().anyMatch(m -> {
                try {
                    return m.name.equals(handler.invoke(k));
                } catch (ReflectiveOperationException e) {
                    throw new IllegalStateException(e);
                }
            }), k.toString());
        }
    }

    @Test
    void theLayoutsAreWhereTheTurnsAreTaken() throws Exception {
        String context = "(Lnet/minecraft/world/level/levelgen/structure/pieces/StructurePiecesBuilder;Lnet/minecraft/world/level/levelgen/structure/Structure$GenerationContext;)V";
        for (String type : List.of("StrongholdStructure", "NetherFortressStructure")) {
            assertEquals(1, read("net.minecraft.world.level.levelgen.structure.structures." + type).methods.stream()
                    .filter(m -> m.name.equals("generatePieces") && m.desc.equals(context) && (m.access & org.objectweb.asm.Opcodes.ACC_STATIC) != 0).count(), type);
        }
        assertEquals(1, read("net.minecraft.world.level.levelgen.structure.structures.EndCityPieces").methods.stream()
                .filter(m -> m.name.equals("startHouseTower")).count());
        String json = java.nio.file.Files.readString(java.nio.file.Path.of("src/main/resources/legacyconnector.mixins.json"));
        for (String mixin : List.of("PieceLayoutTurnMixin", "EndCityLayoutTurnMixin", "ChunkStructuresAccess", "ChunkStatusTasksLegacy1201Mixin",
                "ChunkStatusTasksLegacyGuardMixin")) assertTrue(json.contains("\"" + mixin + "\""), mixin);
    }
}
