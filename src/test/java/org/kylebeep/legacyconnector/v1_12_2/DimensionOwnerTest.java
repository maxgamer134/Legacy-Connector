package org.kylebeep.legacyconnector.v1_12_2;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import legacyconnector.v1_7_10.net.minecraftforge.common.DimensionManager;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.core.LegacyLifecycle;
import org.kylebeep.legacyconnector.core.LegacyModRecord;

/** A dimension a 1.7.10 mod registers is that mod's, also while a 1.12.2 mod counts as the active one: the mod asks for it later and must find it. */
class DimensionOwnerTest {
    @TempDir
    static java.nio.file.Path gameDir;

    @BeforeAll
    static void loader() {
        if (net.neoforged.fml.loading.FMLPaths.GAMEDIR.get() == null) net.neoforged.fml.loading.FMLPaths.loadAbsolutePaths(gameDir);
    }

    @Test
    void theModThatRegistersOwnsTheDimensionNotAnActiveModOfAnotherVersion() throws Exception {
        JsonObject meta = new JsonObject();
        meta.addProperty("modernId", "agemod");
        meta.addProperty("version", "1.0");
        int dim = 7341;
        ActiveModInEvents1122Test.withMod(new LegacyModRecord("1.7.10", "AgeMod", "example.Main", null, null, meta), type -> {
            LegacyModContainer1122.setActive(ActiveModInEvents1122Test.container("other"));
            // as LegacyModContainer1122 does it (another test may have put its own there)
            LegacyLifecycle.registerActive("1.12.2", () -> LegacyModContainer1122.active() == null ? null : LegacyModContainer1122.active().record());
            try {
                assertEquals("other", legacyconnector.v1_7_10.cpw.mods.fml.common.Loader.instance().activeModContainer().getModId());
                type.getMethod("registerDimension", int.class, int.class).invoke(null, dim, 0);
            } finally {
                LegacyModContainer1122.setActive(null);
            }
            try {
                assertEquals("agemod", DimensionManager.mcc$owner(dim));
                assertTrue((boolean) type.getMethod("isRegistered", int.class).invoke(null, dim));
            } finally {
                DimensionManager.unregisterDimension(dim);
            }
        });
    }
}
