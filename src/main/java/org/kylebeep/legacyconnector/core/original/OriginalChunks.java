package org.kylebeep.legacyconnector.core.original;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.PalettedContainer;
import org.kylebeep.legacyconnector.core.LegacyMods;
import org.kylebeep.legacyconnector.core.LegacyPlatform;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Converts a chunk of the original game while the game upgrades it. The game's upgrade knows no mod's number: it makes air of one above 255 and reads a
 * lower one as whatever vanilla block got that number after 1.7.10. So the mods' blocks, their block entities and the mods' entities are taken out of
 * the old chunk first, the mods' stacks in the rest are wrapped ({@link OriginalStacks}), and all are put into the upgraded chunk. The file on disk
 * changes only when the game saves the chunk; until then every read converts it again. What cannot be converted is written, as it was, to
 * {@code legacyconnector/original-kept/} of the world.
 */
public final class OriginalChunks {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/OriginalWorld");
    private static final com.mojang.serialization.Codec<PalettedContainer<BlockState>> STATES = PalettedContainer.codecRW(
            Block.BLOCK_STATE_REGISTRY, BlockState.CODEC, PalettedContainer.Strategy.SECTION_STATES, Blocks.AIR.defaultBlockState());

    /** What a block is called whose number the world's list does not have. */
    static final String UNLISTED = "unlisted:";

    static Supplier<List<OriginalLane>> lanes = OriginalChunks::ofPlatforms;

    private static final Map<String, Optional<BlockState>> HOSTED = new ConcurrentHashMap<>();
    private static final Set<String> SAID = ConcurrentHashMap.newKeySet();
    private static volatile OriginalIds hostedFor;

    private OriginalChunks() {}

    private static List<OriginalLane> ofPlatforms() {
        List<OriginalLane> out = new ArrayList<>();
        for (LegacyPlatform platform : LegacyMods.platforms()) {
            OriginalLane lane = platform.originalWorld();
            if (lane != null) out.add(lane);
        }
        return out;
    }

    /** The platforms to ask about the open world: those of its version. */
    static List<OriginalLane> lanes() {
        return lanes(OriginalIds.current());
    }

    /** The platforms to ask about a world with that table. */
    static List<OriginalLane> lanes(OriginalIds ids) {
        List<OriginalLane> all = lanes.get();
        return ids == null ? all : all.stream().filter(lane -> lane.reads(ids.on1122())).toList();
    }

    /**
     * {@code data} through each platform's data fixes. A platform whose fixing fails, or answers with something that is not {@code what} any more,
     * leaves the data as it was before it.
     */
    static CompoundTag fixed(List<OriginalLane> lanes, CompoundTag data, java.util.function.BiFunction<OriginalLane, CompoundTag, CompoundTag> fix,
            java.util.function.Predicate<CompoundTag> still, String what) {
        for (OriginalLane lane : lanes) {
            try {
                CompoundTag out = fix.apply(lane, data);
                if (out != null && still.test(out)) data = out;
                else LOG.error("Mods' data fixes made something of a {} of the original world that is none; it is read as it was", what);
            } catch (RuntimeException | LinkageError | StackOverflowError e) {
                LOG.error("Mods' data fixes failed on a {} of the original world; it is read as it was", what, e);
            }
        }
        return data;
    }

    public static Path keptDir(net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension) {
        return OriginalIds.keptDir(dimension.location().getNamespace(), dimension.location().getPath());
    }

    /** A mod block taken out of a chunk. {@code index}: y, z, x within the section, four bits each. */
    private record Taken(int section, int index, String name, int meta) {
        BlockPos pos(int chunkX, int chunkZ) {
            return new BlockPos(chunkX * 16 + (index & 15), section * 16 + (index >> 8), chunkZ * 16 + (index >> 4 & 15));
        }
    }

    /** What was taken out of one chunk. */
    private static final class Parts {
        final List<Taken> blocks = new ArrayList<>();
        final List<CompoundTag> blockEntities = new ArrayList<>(), entities = new ArrayList<>();
        int stacks, repairs;
    }

    /**
     * @param chunk the saved chunk as read
     * @param game the game's upgrade of a chunk tag
     * @param keptDir where what cannot be converted is written, or null
     * @param registries for saving hosted stacks
     */
    public static CompoundTag upgrade(CompoundTag chunk, UnaryOperator<CompoundTag> game, Path keptDir, HolderLookup.Provider registries) {
        OriginalIds ids = OriginalIds.current();
        return ids == null ? game.apply(chunk) : upgrade(ids, chunk, game, keptDir, registries);
    }

    /**
     * For a world of today: an old chunk in a mod's dimension is one the mod put there ({@link ShippedSave}), and is converted by the numbers of that
     * saved world. Every other chunk passes straight through.
     *
     * @param root the world's folder
     */
    public static CompoundTag shipped(net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension, Path root, CompoundTag chunk,
            UnaryOperator<CompoundTag> game, HolderLookup.Provider registries) {
        if (registries != null && old(chunk) && !dimension.location().getNamespace().equals("minecraft")) {
            OriginalIds ids = ShippedSave.numbers(dimension, root);
            if (ids != null) {
                if (SAID.add("shipped " + dimension.location())) LOG.info("Converting the saved chunks a mod put into {}", dimension.location());
                return upgrade(ids, chunk, game, keptDir(dimension), registries);
            }
        }
        return game.apply(chunk);
    }

    private static CompoundTag upgrade(OriginalIds ids, CompoundTag chunk, UnaryOperator<CompoundTag> game, Path keptDir, HolderLookup.Provider registries) {
        if (!old(chunk)) {
            CompoundTag read = OriginalKept.restore(game.apply(chunk), ids, keptDir, registries);
            // the stacks in containers whose mod was not installed when the chunk was converted
            OriginalStacks.unwrap(read.get("block_entities"), ids, stack -> OriginalStacks.host(stack, ids, registries));
            return read;
        }
        OriginalIds.converted();
        // what the mods' data fixes make of the chunk, as the original ran them before reading it; the chunk itself stays as it was read
        CompoundTag source = fixed(lanes(), chunk, OriginalLane::fixChunk, out -> out.contains("Level", Tag.TAG_COMPOUND), "chunk");
        CompoundTag stripped;
        Parts parts = new Parts();
        try {
            stripped = source.copy();
            take(stripped.getCompound("Level"), ids, parts);
        } catch (RuntimeException e) {
            return leftToTheGame(chunk, game, keptDir, "read", e);
        }
        String[] biomes = OriginalBiomes.read(source.getCompound("Level"), ids, registries);
        if (parts.blocks.isEmpty() && parts.blockEntities.isEmpty() && parts.entities.isEmpty() && parts.stacks == 0 && parts.repairs == 0 && biomes == null) {
            return game.apply(source);
        }
        try {
            CompoundTag result = game.apply(stripped).copy();
            put(result, chunk, ids, parts, keptDir, registries);
            if (biomes != null) OriginalBiomes.apply(result, biomes);
            return result;
        } catch (RuntimeException e) {
            return leftToTheGame(chunk, game, keptDir, "placed", e);
        }
    }

    /** The game saves what its upgrade made of the chunk, so the chunk as it was is kept. */
    private static CompoundTag leftToTheGame(CompoundTag chunk, UnaryOperator<CompoundTag> game, Path keptDir, String step, RuntimeException e) {
        LOG.error("The mods' content of chunk {} of the original world cannot be {}; the chunk is left as the game upgrades it", where(chunk), step, e);
        CompoundTag out = new CompoundTag();
        out.put("chunk", chunk.copy());
        keep(keptDir, chunk, out);
        return game.apply(chunk);
    }

    private static boolean old(CompoundTag chunk) {
        return chunk.contains("Level", Tag.TAG_COMPOUND)
                && (!chunk.contains("DataVersion", Tag.TAG_ANY_NUMERIC) || chunk.getInt("DataVersion") <= OriginalIds.LAST_VERSION);
    }

    private static String where(CompoundTag chunk) {
        CompoundTag level = chunk.getCompound("Level");
        return level.getInt("xPos") + ", " + level.getInt("zPos");
    }

    /** Whether 1.7.10 itself had no block with the number. */
    private static boolean noneOf1710(int number) {
        return number > 175 || number >= 165 && number <= 169;
    }

    private static void take(CompoundTag level, OriginalIds ids, Parts parts) {
        ListTag sections = level.getList("Sections", Tag.TAG_COMPOUND);
        int repairs = 0;
        for (int s = 0; s < sections.size(); s++) {
            CompoundTag section = sections.getCompound(s);
            OriginalSections read = OriginalSections.read(section);
            if (read == null) continue;
            int y = section.getByte("Y"), taken = parts.blocks.size();
            for (int i = 0; i < 4096; i++) {
                String name = ids.blocks().get(read.numbers[i]);
                // a number the world's own list lacks was air in the old game; the upgrade would make a block of it that came after 1.7.10 (188: a fence)
                if (name == null && !ids.on1122() && noneOf1710(read.numbers[i])) name = UNLISTED + read.numbers[i];
                if (!OriginalIds.ofMod(name)) continue;
                parts.blocks.add(new Taken(y, i, name, read.meta[i]));
                read.numbers[i] = 0;
                read.meta[i] = 0;
            }
            if (read.extended) repairs++;
            if (read.extended || parts.blocks.size() > taken) read.write(section);
        }
        // an ID extender's biomes are numbers of four bytes
        if (level.contains("Biomes", Tag.TAG_INT_ARRAY)) {
            int[] wide = level.getIntArray("Biomes");
            byte[] biomes = new byte[wide.length];
            for (int i = 0; i < wide.length; i++) biomes[i] = (byte) wide[i];
            level.putByteArray("Biomes", biomes);
            repairs++;
        }
        Set<BlockPos> modded = new java.util.HashSet<>();
        for (Taken t : parts.blocks) modded.add(t.pos(level.getInt("xPos"), level.getInt("zPos")));
        takeOut(level, "TileEntities", e -> modded.contains(pos(e)), parts.blockEntities);
        takeEntities(level, parts.entities);
        parts.repairs = repairs + OriginalRepairs.apply(level.getList("TileEntities", Tag.TAG_COMPOUND), ids)
                + OriginalRepairs.apply(level.getList("Entities", Tag.TAG_COMPOUND), ids);
        parts.stacks = OriginalStacks.wrap(level.getList("TileEntities", Tag.TAG_COMPOUND), ids)
                + OriginalStacks.wrap(level.getList("Entities", Tag.TAG_COMPOUND), ids);
    }

    private static void takeOut(CompoundTag level, String key, java.util.function.Predicate<CompoundTag> mods, List<CompoundTag> into) {
        ListTag list = level.getList(key, Tag.TAG_COMPOUND);
        for (int i = list.size() - 1; i >= 0; i--) {
            if (!mods.test(list.getCompound(i))) continue;
            into.add(list.getCompound(i));
            list.remove(i);
        }
    }

    /**
     * Takes the mods' entities out. A stack of riders with one of them in it is taken apart first, each to stand on its own: the game's upgrade and
     * its loading drop a vehicle they do not know together with its riders, and the other way round.
     */
    private static void takeEntities(CompoundTag level, List<CompoundTag> into) {
        ListTag list = level.getList("Entities", Tag.TAG_COMPOUND);
        ListTag alone = new ListTag();
        for (int i = list.size() - 1; i >= 0; i--) {
            List<CompoundTag> stack = new ArrayList<>();
            unstack(list.getCompound(i), stack);
            List<CompoundTag> mods = stack.stream().filter(e -> modEntity(e.getString("id")) || hostedEntity(e) != null).toList();
            if (mods.isEmpty()) continue;
            list.remove(i);
            for (CompoundTag e : stack) {
                e.remove("Riding");
                e.remove("Passengers");
                if (mods.contains(e)) into.add(e);
                else alone.add(e);
            }
        }
        list.addAll(alone);
    }

    /** Up to 1.8 the rider's tag held its vehicle ({@code Riding}); since 1.9 the vehicle's holds its riders ({@code Passengers}). */
    private static void unstack(CompoundTag entity, List<CompoundTag> into) {
        into.add(entity);
        if (entity.contains("Riding", Tag.TAG_COMPOUND)) unstack(entity.getCompound("Riding"), into);
        ListTag riders = entity.getList("Passengers", Tag.TAG_COMPOUND);
        for (int i = 0; i < riders.size(); i++) unstack(riders.getCompound(i), into);
    }

    /** The mod's old entity as the game saves its host, or null. */
    static CompoundTag hostedEntity(CompoundTag entity) {
        for (OriginalLane lane : lanes()) {
            try {
                CompoundTag copy = entity.copy();
                // up to 1.15 an entity's UUID was two longs
                if (copy.contains("UUIDMost", Tag.TAG_ANY_NUMERIC) && copy.contains("UUIDLeast", Tag.TAG_ANY_NUMERIC)) {
                    copy.putUUID("UUID", new java.util.UUID(copy.getLong("UUIDMost"), copy.getLong("UUIDLeast")));
                }
                CompoundTag hosted = lane.entity(copy);
                if (hosted != null) return hosted;
            } catch (RuntimeException | LinkageError e) {
                LOG.warn("The entity {} of the original world cannot be made", entity.getString("id"), e);
            }
        }
        return null;
    }

    static BlockPos pos(CompoundTag tag) {
        return new BlockPos(tag.getInt("x"), tag.getInt("y"), tag.getInt("z"));
    }

    /** 1.7.10 saved a mod's entity as {@code modid.name}, later versions as {@code modid:name}; the game's own have neither. */
    private static boolean modEntity(String id) {
        return id.indexOf(':') >= 0 ? OriginalIds.ofMod(id) : id.indexOf('.') >= 0;
    }

    private static BlockState hosted(OriginalIds ids, String name, int meta) {
        if (hostedFor != ids) {
            synchronized (HOSTED) {
                if (hostedFor != ids) {
                    HOSTED.clear();
                    SAID.clear();
                    hostedFor = ids;
                }
            }
        }
        return HOSTED.computeIfAbsent(name + "@" + meta, key -> {
            for (OriginalLane lane : lanes()) {
                try {
                    BlockState state = lane.block(name, meta);
                    if (state != null && !state.isAir()) return Optional.of(state);
                } catch (RuntimeException | LinkageError e) {
                    LOG.warn("The block {} with metadata {} of the original world cannot be made", name, meta, e);
                }
            }
            if (name.startsWith(UNLISTED)) {
                if (SAID.add(name)) LOG.warn("The original world has a block with the number {}, which its own list does not name; its places are noted and left empty",
                        name.substring(UNLISTED.length()));
            } else if (SAID.add(name)) LOG.warn("No mod here has the block {} of the original world; its places are noted and left empty", name);
            return Optional.empty();
        }).orElse(null);
    }

    /** Puts what was taken into the upgraded chunk and writes down what has nothing here. */
    private static void put(CompoundTag upgraded, CompoundTag chunk, OriginalIds ids, Parts parts, Path keptDir, HolderLookup.Provider registries) {
        int chunkX = chunk.getCompound("Level").getInt("xPos"), chunkZ = chunk.getCompound("Level").getInt("zPos");
        ListTag unplacedBlocks = new ListTag(), unplacedTiles = new ListTag(), unplacedStacks = new ListTag(), entities = new ListTag();
        Map<BlockPos, BlockState> placed = place(upgraded, ids, parts.blocks, chunkX, chunkZ, unplacedBlocks, false);
        ListTag blockEntities = upgraded.getList("block_entities", Tag.TAG_COMPOUND);
        for (CompoundTag tile : parts.blockEntities) {
            BlockState state = placed.get(pos(tile));
            CompoundTag hosted = state == null ? null : blockEntity(state, pos(tile), tile);
            if (hosted != null) {
                for (OriginalLane lane : lanes()) lane.fixed(hosted);
                blockEntities.add(hosted);
            } else unplacedTiles.add(setAside(tile, chunk));
        }
        upgraded.put("block_entities", blockEntities);
        if (parts.stacks > 0) {
            unplacedStacks.addAll(OriginalStacks.unwrap(upgraded, ids, stack -> OriginalStacks.host(stack, ids, registries)));
        }
        ListTag placedEntities = upgraded.getList("entities", Tag.TAG_COMPOUND);
        for (CompoundTag entity : parts.entities) {
            CompoundTag hosted = hostedEntity(entity);
            if (hosted != null) {
                for (OriginalLane lane : lanes()) lane.fixed(hosted);
                placedEntities.add(hosted);
                continue;
            }
            LOG.warn("The entity {} at {} of the original world has no host here; its data is kept", entity.getString("id"),
                    entity.getList("Pos", Tag.TAG_DOUBLE));
            entities.add(setAside(entity, chunk));
        }
        if (!placedEntities.isEmpty()) upgraded.put("entities", placedEntities);
        CompoundTag kept = new CompoundTag();
        add(kept, "blocks", unplacedBlocks);
        add(kept, "blockEntities", unplacedTiles);
        add(kept, "items", unplacedStacks);
        add(kept, "entities", entities);
        if (!kept.isEmpty()) keep(keptDir, chunk, kept);
        else forget(keptDir, chunk);
    }

    private static void add(CompoundTag to, String key, ListTag list) {
        if (!list.isEmpty()) to.put(key, list);
    }

    /** What is kept of a tile entity or entity without a host, with the data versions it was fixed to, or saved with. */
    private static CompoundTag setAside(CompoundTag data, CompoundTag chunk) {
        CompoundTag out = data.copy();
        for (OriginalLane lane : lanes()) lane.setAside(out, chunk);
        return out;
    }

    static CompoundTag blockEntity(BlockState state, BlockPos pos, CompoundTag tile) {
        CompoundTag hosted = hostedBlockEntity(state, pos, tile);
        if (hosted == null) LOG.warn("The block entity {} at {} of the original world has no host here; its data is kept", tile.getString("id"), pos.toShortString());
        return hosted;
    }

    static CompoundTag hostedBlockEntity(BlockState state, BlockPos pos, CompoundTag tile) {
        for (OriginalLane lane : lanes()) {
            try {
                CompoundTag hosted = lane.blockEntity(state, pos, tile.copy());
                if (hosted != null) return hosted;
            } catch (RuntimeException | LinkageError e) {
                LOG.warn("The block entity {} at {} of the original world cannot be made", tile.getString("id"), pos.toShortString(), e);
            }
        }
        return null;
    }

    /** What stands at the place in a chunk of this version, or null when it cannot be read. */
    static BlockState stateAt(CompoundTag chunk, BlockPos pos) {
        ListTag sections = chunk.getList("sections", Tag.TAG_COMPOUND);
        for (int i = 0; i < sections.size(); i++) {
            CompoundTag section = sections.getCompound(i);
            if (section.getByte("Y") != pos.getY() >> 4 || !section.contains("block_states", Tag.TAG_COMPOUND)) continue;
            return STATES.parse(NbtOps.INSTANCE, section.getCompound("block_states")).result().map(s -> s.get(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15)).orElse(null);
        }
        return null;
    }

    /** Places the kept blocks that have a mod now where the chunk has air; returns where. */
    static Map<BlockPos, BlockState> placeInAir(CompoundTag chunk, OriginalIds ids, ListTag kept, int chunkX, int chunkZ) {
        List<Taken> taken = new ArrayList<>();
        for (int i = 0; i < kept.size(); i++) {
            CompoundTag e = kept.getCompound(i);
            int x = e.getInt("x") & 15, y = e.getInt("y"), z = e.getInt("z") & 15;
            taken.add(new Taken(y >> 4, (y & 15) << 8 | z << 4 | x, e.getString("name"), e.getInt("meta")));
        }
        return place(chunk, ids, taken, chunkX, chunkZ, new ListTag(), true);
    }

    private static Map<BlockPos, BlockState> place(CompoundTag upgraded, OriginalIds ids, List<Taken> taken, int chunkX, int chunkZ, ListTag unplaced,
            boolean onlyInAir) {
        Map<BlockPos, BlockState> placed = new HashMap<>();
        Map<Integer, List<Taken>> bySection = new LinkedHashMap<>();
        for (Taken t : taken) bySection.computeIfAbsent(t.section, k -> new ArrayList<>()).add(t);
        ListTag sections = upgraded.getList("sections", Tag.TAG_COMPOUND);
        upgraded.put("sections", sections);
        bySection.forEach((y, list) -> {
            CompoundTag section = null;
            for (int i = 0; i < sections.size(); i++) if (sections.getCompound(i).getByte("Y") == y) section = sections.getCompound(i);
            PalettedContainer<BlockState> states = section != null && section.contains("block_states", Tag.TAG_COMPOUND)
                    ? STATES.parse(NbtOps.INSTANCE, section.getCompound("block_states")).getOrThrow()
                    : new PalettedContainer<>(Block.BLOCK_STATE_REGISTRY, Blocks.AIR.defaultBlockState(), PalettedContainer.Strategy.SECTION_STATES);
            boolean changed = false;
            for (Taken t : list) {
                BlockState state = hosted(ids, t.name, t.meta);
                BlockPos pos = t.pos(chunkX, chunkZ);
                if (state == null) {
                    CompoundTag e = new CompoundTag();
                    e.putInt("x", pos.getX());
                    e.putInt("y", pos.getY());
                    e.putInt("z", pos.getZ());
                    e.putString("name", t.name);
                    e.putInt("meta", t.meta);
                    unplaced.add(e);
                    continue;
                }
                if (onlyInAir && !states.get(t.index & 15, t.index >> 8, t.index >> 4 & 15).isAir()) continue;
                states.getAndSetUnchecked(t.index & 15, t.index >> 8, t.index >> 4 & 15, state);
                placed.put(pos, state);
                changed = true;
            }
            if (!changed) return;
            if (section == null) {
                section = new CompoundTag();
                section.putByte("Y", (byte) y.intValue());
                sections.add(section);
            }
            section.put("block_states", STATES.encodeStart(NbtOps.INSTANCE, states).getOrThrow());
        });
        return placed;
    }

    static String keptName(int chunkX, int chunkZ) {
        return "c." + chunkX + "." + chunkZ + ".nbt";
    }

    /** A chunk converted again, with mods that have everything it holds: what an earlier conversion kept is in it. */
    private static void forget(Path keptDir, CompoundTag chunk) {
        if (keptDir == null) return;
        CompoundTag level = chunk.getCompound("Level");
        try {
            Files.deleteIfExists(keptDir.resolve(keptName(level.getInt("xPos"), level.getInt("zPos"))));
        } catch (IOException e) {
            LOG.warn("The kept file of chunk {} is out of date and cannot be removed", where(chunk), e);
        }
    }

    /** One file a chunk, written again with every conversion of the chunk. */
    private static void keep(Path keptDir, CompoundTag chunk, CompoundTag what) {
        if (keptDir == null) return;
        CompoundTag level = chunk.getCompound("Level");
        try {
            Files.createDirectories(keptDir);
            OriginalKept.write(what, keptDir.resolve(keptName(level.getInt("xPos"), level.getInt("zPos"))));
        } catch (IOException e) {
            LOG.error("What chunk {} held of mods could not be written down; the world's backup has it", where(chunk), e);
        }
    }
}
