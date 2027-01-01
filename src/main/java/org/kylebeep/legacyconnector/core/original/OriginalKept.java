package org.kylebeep.legacyconnector.core.original;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.ChunkEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Gives a converted chunk back what had nothing here when it was converted, once a mod for it is installed: blocks (with their block entities) where
 * the place is still air, block entities whose block was placed without them, and entities. They go into the chunk as it is read; the kept file is changed only when that chunk has loaded, and the
 * entries are moved to {@code restored} there, so they come back once and are never lost from the file. Stacks need no file: their stand-ins stay
 * in the world ({@link MissingModItem}).
 */
final class OriginalKept {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/OriginalWorld");
    /** Kept file to what it holds once the chunk that was just read with its content has loaded. */
    private static final Map<Path, CompoundTag> PENDING = new ConcurrentHashMap<>();
    static {
        // Do not mark an unloaded chunk restored on disk. The next read must retry it.
        org.kylebeep.legacyconnector.core.WorldStateReset.onServerStopped(PENDING::clear);
    }
    /** Places whose old data was left aside and said so, once a session. */
    private static final java.util.Set<Long> LEFT = ConcurrentHashMap.newKeySet();
    private static final AtomicBoolean LISTENING = new AtomicBoolean();

    private OriginalKept() {}

    /** @param chunk a chunk of this version, as read; the same one comes back when nothing is to be added */
    static CompoundTag restore(CompoundTag chunk, OriginalIds ids, Path keptDir, HolderLookup.Provider registries) {
        if (keptDir == null || !chunk.getString("Status").endsWith("full")) return chunk;
        int chunkX = chunk.getInt("xPos"), chunkZ = chunk.getInt("zPos");
        Path file = keptDir.resolve(OriginalChunks.keptName(chunkX, chunkZ));
        if (!Files.isRegularFile(file)) return chunk;
        try {
            CompoundTag kept = NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap());
            if (!kept.contains("blocks", Tag.TAG_LIST) && !kept.contains("entities", Tag.TAG_LIST) && !kept.contains("blockEntities", Tag.TAG_LIST)) return chunk;
            CompoundTag out = chunk.copy();
            ListTag restored = kept.getList("restored", Tag.TAG_COMPOUND);
            int before = restored.size();
            blocks(out, ids, kept, chunkX, chunkZ, restored, registries);
            entities(out, kept, restored);
            if (restored.size() == before) return chunk;
            kept.put("restored", restored);
            PENDING.put(file, kept);
            listen();
            return out;
        } catch (IOException | RuntimeException e) {
            LOG.error("What was kept of chunk {}, {} of the original world cannot be given back", chunkX, chunkZ, e);
            return chunk;
        }
    }

    private static void blocks(CompoundTag out, OriginalIds ids, CompoundTag kept, int chunkX, int chunkZ, ListTag restored,
            HolderLookup.Provider registries) {
        ListTag blocks = kept.getList("blocks", Tag.TAG_COMPOUND), tiles = kept.getList("blockEntities", Tag.TAG_COMPOUND);
        if (blocks.isEmpty() && tiles.isEmpty()) return;
        Map<BlockPos, BlockState> placed = blocks.isEmpty() ? Map.of() : OriginalChunks.placeInAir(out, ids, blocks, chunkX, chunkZ);
        for (int i = blocks.size() - 1; i >= 0; i--) {
            if (placed.containsKey(OriginalChunks.pos(blocks.getCompound(i)))) restored.add(blocks.remove(i));
        }
        ListTag blockEntities = out.getList("block_entities", Tag.TAG_COMPOUND);
        for (int i = tiles.size() - 1; i >= 0; i--) {
            CompoundTag tile = tiles.getCompound(i);
            BlockState state = placed.get(OriginalChunks.pos(tile));
            CompoundTag hosted = state == null ? late(out, blockEntities, tile, registries)
                    : OriginalChunks.blockEntity(state, OriginalChunks.pos(tile), tile, registries);
            if (hosted == null) continue;
            for (OriginalLane lane : OriginalChunks.lanes()) lane.restored(hosted, tile);
            blockEntities.add(hosted);
            restored.add(tiles.remove(i));
        }
        out.put("block_entities", blockEntities);
    }

    /**
     * A block that was placed while its block entity could not be hosted (its mod had stopped while loading, or a build of the layer did not know the
     * id): it has stood there without its data since. The host for it, when the same kind of block entity is there and nothing has been put into it.
     * What it held instead is dropped: a new one's start values.
     */
    private static CompoundTag late(CompoundTag chunk, ListTag blockEntities, CompoundTag tile, HolderLookup.Provider registries) {
        BlockPos pos = OriginalChunks.pos(tile);
        int at = -1;
        for (int i = 0; i < blockEntities.size() && at < 0; i++) if (OriginalChunks.pos(blockEntities.getCompound(i)).equals(pos)) at = i;
        if (at >= 0) {
            CompoundTag now = blockEntities.getCompound(at);
            if (OriginalChunks.lanes().stream().noneMatch(lane -> lane.untouched(now, tile))) {
                // what is in it now stays, and the old data stays set aside
                if (LEFT.add(pos.asLong())) LOG.info("The {} at {} has been used since the world was converted: it keeps what is in it, and its old data stays in {}",
                        tile.getString("id"), pos.toShortString(), "legacyconnector/original-kept");
                return null;
            }
        }
        BlockState state = OriginalChunks.stateAt(chunk, pos);
        CompoundTag hosted = state == null || state.isAir() ? null : OriginalChunks.hostedBlockEntity(state, pos, tile, registries);
        if (hosted != null && at >= 0) blockEntities.remove(at);
        return hosted;
    }

    private static void entities(CompoundTag out, CompoundTag kept, ListTag restored) {
        ListTag entities = kept.getList("entities", Tag.TAG_COMPOUND), placed = out.getList("entities", Tag.TAG_COMPOUND);
        List<CompoundTag> back = new ArrayList<>();
        for (int i = entities.size() - 1; i >= 0; i--) {
            CompoundTag hosted = OriginalChunks.hostedEntity(entities.getCompound(i));
            if (hosted == null) continue;
            for (OriginalLane lane : OriginalChunks.lanes()) lane.restored(hosted, entities.getCompound(i));
            back.add(hosted);
            restored.add(entities.remove(i));
        }
        if (back.isEmpty()) return;
        placed.addAll(back);
        out.put("entities", placed);
    }

    private static void listen() {
        if (!LISTENING.compareAndSet(false, true)) return;
        NeoForge.EVENT_BUS.addListener((ChunkEvent.Load event) -> {
            if (PENDING.isEmpty() || !(event.getLevel() instanceof ServerLevel level) || !(event.getChunk() instanceof LevelChunk chunk)) return;
            Path file = OriginalChunks.keptDir(level.dimension()).resolve(OriginalChunks.keptName(chunk.getPos().x, chunk.getPos().z));
            // or the game would not save it, and the next read would find the file saying it is back
            if (settle(file)) chunk.setUnsaved(true);
        });
    }

    /** The chunk has loaded with what {@link #restore} added: the file says so. */
    static boolean settle(Path file) {
        CompoundTag kept = PENDING.remove(file);
        if (kept == null) return false;
        try {
            NbtIo.writeCompressed(kept, file);
            return true;
        } catch (IOException e) {
            LOG.error("{} cannot be written; its content may be given back again", file, e);
            return true;
        }
    }
}
