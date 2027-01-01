package legacyconnector.v1_7_10.net.minecraft.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** Information panels cut the entity numbers out of 1.7.10's debug line at its slash and its full stop. */
class EntityLine1710Test {
    @Test
    void theLineHasTheOldForm() {
        assertEquals("E: 5/20. B: 3, I: 12", Minecraft.mcc$entityLine("E: 5/20, B: 3, SD: 8"));
        assertEquals("another renderer's line", Minecraft.mcc$entityLine("another renderer's line"));
    }
}
