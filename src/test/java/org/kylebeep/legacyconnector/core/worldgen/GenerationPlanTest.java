package org.kylebeep.legacyconnector.core.worldgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.kylebeep.legacyconnector.core.LegacyModLocks;

/** What a call gets of its generator: fields of its own for what it fills, the generator itself for everything else. */
@Timeout(value = 60, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
class GenerationPlanTest {
    /** Keeps the call's arguments, a buffer, a list and a random in fields, and stops in the middle until another call is there too. */
    static final class Keeps {
        final int height;
        final Random rand = new Random();
        final List<Integer> found = new ArrayList<>();
        final int[] buffer = new int[16];
        final Inner inner = new Inner();
        final Object shared = new Object();
        int x;

        Keeps(int height) {
            this.height = height;
        }

        long generate(int x, CyclicBarrier both) {
            this.x = x;
            rand.setSeed(x);
            found.clear();
            java.util.Arrays.fill(buffer, 0);
            inner.depth = x * 3;
            meet(both);
            for (int i = 0; i < 16; i++) {
                found.add(rand.nextInt(100));
                buffer[i] += this.x;
                if (i == 7) meet(both);
            }
            long sum = height;
            for (int f : found) sum = sum * 31 + f;
            for (int b : buffer) sum = sum * 31 + b;
            return sum * 31 + found.size() + inner.depth;
        }
    }

    static final class Inner {
        int depth;
    }

    static class SetsUp {
        int[] table;
        static List<String> names;
        final java.util.concurrent.atomic.AtomicBoolean halfFilled = new java.util.concurrent.atomic.AtomicBoolean();

        void generate(AtomicInteger setUps) {
            if (table == null) {
                setUps.incrementAndGet();
                table = new int[1];
                java.util.concurrent.locks.LockSupport.parkNanos(20_000_000); // there, and not filled yet
                table[0] = 1;
            }
            if (table[0] != 1) halfFilled.set(true);
            if (names == null) names = List.of("a");
        }
    }

    /** Old mods as the game has them: a module each, one loader. What is asked of the loader is written down, and a client's class it refuses. */
    private static final class Mods extends ClassLoader {
        final List<String> asked = Collections.synchronizedList(new ArrayList<>());
        final Throwable refuses;
        final ModuleLayer layer;

        Mods(Throwable refuses, String... names) {
            super(GenerationPlanTest.class.getClassLoader());
            this.refuses = refuses;
            java.util.Map<String, java.lang.module.ModuleReference> all = new java.util.HashMap<>();
            for (String name : names) {
                var descriptor = java.lang.module.ModuleDescriptor.newOpenModule(name).requires("java.base").packages(java.util.Set.of(name)).build();
                all.put(name, new java.lang.module.ModuleReference(descriptor, null) {
                    @Override
                    public java.lang.module.ModuleReader open() {
                        throw new UnsupportedOperationException();
                    }
                });
            }
            var finder = new java.lang.module.ModuleFinder() {
                @Override
                public java.util.Optional<java.lang.module.ModuleReference> find(String name) {
                    return java.util.Optional.ofNullable(all.get(name));
                }

                @Override
                public java.util.Set<java.lang.module.ModuleReference> findAll() {
                    return java.util.Set.copyOf(all.values());
                }
            };
            ModuleLayer boot = ModuleLayer.boot();
            layer = boot.defineModules(boot.configuration().resolve(finder, java.lang.module.ModuleFinder.of(), all.keySet()), name -> this);
        }

        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            if (layer == null || layer.modules().stream().noneMatch(m -> name.startsWith(m.getName() + "."))) return super.loadClass(name, resolve);
            asked.add(name);
            if (name.endsWith(".ClientOnly")) {
                if (refuses instanceof Error e) throw e;
                throw (RuntimeException) refuses;
            }
            synchronized (getClassLoadingLock(name)) {
                Class<?> known = findLoadedClass(name);
                if (known != null) return known;
                var c = new org.objectweb.asm.ClassWriter(0);
                c.visit(org.objectweb.asm.Opcodes.V21, org.objectweb.asm.Opcodes.ACC_PUBLIC, name.replace('.', '/'), null, "java/lang/Object", null);
                var made = c.visitMethod(org.objectweb.asm.Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
                made.visitCode();
                made.visitVarInsn(org.objectweb.asm.Opcodes.ALOAD, 0);
                made.visitMethodInsn(org.objectweb.asm.Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
                made.visitInsn(org.objectweb.asm.Opcodes.RETURN);
                made.visitMaxs(1, 1);
                made.visitEnd();
                c.visitEnd();
                byte[] bytes = c.toByteArray();
                return defineClass(name, bytes, 0, bytes.length);
            }
        }

        Class<?> generator(String mod) throws ClassNotFoundException {
            return loadClass(mod + ".Generator");
        }
    }

    private static GenerationPlan sharing(Class<?> type, String other) {
        return GenerationPlan.read(new String[] {type.getName().replace('.', '/'), "generate", "turn", "", "", "", "", "why", other}, type);
    }

    /** The other mod is named by any of its classes. That may be one for the client only, which a server does not load: its turn is taken all the same. */
    @Test
    void theOtherModIsFoundWithoutLoadingItsClass() throws Exception {
        for (Throwable refuses : List.of(new NoClassDefFoundError("a class of the client"), new RuntimeException("for invalid dist DEDICATED_SERVER"))) {
            Mods mods = new Mods(refuses, "one", "two");
            Class<?> one = mods.generator("one");
            var lock = LegacyModLocks.of(one);
            GenerationPlan plan = sharing(one, "two/ClientOnly");
            AtomicInteger both = new AtomicInteger();
            var theirs = LegacyModLocks.of(mods.generator("two"));
            plan.call(lock, one.getConstructor().newInstance(), null, 0, 0, g -> both.set((lock.isHeldByCurrentThread() ? 1 : 0) + (theirs.isHeldByCurrentThread() ? 2 : 0)));
            assertEquals(3, both.get(), "1: the own turn, 2: the other mod's; " + refuses);
            assertTrue(mods.asked.stream().noneMatch(n -> n.endsWith("ClientOnly")), mods.asked.toString());
        }
    }

    /** A mod that cannot be found may be any: the call takes the turns of all. */
    @Test
    void withoutTheOtherModAllTurnsAreTaken() throws Exception {
        Mods mods = new Mods(null, "one", "two");
        Class<?> one = mods.generator("one");
        var lock = LegacyModLocks.of(one);
        var theirs = LegacyModLocks.of(mods.generator("two"));
        GenerationPlan plan = sharing(one, "nowhere/Mod");
        AtomicInteger both = new AtomicInteger();
        plan.call(lock, one.getConstructor().newInstance(), null, 0, 0, g -> both.set((lock.isHeldByCurrentThread() ? 1 : 0) + (theirs.isHeldByCurrentThread() ? 2 : 0)));
        assertEquals(3, both.get(), "1: the own turn, 2: the other mod's");
    }

    /** The same when the other mod's first call of all comes while such a call runs: its lock was made with the list of mods, and it waits. */
    @Test
    void aModThatStartsMeanwhileWaits() throws Exception {
        Mods mods = new Mods(null, "one", "two");
        Class<?> one = mods.generator("one");
        for (String mod : List.of("one", "two")) GenerationReader.lock(List.of("nowhere/At", mod + "/ClientOnly"), one);
        assertTrue(mods.asked.stream().noneMatch(n -> n.startsWith("two.")), mods.asked.toString());
        GenerationPlan plan = sharing(one, "nowhere/Mod");
        var inside = new java.util.concurrent.atomic.AtomicBoolean();
        AtomicInteger together = new AtomicInteger(), calls = new AtomicInteger();
        Thread[] second = new Thread[1];
        plan.call(LegacyModLocks.of(one), one.getConstructor().newInstance(), null, 0, 0, g -> {
            inside.set(true);
            second[0] = new Thread(() -> {
                try {
                    Class<?> two = mods.generator("two");
                    sharing(two, "").call(LegacyModLocks.of(two), two.getConstructor().newInstance(), null, 1, 0, h -> {
                        calls.incrementAndGet();
                        if (inside.get()) together.incrementAndGet();
                    });
                } catch (ReflectiveOperationException e) {
                    throw new IllegalStateException(e);
                }
            });
            second[0].start();
            java.util.concurrent.locks.LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(500)); // time enough to come in, if it could
            inside.set(false);
        });
        second[0].join();
        assertEquals(1, calls.get());
        assertEquals(0, together.get(), "the other mod's first call ran beside it");
    }

    /**
     * Two mods that share a field, each generator asking for the other mod's turn too: never both at once, whoever comes first. With its own mod's turn taken
     * first each would wait for the other, and one would go on without.
     */
    @Test
    void aFieldOfTwoModsTakesBothTurns() throws Exception {
        Mods mods = new Mods(null, "one", "two");
        Class<?> one = mods.generator("one"), two = mods.generator("two");
        var locks = List.of(LegacyModLocks.of(one), LegacyModLocks.of(two));
        assertNotEquals(locks.get(0), locks.get(1));
        AtomicInteger inside = new AtomicInteger(), most = new AtomicInteger(), calls = new AtomicInteger(), without = new AtomicInteger();
        CyclicBarrier start = new CyclicBarrier(2);
        List<Throwable> failed = Collections.synchronizedList(new ArrayList<>());
        List<Thread> threads = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            Class<?> mine = i == 0 ? one : two, other = i == 0 ? two : one;
            var lock = locks.get(i);
            GenerationPlan plan = sharing(mine, other.getName().replace('.', '/'));
            Object generator = mine.getConstructor().newInstance();
            Thread t = new Thread(() -> {
                try {
                    for (int n = 0; n < 200; n++) {
                        meet(start);
                        plan.call(lock, generator, null, n, 0, g -> {
                            most.accumulateAndGet(inside.incrementAndGet(), Math::max);
                            for (var l : locks) if (!l.isHeldByCurrentThread()) without.incrementAndGet();
                            java.util.concurrent.locks.LockSupport.parkNanos(100_000);
                            calls.incrementAndGet();
                            inside.decrementAndGet();
                        });
                    }
                } catch (Throwable e) {
                    failed.add(e);
                }
            });
            threads.add(t);
            t.start();
        }
        for (Thread t : threads) t.join();
        assertEquals(List.of(), failed);
        assertEquals(400, calls.get());
        assertEquals(1, most.get());
        assertEquals(0, without.get());
    }

    private static void meet(CyclicBarrier both) {
        if (both == null) return;
        try {
            both.await(20, TimeUnit.SECONDS);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static String at(Class<?> type, String field) {
        return type.getName().replace('.', '/') + "." + field;
    }

    private static GenerationPlan plan(Class<?> type, String state, String once, String copies) {
        return GenerationPlan.read(new String[] {type.getName(), "generate", state, once, copies, "", "", "why"}, type);
    }

    private static final String ALL = String.join(";", at(Keeps.class, "x"), at(Keeps.class, "rand") + ">#seed", at(Keeps.class, "found") + ">{}", at(Keeps.class, "buffer") + ">[]",
            at(Keeps.class, "inner") + ">" + at(Inner.class, "depth"));

    private static List<Long> two(GenerationPlan plan, Keeps generator) throws Exception {
        var lock = LegacyModLocks.of(java.sql.Driver.class);
        var both = new CyclicBarrier(2);
        List<Long> out = Collections.synchronizedList(new ArrayList<>(List.of(0L, 0L)));
        Thread[] threads = new Thread[2];
        for (int i = 0; i < 2; i++) {
            int n = i;
            threads[i] = new Thread(() -> plan.call(lock, generator, null, n, 0, g -> out.set(n, g.generate(n + 1, both))));
            threads[i].start();
        }
        for (Thread t : threads) t.join();
        return out;
    }

    @Test
    void twoCallsAtOnceMakeWhatOneAfterTheOtherMakes() throws Exception {
        List<Long> alone = List.of(new Keeps(5).generate(1, null), new Keeps(5).generate(2, null));
        for (int i = 0; i < 20; i++) assertEquals(alone, two(plan(Keeps.class, "free", "", ALL), new Keeps(5)));
        assertTrue(GenerationPlan.counts().get(Keeps.class.getName()).endsWith("/2"), "two at the same time are counted");
        // without fields of their own the two mix up: both set x before either goes on
        assertNotEquals(alone, two(plan(Keeps.class, "free", "", ""), new Keeps(5)));
    }

    @Test
    void everythingElseStaysTheGenerators() {
        Keeps generator = new Keeps(7);
        plan(Keeps.class, "free", "", ALL).call(LegacyModLocks.of(java.sql.Driver.class), generator, null, 0, 0, g -> {
            assertNotEquals(generator, g);
            assertEquals(7, g.height);
            assertSame(generator.shared, g.shared);
            assertTrue(g.rand != generator.rand && g.found != generator.found && g.buffer != generator.buffer && g.inner != generator.inner);
        });
    }

    @Test
    void theFirstCallSetsUpInTheModsTurn() throws Exception {
        SetsUp.names = null;
        var plan = plan(SetsUp.class, "free", "own " + at(SetsUp.class, "table") + ";static " + at(SetsUp.class, "names"), "");
        var lock = LegacyModLocks.of(java.sql.Driver.class);
        SetsUp generator = new SetsUp();
        var setUps = new AtomicInteger();
        List<Thread> threads = new ArrayList<>();
        for (int i = 0; i < 8; i++) threads.add(new Thread(() -> plan.call(lock, generator, null, 0, 0, g -> g.generate(setUps))));
        for (Thread t : threads) t.start();
        for (Thread t : threads) t.join();
        assertEquals(1, setUps.get());
        org.junit.jupiter.api.Assertions.assertFalse(generator.halfFilled.get());
        var both = new CyclicBarrier(2);
        Thread other = new Thread(() -> plan.call(lock, generator, null, 0, 0, g -> meet(both)));
        other.start();
        plan.call(lock, generator, null, 0, 0, g -> meet(both)); // set up: beside each other
        other.join();
    }

    /** Between two worlds the mod empties what its generator set up: again one call sets it up, and the others wait for it. */
    @Test
    void whatWasEmptiedIsSetUpByOneCallAgain() throws Exception {
        SetsUp.names = null;
        var plan = plan(SetsUp.class, "free", "own " + at(SetsUp.class, "table"), "");
        var lock = LegacyModLocks.of(java.sql.Driver.class);
        SetsUp generator = new SetsUp();
        var setUps = new AtomicInteger();
        for (int round = 1; round <= 5; round++) {
            generator.table = null;
            List<Thread> threads = new ArrayList<>();
            for (int i = 0; i < 8; i++) threads.add(new Thread(() -> plan.call(lock, generator, null, 0, 0, g -> g.generate(setUps))));
            for (Thread t : threads) t.start();
            for (Thread t : threads) t.join();
            assertEquals(round, setUps.get());
            org.junit.jupiter.api.Assertions.assertFalse(generator.halfFilled.get());
        }
    }

    static final class RunsOn {
        Random rand;
        static Random all;
    }

    /** Declared as the game's random, a field may hold a mod's own one, which two calls must not draw from at once. */
    @Test
    void onlyTheGamesOwnRandomRunsOnBesideOthers() {
        var lock = LegacyModLocks.of(java.sql.Driver.class);
        String own = "own " + at(RunsOn.class, "rand") + ">#seed", all = "static " + at(RunsOn.class, "all") + ">#seed";
        Object[][] cases = {{own, new Random(), new Random() { }, false}, {own, new Random() { }, new Random(), true}, {all, null, new Random(), false}, {all, null, new Random() { }, true},
                {"other biome>#seed", null, null, true}};
        for (Object[] c : cases) {
            var generator = new RunsOn();
            generator.rand = (Random) c[1];
            RunsOn.all = (Random) c[2];
            var plan = GenerationPlan.read(new String[] {RunsOn.class.getName(), "generate", "free", "", "", "", (String) c[0], ""}, RunsOn.class);
            var seen = new AtomicInteger();
            for (int i = 0; i < 2; i++) plan.call(lock, generator, null, 0, 0, g -> seen.addAndGet(lock.isHeldByCurrentThread() ? 1 : 0));
            assertEquals((boolean) c[3] ? 2 : 0, seen.get(), (String) c[0]);
        }
    }

    static final class Setting {
        int height = 1;
        int x;
    }

    /** A call that waited for the mod's own code works with what that code left, not with a copy from before. */
    @Test
    void theCopyIsMadeAfterTheWait() throws Exception {
        var plan = plan(Setting.class, "free", "", at(Setting.class, "x"));
        var lock = LegacyModLocks.of(java.sql.Driver.class);
        var generator = new Setting();
        var seen = new AtomicInteger();
        var inside = new java.util.concurrent.CountDownLatch(1);
        Thread call = new Thread(() -> plan.call(lock, generator, null, 0, 0, g -> seen.set(g.height)));
        Thread mod = new Thread(() -> LegacyModLocks.serverSide(lock, () -> {
            inside.countDown();
            while (call.getState() != Thread.State.WAITING && call.getState() != Thread.State.TIMED_WAITING) Thread.onSpinWait();
            generator.height = 2;
        }));
        mod.start();
        inside.await();
        call.start();
        call.join();
        mod.join();
        assertEquals(2, seen.get());
    }

    /** Fills a table at its first call and its fields at every one; another class for each test, since a class is known once and for all. */
    static class Arrives {
        int[] table;
        int x;
        final int[] buffer = new int[8];

        long generate(int x, Runnable middle) {
            if (table == null) table = new int[] {3, 5};
            this.x = x;
            java.util.Arrays.fill(buffer, 0);
            middle.run();
            long sum = 0;
            for (int i = 0; i < buffer.length; i++) sum = sum * 31 + (buffer[i] += this.x * table[i % 2]);
            return sum;
        }
    }

    static final class ArrivesInCall extends Arrives {}

    static final class ArrivesInCrowd extends Arrives {}

    private static void arrives(Class<? extends Arrives> type) {
        GenerationPlan.know(new String[] {type.getName(), "generate", "free", "own " + at(Arrives.class, "table"), at(Arrives.class, "x") + ";" + at(Arrives.class, "buffer") + ">[]", "", "", ""});
    }

    /** What is found out about a generator while it runs counts from the next call on: the running one ends in its turn, and the first one after it waits for the turn as well. */
    @Test
    void anAnswerThatComesDuringACallCountsFromTheNext() throws Exception {
        var lock = LegacyModLocks.of(java.sql.Driver.class);
        var generator = new ArrivesInCall();
        List<String> order = Collections.synchronizedList(new ArrayList<>());
        long[] made = new long[2];
        Thread[] next = new Thread[1];
        GenerationPlan.run(lock, generator, "generate", null, 0, 0, g -> {
            assertSame(generator, g);
            made[0] = g.generate(7, () -> {
                arrives(ArrivesInCall.class);
                next[0] = new Thread(() -> GenerationPlan.run(lock, generator, "generate", null, 1, 0, h -> {
                    order.add("next " + lock.isHeldByCurrentThread());
                    made[1] = h.generate(9, () -> {});
                }));
                next[0].start();
                java.util.concurrent.locks.LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(300)); // time enough to come in, if it could
            });
            order.add("first " + lock.isHeldByCurrentThread());
        });
        next[0].join();
        assertEquals(List.of("first true", "next true"), order);
        assertEquals(new Arrives().generate(7, () -> {}), made[0]);
        assertEquals(new Arrives().generate(9, () -> {}), made[1]);
        GenerationPlan.run(lock, generator, "generate", null, 2, 0, g -> assertTrue(g != generator && !lock.isHeldByCurrentThread()));
    }

    /** Whenever the answer comes, every call makes what it makes alone. */
    @Test
    void theMomentOfTheAnswerChangesNothing() throws Exception {
        var lock = LegacyModLocks.of(java.sql.Driver.class);
        var generator = new ArrivesInCrowd();
        AtomicInteger calls = new AtomicInteger(), inTurn = new AtomicInteger(), wrong = new AtomicInteger();
        List<Throwable> failed = Collections.synchronizedList(new ArrayList<>());
        List<Thread> threads = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            int mine = i;
            threads.add(new Thread(() -> {
                try {
                    for (int k = 0; k < 500; k++) {
                        int x = mine * 1000 + k;
                        long alone = new Arrives().generate(x, () -> {});
                        GenerationPlan.run(lock, generator, "generate", null, k, mine, g -> {
                            if (lock.isHeldByCurrentThread()) inTurn.incrementAndGet();
                            if (calls.incrementAndGet() == 300) arrives(ArrivesInCrowd.class);
                            if (g.generate(x, Thread::yield) != alone) wrong.incrementAndGet();
                        });
                    }
                } catch (Throwable e) {
                    failed.add(e);
                }
            }));
        }
        for (Thread t : threads) t.start();
        for (Thread t : threads) t.join();
        assertEquals(List.of(), failed);
        assertEquals(2000, calls.get());
        assertEquals(0, wrong.get());
        assertTrue(inTurn.get() >= 300 && inTurn.get() < 2000, "both before and after the answer: " + inTurn.get());
    }

    /** No set-up at its first call; every field is written before it is read. */
    static final class Tidy {
        int x;
        final int[] buffer = new int[64];

        long generate(int x) {
            this.x = x;
            java.util.Arrays.fill(buffer, this.x);
            long sum = this.x;
            for (int i = 0; i < buffer.length; i++) sum = sum * 31 + (buffer[i] += this.x * i);
            return sum;
        }
    }

    /** The same, but it reads what the call before left. */
    static final class Leaves {
        int x;
        int last;

        long generate(int x) {
            this.x = x;
            long sum = last * 31L + this.x;
            last = x;
            return sum;
        }
    }

    /** The row the check itself writes for a generator. */
    private static String[] checked(Class<?> type) throws Exception {
        var c = new org.objectweb.asm.tree.ClassNode();
        try (var in = type.getResourceAsStream(type.getName().substring(type.getPackageName().length() + 1) + ".class")) {
            new org.objectweb.asm.ClassReader(in).accept(c, 0);
        }
        c.interfaces.add("game/IWorldGenerator");
        return GenerationTable.of(List.of(c), new GenerationState.Code() {
            @Override
            public org.objectweb.asm.tree.ClassNode get(String name) {
                return null;
            }

            @Override
            public List<String> parents(String name) {
                return name.startsWith("game/") || name.equals("java/lang/Object") ? List.of() : null;
            }
        }).lines().findFirst().orElseThrow().split("\t", -1); // its last columns may be empty
    }

    /**
     * A free call may begin beside a call of the same generator that still has the turn, and is copied from fields that one is writing. It does not matter what
     * stands there: only a field that every way through the code writes before it reads it is scratch, and by the check's own answer.
     */
    @Test
    void aCopyMadeInTheMiddleOfACallInTurnIsAsGoodAsAny() throws Exception {
        String[] row = checked(Tidy.class);
        assertEquals("free", row[2], String.join("|", row));
        assertTrue(row[4].contains("Tidy.x") && row[4].contains("Tidy.buffer"), row[4]);
        var lock = LegacyModLocks.of(java.sql.Driver.class);
        var generator = new Tidy();
        assertEquals(9, row.length);
        // for certain: the first call stands still in its turn while a free one begins, runs and ends
        long[] beside = new long[1];
        GenerationPlan.run(lock, generator, "generate", null, 0, 0, g -> {
            assertTrue(lock.isHeldByCurrentThread());
            g.generate(77);
            GenerationPlan.know(row);
            Thread free = new Thread(() -> GenerationPlan.run(lock, generator, "generate", null, 1, 0, h -> {
                if (h != generator && !lock.isHeldByCurrentThread()) beside[0] = h.generate(5);
            }));
            free.start();
            try {
                free.join(20_000);
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
            assertEquals(77, generator.x);
        });
        assertEquals(new Tidy().generate(5), beside[0]);
        // by chance: calls in turn write the generator's own fields while others are copied from them
        var turn = plan(Tidy.class, "turn", "", "");
        AtomicInteger wrong = new AtomicInteger(), calls = new AtomicInteger();
        List<Thread> threads = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            int mine = i;
            threads.add(new Thread(() -> {
                for (int k = 0; k < 2000; k++) {
                    int x = mine * 10_000 + k;
                    java.util.function.Consumer<Tidy> body = g -> {
                        calls.incrementAndGet();
                        if (g.generate(x) != new Tidy().generate(x)) wrong.incrementAndGet();
                    };
                    if (mine == 0) turn.call(lock, generator, null, k, mine, body);
                    else GenerationPlan.run(lock, generator, "generate", null, k, mine, body);
                }
            }));
        }
        for (Thread t : threads) t.start();
        for (Thread t : threads) t.join();
        assertEquals(8000, calls.get());
        assertEquals(0, wrong.get());
    }

    /** A field that is read before it is written would carry the moment into the land: such a generator is not free. */
    @Test
    void whatACallReadsBeforeItWritesItIsNoScratch() throws Exception {
        String[] row = checked(Leaves.class);
        assertEquals("turn", row[2], String.join("|", row));
        assertTrue(row[7].contains("Leaves.last") && row[7].contains("read before it is set") && !row[7].contains("Leaves.x"), row[7]);
        // and this is why: let run beside others, the same call makes one thing or another by the moment its copy is made
        var lock = LegacyModLocks.of(java.sql.Driver.class);
        var forced = plan(Leaves.class, "free", "", at(Leaves.class, "x") + ";" + at(Leaves.class, "last"));
        var generator = new Leaves();
        long[] made = new long[2];
        forced.call(lock, generator, null, 0, 0, g -> made[0] = g.generate(5));
        generator.generate(77);
        forced.call(lock, generator, null, 0, 0, g -> made[1] = g.generate(5));
        assertNotEquals(made[0], made[1]);
    }

    /** A generator of this test alone, known by its class's name. */
    static final class OfAWorld {
        int[] table = {1};
    }

    @Test
    void theFirstCallInTheNextWorldHasTheTurn() {
        GenerationPlan.know(new String[] {OfAWorld.class.getName(), "generate", "free", "own " + at(OfAWorld.class, "table"), "", "", "", "why"});
        var lock = LegacyModLocks.of(java.sql.Driver.class);
        var generator = new OfAWorld();
        List<Boolean> turns = new ArrayList<>();
        for (int world = 0; world < 2; world++) {
            for (int i = 0; i < 2; i++) GenerationPlan.run(lock, generator, "generate", null, 0, 0, g -> turns.add(lock.isHeldByCurrentThread()));
            GenerationPlan.worldEnds();
        }
        assertEquals(List.of(true, false, true, false), turns);
    }

    @Test
    void whatIsSharedOrCannotBeReachedTakesTheTurn() {
        var lock = LegacyModLocks.of(java.sql.Driver.class);
        Runnable[] plans = {
            () -> plan(Keeps.class, "turn", "", "").call(lock, new Keeps(1), null, 0, 0, g -> assertTrue(lock.isHeldByCurrentThread())),
            () -> plan(Keeps.class, "free", "", at(Keeps.class, "nothing")).call(lock, new Keeps(1), null, 0, 0, g -> assertTrue(lock.isHeldByCurrentThread())),
            () -> plan(Keeps.class, "free", "", at(Keeps.class, "shared") + ">{}").call(lock, new Keeps(1), null, 0, 0, g -> assertTrue(lock.isHeldByCurrentThread())),
            () -> GenerationPlan.run(lock, new Keeps(1), "generate", null, 0, 0, g -> assertTrue(lock.isHeldByCurrentThread()))};
        for (Runnable p : plans) p.run();
    }
}
