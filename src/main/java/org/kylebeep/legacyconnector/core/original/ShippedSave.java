package org.kylebeep.legacyconnector.core.original;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.kylebeep.legacyconnector.core.LiveRegions;
import org.slf4j.LoggerFactory;

/**
 * A saved world a mod brings along for one of its dimensions (a dungeon zipped in its jar) and puts into that dimension's folder of the old game,
 * {@code <world>/DIM7}, while the game runs. The dimension stays where it is; a chunk it does not have, or has without a single block, is read from
 * there. Nothing there is written, moved or kept open, so the mod may put it there at any time and replace it. A chunk that was taken over carries a
 * mark and is read from the dimension's own folder from then on, so each is taken over once, whatever is dug away in it later.
 *
 * <p>A chunk without the mark was made by the dimension's own generator before its save could be read. The mod may have put something into the empty land
 * since (a chest it fills, at the place where its save has that chest). Such a chunk is taken over as long as the save has the same block wherever the chunk
 * has one; its own blocks and what is in them stay as they are, an emptied chest stays empty. With anything else in it, it is somebody's building and is
 * left alone. What was taken out of the empty land altogether leaves no trace there: a chest that was broken comes back once, as the save has it.</p>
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
    /** Chunks with something in them that the mod's save does not have: not asked again while the level is open. */
    private final java.util.Set<Long> built = ConcurrentHashMap.newKeySet();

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

    /**
     * Makes the dimension's folder of the old game, as Forge did for every dimension before anybody joined: a mod that unpacks files straight into it
     * fails without.
     */
    public static void makeFolder(ResourceKey<Level> dimension, Path root) {
        if (dimension.location().getNamespace().equals("minecraft")) return;
        Path old = folder(dimension, root);
        if (old == null) return;
        try {
            Files.createDirectories(old);
        } catch (IOException e) {
            LoggerFactory.getLogger("LegacyConnector/Dimensions").warn("The folder {} of dimension {} cannot be made", old, dimension.location(), e);
        }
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
     * The chunk to convert and then to give to {@link #taken}, for {@code own}, what the dimension itself has saved; null when {@code own} stands.
     */
    public CompoundTag instead(ChunkPos pos, Optional<CompoundTag> own) {
        if (own.isPresent() && (own.get().contains("Level", Tag.TAG_COMPOUND) || own.get().getCompound(ATTACHMENTS).contains(MARK_KEY))) return null;
        if (built.contains(pos.toLong())) return null;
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

    /**
     * The converted chunk of the mod's save as it takes the place of {@code own}: with the mark, and with every block and block entity {@code own} has. Null
     * when {@code own} has a block that is not in the save: it stands.
     */
    public CompoundTag taken(ChunkPos pos, Optional<CompoundTag> own, CompoundTag converted) {
        if (own.isPresent() && !join(own.get(), converted)) {
            built.add(pos.toLong());
            return null;
        }
        CompoundTag attachments = converted.getCompound(ATTACHMENTS);
        attachments.putBoolean(MARK_KEY, true);
        converted.put(ATTACHMENTS, attachments);
        return converted;
    }

    /** Puts what stands in {@code own} into {@code save}; false when it cannot be told that all of it is in the save too. */
    private static boolean join(CompoundTag own, CompoundTag save) {
        ListTag sections = own.getList("sections", Tag.TAG_COMPOUND), into = save.getList("sections", Tag.TAG_COMPOUND);
        ListTag all = save.getList("block_entities", Tag.TAG_COMPOUND);
        for (int i = 0; i < sections.size(); i++) {
            CompoundTag section = sections.getCompound(i);
            if (onlyAir(section)) continue;
            var mine = states(section);
            CompoundTag there = null;
            for (int k = 0; k < into.size(); k++) if (into.getCompound(k).getByte("Y") == section.getByte("Y")) there = into.getCompound(k);
            var theirs = there == null ? null : states(there);
            int height = section.getByte("Y") << 4;
            if (mine == null || theirs == null) return false;
            for (int at = 0; at < 4096; at++) {
                int x = at & 15, y = at >> 8, z = at >> 4 & 15;
                BlockState state = mine.get(x, y, z);
                if (state.isAir()) continue;
                if (!theirs.get(x, y, z).is(state.getBlock())) return false;
                theirs.getAndSetUnchecked(x, y, z, state);
                // what the save has in it is for its own block, not for the one that stands here
                all.removeIf(other -> {
                    BlockPos pos = OriginalChunks.pos((CompoundTag) other);
                    return (pos.getX() & 15) == x && pos.getY() == height + y && (pos.getZ() & 15) == z;
                });
            }
            there.put("block_states", OriginalChunks.STATES.encodeStart(NbtOps.INSTANCE, theirs).getOrThrow());
        }
        all.addAll(own.getList("block_entities", Tag.TAG_COMPOUND).copy());
        save.put("block_entities", all);
        CompoundTag attachments = save.getCompound(ATTACHMENTS);
        attachments.merge(own.getCompound(ATTACHMENTS));
        save.put(ATTACHMENTS, attachments);
        return true;
    }

    /** The blocks of a section of a saved chunk of today, or null when they cannot be read, as when a mod is gone. */
    private static PalettedContainer<BlockState> states(CompoundTag section) {
        if (!section.contains("block_states", Tag.TAG_COMPOUND)) return null;
        return OriginalChunks.STATES.parse(NbtOps.INSTANCE, section.getCompound("block_states")).result().orElse(null);
    }

    private static boolean onlyAir(CompoundTag section) {
        ListTag palette = section.getCompound("block_states").getList("palette", Tag.TAG_COMPOUND);
        for (int p = 0; p < palette.size(); p++) if (!AIR.contains(palette.getCompound(p).getString("Name"))) return false;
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
