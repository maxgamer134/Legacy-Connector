package org.kylebeep.legacyconnector.core;

import java.util.function.Consumer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.neoforged.neoforge.event.level.ChunkDataEvent;

/**
 * The {@code Level} tag of a chunk's data in Forge's chunk data events. Up to 1.17.1 the game kept the chunk in it, its position first of all, and mods read
 * that there and put their own tags beside it or in it. Today all of it lies in the root. Without {@code Level} a mod read position 0, 0 for every chunk, and
 * what it put into the tag it was given went nowhere.
 *
 * <p>What a mod put into {@code Level} is saved there; the game does not look at the name.
 */
public final class ChunkLevelTag {
    static final String LEVEL = "Level";
    private static final String[] NUMBERS = {"xPos", "zPos", "LastUpdate", "InhabitedTime"};

    private ChunkLevelTag() {}

    /**
     * The tag a chunk is read from, as this reading's own. The game reads a chunk that is still waiting to be written from a copy, but C2ME gives out the very
     * tag another thread is writing: {@code Level} put into it for the loading event broke that off, and what had been saved last never reached the disk.
     * What is not the game's own is copied, as a mod may keep what it gets and go on changing it, and so are the block entities: {@link #during} hands them to
     * mods as {@code TileEntities}, and a mod's block entity may keep the tag it is read from. The rest is only read.
     */
    public static CompoundTag own(CompoundTag read) {
        CompoundTag own = new CompoundTag();
        for (String key : read.getAllKeys()) {
            Tag value = read.get(key);
            own.put(key, OldChunkFormat.TODAYS.contains(key) && !key.equals("block_entities") ? value : value.copy());
        }
        return own;
    }

    /** Hands {@code root} to listeners of 1.12.2 and older with {@code Level} in it, and leaves only what they put into that. */
    public static void during(CompoundTag root, Consumer<CompoundTag> listeners) {
        fill(root);
        try {
            listeners.accept(root);
        } finally {
            if (root.get(LEVEL) instanceof CompoundTag left) {
                for (String key : NUMBERS) left.remove(key);
                for (String key : new String[] {"TerrainPopulated", "LightPopulated", "TileEntities"}) left.remove(key);
                if (left.isEmpty()) root.remove(LEVEL);
            }
        }
    }

    private static void fill(CompoundTag root) {
        CompoundTag level = open(root);
        boolean populated = !root.contains("Status", Tag.TAG_STRING) || ChunkStatus.byName(root.getString("Status")).isOrAfter(ChunkStatus.INITIALIZE_LIGHT);
        level.putBoolean("TerrainPopulated", populated);
        level.putBoolean("LightPopulated", root.getBoolean("isLightOn"));
        // the list itself: what a mod changes in it before the block entities are made counts
        if (root.get("block_entities") instanceof Tag tiles) level.put("TileEntities", tiles);
    }

    /**
     * What {@code AnvilChunkLoader.loadChunk__Async} gave beside the chunk: the data it was read from. A mod that loads a chunk this way posts the loading event
     * with it, and with an empty tag the listeners took what they had kept of the chunk for gone.
     */
    public static CompoundTag saved(net.minecraft.server.level.ServerLevel level, int x, int z) {
        return saved(level.getChunkSource().chunkMap.read(new net.minecraft.world.level.ChunkPos(x, z)).join().orElseGet(CompoundTag::new));
    }

    static CompoundTag saved(CompoundTag read) {
        CompoundTag root = own(read);
        fill(root);
        return root;
    }

    /** Whether the layer itself puts {@code key} into {@code Level}. */
    static boolean isOurs(String key) {
        for (String number : NUMBERS) if (key.equals(number)) return true;
        return key.equals("TerrainPopulated") || key.equals("LightPopulated") || key.equals("TileEntities");
    }

    private static CompoundTag open(CompoundTag root) {
        CompoundTag level = root.getCompound(LEVEL);
        root.put(LEVEL, level);
        for (String key : NUMBERS) if (root.get(key) instanceof Tag number) level.put(key, number.copy());
        return level;
    }

    /** {@code ChunkDataEvent.getData()} of a mod for 1.13 to 1.17.1. The four numbers stay in the save, as nothing tells when the last such mod has written. */
    public static CompoundTag data(ChunkDataEvent event) {
        CompoundTag root = event.getData();
        open(root);
        return root;
    }

    /**
     * The same for a mod for 1.16.5, whose game also saved chunks nothing had changed in ({@link UnchangedChunkSaves}). That starts with the first chunk such
     * a mod reads or writes; for a mod that only listens to the saving event it starts with the first chunk saved, and what it changed before that without
     * marking the chunk can still be lost.
     */
    public static CompoundTag data1165(ChunkDataEvent event) {
        UnchangedChunkSaves.listen();
        if (event instanceof ChunkDataEvent.Save save) UnchangedChunkSaves.saves(save); // the very first one is over for the listener that does this
        return data(event);
    }

    /** The same for a mod for 1.13 to 1.15.2: Forge gave the saving event the root, but the loading one {@code Level} itself (the root since 1.16). */
    public static CompoundTag dataTo1152(ChunkDataEvent event) {
        CompoundTag root = data1165(event);
        return event instanceof ChunkDataEvent.Load ? root.getCompound(LEVEL) : root;
    }

    // a mod's call names the event class it listens to, and the translated call asks for a helper that takes exactly that class

    public static CompoundTag data(ChunkDataEvent.Load event) {
        return data((ChunkDataEvent) event);
    }

    public static CompoundTag data(ChunkDataEvent.Save event) {
        return data((ChunkDataEvent) event);
    }

    public static CompoundTag data1165(ChunkDataEvent.Load event) {
        return data1165((ChunkDataEvent) event);
    }

    public static CompoundTag data1165(ChunkDataEvent.Save event) {
        return data1165((ChunkDataEvent) event);
    }

    public static CompoundTag dataTo1152(ChunkDataEvent.Load event) {
        return dataTo1152((ChunkDataEvent) event);
    }

    public static CompoundTag dataTo1152(ChunkDataEvent.Save event) {
        return dataTo1152((ChunkDataEvent) event);
    }
}
