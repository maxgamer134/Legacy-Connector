package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.function.UnaryOperator;
import net.neoforged.fml.ModList;
import net.neoforged.fml.ModLoader;
import net.neoforged.neoforge.internal.CommonModLoader;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

class AskedModListTest {
    /** {@code isLoaded} reads the map that is replaced. */
    @Test
    void theModListAnswersFromTheReplacedMaps() throws Exception {
        var make = ModList.class.getDeclaredConstructor(List.class, List.class); // ModList.of would make it the game's
        make.setAccessible(true);
        ModList list = make.newInstance(List.of(), List.of());
        var mods = ModList.class.getDeclaredField("indexedMods");
        mods.setAccessible(true);
        mods.set(list, new HashMap<>(Map.of("asked", List.of(), "other", List.of())).entrySet().stream().collect(java.util.stream.Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue)));
        assertTrue(list.isLoaded("asked"));
        UnaryOperator<Map<String, Object>> without = all -> {
            Map<String, Object> left = new HashMap<>(all);
            left.remove("asked");
            return left;
        };
        AskedModList.install(list, without);
        assertFalse(list.isLoaded("asked"));
        assertTrue(list.getModContainerById("asked").isEmpty());
        assertTrue(list.isLoaded("other"));
    }

    /** The mixin's target: FML gets the executor of the constructors as the second argument, straight from {@code begin}. */
    @Test
    void theGameStartsTheConstructorsWithTheSecondExecutor() throws Exception {
        assertNotNull(ModLoader.class.getDeclaredMethod("gatherAndInitializeMods", Executor.class, Executor.class, Runnable.class));
        ClassNode node = new ClassNode();
        try (var in = CommonModLoader.class.getResourceAsStream("CommonModLoader.class")) {
            new ClassReader(in.readAllBytes()).accept(node, 0);
        }
        long calls = 0;
        for (var m : node.methods) {
            if (!m.name.equals("begin")) continue;
            for (var i : m.instructions) if (i instanceof MethodInsnNode c && c.name.equals("gatherAndInitializeMods") && c.owner.equals("net/neoforged/fml/ModLoader")) calls++;
        }
        assertEquals(1, calls);
    }
}
