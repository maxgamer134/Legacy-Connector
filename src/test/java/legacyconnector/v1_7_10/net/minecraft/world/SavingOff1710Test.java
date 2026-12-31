package legacyconnector.v1_7_10.net.minecraft.world;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Map;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** 1.7.10's saveAllChunks asks canSave() first, which is false while saving is switched off. The test's level fails when it is really saved. */
class SavingOff1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void nothingIsSavedWhileSavingIsOff() throws Exception {
        var level = BlocksLevel.of(Map.of());
        var world = (WorldServer) World.mcc$wrap(level);
        assertThrows(RuntimeException.class, () -> world.saveAllChunks(true, null));
        level.noSave = true;
        assertDoesNotThrow(() -> world.saveAllChunks(true, null));
    }
}
