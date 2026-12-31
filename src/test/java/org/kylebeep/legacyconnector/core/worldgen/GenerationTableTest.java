package org.kylebeep.legacyconnector.core.worldgen;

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

    /** Two blocks of the jar: one counts, one keeps nothing. */
    static class Counts {
        static int count;

        void onBlockAdded(int x) {
            count += x;
        }
    }

    static class Plain {
        void onBlockAdded(int x) {}
    }

    /** Reads what the block counts. */
    static class Looks {
        int generate(int x) {
            return Counts.count + x;
        }
    }

    /** What a mod keeps with a chunk. */
    static class ChunkData {
        final java.util.Set<String> marked = new java.util.HashSet<>();
    }

    static class Chunk {
        ChunkData data;
    }

    /** Marks in the chunk's data what it made. */
    static class Veins {
        int generate(int x, Chunk chunk) {
            chunk.data.marked.add("vein " + x);
            return x;
        }
    }

    /** Makes only what the one before marked. */
    static class Rocks {
        int generate(int x, Chunk chunk) {
            return chunk.data.marked.contains("vein " + x) ? 1 : 0;
        }
    }

    /** Tells the one after it to stop. */
    static class Late {
        static boolean stop;

        int generate(int x) {
            stop = x > 0;
            return x;
        }
    }

    static class Early {
        int generate(int x) {
            return Late.stop ? 0 : x;
        }
    }

    private static final GenerationState.Code OUTSIDE = new GenerationState.Code() {
        @Override
        public ClassNode get(String name) {
            return null;
        }

        @Override
        public List<String> parents(String name) {
            return name.startsWith("game/") || name.equals("net/minecraft/block/Block") || name.equals("java/lang/Object") ? List.of() : null;
        }

        @Override
        public ClassNode layer(String name) { // the game's types of these tests write no field
            ClassNode c = new ClassNode();
            c.name = name;
            return name.startsWith("game/") ? c : null;
        }
    };

    private static ClassNode block(Class<?> type) {
        ClassNode c = node(type, null);
        c.superName = "net/minecraft/block/Block";
        return c;
    }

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
        assertEquals(9, populate.length);
        assertEquals("", populate[8], "no other mod is in it");
        String[] provide = rows.get("provideChunk");
        assertEquals("turn", provide[2], "a call with a copy would leave it in the copy: " + String.join("|", provide));
        assertTrue(provide[7].contains("Provider.ground") && !provide[7].contains("Provider.scratch"), provide[7]);
    }

    /** The classes under a mod's name: the layer's own package counts as the game's. */
    private static Map<String, String[]> byClass(ClassNode... jar) {
        String here = GenerationTableTest.class.getPackageName().replace('.', '/') + "/";
        var names = new org.objectweb.asm.commons.Remapper() {
            @Override
            public String map(String name) {
                return name.startsWith(here) ? "a/mod/" + name.substring(here.length()) : name;
            }
        };
        List<ClassNode> mod = new ArrayList<>();
        for (ClassNode c : jar) {
            ClassNode named = new ClassNode();
            c.accept(new org.objectweb.asm.commons.ClassRemapper(named, names));
            mod.add(named);
        }
        return GenerationTable.of(mod, OUTSIDE).lines().map(l -> l.split("\t", -1)).collect(Collectors.toMap(r -> r[0].substring(r[0].lastIndexOf('$') + 1), r -> r));
    }

    /** Neither the generator that hands a value on nor the one that reads it runs without the turn, whether the value is with the chunk or static. */
    @Test
    void aValueHandedToTheNextGeneratorKeepsBothInTurn() {
        var rows = byClass(node(Veins.class, "IWorldGenerator"), node(Rocks.class, "IWorldGenerator"), node(Late.class, "IWorldGenerator"), node(Early.class, "IWorldGenerator"),
                node(Chunk.class, null), node(ChunkData.class, null));
        assertEquals(4, rows.size());
        for (String[] row : rows.values()) assertEquals("turn", row[2], String.join("|", row));
        assertTrue(rows.get("Rocks")[7].contains("ChunkData.marked"), rows.get("Rocks")[7]);
        assertTrue(rows.get("Early")[7].contains("Late.stop"), rows.get("Early")[7]);
        // the reader alone is free: it is the writer in the same jar that keeps it in turn
        assertEquals("free", byClass(node(Rocks.class, "IWorldGenerator"), node(Chunk.class, null), node(ChunkData.class, null)).get("Rocks")[2]);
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

    /** The block's code takes the turn, not the generator: others place the block too. One that looks at what the block keeps takes it as well. */
    @Test
    void whatABlockKeepsIsTheBlocksOwnTurn() {
        var jar = List.of(node(Generator.class, "IWorldGenerator"), block(Counts.class), block(Plain.class));
        var answers = GenerationTable.answers(jar, OUTSIDE);
        assertEquals(java.util.Set.of(Counts.class.getName().replace('.', '/') + ".onBlockAdded"), answers.placed().keySet());
        assertTrue(answers.generators().get(0).free(), answers.toString());
        assertEquals("turn", table(node(Looks.class, "IWorldGenerator"), block(Counts.class)).get("generate")[2]);
    }

    abstract static class HandedOut {
        abstract boolean generate(int x);
    }

    /** Runs a tree somebody hands it. */
    static class Plants {
        HandedOut own;

        void generate(HandedOut tree, int x) {
            tree.generate(x);
        }
    }

    @Test
    void aTreeSomebodyHandsOutMayBeAnybodysCode() {
        ClassNode c = node(Plants.class, "IWorldGenerator");
        for (var m : c.methods) {
            if (!m.name.equals("generate")) continue;
            for (var i : m.instructions) if (i instanceof org.objectweb.asm.tree.MethodInsnNode call) call.owner = "net/minecraft/world/gen/feature/WorldGenerator";
        }
        String[] row = table(c).get("generate");
        assertEquals("turn", row[2]);
        assertTrue(row[7].contains("any mod's"), row[7]);
    }

    static class SetsUpOnce {
        boolean ready;
        int[] table;

        int generate(int x) {
            if (!ready) {
                table = new int[] {1, 2, 3};
                ready = true;
            }
            return table[0] + x;
        }
    }

    /** When a world is loaded. */
    static class Empties {
        void onWorldLoad(SetsUpOnce g) {
            g.ready = false;
        }
    }

    /** Its own block does it. */
    static class EmptyingBlock {
        void onBlockAdded(SetsUpOnce g) {
            g.ready = false;
        }
    }

    static class Draws {
        static final java.util.Random RAND = new java.util.Random();

        int onBlockAdded(int x) {
            return RAND.nextInt(x);
        }
    }

    /** Nobody looks at a block's random in the game, so its class is not known to be safe. */
    @Test
    void aBlocksOwnRandomIsTheBlocksTurn() {
        assertTrue(GenerationTable.answers(List.of(block(Draws.class), node(Generator.class, "IWorldGenerator")), OUTSIDE).placed().toString().contains("Draws.RAND"));
    }

    static class MayEmpty {
        void onWorldLoad(SetsUpOnce g, boolean to) {
            g.ready = to;
        }
    }

    @Test
    void whatTheFirstCallSetsUpAndOtherCodeWritesIsShared() {
        String[] alone = table(node(SetsUpOnce.class, "IWorldGenerator")).get("generate");
        assertEquals("free", alone[2], String.join("|", alone));
        assertTrue(alone[3].contains("SetsUpOnce.ready"), String.join("|", alone));
        for (Class<?> other : List.of(Empties.class, MayEmpty.class)) {
            String[] row = table(node(SetsUpOnce.class, "IWorldGenerator"), node(other, null)).get("generate");
            assertEquals("turn", row[2], String.join("|", row));
            assertTrue(row[7].contains("SetsUpOnce.ready (set up by the first call, written"), row[7]);
        }
    }

    @Test
    void whatTheFirstCallSetsUpAndABlockEmptiesIsShared() {
        String[] row = table(node(SetsUpOnce.class, "IWorldGenerator"), block(EmptyingBlock.class)).get("generate");
        assertEquals("turn", row[2], String.join("|", row));
    }

    /** Like a biome: many classes with one field, handed out by a list everybody has. */
    static class Ground {
        static final Ground[] ALL = new Ground[8];
        int top;

        int make(int x) {
            return top + x;
        }
    }

    static class Sand extends Ground {
        Sand() {
            top = 5;
        }

        int generate(int x) {
            return top + x;
        }
    }

    /** Changes its own while it works. */
    static class Mixed extends Ground {
        @Override
        int make(int x) {
            top = x;
            return top;
        }
    }

    static class MixedToo extends Mixed {
        int generate(int x) {
            return top + x;
        }
    }

    static class Makes {
        int generate(int x) {
            return Ground.ALL[x].make(x);
        }
    }

    static class Paints {
        static void paint(Sand sand) {
            sand.top = 7;
        }
    }

    static class PaintsAny {
        static void paint(Ground ground) {
            ground.top = 7;
        }
    }

    private static String verdict(Class<?> of, Class<?>... entries) {
        List<ClassNode> jar = new java.util.ArrayList<>();
        for (Class<?> c : List.of(Ground.class, Sand.class, Mixed.class, MixedToo.class, Makes.class)) jar.add(node(c, c == of || c == Makes.class ? "IWorldGenerator" : null));
        for (Class<?> c : entries) jar.add(node(c, null));
        String name = of.getName().replace('.', '/');
        return GenerationTable.of(jar, OUTSIDE).lines().filter(l -> l.startsWith(name + "\tgenerate\t")).findFirst().orElseThrow();
    }

    @Test
    void aFieldOnlyConstructorsWriteIsTheSameForEveryCall() {
        assertTrue(verdict(Makes.class).contains("\tturn\t"), "the lists' objects are changed: " + verdict(Makes.class));
        assertTrue(verdict(Sand.class).contains("\tfree\t"), "another class changes its own: " + verdict(Sand.class));
        assertTrue(verdict(MixedToo.class).contains("\tturn\t"), "it inherits the method that changes it: " + verdict(MixedToo.class));
        assertTrue(verdict(Sand.class, Paints.class).contains("\tturn\t"), "somebody else changes it: " + verdict(Sand.class, Paints.class));
        assertTrue(verdict(Sand.class, PaintsAny.class).contains("\tturn\t"), "somebody else may change it: " + verdict(Sand.class, PaintsAny.class));
    }

    static class Leaf {
        int size;

        Leaf(int size) {
            this.size = size;
        }

        /** Not its own. */
        Leaf(Leaf other) {
            other.size = 3;
        }
    }

    static class HasALeaf {
        final Leaf leaf = new Leaf(4);

        int generate(int x) {
            return leaf.size + x;
        }
    }

    static class MakesLeaves {
        int generate(int x) {
            return new Leaf(x).size;
        }
    }

    static class ChangesLeaves {
        static Leaf last;

        int generate(int x) {
            return new Leaf(last).size;
        }
    }

    /** Code too long to be followed: a new object it makes is nobody else's, one it hands to a constructor may be. */
    @Test
    void aConstructorInUnreadCodeOnlyMakesItsOwnObject() {
        for (Class<?> c : List.of(MakesLeaves.class, ChangesLeaves.class)) {
            ClassNode unread = node(c, "IWorldGenerator");
            for (var m : unread.methods) if (m.name.equals("generate")) for (int i = 0; i < 20_001; i++) m.instructions.insert(new org.objectweb.asm.tree.InsnNode(org.objectweb.asm.Opcodes.NOP));
            String name = HasALeaf.class.getName().replace('.', '/');
            String row = GenerationTable.of(List.of(node(Leaf.class, null), node(HasALeaf.class, "IWorldGenerator"), unread), OUTSIDE).lines().filter(l -> l.startsWith(name + "\t")).findFirst().orElseThrow();
            assertTrue(row.contains(c == MakesLeaves.class ? "\tfree\t" : "\tturn\t"), c.getSimpleName() + ": " + row);
        }
    }

    /** The limit is a number of steps: beyond it the answer is the turn, and the code behind the blocks cannot use up what the generators have. */
    @Test
    void codeBeyondTheLimitTakesTheTurn() {
        long most = GenerationState.most, placed = GenerationState.mostPlaced;
        var jar = List.of(node(Generator.class, "IWorldGenerator"), block(Counts.class));
        try {
            var known = GenerationTable.answers(jar, OUTSIDE);
            assertTrue(known.generators().get(0).free(), known.generators().toString());
            GenerationState.mostPlaced = 1;
            var blocks = GenerationTable.answers(jar, OUTSIDE);
            assertTrue(blocks.generators().get(0).free(), blocks.generators().toString());
            assertTrue(blocks.placed().get(field(Counts.class, "onBlockAdded")).contains("too much code"), blocks.placed().toString());
            GenerationState.most = 1;
            var none = GenerationTable.answers(jar, OUTSIDE);
            assertEquals(java.util.Set.of("too much code to follow"), none.generators().get(0).shared().keySet());
            assertEquals(none.generators(), GenerationTable.answers(jar, OUTSIDE).generators());
        } finally {
            GenerationState.most = most;
            GenerationState.mostPlaced = placed;
        }
    }

    @Test
    void aJarWithoutGeneratorsHasNoTable() {
        assertNull(GenerationTable.of(List.of(node(Command.class, null)), OUTSIDE));
    }
}
