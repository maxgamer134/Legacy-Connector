package org.kylebeep.legacyconnector.compat.backport;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.ShortTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;
import net.minecraft.util.SimpleBitStorage;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.AbstractBannerBlock;
import net.minecraft.world.level.block.BannerBlock;
import net.minecraft.world.level.block.BeehiveBlock;
import net.minecraft.world.level.block.CaveVinesBlock;
import net.minecraft.world.level.block.ChorusPlantBlock;
import net.minecraft.world.level.block.CrossCollisionBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.GlowLichenBlock;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.WallBannerBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import org.kylebeep.legacyconnector.core.LearnedNames;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Worlds saved while a mod's copies of the game's content were on ({@link BackportSwitches}): the copies in them become the game's blocks. A chunk's tag is
 * rewritten before the game reads it, since the copies are not registered any more and would load as air. What the table does not know is left as it is.
 *
 * <p>{@code level.dat} holds the modern id of every legacy block with its own name ({@code core/MissingContent}). The first save after the switch writes that
 * list without the copies, and chunks nobody visited still hold them, so what was learned is kept in a list of its own.</p>
 */
public final class BackportWorlds {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/BackportWorlds");
    static final String KEY = "backports", TILE = "legacyconnector:legacy_tile_1_7_10";

    /** The mod's block of a modern id; {@code meta}: of an id that is one subtype, else -1; {@code deep}: the layer's deepslate twin of an ore. */
    record Named(String name, int meta, boolean deep) {}

    private static final Named NONE = new Named("", -1, false);
    private static volatile Map<String, Named> learned = Map.of();
    /** The same for items: {@code meta} is the damage the id stands for. */
    private static volatile Map<String, Named> learnedItems = Map.of();
    private static final Map<String, Named> RESOLVED = new ConcurrentHashMap<>();
    private static final Set<String> LOGGED = ConcurrentHashMap.newKeySet();

    private BackportWorlds() {}

    // ------------------------------------------------------------------ level.dat

    /** The world's saved names ({@code legacyconnector_names}), before anything is asked about them. */
    public static void opened(CompoundTag saved) {
        Map<String, Named> next = new HashMap<>(), nextItems = new HashMap<>();
        ListTag own = org.kylebeep.legacyconnector.core.OldNbt.list(saved, KEY, Tag.TAG_COMPOUND);
        for (int i = 0; i < own.size(); i++) {
            if (own.getCompoundOrEmpty(i).getBooleanOr("Item", false)) learnItem(nextItems, own.getCompoundOrEmpty(i));
            else learn(next, own.getCompoundOrEmpty(i), true);
        }
        CompoundTag kinds = saved.getCompoundOrEmpty("names").getCompoundOrEmpty("1.7.10");
        ListTag blocks = org.kylebeep.legacyconnector.core.OldNbt.list(kinds, "block", Tag.TAG_COMPOUND), items = org.kylebeep.legacyconnector.core.OldNbt.list(kinds, "item", Tag.TAG_COMPOUND);
        for (int i = 0; i < blocks.size(); i++) learn(next, blocks.getCompoundOrEmpty(i), true);
        // a subtype with an item of its own has a block of its own under the item's id, which the list of blocks leaves out
        for (int i = 0; i < items.size(); i++) if (items.getCompoundOrEmpty(i).getIntOr("M", 0) != 0) learn(next, items.getCompoundOrEmpty(i), true);
        for (int i = 0; i < items.size(); i++) learnItem(nextItems, items.getCompoundOrEmpty(i));
        RESOLVED.clear();
        LOGGED.clear();
        learnedItems = nextItems;
        learned = next;
    }

    private static void learn(Map<String, Named> into, CompoundTag e, boolean subtype) {
        String id = e.getStringOr("K", ""), name = e.contains("N") ? e.getStringOr("N", "") : id;
        if (BackportIds.known(name)) into.putIfAbsent(id, new Named(name, subtype && e.contains("M") ? e.getIntOr("M", 0) & 15 : -1, false));
    }

    private static void learnItem(Map<String, Named> into, CompoundTag e) {
        String id = e.getStringOr("K", ""), name = e.contains("N") ? e.getStringOr("N", "") : id;
        if (BackportIds.knownItem(name)) into.putIfAbsent(id, new Named(name, e.getIntOr("M", 0), false));
    }

    /** Whether this world was saved with copies and some are switched off now. */
    static boolean active() {
        return !(learned.isEmpty() && learnedItems.isEmpty()) && BackportSwitches.any();
    }

    /** The mod's item of a saved id, or null. */
    static Named savedItem(String id) {
        Named n = learnedItems.get(id);
        return n != null ? n : resolve(id); // the item of a block whose id the list of items leaves out
    }

    public static void saved(CompoundTag out) {
        if (learned.isEmpty() && learnedItems.isEmpty()) return;
        ListTag list = new ListTag();
        learned.forEach((id, n) -> {
            CompoundTag e = new CompoundTag();
            e.putString("K", id);
            e.putString("N", n.name());
            if (n.meta() >= 0) e.putInt("M", n.meta());
            list.add(e);
        });
        learnedItems.forEach((id, n) -> {
            CompoundTag e = new CompoundTag();
            e.putString("K", id);
            e.putString("N", n.name());
            e.putInt("M", n.meta());
            e.putBoolean("Item", true);
            list.add(e);
        });
        out.put(KEY, list);
    }

    /** The game's block or item for a saved name that is gone, or null when it is none of the copies. */
    public static Identifier idOf(boolean block, String name, int meta) {
        if (block) {
            BlockState s = BackportIds.stateOf(name, meta);
            return s == null ? null : BuiltInRegistries.BLOCK.getKey(s.getBlock());
        }
        BackportIds.Entry e = BackportIds.item(name);
        var item = e == null ? null : e.item(meta);
        return item == null ? null : BuiltInRegistries.ITEM.getKey(item);
    }

    // ------------------------------------------------------------------ chunks

    private static Named resolve(String id) {
        Named n = RESOLVED.computeIfAbsent(id, BackportWorlds::find);
        return n == NONE ? null : n;
    }

    /** An id of the list, one of its subtypes ({@code id_5}) or the deepslate twin of either ({@code id_deepslate}, {@code id_deepslate_5}). */
    private static Named find(String id) {
        Named n = learned.get(id);
        if (n != null) return n;
        n = numbered(id);
        if (n == null && id.indexOf(':') > 0) {
            // a subtype under a name of its own that is no item's: worlds saved before the list of blocks had those. The names are kept beside the config
            String[] p = id.split(":", 2);
            String path = LearnedNames.numbered(p[0], p[1]);
            if (path != null) n = numbered(p[0] + ":" + path);
        }
        return n == null ? NONE : n;
    }

    private static Named numbered(String id) {
        int meta = -1, cut = id.lastIndexOf('_');
        if (cut > 0 && id.substring(cut + 1).matches("1?[0-9]") && Integer.parseInt(id.substring(cut + 1)) < 16) {
            meta = Integer.parseInt(id.substring(cut + 1));
            id = id.substring(0, cut);
        }
        boolean deep = id.endsWith("_deepslate");
        if (deep) id = id.substring(0, id.length() - "_deepslate".length());
        Named n = meta < 0 && !deep ? null : learned.get(id);
        return n == null ? null : new Named(n.name(), meta >= 0 ? meta : n.meta(), deep);
    }

    /** What a palette entry of a copy becomes, or null when it stays. */
    static BlockState convert(CompoundTag entry) {
        Named n = resolve(entry.getStringOr("Name", ""));
        if (n == null) return null;
        CompoundTag properties = entry.getCompoundOrEmpty("Properties");
        int meta = n.meta() < 0 ? 0 : n.meta();
        if (properties.contains("meta")) {
            try {
                meta = Integer.parseInt(properties.getStringOr("meta", ""));
            } catch (NumberFormatException e) {
                // the subtype's own value
            }
        }
        BlockState state = BackportIds.stateOf(n.name(), meta);
        if (state == null || !n.deep()) return state;
        Identifier id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        return BuiltInRegistries.BLOCK.getOptional(id.withPrefix("deepslate_")).map(b -> b.withPropertiesOf(state)).orElse(state);
    }

    /** Whether a palette entry is the mod's shulker box: which one it is, its tile entity says. */
    private static boolean box(String id) {
        Named n = resolve(id);
        return n != null && n.name().equals(BackportBoxes.NAME) && BackportBoxes.on();
    }

    /** A copy that is not registered and that nothing here could name: it loads as air, which nobody should have to find out from a hole in a wall. */
    private static void gone(String id) {
        Identifier key = Identifier.tryParse(id);
        if (key == null || !BackportSwitches.any(key.getNamespace()) || BuiltInRegistries.BLOCK.containsKey(BuiltInRegistries.BLOCK.resolve(key)) || !LOGGED.add("gone " + id)) return;
        LOG.error("{} of this world is not known to this version of its mod nor to the list of its copies: it loads as air. Set mods.disableBackportCopies to false to keep it", id);
    }

    private static final class Section {
        CompoundTag states;
        ListTag palette;
        /** By palette index: what the entry becomes, or null. */
        BlockState[] to;
        int[] cells;
    }

    /** Rewrites a chunk's tag as it comes from the disk. */
    public static void chunk(CompoundTag tag, HolderLookup.Provider registries) {
        if (!active()) return;
        boolean held = BackportItems.walk(tag.get("block_entities"), registries) | BackportItems.walk(tag.get("entities"), registries)
                | BackportItems.walk(tag.get("neoforge:attachments"), registries);
        if (held) tag.putBoolean("shouldSave", true);
        Map<Integer, Section> hits = new LinkedHashMap<>();
        ListTag sections = org.kylebeep.legacyconnector.core.OldNbt.list(tag, "sections", Tag.TAG_COMPOUND);
        for (int i = 0; i < sections.size(); i++) {
            Section s = section(sections.getCompoundOrEmpty(i));
            if (s != null) hits.put((int) sections.getCompoundOrEmpty(i).getByteOr("Y", (byte) 0), s);
        }
        if (hits.isEmpty()) return;
        int minX = tag.getIntOr("xPos", 0) << 4, minZ = tag.getIntOr("zPos", 0) << 4;
        ListTag tiles = org.kylebeep.legacyconnector.core.OldNbt.list(tag, "block_entities", Tag.TAG_COMPOUND);
        Map<Long, CompoundTag> tileAt = new HashMap<>();
        for (int i = 0; i < tiles.size(); i++) tileAt.put(BlockPos.asLong(tiles.getCompoundOrEmpty(i).getIntOr("x", 0), tiles.getCompoundOrEmpty(i).getIntOr("y", 0), tiles.getCompoundOrEmpty(i).getIntOr("z", 0)), tiles.getCompoundOrEmpty(i));
        Map<Long, BlockState> changed = new LinkedHashMap<>();
        hits.forEach((y, s) -> rewrite(tag, hits, y, s, minX, minZ, tileAt, changed));
        if (changed.isEmpty()) return;

        ListTag tilesOut = new ListTag();
        for (int i = 0; i < tiles.size(); i++) {
            CompoundTag t = tiles.getCompoundOrEmpty(i);
            if (!changed.containsKey(BlockPos.asLong(t.getIntOr("x", 0), t.getIntOr("y", 0), t.getIntOr("z", 0)))) tilesOut.add(t);
        }
        changed.forEach((at, state) -> {
            CompoundTag old = tileAt.get(at), legacy = old != null && old.getStringOr("id", "").equals(TILE) ? old.getCompoundOrEmpty("legacy") : new CompoundTag();
            BlockPos pos = BlockPos.of(at);
            CompoundTag made = BackportTiles.convert(state, pos, legacy, registries);
            if (made != null) tilesOut.add(made);
            else if (legacy.contains("Items") && LOGGED.add("tile " + state.getBlock())) LOG.warn("{} at {} holds no items in this version, its contents are gone: {}", state.getBlock(), pos.toShortString(), legacy);
        });
        tag.put("block_entities", tilesOut);
        ticks(org.kylebeep.legacyconnector.core.OldNbt.list(tag, "block_ticks", Tag.TAG_COMPOUND), changed);
        tag.putBoolean("shouldSave", true);
    }

    private static Section section(CompoundTag section) {
        CompoundTag states = section.getCompoundOrEmpty("block_states");
        ListTag palette = org.kylebeep.legacyconnector.core.OldNbt.list(states, "palette", Tag.TAG_COMPOUND);
        BlockState[] to = null;
        for (int i = 0; i < palette.size(); i++) {
            BlockState s = convert(palette.getCompoundOrEmpty(i));
            if (s == null && box(palette.getCompoundOrEmpty(i).getStringOr("Name", ""))) s = net.minecraft.world.level.block.Blocks.SHULKER_BOX.defaultBlockState(); // rewrite asks each one's tile
            if (s == null) {
                gone(palette.getCompoundOrEmpty(i).getStringOr("Name", ""));
                continue;
            }
            if (to == null) to = new BlockState[palette.size()];
            to[i] = s;
        }
        if (to == null) return null;
        Section out = new Section();
        out.states = states;
        out.palette = palette;
        out.to = to;
        out.cells = new int[4096];
        if (palette.size() > 1) new SimpleBitStorage(bits(palette.size()), 4096, states.getLongArray("data").orElseGet(() -> new long[0])).unpack(out.cells);
        return out;
    }

    /** {@code PalettedContainer.Strategy.SECTION_STATES}: nothing for one state, at least 4 bits for more. */
    private static int bits(int size) {
        return Math.max(4, net.minecraft.util.Mth.ceillog2(size));
    }

    private static BlockState at(Map<Integer, Section> hits, int x, int y, int z) {
        Section s = hits.get(y >> 4);
        return s == null ? null : s.to[s.cells[(y & 15) << 8 | z << 4 | x]];
    }

    private static void rewrite(CompoundTag tag, Map<Integer, Section> hits, int sectionY, Section s, int minX, int minZ, Map<Long, CompoundTag> tileAt, Map<Long, BlockState> changed) {
        Map<CompoundTag, Integer> index = new LinkedHashMap<>();
        Map<BlockState, Integer> ofState = new java.util.IdentityHashMap<>();
        int[] kept = new int[s.palette.size()], out = new int[4096];
        java.util.Arrays.fill(kept, -1);
        int before = changed.size();
        for (int cell = 0; cell < 4096; cell++) {
            int old = s.cells[cell];
            BlockState state = s.to[old];
            int x = cell & 15, z = cell >> 4 & 15, y = sectionY * 16 + (cell >> 8);
            long at = BlockPos.asLong(minX + x, y, minZ + z);
            CompoundTag tile = state == null ? null : tileAt.get(at);
            if (state != null && state.getBlock() instanceof ShulkerBoxBlock) state = BackportBoxes.state(tile == null ? null : tile.getCompoundOrEmpty("legacy"));
            if (state == null) {
                if (kept[old] < 0) kept[old] = index.computeIfAbsent(s.palette.getCompoundOrEmpty(old), k -> index.size());
                out[cell] = kept[old];
                continue;
            }
            state = placed(state, tile == null ? new CompoundTag() : tile.getCompoundOrEmpty("legacy"), at(hits, x, y - 1, z), at(hits, x, y + 1, z));
            Integer to = ofState.get(state);
            if (to == null) ofState.put(state, to = index.computeIfAbsent(NbtUtils.writeBlockState(state), k -> index.size()));
            out[cell] = to;
            changed.put(at, state);
            if (connects(state)) postProcess(tag, sectionY, (short) (x | (cell >> 8) << 4 | z << 8));
        }
        if (changed.size() == before) return; // only metal shulker boxes
        ListTag palette = new ListTag();
        palette.addAll(index.keySet());
        s.states.put("palette", palette);
        if (palette.size() == 1) s.states.remove("data");
        else s.states.putLongArray("data", new SimpleBitStorage(bits(palette.size()), 4096, out).getRaw());
    }

    /** The parts of a state 1.7.10 kept elsewhere: a door's in its other half, a banner's, a hive's, a lichen's and a vine tip's in the tile entity. */
    private static BlockState placed(BlockState state, CompoundTag tile, BlockState below, BlockState above) {
        if (state.getBlock() instanceof DoorBlock) {
            if (state.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER) {
                if (above == null || above.getBlock() != state.getBlock() || above.getValue(DoorBlock.HALF) != DoubleBlockHalf.UPPER) return state;
                return state.setValue(DoorBlock.HINGE, above.getValue(DoorBlock.HINGE)).setValue(DoorBlock.POWERED, above.getValue(DoorBlock.POWERED));
            }
            if (below == null || below.getBlock() != state.getBlock() || below.getValue(DoorBlock.HALF) != DoubleBlockHalf.LOWER) return state;
            return state.setValue(DoorBlock.FACING, below.getValue(DoorBlock.FACING)).setValue(DoorBlock.OPEN, below.getValue(DoorBlock.OPEN));
        }
        if (state.getBlock() instanceof AbstractBannerBlock && state.hasProperty(BannerBlock.ROTATION)) {
            String color = DyeColor.byId(tile.getIntOr("Base", 0)).getName(); // 0 is white, as the wool it is made of
            int meta = state.getValue(BannerBlock.ROTATION);
            if (!tile.contains("IsStanding") || tile.getBooleanOr("IsStanding", false)) return block(color + "_banner").setValue(BannerBlock.ROTATION, meta);
            // the mod's renderer turns the cloth for 2, 4 and 5; any other value shows as 3 does
            Direction side = meta == 2 || meta == 4 || meta == 5 ? Direction.from3DDataValue(meta) : Direction.SOUTH;
            return block(color + "_wall_banner").setValue(WallBannerBlock.FACING, side);
        }
        if (state.getBlock() instanceof BeehiveBlock) return state.setValue(BeehiveBlock.HONEY_LEVEL, Math.clamp(tile.getIntOr("honeyLevel", 0), 0, 5));
        if (state.getBlock() instanceof GlowLichenBlock && tile.getIntOr("State", 0) != 0) { // a bit for each side it covers
            for (Direction side : Direction.values()) state = state.setValue(MultifaceBlock.getFaceProperty(side), (tile.getIntOr("State", 0) >> side.get3DDataValue() & 1) != 0);
            return state;
        }
        // a sheared tip does not grow on
        if (state.getBlock() instanceof CaveVinesBlock && tile.getBooleanOr("TipSheared", false)) return state.setValue(CaveVinesBlock.AGE, CaveVinesBlock.MAX_AGE);
        return state;
    }

    private static BlockState block(String name) {
        return BuiltInRegistries.BLOCK.getValue(Identifier.withDefaultNamespace(name)).defaultBlockState();
    }

    /** Whether 1.7.10 worked the shape out from the neighbours, and this version saves it. */
    private static boolean connects(BlockState state) {
        var b = state.getBlock();
        return b instanceof CrossCollisionBlock || b instanceof WallBlock || b instanceof StairBlock || b instanceof ChorusPlantBlock;
    }

    /** The game asks the neighbours of these places once the chunk and those around it are there. */
    private static void postProcess(CompoundTag tag, int sectionY, short place) {
        int index = sectionY - tag.getIntOr("yPos", 0);
        if (index < 0) return;
        ListTag all = org.kylebeep.legacyconnector.core.OldNbt.list(tag, "PostProcessing", Tag.TAG_LIST);
        if (all.isEmpty()) tag.put("PostProcessing", all);
        while (all.size() <= index) all.add(new ListTag());
        all.getListOrEmpty(index).add(ShortTag.valueOf(place));
    }

    private static void ticks(ListTag ticks, Map<Long, BlockState> changed) {
        for (int i = 0; i < ticks.size(); i++) {
            CompoundTag t = ticks.getCompoundOrEmpty(i);
            BlockState now = changed.get(BlockPos.asLong(t.getIntOr("x", 0), t.getIntOr("y", 0), t.getIntOr("z", 0)));
            if (now != null && resolve(t.getStringOr("i", "")) != null) t.putString("i", BuiltInRegistries.BLOCK.getKey(now.getBlock()).toString());
        }
    }

    /** For tests. */
    static List<String> learnedIds() {
        return learned.keySet().stream().sorted().toList();
    }
}
