package org.kylebeep.legacyconnector.v1_16_5.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Type;

/** Forge's {@code GameData.getWrapper(key, lifecycle)} answered a {@code MappedRegistry} in every version from 1.16.5 to 1.20.1; its row named a {@code Registry}. */
class RegistryWrapperRowsTest {
    private static final String ARGS = "(Lnet/minecraft/resources/ResourceKey;Lcom/mojang/serialization/Lifecycle;";

    @Test
    void theRowsNameWhatForgeAnswered() throws Exception {
        // stage -> what its table has to answer, as the class files of Forge 36.2.42, 37.1.1, 40.3.0, 43.4.0 and 47.4.0 declare it
        for (var row : Map.of("1.20.1", List.of(ARGS + ")Lnet/minecraft/core/MappedRegistry;", ARGS + "Ljava/lang/String;)Lnet/minecraft/core/MappedRegistry;"),
                "1.19.2", List.of(ARGS + "Ljava/lang/String;)Lnet/minecraft/core/DefaultedRegistry;")).entrySet()) {
            List<String> lines = Files.readAllLines(Path.of("loader/src/main/resources/legacyconnector/forward", row.getKey(), "mc-calls.tsv"));
            for (String desc : row.getValue()) {
                List<String> found = lines.stream().filter(l -> l.startsWith("net/neoforged/neoforge/registries/GameData\tgetWrapper\t" + desc)).toList();
                assertEquals(1, found.size(), row.getKey() + " " + desc);
                String helper = found.get(0).split("\t")[4];
                assertTrue(Arrays.stream(Registry1165.class.getMethods()).anyMatch(m -> m.getName().equals(helper) && Type.getMethodDescriptor(m).equals(desc)), helper);
            }
        }
    }
}
