package org.kylebeep.legacyconnector.core;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;
import java.util.zip.InflaterInputStream;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import org.slf4j.LoggerFactory;

/**
 * A world the original game with Forge wrote (1.12.2 and older): its {@code level.dat} holds FML's table of the mods' blocks and items. Opening it
 * rewrites it, so {@link WorldQuestion} asks first and says what {@code core.original} converts. Read only while {@code level.dat} is read.
 */
public final class OriginalWorld {
    /** The data version of 1.12.2, the newest game that wrote FML's table. */
    private static final int LAST_WITH_TABLE = 1343;
    /** The data version of 1.20.5: below it, items carried their data in the old form, and Minecraft asks nothing before it upgrades a world. */
    private static final int FIRST_WITH_COMPONENTS = 3837;
    private static final Set<String> NOT_MODS = Set.of("minecraft", "forge", "neoforge", "fml", "mcp", "legacyconnector");

    private OriginalWorld() {}

    private static final Pattern DIMENSION = Pattern.compile("DIM-?\\d+");

    /**
     * What a conversion leaves out, of what this world holds; each a key of the question's text.
     */
    enum Lost {
        DIMENSIONS("dimensions", "Dimensions of mods that are not installed, or have another number now (%s)."),
        BIOMES("biomes", "Biomes of mods that are not installed, or have another number now: their places get one of the game's biomes."),
        TICKS("ticks", "Block updates of mods that were still waiting, such as flowing liquids or growing plants. Some may stay still until a block next to them changes."),
        PLAYERS("players", "What some mods keep about players in files of their own, such as research. The inventory, armour, ender chest and what mods saved on the player come over.");

        final String key, text;

        Lost(String key, String text) {
            this.key = key;
            this.text = text;
        }
    }

    /** {@code detail}: the names of the folders or files found, or empty. */
    record Loss(Lost kind, String detail) {}

    public static void onLevelRead(CompoundTag root, Path world) {
        try {
            Map<String, Integer> mods = contentByMod(root);
            if (!mods.isEmpty()) WorldQuestion.original(mods, losses(root, world), unreadable(world));
            else {
                String older = olderModded(root);
                if (older != null) WorldQuestion.older(older);
            }
        } catch (RuntimeException e) {
            LoggerFactory.getLogger("LegacyConnector/MissingMappings").error("Reading what the original game saved in level.dat failed", e);
        }
    }

    /** The Minecraft version of a world that Forge or NeoForge wrote with mods between 1.13 and 1.20.4, or null. */
    static String olderModded(CompoundTag root) {
        CompoundTag data = root.getCompoundOrEmpty("Data");
        int version = data.getIntOr("DataVersion", 0);
        if (version <= LAST_WITH_TABLE || version >= FIRST_WITH_COMPONENTS) return null;
        ListTag mods = org.kylebeep.legacyconnector.core.OldNbt.list(root.getCompoundOrEmpty("fml"), "LoadingModList", Tag.TAG_COMPOUND);
        for (int i = 0; i < mods.size(); i++) {
            if (!NOT_MODS.contains(mods.getCompoundOrEmpty(i).getStringOr("ModId", ""))) {
                String name = data.getCompoundOrEmpty("Version").getStringOr("Name", "");
                return name.isEmpty() ? "1.13 to 1.20.4" : name;
            }
        }
        return null;
    }

    /** Mod id to the number of its blocks and items the table names; empty for a world that this layer or the modern game has written. */
    static Map<String, Integer> contentByMod(CompoundTag root) {
        Map<String, Integer> out = new TreeMap<>();
        if (!org.kylebeep.legacyconnector.core.OldNbt.contains(root, "FML", Tag.TAG_COMPOUND)) return out;
        CompoundTag data = root.getCompoundOrEmpty("Data"); // 1.7.10 wrote no DataVersion
        if (org.kylebeep.legacyconnector.core.OldNbt.contains(data, "DataVersion", Tag.org.kylebeep.legacyconnector.core.OldNbt.ANY_NUMBER) && data.getIntOr("DataVersion", 0) > LAST_WITH_TABLE) return out;
        CompoundTag fml = root.getCompoundOrEmpty("FML");
        // 1.7.x: ItemData, the name behind a character that says block or item
        ListTag items = org.kylebeep.legacyconnector.core.OldNbt.list(fml, "ItemData", Tag.TAG_COMPOUND);
        for (int i = 0; i < items.size(); i++) name(out, items.getCompoundOrEmpty(i).getStringOr("K", ""));
        // 1.8 to 1.12.2: one list per registry
        for (String registry : new String[] {"minecraft:blocks", "minecraft:items"}) {
            ListTag ids = org.kylebeep.legacyconnector.core.OldNbt.list(fml.getCompoundOrEmpty("Registries").getCompoundOrEmpty(registry), "ids", Tag.TAG_COMPOUND);
            for (int i = 0; i < ids.size(); i++) name(out, ids.getCompoundOrEmpty(i).getStringOr("K", ""));
        }
        // 1.6.4 and older: numbers by mod
        ListTag old = org.kylebeep.legacyconnector.core.OldNbt.list(fml, "ModItemData", Tag.TAG_COMPOUND);
        for (int i = 0; i < old.size(); i++) count(out, old.getCompoundOrEmpty(i).getStringOr("ModId", ""));
        return out;
    }

    /**
     * Whether the saved chunks store their blocks in a way {@code core.original.OriginalSections} does not know. Reads a few chunks of the overworld
     * and writes nothing.
     */
    static boolean unreadable(Path world) {
        for (Path region : list(world.resolve("region"))) {
            if (!region.getFileName().toString().endsWith(".mca")) continue;
            try (var file = new RandomAccessFile(region.toFile(), "r")) {
                byte[] header = new byte[4096];
                file.readFully(header);
                int looked = 0;
                for (int i = 0; i < 1024 && looked < 4; i++) {
                    int sector = (header[i * 4] & 0xFF) << 16 | (header[i * 4 + 1] & 0xFF) << 8 | header[i * 4 + 2] & 0xFF;
                    if (sector == 0) continue;
                    file.seek(sector * 4096L);
                    int length = file.readInt(), type = file.readByte();
                    if (length <= 1 || length > 1 << 22 || type != 1 && type != 2) continue;
                    byte[] data = new byte[length - 1];
                    file.readFully(data);
                    InputStream in = new ByteArrayInputStream(data);
                    try (var chunk = new DataInputStream(type == 1 ? new GZIPInputStream(in) : new InflaterInputStream(in))) {
                        ListTag sections = org.kylebeep.legacyconnector.core.OldNbt.list(NbtIo.read(chunk, NbtAccounter.unlimitedHeap()).getCompoundOrEmpty("Level"), "Sections", Tag.TAG_COMPOUND);
                        if (sections.isEmpty()) continue;
                        looked++;
                        for (int s = 0; s < sections.size(); s++) {
                            CompoundTag section = sections.getCompoundOrEmpty(s);
                            if (!org.kylebeep.legacyconnector.core.original.OriginalSections.readable(section)) return true;
                        }
                    }
                }
                if (looked > 0) return false;
            } catch (IOException | RuntimeException e) {
                LoggerFactory.getLogger("LegacyConnector/MissingMappings").warn("{} cannot be looked into", region, e);
            }
        }
        return false;
    }

    /** Looks only at {@code level.dat} and at file names: no chunk or player file is read. */
    static List<Loss> losses(CompoundTag root, Path world) {
        List<Loss> out = new ArrayList<>();
        List<String> dimensions = new ArrayList<>();
        for (Path dir : list(world)) {
            String name = dir.getFileName().toString();
            // the Nether and the End are the game's
            if (!DIMENSION.matcher(name).matches() || name.equals("DIM-1") || name.equals("DIM1")) continue;
            if (!list(dir.resolve("region")).isEmpty()
                    && !org.kylebeep.legacyconnector.core.original.OriginalDimensions.installed(Integer.parseInt(name.substring(3)))) dimensions.add(name);
        }
        if (!dimensions.isEmpty()) out.add(new Loss(Lost.DIMENSIONS, some(dimensions)));
        if (mayHaveBiomes(root)) out.add(new Loss(Lost.BIOMES, ""));
        out.add(new Loss(Lost.TICKS, ""));
        if (org.kylebeep.legacyconnector.core.OldNbt.contains(root.getCompoundOrEmpty("Data"), "Player", Tag.TAG_COMPOUND) || !list(world.resolve("playerdata")).isEmpty()
                || !list(world.resolve("players")).isEmpty()) {
            out.add(new Loss(Lost.PLAYERS, ""));
        }
        return out;
    }

    /** 1.8 and later list the biomes; an older world does not say whether a mod added any. */
    private static boolean mayHaveBiomes(CompoundTag root) {
        CompoundTag registries = root.getCompoundOrEmpty("FML").getCompoundOrEmpty("Registries");
        if (!org.kylebeep.legacyconnector.core.OldNbt.contains(registries, "minecraft:biomes", Tag.TAG_COMPOUND)) return true;
        ListTag ids = org.kylebeep.legacyconnector.core.OldNbt.list(registries.getCompoundOrEmpty("minecraft:biomes"), "ids", Tag.TAG_COMPOUND);
        for (int i = 0; i < ids.size(); i++) if (!ids.getCompoundOrEmpty(i).getStringOr("K", "").startsWith("minecraft:")) return true;
        return false;
    }

    private static List<Path> list(Path dir) {
        List<Path> out = new ArrayList<>();
        if (!Files.isDirectory(dir)) return out;
        try (DirectoryStream<Path> files = Files.newDirectoryStream(dir)) {
            files.forEach(out::add);
        } catch (IOException e) {
            LoggerFactory.getLogger("LegacyConnector/MissingMappings").warn("{} cannot be listed", dir, e);
        }
        out.sort(null);
        return out;
    }

    private static String some(List<String> names) {
        return names.size() <= 8 ? String.join(", ", names) : String.join(", ", names.subList(0, 8)) + ", ...";
    }

    private static void name(Map<String, Integer> out, String key) {
        if (!key.isEmpty() && key.charAt(0) < ' ') key = key.substring(1);
        int colon = key.indexOf(':');
        if (colon > 0) count(out, key.substring(0, colon));
    }

    private static void count(Map<String, Integer> out, String mod) {
        if (mod.isEmpty() || mod.equalsIgnoreCase("minecraft") || mod.equalsIgnoreCase("forge") || mod.equalsIgnoreCase("FML")) return;
        out.merge(mod, 1, Integer::sum);
    }
}
