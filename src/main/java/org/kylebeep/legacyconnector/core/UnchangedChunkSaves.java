package org.kylebeep.legacyconnector.core;

import com.mojang.logging.LogUtils;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkSource;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.ChunkDataEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/**
 * Chunks the old games saved though nothing in them had changed. Up to 1.12.2 a chunk was always saved when it was unloaded, and one with an entity in it
 * every 600 ticks and when the world closed. Up to 1.16.5 a chunk that had an entity in it when it was last saved was saved again whenever the game got to it,
 * at the unload too. Mods that keep data of their own for a chunk and write it in the saving event count on that and never mark the chunk. Today only a
 * changed chunk is saved, and what such a mod had counted since was gone.
 *
 * <p>For all these versions alike, and a little more often than some of them did: every chunk when it is unloaded, and those with an entity (a player too)
 * every 600 ticks. When the world closes every chunk is unloaded. The marking with entities waits until a mod for one of them listens to a chunk's data.
 *
 * <p>A chunk with a hosted legacy tile entity ({@link Tile}) is saved when it is unloaded in any case: up to 1.12.2 a tile entity's fields reached the disk
 * without {@code markDirty}, and many mods never call it for some of them.
 *
 * <p>An unloaded chunk was marked as such, then came the unload event, then the saving event, and that was the end of it. Mods count on that too: in the
 * saving event of a chunk that is no longer loaded they write their data and drop it. The game still works this way. C2ME saves the chunk before the unload
 * event, and when a player comes back meanwhile it keeps the chunk and posts nothing more: the mod's data was gone, and the next save wrote the chunk without
 * it. So a chunk saved before its unload event counts as loaded in that saving event, and once the unload event has come the mods get the saving event of an
 * unloaded chunk after it, as in their game; what they write in that one is what was saved already.
 */
public final class UnchangedChunkSaves {
    private static final int EVERY = 600;
    private static volatile boolean listening;
    private static boolean ticking;
    /** The chunk whose saving event this thread is in. */
    private static final ThreadLocal<LevelChunk> SAVED = new ThreadLocal<>();
    /** Chunks marked as unloaded whose unload event has not come yet; true for one that was saved already. */
    private static final Map<LevelChunk, Boolean> LEAVING = Collections.synchronizedMap(new WeakHashMap<>());

    private UnchangedChunkSaves() {}

    /** A modern block entity that hosts a tile entity of a version up to 1.12.2. */
    public interface Tile {}

    public static synchronized void listen() {
        listening = true;
        if (ticking) return;
        ticking = true;
        NeoForge.EVENT_BUS.addListener((LevelTickEvent.Post e) -> {
            if (e.getLevel() instanceof ServerLevel level && level.getServer().getTickCount() % EVERY == 0) mark(level);
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, UnchangedChunkSaves::saves);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, UnchangedChunkSaves::saved);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (ChunkEvent.Unload e) -> {
            // still marked as loaded if a listener of the saving event threw
            if (e.getChunk() instanceof LevelChunk chunk && LEAVING.containsKey(chunk)) chunk.loaded = false;
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (ChunkEvent.Unload e) -> {
            if (e.getChunk() instanceof LevelChunk chunk) unloaded(chunk);
        });
    }

    static void saves(ChunkDataEvent.Save event) {
        ChunkAccess chunk = event.getChunk() instanceof ImposterProtoChunk p ? p.getWrapped() : event.getChunk();
        if (!(chunk instanceof LevelChunk levelChunk)) {
            SAVED.remove();
            return;
        }
        SAVED.set(levelChunk);
        if (LEAVING.replace(levelChunk, true) != null) levelChunk.loaded = true;
    }

    private static void saved(ChunkDataEvent.Save event) {
        LevelChunk chunk = SAVED.get();
        SAVED.remove();
        if (chunk != null && LEAVING.containsKey(chunk)) chunk.loaded = false;
    }

    /** After the unload event: a chunk that was saved before it is saved for the mods once more, now as an unloaded one. The tag goes nowhere. */
    private static void unloaded(LevelChunk chunk) {
        if (!Boolean.TRUE.equals(LEAVING.remove(chunk))) return;
        CompoundTag data = new CompoundTag();
        data.putInt("xPos", chunk.getPos().x);
        data.putInt("zPos", chunk.getPos().z);
        data.putString("Status", "minecraft:full");
        try {
            NeoForge.EVENT_BUS.post(new ChunkDataEvent.Save(chunk, chunk.getLevel(), data));
        } catch (Exception e) {
            // the game does the same with what a listener throws while a chunk is saved
            LogUtils.getLogger().error("A mod failed to let go of the data of the unloaded chunk {}", chunk.getPos(), e);
        }
    }

    /**
     * Whether {@code pos} is the chunk this thread is saving and it stays in the world. Up to 1.16.5 a loaded chunk was saved every five minutes, and a mod that
     * keeps data of its own for it asks in the saving event whether the chunk still ticks: if not, it takes this for the save of the unload and drops the data.
     * Today every changed chunk is saved within seconds, also one at the edge of the view that is loaded and does not tick, and the data was gone while the
     * chunk was still there.
     */
    public static boolean savedAndStays(ChunkSource source, ChunkPos pos) {
        LevelChunk chunk = SAVED.get();
        return chunk != null && chunk.loaded && chunk.getPos().equals(pos) && chunk.getLevel().getChunkSource() == source;
    }

    /**
     * From {@code LevelChunk.setLoaded(false)}, the first step of an unload. The unload event is too late: the game posts it before it saves the chunk, but
     * C2ME after that.
     */
    public static void unloading(LevelChunk chunk) {
        if (!(chunk.getLevel() instanceof ServerLevel) || !listening && !holdsTile(chunk)) return;
        chunk.setUnsaved(true);
        if (listening && chunk.loaded) LEAVING.put(chunk, false); // one that never became part of the world gets no unload event from C2ME
    }

    /** From {@code LevelChunk.setLoaded(true)}: also C2ME taking back an unload. */
    public static void loading(LevelChunk chunk) {
        LEAVING.remove(chunk);
    }

    /** An unfinished chunk goes and is saved next: also an unchanged one, once a mod listens, as {@link #unloading} does for a finished one. */
    static void leaving(ChunkAccess chunk) {
        if (listening && chunk instanceof net.minecraft.world.level.chunk.ProtoChunk && chunk.getPersistedStatus().isOrAfter(net.minecraft.world.level.chunk.status.ChunkStatus.NOISE)) chunk.setUnsaved(true);
    }

    private static boolean holdsTile(LevelChunk chunk) {
        for (var tile : chunk.getBlockEntities().values()) if (tile instanceof Tile) return true;
        return false;
    }

    /**
     * Hands the saving event to mods for 1.12.2 and older. Their game took a chunk for unchanged once the event was over, today's does so before it: a chunk
     * its mod marks in there was saved a second time right after its unload, when the mod had already dropped what it knew of it.
     */
    public static void saving(ChunkAccess chunk, Runnable event) {
        boolean unsaved = chunk.isUnsaved();
        try {
            event.run();
        } finally {
            if (!unsaved) chunk.setUnsaved(false);
        }
    }

    /**
     * Before an old mod's {@code saveAllWorlds} or {@code saveAllChunks(true)}. Up to 1.12.2 that wrote every changed chunk at once, and those with an entity,
     * and each write asked the mods for their data. Today's save passes over a chunk that was written in the last ten seconds.
     */
    public static void beforeFullSave(ServerLevel level) {
        if (level.noSave) return;
        if (listening) mark(level);
        level.getChunkSource().chunkMap.chunkSaveCooldowns.clear();
    }

    static boolean listening() {
        return listening;
    }

    static void forget() {
        listening = false;
        SAVED.remove();
        LEAVING.clear();
    }

    private static void mark(ServerLevel level) {
        for (Entity entity : level.getAllEntities()) {
            if (entity == null) continue;
            var at = entity.chunkPosition();
            LevelChunk chunk = level.getChunkSource().getChunkNow(at.x, at.z);
            if (chunk != null) chunk.setUnsaved(true);
        }
    }
}
