package org.kylebeep.legacyconnector.core.flatten;

import com.mojang.serialization.Dynamic;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.util.datafix.fixes.BlockStateData;
import net.minecraft.util.datafix.fixes.ItemIdFix;
import net.minecraft.util.datafix.fixes.References;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Translates pre-1.13 vanilla identities (numeric id + metadata) to modern blocks and items and back.
 *
 * <p>Rather than shipping our own tables, this reuses the game's own world-upgrade machinery: the 1.13
 * "flattening" table ({@link BlockStateData}) plus every later {@code DataFixer} rename, exactly what Minecraft
 * runs when an old world is opened. So {@code wool:3} becomes {@code light_blue_wool}, {@code grass} becomes
 * {@code grass_block}, {@code dye:4} becomes {@code lapis_lazuli}, and so on, for every vanilla id.</p>
 */
public final class VanillaFlattening {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Flattening");
    /** Data version of post-flattening block states (BlockStateFlatteningFix lives in schema 1450). */
    private static final int FLATTENED_BLOCK_VERSION = 1450;

    private static volatile BlockState[] states;
    private static Map<BlockState, Integer> reverseStates;
    private static Map<Block, Integer> reverseBlocks;
    private static Map<Block, int[]> reverseStateKeysByBlock;
    private static Map<String, Integer> blockIds;
    private static String[] blockNames;
    private static Map<BlockState, Integer> nearest;
    private static Map<Block, Block> standIns;
    private static java.util.Set<Block> standing;
    /** Modern item per {@code <legacy name>|<canonical damage>} (see {@link #canonicalDamage}). */
    private static final Map<String, Item> ITEMS = new HashMap<>();
    private static Map<String, Integer> itemIds;

    /** 1.7.10's head block. */
    private static final int DEAD_BUSH_ID = 32;
    private static final int SKULL_ID = 144;
    private static final int FLOWER_POT_ID = 140;
    private static final int PUMPKIN_ID = 86;
    private static final Block[] POT_PLANTS = {Blocks.POTTED_POPPY, Blocks.POTTED_DANDELION, Blocks.POTTED_OAK_SAPLING, Blocks.POTTED_SPRUCE_SAPLING,
            Blocks.POTTED_BIRCH_SAPLING, Blocks.POTTED_JUNGLE_SAPLING, Blocks.POTTED_RED_MUSHROOM, Blocks.POTTED_BROWN_MUSHROOM, Blocks.POTTED_CACTUS,
            Blocks.POTTED_DEAD_BUSH, Blocks.POTTED_FERN, Blocks.POTTED_ACACIA_SAPLING, Blocks.POTTED_DARK_OAK_SAPLING};
    /** The torch and the unlit and lit redstone torch: metadata 1 to 4 on a wall, 5 standing; 0 is a torch without a direction yet. */
    private static final int[] TORCH_IDS = {50, 75, 76};
    /** Furnaces, chests, ladder, wall sign: metadata 2 to 5 is the side they face, 0 and 1 were never written. */
    private static final int[] FROM_TWO_IDS = {54, 61, 62, 65, 68, 130, 146};

    /** Whether the game itself wrote the metadata for the block; the flattening gives the others the state of a real one. */
    private static boolean written(int key) {
        int id = key >> 4, meta = key & 15;
        for (int torch : TORCH_IDS) if (id == torch) return meta >= 1 && meta <= 5;
        for (int two : FROM_TWO_IDS) if (id == two) return meta >= 2 && meta <= 5;
        if (id == FLOWER_POT_ID) return meta == 0; // 1 to 13 only ever made a pot with its plant; the pot that stands there says less (pottedKey)
        return true;
    }

    private VanillaFlattening() {}

    /** The way a wall head faces for the 1.7.10 metadata 2 (north), 3 (south), 4 (west), 5 (east). */
    private static net.minecraft.core.Direction skullFacing(int meta) {
        return switch (meta) {
            case 2 -> net.minecraft.core.Direction.NORTH;
            case 3 -> net.minecraft.core.Direction.SOUTH;
            case 4 -> net.minecraft.core.Direction.WEST;
            default -> net.minecraft.core.Direction.EAST;
        };
    }

    /**
     * A pot with a plant: 1.7.10 wrote the plant's damage into the metadata of the pot (BlockFlowerPot.onBlockActivated), 1.12.2 nothing. The plant itself is
     * in the tile entity, as it is for one the old game did not know.
     */
    private static int pottedKey(net.minecraft.world.level.block.FlowerPotBlock pot, Map<BlockState, Integer> keys) {
        Integer plant = keys.get(pot.getPotted().defaultBlockState());
        return FLOWER_POT_ID << 4 | (plant == null ? 0 : plant & 15);
    }

    /** {@code 144 << 4 | meta} of any modern head (every type, floor or wall), or -1 when the state is no head. */
    private static int skullKey(BlockState state) {
        if (!(state.getBlock() instanceof net.minecraft.world.level.block.AbstractSkullBlock)) return -1;
        if (state.hasProperty(net.minecraft.world.level.block.WallSkullBlock.FACING)) {
            return SKULL_ID << 4 | switch (state.getValue(net.minecraft.world.level.block.WallSkullBlock.FACING)) {
                case NORTH -> 2;
                case SOUTH -> 3;
                case WEST -> 4;
                default -> 5;
            };
        }
        return SKULL_ID << 4 | 1;
    }

    private static int dataVersion() {
        return SharedConstants.getCurrentVersion().getDataVersion().getVersion();
    }

    /**
     * Builds the tables once. The array is published last (volatile), so a reader that sees it also sees the finished reverse maps; lookups
     * after the first take no lock.
     */
    private static void initBlocks() {
        if (states != null) return;
        synchronized (VanillaFlattening.class) {
            if (states != null) return;
            BlockState[] built = new BlockState[4096];
            Map<BlockState, Integer> builtReverseStates = new HashMap<>();
            Map<Block, Integer> builtReverseBlocks = new IdentityHashMap<>();
            Map<Block, java.util.ArrayList<Integer>> keysByBlock = new IdentityHashMap<>();
            long t0 = System.nanoTime();
            boolean fromFile = loadBlockTable(built);
            boolean fixed = !fromFile && FixerGuard.run("the block states of old versions", () -> {
                for (int key = 0; key < 4096; key++) built[key] = upgrade(BlockStateData.getTag(key));
                return true;
            }, () -> false);
            if (fixed) saveBlockTable(built);
            else if (!fromFile) for (int key = 0; key < 4096; key++) built[key] = withoutFixers(BlockStateData.getTag(key));
            // The data fixers upgrade every vine with up=true (a world's first neighbour update would correct it). Placed without updates,
            // as legacy world generation does, a vine column keeps it and draws a horizontal sheet in every block: only a vine with no wall
            // (metadata 0, hanging from the block above) is an "up" vine.
            for (int key = 106 << 4; key < 107 << 4; key++) {
                if (built[key] != null && built[key].getBlock() instanceof net.minecraft.world.level.block.VineBlock) {
                    built[key] = built[key].setValue(net.minecraft.world.level.block.VineBlock.UP, (key & 15) == 0);
                }
            }
            // The upgrade table forgets that metadata 4 is a leaf that never decays (LeavesFix reads it from the chunk, not from the state).
            for (int id : new int[] {18, 161}) {
                for (int meta = 0; meta < 16; meta++) if ((meta & 4) != 0 && built[id << 4 | meta] != null) built[id << 4 | meta] = OldLeaves.lasting(built[id << 4 | meta]);
            }
            // The flattening turns every head (id 144) into air: the head type came from its block entity, which the block state fixers
            // never read. A head is a block of its own in 1.7.10 (and 1.12): metadata 1 on the ground, 2-5 on a wall (the face it hangs on).
            // Witchery's vampire ritual compares the block of its skull with Blocks.skull.
            built[SKULL_ID << 4 | 1] = Blocks.SKELETON_SKULL.defaultBlockState();
            for (int meta = 2; meta <= 5; meta++) {
                built[SKULL_ID << 4 | meta] = Blocks.SKELETON_WALL_SKULL.defaultBlockState()
                        .setValue(net.minecraft.world.level.block.WallSkullBlock.FACING, skullFacing(meta));
            }
            // The flattening puts a cactus in every flower pot (id 140): the plant came from the pot's block entity, which the block state
            // fixers never read (1.7.10's metadata was only the plant's damage, 1.12's an unused legacy_data). The legacy pot is the empty pot;
            // its tile entity (TileEntityFlowerPot) swaps in the potted block of the plant.
            for (int meta = 0; meta < 16; meta++) built[FLOWER_POT_ID << 4 | meta] = Blocks.FLOWER_POT.defaultBlockState();
            // written with a metadata of 1 to 13, the pot got its tile entity with a plant in it (BlockFlowerPot.createNewTileEntity, up to 1.12)
            for (int i = 0; i < POT_PLANTS.length; i++) built[FLOWER_POT_ID << 4 | i + 1] = POT_PLANTS[i].defaultBlockState();
            // The upgrade table has no entry for a torch's metadata 0 and fills it with its first one, the torch on a wall to the west: every torch
            // a structure wrote without a direction faced east, beside a wall or not (#105). It is a standing torch, as 1.8 and later read it; where
            // it hangs in 1.7.10 is decided as it is written (LegacyTorchSupport).
            for (int id : TORCH_IDS) {
                for (int meta = 0; meta < 16; meta++) if (!written(id << 4 | meta)) built[id << 4 | meta] = built[id << 4 | 5];
            }
            for (int key = 0; key < 4096; key++) {
                BlockState s = built[key];
                if (s == null || !written(key)) continue;
                if (builtReverseStates.putIfAbsent(s, key) == null) {
                    builtReverseBlocks.putIfAbsent(s.getBlock(), key);
                    keysByBlock.computeIfAbsent(s.getBlock(), block -> new java.util.ArrayList<>()).add(key);
                }
            }
            Map<Block, Block> oneWay = new IdentityHashMap<>();
            // Every potted plant reads as the flower pot (its plant through TileEntityFlowerPot), as a pot was one block in 1.7.10: LOTR
            // compares world.getBlock(...) with Blocks.flower_pot to put its plants in a pot; as modern-only blocks nothing matched.
            for (Block block : BuiltInRegistries.BLOCK) {
                if (block != Blocks.FLOWER_POT && block instanceof net.minecraft.world.level.block.FlowerPotBlock pot && pot.getEmptyPot() == Blocks.FLOWER_POT) {
                    int key = pottedKey(pot, builtReverseStates);
                    builtReverseStates.put(block.defaultBlockState(), key);
                    builtReverseBlocks.put(block, key);
                    oneWay.put(block, Blocks.FLOWER_POT);
                }
            }
            // two old blocks are the dead bush of today: the one a desert grows (32), and tall grass without its metadata (31), whose lower id took it
            builtReverseStates.put(Blocks.DEAD_BUSH.defaultBlockState(), DEAD_BUSH_ID << 4);
            builtReverseBlocks.put(Blocks.DEAD_BUSH, DEAD_BUSH_ID << 4);
            // the canonical keys of each block, so nearestLegacyKey scans a block's own states instead of all 4096
            Map<Block, int[]> builtKeysByBlock = new IdentityHashMap<>(keysByBlock.size());
            keysByBlock.forEach((block, keys) -> builtKeysByBlock.put(block, keys.stream().mapToInt(Integer::intValue).toArray()));
            // The deepslate form of an ore legacy code knows reads as that ore: miners, scanners and ore lists of old mods name the ore by its
            // one numeric id (IC2's miner took deepslate iron ore for plain rock). One way only: writing the legacy ore places the stone one.
            for (Block[] pair : new Block[][] {{Blocks.DEEPSLATE_COAL_ORE, Blocks.COAL_ORE}, {Blocks.DEEPSLATE_IRON_ORE, Blocks.IRON_ORE},
                    {Blocks.DEEPSLATE_GOLD_ORE, Blocks.GOLD_ORE}, {Blocks.DEEPSLATE_REDSTONE_ORE, Blocks.REDSTONE_ORE},
                    {Blocks.DEEPSLATE_LAPIS_ORE, Blocks.LAPIS_ORE}, {Blocks.DEEPSLATE_DIAMOND_ORE, Blocks.DIAMOND_ORE},
                    {Blocks.DEEPSLATE_EMERALD_ORE, Blocks.EMERALD_ORE}}) {
                oneWay.put(pair[0], pair[1]);
                for (BlockState deep : pair[0].getStateDefinition().getPossibleStates()) {
                    Integer key = builtReverseStates.get(pair[1].withPropertiesOf(deep));
                    if (key == null) continue;
                    builtReverseStates.put(deep, key);
                    if (deep == pair[0].defaultBlockState()) builtReverseBlocks.put(pair[0], key);
                }
            }
            // One old pumpkin is two blocks today. When the game opens an old world it makes the one on grass or dirt the pumpkin without a face
            // (ChunkPalettedStorageFix), the way it grows on farms and in the land; every old mod that harvests, farms or compares named the one block.
            builtReverseStates.put(Blocks.PUMPKIN.defaultBlockState(), PUMPKIN_ID << 4);
            builtReverseBlocks.put(Blocks.PUMPKIN, PUMPKIN_ID << 4);
            oneWay.put(Blocks.PUMPKIN, Blocks.CARVED_PUMPKIN);
            // a stem beside its fruit was the full-grown stem; which way it leans was looked up beside it (UpgradeData turns it into today's)
            for (Block[] pair : new Block[][] {{Blocks.ATTACHED_PUMPKIN_STEM, Blocks.PUMPKIN_STEM}, {Blocks.ATTACHED_MELON_STEM, Blocks.MELON_STEM}}) {
                Integer key = builtReverseStates.get(pair[1].defaultBlockState().setValue(net.minecraft.world.level.block.StemBlock.AGE, 7));
                if (key == null) continue;
                for (BlockState leaning : pair[0].getStateDefinition().getPossibleStates()) builtReverseStates.put(leaning, key);
                builtReverseBlocks.put(pair[0], key);
                oneWay.put(pair[0], pair[1]);
            }
            // a banner's colour was in its tile entity: the upgrade table knows the white one
            for (Block block : BuiltInRegistries.BLOCK) {
                Block white = block instanceof net.minecraft.world.level.block.WallBannerBlock ? Blocks.WHITE_WALL_BANNER
                        : block instanceof net.minecraft.world.level.block.BannerBlock ? Blocks.WHITE_BANNER : null;
                if (white == null || block == white || !BuiltInRegistries.BLOCK.getKey(block).getNamespace().equals("minecraft")) continue;
                for (BlockState coloured : block.getStateDefinition().getPossibleStates()) {
                    Integer key = builtReverseStates.get(white.withPropertiesOf(coloured));
                    if (key == null) continue;
                    builtReverseStates.put(coloured, key);
                    if (coloured == block.defaultBlockState()) builtReverseBlocks.put(block, key);
                }
                oneWay.put(block, white);
            }
            LOG.info("[LegacyConnector/Perf] legacy block flattening table {} in {} ms",fromFile ? "read from the cache" : fixed ? "built with the data fixers" : "built without the data fixers", (System.nanoTime() - t0) / 1_000_000);
            Map<String, Integer> builtBlockIds = new HashMap<>();
            String[] builtBlockNames = new String[256];
            for (Object2IntMap.Entry<String> e : BlockStateData.ID_BY_OLD_NAME.object2IntEntrySet()) {
                builtBlockIds.put(e.getKey(), e.getIntValue() >> 4);
                int id = e.getIntValue() >> 4;
                if (id >= 0 && id < 256 && (builtBlockNames[id] == null || e.getKey().compareTo(builtBlockNames[id]) < 0)) builtBlockNames[id] = e.getKey();
            }
            reverseStates = builtReverseStates;
            reverseBlocks = builtReverseBlocks;
            reverseStateKeysByBlock = builtKeysByBlock;
            blockIds = builtBlockIds;
            blockNames = builtBlockNames;
            nearest = new java.util.concurrent.ConcurrentHashMap<>();
            standIns = oneWay;
            standing = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
            standing.addAll(oneWay.values());
            LOG.debug("Built legacy block flattening table: {} states", builtReverseStates.size());
            states = built;
        }
    }

    private static java.nio.file.Path blockTableFile() {
        return net.neoforged.fml.loading.FMLPaths.GAMEDIR.get().resolve(".legacyconnector").resolve("vanilla-blocks-" + dataVersion() + ".txt");
    }

    /**
     * The table of the 4096 legacy ids is the data fixers' answer for each (a few hundred ms on every launch); it depends on the game's data version
     * only, so it is kept next to the item names ({@code vanilla-blocks-<data version>.txt}: key TAB block state string). Any unreadable line
     * discards the file and the table is built again.
     */
    private static boolean loadBlockTable(BlockState[] states) {
        try {
            java.nio.file.Path file = blockTableFile();
            if (!java.nio.file.Files.exists(file)) return false;
            java.util.List<String> lines = java.nio.file.Files.readAllLines(file, java.nio.charset.StandardCharsets.UTF_8);
            if (lines.isEmpty() || !lines.get(0).equals("#4096")) return false;
            BlockState[] read = new BlockState[4096];
            Map<String, BlockState> parsed = new HashMap<>();
            for (int i = 1; i < lines.size(); i++) {
                String line = lines.get(i);
                int tab = line.indexOf('\t');
                int key = Integer.parseInt(line.substring(0, tab));
                String text = line.substring(tab + 1);
                BlockState s = parsed.get(text);
                if (s == null) {
                    s = net.minecraft.commands.arguments.blocks.BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK.asLookup(), text, false).blockState();
                    parsed.put(text, s);
                }
                read[key] = s;
            }
            System.arraycopy(read, 0, states, 0, 4096);
            return true;
        } catch (java.io.IOException | RuntimeException | com.mojang.brigadier.exceptions.CommandSyntaxException e) {
            LOG.debug("Could not read the cache of the legacy block table", e);
            java.util.Arrays.fill(states, null);
            return false;
        }
    }

    private static void saveBlockTable(BlockState[] states) {
        try {
            StringBuilder sb = new StringBuilder("#4096\n");
            for (int key = 0; key < 4096; key++) {
                if (states[key] != null) sb.append(key).append('\t').append(net.minecraft.commands.arguments.blocks.BlockStateParser.serialize(states[key])).append('\n');
            }
            java.nio.file.Path file = blockTableFile();
            java.nio.file.Files.createDirectories(file.getParent());
            java.nio.file.Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            java.nio.file.Files.writeString(tmp, sb, java.nio.charset.StandardCharsets.UTF_8);
            java.nio.file.Files.move(tmp, file, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch (java.io.IOException | RuntimeException e) {
            LOG.debug("Could not write the cache of the legacy block table", e);
        }
    }

    static BlockState upgrade(Dynamic<?> flattened) {
        try {
            @SuppressWarnings("unchecked")
            Dynamic<Tag> input = (Dynamic<Tag>) (Dynamic<?>) new Dynamic<>(NbtOps.INSTANCE, flattened.convert(NbtOps.INSTANCE).getValue());
            Dynamic<Tag> out = DataFixers.getDataFixer().update(References.BLOCK_STATE, input, FLATTENED_BLOCK_VERSION, dataVersion());
            if (!(out.getValue() instanceof CompoundTag tag)) return null;
            return NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), tag);
        } catch (RuntimeException e) {
            if (FixerGuard.abandoned(e)) throw e; // the next key could wait for it for ever
            return null;
        }
    }

    /** The flattened state with only the names changed that changed since: what is left when the fixers cannot be asked (a filled cauldron comes out empty). */
    static BlockState withoutFixers(Dynamic<?> flattened) {
        if (!(flattened.convert(NbtOps.INSTANCE).getValue() instanceof CompoundTag old)) return null;
        CompoundTag tag = old.copy();
        String name = tag.getString("Name");
        tag.putString("Name", LATER_BLOCK_NAMES.getOrDefault(name, LATER_NAMES.getOrDefault(name, name)));
        return NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), tag);
    }

    /** Modern state for a 1.7.10/1.12.2 vanilla block id and metadata. */
    public static BlockState state(int legacyId, int meta) {
        initBlocks();
        if (legacyId < 0 || legacyId > 255) return Blocks.AIR.defaultBlockState();
        BlockState s = states[(legacyId << 4) | (meta & 15)];
        // a metadata the block never used reads as its first valid one (the skull's meta 0, a facing it never had)
        for (int m = 0; legacyId != 0 && (s == null || s.isAir()) && m < 16; m++) s = states[legacyId << 4 | m];
        return s == null ? Blocks.AIR.defaultBlockState() : s;
    }

    /** A vine by its walls alone, as its metadata says it: that it touches the block above as well was worked out for the look of it. */
    private static BlockState vineOnWalls(BlockState state) {
        if (!(state.getBlock() instanceof net.minecraft.world.level.block.VineBlock)) return state;
        boolean walls = state.getValue(net.minecraft.world.level.block.VineBlock.NORTH) || state.getValue(net.minecraft.world.level.block.VineBlock.EAST)
                || state.getValue(net.minecraft.world.level.block.VineBlock.SOUTH) || state.getValue(net.minecraft.world.level.block.VineBlock.WEST);
        return state.setValue(net.minecraft.world.level.block.VineBlock.UP, !walls);
    }

    /** {@code id << 4 | meta} for a modern state, or -1 if the state has no legacy equivalent. */
    public static int legacyKey(BlockState state) {
        initBlocks();
        int head = skullKey(state);
        if (head >= 0) return head;
        int door = doorKey(state);
        if (door >= 0) return door;
        state = oneBed(tallPlant(state));
        state = vineOnWalls(state);
        Integer exact = reverseStates.get(OldLeaves.plain(state));
        if (exact != null) return exact;
        Integer byBlock = reverseBlocks.get(state.getBlock());
        return byBlock == null ? -1 : byBlock;
    }

    /**
     * A door's key, or -1 for any other block. An old door kept in each half only what that half held: the lower one the side and whether it is open,
     * the upper one the hinge and the power (1.12.2: {@code BlockDoor.getMetaFromState}). The upgrade table has one state per metadata and fills in the
     * rest, so by the most shared values a powered lower half read as an upper one, and an open upper half got the hinge of another door.
     */
    private static int doorKey(BlockState state) {
        if (!(state.getBlock() instanceof net.minecraft.world.level.block.DoorBlock)) return -1;
        Integer first = reverseBlocks.get(state.getBlock());
        return first == null ? -1 : first & ~15 | org.kylebeep.legacyconnector.core.NewDoors.metadata(state);
    }

    /**
     * The state an old tall plant's upper half is looked up by. It held only that it was one (metadata 8) and took its kind from the block below; the upgrade table
     * makes that a peony, so the upper half of a sunflower, lilac, rose bush, tall grass or large fern had no entry and read as a lower half.
     */
    private static BlockState tallPlant(BlockState state) {
        if (!(state.getBlock() instanceof net.minecraft.world.level.block.DoublePlantBlock) || !reverseBlocks.containsKey(state.getBlock())) return state;
        var half = net.minecraft.world.level.block.DoublePlantBlock.HALF;
        var upper = net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER;
        return state.getValue(half) == upper ? Blocks.PEONY.defaultBlockState().setValue(half, upper) : state;
    }

    /** Every bed was one block, its colour (since 1.12) in the tile entity: read as the red one, which the upgrade table knows. */
    private static BlockState oneBed(BlockState state) {
        return state.getBlock() instanceof net.minecraft.world.level.block.BedBlock ? Blocks.RED_BED.withPropertiesOf(state) : state;
    }

    /**
     * {@code id << 4 | meta} for a modern state: the exact legacy state, else the legacy state of the same block that shares the most
     * property values (a waterlogged or powered state 1.12 never had), else -1.
     */
    public static int nearestLegacyKey(BlockState state) {
        initBlocks();
        int head = skullKey(state);
        if (head >= 0) return head;
        int door = doorKey(state);
        if (door >= 0) return door;
        state = vineOnWalls(oneBed(tallPlant(state)));
        Integer exact = reverseStates.get(state);
        if (exact != null) return exact;
        Integer known = nearest.get(state);
        if (known != null) return known;
        int best = state.getBlock() instanceof net.minecraft.world.level.block.FlowerPotBlock ? reverseBlocks.getOrDefault(state.getBlock(), -1) : -1;
        int bestScore = -1;
        int[] candidates = reverseStateKeysByBlock.get(state.getBlock());
        if (candidates != null) {
            for (int key : candidates) {
                BlockState s = states[key];
                int score = 0;
                // What the block is attached to (a lever's or button's face, a slab's half) outranks which way it faces, and an opposite
                // facing is nearer than a crossed one: a turned floor lever or button (a facing the legacy floor state never had) reads as
                // the floor one on the same axis, not as a wall one that happens to share the facing.
                for (var p : state.getProperties()) {
                    Object want = state.getValue(p), have = s.getValue(p);
                    if (want instanceof net.minecraft.core.Direction d) {
                        if (have.equals(d)) score += 2;
                        else if (((net.minecraft.core.Direction) have).getAxis() == d.getAxis()) score += 1;
                    } else if (have.equals(want)) {
                        score += 100;
                    }
                }
                if (score > bestScore) {
                    bestScore = score;
                    best = key;
                }
            }
        }
        nearest.put(state, best);
        return best;
    }

    /**
     * The block of today that old code's own block is, for a block that only reads as it (a deepslate ore: the ore; the pumpkin without a face: the carved
     * one; a pot with a plant: the empty pot; a coloured banner: the white one); null for any other block.
     */
    public static Block standIn(Block block) {
        initBlocks();
        return standIns.get(block);
    }

    /** Whether the tables are there; the first question builds them. */
    public static boolean built() {
        return states != null;
    }

    /** Whether other blocks of today read as this one ({@link #standIn}). */
    public static boolean standsForOthers(Block block) {
        initBlocks();
        return standing.contains(block);
    }

    /**
     * Whether the states of one modern block map to more than one legacy block id (a slab and its double slab, a lit and an unlit
     * furnace, redstone ore, lamp, repeater...). Those need a per-state answer: the legacy block of the modern block alone is only
     * the first of them.
     */
    public static boolean splitsAcrossIds(Block block) {
        initBlocks();
        int first = -2;
        for (BlockState s : block.getStateDefinition().getPossibleStates()) {
            Integer key = reverseStates.get(s);
            if (key == null) continue;
            int id = key >> 4;
            if (first == -2) first = id;
            else if (id != first) return true;
        }
        return false;
    }

    /**
     * A liquid's key with the id of its still block (9 water, 11 lava); any other key unchanged. The old game had the flowing block (8, 10)
     * only while a liquid moved: once settled it was the still block with the same metadata, at every level. The reverse table keeps the lowest id.
     */
    public static int settledKey(int key) {
        int id = key >> 4;
        return id == 8 || id == 10 ? key + 16 : key;
    }

    /** The 1.12 registry name ("minecraft:stone") of a legacy numeric block id, or null. */
    public static String legacyName(int legacyId) {
        initBlocks();
        return legacyId < 0 || legacyId >= blockNames.length ? null : blockNames[legacyId];
    }

    /** Numeric id of a legacy block name ("stone" or "minecraft:stone"), or -1. */
    public static int blockId(String legacyName) {
        initBlocks();
        Integer id = blockIds.get(legacyName.indexOf(':') < 0 ? "minecraft:" + legacyName : legacyName);
        return id == null ? -1 : id;
    }

    // ------------------------------------------------------------------ items

    private static synchronized void initItemIds() {
        if (itemIds != null) return;
        itemIds = new HashMap<>();
        for (int id = 0; id < 32000; id++) {
            String name = ItemIdFix.getItem(id);
            if (name != null && !name.equals("minecraft:air")) itemIds.putIfAbsent(name, id);
        }
        initBlocks();
        for (var e : blockIds.entrySet()) itemIds.putIfAbsent(e.getKey(), e.getValue());
    }

    /** Qualifies a 1.7.10 item name and applies the one rename the data fixer's 1.8 era names do not cover. */
    private static String modernised(String legacyName) {
        String name = legacyName.indexOf(':') < 0 ? "minecraft:" + legacyName : legacyName;
        return name.equals("minecraft:cooked_fished") ? "minecraft:cooked_fish" : name;
    }

    public static int itemId(String legacyName) {
        initItemIds();
        Integer id = itemIds.get(modernised(legacyName));
        // ItemIdFix's own table keeps the 1.7.10 spelling ("cooked_fished" is 350): without an id the cooked fish item had no
        // reverse mapping, so modern cooked cod became a stranger to legacy code (no Thaumcraft aspects).
        if (id == null) id = itemIds.get(legacyName.indexOf(':') < 0 ? "minecraft:" + legacyName : legacyName);
        return id == null ? -1 : id;
    }

    /**
     * What the game renamed after the flattening. With the flattening's own table this is all the data fixers do to the id of a bare stack of 1.12.2 and older
     * (the unit test compares the names of those versions with them). They are not asked for it: the first item cost most of a second, each further one a millisecond, and
     * with a mod that changes their types (Trinkets) the first threw and the second never came back, which stopped every start with it ({@link FixerGuard}).
     */
    static final Map<String, String> LATER_NAMES = Map.ofEntries(
            Map.entry("minecraft:acacia_bark", "minecraft:acacia_wood"), Map.entry("minecraft:birch_bark", "minecraft:birch_wood"),
            Map.entry("minecraft:dark_oak_bark", "minecraft:dark_oak_wood"), Map.entry("minecraft:jungle_bark", "minecraft:jungle_wood"),
            Map.entry("minecraft:oak_bark", "minecraft:oak_wood"), Map.entry("minecraft:spruce_bark", "minecraft:spruce_wood"),
            Map.entry("minecraft:cactus_green", "minecraft:green_dye"), Map.entry("minecraft:dandelion_yellow", "minecraft:yellow_dye"),
            Map.entry("minecraft:rose_red", "minecraft:red_dye"), Map.entry("minecraft:clownfish", "minecraft:tropical_fish"),
            Map.entry("minecraft:grass", "minecraft:short_grass"), Map.entry("minecraft:grass_path", "minecraft:dirt_path"),
            Map.entry("minecraft:melon", "minecraft:melon_slice"), Map.entry("minecraft:melon_block", "minecraft:melon"),
            Map.entry("minecraft:speckled_melon", "minecraft:glistering_melon_slice"), Map.entry("minecraft:mob_spawner", "minecraft:spawner"),
            Map.entry("minecraft:portal", "minecraft:nether_portal"), Map.entry("minecraft:purple_shulker_box", "minecraft:shulker_box"),
            Map.entry("minecraft:sign", "minecraft:oak_sign"), Map.entry("minecraft:stone_slab", "minecraft:smooth_stone_slab"),
            Map.entry("minecraft:chorus_fruit_popped", "minecraft:popped_chorus_fruit"), Map.entry("minecraft:scute", "minecraft:turtle_scute"),
            Map.entry("minecraft:spawn_egg", "minecraft:wither_spawn_egg"), Map.entry("minecraft:evocation_illager_spawn_egg", "minecraft:evoker_spawn_egg"),
            Map.entry("minecraft:vindication_illager_spawn_egg", "minecraft:vindicator_spawn_egg"), Map.entry("minecraft:zombie_pigman_spawn_egg", "minecraft:zombified_piglin_spawn_egg"));
    /** Those of blocks that are no items. */
    private static final Map<String, String> LATER_BLOCK_NAMES = Map.of("minecraft:wall_sign", "minecraft:oak_wall_sign", "minecraft:grass_path", "minecraft:dirt_path");

    static String upgradedItem(String name, int damage) {
        String flat = net.minecraft.util.datafix.fixes.ItemStackTheFlatteningFix.updateItem(name, damage);
        if (flat == null) flat = name;
        return LATER_NAMES.getOrDefault(flat, flat);
    }

    /** Per item name: 0 = damage never changes the upgraded item, 1 = the flattening table lists damages, 2 = spawn egg (damage is the entity id). */
    private static final Map<String, Integer> DAMAGE_KIND = new HashMap<>();

    /**
     * The damage value that stands for {@code meta} when the 1.7.10 item is upgraded. The upgrade chain (from data version 1343) reads Damage in
     * exactly these places that can change the item: {@code ItemStackTheFlatteningFix.updateItem} (ids in its table, damages 0..15 in 1.21.1; an
     * unlisted damage answers like damage 0 there), {@code BedItemColorFix} (bed, damage 0), {@code ItemPotionFix} (only changes the id of a potion that already
     * has a tag, which a bare 1.7.10 stack lacks) and {@code ItemSpawnEggFix} (spawn egg: the damage is the entity). Every other id ignores the damage, so a mod that builds
     * a stack for every damage 0..32766 (Caveworld's SubItemHelper, per item without creative subtypes) costs one lookup per id, not one
     * fixer run per value.
     */
    static synchronized int canonicalDamage(String name, int meta) {
        if (meta <= 0) return 0;
        int kind = DAMAGE_KIND.computeIfAbsent(name, n -> {
            if (n.equals("minecraft:spawn_egg")) return 2;
            for (int d = 0; d < 2; d++) if (net.minecraft.util.datafix.fixes.ItemStackTheFlatteningFix.updateItem(n, d) != null) return 1;
            return 0;
        });
        return switch (kind) {
            case 0 -> 0;
            case 1 -> Math.min(meta, FLATTENING_DAMAGES); // damages above the table's largest (15) all answer like an unlisted one
            default -> meta & 255; // the spawn egg: ItemSpawnEggFix reads damage & 255 as the entity id
        };
    }

    /** One above the largest damage of the game's flattening table; checked against the table by the unit test. */
    static final int FLATTENING_DAMAGES = 64;

    /**
     * The item of a legacy double slab, null for anything else. The flattening gives these names no item (the double slab is a state of the slab's block
     * now), so a recipe that makes or uses one had an empty stack. The smooth double slabs (metadata 8, 9, and 15 for quartz, 8 of the second kind) became
     * blocks of their own; the others stand as the full block of their material, which is what a placed double slab looks like most.
     */
    private static Item doubleSlab(String name, int meta) {
        if (meta < 0 || meta > 15) meta = 0; // as the flattening reads a damage it does not list
        return switch (name) {
            case "minecraft:double_stone_slab" -> switch (meta) {
                case 1 -> Items.SANDSTONE;
                case 2 -> Items.OAK_PLANKS; // the old "wood" stone slab
                case 3 -> Items.COBBLESTONE;
                case 4 -> Items.BRICKS;
                case 5 -> Items.STONE_BRICKS;
                case 6 -> Items.NETHER_BRICKS;
                case 7 -> Items.QUARTZ_BLOCK;
                case 9 -> Items.SMOOTH_SANDSTONE;
                case 15 -> Items.SMOOTH_QUARTZ;
                default -> Items.SMOOTH_STONE;
            };
            case "minecraft:double_stone_slab2" -> (meta & 8) != 0 ? Items.SMOOTH_RED_SANDSTONE : Items.RED_SANDSTONE;
            case "minecraft:double_wooden_slab" -> switch (meta & 7) {
                case 1 -> Items.SPRUCE_PLANKS;
                case 2 -> Items.BIRCH_PLANKS;
                case 3 -> Items.JUNGLE_PLANKS;
                case 4 -> Items.ACACIA_PLANKS;
                case 5 -> Items.DARK_OAK_PLANKS;
                default -> Items.OAK_PLANKS;
            };
            default -> null;
        };
    }

    /**
     * The kind in a block's metadata, which also says how the block lies, grows or decays: a stack made with the metadata of a lying spruce log (5) or an upper
     * sandstone slab (9) is spruce and sandstone in both versions, while the flattening lists the kinds alone and takes the rest for the first. Damages that are
     * no metadata (the wildcard) stay as they are.
     */
    private static int kind(String name, int damage) {
        if (damage < 0 || damage > 15) return damage;
        return switch (name) {
            case "minecraft:log", "minecraft:log2", "minecraft:leaves", "minecraft:leaves2" -> damage & 3;
            case "minecraft:sapling", "minecraft:stone_slab", "minecraft:wooden_slab" -> damage & 7;
            case "minecraft:quartz_block" -> damage == 3 || damage == 4 ? 2 : damage; // the lying pillars
            default -> damage;
        };
    }

    /** Modern item for a legacy vanilla item (or block-item) name and metadata/damage. */
    public static synchronized Item item(String legacyName, int meta) {
        String name = modernised(legacyName);
        Item slab = doubleSlab(name, meta);
        if (slab != null) return slab;
        meta = canonicalDamage(name, kind(name, meta));
        String fixedKey = name + "|" + meta;
        Item cached = ITEMS.get(fixedKey);
        if (cached != null) return cached;
        Item result = Items.AIR;
        try {
            result = org.kylebeep.legacyconnector.core.host.HostRegistries.get(BuiltInRegistries.ITEM, ResourceLocation.parse(upgradedItem(name, meta)));
        } catch (RuntimeException e) {
            LOG.debug("Could not upgrade legacy item {}:{}", name, meta, e);
        }
        ITEMS.put(fixedKey, result);
        return result;
    }

    /**
     * The stone ore items of the deepslate ores legacy code knows by their stone form. Legacy code reads the deepslate item as that
     * ore, as it reads the block: machines name their input by the one item they had (IC2's macerator took no deepslate redstone ore).
     * Copper is not listed: no legacy version had a vanilla copper ore.
     */
    private static final class DeepslateOres {
        static final Map<Item, Item> BY_STONE = Map.of(
                net.minecraft.world.item.Items.COAL_ORE, net.minecraft.world.item.Items.DEEPSLATE_COAL_ORE,
                net.minecraft.world.item.Items.IRON_ORE, net.minecraft.world.item.Items.DEEPSLATE_IRON_ORE,
                net.minecraft.world.item.Items.GOLD_ORE, net.minecraft.world.item.Items.DEEPSLATE_GOLD_ORE,
                net.minecraft.world.item.Items.REDSTONE_ORE, net.minecraft.world.item.Items.DEEPSLATE_REDSTONE_ORE,
                net.minecraft.world.item.Items.LAPIS_ORE, net.minecraft.world.item.Items.DEEPSLATE_LAPIS_ORE,
                net.minecraft.world.item.Items.DIAMOND_ORE, net.minecraft.world.item.Items.DEEPSLATE_DIAMOND_ORE,
                net.minecraft.world.item.Items.EMERALD_ORE, net.minecraft.world.item.Items.DEEPSLATE_EMERALD_ORE);
        static final Map<Item, Item> BY_DEEPSLATE = BY_STONE.entrySet().stream()
                .collect(java.util.stream.Collectors.toUnmodifiableMap(Map.Entry::getValue, Map.Entry::getKey));
    }

    /** The deepslate form of a vanilla stone ore item, or null. */
    public static Item deepslateOreItem(Item stone) {
        return DeepslateOres.BY_STONE.get(stone);
    }

    /** The stone ore a vanilla deepslate ore item is to legacy code, or null. */
    public static Item stoneOreItem(Item deepslate) {
        return DeepslateOres.BY_DEEPSLATE.get(deepslate);
    }

    /**
     * Whether legacy code may see the modern item of this name and metadata under them. A double slab only lends the full block of its material, which has
     * an old name of its own (bricks are no stone slab); the smooth ones had no other.
     */
    public static boolean isOldNameOf(String legacyName, int meta) {
        Item slab = doubleSlab(modernised(legacyName), meta);
        return slab == null || meta >= 8 && (slab == Items.SMOOTH_STONE || slab == Items.SMOOTH_SANDSTONE || slab == Items.SMOOTH_QUARTZ || slab == Items.SMOOTH_RED_SANDSTONE);
    }

    /** Builds a reverse index modern item -> (legacy name, meta) for the given legacy names and metas 0..15. */
    public static Map<Item, Object[]> reverseItems(Iterable<String> legacyNames) {
        Map<Item, Object[]> out = new HashMap<>();
        for (String name : legacyNames) {
            for (int meta = 0; meta < 16; meta++) {
                Item item = item(name, meta);
                if (item != Items.AIR && isOldNameOf(name, meta)) out.putIfAbsent(item, new Object[] {name, meta});
            }
        }
        return out;
    }
}
