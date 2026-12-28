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
 * dimension ({@code Data.DimensionData}), the dimension numbers ever used ({@code DimensionData} in Forge's own compound) and the compound of each coremod that is a
 * {@code WorldAccessContainer} (beside {@code Data}, under its mod id). The first three are written under {@link #KEY}, the last where Forge had it. A world
 * last saved by the old version itself is read from Forge's places.
 */
public final class WorldNotes {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/WorldNotes");
    static final String KEY = "legacyconnector_world";
    private static final String RULES = "GameRules", DIMENSIONS = "DimensionData", USED = "UsedDimensions";

    /** A version's part in the reading and writing of a world. */
    public interface Lane {
        /** The dimension numbers used so far in the world that opens; null when it does not say (a new world). */
        default void usedDimensions(int[] ids) {}

        default int[] usedDimensions() {
            return new int[0];
        }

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

    public static synchronized void clear() {
        notes = new CompoundTag();
        file = null;
        open = null;
        written = null;
        LANES.values().forEach(Lane::clear);
    }

    private static Map<String, Lane> lanes() {
        Map<String, Lane> out = new TreeMap<>(LANES);
        out.keySet().removeIf(version -> !installed.test(version));
        return out;
    }

    public static synchronized void onLevelRead(CompoundTag root, Path world) {
        clear();
        open = world;
        file = root;
        try {
            if (org.kylebeep.legacyconnector.core.OldNbt.contains(root, KEY, Tag.TAG_COMPOUND)) {
                notes = root.getCompoundOrEmpty(KEY).copy();
                written = notes.copy();
                return;
            }
            CompoundTag data = root.getCompoundOrEmpty("Data");
            for (String kind : new String[] {RULES, DIMENSIONS}) if (org.kylebeep.legacyconnector.core.OldNbt.contains(data, kind, Tag.TAG_COMPOUND)) notes.put(kind, data.getCompoundOrEmpty(kind).copy());
            CompoundTag rules = notes.getCompoundOrEmpty(RULES);
            net.minecraft.world.level.gamerules.GameRules.visitGameRuleTypes(new net.minecraft.world.level.gamerules.GameRules.GameRuleTypeVisitor() {
                @Override
                public <T extends net.minecraft.world.level.gamerules.GameRules.Value<T>> void visit(net.minecraft.world.level.gamerules.GameRules.Key<T> key,
                        net.minecraft.world.level.gamerules.GameRules.Type<T> type) {
                    rules.remove(key.getId()); // the game keeps its own
                }
            });
            int[] used = null;
            for (String forge : new String[] {"forge", "Forge"}) { // its mod id: 1.12.2's, 1.7.10's
                if (used == null) used = forgeDimensions(root.getCompoundOrEmpty(forge).getCompoundOrEmpty("DimensionData"));
            }
            if (used != null) for (String version : lanes().keySet()) used().putIntArray(version, used);
        } catch (RuntimeException e) {
            LOG.error("The data of old mods in level.dat could not be read", e);
        }
    }

    /** Forge wrote a list since 1.12.2 and a bit for each number before. */
    static int[] forgeDimensions(CompoundTag tag) {
        if (!tag.contains("UsedIDs") && !tag.contains("DimensionArray")) return null;
        var ids = java.util.stream.IntStream.builder();
        for (int id : tag.getIntArray("UsedIDs").orElseGet(() -> new int[0])) ids.add(id);
        int[] words = tag.getIntArray("DimensionArray").orElseGet(() -> new int[0]);
        for (int i = 0; i < words.length; i++) for (int j = 0; j < 32; j++) if ((words[i] & 1 << j) != 0) ids.add(i * 32 + j);
        return ids.build().distinct().sorted().toArray();
    }

    private static CompoundTag used() {
        return child(notes, USED);
    }

    private static CompoundTag child(CompoundTag in, String key) {
        if (!org.kylebeep.legacyconnector.core.OldNbt.contains(in, key, Tag.TAG_COMPOUND)) in.put(key, new CompoundTag());
        return in.getCompoundOrEmpty(key);
    }

    /** The server is about to make its levels. */
    public static void onServerStarting() {
        CompoundTag root;
        Path world;
        Map<String, Lane> lanes;
        Map<String, int[]> used = new HashMap<>();
        synchronized (WorldNotes.class) {
            root = file;
            file = null;
            world = open;
            lanes = lanes();
            for (String version : lanes.keySet()) {
                CompoundTag all = notes.getCompoundOrEmpty(USED);
                if (org.kylebeep.legacyconnector.core.OldNbt.contains(all, version, Tag.TAG_INT_ARRAY)) used.put(version, all.getIntArray(version).orElseGet(() -> new int[0]));
            }
        }
        lanes.forEach((version, lane) -> {
            try {
                lane.usedDimensions(used.get(version));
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
        if (running) lanes.forEach((version, lane) -> {
            try {
                int[] ids = lane.usedDimensions();
                synchronized (WorldNotes.class) {
                    if (ids.length > 0) used().putIntArray(version, ids);
                }
                lane.write().forEach((mod, tag) -> {
                    if (root.contains(mod)) LOG.error("The data of the coremod {} is not saved: level.dat has something else of that name", mod);
                    else root.put(mod, tag);
                });
            } catch (RuntimeException | LinkageError e) {
                LOG.error("The data of {} mods for level.dat could not be written", version, e);
            }
        });
        else if (file != null) for (String key : file.keySet()) if (container(key) && !root.contains(key)) root.put(key, file.get(key));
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
        CompoundTag dimensions = out.getCompoundOrEmpty(DIMENSIONS);
        for (String id : java.util.List.copyOf(dimensions.keySet())) if (dimensions.getCompoundOrEmpty(id).isEmpty()) dimensions.remove(id); // as 1.12.2
        for (String key : java.util.List.copyOf(out.keySet())) if (out.getCompoundOrEmpty(key).isEmpty()) out.remove(key);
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
        CompoundTag saved = notes.getCompoundOrEmpty(RULES);
        Map<String, String> out = new TreeMap<>();
        for (String name : saved.keySet()) if (org.kylebeep.legacyconnector.core.OldNbt.contains(saved, name, Tag.TAG_STRING)) out.put(name, saved.getStringOr(name, ""));
        return out;
    }

    public static synchronized void rule(String name, String value) {
        if (name != null && value != null) child(notes, RULES).putString(name, value);
    }

    // ------------------------------------------------------------------ dimension data

    /** The live tag of a dimension, or null. */
    public static synchronized CompoundTag dimension(int id) {
        CompoundTag all = notes.getCompoundOrEmpty(DIMENSIONS);
        String key = Integer.toString(id);
        return org.kylebeep.legacyconnector.core.OldNbt.contains(all, key, Tag.TAG_COMPOUND) ? all.getCompoundOrEmpty(key) : null;
    }

    public static synchronized void dimension(int id, CompoundTag tag) {
        if (tag == null) child(notes, DIMENSIONS).remove(Integer.toString(id));
        else child(notes, DIMENSIONS).put(Integer.toString(id), tag);
    }
}
