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

    /** The table of the world being played, or null: then there is nothing to convert. */
    public static OriginalIds current() {
        return current;
    }

    public static synchronized void onLevelRead(CompoundTag root, Path levelDat) {
        current = null;
        file = levelDat;
        CONVERTED.set(0);
        try {
            current = read(root);
        } catch (RuntimeException e) {
            LOG.error("The original game's numbers in {} cannot be read; its mods' blocks cannot be converted", levelDat, e);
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
        current = null;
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
        if (org.kylebeep.legacyconnector.core.OldNbt.contains(root, KEY, Tag.TAG_COMPOUND)) {
            CompoundTag kept = root.getCompoundOrEmpty(KEY);
            load(kept.getCompoundOrEmpty("blocks"), blocks);
            load(kept.getCompoundOrEmpty("items"), items);
            load(kept.getCompoundOrEmpty("biomes"), biomes);
            load(kept.getCompoundOrEmpty("potions"), potions);
            load(kept.getCompoundOrEmpty("enchantments"), enchantments);
            numbered = kept.getBooleanOr("numbered", false);
            on1122 = kept.contains("on1122") ? kept.getBooleanOr("on1122", false) : !numbered;
            converter = kept.getIntOr("converter", 0);
        } else {
            if (!org.kylebeep.legacyconnector.core.OldNbt.contains(root, "FML", Tag.TAG_COMPOUND)) return null;
            CompoundTag data = root.getCompoundOrEmpty("Data"); // 1.7.10 wrote no DataVersion
            if (org.kylebeep.legacyconnector.core.OldNbt.contains(data, "DataVersion", Tag.org.kylebeep.legacyconnector.core.OldNbt.ANY_NUMBER) && data.getIntOr("DataVersion", 0) > LAST_VERSION) return null;
            CompoundTag fml = root.getCompoundOrEmpty("FML");
            // 1.7.x: one list, the name behind a character that says block or item
            ListTag list = org.kylebeep.legacyconnector.core.OldNbt.list(fml, "ItemData", Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) {
                String key = list.getCompoundOrEmpty(i).getStringOr("K", "");
                if (key.length() < 2) continue;
                Map<Integer, String> into = key.charAt(0) == 1 ? blocks : key.charAt(0) == 2 ? items : null;
                if (into != null) into.put(list.getCompoundOrEmpty(i).getIntOr("V", 0), key.substring(1));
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
        ListTag list = org.kylebeep.legacyconnector.core.OldNbt.list(fml.getCompoundOrEmpty("Registries").getCompoundOrEmpty(registry), "ids", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) into.put(list.getCompoundOrEmpty(i).getIntOr("V", 0), list.getCompoundOrEmpty(i).getStringOr("K", ""));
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
        ListTag mods = org.kylebeep.legacyconnector.core.OldNbt.list(fml, "ModList", Tag.TAG_COMPOUND);
        for (int i = 0; i < mods.size(); i++) {
            CompoundTag mod = mods.getCompoundOrEmpty(i);
            if (mod.getStringOr("ModId", "").equals("Forge")) return mod.getStringOr("ModVersion", "").startsWith("11.");
        }
        return false;
    }

    private static CompoundTag save(Map<Integer, String> names) {
        CompoundTag out = new CompoundTag();
        names.forEach((number, name) -> out.putInt(name, number));
        return out;
    }

    private static void load(CompoundTag saved, Map<Integer, String> into) {
        for (String name : saved.keySet()) into.put(saved.getIntOr(name, 0), name);
    }

    /** Whether the name is a mod's: the game's own things are converted by the game. */
    public static boolean ofMod(String name) {
        return name != null && name.indexOf(':') > 0 && !name.startsWith("minecraft:");
    }
}
