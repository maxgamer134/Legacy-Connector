package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;

/** What one entry point writes and other code reads is no scratch, however tidy each of them is alone. */
class GenerationTableTest {
    /** A provider whose populate reads what provideChunk left. */
    static class Provider {
        int ground;
        int scratch;
        int asked;

        int provideChunk(int x, int z) {
            ground = x + z;
            scratch = x;
            return ground + scratch;
        }

        int populate(int x, int z) {
            return ground + x;
        }

        int decorate(int x) {
            return x;
        }
    }

    static class Generator {
        int x;
        int last;

        int generate(int x) {
            this.x = x;
            last = this.x + 1;
            return last;
        }
    }

    /** Not reached by any generation code. */
    static class Command {
        int answer(Generator g) {
            return g.last;
        }
    }

    private static final GenerationState.Code OUTSIDE = new GenerationState.Code() {
        @Override
        public ClassNode get(String name) {
            return null;
        }

        @Override
        public List<String> parents(String name) {
            return name.startsWith("game/") || name.equals("java/lang/Object") ? List.of() : null;
        }
    };

    private static ClassNode node(Class<?> type, String is) {
        String name = type.getName().replace('.', '/');
        try (var in = type.getClassLoader().getResourceAsStream(name + ".class")) {
            ClassNode c = new ClassNode();
            new ClassReader(in).accept(c, 0);
            if (is != null) c.interfaces.add("game/" + is);
            return c;
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    private static Map<String, String[]> table(ClassNode... jar) {
        return GenerationTable.of(List.of(jar), OUTSIDE).lines().map(l -> l.split("\t", -1)).collect(Collectors.toMap(r -> r[1], r -> r));
    }

    private static String field(Class<?> type, String name) {
        return type.getName().replace('.', '/') + "." + name;
    }

    @Test
    void whatOneEntryLeavesForAnotherTakesTheTurn() {
        var rows = table(node(Provider.class, "IChunkProvider"));
        assertEquals(java.util.Set.of("provideChunk", "populate"), rows.keySet());
        String[] populate = rows.get("populate");
        assertEquals("turn", populate[2], String.join("|", populate));
        assertTrue(populate[7].contains("Provider.ground"), populate[7]);
        assertEquals(8, populate.length);
        String[] provide = rows.get("provideChunk");
        assertEquals("turn", provide[2], "a call with a copy would leave it in the copy: " + String.join("|", provide));
        assertTrue(provide[7].contains("Provider.ground") && !provide[7].contains("Provider.scratch"), provide[7]);
    }

    @Test
    void whatOtherCodeOfTheModReadsIsNoScratch() {
        String[] alone = table(node(Generator.class, "IWorldGenerator")).get("generate");
        assertEquals("free", alone[2], String.join("|", alone));
        assertEquals(List.of(field(Generator.class, "last"), field(Generator.class, "x")), new ArrayList<>(List.of(alone[4].split(";"))));
        String[] read = table(node(Generator.class, "IWorldGenerator"), node(Command.class, null)).get("generate");
        assertEquals("turn", read[2]);
        assertTrue(read[7].contains("Generator.last") && !read[7].contains("Generator.x "), read[7]);
    }

    @Test
    void aJarWithoutGeneratorsHasNoTable() {
        assertNull(GenerationTable.of(List.of(node(Command.class, null)), OUTSIDE));
    }
}
