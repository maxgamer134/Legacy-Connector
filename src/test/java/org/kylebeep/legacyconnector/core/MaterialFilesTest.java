package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class MaterialFilesTest {
    @Test
    void aTextureIdIsItsFile() {
        assertEquals("textures/models/windmill/wood_rotor.png", MaterialFiles.file("models/windmill/wood_rotor"));
        assertEquals("textures/gui/x.png", MaterialFiles.file("textures/gui/x.png"));
    }
}
