package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayDeque;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Supplier;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenFlowers;
import legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenMinable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;

/** The old game's own generators, which mods keep one of and use for every chunk, change nothing in themselves while they generate: two chunks may be decorated at once. */
class GeneratorsKeepNothingTest {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static Field field(Class<?> type, String name) throws Exception {
        Field f = type.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    private static Object call(Object generator, String name) throws Exception {
        Method m = generator.getClass().getDeclaredMethod(name);
        m.setAccessible(true);
        return m.invoke(generator);
    }

    /** What a block is looked up as, by a method, from a number, and in which field the block stands that was given instead. */
    private static void looked(Object byNumber, String method, String byId, String block, Object byBlock, Block given) throws Exception {
        Block[] now = {Blocks.stone};
        assertNotNull(field(byNumber.getClass(), byId).get(byNumber), "made with a number");
        field(byNumber.getClass(), byId).set(byNumber, (Supplier<Block>) () -> now[0]);
        assertSame(Blocks.stone, call(byNumber, method));
        assertNull(field(byNumber.getClass(), block).get(byNumber), "looked up, not kept");
        now[0] = Blocks.gravel;
        assertSame(Blocks.gravel, call(byNumber, method));
        assertSame(given, call(byBlock, method));
        assertSame(given, field(byBlock.getClass(), block).get(byBlock));
    }

    @Test
    void aBlockGivenByNumberIsLookedUpAndNotKept() throws Exception {
        looked(new WorldGenFlowers(37), "plant", "mcc$byId", "field_150552_a", new WorldGenFlowers(Blocks.yellow_flower), Blocks.yellow_flower);
        looked(new WorldGenMinable(16, 8), "mcc$ore", "mcc$oreById", "field_150519_a", new WorldGenMinable(Blocks.coal_ore, 8), Blocks.coal_ore);
        looked(new WorldGenMinable(16, 8), "mcc$target", "mcc$targetById", "field_150518_c", new WorldGenMinable(Blocks.coal_ore, 8, Blocks.netherrack), Blocks.netherrack);
    }

    private static ClassNode node(String name) throws IOException {
        try (InputStream in = GeneratorsKeepNothingTest.class.getClassLoader().getResourceAsStream(name + ".class")) {
            assertNotNull(in, name);
            ClassNode c = new ClassNode();
            new ClassReader(in).accept(c, ClassReader.SKIP_DEBUG);
            return c;
        }
    }

    /** The fields of its own a generator's {@code generate} sets, with the methods of the same class it calls. */
    private static TreeSet<String> set(String name) throws IOException {
        ClassNode c = node(name);
        var out = new TreeSet<String>();
        var seen = new TreeSet<String>();
        var todo = new ArrayDeque<String>();
        for (var m : c.methods) if (m.name.equals("generate") || m.name.equals("func_76484_a")) todo.add(m.name + m.desc);
        while (!todo.isEmpty()) {
            String at = todo.poll();
            if (!seen.add(at)) continue;
            for (var m : c.methods) if ((m.name + m.desc).equals(at)) for (var i : m.instructions) {
                if (i instanceof FieldInsnNode f && f.owner.equals(name) && (f.getOpcode() == Opcodes.PUTFIELD || f.getOpcode() == Opcodes.PUTSTATIC)) out.add(f.name);
                if (i instanceof MethodInsnNode call && call.owner.equals(name) && !call.name.equals("<init>")) todo.add(call.name + call.desc);
            }
        }
        return out;
    }

    @Test
    void generatingSetsNoFieldOfTheGenerator() throws Exception {
        Map<String, TreeSet<String>> found = new TreeMap<>();
        for (String version : new String[] {"v1_7_10", "v1_12_2"}) {
            String folder = "legacyconnector/" + version + "/net/minecraft/world/gen/feature/";
            var classes = java.nio.file.Path.of(GeneratorsKeepNothingTest.class.getClassLoader().getResource(folder + "WorldGenMinable.class").toURI()).getParent();
            int looked = 0;
            try (var all = java.nio.file.Files.list(classes)) {
                for (var file : (Iterable<java.nio.file.Path>) all::iterator) {
                    String name = file.getFileName().toString().replace(".class", "");
                    if (!name.startsWith("WorldGen") || name.contains("$")) continue;
                    looked++;
                    var set = set(folder + name);
                    if (!set.isEmpty()) found.put(version + " " + name, set);
                }
            }
            assertTrue(looked > 35, version + ": " + looked);
        }
        // the original's big tree keeps the tree it is at and the height limit of the first one; ours of 1.12.2 makes one tree at a time
        assertEquals(Map.of("v1_12_2 WorldGenBigTree", new TreeSet<>(java.util.Set.of("world", "basePos", "rand", "heightLimit", "height", "foliage"))), found);
    }
}
