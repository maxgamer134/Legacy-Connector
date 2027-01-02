package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.AnalyzerException;
import org.objectweb.asm.tree.analysis.BasicVerifier;

/** The loop that collects the files of all mods hands over each file's task; other uses of a future stay. */
class JoinedFiles1201Test {
    /** As the libraries were compiled: with and without the cast of the key. */
    static final class Library {
        static void collect(BiConsumer<String, Object> map, Map<String, CompletableFuture<Object>> tasks) {
            for (Map.Entry<String, CompletableFuture<Object>> entry : tasks.entrySet()) {
                if (!entry.getKey().isEmpty()) map.accept(entry.getKey(), entry.getValue().join());
            }
        }

        static <K, V> void collectAny(BiConsumer<K, V> map, Map<K, CompletableFuture<V>> tasks) {
            for (Map.Entry<K, CompletableFuture<V>> entry : tasks.entrySet()) map.accept(entry.getKey(), entry.getValue().join());
        }
    }

    static final class Others {
        static Object one(CompletableFuture<Object> task) {
            return task.join();
        }

        static void kept(BiConsumer<String, Object> map, Map.Entry<String, CompletableFuture<Object>> entry) {
            Object value = entry.getValue().join();
            if (value != null) map.accept(entry.getKey(), value);
        }

        static void caught(BiConsumer<String, Object> map, Map<String, CompletableFuture<Object>> tasks) {
            for (Map.Entry<String, CompletableFuture<Object>> entry : tasks.entrySet()) {
                try {
                    map.accept(entry.getKey(), entry.getValue().join());
                } catch (java.util.concurrent.CompletionException e) {
                    map.accept(entry.getKey(), e);
                }
            }
        }

        static void alone(BiConsumer<String, Object> map, CompletableFuture<Object> task) {
            map.accept("one", task.join());
        }
    }

    private static ClassNode read(Class<?> c) throws IOException {
        ClassNode n = new ClassNode();
        try (var in = c.getResourceAsStream(c.getName().substring(c.getName().lastIndexOf('.') + 1) + ".class")) {
            new ClassReader(in).accept(n, 0);
        }
        return n;
    }

    private static List<String> calls(ClassNode n) {
        List<String> out = new ArrayList<>();
        for (MethodNode m : n.methods) for (var i : m.instructions) if (i instanceof MethodInsnNode c) out.add(c.owner + "." + c.name);
        return out;
    }

    @Test
    void theCollectingLoopHandsOverTheTask() throws IOException, AnalyzerException {
        ClassNode n = read(Library.class);
        assertEquals(2, JoinedFiles1201.apply(n));
        List<String> calls = calls(n);
        assertFalse(calls.contains("java/util/concurrent/CompletableFuture.join"), calls.toString());
        assertFalse(calls.contains("java/util/function/BiConsumer.accept"), calls.toString());
        assertEquals(2, calls.stream().filter((JoinedFiles1201.OWNER + ".accept")::equals).count());
        for (MethodNode m : n.methods) new Analyzer<>(new BasicVerifier()).analyze(n.name, m);
        assertEquals(0, JoinedFiles1201.apply(n));
    }

    @Test
    void otherUsesOfAFutureStay() throws IOException {
        ClassNode n = read(Others.class);
        List<String> before = calls(n);
        assertEquals(0, JoinedFiles1201.apply(n));
        assertEquals(before, calls(n));
        assertTrue(before.contains("java/util/concurrent/CompletableFuture.join"));
    }
}
