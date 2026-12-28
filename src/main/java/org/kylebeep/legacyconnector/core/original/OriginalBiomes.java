package org.kylebeep.legacyconnector.core.original;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import org.slf4j.LoggerFactory;

/**
 * The mods' biomes of an old chunk. The game's upgrade knows the numbers of its own biomes only, so the installed mods' biomes are written over what
 * it made: in cells of 4x4 columns, sampled where the game's upgrade samples, over the whole height.
 */
final class OriginalBiomes {
    private OriginalBiomes() {}

    /** The biome of each of a chunk's 16 cells that is a mod's, by {@code z * 4 + x}; null when none is. */
    static String[] read(CompoundTag level, OriginalIds ids, HolderLookup.Provider registries) {
        int[] columns;
        if (org.kylebeep.legacyconnector.core.OldNbt.contains(level, "Biomes", Tag.TAG_INT_ARRAY)) {
            columns = level.getIntArray("Biomes").orElseGet(() -> new int[0]);
        } else {
            byte[] bytes = level.getByteArray("Biomes").orElseGet(() -> new byte[0]);
            columns = new int[bytes.length];
            for (int i = 0; i < bytes.length; i++) columns[i] = bytes[i] & 255;
        }
        if (columns.length != 256) return null;
        String[] cells = null;
        Map<Integer, String> found = new HashMap<>();
        for (int cell = 0; cell < 16; cell++) {
            int id = columns[((cell >> 2) * 4 + 2) * 16 + (cell & 3) * 4 + 2];
            String key = found.computeIfAbsent(id, i -> key(i, ids, registries));
            if (key.isEmpty()) continue;
            if (cells == null) cells = new String[16];
            cells[cell] = key;
        }
        return cells;
    }

    /** The key of the installed mod's biome, or empty. */
    private static String key(int id, OriginalIds ids, HolderLookup.Provider registries) {
        for (OriginalLane lane : OriginalChunks.lanes()) {
            try {
                Identifier key = lane.biome(ids.biomes().get(id), id);
                if (key == null) continue;
                var known = registries.lookup(Registries.BIOME);
                if (known.isEmpty() || known.get().get(ResourceKey.create(Registries.BIOME, key)).isPresent()) return key.toString();
            } catch (RuntimeException | LinkageError e) {
                LoggerFactory.getLogger("LegacyConnector/OriginalWorld").error("The biome {} of the original world cannot be matched", id, e);
            }
        }
        return "";
    }

    /** Writes the cells into every section of the upgraded chunk. */
    static void apply(CompoundTag chunk, String[] cells) {
        ListTag sections = org.kylebeep.legacyconnector.core.OldNbt.list(chunk, "sections", Tag.TAG_COMPOUND);
        for (int s = 0; s < sections.size(); s++) {
            CompoundTag biomes = sections.getCompoundOrEmpty(s).getCompoundOrEmpty("biomes");
            ListTag old = org.kylebeep.legacyconnector.core.OldNbt.list(biomes, "palette", Tag.TAG_STRING);
            if (old.isEmpty()) continue;
            long[] data = biomes.getLongArray("data").orElseGet(() -> new long[0]);
            int bits = bits(old.size()), per = bits == 0 ? 0 : 64 / bits;
            String[] names = new String[64];
            for (int i = 0; i < 64; i++) {
                int at = bits == 0 || i / per >= data.length ? 0 : (int) (data[i / per] >>> (i % per * bits) & (1L << bits) - 1);
                // the sixteen cells of one height are x, then z
                names[i] = cells[i & 15] != null ? cells[i & 15] : org.kylebeep.legacyconnector.core.OldNbt.string(old, at);
            }
            biomes.merge(pack(names));
            if (org.kylebeep.legacyconnector.core.OldNbt.list(biomes, "palette", Tag.TAG_STRING).size() == 1) biomes.remove("data");
        }
    }

    private static int bits(int size) {
        return size <= 1 ? 0 : 32 - Integer.numberOfLeadingZeros(size - 1);
    }

    private static CompoundTag pack(String[] names) {
        Map<String, Integer> palette = new java.util.LinkedHashMap<>();
        for (String name : names) palette.putIfAbsent(name, palette.size());
        CompoundTag out = new CompoundTag();
        ListTag list = new ListTag();
        palette.keySet().forEach(name -> list.add(StringTag.valueOf(name)));
        out.put("palette", list);
        int bits = bits(palette.size());
        if (bits > 0) {
            int per = 64 / bits;
            long[] data = new long[(64 + per - 1) / per];
            for (int i = 0; i < 64; i++) data[i / per] |= (long) palette.get(names[i]) << (i % per * bits);
            out.putLongArray("data", data);
        }
        return out;
    }
}
