package org.kylebeep.legacyconnector.v1_16_5.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Type;

/** The rows that give 1.16's {@code new X()} of a packet the whole constructor of today: each default fits the parameter it is passed to. */
class EmptyPacketRowsTest {
    @Test
    void everyDefaultFitsItsParameter() throws Exception {
        List<String> wrong = new ArrayList<>();
        int checked = 0;
        String own = "org/kylebeep/legacyconnector/v1_16_5/migrate/EmptyPackets1165.";
        for (String line : Files.readAllLines(Path.of("loader/src/main/resources/legacyconnector/forward/1.16.5/mc-calls.tsv"))) {
            String[] f = line.split("\t");
            if (line.startsWith("#") || f.length < 6 || !f[3].equals("=args") || !f[1].equals("<init>") || !f[4].contains(own)) continue;
            String[] tokens = f[4].split(",");
            Type[] takes = Type.getArgumentTypes(f[5]);
            assertEquals(takes.length, tokens.length, line);
            for (int i = 0; i < tokens.length; i++) {
                if (!tokens[i].startsWith(own)) continue;
                String name = tokens[i].substring(own.length(), tokens[i].length() - 1);
                if (!Type.getDescriptor(EmptyPackets1165.class.getMethod(name).getReturnType()).equals(takes[i].getDescriptor())) wrong.add(f[0] + " " + name);
            }
            checked++;
        }
        assertEquals(List.of(), wrong);
        assertTrue(checked >= 3, "rows read: " + checked);
    }
}
