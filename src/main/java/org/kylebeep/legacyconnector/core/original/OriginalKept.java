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
    /** Places whose old data was left aside and said so, once a session. */
    private static final java.util.Set<Long> LEFT = ConcurrentHashMap.newKeySet();
    private static final AtomicBoolean LISTENING = new AtomicBoolean();

    private OriginalKept() {}

    /** @param chunk a chunk of this version, as read; the same one comes back when nothing is to be added */
    static CompoundTag restore(CompoundTag chunk, OriginalIds ids, Path keptDir, HolderLookup.Provider registries) {
        if (keptDir == null || !chunk.getStringOr("Status", "").endsWith("full")) return chunk;
        int chunkX = chunk.getIntOr("xPos", 0), chunkZ = chunk.getIntOr("zPos", 0);
        Path file = keptDir.resolve(OriginalChunks.keptName(chunkX, chunkZ));
        if (!Files.isRegularFile(file)) return chunk;
        try {
            CompoundTag kept = NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap());
            if (!org.kylebeep.legacyconnector.core.OldNbt.contains(kept, "blocks", Tag.TAG_LIST) && !org.kylebeep.legacyconnector.core.OldNbt.contains(kept, "entities", Tag.TAG_LIST) && !org.kylebeep.legacyconnector.core.OldNbt.contains(kept, "blockEntities", Tag.TAG_LIST)) return chunk;
            CompoundTag out = chunk.copy();
            ListTag restored = org.kylebeep.legacyconnector.core.OldNbt.list(kept, "restored", Tag.TAG_COMPOUND);
            int before = restored.size();
            blocks(out, ids, kept, chunkX, chunkZ, restored);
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

    private static void blocks(CompoundTag out, OriginalIds ids, CompoundTag kept, int chunkX, int chunkZ, ListTag restored) {
        ListTag blocks = org.kylebeep.legacyconnector.core.OldNbt.list(kept, "blocks", Tag.TAG_COMPOUND), tiles = org.kylebeep.legacyconnector.core.OldNbt.list(kept, "blockEntities", Tag.TAG_COMPOUND);
        if (blocks.isEmpty() && tiles.isEmpty()) return;
        Map<BlockPos, BlockState> placed = blocks.isEmpty() ? Map.of() : OriginalChunks.placeInAir(out, ids, blocks, chunkX, chunkZ);
        for (int i = blocks.size() - 1; i >= 0; i--) {
            if (placed.containsKey(OriginalChunks.pos(blocks.getCompoundOrEmpty(i)))) restored.add(blocks.remove(i));
        }
        ListTag blockEntities = org.kylebeep.legacyconnector.core.OldNbt.list(out, "block_entities", Tag.TAG_COMPOUND);
        for (int i = tiles.size() - 1; i >= 0; i--) {
            CompoundTag tile = tiles.getCompoundOrEmpty(i);
            BlockState state = placed.get(OriginalChunks.pos(tile));
            CompoundTag hosted = state == null ? late(out, blockEntities, tile) : OriginalChunks.blockEntity(state, OriginalChunks.pos(tile), tile);
            if (hosted == null) continue;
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
    private static CompoundTag late(CompoundTag chunk, ListTag blockEntities, CompoundTag tile) {
        BlockPos pos = OriginalChunks.pos(tile);
        int at = -1;
        for (int i = 0; i < blockEntities.size() && at < 0; i++) if (OriginalChunks.pos(blockEntities.getCompoundOrEmpty(i)).equals(pos)) at = i;
        if (at >= 0) {
            CompoundTag now = blockEntities.getCompoundOrEmpty(at);
            if (OriginalChunks.lanes().stream().noneMatch(lane -> lane.untouched(now, tile))) {
                // what is in it now stays, and the old data stays set aside
                if (LEFT.add(pos.asLong())) LOG.info("The {} at {} has been used since the world was converted: it keeps what is in it, and its old data stays in {}",
                        tile.getStringOr("id", ""), pos.toShortString(), "legacyconnector/original-kept");
                return null;
            }
        }
        BlockState state = OriginalChunks.stateAt(chunk, pos);
        CompoundTag hosted = state == null || state.isAir() ? null : OriginalChunks.hostedBlockEntity(state, pos, tile);
        if (hosted != null && at >= 0) blockEntities.remove(at);
        return hosted;
    }

    private static void entities(CompoundTag out, CompoundTag kept, ListTag restored) {
        ListTag entities = org.kylebeep.legacyconnector.core.OldNbt.list(kept, "entities", Tag.TAG_COMPOUND), placed = org.kylebeep.legacyconnector.core.OldNbt.list(out, "entities", Tag.TAG_COMPOUND);
        List<CompoundTag> back = new ArrayList<>();
        for (int i = entities.size() - 1; i >= 0; i--) {
            CompoundTag hosted = OriginalChunks.hostedEntity(entities.getCompoundOrEmpty(i));
            if (hosted == null) continue;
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
