package org.kylebeep.legacyconnector.core.worldgen;

import java.io.DataInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.BitSet;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.world.level.ChunkPos;

/**
 * The chunks a world had before old biomes brought their ground along ({@link OldGround}). They lie on the game's land, and the old ground beside them can be
 * 50 blocks higher or lower: near them it goes over into the game's land, over as many chunks as the game takes to lead its land over to that of a world from
 * before 1.18. Chunks the game has only begun count too, whatever their state: the file's table of chunks is enough, no chunk is read.
 *
 * <p>Kept in a file of the world, for from the first start on new chunks have the old ground. While the ground is off (the setting, or no mod with biomes) the
 * world grows on the game's land again: {@link #leave} notes what there is then, and the chunks that came after it are added at the next start with the ground.
 * A chunk that is no longer in the region files (a player deleted them to have the land made anew) is forgotten at the next start.
 */
public final class ExploredLand {
    /** Chunks to each side the land takes to go over; the game's own number (BlendingData). */
    static final int RANGE = 7;
    private static final int BLOCKS = RANGE * 16, KEPT = 4096;
    private static final float[] FAR = new float[0];
    /** A world without such chunks. */
    static final ExploredLand NONE = new ExploredLand(new HashMap<>());
    private static final String FILE = "data/legacyconnector_explored_land.dat";

    private final Map<Long, BitSet> regions;
    /** By chunk: {@link #part} at its 16 quarts. */
    private final Map<Long, float[]> parts = new ConcurrentHashMap<>();

    ExploredLand(Map<Long, BitSet> regions) {
        this.regions = regions;
    }

    boolean has(int x, int z) {
        BitSet region = regions.get(ChunkPos.pack(x >> 5, z >> 5));
        return region != null && region.get((z & 31) << 5 | x & 31);
    }

    int size() {
        return regions.values().stream().mapToInt(BitSet::cardinality).sum();
    }

    /** How much of the old ground a quart position gets: 0 at a chunk of the explored land, 1 from {@link #RANGE} chunks on. */
    double part(int x, int z) {
        if (regions.isEmpty()) return 1;
        long key = ChunkPos.pack(x >> 2, z >> 2);
        float[] chunk = parts.get(key);
        if (chunk == null) {
            if (parts.size() >= KEPT) parts.clear();
            parts.put(key, chunk = chunk(x >> 2, z >> 2));
        }
        return chunk == FAR ? 1 : chunk[(z & 3) << 2 | x & 3];
    }

    private float[] chunk(int cx, int cz) {
        boolean near = false;
        for (int rx = cx - RANGE >> 5; rx <= cx + RANGE >> 5; rx++) for (int rz = cz - RANGE >> 5; rz <= cz + RANGE >> 5; rz++) near |= regions.containsKey(ChunkPos.pack(rx, rz));
        if (!near) return FAR;
        double[] nearest = new double[16];
        java.util.Arrays.fill(nearest, Double.MAX_VALUE);
        for (int x = cx - RANGE; x <= cx + RANGE; x++) for (int z = cz - RANGE; z <= cz + RANGE; z++) {
            if (!has(x, z)) continue;
            for (int i = 0; i < 16; i++) {
                // its far edge counts as its own: the land between two quarts is drawn between their values
                double dx = outside(cx * 16 + (i & 3) * 4, x * 16), dz = outside(cz * 16 + (i >> 2) * 4, z * 16);
                nearest[i] = Math.min(nearest[i], dx * dx + dz * dz);
            }
        }
        float[] out = new float[16];
        boolean far = true;
        for (int i = 0; i < 16; i++) {
            double t = Math.min(1, Math.sqrt(nearest[i]) / BLOCKS);
            out[i] = (float) (t * t * (3 - 2 * t));
            far &= t == 1;
        }
        return far ? FAR : out;
    }

    private static int outside(int at, int from) {
        return at < from ? from - at : Math.max(0, at - from - 16);
    }

    // ------------------------------------------------------------------ the world's file

    /** In the world's file, beside the dimensions (whose names have a colon): the world was created with the old biomes' land. */
    private static final String BEGUN = "begunWithIt";

    /** Whether the world was created with the old biomes' land. {@code created}: it is being created with it now, which is noted for good. */
    static boolean begunWithIt(Path world, boolean created) throws IOException {
        CompoundTag all = read(world);
        if (all.getBooleanOr(BEGUN, false)) return true;
        if (!created) return false;
        all.putBoolean(BEGUN, true);
        write(world, all);
        return true;
    }

    /** The old ground is on in this dimension. {@code world}: the world's folder; {@code folder}: the dimension's. */
    static ExploredLand enter(Path world, String dimension, Path folder) throws IOException {
        CompoundTag all = read(world), own = all.getCompoundOrEmpty(dimension);
        Map<Long, BitSet> explored = regions(own.getCompoundOrEmpty("explored")), now = scan(folder);
        boolean changed = keep(explored, now);
        if (!all.contains(dimension) || own.contains("left")) {
            changed = true;
            Map<Long, BitSet> left = regions(own.getCompoundOrEmpty("left"));
            now.forEach((region, chunks) -> {
                if (left.containsKey(region)) chunks.andNot(left.get(region));
                if (!chunks.isEmpty()) explored.computeIfAbsent(region, r -> new BitSet()).or(chunks);
            });
        }
        if (!changed) return new ExploredLand(explored);
        own = new CompoundTag();
        own.put("explored", tag(explored));
        all.put(dimension, own);
        write(world, all);
        return new ExploredLand(explored);
    }

    /** The old ground is off: chunks that are made from now on are the game's. Nothing to note in a world that never had it. */
    static void leave(Path world, String dimension, Path folder) throws IOException {
        CompoundTag all = read(world);
        if (!all.contains(dimension)) return;
        CompoundTag own = all.getCompoundOrEmpty(dimension);
        Map<Long, BitSet> left = scan(folder);
        if (own.contains("left")) {
            Map<Long, BitSet> now = left;
            left = regions(own.getCompoundOrEmpty("left"));
            if (!keep(left, now)) return;
        }
        own.put("left", tag(left));
        write(world, all);
    }

    /** Drops the chunks that are not there any more. */
    private static boolean keep(Map<Long, BitSet> noted, Map<Long, BitSet> now) {
        boolean changed = false;
        for (var i = noted.entrySet().iterator(); i.hasNext();) {
            var e = i.next();
            int before = e.getValue().cardinality();
            e.getValue().and(now.getOrDefault(e.getKey(), new BitSet()));
            changed |= e.getValue().cardinality() != before;
            if (e.getValue().isEmpty()) i.remove();
        }
        return changed;
    }

    private static CompoundTag read(Path world) throws IOException {
        Path file = world.resolve(FILE);
        return Files.exists(file) ? NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap()) : new CompoundTag();
    }

    private static void write(Path world, CompoundTag all) throws IOException {
        Path file = world.resolve(FILE), made = world.resolve(FILE + "_new");
        Files.createDirectories(file.getParent());
        NbtIo.writeCompressed(all, made);
        Files.move(made, file, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
    }

    private static CompoundTag tag(Map<Long, BitSet> regions) {
        var tag = new CompoundTag();
        regions.forEach((region, chunks) -> tag.putLongArray(ChunkPos.getX(region) + " " + ChunkPos.getZ(region), chunks.toLongArray()));
        return tag;
    }

    private static Map<Long, BitSet> regions(CompoundTag tag) {
        Map<Long, BitSet> out = new HashMap<>();
        for (String name : tag.keySet()) {
            int gap = name.indexOf(' ');
            out.put(ChunkPos.pack(Integer.parseInt(name.substring(0, gap)), Integer.parseInt(name.substring(gap + 1))), BitSet.valueOf(tag.getLongArray(name).orElseGet(() -> new long[0])));
        }
        return out;
    }

    /** The chunks in a dimension's region files, from the table each file begins with. */
    static Map<Long, BitSet> scan(Path folder) throws IOException {
        Map<Long, BitSet> out = new HashMap<>();
        Path region = folder.resolve("region");
        if (!Files.isDirectory(region)) return out;
        try (var files = Files.newDirectoryStream(region, "r.*.mca")) {
            for (Path file : files) {
                String[] name = file.getFileName().toString().split("\\.");
                if (name.length != 4 || Files.size(file) < 4096) continue;
                var chunks = new BitSet(1024);
                try (var in = new DataInputStream(Files.newInputStream(file))) {
                    var table = java.nio.ByteBuffer.wrap(in.readNBytes(4096)).asIntBuffer();
                    for (int i = 0; i < 1024; i++) if (table.get(i) != 0) chunks.set(i);
                    if (!chunks.isEmpty()) out.put(ChunkPos.pack(Integer.parseInt(name[1]), Integer.parseInt(name[2])), chunks);
                } catch (NumberFormatException e) {
                    // not the game's file
                }
            }
        }
        return out;
    }
}
