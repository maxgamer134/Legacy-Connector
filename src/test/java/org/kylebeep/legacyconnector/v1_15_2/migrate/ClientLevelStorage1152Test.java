package org.kylebeep.legacyconnector.v1_15_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

/** 1.13.2's client levels had a save handler that kept nothing ({@code SaveHandlerMP}); Futurepack asks it for the folder of the dimension. */
class ClientLevelStorage1152Test {
    @org.junit.jupiter.api.BeforeAll
    static void boot() {
        org.kylebeep.legacyconnector.GameForTests.boot();
    }

    @Test
    void aClientsStorageAnswersNothingInsteadOfFailing() {
        var storage = new LegacyLevelStorage1152(null);
        assertNull(storage.getFolder());
        assertNull(storage.getLevelId());
        assertNull(storage.getStructureManager());
        assertNull(storage.getFixerUpper());
        assertNull(storage.load(null));
        storage.save(null);
    }

    @Test
    void theFolderOfADimensionWithoutAWorldFolderIsRelative() {
        assertNull(LegacyDimensionType1152.OVERWORLD.getStorageFolder(null));
        assertEquals("DIM-1", LegacyDimensionType1152.NETHER.getStorageFolder(null).getPath());
        assertEquals("DIM1", LegacyDimensionType1152.THE_END.getStorageFolder(null).getPath());
    }
}
