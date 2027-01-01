package org.kylebeep.legacyconnector.core;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * What the old versions kept in {@code level.dat} for mods and the modern game does not: game rules mods add ({@code Data.GameRules}), 1.12.2's tag for each
 * dimension ({@code Data.DimensionData}), the dimension numbers ever used ({@code DimensionData} in Forge's own compound), the numbers old mods know modern dimensions by, and the compound of each coremod that is a
 * {@code WorldAccessContainer} (beside {@code Data}, under its mod id). All but the last are written under {@link #KEY}, the last where Forge had it. A world
 * last saved by the old version itself is read from Forge's places.
 */
public final class WorldNotes {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/WorldNotes");
    static final String KEY = "legacyconnector_world";
    static final String RULES = "GameRules", DIMENSIONS = "DimensionData";
    private static final String USED = "UsedDimensions", MODERN = "ModernDimensions";

    /** The version under which the numbers of 1.13 to 1.15 mods are kept; those had names for dimensions beside. */
    public static final String NUMBERED = "1.15.2";

    /** A version's part in the reading and writing of a world. */
    public interface Lane {
        /** Whether mods this lane is for are installed. */
        default boolean installed(String version) {
            return WorldNotes.installed.test(version);
        }

        /** The dimension numbers used so far in the world that opens; null when it does not say (a new world). */
        default void usedDimensions(int[] ids) {}

        default int[] usedDimensions() {
            return new int[0];
        }

        /** The numbers modern dimensions have for its mods in the world that opens, by dimension key; empty when it does not say. */
        default void modernDimensions(Map<String, Integer> numbers) {}

        default Map<String, Integer> modernDimensions() {
            return Map.of();
        }

        /** Whether its numbers are asked for, and so kept, in a game without mods of its version too. */
        default boolean numbersAskedByAnybody() {
            return false;
        }

        /** The numbers a joining client is told: the running server's modern dimensions, by dimension key. */
        default Map<String, Integer> sentDimensions() {
            return Map.of();
        }

        /** On a client: what the server it joins sent. It counts until the client leaves. */
        default void serversDimensions(Map<String, Integer> numbers) {}

        /** Before the first level is made; {@code file}: all of {@code level.dat}, as it was read. */
        default void read(CompoundTag file, Path world) {}

        /** What its coremods want beside {@code Data} in {@code level.dat}, by mod id. */
        default Map<String, CompoundTag> write() {
            return Map.of();
        }

        /** The world is closed. */
        default void clear() {}
    }

    /** Whether mods of a version are installed (replaced by tests). */
    static java.util.function.Predicate<String> installed = LegacyMods::hasFamily;

    private static final Map<String, Lane> LANES = new TreeMap<>();
    /** The versions that gave a modern dimension a number in this session. */
    private static final java.util.Set<String> GAVE = java.util.concurrent.ConcurrentHashMap.newKeySet();
    /** Live: the game rules and dimension tags mods hold are these. */
    private static CompoundTag notes = new CompoundTag();
    /** All that was read, until the server starts. */
    private static CompoundTag file;
    private static Path open;
    /** What was written last. */
    private static CompoundTag written;

    private WorldNotes() {}

    public static synchronized void lane(String version, Lane lane) {
        LANES.put(version, lane);
    }

    /**
     * A number made for a modern dimension is the world's from then on, whoever asked: also where no mod of that version is installed by itself (a library
     * that a modern mod stands in for does not count as one). Without this the world forgot it, and the next dimension added moved all behind it. Takes no lock.
     */
    public static void gaveNumber(String version) {
        GAVE.add(version);
    }

    public static synchronized void clear() {
        notes = new CompoundTag();
        file = null;
        open = null;
        written = null;
        LANES.values().forEach(Lane::clear);
    }

    private static Map<String, Lane> lanes() {
        Map<String, Lane> out = new TreeMap<>(LANES);
        out.entrySet().removeIf(lane -> !lane.getValue().installed(lane.getKey()));
        return out;
    }

    public static synchronized void onLevelRead(CompoundTag root, Path world) {
        clear();
        open = world;
        file = root;
        try {
            if (root.contains(KEY, Tag.TAG_COMPOUND)) {
                notes = root.getCompound(KEY).copy();
                written = notes.copy();
                return;
            }
            CompoundTag data = root.getCompound("Data");
            for (String kind : new String[] {RULES, DIMENSIONS}) if (data.contains(kind, Tag.TAG_COMPOUND)) notes.put(kind, data.getCompound(kind).copy());
            CompoundTag rules = notes.getCompound(RULES);
            net.minecraft.world.level.GameRules.visitGameRuleTypes(new net.minecraft.world.level.GameRules.GameRuleTypeVisitor() {
                @Override
                public <T extends net.minecraft.world.level.GameRules.Value<T>> void visit(net.minecraft.world.level.GameRules.Key<T> key,
                        net.minecraft.world.level.GameRules.Type<T> type) {
                    rules.remove(key.getId()); // the game keeps its own
                }
            });
            int[] used = null;
            for (String forge : new String[] {"forge", "Forge"}) { // its mod id: 1.12.2's, 1.7.10's
                if (used == null) used = forgeDimensions(root.getCompound(forge).getCompound("DimensionData"));
            }
            if (used != null) for (String version : lanes().keySet()) used().putIntArray(version, used);
            CompoundTag numbers = forgeNumbers(root.getCompound("forge").getCompound("dims"));
            if (!numbers.isEmpty()) child(notes, MODERN).put(NUMBERED, numbers); // kept also while no mod of that version is installed
        } catch (RuntimeException e) {
            LOG.error("The data of old mods in level.dat could not be read", e);
        }
    }

    /**
     * The numbers of mods' dimensions by name, as Forge 28 and 31 (1.14.4, 1.15.2) wrote them: {@code entries} of {@code {id, name, type, ...}}, where
     * {@code id} is the number in the registry, one more than {@code DimensionType.getId()}. Those of missing mods are in it too.
     */
    static CompoundTag forgeNumbers(CompoundTag dims) {
        CompoundTag out = new CompoundTag();
        java.util.Set<Integer> taken = new java.util.HashSet<>();
        for (Tag each : dims.getList("entries", Tag.TAG_COMPOUND)) {
            CompoundTag entry = (CompoundTag) each;
            var name = net.minecraft.resources.ResourceLocation.tryParse(entry.getString("name"));
            int number = entry.getInt("id") - 1;
            if (name == null || number < 2 || out.contains(name.toString()) || !taken.add(number)) continue; // below 2 are the game's own three
            out.putInt(name.toString(), number);
        }
        return out;
    }

    /** The same out of a {@code level.dat} of the original game as it was read; empty for any other. */
    public static Map<String, Integer> originalDimensions(CompoundTag root) {
        return numbers(forgeNumbers(root.getCompound("forge").getCompound("dims")));
    }

    /** The numbers saved with the open world for a version's mods, by dimension key; empty when it does not say. */
    public static synchronized Map<String, Integer> savedDimensions(String version) {
        return numbers(notes.getCompound(MODERN).getCompound(version));
    }

    /** Forge wrote a list since 1.12.2 and a bit for each number before. */
    static int[] forgeDimensions(CompoundTag tag) {
        if (!tag.contains("UsedIDs") && !tag.contains("DimensionArray")) return null;
        var ids = java.util.stream.IntStream.builder();
        for (int id : tag.getIntArray("UsedIDs")) ids.add(id);
        int[] words = tag.getIntArray("DimensionArray");
        for (int i = 0; i < words.length; i++) for (int j = 0; j < 32; j++) if ((words[i] & 1 << j) != 0) ids.add(i * 32 + j);
        return ids.build().distinct().sorted().toArray();
    }

    private static CompoundTag used() {
        return child(notes, USED);
    }

    private static CompoundTag child(CompoundTag in, String key) {
        if (!in.contains(key, Tag.TAG_COMPOUND)) in.put(key, new CompoundTag());
        return in.getCompound(key);
    }

    private static Map<String, Integer> numbers(CompoundTag tag) {
        Map<String, Integer> out = new TreeMap<>();
        for (String key : tag.getAllKeys()) if (tag.contains(key, Tag.TAG_INT)) out.put(key, tag.getInt(key));
        return out;
    }

    /** What a joining client is sent, by version: the numbers of the running server's modern dimensions. */
    public static CompoundTag dimensionsToSend() {
        Map<String, Lane> lanes;
        synchronized (WorldNotes.class) {
            lanes = lanes();
        }
        CompoundTag out = new CompoundTag();
        lanes.forEach((version, lane) -> {
            try {
                CompoundTag numbers = new CompoundTag();
                lane.sentDimensions().forEach(numbers::putInt);
                if (!numbers.isEmpty()) out.put(version, numbers);
            } catch (RuntimeException | LinkageError e) {
                LOG.error("The dimension numbers of {} mods could not be sent to a joining client", version, e);
            }
        });
        return out;
    }

    public static void onServersDimensions(CompoundTag sent) {
        Map<String, Lane> lanes;
        synchronized (WorldNotes.class) {
            lanes = lanes();
        }
        lanes.forEach((version, lane) -> lane.serversDimensions(numbers(sent.getCompound(version))));
    }

    /** The server is about to make its levels. */
    public static void onServerStarting() {
        CompoundTag root;
        Path world;
        Map<String, Lane> lanes;
        Map<String, int[]> used = new HashMap<>();
        Map<String, Map<String, Integer>> modern = new HashMap<>(), remembered = new TreeMap<>();
        synchronized (WorldNotes.class) {
            root = file;
            file = null;
            world = open;
            lanes = lanes();
            for (String version : lanes.keySet()) {
                CompoundTag all = notes.getCompound(USED);
                if (all.contains(version, Tag.TAG_INT_ARRAY)) used.put(version, all.getIntArray(version));
                modern.put(version, numbers(notes.getCompound(MODERN).getCompound(version)));
            }
            for (var lane : LANES.entrySet()) { // the numbers are there though none of its mods is: somebody asked for them
                String version = lane.getKey();
                var numbers = numbers(notes.getCompound(MODERN).getCompound(version));
                if (lanes.containsKey(version) || !lane.getValue().numbersAskedByAnybody() || numbers.isEmpty()) continue;
                CompoundTag all = notes.getCompound(USED);
                if (all.contains(version, Tag.TAG_INT_ARRAY)) used.put(version, all.getIntArray(version));
                remembered.put(version, numbers);
            }
        }
        remembered.forEach((version, numbers) -> {
            try {
                LANES.get(version).usedDimensions(used.get(version));
                LANES.get(version).modernDimensions(numbers);
            } catch (RuntimeException | LinkageError e) {
                LOG.error("The dimension numbers of {} mods could not be read from level.dat", version, e);
            }
        });
        lanes.forEach((version, lane) -> {
            try {
                lane.usedDimensions(used.get(version));
                lane.modernDimensions(modern.get(version));
                if (root != null) lane.read(root, world);
            } catch (RuntimeException | LinkageError e) {
                LOG.error("The data of {} mods in level.dat could not be given to them", version, e);
            }
        });
    }

    /** {@code running}: a server is; the game also writes the file of a world it has just created, or read, and not started. */
    public static void onLevelWrite(CompoundTag root, Path world, boolean running) {
        Map<String, Lane> lanes;
        synchronized (WorldNotes.class) {
            // a world that was read, never started and deleted since: this is a new one of the same name
            if (!running && world.equals(open) && !there.test(world)) clear();
            if (!world.equals(open)) {
                if (!running) clear(); // another world, not read: a new one
                else if (open != null) return;
                open = world;
            }
            lanes = lanes();
        }
        if (running) for (String version : GAVE) {
            Lane lane = lanes.containsKey(version) ? null : LANES.get(version);
            if (lane == null || !lane.numbersAskedByAnybody()) continue;
            try {
                CompoundTag numbers = new CompoundTag();
                lane.modernDimensions().forEach(numbers::putInt);
                synchronized (WorldNotes.class) {
                    if (!numbers.isEmpty()) child(notes, MODERN).put(version, numbers);
                }
            } catch (RuntimeException | LinkageError e) {
                LOG.error("The dimension numbers of {} mods for level.dat could not be written", version, e);
            }
        }
        if (running) lanes.forEach((version, lane) -> {
            try {
                int[] ids = lane.usedDimensions();
                CompoundTag numbers = new CompoundTag();
                lane.modernDimensions().forEach(numbers::putInt);
                synchronized (WorldNotes.class) {
                    if (ids.length > 0) used().putIntArray(version, ids);
                    if (numbers.isEmpty()) child(notes, MODERN).remove(version);
                    else child(notes, MODERN).put(version, numbers);
                }
                lane.write().forEach((mod, tag) -> {
                    if (root.contains(mod)) LOG.error("The data of the coremod {} is not saved: level.dat has something else of that name", mod);
                    else root.put(mod, tag);
                });
            } catch (RuntimeException | LinkageError e) {
                LOG.error("The data of {} mods for level.dat could not be written", version, e);
            }
        });
        else if (file != null) for (String key : file.getAllKeys()) if (container(key) && !root.contains(key)) root.put(key, file.get(key));
        synchronized (WorldNotes.class) {
            for (int i = 0; i < 3; i++) {
                try {
                    written = snapshot();
                    break;
                } catch (RuntimeException e) { // mods hold these tags and may change them on another thread; the file is written in any case
                    LOG.error("The data of old mods for level.dat could not be copied{}", i < 2 ? ", trying again" : written == null ? "" : ", what was saved last stays", e);
                }
            }
            if (written != null && !written.isEmpty()) root.put(KEY, written.copy());
        }
    }

    private static CompoundTag snapshot() {
        CompoundTag out = notes.copy();
        CompoundTag dimensions = out.getCompound(DIMENSIONS);
        for (String id : java.util.List.copyOf(dimensions.getAllKeys())) if (dimensions.getCompound(id).isEmpty()) dimensions.remove(id); // as 1.12.2
        for (String key : java.util.List.copyOf(out.getAllKeys())) if (out.getCompound(key).isEmpty()) out.remove(key);
        return out;
    }

    /** Whether the folder has a world; the game falls back on the older file (replaced by tests). */
    static java.util.function.Predicate<Path> there = world -> java.nio.file.Files.exists(world.resolve("level.dat")) || java.nio.file.Files.exists(world.resolve("level.dat_old"));

    /** Whether a compound beside {@code Data} may be a coremod's; the game's, the loader's and this mod's are written by their owners. */
    private static boolean container(String key) {
        return !key.equals("Data") && !key.equalsIgnoreCase("fml") && !key.equalsIgnoreCase("forge") && !key.equalsIgnoreCase("neoforge")
                && !key.toLowerCase(java.util.Locale.ROOT).startsWith("legacyconnector");
    }

    // ------------------------------------------------------------------ game rules

    /** The rules of mods that were saved with the world. */
    public static synchronized Map<String, String> rules() {
        CompoundTag saved = notes.getCompound(RULES);
        Map<String, String> out = new TreeMap<>();
        for (String name : saved.getAllKeys()) if (saved.contains(name, Tag.TAG_STRING)) out.put(name, saved.getString(name));
        return out;
    }

    public static synchronized void rule(String name, String value) {
        if (name != null && value != null) child(notes, RULES).putString(name, value);
    }

    // ------------------------------------------------------------------ dimension data

    /** A copy of every dimension's tag, under its id. */
    public static synchronized CompoundTag dimensions() {
        return notes.getCompound(DIMENSIONS).copy();
    }

    /** The live tag of a dimension, or null. */
    public static synchronized CompoundTag dimension(int id) {
        CompoundTag all = notes.getCompound(DIMENSIONS);
        String key = Integer.toString(id);
        return all.contains(key, Tag.TAG_COMPOUND) ? all.getCompound(key) : null;
    }

    public static synchronized void dimension(int id, CompoundTag tag) {
        if (tag == null) child(notes, DIMENSIONS).remove(Integer.toString(id));
        else child(notes, DIMENSIONS).put(Integer.toString(id), tag);
    }
}
