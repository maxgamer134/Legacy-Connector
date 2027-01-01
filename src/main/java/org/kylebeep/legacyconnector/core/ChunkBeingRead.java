package org.kylebeep.legacyconnector.core;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.chunk.LevelChunk;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The finished chunk whose saved data the old mods are told of right now ({@code ChunkDataEvent.Load}). In 1.7.10 and 1.12.2 its tile entities were made by
 * then, and a mod put others in their place: Forge Multipart saves every block of parts as a plain holder of data and makes the real one in this event. The
 * present game makes them when the chunk enters the world, which is later. So they are made when a mod looks at them here; what it puts into the chunk's map
 * stays as it is, and {@code validate()} of the others, which may look around in the world, waits until the chunk is there.
 */
public final class ChunkBeingRead {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/TileEntity");
    /** Reading one chunk may make the server read another. */
    private static final ThreadLocal<LevelChunk> NOW = new ThreadLocal<>();

    /** A chunk, which keeps what is to be told of it when it was read on another thread than the server's. */
    public interface Untold {
        void legacyconnector$tellLater(Runnable mods);
    }

    private ChunkBeingRead() {}

    /**
     * Tells the mods. C2ME reads chunks on threads of its own, where neither a mod's handler nor its tile entities may run: for a finished chunk they are told
     * on the server's thread then, before the chunk enters the world ({@code ChunkBeingReadMixin}).
     */
    public static void tell(Level level, ChunkAccess read, Runnable mods) {
        LevelChunk chunk = whole(read);
        if (chunk != null && level instanceof ServerLevel server && server.getServer() != null && !server.getServer().isSameThread()
                && chunk instanceof Untold later) {
            later.legacyconnector$tellLater(mods);
            return;
        }
        during(chunk, mods);
    }

    public static void during(LevelChunk chunk, Runnable mods) {
        LevelChunk outer = NOW.get();
        NOW.set(chunk);
        try {
            mods.run();
        } finally {
            if (outer == null) NOW.remove();
            else NOW.set(outer);
        }
    }

    private static LevelChunk whole(ChunkAccess chunk) {
        return chunk instanceof ImposterProtoChunk read ? read.getWrapped() : chunk instanceof LevelChunk whole ? whole : null;
    }

    /** Whether the mods are being told of this chunk, by the thread that asks. */
    public static boolean is(ChunkAccess chunk) {
        LevelChunk now = NOW.get();
        return now != null && now == whole(chunk);
    }

    /** Whether the block entity stands in that chunk. */
    public static boolean holds(BlockEntity tile) {
        LevelChunk now = NOW.get();
        return now != null && now.getLevel() == tile.getLevel() && now.getPos().x == tile.getBlockPos().getX() >> 4 && now.getPos().z == tile.getBlockPos().getZ() >> 4;
    }

    /** A mod looks at the chunk's tile entities: they are made, as the game does a moment later. */
    public static void makeTiles(ChunkAccess chunk) {
        if (!is(chunk)) return;
        try {
            whole(chunk).runPostLoad();
        } catch (RuntimeException | LinkageError e) {
            LOG.error("The block entities of chunk {} could not be made for the mods that read its data", chunk.getPos(), e);
        }
    }

    /** What the disk had at the place, or null. */
    public static BlockEntity tile(ChunkAccess chunk, BlockPos pos) {
        makeTiles(chunk);
        return whole(chunk).getBlockEntities().get(pos);
    }

    /** A mod took it out of the chunk's map. ({@code removeBlockEntity} does nothing before the chunk is in the world.) */
    public static void remove(ChunkAccess chunk, BlockPos pos) {
        makeTiles(chunk);
        BlockEntity gone = whole(chunk).getBlockEntities().remove(pos);
        if (gone != null) gone.setRemoved();
    }
}
