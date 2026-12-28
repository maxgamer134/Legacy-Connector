package org.kylebeep.legacyconnector.v1_20_1.migrate;

import net.minecraft.resources.Identifier;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.LootPoolEntryContainer;
import org.kylebeep.legacyconnector.core.problems.LegacyProblems;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;

/**
 * A loot table after the loot-load event's handlers: an entry a handler put into a pool that is null (an entry a legacy constructor could not build, an
 * array grown past its filled length) fails 1.21.1's validation of every table, which stops the server's whole data pack load. The null entries are
 * dropped (they could not have dropped anything) and counted as a loss on the table.
 */
public final class LootNullEntries1201 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Loot");

    private LootNullEntries1201() {}

    /** Which mods' loot-load handlers added null entries, per table (filled by the legacy listener wrapper, LoadGuard1201). */
    private static final java.util.Map<Identifier, java.util.Set<String>> ADDERS = new java.util.concurrent.ConcurrentHashMap<>();

    /** Null entries in the table's pools now. */
    public static int nullCount(LootTable table) {
        if (table == null || table.pools == null) return 0;
        int n = 0;
        for (LootPool pool : table.pools) {
            if (pool == null || pool.entries == null) continue;
            for (Object o : pool.entries) if (o == null) n++;
        }
        return n;
    }

    /** A handler of {@code modId} left more null entries in {@code id} than it found. */
    public static void noteAdder(Identifier id, String modId) {
        if (id != null && modId != null) ADDERS.computeIfAbsent(id, k -> java.util.concurrent.ConcurrentHashMap.newKeySet()).add(modId);
    }

    private static boolean hasNull(List<?> list) {
        for (Object o : list) if (o == null) return true;
        return false;
    }

    public static LootTable dropNullEntries(Identifier id, LootTable table) {
        if (table == null || table.pools == null) return table;
        int dropped = 0;
        for (LootPool pool : table.pools) {
            // not contains(null): the immutable lists 1.21.1's codecs build (List.of) throw on a null argument
            if (pool == null || pool.entries == null || !hasNull(pool.entries)) continue;
            List<LootPoolEntryContainer> kept = new ArrayList<>(pool.entries.size());
            for (LootPoolEntryContainer entry : pool.entries) {
                if (entry != null) kept.add(entry);
                else dropped++;
            }
            pool.entries = kept;
        }
        if (dropped > 0 && id != null) {
            java.util.Set<String> adders = ADDERS.remove(id);
            String by = adders == null || adders.isEmpty() ? "a loot table load handler" : "the loot table load handler of " + String.join(", ", adders);
            LOG.warn("Loot table {}: {} pool entr{} added in code by {} {} null and {} dropped (1.21.1 would stop the data pack load on it)", id, dropped,
                    dropped == 1 ? "y" : "ies", by, dropped == 1 ? "was" : "were", dropped == 1 ? "is" : "are");
            String detail = dropped + " null pool entr" + (dropped == 1 ? "y" : "ies") + " added to loot table " + id + " by " + by + ", dropped";
            if (adders == null || adders.isEmpty()) LegacyProblems.record(LegacyProblems.Kind.DROPPED_DATA, id.getNamespace(), "loot_table/" + id, detail);
            else for (String mod : adders) LegacyProblems.record(LegacyProblems.Kind.DROPPED_DATA, mod, "loot_table/" + id, detail);
        }
        return table;
    }
}
