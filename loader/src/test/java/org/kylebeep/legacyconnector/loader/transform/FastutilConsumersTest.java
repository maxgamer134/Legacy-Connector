package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import javax.tools.ToolProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.Remapper;
import org.objectweb.asm.tree.ClassNode;

/** {@link FastutilConsumers}: code compiled against fastutil 8.5.18's primitive BiConsumers runs with a map that knows only {@code BiConsumer}. */
class FastutilConsumersTest {
    @TempDir Path dir;

    private static final String PKG = "it/unimi/dsi/fastutil/ints/";

    @Test
    void lambdasCallsAndImplementersMeetAPlainMap() throws Exception {
        Map<String, String> sources = Map.of(
                PKG + "IntObjectBiConsumer", "package it.unimi.dsi.fastutil.ints; public interface IntObjectBiConsumer<V> extends java.util.function.BiConsumer<Integer, V> {"
                        + " void accept(int k, V v); default void accept(Integer k, V v) { accept(k.intValue(), v); } }",
                "it/unimi/dsi/fastutil/longs/LongLongBiConsumer", "package it.unimi.dsi.fastutil.longs; public interface LongLongBiConsumer"
                        + " extends java.util.function.BiConsumer<Long, Long> { void accept(long k, long v); default void accept(Long k, Long v) { accept(k.longValue(), v.longValue()); } }",
                "lib/IntMap", "package lib; public class IntMap extends java.util.TreeMap<Integer, String> {"
                        + " public void forEach(it.unimi.dsi.fastutil.ints.IntObjectBiConsumer<? super String> c) { throw new IllegalStateException(); } }",
                "mod/Use", """
                    package mod; import it.unimi.dsi.fastutil.ints.*; import it.unimi.dsi.fastutil.longs.*;
                    public class Use { static StringBuilder out = new StringBuilder();
                      static class Named implements IntObjectBiConsumer<String> { public void accept(int k, String v) { out.append(k * 2).append(v); } }
                      static void add(int k, String v) { out.append(k + 1).append(v); }
                      public static String run() { lib.IntMap m = new lib.IntMap(); m.put(1, "a"); m.put(5, "b");
                        m.forEach((int k, String v) -> out.append(k).append(v)); m.forEach(Use::add); m.forEach(new Named());
                        IntObjectBiConsumer<String> direct = Use::add; direct.accept(7, "c");
                        LongLongBiConsumer longs = (a, b) -> out.append(a - b); longs.accept(1L << 40, 1L); return out.toString(); } }""");
        List<String> args = new java.util.ArrayList<>(List.of("-d", Files.createDirectories(dir.resolve("out")).toString()));
        for (var e : sources.entrySet()) {
            Path f = dir.resolve("src").resolve(e.getKey() + ".java");
            Files.createDirectories(f.getParent());
            Files.writeString(f, e.getValue());
            args.add(f.toString());
        }
        assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null, args.toArray(String[]::new)));
        Map<String, byte[]> classes = new HashMap<>();
        try (Stream<Path> files = Files.walk(dir.resolve("out"))) {
            for (Path f : files.filter(p -> p.toString().endsWith(".class")).toList()) {
                ClassNode node = new ClassNode();
                new ClassReader(Files.readAllBytes(f)).accept(new ClassRemapper(node, new Remapper() {
                    @Override
                    public String map(String name) {
                        return FastutilConsumers.is(name) ? FastutilConsumers.PLAIN : name;
                    }
                }), 0);
                if (node.name.equals(FastutilConsumers.PLAIN)) continue;
                // the game's map: only the inherited forEach
                if (node.name.equals("lib/IntMap")) node.methods.removeIf(m -> m.name.equals("forEach"));
                FastutilConsumers.apply(node);
                ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
                node.accept(w);
                classes.put(node.name.replace('/', '.'), w.toByteArray());
            }
        }
        ClassLoader loader = new ClassLoader(getClass().getClassLoader()) {
            @Override
            protected Class<?> findClass(String name) throws ClassNotFoundException {
                byte[] b = classes.get(name);
                if (b == null) throw new ClassNotFoundException(name);
                return defineClass(name, b, 0, b.length);
            }
        };
        assertEquals("1a5b" + "2a6b" + "2a10b" + "8c" + ((1L << 40) - 1), loader.loadClass("mod.Use").getMethod("run").invoke(null));
    }

    @Test
    void onlyFastutilsOwnTypes() {
        assertTrue(FastutilConsumers.is("it/unimi/dsi/fastutil/objects/ObjectLongBiConsumer"));
        assertFalse(FastutilConsumers.is("it/unimi/dsi/fastutil/ints/IntConsumer"));
        assertFalse(FastutilConsumers.is("mod/IntObjectBiConsumer"));
        assertFalse(FastutilConsumers.is(FastutilConsumers.PLAIN));
    }
}
