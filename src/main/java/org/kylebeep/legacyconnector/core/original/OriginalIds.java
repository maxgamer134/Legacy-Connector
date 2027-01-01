package org.kylebeep.legacyconnector.core.original;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The numbers the original game gave the mods' blocks and items in one of its worlds (FML's table in {@code level.dat}). The game drops the table with
 * its first write of the file, so it is kept under {@link #KEY} for as long as the world exists: chunks are converted when they are first read, which may
 * be years later. {@code on1122}: the 1.12.2 platform hosts its mods (1.8 to 1.12.2: names per registry, or Forge 11). {@code converter}: of the
 * build that began the conversion, 0 for one that lost the variants. {@code numbered}: a 1.7.10 world, whose stacks and much of its mods' data name things by these numbers. Nothing is written before the game itself writes the file, which is after the player agreed ({@code core.WorldQuestion}).
 */
public record OriginalIds(Map<Integer, String> blocks, Map<Integer, String> items, Map<Integer, String> biomes, Map<Integer, String> potions,
        Map<Integer, String> enchantments, boolean numbered, boolean on1122, int converter) {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/OriginalWorld");
    static final String KEY = "legacyconnector_original";
    /** Raised when a conversion's result changes so that a player has to hear of it. 2: the variants are kept. */
    private static final int CONVERTER = 2;
    /** The data version of 1.12.2, the newest game that wrote FML's table. */
    public static final int LAST_VERSION = 1343;

    /** The open world's table, null for every other world. Chunks are read on other threads. */
    private static volatile OriginalIds current;
    private static Path file;
    private static final java.util.concurrent.atomic.AtomicInteger CONVERTED = new java.util.concurrent.atomic.AtomicInteger();

    /**
     * Whose saves a world holds. {@code IMPORTED}: it has the original game's mark, FML's table with no newer data version, or the copy kept under
     * {@link #KEY}. {@code OURS}: no such mark and a data version of today (or a world that is just being made). {@code UNTOLD}: neither, so no
     * mod's data fix may run over it.
     */
    public enum Origin { IMPORTED, OURS, UNTOLD }

    /** Decided once, as the world's {@code level.dat} is read. */
    private static volatile Origin origin = Origin.OURS;
    /** Where the one line about an untold world goes (replaced by tests). */
    static java.util.function.Consumer<String> untoldLine = LOG::warn;

    /** Whether a mod registered a data fix: the hosting platform says so. */
    static java.util.function.BooleanSupplier dataFixes = () -> false;

    public static void onDataFixes(java.util.function.BooleanSupplier registered) {
        dataFixes = registered;
    }

    public static Origin origin() {
        return origin;
    }

    public static boolean untold() {
        return origin == Origin.UNTOLD;
    }

    /** The table of a chunk being read on this thread that is not of an original world ({@link PreparedChunks}). */
    private static final ThreadLocal<OriginalIds> READING = new ThreadLocal<>();

    /** The table of the world being played, or null: then there is nothing to convert. */
    public static OriginalIds current() {
        OriginalIds reading = READING.get();
        return reading != null ? reading : current;
    }

    /** Runs {@code read} with the table in use on this thread. */
    static <T> T reading(OriginalIds ids, java.util.function.Supplier<T> read) {
        OriginalIds before = READING.get();
        READING.set(ids);
        try {
            return read.get();
        } finally {
            if (before == null) READING.remove();
            else READING.set(before);
        }
    }

    /** A table of blocks' and items' numbers alone. */
    public static OriginalIds of(Map<Integer, String> blocks, Map<Integer, String> items, boolean on1122) {
        return new OriginalIds(blocks, items, Map.of(), Map.of(), Map.of(), !on1122, on1122, CONVERTER);
    }

    public static synchronized void onLevelRead(CompoundTag root, Path levelDat) {
        current = null;
        file = levelDat;
        CONVERTED.set(0);
        origin = Origin.UNTOLD;
        try {
            current = read(root);
            if (current != null) origin = Origin.IMPORTED;
            else if (root.getCompound("Data").getInt("DataVersion") > LAST_VERSION) origin = Origin.OURS;
        } catch (RuntimeException e) {
            LOG.error("The original game's numbers in {} cannot be read; its mods' blocks cannot be converted", levelDat, e);
        }
        if (origin == Origin.UNTOLD && dataFixes.getAsBoolean()) {
            untoldLine.accept("World " + world() + " carries neither the original game's mark (FML in level.dat) nor a data version of today: "
                    + "it cannot be told whether its saves are imported ones, so no mod's data fix is run over it");
        }
    }

    /** What a player of a world converted by a build that {@link #lostVariants lost the variants} is told. */
    public static final String LOST_VARIANTS = "Legacy Connector: this world of Minecraft 1.8 to 1.12.2 was converted by a build that lost the variants of mods' blocks and items (colours, ore types, facing and the like), so what was converted then is the first variant. If you still have the zip made before the conversion, unpack it and open that copy with this version to convert it again. What you have built or changed since is not in the zip.";

    static void converted() {
        CONVERTED.incrementAndGet();
    }

    /** One line when an original world's server starts, so that a log says whether the converter had anything to do with what follows. */
    public static synchronized void onServerStarting(Path backup) {
        if (current != null && current.lostVariants()) LOG.warn(LOST_VARIANTS);
        if (current != null) LOG.info("World {} is one of Minecraft {}: its old chunks are converted as they load. Backup made at this start: {}", world(),
                made(), backup == null ? "none (made before the first conversion)" : backup);
    }

    /** One line when it closes. */
    public static synchronized void onServerStopped() {
        if (current != null) LOG.info("World {} of Minecraft {}: {} old chunk(s) converted since it was opened", world(), made(), CONVERTED.get());
        forget();
    }

    /** The world that was read is not opened, or no longer: its numbers mean nothing in another one, not even in a new one in the same folder. */
    public static synchronized void forget() {
        current = null;
        origin = Origin.OURS;
        file = null;
        CONVERTED.set(0);
    }

    private static String world() {
        return file == null || file.getParent() == null ? "?" : String.valueOf(file.getParent().getFileName());
    }

    private static String made() {
        return current.on1122 ? "1.8 to 1.12.2" : "1.7";
    }

    /** Where the open world keeps the blocks of a dimension that nobody here hosts. */
    static synchronized Path keptDir(String namespace, String path) {
        return file == null || file.getParent() == null ? null : file.getParent().resolve("legacyconnector/original-kept").resolve(namespace).resolve(path);
    }

    /** The game writes a world's file: the open one's, or one it only renames or optimizes, which keeps what it has. */
    public static synchronized void onLevelWrite(CompoundTag root, Path levelDat) {
        if (!root.contains("Data") || root.contains(KEY)) return;
        OriginalIds ids = current;
        if (ids == null || !levelDat.equals(file)) {
            if (!Files.isRegularFile(levelDat)) return;
            try {
                ids = read(NbtIo.readCompressed(levelDat, NbtAccounter.unlimitedHeap()));
            } catch (IOException | RuntimeException e) {
                LOG.error("The original game's numbers in {} cannot be read and are lost", levelDat, e);
                return;
            }
        }
        if (ids != null) root.put(KEY, ids.save());
    }

    /** The table of a {@code level.dat}: the one kept there, or FML's own; null for a world with neither. */
    static OriginalIds read(CompoundTag root) {
        Map<Integer, String> blocks = new LinkedHashMap<>(), items = new LinkedHashMap<>(), biomes = new LinkedHashMap<>();
        Map<Integer, String> potions = new LinkedHashMap<>(), enchantments = new LinkedHashMap<>();
        boolean numbered, on1122;
        int converter = CONVERTER;
        if (root.contains(KEY, Tag.TAG_COMPOUND)) {
            CompoundTag kept = root.getCompound(KEY);
            load(kept.getCompound("blocks"), blocks);
            load(kept.getCompound("items"), items);
            load(kept.getCompound("biomes"), biomes);
            load(kept.getCompound("potions"), potions);
            load(kept.getCompound("enchantments"), enchantments);
            numbered = kept.getBoolean("numbered");
            on1122 = kept.contains("on1122") ? kept.getBoolean("on1122") : !numbered;
            converter = kept.getInt("converter");
        } else {
            if (!root.contains("FML", Tag.TAG_COMPOUND)) return null;
            CompoundTag data = root.getCompound("Data"); // 1.7.10 wrote no DataVersion
            if (data.contains("DataVersion", Tag.TAG_ANY_NUMERIC) && data.getInt("DataVersion") > LAST_VERSION) return null;
            CompoundTag fml = root.getCompound("FML");
            // 1.7.x: one list, the name behind a character that says block or item
            ListTag list = fml.getList("ItemData", Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) {
                String key = list.getCompound(i).getString("K");
                if (key.length() < 2) continue;
                Map<Integer, String> into = key.charAt(0) == 1 ? blocks : key.charAt(0) == 2 ? items : null;
                if (into != null) into.put(list.getCompound(i).getInt("V"), key.substring(1));
            }
            numbered = !list.isEmpty();
            on1122 = !numbered || forge11(fml);
            // 1.8.9 on: one list per registry
            registry(fml, "minecraft:blocks", blocks);
            registry(fml, "minecraft:items", items);
            registry(fml, "minecraft:biomes", biomes);
            registry(fml, "minecraft:potions", potions);
            registry(fml, "minecraft:enchantments", enchantments);
        }
        return blocks.isEmpty() && items.isEmpty() ? null : new OriginalIds(blocks, items, biomes, potions, enchantments, numbered, on1122, converter);
    }

    private static void registry(CompoundTag fml, String registry, Map<Integer, String> into) {
        ListTag list = fml.getCompound("Registries").getCompound(registry).getList("ids", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) into.put(list.getCompound(i).getInt("V"), list.getCompound(i).getString("K"));
    }

    private CompoundTag save() {
        CompoundTag out = new CompoundTag();
        out.put("blocks", save(blocks));
        out.put("items", save(items));
        out.put("biomes", save(biomes));
        out.put("potions", save(potions));
        out.put("enchantments", save(enchantments));
        out.putBoolean("numbered", numbered);
        out.putBoolean("on1122", on1122);
        out.putInt("converter", converter);
        return out;
    }

    /**
     * Whether the world was converted by a build that asked the 1.7.10 platform about the 1.12.2 platform's blocks and items, which lost their
     * metadata and subtypes. Such a build wrote no converter number into what it kept of the world.
     */
    public boolean lostVariants() {
        return on1122 && converter < CONVERTER;
    }

    private static boolean forge11(CompoundTag fml) {
        ListTag mods = fml.getList("ModList", Tag.TAG_COMPOUND);
        for (int i = 0; i < mods.size(); i++) {
            CompoundTag mod = mods.getCompound(i);
            if (mod.getString("ModId").equals("Forge")) return mod.getString("ModVersion").startsWith("11.");
        }
        return false;
    }

    private static CompoundTag save(Map<Integer, String> names) {
        CompoundTag out = new CompoundTag();
        names.forEach((number, name) -> out.putInt(name, number));
        return out;
    }

    private static void load(CompoundTag saved, Map<Integer, String> into) {
        for (String name : saved.getAllKeys()) into.put(saved.getInt(name), name);
    }

    /** Whether the name is a mod's: the game's own things are converted by the game. */
    public static boolean ofMod(String name) {
        return name != null && name.indexOf(':') > 0 && !name.startsWith("minecraft:");
    }
}
