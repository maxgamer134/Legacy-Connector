package org.kylebeep.legacyconnector.v1_12_2.dimension;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Worlds of older versions of the layer: of the dimensions a mod registers while the server runs (RFTools dimensions, Galacticraft's stations), the
 * first one asked for got the plain name of its type ({@code rftoolsdim:rftools_dimension}) and the next ones other names, so which dimension a
 * folder belonged to depended on the order they were asked for in. They are all named by their id now ({@code rftoolsdim:rftools_dimension_7},
 * {@link Dimensions1122#id}). A dimension the mod registers from its saved data when the world starts, and that has no folder of its own yet, takes
 * over the folder with the plain name: it is moved, and a file in it keeps the old key, which stays an alias (players saved in there).
 */
final class FormerKeys1122 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Dimensions");
    static final String MARKER = "legacyconnector-former-key.txt";
    /** A dimension registered in the first ticks of a server comes from the mod's saved data; a later one is new and never takes an old folder. */
    private static final int STARTUP_TICKS = 100;

    /** A dimension with its key and the plain names older versions may have given it, in their order. */
    record Entry(int id, Identifier key, List<Identifier> plain) {}

    /** The dimensions made while a server runs, once their key is decided. */
    private static final Map<Integer, Entry> ENTRIES = new ConcurrentHashMap<>();
    /** Dimensions of the world's saved data whose folder was not looked for yet. */
    private static final TreeSet<Integer> PENDING = new TreeSet<>();
    private static final Map<Integer, Identifier> FORMER = new ConcurrentHashMap<>();

    static {
        org.kylebeep.legacyconnector.core.WorldStateReset.onServerStopped(() -> {
            synchronized (PENDING) {
                PENDING.clear();
            }
            FORMER.clear();
        });
    }

    private FormerKeys1122() {}

    /** A mod registers a dimension while a world runs (or registers one again that it kept from the last world). */
    static void registered(int id) {
        MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server == null || server.getTickCount() >= STARTUP_TICKS) return;
        synchronized (PENDING) {
            PENDING.add(id);
        }
    }

    /** The key of such a dimension was decided. */
    static void decided(Entry entry) {
        ENTRIES.put(entry.id(), entry);
    }

    /** The key dimension {@code id} had in this world before, or null. */
    static Identifier of(int id) {
        resolve();
        return FORMER.get(id);
    }

    /** The dimension that had {@code key} in this world before, or null. */
    static Integer idOf(Identifier key) {
        resolve();
        if (FORMER.isEmpty()) return null;
        for (var e : FORMER.entrySet()) if (e.getValue().equals(key)) return e.getKey();
        return null;
    }

    private static void resolve() {
        synchronized (PENDING) {
            if (PENDING.isEmpty()) return;
            MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
            if (server == null) return;
            List<Entry> entries = new java.util.ArrayList<>();
            for (int id : List.copyOf(PENDING)) {
                Dimensions1122.id(id);
                Entry entry = ENTRIES.get(id);
                if (entry != null) entries.add(entry);
            }
            PENDING.clear();
            FORMER.putAll(adopt(server.getWorldPath(LevelResource.ROOT), entries, Dimensions1122::decidedKey));
        }
    }

    static Path folder(Path world, Identifier key) {
        return world.resolve("dimensions").resolve(key.getNamespace()).resolve(key.getPath());
    }

    /**
     * Gives the folders with plain names to the dimensions without a folder, by ascending id (the order older versions named them in after a
     * restart). {@code taken}: the key of a dimension that exists (registered while the game loaded), whose folder is its own.
     */
    static Map<Integer, Identifier> adopt(Path world, Collection<Entry> entries, Predicate<Identifier> taken) {
        Map<Integer, Identifier> out = new HashMap<>();
        List<Entry> ascending = entries.stream().sorted(java.util.Comparator.comparingInt(Entry::id)).toList();
        for (Entry e : ascending) {
            Path own = folder(world, e.key());
            if (Files.isDirectory(own)) {
                try {
                    Path marker = own.resolve(MARKER);
                    Identifier former = Files.isRegularFile(marker) ? Identifier.tryParse(Files.readString(marker, StandardCharsets.UTF_8).trim()) : null;
                    if (former != null) out.put(e.id(), former);
                } catch (IOException ex) {
                    LOG.warn("The former key of dimension {} could not be read: {}", e.key(), ex.toString());
                }
                continue;
            }
            // (the folder of the numbered key, legacyconnector:dim_<id>, is still used in place: DimensionStorageFolderMixin)
            if (Files.isDirectory(folder(world, Identifier.fromNamespaceAndPath("legacyconnector", "dim_" + e.id())))) continue;
            for (Identifier plain : e.plain()) {
                Path old = folder(world, plain);
                if (plain.equals(e.key()) || taken.test(plain) || !Files.isDirectory(old)) continue;
                try {
                    Files.writeString(old.resolve(MARKER), plain + "\n", StandardCharsets.UTF_8);
                    Files.move(old, own);
                    out.put(e.id(), plain);
                    LOG.info("Dimension {} takes over the folder of its older key {}", e.key(), plain);
                } catch (IOException ex) {
                    LOG.error("Dimension {} could not take over the folder of its older key {} ({}): it would start empty. Stop the server and rename {} to {}",
                            e.key(), plain, ex, old, own);
                }
                break;
            }
        }
        return out;
    }
}
