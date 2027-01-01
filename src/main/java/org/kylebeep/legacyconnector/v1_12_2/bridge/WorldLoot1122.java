package org.kylebeep.legacyconnector.v1_12_2.bridge;

import com.google.gson.JsonParseException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_12_2.net.minecraft.world.storage.loot.LootTableList;
import legacyconnector.v1_12_2.net.minecraft.world.storage.loot.LootTableManager;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.ReloadableServerRegistries;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.level.storage.loot.LootTable;
import org.kylebeep.legacyconnector.v1_12_2.UnitIds1122;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The loot tables of the world itself. 1.12.2 looked for a table in the world's {@code data/loot_tables/<mod>/<name>.json} before it asked the jars
 * ({@code LootTableManager$Loader}), when the table was first wanted, and kept it until the tables were loaded again. Mods write there: LootTweaker puts the
 * tables its scripts make into that folder when the server starts. Forge posts no LootTableLoadEvent for such a table.
 */
public final class WorldLoot1122 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Loot1122");

    /** What was found for the tables of one load of the game's data: each load has a holder of its own. */
    private record Found(ReloadableServerRegistries.Holder of, Map<ResourceKey<LootTable>, Optional<LootTable>> tables) {}

    private static volatile Found found;
    private static volatile boolean active;

    private WorldLoot1122() {}

    /** There are mods of 1.12.2. */
    static void register() {
        active = true;
    }

    /** {@code LootTableManager.reloadLootTables}: the files are read again. */
    public static void forget() {
        found = null;
    }

    /** The world's own table, or null: the game's or a data pack's counts. */
    public static LootTable table(ResourceKey<LootTable> key) {
        if (!active) return null;
        MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        return server == null ? null : table(server.reloadableRegistries(), key);
    }

    /** The same for a question to {@code asked}, which may be a load that is not in use (yet). */
    public static LootTable table(ReloadableServerRegistries.Holder asked, ResourceKey<LootTable> key) {
        if (!active || key == null) return null;
        MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server == null || server.reloadableRegistries() != asked) return null;
        Found now = found;
        if (now == null || now.of != asked) found = now = new Found(asked, new ConcurrentHashMap<>());
        Optional<LootTable> known = now.tables.get(key);
        if (known == null) {
            known = Optional.ofNullable(read(server.getWorldPath(LevelResource.ROOT).resolve("data").resolve("loot_tables"), key));
            Optional<LootTable> other = now.tables.putIfAbsent(key, known);
            if (other != null) known = other;
        }
        return known.orElse(null);
    }

    private static LootTable read(Path folder, ResourceKey<LootTable> key) {
        var today = key.location();
        // the file has the name of 1.12.2: the mod's own for its id, the old one for a table of the game that was renamed
        var old = LootTableList.mcc$registeredName(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(UnitIds1122.ownName(today.toString())));
        if (old.getPath().indexOf('.') >= 0) return null; // 1.12.2 took no name with a period
        if (key != null) return null;
        Path file = folder.resolve(old.getNamespace()).resolve(old.getPath() + ".json");
        if (!Files.exists(file)) return null;
        if (!Files.isRegularFile(file)) {
            LOG.warn("Expected to find loot table {} at {} but it was a folder.", old, file);
            return LootTables1122.named(null, today);
        }
        try {
            var table = LootTableManager.GSON_INSTANCE.fromJson(Files.readString(file, StandardCharsets.UTF_8),
                    legacyconnector.v1_12_2.net.minecraft.world.storage.loot.LootTable.class);
            return LootTables1122.named(table == null ? null : table.mcc$modern(), today);
        } catch (IOException | IllegalArgumentException | JsonParseException | LinkageError e) {
            LOG.error("Couldn't load loot table {} from {}", old, file, e);
            return LootTables1122.named(null, today);
        }
    }
}
