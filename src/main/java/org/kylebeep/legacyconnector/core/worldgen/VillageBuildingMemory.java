package org.kylebeep.legacyconnector.core.worldgen;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/**
 * What one legacy building of a modern village remembers. The old game laid a village out once and kept its components ({@code StructureStart.components},
 * saved with the world): a component drew its look from the village's random when it was made, kept its marks from one chunk to the next ("the chest is
 * made", how many villagers stand) and was taken out of the list when {@code addComponentParts} answered false. Here the modern structure piece holds the
 * place and the box; this holds the rest: the seed the components are made with, the components themselves, and their data as saved with the piece.
 */
public final class VillageBuildingMemory {
    /** Made for one village: the seed of the building and the chunk the village starts in (its structure start is saved there). */
    private record Village(long seed, long start) {}

    public static final Codec<VillageBuildingMemory> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.LONG.fieldOf("seed").forGetter(m -> m.village.seed),
            Codec.LONG.fieldOf("start").forGetter(m -> m.village.start),
            CompoundTag.CODEC.optionalFieldOf("parts").forGetter(m -> Optional.ofNullable(m.saved)))
            .apply(i, (seed, start, parts) -> new VillageBuildingMemory(new Village(seed, start), parts.orElse(null))));

    /** One version's components: how they are made, placed and saved. */
    public interface Parts<C> {
        /** The components, made with this seed (null: the one a building without a village has) and standing on their ground; empty when nothing is built. */
        List<C> make(Long seed);

        /** Whether the component reaches into the chunk being placed. */
        boolean touches(C part);

        /** Places the component's part of the chunk; false when it is to be left out from now on. */
        boolean place(C part);

        /** The component's own data, or null when it cannot be saved. */
        CompoundTag save(C part);

        void load(C part, CompoundTag data);
    }

    /** Null in a piece saved before buildings had a memory: made as they were then, and remembered while the world runs. */
    private final Village village;
    /** The components' data after the last chunk. Written by the workers, read when the piece is saved: a finished tag is only ever replaced. */
    private volatile CompoundTag saved;
    private List<Object> parts;
    private final BoundingBox[] boxes = new BoundingBox[4];
    private int known;

    public VillageBuildingMemory() {
        this(null, null);
    }

    public VillageBuildingMemory(long seed, ChunkPos start) {
        this(new Village(seed, start.pack()), null);
    }

    private VillageBuildingMemory(Village village, CompoundTag saved) {
        this.village = village;
        this.saved = saved;
    }

    /** What the piece saves: empty for one without a village. */
    public Optional<VillageBuildingMemory> toSave() {
        return village == null ? Optional.empty() : Optional.of(this);
    }

    /** The seed the building is made with, or null without a village. */
    public Long seed() {
        return village == null ? null : village.seed;
    }

    /** The footprint in a mode, made once: with a random of its own a building may have a size of its own. */
    public BoundingBox box(int mode, java.util.function.Supplier<BoundingBox> make) {
        synchronized (boxes) { // not the lock of place(): the server thread asks for boxes, a worker may be building
            if ((known & 1 << mode) == 0) {
                boxes[mode] = make.get();
                known |= 1 << mode;
            }
            return boxes[mode];
        }
    }

    /**
     * Places the building's part of one chunk with the components of the chunks before. One chunk at a time: two workers may place neighbouring chunks.
     * False when nothing is built at all.
     */
    @SuppressWarnings("unchecked")
    public synchronized <C> boolean place(WorldGenLevel level, Parts<C> how) {
        if (parts == null) {
            List<Object> made = new ArrayList<>(how.make(seed()));
            if (made.isEmpty()) return false;
            restore(made, how);
            parts = made;
        }
        boolean placed = false;
        for (int n = 0; n < parts.size(); n++) {
            C part = (C) parts.get(n);
            if (part == null || !how.touches(part)) continue;
            if (!how.place(part)) parts.set(n, null);
            placed = true;
        }
        if (placed && village != null) {
            saved = snapshot(how);
            changed(level, ChunkPos.unpack(village.start));
        }
        return true;
    }

    @SuppressWarnings("unchecked")
    private <C> void restore(List<Object> made, Parts<C> how) {
        CompoundTag tag = saved;
        if (tag == null) return;
        ListTag list = org.kylebeep.legacyconnector.core.OldNbt.list(tag, "list", Tag.TAG_COMPOUND);
        if (list.size() != made.size()) return; // the mod makes other pieces now: begun again
        for (int n = 0; n < made.size(); n++) {
            CompoundTag one = list.getCompoundOrEmpty(n);
            if (one.getBooleanOr("off", false)) made.set(n, null);
            else if (org.kylebeep.legacyconnector.core.OldNbt.contains(one, "data", Tag.TAG_COMPOUND)) how.load((C) made.get(n), one.getCompoundOrEmpty("data"));
        }
    }

    @SuppressWarnings("unchecked")
    private <C> CompoundTag snapshot(Parts<C> how) {
        ListTag list = new ListTag();
        for (Object part : parts) {
            CompoundTag one = new CompoundTag();
            if (part == null) {
                one.putBoolean("off", true);
            } else {
                CompoundTag data = how.save((C) part);
                if (data != null) one.put("data", data);
            }
            list.add(one);
        }
        CompoundTag tag = new CompoundTag();
        tag.put("list", list);
        return tag;
    }

    /**
     * A structure start changed after its chunk was made: the chunk has to be written again, or what its pieces remember is lost when it was saved in between
     * (the old game marked the structure's data after every chunk, {@code MapGenStructure.generateStructuresInChunk}).
     */
    static void changed(WorldGenLevel level, ChunkPos start) {
        if (!level.hasChunk(start.x(), start.z())) return;
        org.kylebeep.legacyconnector.core.OldSaving.unsaved(level.getChunk(start.x(), start.z(), net.minecraft.world.level.chunk.status.ChunkStatus.STRUCTURE_STARTS, true), true);
    }
}
