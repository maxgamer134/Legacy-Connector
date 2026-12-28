package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

/** The texture-manager hook asks about every location: anything that is not a legacy vanilla GUI sheet returns at once, off the render thread too. */
class LegacyGuiSheetsTest {
    @Test
    void otherLocationsAndOtherThreadsAreLeftAlone() {
        assertDoesNotThrow(() -> {
            LegacyGuiSheets.ensure(null);
            LegacyGuiSheets.ensure(Identifier.fromNamespaceAndPath("ae2", "textures/guis/terminal.png"));
            LegacyGuiSheets.ensure(Identifier.withDefaultNamespace("textures/block/stone.png"));
            LegacyGuiSheets.ensure(Identifier.withDefaultNamespace("textures/gui/sprites/container/creative_inventory/scroller.png"));
            // the sheets themselves, asked off the render thread (a test, a worker): nothing is composed and nothing fails
            LegacyGuiSheets.ensure(LegacyCreativeTabs.LOCATION);
            LegacyGuiSheets.ensure(LegacyWidgets.LOCATION);
            LegacyGuiSheets.ensure(LegacyToastSheet.LOCATION);
        });
    }
}
