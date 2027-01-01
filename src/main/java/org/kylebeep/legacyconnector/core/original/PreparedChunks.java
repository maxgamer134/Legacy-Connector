package org.kylebeep.legacyconnector.core.original;

import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import java.util.zip.GZIPInputStream;
import java.util.zip.InflaterInputStream;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.storage.LevelResource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Chunks a mod puts ready-made into the old folder of its dimension. Forge made that folder ({@code DIM7}) for every dimension before anybody joined, and
 * the old game read the region files in it, so a mod can unpack a finished dungeon there and lets its generator make nothing at all. Here the dimension is
 * stored elsewhere: a chunk the game has not saved, or saved without a single block, is read from the old folder and converted like one of an original world.
 * The mod's files are only read, whenever the chunk is asked for: they may come long after the level was opened.
 */
public final class PreparedChunks {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/PreparedChunks");

    /** Where a dimension's prepared region files would be, and the numbers in them. */
    record Source(Path region, Supplier<OriginalIds> numbers) {}

    private static final Map<ResourceKey<Level>, Source> SOURCES = new ConcurrentHashMap<>();
    private static final Set<Path> SAID = ConcurrentHashMap.newKeySet();

    private PreparedChunks() {}

    /** A level of the running server, before the mods hear of it. */
    public static void onLevelLoad(ServerLevel level) {
        Path root = level.getServer().getWorldPath(LevelResource.ROOT);
        open(level.dimension(), root, DimensionType.getStorageFolder(level.dimension(), root));
    }

    static void open(ResourceKey<Level> dimension, Path root, Path storage) {
        SOURCES.remove(dimension);
        if (dimension == Level.OVERWORLD || dimension == Level.NETHER || dimension == Level.END) return;
        Path world = root.toAbsolutePath().normalize();
        for (OriginalLane lane : OriginalChunks.lanes()) {
            try {
                String name = lane.dimensionFolder(dimension);
                if (name == null || name.isBlank()) continue;
                Path old = world.resolve(name).normalize();
                if (!old.startsWith(world) || old.equals(world)) return;
                Files.createDirectories(old);
                // an original world's dimension that is still stored there reads its own files
                if (old.equals(storage.toAbsolutePath().normalize())) return;
                SOURCES.put(dimension, new Source(old.resolve("region"), com.google.common.base.Suppliers.memoize(lane::numbersOfNewWorld)));
                return;
            } catch (IOException | RuntimeException | LinkageError e) {
                LOG.error("The old folder of dimension {} cannot be made", dimension.location(), e);
            }
        }
    }

    public static void onServerStopped() {
        SOURCES.clear();
        SAID.clear();
    }

    /** Whether the dimension has an old folder at all. */
    public static boolean has(ResourceKey<Level> dimension) {
        return SOURCES.containsKey(dimension);
    }

    /**
     * @param saved what the game has saved of the chunk, upgraded
     * @param upgrade the level's upgrade of a chunk tag
     */
    public static Optional<CompoundTag> read(ResourceKey<Level> dimension, ChunkPos pos, Optional<CompoundTag> saved, UnaryOperator<CompoundTag> upgrade) {
        Source source = SOURCES.get(dimension);
        if (source == null) return saved;
        Path file = source.region.resolve("r." + pos.getRegionX() + "." + pos.getRegionZ() + ".mca");
        if (!Files.isRegularFile(file) || saved.isPresent() && !withoutBlocks(saved.get())) return saved;
        try {
            CompoundTag chunk = chunk(file, pos);
            if (chunk == null || !chunk.contains("Level", Tag.TAG_COMPOUND) || chunk.getInt("DataVersion") > OriginalIds.LAST_VERSION) return saved;
            CompoundTag level = chunk.getCompound("Level");
            if (saved.isPresent() && level.getList("Sections", Tag.TAG_COMPOUND).isEmpty()) return saved;
            level.putInt("xPos", pos.x);
            level.putInt("zPos", pos.z);
            // in an original world its own numbers
            OriginalIds numbers = OriginalIds.current() != null ? OriginalIds.current() : source.numbers.get();
            if (numbers == null) return saved;
            if (SAID.add(file)) LOG.info("Dimension {} takes chunks a mod prepared in {}", dimension.location(), file);
            return Optional.of(OriginalIds.reading(numbers, () -> upgrade.apply(chunk)));
        } catch (IOException | RuntimeException e) {
            LOG.error("The chunk {} a mod prepared in {} cannot be read", pos, file, e);
            return saved;
        }
    }

    /** Whether a saved chunk has nothing but air: what a generator that makes nothing leaves. */
    static boolean withoutBlocks(CompoundTag chunk) {
        if (!chunk.getList("block_entities", Tag.TAG_COMPOUND).isEmpty()) return false;
        ListTag sections = chunk.getList("sections", Tag.TAG_COMPOUND);
        for (int s = 0; s < sections.size(); s++) {
            ListTag palette = sections.getCompound(s).getCompound("block_states").getList("palette", Tag.TAG_COMPOUND);
            for (int i = 0; i < palette.size(); i++) {
                String name = palette.getCompound(i).getString("Name");
                if (!name.equals("minecraft:air") && !name.equals("minecraft:cave_air") && !name.equals("minecraft:void_air")) return false;
            }
        }
        return true;
    }

    /** The chunk in a region file, opened for reading only; null when it is not there, or not written to its end yet. */
    static CompoundTag chunk(Path file, ChunkPos pos) throws IOException {
        try (FileChannel in = FileChannel.open(file, StandardOpenOption.READ)) {
            ByteBuffer place = read(in, 4L * (pos.getRegionLocalX() + pos.getRegionLocalZ() * 32), 4);
            long at = place == null ? 0 : (place.getInt(0) >>> 8) * 4096L;
            ByteBuffer head = at == 0 ? null : read(in, at, 5);
            if (head == null) return null;
            int length = head.getInt(0) - 1, packed = head.get(4);
            ByteBuffer data = length <= 0 || length > in.size() ? null : read(in, at + 5, length);
            if (data == null) return null;
            InputStream bytes = new ByteArrayInputStream(data.array());
            InputStream plain = packed == 1 ? new GZIPInputStream(bytes) : packed == 2 ? new InflaterInputStream(bytes) : bytes;
            try (DataInputStream nbt = new DataInputStream(new BufferedInputStream(plain))) {
                return NbtIo.read(nbt);
            }
        }
    }

    private static ByteBuffer read(FileChannel in, long at, int length) throws IOException {
        if (at + length > in.size()) return null;
        ByteBuffer out = ByteBuffer.allocate(length);
        while (out.hasRemaining()) if (in.read(out, at + out.position()) < 0) return null;
        return out;
    }
}
