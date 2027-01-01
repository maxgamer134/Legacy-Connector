package org.kylebeep.legacyconnector.core.original;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Gives a converted chunk back what had nothing here when it was converted, once a mod for it is installed: blocks (with their block entities) where
 * the place is still air, block entities whose block was placed without them, and entities. They go into the chunk as it is read. In the kept file an entry
 * moves to {@code restored} only once the world is known to have it on disk, so that it comes back exactly once, also when the game stops in between:
 * <ul>
 * <li>Blocks and block entities are saved with the chunk. Each giving has a number. The entries given carry it in the file, the chunk carries it as an
 * attachment ({@link #GIVEN}). A chunk read without that number was not saved since: it gets them again. One read with it has them.</li>
 * <li>Entities are saved apart from the chunk, and may have gone elsewhere by then. Their entries move when a save that holds them has been written, or the
 * first save of a level after they were gone for good. Until then the same entity, by its UUID, is not given twice in a session, and of two with one UUID the game
 * loads only one.</li>
 * </ul>
 * Stacks need no file: their stand-ins stay in the world ({@link MissingModItem}).
 */
public final class OriginalKept {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/OriginalWorld");
    /** On an entry in the kept file: the number of the giving that put it into the chunk. */
    private static final String GIVING = "giving";
    /** The attachment of a chunk, and its place in the saved chunk: the number of the last giving it holds. */
    private static final String GIVEN = "kept_given", ATTACHMENTS = "neoforge:attachments", GIVEN_KEY = "legacyconnector:" + GIVEN;
    private static Supplier<AttachmentType<Integer>> type;

    /** Kept files whose chunk was read with something added: when it loads it has to be saved. */
    private static final Set<Path> ADDED = ConcurrentHashMap.newKeySet();
    /** Entities in chunks that were read, and those that have come into a level since, with their kept file. */
    private static final Map<UUID, Path> OFFERED = new ConcurrentHashMap<>(), MADE = new ConcurrentHashMap<>();
    /** Those of {@link #MADE} that are gone for good, or left with a player who rode them and is saved with them. */
    private static final Set<UUID> GONE = ConcurrentHashMap.newKeySet();
    private static final Object[] LOCKS = new Object[64];
    static {
        java.util.Arrays.setAll(LOCKS, i -> new Object());
        org.kylebeep.legacyconnector.core.WorldStateReset.onServerStopped(OriginalKept::newSession);
    }
    /** Places whose old data was left aside and said so, once a session. */
    private static final Set<Long> LEFT = ConcurrentHashMap.newKeySet();
    private static final AtomicBoolean LISTENING = new AtomicBoolean();

    private OriginalKept() {}

    public static void register(DeferredRegister<AttachmentType<?>> types) {
        type = types.register(GIVEN, () -> AttachmentType.builder(() -> 0).serialize(com.mojang.serialization.Codec.INT).build());
    }

    /** Nothing of a session counts for the next one: what is not in the kept file, or saved, has not happened. */
    static void newSession() {
        ADDED.clear();
        OFFERED.clear();
        MADE.clear();
        GONE.clear();
    }

    private static Object lock(Path file) {
        return LOCKS[Math.floorMod(file.hashCode(), LOCKS.length)];
    }

    /** @param chunk a chunk of this version, as read; the same one comes back when nothing is to be added */
    static CompoundTag restore(CompoundTag chunk, OriginalIds ids, Path keptDir, HolderLookup.Provider registries) {
        if (keptDir == null || !chunk.getString("Status").endsWith("full")) return chunk;
        int chunkX = chunk.getInt("xPos"), chunkZ = chunk.getInt("zPos");
        Path file = keptDir.resolve(OriginalChunks.keptName(chunkX, chunkZ));
        if (!Files.isRegularFile(file)) return chunk;
        synchronized (lock(file)) {
            try {
                CompoundTag kept = NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap());
                if (!kept.contains("blocks", Tag.TAG_LIST) && !kept.contains("entities", Tag.TAG_LIST) && !kept.contains("blockEntities", Tag.TAG_LIST)) return chunk;
                CompoundTag asRead = kept.copy(), out = chunk.copy();
                int given = chunk.getCompound(ATTACHMENTS).getInt(GIVEN_KEY);
                int giving = Math.max(given + 1, Math.max(settle(kept, "blocks", given), settle(kept, "blockEntities", given)));
                boolean blocks = blocks(out, ids, kept, chunkX, chunkZ, giving);
                List<UUID> entities = entities(out, kept, file);
                if (blocks) {
                    CompoundTag attachments = out.getCompound(ATTACHMENTS);
                    attachments.putInt(GIVEN_KEY, giving);
                    out.put(ATTACHMENTS, attachments);
                }
                // the file first: a chunk with a number the file does not know would say nothing of what it was given
                if (!kept.equals(asRead)) write(kept, file);
                if (!blocks && entities.isEmpty()) return chunk;
                for (UUID entity : entities) OFFERED.put(entity, file);
                if (blocks) ADDED.add(file);
                listen();
                return out;
            } catch (IOException | RuntimeException e) {
                LOG.error("What was kept of chunk {}, {} of the original world cannot be given back", chunkX, chunkZ, e);
                return chunk;
            }
        }
    }

    /**
     * The entries the chunk was saved with move to {@code restored}; those of a giving that never reached the disk are as if not given.
     *
     * @return the highest number of such a giving, 0 for none
     */
    private static int settle(CompoundTag kept, String list, int given) {
        ListTag entries = kept.getList(list, Tag.TAG_COMPOUND), restored = kept.getList("restored", Tag.TAG_COMPOUND);
        int open = 0;
        for (int i = entries.size() - 1; i >= 0; i--) {
            CompoundTag entry = entries.getCompound(i);
            int giving = entry.getInt(GIVING);
            if (giving == 0) continue;
            entry.remove(GIVING);
            if (giving <= given) restored.add(entries.remove(i));
            else open = Math.max(open, giving);
        }
        if (!restored.isEmpty()) kept.put("restored", restored);
        return open;
    }

    /** Written beside and moved into place: a stop in the middle leaves the file as it was. */
    static void write(CompoundTag kept, Path file) throws IOException {
        Path part = file.resolveSibling(file.getFileName() + ".part");
        NbtIo.writeCompressed(kept, part);
        try {
            Files.move(part, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (java.nio.file.AtomicMoveNotSupportedException e) {
            Files.move(part, file, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    /** @return whether something was added */
    private static boolean blocks(CompoundTag out, OriginalIds ids, CompoundTag kept, int chunkX, int chunkZ, int giving) {
        ListTag blocks = kept.getList("blocks", Tag.TAG_COMPOUND), tiles = kept.getList("blockEntities", Tag.TAG_COMPOUND);
        if (blocks.isEmpty() && tiles.isEmpty()) return false;
        boolean added = false;
        Map<BlockPos, BlockState> placed = blocks.isEmpty() ? Map.of() : OriginalChunks.placeInAir(out, ids, blocks, chunkX, chunkZ);
        for (int i = 0; i < blocks.size(); i++) {
            if (!placed.containsKey(OriginalChunks.pos(blocks.getCompound(i)))) continue;
            blocks.getCompound(i).putInt(GIVING, giving);
            added = true;
        }
        ListTag blockEntities = out.getList("block_entities", Tag.TAG_COMPOUND);
        for (int i = tiles.size() - 1; i >= 0; i--) {
            CompoundTag tile = tiles.getCompound(i);
            BlockState state = placed.get(OriginalChunks.pos(tile));
            CompoundTag data = tile.copy(); // the host may keep it, and the entry gets a number
            CompoundTag hosted = state == null ? late(out, blockEntities, data) : OriginalChunks.blockEntity(state, OriginalChunks.pos(tile), data);
            if (hosted == null) continue;
            for (OriginalLane lane : OriginalChunks.lanes()) lane.restored(hosted, tile);
            blockEntities.add(hosted);
            tile.putInt(GIVING, giving);
            added = true;
        }
        if (added) out.put("block_entities", blockEntities);
        return added;
    }

    /**
     * A block that was placed while its block entity could not be hosted (its mod had stopped while loading, or a build of the layer did not know the
     * id): it has stood there without its data since. The host for it, when the same kind of block entity is there and nothing has been put into it.
     * What it held instead is dropped: a new one's start values.
     */
    private static CompoundTag late(CompoundTag chunk, ListTag blockEntities, CompoundTag tile) {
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
        CompoundTag hosted = state == null || state.isAir() ? null : OriginalChunks.hostedBlockEntity(state, pos, tile);
        if (hosted != null && at >= 0) blockEntities.remove(at);
        return hosted;
    }

    /** @return the UUIDs of those added */
    private static List<UUID> entities(CompoundTag out, CompoundTag kept, Path file) {
        ListTag entities = kept.getList("entities", Tag.TAG_COMPOUND), placed = out.getList("entities", Tag.TAG_COMPOUND);
        List<UUID> back = new ArrayList<>();
        for (int i = entities.size() - 1; i >= 0; i--) {
            CompoundTag entity = entities.getCompound(i);
            UUID id = id(entity, file);
            if (MADE.containsKey(id)) continue; // it is in the world, or was in this session, and no save has it yet
            CompoundTag hosted = OriginalChunks.hostedEntity(entity);
            if (hosted == null) continue;
            for (OriginalLane lane : OriginalChunks.lanes()) lane.restored(hosted, entity);
            hosted.putUUID("UUID", id);
            placed.add(hosted);
            back.add(id);
        }
        if (!back.isEmpty()) out.put("entities", placed);
        return back;
    }

    /** The UUID the entity was saved with, in either form; for one without, always the same. */
    private static UUID id(CompoundTag entity, Path file) {
        if (entity.hasUUID("UUID")) return entity.getUUID("UUID");
        if (entity.contains("UUIDMost", Tag.TAG_ANY_NUMERIC) && entity.contains("UUIDLeast", Tag.TAG_ANY_NUMERIC)) return new UUID(entity.getLong("UUIDMost"), entity.getLong("UUIDLeast"));
        return UUID.nameUUIDFromBytes((file.getFileName() + " " + entity).getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    private static void listen() {
        if (!LISTENING.compareAndSet(false, true)) return;
        NeoForge.EVENT_BUS.addListener((ChunkEvent.Load event) -> {
            if (ADDED.isEmpty() || !(event.getLevel() instanceof ServerLevel level) || !(event.getChunk() instanceof LevelChunk chunk)) return;
            Path file = OriginalChunks.keptDir(level.dimension()).resolve(OriginalChunks.keptName(chunk.getPos().x, chunk.getPos().z));
            if (ADDED.remove(file)) chunk.setUnsaved(true);
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (EntityJoinLevelEvent event) -> {
            if (!OFFERED.isEmpty() && !event.getLevel().isClientSide()) joined(event.getEntity().getUUID());
        });
        NeoForge.EVENT_BUS.addListener((EntityLeaveLevelEvent event) -> {
            if (MADE.isEmpty() || event.getLevel().isClientSide()) return;
            Entity.RemovalReason reason = event.getEntity().getRemovalReason();
            if (reason != null && (reason.shouldDestroy() || reason == Entity.RemovalReason.UNLOADED_WITH_PLAYER)) gone(event.getEntity().getUUID());
        });
        NeoForge.EVENT_BUS.addListener((LevelEvent.Save event) -> savedWithoutGone());
    }

    /** An entity comes into a level. */
    static void joined(UUID entity) {
        Path file = OFFERED.remove(entity);
        if (file != null) MADE.put(entity, file);
        GONE.remove(entity); // with the player who rode it, back again
    }

    static void gone(UUID entity) {
        if (MADE.containsKey(entity)) GONE.add(entity);
    }

    /** A level has been saved, after the players: what was gone by then has had its end in the world. */
    static void savedWithoutGone() {
        for (UUID entity : GONE) if (MADE.get(entity) instanceof Path file) saved(entity, file);
    }

    /**
     * Entities of one chunk are being saved.
     *
     * @param saved what is written, null for none
     * @param written done when it is on disk
     */
    public static CompletableFuture<Void> saving(CompoundTag saved, CompletableFuture<Void> written) {
        if (MADE.isEmpty()) return written;
        Map<UUID, Path> here = new HashMap<>();
        if (saved != null) among(saved.getList("Entities", Tag.TAG_COMPOUND), here);
        if (!here.isEmpty()) written.thenRun(() -> here.forEach(OriginalKept::saved));
        return written;
    }

    private static void among(ListTag entities, Map<UUID, Path> here) {
        for (int i = 0; i < entities.size(); i++) {
            CompoundTag entity = entities.getCompound(i);
            if (entity.hasUUID("UUID") && MADE.get(entity.getUUID("UUID")) instanceof Path file) here.put(entity.getUUID("UUID"), file);
            among(entity.getList("Passengers", Tag.TAG_COMPOUND), here);
        }
    }

    /** The world is on disk with the entity, or after its end. */
    private static void saved(UUID entity, Path file) {
        synchronized (lock(file)) {
            try {
                CompoundTag kept = NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap());
                ListTag entities = kept.getList("entities", Tag.TAG_COMPOUND), restored = kept.getList("restored", Tag.TAG_COMPOUND);
                boolean found = false;
                for (int i = entities.size() - 1; i >= 0; i--) {
                    if (!id(entities.getCompound(i), file).equals(entity)) continue;
                    restored.add(entities.remove(i));
                    found = true;
                }
                if (found) {
                    kept.put("restored", restored);
                    write(kept, file);
                }
                MADE.remove(entity);
                GONE.remove(entity);
            } catch (IOException | RuntimeException e) {
                LOG.error("{} cannot be written; the next save tries again to note what has been given back", file, e);
            }
        }
    }
}
