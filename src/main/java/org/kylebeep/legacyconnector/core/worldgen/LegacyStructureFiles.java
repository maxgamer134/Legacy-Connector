package org.kylebeep.legacyconnector.core.worldgen;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.SharedConstants;
import net.minecraft.util.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.PackType;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.LevelResource;
import org.kylebeep.legacyconnector.core.LegacyConfig;
import org.kylebeep.legacyconnector.core.WorldStateReset;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Structure files of what old mods build in code. A mod of 1.7.10 has no file of its towers and shrines, so structure viewers, {@code /place template}
 * and structure blocks had nothing to show. What one of them builds is noted here, block for block, and written as
 * {@code data/<mod>/structure/<name>.nbt} into the data pack {@value #PACK} of the world, under the id {@code /locate structure} knows it by.
 *
 * <p>Noted are the runs of world generators ({@link LegacyGeneratorStructures}), the buildings of a mod's own dimension
 * ({@link LegacyDimensionStructures}), laid out structures chunk by chunk ({@link LegacyStructurePiece}) and
 * {@code /place structure}. What has no file yet is built once on throwaway ground ({@link StructurePreviews}), so that a structure of a dimension nobody
 * went to has one too. The largest of the first {@value #BUILDS} builds is kept: one at the edge of the land is often cut short. A structure
 * file a mod brings itself is never replaced. Switch: {@code structures.files}.
 */
public final class LegacyStructureFiles {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Structures");
    static final String PACK = "old_mod_structures";
    static final int BUILDS = 8;
    /** Blocks above which a build is no structure one would look at in a file (and too much to keep). */
    private static final int MOST = 400_000;
    /** Laid out structures that are remembered until their other chunks come. */
    private static final int STARTS = 32;

    private LegacyStructureFiles() {}

    /** A block of a build: its state, and what its block entity holds (null: none). */
    record Placed(BlockState state, CompoundTag data) {}

    /** What one call builds. */
    static final class Run {
        final LevelAccessor level;
        final Run outer;
        final Map<BlockPos, BlockState> blocks = new HashMap<>();
        boolean undone;

        Run(LevelAccessor level, Run outer) {
            this.level = level;
            this.outer = outer;
        }
    }

    /** What is known of a structure's file in this world. */
    private static final class Best {
        int blocks;
        int builds;
        Object start;
    }

    private record Start(Identifier id, Object key) {}

    private static final ThreadLocal<Run> RUN = new ThreadLocal<>();
    private static final Map<Identifier, Best> BEST = new ConcurrentHashMap<>();
    /** Files to write, each with its newest content. */
    private static final Map<Path, CompoundTag> WAITING = new ConcurrentHashMap<>();
    private static final Map<Start, Map<BlockPos, Placed>> STARTED = new LinkedHashMap<>(16, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Start, Map<BlockPos, Placed>> eldest) {
            return size() > STARTS;
        }
    };

    static {
        WorldStateReset.onServerStopped(LegacyStructureFiles::forget);
    }

    static void forget() {
        BEST.clear();
        synchronized (STARTED) {
            STARTED.clear();
        }
    }

    /** Notes what this thread builds in {@code level} until {@link #end}; null when nothing is to be noted. {@code id}: the structure, if known by now. */
    static Run begin(LevelAccessor level, Identifier id) {
        if (!LegacyConfig.structureFiles() || RegionChunks.inPreview()) return null;
        if (id != null) {
            Best best = BEST.get(id);
            if (best != null && best.builds >= BUILDS && best.start == null) return null;
        }
        Run run = new Run(level, RUN.get());
        RUN.set(run);
        return run;
    }

    /** Notes nothing on this thread until {@link #resume}: what is built next is a structure of its own. */
    static Run pause() {
        Run run = RUN.get();
        if (run != null) RUN.remove();
        return run;
    }

    static void resume(Run run) {
        if (run != null) RUN.set(run);
    }

    /** Whether the run built more than a file takes. */
    static boolean tooBig(Run run) {
        return run.blocks.size() > MOST;
    }

    /** Notes what is built in a preview ({@link StructurePreviews}), which {@link #begin} leaves out. */
    static Run beginPreview(LevelAccessor level) {
        Run run = new Run(level, RUN.get());
        RUN.set(run);
        return run;
    }

    /**
     * Whether this thread builds a structure for its file only ({@link StructurePreviews}). Such a build notes blocks and what is in them, never creatures,
     * and its thread must not make any: they are made for the real level. A picture of land that another mod asks for is no such build.
     */
    public static boolean trial() {
        return RegionChunks.inPreview() && RUN.get() != null;
    }

    /** Whether structure {@code id} has a file in this world, or one its mod brings. */
    static boolean present(MinecraftServer server, Identifier id) {
        Path own = file(server.getWorldPath(LevelResource.DATAPACK_DIR), id);
        if (!Files.isRegularFile(own)) for (Identifier before : LegacyStructureNames.former(id)) {
            // the file made under the name an older build gave
            Path old = file(server.getWorldPath(LevelResource.DATAPACK_DIR), before);
            if (!Files.isRegularFile(old)) continue;
            try {
                Files.createDirectories(own.getParent());
                Files.move(old, own);
                break;
            } catch (java.io.IOException e) {
                break; // made again
            }
        }
        return BEST.containsKey(id) || Files.isRegularFile(file(server.getWorldPath(LevelResource.DATAPACK_DIR), id)) || ofTheMod(server, id);
    }

    /** Whether what a preview built is a structure, as {@link LegacyGeneratorStructures} judges a build in the world. */
    static boolean isStructure(Run run) {
        if (run.undone || tooBig(run)) return false;
        int solid = 0, made = 0;
        for (BlockState s : run.blocks.values()) {
            if (s.isAir()) continue;
            if (s.getFluidState().isEmpty()) solid++;
            if (s.hasBlockEntity() || !LegacyGeneratorStructures.natural(s)) made++;
        }
        return LegacyGeneratorStructures.isStructure(solid, made, solid, true); // previews are of structure classes
    }

    static boolean noting(LevelAccessor level) {
        Run run = RUN.get();
        return run != null && run.level == level;
    }

    /** A block the old code sets. The ground, its ores and the like stay out of the file. */
    static void wrote(LevelAccessor level, BlockPos pos, BlockState before, BlockState now) {
        Run run = RUN.get();
        if (run == null || run.level != level || run.blocks.size() > MOST) return;
        if (run.blocks.containsKey(pos) || InPlaceStructureGuard.isBuild(before, now) || !LegacyGeneratorStructures.natural(now)) run.blocks.put(pos.immutable(), now);
    }

    /** The call was taken back: nothing of it stands. */
    static void undone(LevelAccessor level) {
        for (Run r = RUN.get(); r != null; r = r.outer) if (r.level == level) r.undone = true;
    }

    /** The run is over; nothing is kept of it before {@link #keep}. */
    static void end(Run run) {
        if (run == null) return;
        if (run.outer == null) RUN.remove();
        else RUN.set(run.outer);
    }

    /** Writes the file of structure {@code id} if this build is the largest yet. {@code start}: the same for every chunk of one structure. Never throws. */
    static void keep(Run run, Identifier id, Object start) {
        if (run == null || id == null || run.undone || run.blocks.isEmpty() || run.blocks.size() > MOST) return;
        try {
            MinecraftServer server = run.level.getServer();
            if (server == null && run.level instanceof ServerLevelAccessor s) server = s.getLevel().getServer();
            if (server == null) return;
            Path file = file(server.getWorldPath(LevelResource.DATAPACK_DIR), id);
            if (!BEST.containsKey(id) && ofTheMod(server, id)) {
                Best own = new Best();
                own.blocks = Integer.MAX_VALUE;
                own.builds = BUILDS;
                BEST.put(id, own);
            }
            CompoundTag tag = add(id, start, read(run), file);
            if (tag != null) {
                WAITING.put(file, tag);
                // the preview thread writes its own: one structure's content in memory at a time, however slow the disk is
                if (RegionChunks.inPreview()) write(file);
                else Util.ioPool().execute(() -> write(file));
            }
        } catch (RuntimeException | LinkageError e) {
            org.kylebeep.legacyconnector.core.degraded.Ledgers.swallowed("writing the structure file of " + id, null, e);
        }
    }

    static Path file(Path packs, Identifier id) {
        return packs.resolve(PACK).resolve("data").resolve(id.getNamespace()).resolve("structure").resolve(id.getPath() + ".nbt");
    }

    private static boolean ofTheMod(MinecraftServer server, Identifier id) {
        return server.getResourceManager().getResource(id.withPath(p -> "structure/" + p + ".nbt")).filter(r -> !r.sourcePackId().equals("file/" + PACK)).isPresent();
    }

    /** The blocks as they stand now (fences have joined, chests are filled); the ones out of reach as they were asked for. */
    private static Map<BlockPos, Placed> read(Run run) {
        Map<BlockPos, Placed> out = new HashMap<>();
        run.blocks.forEach((pos, asked) -> {
            BlockState state = asked;
            CompoundTag data = null;
            try {
                if (!(run.level instanceof net.minecraft.server.level.WorldGenRegion region) || RegionChunks.readable(region, pos.getX() >> 4, pos.getZ() >> 4)) {
                    BlockState now = run.level.getBlockState(pos);
                    if (now.getBlock() == asked.getBlock()) state = now;
                    if (state.hasBlockEntity()) data = run.level.getChunk(pos).getBlockEntityNbtForSaving(pos, run.level.registryAccess());
                }
            } catch (RuntimeException e) {
                // out of reach, or a tile that cannot be saved yet: the block alone
            }
            out.put(pos, new Placed(state, data));
        });
        return out;
    }

    /** Joins the chunks of one structure; the file's content when it is the largest build so far, else null. */
    static CompoundTag add(Identifier id, Object start, Map<BlockPos, Placed> blocks, Path file) {
        synchronized (STARTED) {
            Best best = BEST.computeIfAbsent(id, k -> {
                Best b = new Best();
                b.blocks = solid(file);
                return b;
            });
            Map<BlockPos, Placed> all = blocks;
            if (start != null) {
                Start key = new Start(id, start);
                all = STARTED.get(key);
                if (all == null) {
                    if (best.builds >= BUILDS) return null;
                    best.builds++;
                    STARTED.put(key, all = new HashMap<>());
                }
                if (all.size() + blocks.size() > MOST) return null;
                all.putAll(blocks);
            } else if (best.builds++ >= BUILDS) {
                return null;
            }
            int solid = 0;
            for (Placed p : all.values()) if (!p.state().isAir()) solid++;
            if (solid <= best.blocks) return null;
            best.blocks = solid;
            best.start = start;
            return template(all);
        }
    }

    /** The blocks other than air in a file written before; 0 without one. */
    private static int solid(Path file) {
        if (!Files.isRegularFile(file)) return 0;
        try {
            CompoundTag tag = NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap());
            ListTag palette = org.kylebeep.legacyconnector.core.OldNbt.list(tag, "palette", Tag.TAG_COMPOUND);
            int n = 0;
            for (Tag b : org.kylebeep.legacyconnector.core.OldNbt.list(tag, "blocks", Tag.TAG_COMPOUND)) {
                if (!palette.getCompoundOrEmpty(((CompoundTag) b).getIntOr("state", 0)).getStringOr("Name", "").equals("minecraft:air")) n++;
            }
            return n;
        } catch (IOException | RuntimeException e) {
            return 0;
        }
    }

    /** The game's structure file format (StructureTemplate.save). */
    static CompoundTag template(Map<BlockPos, Placed> blocks) {
        int x0 = Integer.MAX_VALUE, y0 = Integer.MAX_VALUE, z0 = Integer.MAX_VALUE, x1 = Integer.MIN_VALUE, y1 = Integer.MIN_VALUE, z1 = Integer.MIN_VALUE;
        for (Map.Entry<BlockPos, Placed> e : blocks.entrySet()) {
            // the box is that of what stands; a room cut into the ground around it is not looked at
            if (e.getValue().state().isAir()) continue;
            BlockPos p = e.getKey();
            x0 = Math.min(x0, p.getX());
            y0 = Math.min(y0, p.getY());
            z0 = Math.min(z0, p.getZ());
            x1 = Math.max(x1, p.getX());
            y1 = Math.max(y1, p.getY());
            z1 = Math.max(z1, p.getZ());
        }
        ListTag palette = new ListTag(), list = new ListTag();
        Map<BlockState, Integer> states = new HashMap<>();
        for (Map.Entry<BlockPos, Placed> e : new java.util.TreeMap<>(blocks).entrySet()) {
            BlockPos p = e.getKey();
            if (p.getX() < x0 || p.getY() < y0 || p.getZ() < z0 || p.getX() > x1 || p.getY() > y1 || p.getZ() > z1) continue;
            Placed placed = e.getValue();
            CompoundTag block = new CompoundTag();
            block.put("pos", ints(p.getX() - x0, p.getY() - y0, p.getZ() - z0));
            block.putInt("state", states.computeIfAbsent(placed.state(), s -> {
                palette.add(NbtUtils.writeBlockState(s));
                return palette.size() - 1;
            }));
            if (placed.data() != null) {
                CompoundTag data = placed.data().copy();
                data.remove("x");
                data.remove("y");
                data.remove("z");
                block.put("nbt", data);
            }
            list.add(block);
        }
        CompoundTag tag = new CompoundTag();
        Vec3i size = list.isEmpty() ? Vec3i.ZERO : new Vec3i(x1 - x0 + 1, y1 - y0 + 1, z1 - z0 + 1);
        tag.put("size", ints(size.getX(), size.getY(), size.getZ()));
        tag.put("palette", palette);
        tag.put("blocks", list);
        tag.put("entities", new ListTag());
        return NbtUtils.addCurrentDataVersion(tag);
    }

    private static ListTag ints(int... values) {
        ListTag list = new ListTag();
        for (int v : values) list.add(IntTag.valueOf(v));
        return list;
    }

    private static synchronized void write(Path file) {
        CompoundTag tag = WAITING.remove(file);
        if (tag == null) return; // written with the content that came after
        write(file, tag);
    }

    static void write(Path file, CompoundTag tag) {
        try {
            Files.createDirectories(file.getParent());
            Path pack = file;
            while (!pack.getFileName().toString().equals(PACK)) pack = pack.getParent();
            Path meta = pack.resolve("pack.mcmeta");
            if (!Files.exists(meta)) {
                Files.writeString(meta, "{\"pack\": {\"pack_format\": " + SharedConstants.getCurrentVersion().getPackVersion(PackType.SERVER_DATA)
                        + ", \"description\": \"Structures of old mods, as they were built in this world (Legacy Connector)\"}}\n", StandardCharsets.UTF_8);
            }
            Path part = file.resolveSibling(file.getFileName() + ".part");
            NbtIo.writeCompressed(tag, part);
            Files.move(part, file, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException | RuntimeException e) {
            LOG.warn("The structure file {} could not be written: {}", file, e.toString());
        }
    }
}
