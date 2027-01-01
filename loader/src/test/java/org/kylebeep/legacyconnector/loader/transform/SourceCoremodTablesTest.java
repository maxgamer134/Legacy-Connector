package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.kylebeep.legacyconnector.loader.mapping.ForwardRenames;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;

/** A scan shows every class of the game to every coremod of an older version: the name tables of that version are read once, not once per class and transformer. */
class SourceCoremodTablesTest {
    private static final String CLASS = "net/minecraft/client/renderer/RenderItem";

    /** The loader's classes once more, with nothing read yet, counting the files they open. */
    private static final class Fresh extends ClassLoader {
        final Map<String, Integer> opened = new ConcurrentHashMap<>();

        Fresh() {
            super(SourceCoremodTablesTest.class.getClassLoader());
        }

        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            if (!name.startsWith("org.kylebeep.legacyconnector.loader.")) return super.loadClass(name, resolve);
            synchronized (getClassLoadingLock(name)) {
                Class<?> known = findLoadedClass(name);
                if (known != null) return known;
                try (InputStream in = getParent().getResourceAsStream(name.replace('.', '/') + ".class")) {
                    if (in == null) throw new ClassNotFoundException(name);
                    byte[] bytes = in.readAllBytes();
                    return defineClass(name, bytes, 0, bytes.length);
                } catch (IOException e) {
                    throw new ClassNotFoundException(name, e);
                }
            }
        }

        @Override
        public InputStream getResourceAsStream(String name) {
            opened.merge(name, 1, Integer::sum);
            return super.getResourceAsStream(name);
        }
    }

    private static byte[] type(String name) {
        ClassWriter w = new ClassWriter(0);
        w.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC, name, null, "java/lang/Object", null);
        w.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT, "func_191966_a", "(Lnet/minecraft/client/renderer/BufferBuilder;)V", null, null).visitEnd();
        w.visitEnd();
        return w.toByteArray();
    }

    @ParameterizedTest
    @EnumSource(value = LegacyVersion.class, names = {"V1_8_9", "V1_9_4", "V1_10_2", "V1_11_2"})
    void theTablesOfAVersionAreReadOnce(LegacyVersion version) throws Exception {
        Fresh fresh = new Fresh();
        Object source = fresh.loadClass(LegacyVersion.class.getName()).getField(version.name()).get(null);
        var of = fresh.loadClass(SourceCoremodView.class.getName()).getDeclaredMethod("of", source.getClass(), String.class, byte[].class, boolean.class);
        of.setAccessible(true);
        assertSame(fresh, of.getDeclaringClass().getClassLoader());
        int threads = 8;
        CountDownLatch start = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(threads)) {
            List<Future<?>> all = new ArrayList<>();
            for (int t = 0; t < threads; t++) {
                int id = t;
                all.add(pool.submit(() -> {
                    start.await();
                    for (int i = 0; i < 20; i++) {
                        String name = "net/minecraft/test/C" + id + "_" + i;
                        of.invoke(null, source, name, type(name), i % 2 == 0);
                    }
                    return null;
                }));
            }
            start.countDown();
            for (Future<?> f : all) f.get();
        }
        Map<String, Integer> tables = new TreeMap<>(fresh.opened);
        tables.keySet().removeIf(n -> n.endsWith(".class"));
        for (String id : version.forwardTableIds()) {
            assertEquals(1, tables.get("legacyconnector/forward/" + id + "/class-renames.tsv"), id);
            assertEquals(1, tables.get("legacyconnector/forward/" + id + "/coremod-methods.tsv"), id);
        }
        assertTrue(tables.keySet().stream().anyMatch(n -> n.endsWith("methods.csv")), "the MCP names were asked too: " + tables);
        assertTrue(tables.values().stream().allMatch(n -> n == 1), "read more than once: " + tables);
    }

    @Test
    void theTablesCannotBeChanged() {
        var names = ForwardRenames.oldNames(LegacyVersion.V1_8_9);
        var ids = ForwardRenames.oldMethodIds(LegacyVersion.V1_8_9);
        assertFalse(names.isEmpty());
        assertFalse(ids.isEmpty());
        assertThrows(UnsupportedOperationException.class, () -> names.put("a", "b"));
        assertThrows(UnsupportedOperationException.class, () -> ids.put("a", "b"));
        assertEquals("net/minecraft/client/renderer/WorldRenderer", names.get("net/minecraft/client/renderer/BufferBuilder"));
        // each version has its own table
        assertEquals("net/minecraft/client/renderer/VertexBuffer", ForwardRenames.oldNames(LegacyVersion.V1_10_2).get("net/minecraft/client/renderer/BufferBuilder"));
    }

    @Test
    void coremodsOfOneVersionShareTheView() {
        var views = new SourceCoremodView.Views();
        byte[] game = type(CLASS);
        var first = views.of(LegacyVersion.V1_10_2, CLASS, game, false);
        assertSame(first, views.of(LegacyVersion.V1_10_2, CLASS, game.clone(), false));
        // another version, or other names, is another view of the same class
        var older = views.of(LegacyVersion.V1_8_9, CLASS, game, false);
        var mcp = views.of(LegacyVersion.V1_10_2, CLASS, game, true);
        assertNotSame(first, older);
        assertNotSame(first, mcp);
        assertArrayEquals(SourceCoremodView.of(LegacyVersion.V1_8_9, CLASS, game, false).bytes, older.bytes);
        assertArrayEquals(SourceCoremodView.of(LegacyVersion.V1_10_2, CLASS, game, true).bytes, mcp.bytes);
        assertSame(first, views.of(LegacyVersion.V1_10_2, CLASS, game, false));
        // a class with other content, or another class with the same content, is never shown as the last one
        ClassWriter w = new ClassWriter(0);
        w.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC, CLASS, null, "java/lang/Object", null);
        w.visitEnd();
        byte[] patched = w.toByteArray();
        assertArrayEquals(SourceCoremodView.of(LegacyVersion.V1_10_2, CLASS, patched, false).bytes, views.of(LegacyVersion.V1_10_2, CLASS, patched, false).bytes);
        assertEquals("net/minecraft/test/Other", views.of(LegacyVersion.V1_10_2, "net/minecraft/test/Other", patched, false).names.get(0));
        // the way back does not change a view
        assertArrayEquals(game, first.back(first.bytes));
        assertArrayEquals(game, first.back(first.bytes));
    }
}
