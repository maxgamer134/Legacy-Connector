package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** The sheet's rows are 1.20.1's getTextureY order: selected, selected and hovered, normal, hovered; 130x24 each on a 256x256 sheet. */
class TabButtonSheet1201Test {
    @Test
    void rowsAreTheOldStateOrder() {
        assertArrayEquals(new String[] {"tab_selected", "tab_selected_highlighted", "tab", "tab_highlighted"}, TabButtonSheetClient1201.ROWS);
        assertEquals(130, TabButtonSheetClient1201.WIDTH);
        assertEquals(24, TabButtonSheetClient1201.HEIGHT);
        assertEquals(256, TabButtonSheetClient1201.SHEET);
    }
}
