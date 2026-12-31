package org.kylebeep.legacyconnector.core.original;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import org.junit.jupiter.api.Test;

/** Whose saves a world holds, decided from what is in its {@code level.dat}. */
class OriginalOriginTest {
    private static CompoundTag levelDat(Integer dataVersion, boolean fml) {
        var root = new CompoundTag();
        var data = new CompoundTag();
        if (dataVersion != null) data.putInt("DataVersion", dataVersion);
        root.put("Data", data);
        if (fml) {
            var entry = new CompoundTag();
            entry.putString("K", "lc_test:block");
            entry.putInt("V", 200);
            var ids = new ListTag();
            ids.add(entry);
            var registry = new CompoundTag();
            registry.put("ids", ids);
            var registries = new CompoundTag();
            registries.put("minecraft:blocks", registry);
            var forge = new CompoundTag();
            forge.put("Registries", registries);
            root.put("FML", forge);
        }
        return root;
    }

    /** The lines said while {@code root} is read, with a mod that has data fixes installed or not. */
    private static List<String> read(CompoundTag root, boolean fixes) {
        var lines = new ArrayList<String>();
        var line = OriginalIds.untoldLine;
        var registered = OriginalIds.dataFixes;
        OriginalIds.untoldLine = lines::add;
        OriginalIds.onDataFixes(() -> fixes);
        try {
            OriginalIds.onLevelRead(root, Path.of("world", "level.dat"));
        } finally {
            OriginalIds.untoldLine = line;
            OriginalIds.onDataFixes(registered);
        }
        return lines;
    }

    @Test
    void theOriginalGamesWorldIsImportedAlsoAfterTheModernGameSavedIt() {
        try {
            var root = levelDat(1343, true);
            assertEquals(List.of(), read(root, true));
            assertEquals(OriginalIds.Origin.IMPORTED, OriginalIds.origin());
            var saved = levelDat(3955, false);
            OriginalIds.onLevelWrite(saved, Path.of("world", "level.dat"));
            read(saved, true);
            assertEquals(OriginalIds.Origin.IMPORTED, OriginalIds.origin());
        } finally {
            OriginalIds.onServerStopped();
        }
    }

    @Test
    void aWorldOfTodayWithoutTheMarkIsOurs() {
        try {
            assertEquals(List.of(), read(levelDat(3955, false), true));
            assertEquals(OriginalIds.Origin.OURS, OriginalIds.origin());
        } finally {
            OriginalIds.onServerStopped();
        }
    }

    @Test
    void aWorldThatCannotBeToldApartIsSaidOnceAndOnlyWithFixes() {
        try {
            for (CompoundTag root : List.of(levelDat(1343, false), levelDat(null, false))) {
                var lines = read(root, true);
                assertEquals(1, lines.size());
                assertTrue(lines.get(0).contains("no mod's data fix is run"));
                assertEquals(OriginalIds.Origin.UNTOLD, OriginalIds.origin());
                assertEquals(List.of(), read(root, false));
            }
        } finally {
            OriginalIds.onServerStopped();
        }
        assertEquals(OriginalIds.Origin.OURS, OriginalIds.origin());
    }
}
