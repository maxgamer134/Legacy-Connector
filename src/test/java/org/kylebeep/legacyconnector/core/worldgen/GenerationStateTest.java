package org.kylebeep.legacyconnector.core.worldgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/** Which state of a generator is told to be one call's own, and which is named as shared. Each kind has the case beside it that must not pass. */
class GenerationStateTest {
    static int out;

    static class Nothing {
        void generate(Random random, int x, int z) {
            int[] heights = new int[16];
            for (int i = 0; i < 16; i++) heights[i] = random.nextInt(8);
            out(heights[x & 15]);
        }
    }

    static void out(int value) {
    }

    static class OwnFields {
        int x, z;
        Random rand = new Random();
        int[] buffer;

        void generate(Random random, int x, int z) {
            this.x = x;
            this.z = z;
            rand.setSeed(x * 31L + z);
            buffer = new int[4];
            fill();
        }

        void fill() {
            buffer[x & 3] = rand.nextInt() + z;
            out(buffer[0]);
        }
    }

    static class OneWayOnly {
        int depth;

        void generate(Random random, int x, int z) {
            if (x > 0) depth = z;
            out(depth);
        }
    }

    static class Counts {
        int chunks;

        void generate(Random random, int x, int z) {
            chunks++;
        }
    }

    static class RunningRandom {
        final Random rand = new Random();

        void generate(Random random, int x, int z) {
            out(rand.nextInt());
        }
    }

    static class StaticScratch {
        static int height;

        void generate(Random random, int x, int z) {
            height = random.nextInt();
            Helper.use();
        }
    }

    static class Helper {
        static void use() {
            out(StaticScratch.height);
        }
    }

    static class StaticCache {
        static final Map<Long, int[]> CACHE = new HashMap<>();

        void generate(Random random, int x, int z) {
            int[] at = CACHE.computeIfAbsent((long) x << 32 | z & 0xffffffffL, k -> new int[4]);
            out(at[0]);
        }
    }

    static class Cleared {
        final List<int[]> found = new ArrayList<>();

        void generate(Random random, int x, int z) {
            found.clear();
            found.add(new int[] {x, z});
            for (int[] f : found) out(f[0]);
        }
    }

    static class NotCleared {
        final List<int[]> found = new ArrayList<>();

        void generate(Random random, int x, int z) {
            found.add(new int[] {x, z});
        }
    }

    static class Tree {
        int size;

        void grow() {
            out(size);
        }
    }

    static class SetsUpTree {
        final Tree tree = new Tree();

        void generate(Random random, int x, int z) {
            tree.size = x;
            tree.grow();
        }
    }

    static class TreeAsItIs {
        final Tree tree = new Tree();

        void generate(Random random, int x, int z) {
            tree.grow();
            tree.size = x;
        }
    }

    static class TreeOfAll {
        static final Tree TREE = new Tree();

        void generate(Random random, int x, int z) {
            TREE.size = x;
            TREE.grow();
        }
    }

    static class NewTree {
        void generate(Random random, int x, int z) {
            Tree tree = new Tree();
            tree.size = x;
            tree.grow();
        }
    }

    static class HalfFilled {
        final int[] map = new int[256];

        void generate(Random random, int x, int z) {
            map[x & 255] = z;
            out(map[z & 255]);
        }
    }

    static class Filled {
        final int[] map = new int[256];

        void generate(Random random, int x, int z) {
            Arrays.fill(map, 0);
            map[x & 255] = z;
            out(map[z & 255]);
        }
    }

    static class ThroughAnother {
        void generate(Random random, int x, int z) {
            Base b = x > 0 ? new Quiet() : new Loud();
            b.act(x);
        }
    }

    abstract static class Base {
        abstract void act(int x);
    }

    static class Quiet extends Base {
        @Override
        void act(int x) {
            out(x);
        }
    }

    static class Loud extends Base {
        static int last;

        @Override
        void act(int x) {
            out(last);
            last = x;
        }
    }

    static class Reflects {
        void generate(Random random, int x, int z) throws Exception {
            Tree.class.getDeclaredField("size").setInt(new Tree(), x);
        }
    }

    static class HandsOut {
        static List<int[]> last = new ArrayList<>();

        List<int[]> list() {
            return last;
        }

        void generate(Random random, int x, int z) {
            List<int[]> l = list();
            l.add(new int[] {x});
        }
    }

    static class Loops {
        int step;

        void generate(Random random, int x, int z) {
            for (step = 0; step < 4; step++) deeper(x);
        }

        void deeper(int n) {
            if (n > 0) deeper(n - 1);
            out(step);
        }
    }

    static class SetUpLater {
        int[] table;
        boolean ready;
        static List<String> names;

        void generate(Random random, int x, int z) {
            if (table == null) table = new int[] {1, 2, 3};
            prepare();
            if (names == null) {
                List<String> all = new ArrayList<>();
                all.add("a");
                names = all;
                names.add("b");
            }
            out(table[x & 1] + names.size());
        }

        void prepare() {
            if (ready) return;
            table[0] = 7;
            ready = true;
        }
    }

    static class SetUpAtTimes {
        int[] table;

        void generate(Random random, int x, int z) {
            if (table == null) {
                if (x < 0) return;
                table = new int[4];
            }
            out(table.length);
        }
    }

    static class SetUpAgain {
        int[] table;

        void generate(Random random, int x, int z) {
            if (table == null) table = new int[4];
            out(table.length);
            if (x == 0) table = null;
        }
    }

    static class OwnTestForAll {
        boolean ready;
        static int seen;

        void generate(Random random, int x, int z) {
            if (!ready) {
                seen++;
                ready = true;
            }
        }
    }

    static class TwoWays {
        final Tree tree = new Tree(), same = tree;

        void generate(Random random, int x, int z) {
            tree.size = x;
            same.size = z;
            tree.grow();
        }
    }

    private static final GenerationState.Code OUTSIDE = new GenerationState.Code() {
        @Override
        public ClassNode get(String name) {
            return null;
        }

        @Override
        public List<String> parents(String name) {
            return null;
        }
    };

    static class Holder {
        Tree tree;
    }

    /** The shared tree comes out of an object of the call, where a method that answers nothing has put it. */
    static class ThroughAnObject {
        static final Tree ALL = new Tree();

        static void put(Holder in) {
            in.tree = ALL;
        }

        void generate(Random random, int x, int z) {
            Holder own = new Holder();
            put(own);
            own.tree.size = x;
        }
    }

    private static ClassNode node(Class<?> type) {
        String name = type.getName().replace('.', '/');
        try (InputStream in = type.getClassLoader().getResourceAsStream(name + ".class")) {
            ClassNode c = new ClassNode();
            new ClassReader(in).accept(c, 0);
            return c;
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    private static GenerationState.Verdict of(Class<?> type) {
        List<ClassNode> jar = new ArrayList<>(List.of(node(GenerationStateTest.class)));
        for (Class<?> c : GenerationStateTest.class.getDeclaredClasses()) jar.add(node(c));
        for (MethodNode m : node(type).methods) {
            if (m.name.equals("generate")) return new GenerationState(jar, OUTSIDE).verdict(type.getName().replace('.', '/'), m.name, m.desc);
        }
        throw new AssertionError(type);
    }

    /** The names without the test's own class. */
    private static Set<String> names(java.util.Collection<String> all) {
        Set<String> out = new java.util.TreeSet<>();
        for (String s : all) out.add(s.substring(s.lastIndexOf('$') + 1));
        return out;
    }

    private static void shared(Class<?> type, String... fields) {
        var v = of(type);
        assertFalse(v.free(), v.toString());
        assertEquals(new java.util.TreeSet<>(List.of(fields)), names(v.shared().keySet()), v.toString());
    }

    @Test
    void aGeneratorThatKeepsNothingIsFree() {
        var v = of(Nothing.class);
        assertTrue(v.free() && v.own().isEmpty() && v.statics().isEmpty() && v.running().isEmpty(), v.toString());
        v = of(NewTree.class);
        assertTrue(v.free() && v.own().isEmpty() && v.statics().isEmpty(), v.toString());
    }

    @Test
    void ownFieldsSetBeforeTheyAreReadAreScratch() {
        var v = of(OwnFields.class);
        assertTrue(v.free(), v.toString());
        assertTrue(names(v.own()).containsAll(Set.of("OwnFields.x", "OwnFields.z", "OwnFields.buffer", "OwnFields.rand#seed")), v.toString());
        assertTrue(v.running().isEmpty(), v.toString());
        assertTrue(of(Cleared.class).free(), "a list that is cleared first");
        assertTrue(of(Filled.class).free(), "an array that is filled first");
        assertTrue(of(SetsUpTree.class).free(), "a field of an own object");
        assertTrue(of(Loops.class).free(), "a loop counter in a field, read further down");
    }

    @Test
    void whatOneWayLeavesUnsetIsShared() {
        shared(OneWayOnly.class, "OneWayOnly.depth");
        shared(Counts.class, "Counts.chunks");
        shared(NotCleared.class, "NotCleared.found{}");
        shared(HalfFilled.class, "HalfFilled.map[]");
        shared(TreeAsItIs.class, "Tree.size");
    }

    @Test
    void whatTheFirstCallSetsUpIsNamedByItsField() {
        var v = of(SetUpLater.class);
        assertTrue(v.free(), v.toString());
        assertEquals(Set.of("SetUpLater.table", "SetUpLater.ready", "SetUpLater.names"), names(v.once()));
        assertTrue(v.own().isEmpty() && v.statics().isEmpty(), v.toString());
        shared(SetUpAtTimes.class, "SetUpAtTimes.table");
        shared(SetUpAgain.class, "SetUpAgain.table");
        shared(OwnTestForAll.class, "OwnTestForAll.seen");
    }

    @Test
    void anObjectReachedInTwoWaysIsNoScratch() {
        shared(TwoWays.class, "Tree.size");
    }

    @Test
    void aStaticFieldSetFirstIsScratchAndACacheIsNot() {
        var v = of(StaticScratch.class);
        assertTrue(v.free(), v.toString());
        assertEquals(Set.of("StaticScratch.height"), names(v.statics()));
        shared(StaticCache.class, "StaticCache.CACHE{}");
        shared(TreeOfAll.class, "Tree.size");
        shared(ThroughAnObject.class, "Tree.size");
        shared(HandsOut.class, "HandsOut.last{}");
    }

    static class RunningSplittable {
        final java.util.SplittableRandom rand = new java.util.SplittableRandom();

        void generate(Random random, int x, int z) {
            out(rand.nextInt());
        }
    }

    /** The class with a random of another kind in the place of the game's. */
    private static GenerationState.Verdict twisted(Class<?> type) {
        ClassNode c = new ClassNode();
        node(type).accept(new org.objectweb.asm.commons.ClassRemapper(c, new org.objectweb.asm.commons.SimpleRemapper(Map.of("java/util/Random", "org/apache/commons/math3/random/MersenneTwister"))));
        List<ClassNode> jar = new ArrayList<>(List.of(node(GenerationStateTest.class), c));
        for (Class<?> other : GenerationStateTest.class.getDeclaredClasses()) if (other != type) jar.add(node(other));
        for (MethodNode m : c.methods) if (m.name.equals("generate")) return new GenerationState(jar, OUTSIDE).verdict(c.name, m.name, m.desc);
        throw new AssertionError(type);
    }

    /** Only java.util.Random is made for several threads. */
    @Test
    void aRandomOfAnotherKindThatRunsOnIsShared() {
        shared(RunningSplittable.class, "RunningSplittable.rand{}");
        var v = twisted(RunningRandom.class);
        assertFalse(v.free(), v.toString());
        assertEquals(Set.of("RunningRandom.rand{}"), names(v.shared().keySet()));
        v = twisted(OwnFields.class);
        assertTrue(v.free(), "seeded in the call: " + v);
        assertTrue(names(v.own()).contains("OwnFields.rand{}"), v.toString());
    }

    @Test
    void aRandomNobodySeedsRunsOn() {
        var v = of(RunningRandom.class);
        assertTrue(v.free(), v.toString());
        assertEquals(Set.of("RunningRandom.rand>#seed"), names(v.running()));
        assertTrue(v.running().iterator().next().startsWith("own "), v.toString());
    }

    @Test
    void everyClassThatMayAnswerCounts() {
        shared(ThroughAnother.class, "Loud.last");
    }

    enum Ore {
        COAL(16), IRON(8);

        final int size;

        Ore(int size) {
            this.size = size;
        }
    }

    enum Used {
        COAL, IRON;

        int times;
    }

    static final class Range {
        final int from, to;

        Range(int from, int to) {
            this.from = from;
            this.to = to;
        }
    }

    static class HasAny {
        final Object held = new int[1];
    }

    static final Range LOW = new Range(0, 16);

    static class PassesValues {
        void generate(Random random, int x, int z) {
            List<Object> all = new ArrayList<>(Arrays.asList(LOW, Ore.COAL));
            all.add(Ore.IRON);
            ((List<Object>) (List<?>) Arrays.asList(LOW)).set(0, Ore.IRON);
            out(all.size() + LOW.to + Ore.IRON.size);
        }
    }

    static class CountsInAnEnum {
        void generate(Random random, int x, int z) {
            out(Used.IRON.times++);
        }
    }

    static final HasAny ANY = new HasAny();

    static class ChangesWhatIsHeld {
        void generate(Random random, int x, int z) {
            ((int[]) ANY.held)[0]++;
        }
    }

    @Test
    void aValueNobodyCanChangeIsNoState() {
        var v = of(PassesValues.class);
        assertTrue(v.free(), v.toString());
        shared(CountsInAnEnum.class, "Used.times");
        shared(ChangesWhatIsHeld.class, "HasAny.held[]");
    }

    /** Its random runs on from chunk to chunk, in code of the layer that is not read. */
    static class HandsItsRandomOn {
        final Random kept = new Random();

        void generate(Random random, int x, int z) {
            OfARandom.draw(kept);
        }
    }

    static class HandsTheCallsRandomOn {
        void generate(Random random, int x, int z) {
            OfARandom.draw(random);
        }
    }

    @Test
    void aRandomHandedToCodeThatIsNotReadIsDrawnFrom() {
        assertTrue(of(HandsTheCallsRandomOn.class).free());
        var v = of(HandsItsRandomOn.class);
        assertTrue(!v.free() || !v.running().isEmpty(), v.toString());
        v = twisted(HandsItsRandomOn.class);
        assertFalse(v.free(), "a random that is not made for several threads: " + v);
        assertTrue(twisted(HandsTheCallsRandomOn.class).free());
    }

    static class Arrays2 {
        static final int[] ASKED = {1, 2}, HANDED = {1}, CHANGED = {1};
        static final int[][] DEEP = {{1}};
        final List<String> looked = new ArrayList<>(), emptied = new ArrayList<>();

        int use(int i) {
            int sum = ASKED.length + ASKED.clone()[0];
            for (int a : ASKED) sum += a;
            CHANGED[0] = i;
            sum += DEEP[0][0] + Arrays.hashCode(HANDED) + looked.size() + looked.get(0).length();
            emptied.clear();
            return sum;
        }
    }

    @Test
    void anArrayThatIsOnlyLookedIntoKeepsItsElements() {
        ClassNode c = node(Arrays2.class);
        MethodNode use = c.methods.stream().filter(m -> m.name.equals("use")).findFirst().orElseThrow();
        Set<String> names = new java.util.TreeSet<>();
        for (var i : GenerationState.onlyLooked(c.name, use)) names.add(((org.objectweb.asm.tree.FieldInsnNode) i).name);
        assertEquals(Set.of("ASKED", "looked"), names);
    }

    @Test
    void reflectionCannotBeFollowed() {
        assertEquals(Set.of("reflection"), of(Reflects.class).shared().keySet());
    }
}

/** Stands for code of the layer, which the check does not read. */
final class OfARandom {
    static int draw(Random random) {
        return random.nextInt();
    }
}
