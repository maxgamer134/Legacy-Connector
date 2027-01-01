package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;

/**
 * Every client interface of 1.6.4 has its 1.7.10 name in the table. One that is missing gets a made-up class of its own, and what a mod hands the game through
 * it (a reader for a section of its texture files) goes nowhere.
 */
class ClientInterfaces164Test {
    private static List<String> lines(String file) throws IOException {
        try (InputStream in = ClientInterfaces164Test.class.getResourceAsStream("/legacyconnector/" + file)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).lines().filter(l -> !l.isBlank() && !l.startsWith("#")).toList();
        }
    }

    @Test
    void eachHasASuccessor() throws IOException {
        Map<String, String> renamed = new HashMap<>();
        for (String line : lines("forward/1.6.4/class-renames.tsv")) renamed.put(line.split("\t")[0], line.split("\t")[1].trim());
        Set<String> later = lines("legacy/1.7.10/hierarchy.txt").stream().map(l -> l.split(" ")[0]).collect(Collectors.toSet());
        List<String> without = new ArrayList<>();
        int interfaces = 0;
        for (String line : lines("legacy/1.6.4/hierarchy.txt")) {
            String[] c = line.split(" ");
            if (!c[0].startsWith("net/minecraft/client/") || (Integer.parseInt(c[3]) & Opcodes.ACC_INTERFACE) == 0) continue;
            interfaces++;
            if (!later.contains(renamed.getOrDefault(c[0], c[0]))) without.add(c[0]);
        }
        assertTrue(interfaces > 5, interfaces + " interfaces");
        assertEquals(List.of(), without);
    }
}
