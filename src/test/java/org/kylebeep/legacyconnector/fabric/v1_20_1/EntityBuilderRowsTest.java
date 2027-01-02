package org.kylebeep.legacyconnector.fabric.v1_20_1;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityTypeBuilder;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Type;

/** The renames of Fabric API's dropped entity builder names point at methods the builder of the 1.21.1 API has. */
class EntityBuilderRowsTest {
    @Test
    void theRenamedNamesExist() throws Exception {
        List<String[]> rows = Files.readAllLines(Path.of("loader/src/main/resources/legacyconnector/forward/fabric-1.16.5/mc-calls.tsv")).stream()
                .map(line -> line.split("\t")).filter(c -> c.length > 5 && c[0].endsWith("/FabricEntityTypeBuilder") && c[3].equals("=")).toList();
        assertEquals(2, rows.size());
        for (String[] row : rows) {
            assertTrue(Arrays.stream(FabricEntityTypeBuilder.class.getMethods())
                    .anyMatch(m -> m.getName().equals(row[4]) && Type.getMethodDescriptor(m).equals(row[5])), row[4]);
        }
    }
}
