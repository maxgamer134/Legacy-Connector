package org.kylebeep.legacyconnector.fabric.v1_16_5;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

/** PacketContext.getPacketEnvironment without Fabric's EnvType on the compile path: the row's helper finds the constant of that name. */
class PacketEnvironmentTest {
    enum Side { CLIENT, SERVER }

    @Test
    void answersTheSideByName() {
        assertEquals(Side.SERVER, FabricObjects1165.side(Side.class, true));
        assertEquals(Side.CLIENT, FabricObjects1165.side(Side.class, false));
    }

    /** The helper answers Object for a call that returns EnvType: that is what makes the loader write the cast. */
    @Test
    void theRowAsksForTheCast() throws Exception {
        assertTrue(Files.readAllLines(Path.of("loader/src/main/resources/legacyconnector/forward/fabric-1.20.1/mc-calls.tsv")).stream()
                .anyMatch(line -> line.contains("\tgetPacketEnvironment\t()Lnet/fabricmc/api/EnvType;\t") && line.endsWith("\t(Ljava/lang/Object;)Ljava/lang/Object;")));
    }
}
