package org.kylebeep.legacyconnector.core;

import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import org.slf4j.LoggerFactory;

/**
 * {@code minecraft:empty} is the one loot table the game registers itself, after the data packs' tables. A pack that ships a file of that name (a native mod's
 * data generator naming its output after {@code BuiltInLootTables.EMPTY}) was silently overridden by 1.21.1; NeoForge 21.1 added the missing throw, so the
 * file stops world creation. The file is left out, which is what the game did with it: its table was never the one in the registry.
 */
public final class ReservedLootTable {
    private ReservedLootTable() {}

    /** Takes the reserved table out of the parsed loot table files. */
    public static void drop(Map<ResourceLocation, ?> tables) {
        if (tables.remove(BuiltInLootTables.EMPTY.location()) != null) {
            LoggerFactory.getLogger("LegacyConnector/Loot").warn("A data pack has a loot table minecraft:empty (data/minecraft/loot_table/empty.json), which is the "
                    + "game's own; the file is ignored. NeoForge would refuse to load the world with it");
        }
    }
}
