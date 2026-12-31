package legacyconnector.v1_12_2.net.minecraft.client.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** The lines of {@code GuiScreen.handleComponentHover} for an entity. */
class EntityHover1122Test {
    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
    }

    @Test
    void nameTypeAndId() {
        assertEquals(List.of("Ann", "Type: minecraft:pig", "7"), GuiScreen.mcc$entityLines("{name:\"Ann\",type:\"minecraft:pig\",id:\"7\"}"));
        assertEquals(List.of("Ann", "7"), GuiScreen.mcc$entityLines("{name:\"Ann\",id:\"7\"}"));
        assertNull(GuiScreen.mcc$entityLines("no data"));
    }
}
