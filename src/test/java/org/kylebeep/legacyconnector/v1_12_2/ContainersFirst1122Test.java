package org.kylebeep.legacyconnector.v1_12_2;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.Loader;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.LoaderState;
import net.neoforged.fml.loading.FMLPaths;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.core.LegacyModRecord;
import org.kylebeep.legacyconnector.core.LegacyMods;

/** FML had every mod's container before the first construction event: the mod list holds a mod that is not constructed yet. */
class ContainersFirst1122Test {
    @BeforeAll
    static void paths(@TempDir java.nio.file.Path gameDir) {
        if (FMLPaths.GAMEDIR.get() == null) FMLPaths.loadAbsolutePaths(gameDir);
    }

    private static LegacyModRecord mod(String id) {
        JsonObject meta = new JsonObject();
        meta.addProperty("modernId", id);
        meta.addProperty("name", id);
        meta.addProperty("version", "1.0");
        return new LegacyModRecord("1.12.2", id, "example.Main", null, null, meta);
    }

    private static Object field(String name) throws Exception {
        Field f = LegacyMods.class.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(null);
    }

    @Test
    @SuppressWarnings("unchecked")
    void theModListHoldsEveryModBeforeTheFirstIsConstructed() throws Exception {
        var all = (List<LegacyModRecord>) field("MODS");
        var byId = (Map<String, LegacyModRecord>) field("BY_LEGACY_ID");
        var previous = new ArrayList<>(all);
        var ids = new HashMap<>(byId);
        LoaderState before = Loader.instance().getLoaderState();
        Method add = LegacyMods.class.getDeclaredMethod("add", LegacyModRecord.class);
        add.setAccessible(true);
        try {
            all.clear();
            byId.clear();
            add.invoke(null, mod("containersfirsta"));
            add.invoke(null, mod("containersfirstb"));
            Loader.mcc$setState(LoaderState.CONSTRUCTING);
            LegacyModContainer1122.containersFirst(LegacyMods.all());
            List<String> listed = Loader.instance().getModList().stream().map(c -> c.getModId()).toList();
            assertTrue(listed.contains("containersfirsta") && listed.contains("containersfirstb"), listed.toString());
        } finally {
            Loader.mcc$setState(before);
            all.clear();
            all.addAll(previous);
            byId.clear();
            byId.putAll(ids);
            org.kylebeep.legacyconnector.core.ModOrderForTests.forget();
        }
    }
}
