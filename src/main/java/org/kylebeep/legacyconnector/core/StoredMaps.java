package org.kylebeep.legacyconnector.core;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import net.minecraft.world.level.storage.DimensionDataStorage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Up to 1.12.2 the world had one store for the data of maps: {@code map_<number>}. A mod that made a map put its data there and gave out the game's map
 * item with that number; a mod that asked for a name got the game's map. Here the game keeps its maps itself and the mods' data lies in files of the layer
 * ({@link LayerSavedData}, {@code legacy_map_<number>}). This class makes them one again:
 *
 * <ul>
 * <li>The game asks for a number it has no map for ({@link #find}): the data a mod stored becomes the game's map, and the mod's object shows that map from
 * then on. Only then: the map of a mod's own item is not the game's business and stays as it is.</li>
 * <li>A mod asks for a number the game has a map for: the version's {@code MapStorage} answers an object that shows it.</li>
 * </ul>
 *
 * <p>Which numbers are one map is kept with the world ({@link #shared}), since both files are there after a save: the game's has the picture of today,
 * the mod's what the mod adds to it. Without that note two files of one number are two maps. Builds that counted the mods' maps apart left such worlds;
 * {@link #copies} deals with them.</p>
 */
public final class StoredMaps extends SavedData {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/SavedData");
    static final String FILE = "legacyconnector_maps";
    private static final String NEW = "1.12.2", OLD = "1.7.10";
    private static final List<String> VERSIONS = List.of(NEW, OLD);

    /** {@code <version>:<number>} of the maps that are the game's and a mod's. */
    private final Set<String> shared = new TreeSet<>();
    /** {@code <version>:<number>} of a mod's map whose number one of the game's has, and the number of its copy. */
    private final Map<String, Integer> copies = new TreeMap<>();

    private static StoredMaps of(DimensionDataStorage storage) {
        synchronized (storage) {
            return SavedDataFiles.open(storage, new Factory<>(StoredMaps::new, StoredMaps::read, null), FILE);
        }
    }

    private static StoredMaps read(CompoundTag tag, HolderLookup.Provider registries) {
        StoredMaps maps = new StoredMaps();
        for (Tag t : tag.getList("shared", Tag.TAG_STRING)) maps.shared.add(t.getAsString());
        CompoundTag copies = tag.getCompound("copies");
        for (String key : copies.getAllKeys()) maps.copies.put(key, copies.getInt(key));
        return maps;
    }

    @Override
    public synchronized CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag all = new ListTag();
        for (String key : shared) all.add(StringTag.valueOf(key));
        tag.put("shared", all);
        CompoundTag numbers = new CompoundTag();
        copies.forEach(numbers::putInt);
        tag.put("copies", numbers);
        return tag;
    }

    /** The number in {@code map_<number>}, or -1 for any other name. */
    public static int number(String name) {
        if (name == null || !name.startsWith("map_") || name.length() > 14 || name.length() == 4) return -1;
        long n = 0;
        for (int i = 4; i < name.length(); i++) {
            char c = name.charAt(i);
            if (c < '0' || c > '9' || c == '0' && i == 4 && name.length() > 5) return -1;
            n = n * 10 + c - '0';
        }
        return n > Integer.MAX_VALUE ? -1 : (int) n;
    }

    /** Whether the mod's data of that version and the game's map of that number are one map. */
    public static boolean shared(DimensionDataStorage storage, String version, int number) {
        StoredMaps maps = of(storage);
        synchronized (maps) {
            return maps.shared.contains(version + ":" + number);
        }
    }

    public static void share(DimensionDataStorage storage, String version, int number) {
        StoredMaps maps = of(storage);
        synchronized (maps) {
            if (maps.shared.add(version + ":" + number)) maps.setDirty();
        }
    }

    /** The game's own map of a name, or null. */
    public static MapItemSavedData game(DimensionDataStorage storage, String name) {
        synchronized (storage) {
            MapItemSavedData own = storage.get(MapItemSavedData.factory(), name);
            if (own != null) return own;
        }
        return original(storage, name);
    }

    /** What the original game wrote of a map. Anything else in such a file is a mod's. */
    private static final Set<String> KEYS = Set.of("dimension", "xCenter", "zCenter", "scale", "width", "height", "colors", "trackingPosition", "unlimitedTracking");

    /**
     * A map in the file the original game wrote, or null. The game fails on these files: its data fixer puts their data one level deeper, where the map is not
     * looked for. What a mod's class added to the map is kept beside it, for the game writes the file anew.
     */
    private static MapItemSavedData original(DimensionDataStorage storage, String name) {
        if (number(name) < 0) return null;
        CompoundTag tag = SavedDataFiles.originalData(storage, name);
        if (tag == null || !isMap(tag)) return null;
        // 1.8 was the first to write how a map follows its players; the numbers of mods' dimensions are the version's
        MapItemSavedData made = tag.contains("trackingPosition") ? legacyconnector.v1_12_2.net.minecraft.world.storage.MapData.mcc$made(name, tag)
                : legacyconnector.v1_7_10.net.minecraft.world.storage.MapData.mcc$made(name, tag);
        try {
            if (!KEYS.containsAll(tag.getAllKeys())) SavedDataFiles.keepOriginalMap(storage, name);
        } catch (java.io.IOException | IllegalAccessException e) {
            LOG.error("Could not keep what a mod added to map {} of the original world: the map is left as it is", name, e);
            return null;
        }
        synchronized (storage) {
            MapItemSavedData meanwhile = storage.get(MapItemSavedData.factory(), name);
            if (meanwhile != null) return meanwhile; // another thread asked too
            set(storage, name, made);
        }
        return made;
    }

    /** Makes {@code map} the game's of that name. */
    public static void set(DimensionDataStorage storage, String name, MapItemSavedData map) {
        synchronized (storage) {
            storage.set(name, map);
        }
        map.setDirty();
    }

    /** Whether stored data is a map's: a mod may keep anything under any name. */
    public static boolean isMap(CompoundTag tag) {
        return tag.contains("colors", Tag.TAG_BYTE_ARRAY) && tag.contains("xCenter", Tag.TAG_ANY_NUMERIC);
    }

    /** The game has no map of that number: the one a mod stored, which is the game's from now on, or null. */
    public static MapItemSavedData find(DimensionDataStorage storage, int number) {
        if (number < 0) return null;
        String name = "map_" + number;
        MapItemSavedData found = game(storage, name);
        if (found != null) return found;
        for (String version : VERSIONS) {
            if (!LayerSavedData.installed.test(version)) continue;
            if (found != null) {
                copy(storage, version, number); // the other version's mods have a map of that number too
                continue;
            }
            found = version.equals(NEW) ? legacyconnector.v1_12_2.net.minecraft.world.storage.MapStorage.mcc$view(storage).mcc$gameMap(name)
                    : legacyconnector.v1_7_10.net.minecraft.world.World.mcc$storage(storage).mcc$gameMap(name);
            if (found == null) continue;
            synchronized (storage) {
                MapItemSavedData meanwhile = game(storage, name);
                if (meanwhile != null) return meanwhile; // another thread asked too
                set(storage, name, found);
            }
            share(storage, version, number);
        }
        return found;
    }

    /** A mod stores a new map under a number the game has a map for. The mod's takes the number, as in the original; the game's is kept under a free one. */
    public static void keepOther(DimensionDataStorage storage, String name, MapItemSavedData game) {
        int free = MapNumbers.next(storage, -1);
        set(storage, "map_" + free, game);
        LOG.warn("An old mod stored a map of its own as {}: the map that had this number is number {} now", name, free);
    }

    /** Gives a mod's stored map, whose number another map has, a copy under a free number, once. The mod goes on finding its own under its number. */
    private static void copy(DimensionDataStorage storage, String version, int number) {
        String key = version + ":" + number;
        StoredMaps maps = of(storage);
        synchronized (maps) {
            if (maps.shared.contains(key) || maps.copies.containsKey(key)) return;
        }
        String name = "map_" + number;
        CompoundTag tag = LayerSavedData.peek(storage, SavedDataFiles.file(storage, name), version);
        if (tag == null || !isMap(tag)) return;
        MapItemSavedData made = version.equals(NEW) ? legacyconnector.v1_12_2.net.minecraft.world.storage.MapData.mcc$made(name, tag)
                : legacyconnector.v1_7_10.net.minecraft.world.storage.MapData.mcc$made(name, tag);
        int free = MapNumbers.next(storage, -1);
        set(storage, "map_" + free, made);
        synchronized (maps) {
            maps.copies.put(key, free);
            maps.setDirty();
        }
        LOG.warn("Map {} of a {} mod and another map have the same number. Map items show the other one; the mod's is also map {} now", number, version, free);
    }

    /**
     * Before anything in the world asks for a map: the game's counter passes every number that is taken. {@code storage} is the overworld's. In a world of the
     * original game each installed version's counters are written at once, for the game replaces the file they were in: builds that do not know the copy of
     * that file ({@link SavedDataFiles#keepOriginalCounts}) would give the numbers of backpacks and the like out a second time.
     */
    public static void prepare(DimensionDataStorage storage) {
        try {
            Path folder = SavedDataFiles.folder(storage);
            if (folder == null || !Files.isDirectory(folder)) return;
            SavedDataFiles.keepOriginalCounts(folder);
            Map<String, Integer> original = SavedDataFiles.originalCounts(storage);
            int most = original.getOrDefault(MapNumbers.KEY, -1);
            String file = SavedDataFiles.file(storage, "idcounts");
            for (String version : VERSIONS) {
                if (!LayerSavedData.installed.test(version)) continue;
                if (!original.isEmpty() && !LayerSavedData.has(storage, file, version)) {
                    if (version.equals(NEW)) legacyconnector.v1_12_2.net.minecraft.world.storage.MapStorage.mcc$view(storage).mcc$countOn();
                    else legacyconnector.v1_7_10.net.minecraft.world.World.mcc$storage(storage).mcc$countOn();
                }
                CompoundTag counts = LayerSavedData.peek(storage, file, version);
                if (counts != null && counts.contains(MapNumbers.KEY, Tag.TAG_ANY_NUMERIC)) most = Math.max(most, counts.getInt(MapNumbers.KEY));
            }
            TreeSet<Integer> game = new TreeSet<>(), mods = new TreeSet<>();
            numbers(folder, game, mods);
            if (!game.isEmpty()) most = Math.max(most, game.last());
            if (!mods.isEmpty()) most = Math.max(most, mods.last());
            MapNumbers.pass(storage, most);
        } catch (Exception | LinkageError e) {
            LOG.error("Could not look for the maps of old mods", e);
        }
    }

    /** The numbers of the maps that have a file, the game's and the mods'. */
    private static void numbers(Path folder, Set<Integer> game, Set<Integer> mods) throws java.io.IOException {
        try (var files = Files.newDirectoryStream(folder, "*map_*.dat")) {
            for (Path file : files) {
                String n = file.getFileName().toString(), name = n.substring(0, n.length() - 4);
                boolean own = name.startsWith("legacy_");
                int number = number(own ? name.substring("legacy_".length()) : name);
                if (number >= 0) (own ? mods : game).add(number);
            }
        }
    }

    /**
     * The mods' maps of earlier builds that have the number of one of the game's get a copy a map item can show. Only once the server has all its levels: a map
     * knows its dimension by the mods' number, and which level that is, is not known before the level is there. {@code storage} is the overworld's.
     */
    public static void copies(DimensionDataStorage storage) {
        try {
            Path folder = SavedDataFiles.folder(storage);
            if (folder == null || !Files.isDirectory(folder)) return;
            Set<Integer> game = new TreeSet<>(), mods = new TreeSet<>();
            numbers(folder, game, mods);
            mods.retainAll(game);
            if (mods.isEmpty()) return;
            // a world of a build that did not remember them: today's dimensions get their numbers now, as when a mod asks for one
            if (LayerSavedData.installed.test(NEW)) legacyconnector.v1_12_2.net.minecraftforge.common.DimensionManager.mcc$modernNumbers();
            for (int number : mods) {
                for (String version : VERSIONS) if (LayerSavedData.installed.test(version)) copy(storage, version, number);
            }
        } catch (Exception | LinkageError e) {
            LOG.error("Could not copy the maps of old mods", e);
        }
    }

    /**
     * A mod marked its map as changed: what it painted since the last time is sent to those who hold the map. {@code colors} is the mod's array, which takes
     * the place of the map's when the mod made a new one; {@code told} is what this answered last time, null at first.
     */
    public static byte[] tell(MapItemSavedData map, byte[] colors, byte[] told) {
        if (colors != null && colors.length == map.colors.length) map.colors = colors;
        byte[] now = map.colors;
        map.setDirty();
        if (told == null) {
            map.setColorsDirty(0, 0);
            map.setColorsDirty(127, 127);
            return now.clone();
        }
        int first = Arrays.mismatch(told, now);
        if (first < 0) return told;
        int last = now.length - 1, left = 127, right = 0;
        while (told[last] == now[last]) last--;
        for (int i = first; i <= last; i++) {
            if (told[i] == now[i]) continue;
            left = Math.min(left, i & 127);
            right = Math.max(right, i & 127);
        }
        map.setColorsDirty(left, first >> 7);
        map.setColorsDirty(right, last >> 7);
        System.arraycopy(now, 0, told, 0, now.length);
        return told;
    }
}
