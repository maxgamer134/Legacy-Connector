package org.kylebeep.legacyconnector.v1_18_2.migrate;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Type;

/** The rows for the game's private register methods of points of interest and professions reach helpers of exactly their shape. */
class Villagers1182RowsTest {
    @Test
    void theRegisterRowsReachTheirHelpers() throws Exception {
        for (String owner : new String[] {"net/minecraft/world/entity/ai/village/poi/PoiType", "net/minecraft/world/entity/npc/VillagerProfession"}) {
            String[] row = Files.readAllLines(Path.of("loader/src/main/resources/legacyconnector/forward/1.18.2/mc-calls.tsv")).stream()
                    .map(line -> line.split("\t")).filter(c -> c.length > 4 && c[0].equals(owner) && c[1].equals("register")).findFirst().orElseThrow();
            assertTrue(Arrays.stream(Villagers1182.class.getDeclaredMethods())
                    .anyMatch(m -> m.getName().equals(row[4]) && Type.getMethodDescriptor(m).equals(row[2])), owner);
        }
    }
}
