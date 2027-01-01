package org.kylebeep.legacyconnector.v1_20_1;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/** Forge 25 to 36 initialised every mod's main class on the main thread, in load order, before it constructed one on a loading worker. */
class MainThreadInit1165Test {
    static final List<String> SEEN = Collections.synchronizedList(new ArrayList<>());

    static class First {
        static {
            SEEN.add("first on " + Thread.currentThread().getName());
        }
    }

    static class Broken {
        static {
            SEEN.add("broken");
            if (true) throw new IllegalStateException("a mod's own fault");
        }
    }

    static class Last {
        static {
            SEEN.add("last on " + Thread.currentThread().getName());
        }
    }

    /** The loading as FML does it: more waiting mods than workers, the main thread runs the periodic task until all are constructed. */
    @Test
    void theMainThreadInitialisesInOrderBeforeAnyConstructor() throws Exception {
        String main = Thread.currentThread().getName();
        List<String> names = List.of(First.class.getName(), Broken.class.getName(), Last.class.getName());
        MainThreadInit1165.Gate gate = new MainThreadInit1165.Gate(() -> MainThreadInit1165.initialise(names, getClass().getClassLoader()));
        AtomicInteger ticks = new AtomicInteger();
        Runnable periodic = gate.around(ticks::incrementAndGet);
        periodic.run();
        assertTrue(SEEN.isEmpty(), "nothing before a mod's entry asks (the layer's own constructor comes first)");
        ForkJoinPool pool = new ForkJoinPool(2);
        try {
            List<CompletableFuture<Void>> mods = new ArrayList<>();
            for (int i = 0; i < 6; i++) {
                mods.add(CompletableFuture.runAsync(() -> {
                    gate.await("mod", 20_000);
                    SEEN.add("constructed");
                }, pool));
            }
            CompletableFuture<Void> all = CompletableFuture.allOf(mods.toArray(new CompletableFuture<?>[0]));
            long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(15);
            while (!all.isDone() && System.nanoTime() < end) {
                periodic.run();
                Thread.sleep(5);
            }
            assertTrue(all.isDone());
        } finally {
            pool.shutdownNow();
        }
        assertEquals(List.of("first on " + main, "broken", "last on " + main), SEEN.subList(0, 3));
        assertEquals(9, SEEN.size(), "each class once: " + SEEN);
        assertTrue(ticks.get() > 1, "FML's own periodic task still runs");
    }

    @Test
    void aStepThatFailsStillLetsTheModsGoOn() {
        MainThreadInit1165.Gate gate = new MainThreadInit1165.Gate(() -> {
            throw new IllegalStateException("step");
        });
        Runnable periodic = gate.around(() -> { });
        CompletableFuture<Void> mod = CompletableFuture.runAsync(() -> gate.await("mod", 20_000));
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        boolean threw = false;
        while (!threw && System.nanoTime() < end) {
            try {
                periodic.run();
                Thread.onSpinWait();
            } catch (IllegalStateException e) {
                threw = true;
            }
        }
        assertTrue(threw);
        mod.join();
    }

    @Test
    void withoutTheMainThreadsTaskNothingWaits() {
        long start = System.nanoTime();
        new MainThreadInit1165.Gate(() -> { }).await("mod", 20_000);
        assertTrue(System.nanoTime() - start < 5_000_000_000L);
    }

    @Test
    void theMainClassOfAnEntry() {
        assertEquals("cam72cam.mod.ModCore", MainThreadInit1165.mainClass("cam72cam.mod.ModCore_LcModEntry"));
        assertNull(MainThreadInit1165.mainClass("some.mod.Main"));
        ClassWriter w = new ClassWriter(0);
        w.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, "legacyconnector_entry/a_b_Main/Main_LcModEntry", null, "java/lang/Object", null);
        MethodVisitor m = w.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        m.visitCode();
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        m.visitTypeInsn(Opcodes.NEW, "a/b/Main");
        m.visitInsn(Opcodes.POP);
        m.visitInsn(Opcodes.RETURN);
        m.visitMaxs(1, 1);
        m.visitEnd();
        w.visitEnd();
        assertEquals("a.b.Main", MainThreadInit1165.constructed(w.toByteArray()), "an entry moved to a package of its own");
    }
}
