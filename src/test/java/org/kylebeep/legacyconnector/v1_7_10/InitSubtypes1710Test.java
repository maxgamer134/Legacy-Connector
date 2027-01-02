package org.kylebeep.legacyconnector.v1_7_10;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_7_10.cpw.mods.fml.common.Loader;
import legacyconnector.v1_7_10.cpw.mods.fml.common.LoaderState;
import legacyconnector.v1_7_10.cpw.mods.fml.common.Mod;
import legacyconnector.v1_7_10.cpw.mods.fml.common.event.FMLInitializationEvent;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.HostedRecords;
import org.kylebeep.legacyconnector.core.LegacyModRecord;
import org.kylebeep.legacyconnector.v1_7_10.bridge.ItemBridge;

/**
 * A mod that registers a block in init sets what its subtype list reads after {@code registerBlock} returns. Listing the subtypes inside that call left the
 * mod with an empty table it never filled again, so the listing waits until the mod's init has ended.
 */
class InitSubtypes1710Test {
    @Mod(modid = "initsubtypes")
    public static class Registers {
        static Boolean waits;

        @Mod.EventHandler
        public void init(FMLInitializationEvent event) {
            waits = ItemBridge.defersDiscovery();
        }
    }

    @Test
    void subtypesWaitWhileInitRuns() throws Exception {
        GameForTests.boot();
        LoaderState before = Loader.instance().getLoaderState();
        LegacyModRecord mod = HostedRecords.of("1.7.10", "initsubtypes", Registers.class.getName(), java.nio.file.Path.of("translated.jar"), java.nio.file.Path.of("own.jar"));
        mod.instance = new Registers();
        mod.mainClass = Registers.class;
        try {
            new Platform1710().init(mod);
        } finally {
            Loader.mcc$setState(before);
        }
        assertTrue(Registers.waits);
        assertFalse(ItemBridge.defersDiscovery(), "and no longer");
    }
}
