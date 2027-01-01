package org.kylebeep.legacyconnector.core.original;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.kylebeep.legacyconnector.core.LiveRegions;
import org.slf4j.LoggerFactory;

/**
 * A saved world a mod brings along for one of its dimensions (a dungeon zipped in its jar) and puts into that dimension's folder of the old game,
 * {@code <world>/DIM7}, while the game runs. The dimension stays where it is; a chunk it does not have, or has without a single block, is read from
 * there. Nothing there is written, moved or kept open, so the mod may put it there at any time and replace it. A chunk that was taken over carries
 * a mark and is read from the dimension's own folder from then on, so each is taken over once, also when everything in it is dug away later.
 */
public final class ShippedSave {
    private static final java.util.Set<String> AIR = java.util.Set.of("minecraft:air", "minecraft:cave_air", "minecraft:void_air");
    private static final Map<Path, Optional<Numbers>> LISTS = new ConcurrentHashMap<>();

    private record Numbers(long modified, OriginalIds ids) {}

    /** The mark on a chunk that was taken over, and its place in the saved chunk. */
    private static final String MARK = "shipped_taken", ATTACHMENTS = "neoforge:attachments", MARK_KEY = "legacyconnector:" + MARK;

    private final ResourceKey<Level> dimension;
    private final Path root;
    /** Null until asked for, empty when the dimension has no folder of the old game. */
    private volatile Optional<Path> folder;

    public static void register(DeferredRegister<AttachmentType<?>> types) {
        types.register(MARK, () -> AttachmentType.builder(() -> Boolean.FALSE).serialize(com.mojang.serialization.Codec.BOOL).build());
    }

    public ShippedSave(ResourceKey<Level> dimension, Path root) {
        this.dimension = dimension;
        this.root = root;
    }

    /** Whether the dimension can have one: a mod's, in a world that is not one of the original game (those are {@link OriginalDimensions}'). */
    public static boolean possible(ResourceKey<Level> dimension) {
        return OriginalIds.current() == null && !dimension.location().getNamespace().equals("minecraft");
    }

    /** The folder of the old game for the dimension, or null. */
    private static Path folder(ResourceKey<Level> dimension, Path root) {
        for (OriginalLane lane : OriginalChunks.lanes()) {
            try {
                String name = lane.dimensionFolder(dimension);
                if (name == null) continue;
                Path old = root.resolve(name).normalize();
                return old.startsWith(root.normalize()) && !old.equals(root.normalize()) ? old : null;
            } catch (RuntimeException | LinkageError e) {
                LoggerFactory.getLogger("LegacyConnector/Dimensions").error("The old folder of dimension {} cannot be found", dimension.location(), e);
            }
        }
        return null;
    }

    /**
     * The chunk to convert and use instead of {@code own}, what the dimension itself has saved; null when {@code own} stands.
     */
    public CompoundTag instead(ChunkPos pos, Optional<CompoundTag> own) {
        if (own.isPresent() && !blank(own.get())) return null;
        Optional<Path> old = folder;
        if (old == null) folder = old = Optional.ofNullable(folder(dimension, root));
        if (old.isEmpty()) return null;
        Path region = old.get().resolve("region").resolve("r." + pos.getRegionX() + "." + pos.getRegionZ() + ".mca");
        try (var in = LiveRegions.read(region.toFile(), pos.getRegionLocalX(), pos.getRegionLocalZ())) {
            if (in == null) return null;
            CompoundTag chunk = NbtIo.read(in, NbtAccounter.unlimitedHeap());
            return hasBlocks(chunk) ? chunk : null;
        } catch (IOException | RuntimeException e) {
            LoggerFactory.getLogger("LegacyConnector/Dimensions").warn("Chunk {} of {} cannot be read", pos, region, e);
            return null;
        }
    }

    /** The converted chunk with the mark that it was taken over. The game keeps the mark with the chunk. */
    public static CompoundTag marked(CompoundTag converted) {
        CompoundTag attachments = converted.getCompound(ATTACHMENTS);
        attachments.putBoolean(MARK_KEY, true);
        converted.put(ATTACHMENTS, attachments);
        return converted;
    }

    /** A saved chunk of today with nothing built in it: a mod's empty dimension made it before the mod's save was there. One with the mark was dug out. */
    static boolean blank(CompoundTag chunk) {
        if (chunk.getCompound(ATTACHMENTS).contains(MARK_KEY)) return false;
        if (chunk.contains("Level", Tag.TAG_COMPOUND) || !chunk.getList("block_entities", Tag.TAG_COMPOUND).isEmpty()) return false;
        ListTag sections = chunk.getList("sections", Tag.TAG_COMPOUND);
        for (int i = 0; i < sections.size(); i++) {
            ListTag palette = sections.getCompound(i).getCompound("block_states").getList("palette", Tag.TAG_COMPOUND);
            for (int p = 0; p < palette.size(); p++) {
                if (!AIR.contains(palette.getCompound(p).getString("Name"))) return false;
            }
        }
        return true;
    }

    /** Whether a chunk of the old formats has a block in it. */
    static boolean hasBlocks(CompoundTag chunk) {
        ListTag sections = chunk.getCompound("Level").getList("Sections", Tag.TAG_COMPOUND);
        for (int i = 0; i < sections.size(); i++) {
            CompoundTag section = sections.getCompound(i);
            for (byte block : section.getByteArray("Blocks")) if (block != 0) return true;
            // 1.13 on: a palette
            ListTag palette = section.getList("Palette", Tag.TAG_COMPOUND);
            if (palette.size() > 1) return true;
        }
        return false;
    }

    /**
     * The numbers of the mod's saved world: the list its {@code level.dat} carries, when it brought one along; else what {@link OriginalLane#shippedIds}
     * says. Null: unknown.
     */
    static OriginalIds numbers(ResourceKey<Level> dimension, Path root) {
        Path old = root == null ? null : folder(dimension, root);
        if (old != null) {
            Path file = old.resolve("level.dat");
            try {
                if (Files.isRegularFile(file)) {
                    long modified = Files.getLastModifiedTime(file).toMillis();
                    Optional<Numbers> known = LISTS.get(file);
                    if (known == null || known.isPresent() && known.get().modified() != modified) {
                        OriginalIds ids = OriginalIds.read(NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap()));
                        known = Optional.of(new Numbers(modified, ids));
                        LISTS.put(file, known);
                    }
                    if (known.get().ids() != null) return known.get().ids();
                }
            } catch (IOException | RuntimeException e) {
                LoggerFactory.getLogger("LegacyConnector/Dimensions").warn("The numbers in {} cannot be read", file, e);
            }
        }
        for (OriginalLane lane : OriginalChunks.lanes()) {
            OriginalIds ids = lane.shippedIds(dimension);
            if (ids != null) return ids;
        }
        return null;
    }
}
