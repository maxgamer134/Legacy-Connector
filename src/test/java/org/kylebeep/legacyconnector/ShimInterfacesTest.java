package org.kylebeep.legacyconnector;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;

/**
 * An interface of the shim must not ask a mod's class for more than the original interface did: the mod has no such method, and a call of it ends in an
 * AbstractMethodError. What the layer adds, or names in a second way, is a default method.
 */
class ShimInterfacesTest {
    /** Forge's additions to Minecraft's interfaces, which the tables (Minecraft's own methods) do not have; read in the patched 1.12.2 game. */
    private static final Set<String> FORGE = Set.of("net/minecraft/block/state/IBlockProperties.isSideSolid", "net/minecraft/block/state/IBlockProperties.doesSideBlockRendering",
            "net/minecraft/block/state/IBlockProperties.doesSideBlockChestOpening",
            "net/minecraft/world/IBlockAccess.isSideSolid");

    private int interfaces;

    private List<String> asksForMore(String version, String shim) throws Exception {
        Path tables = Path.of("loader/src/main/resources/legacyconnector/legacy/" + version);
        Map<String, Set<String>> original = new HashMap<>();
        for (String line : Files.readAllLines(tables.resolve("methods.txt"))) {
            String[] m = line.split(" ");
            original.computeIfAbsent(m[0], k -> new HashSet<>()).add(m[1]);
        }
        Map<String, String[]> parents = new HashMap<>();
        for (String line : Files.readAllLines(tables.resolve("hierarchy.txt"))) {
            String[] c = line.split(" ");
            if (c.length > 2) parents.put(c[0], c[2].split(","));
        }
        List<String> out = new ArrayList<>();
        for (String name : original.keySet()) {
            try (var in = getClass().getClassLoader().getResourceAsStream("legacyconnector/" + shim + "/" + name + ".class")) {
                if (in == null) continue;
                ClassNode c = new ClassNode();
                new ClassReader(in).accept(c, ClassReader.SKIP_CODE);
                if ((c.access & Opcodes.ACC_INTERFACE) == 0) continue;
                interfaces++;
                for (var m : c.methods) {
                    if ((m.access & Opcodes.ACC_ABSTRACT) != 0 && !has(name, m.name, original, parents) && !FORGE.contains(name + "." + m.name)) out.add(name + "." + m.name + m.desc);
                }
            }
        }
        out.sort(null);
        return out;
    }

    private static boolean has(String type, String method, Map<String, Set<String>> original, Map<String, String[]> parents) {
        if (original.getOrDefault(type, Set.of()).contains(method)) return true;
        for (String parent : parents.getOrDefault(type, new String[0])) if (has(parent, method, original, parents)) return true;
        return false;
    }

    @Test
    void theInterfacesOf1710() throws Exception {
        assertEquals(List.of(), asksForMore("1.7.10", "v1_7_10"));
        assertTrue(interfaces > 50, interfaces + " interfaces read");
    }

    @Test
    void theInterfacesOf1122() throws Exception {
        assertEquals(List.of(), asksForMore("1.12.2", "v1_12_2"));
        assertTrue(interfaces > 50, interfaces + " interfaces read");
    }
}
