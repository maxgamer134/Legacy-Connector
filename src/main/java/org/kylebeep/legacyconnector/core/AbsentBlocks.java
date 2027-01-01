package org.kylebeep.legacyconnector.core;

import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.SimpleBitStorage;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.neoforged.neoforge.attachment.AttachmentHolder;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.attachment.IAttachmentHolder;
import net.neoforged.neoforge.attachment.IAttachmentSerializer;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Blocks of a world that nothing registers at the moment: their mod was taken out, did not load, or is there in a version without them.
 *
 * <p>Forge 1.12.2 held such a name for its mod ({@code GameData.BlockCallbacks.BlockDummyAir}): the place was air to see and to build in, its number stayed in the
 * chunk, and with the mod the block was back. 1.7.10 left the number in the chunk too, but blocked it ({@code GameData.block}): the mod that came back got the next free
 * one ({@code FMLControlledNamespacedRegistry.add}), so there this is more than the original did. Today's game reads an unknown name as air and the next save of the
 * chunk writes that air, so that one visit cost the land.</p>
 *
 * <p>Here the chunk keeps what stood there beside its blocks: the whole saved state, the block entity and the scheduled ticks. Whenever the chunk is read all of it goes
 * back first ({@link #putBack}), then what renames blocks has its turn, and what is still unknown is taken out again ({@link #takeOut}). A place where something
 * was put in the meantime belongs to that, also when it is gone again ({@link #placed}).</p>
 *
 * <p>Only for the blocks of old mods, which the world's own lists name ({@link #onLevelRead}). Everything else is read as NeoForge reads it, and without such a name no
 * chunk is looked at. What a chunk keeps is in the form of its sections and never larger than they were.</p>
 */
public final class AbsentBlocks {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/MissingMappings");
    private static final String NAME = "absent_blocks";
    static final String KEY = "legacyconnector:" + NAME;
    /**
     * In the kept data: by section ({@code Y}) its {@code states}, each as {@code state} so that renames of saved names find it, and in {@code data} for every cell the number
     * of its state, from 1; 0 is a cell of which nothing is kept.
     */
    private static final String SECTIONS = "sections", STATES = "states", STATE = "state", DATA = "data";
    /** In {@code level.dat}: the names of old mods' blocks that nothing registers now, and of those that are on none of the other lists. */
    static final String WORLD = "legacyconnector_absent_blocks";
    /** What belongs to a place besides its block, in a chunk and in the kept data. */
    private static final List<String> OF_PLACES = List.of("block_entities", "block_ticks", "fluid_ticks");
    private static final Set<String> AIR = Set.of("minecraft:air", "minecraft:cave_air", "minecraft:void_air");

    private static Supplier<AttachmentType<Kept>> type;
    /** Some chunk of this game kept something. */
    private static volatile boolean any;
    /** Names the registry itself has; it does not change while worlds are read. */
    private static final Set<String> REGISTERED = ConcurrentHashMap.newKeySet();
    private static final Set<String> TOLD = ConcurrentHashMap.newKeySet();
    /** The open world's names of old mods' blocks that nothing registers. */
    private static final Set<String> OLD = ConcurrentHashMap.newKeySet();

    private AbsentBlocks() {}

    /** What a chunk keeps. */
    static final class Kept {
        private final CompoundTag tag;
        private final IntSet taken = new IntOpenHashSet();

        Kept(CompoundTag tag) {
            this.tag = tag;
        }

        synchronized void take(int place) {
            taken.add(place);
        }

        /** Null when nothing is left. */
        synchronized CompoundTag save() {
            if (taken.isEmpty()) return tag.copy();
            CompoundTag out = new CompoundTag();
            for (Tag t : tag.getList(SECTIONS, Tag.TAG_COMPOUND)) {
                CompoundTag section = (CompoundTag) t;
                int[] cells = cells(section);
                for (int i = 0; i < 4096; i++) if (taken.contains(section.getByte("Y") << 12 | i)) cells[i] = 0;
                add(out, section.getByte("Y"), states(section), cells);
            }
            if (out.isEmpty()) return null;
            for (String key : OF_PLACES) {
                ListTag list = new ListTag();
                for (Tag t : tag.getList(key, Tag.TAG_COMPOUND)) if (!taken.contains(place((CompoundTag) t))) list.add(t.copy());
                if (!list.isEmpty()) out.put(key, list);
            }
            return out;
        }
    }

    public static void register(DeferredRegister<AttachmentType<?>> types) {
        type = types.register(NAME, AbsentBlocks::newType);
    }

    static AttachmentType<Kept> newType() {
        return AttachmentType.builder(() -> new Kept(new CompoundTag())).serialize(new IAttachmentSerializer<CompoundTag, Kept>() {
            @Override
            public Kept read(IAttachmentHolder holder, CompoundTag tag, HolderLookup.Provider registries) {
                any = true;
                return new Kept(tag.copy());
            }

            @Override
            public CompoundTag write(Kept kept, HolderLookup.Provider registries) {
                return kept.save();
            }
        }).build();
    }

    /** Something is written into a chunk of a running world. */
    public static void placed(ChunkAccess chunk, BlockPos pos, BlockState now) {
        if (!any || now.isAir() || type == null) return;
        chunk.getExistingData(type).ifPresent(kept -> kept.take(place(pos.getX(), pos.getY(), pos.getZ())));
    }

    // ------------------------------------------------------------------ places

    private static int place(int x, int y, int z) {
        return y << 8 | (z & 15) << 4 | x & 15;
    }

    private static int place(CompoundTag t) {
        return place(t.getInt("x"), t.getInt("y"), t.getInt("z"));
    }

    private static int bits(int states) {
        return Math.max(4, Mth.ceillog2(states));
    }

    private static List<CompoundTag> states(CompoundTag keptSection) {
        List<CompoundTag> out = new ArrayList<>();
        for (Tag t : keptSection.getList(STATES, Tag.TAG_COMPOUND)) out.add(((CompoundTag) t).getCompound(STATE));
        return out;
    }

    private static int[] cells(CompoundTag keptSection) {
        int[] cells = new int[4096];
        new SimpleBitStorage(bits(keptSection.getList(STATES, Tag.TAG_COMPOUND).size() + 1), 4096, keptSection.getLongArray(DATA)).unpack(cells);
        return cells;
    }

    /** Adds a section to kept data, without the states no cell has; {@code cells}: numbers in {@code states} from 1. */
    private static void add(CompoundTag kept, int y, List<CompoundTag> states, int[] cells) {
        int[] now = new int[states.size() + 1], out = new int[4096];
        ListTag used = new ListTag();
        for (int i = 0; i < 4096; i++) {
            if (cells[i] == 0) continue;
            if (now[cells[i]] == 0) {
                CompoundTag t = new CompoundTag();
                t.put(STATE, states.get(cells[i] - 1).copy());
                used.add(t);
                now[cells[i]] = used.size();
            }
            out[i] = now[cells[i]];
        }
        if (used.isEmpty()) return;
        CompoundTag section = new CompoundTag();
        section.putByte("Y", (byte) y);
        section.put(STATES, used);
        section.putLongArray(DATA, new SimpleBitStorage(bits(used.size() + 1), 4096, out).getRaw());
        ListTag all = kept.getList(SECTIONS, Tag.TAG_COMPOUND);
        all.add(section);
        kept.put(SECTIONS, all);
    }

    // ------------------------------------------------------------------ the world

    /** The names old mods' blocks have in this world: both lists of {@code level.dat}, and what the last visits without them left. */
    public static void onLevelRead(CompoundTag root) {
        OLD.clear();
        try {
            CompoundTag versions = root.getCompound(MissingContent.KEY).getCompound("names");
            for (String version : versions.getAllKeys()) {
                CompoundTag kinds = versions.getCompound(version);
                old(kinds.getList(MissingContent.Kind.BLOCK.key, Tag.TAG_COMPOUND));
                old(kinds.getCompound(MissingContent.TWINS).getList(MissingContent.Kind.BLOCK.key, Tag.TAG_COMPOUND));
            }
            old(root.getCompound("fml").getCompound("Registries").getCompound("minecraft:block").getList("ids", Tag.TAG_COMPOUND));
            for (Tag name : root.getList(WORLD, Tag.TAG_STRING)) old(name.getAsString());
        } catch (RuntimeException e) {
            LOG.error("Cannot read which blocks of this world were those of old mods", e);
        }
    }

    private static void old(ListTag names) {
        for (Tag t : names) old(((CompoundTag) t).getString("K"));
    }

    private static void old(String name) {
        ResourceLocation id = ResourceLocation.tryParse(name);
        if (id != null && !id.getPath().isEmpty() && !BuiltInRegistries.BLOCK.containsKey(id)) OLD.add(name);
    }

    /** After {@link MissingContent} and {@code MissingMappings1201} wrote their lists. */
    public static void onLevelWrite(CompoundTag root) {
        if (hosted == null) hosted = hosted(BuiltInRegistries.BLOCK);
        var all = new java.util.TreeSet<>(OLD);
        if (!hosted.isEmpty()) {
            all.addAll(hosted);
            CompoundTag versions = root.getCompound(MissingContent.KEY).getCompound("names");
            for (String version : versions.getAllKeys()) {
                for (Tag t : versions.getCompound(version).getList(MissingContent.Kind.BLOCK.key, Tag.TAG_COMPOUND)) all.remove(((CompoundTag) t).getString("K"));
            }
            for (Tag t : root.getCompound("fml").getCompound("Registries").getCompound("minecraft:block").getList("ids", Tag.TAG_COMPOUND)) all.remove(((CompoundTag) t).getString("K"));
        }
        if (all.isEmpty()) return;
        ListTag names = new ListTag();
        for (String name : all) names.add(net.minecraft.nbt.StringTag.valueOf(name));
        root.put(WORLD, names);
    }

    /** The blocks the layer registered for old mods in this game; the registry does not change any more. */
    private static volatile List<String> hosted;

    /**
     * Also what no mod ever named (the deepslate form of its ore, the other blocks of one with many looks) and those of versions that save no list: every such block
     * is of a class of the layer. Blocks of the 1.16.5 to 1.20.1 mods are classes of their own and all on {@code MissingMappings1201}'s list.
     */
    static List<String> hosted(Iterable<net.minecraft.world.level.block.Block> blocks) {
        List<String> out = new ArrayList<>();
        for (var block : blocks) {
            ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block);
            if (!id.getNamespace().equals("minecraft") && !id.getNamespace().equals("legacyconnector") && ofLayer(block.getClass())) out.add(id.toString());
        }
        return out;
    }

    static boolean ofLayer(Class<?> block) {
        for (Class<?> c = block; c != null; c = c.getSuperclass()) if (c.getName().startsWith("org.kylebeep.legacyconnector.") || c.getName().startsWith("legacyconnector.")) return true;
        return false;
    }

    public static void onServerStopped() {
        OLD.clear();
    }

    // ------------------------------------------------------------------ a saved chunk

    /** One section's blocks; {@code PalettedContainer.Strategy.SECTION_STATES}: no numbers for one state, at least 4 bits for more. */
    private static final class Section {
        final CompoundTag states;
        final ListTag palette;
        final int[] cells = new int[4096];

        Section(CompoundTag section) {
            states = section.getCompound("block_states");
            palette = states.getList("palette", Tag.TAG_COMPOUND);
            if (palette.size() > 1) new SimpleBitStorage(bits(palette.size()), 4096, states.getLongArray("data")).unpack(cells);
        }

        int number(CompoundTag state) {
            int at = palette.indexOf(state);
            if (at >= 0) return at;
            palette.add(state.copy());
            return palette.size() - 1;
        }

        void write() {
            if (palette.size() > 1) states.putLongArray("data", new SimpleBitStorage(bits(palette.size()), 4096, cells).getRaw());
        }
    }

    private static CompoundTag kept(CompoundTag chunk) {
        return chunk.getCompound(AttachmentHolder.ATTACHMENTS_NBT_KEY).getCompound(KEY);
    }

    private static void keep(CompoundTag chunk, CompoundTag kept) {
        CompoundTag all = chunk.getCompound(AttachmentHolder.ATTACHMENTS_NBT_KEY);
        if (kept.isEmpty()) all.remove(KEY);
        else all.put(KEY, kept);
        if (all.isEmpty()) chunk.remove(AttachmentHolder.ATTACHMENTS_NBT_KEY);
        else chunk.put(AttachmentHolder.ATTACHMENTS_NBT_KEY, all);
    }

    /**
     * Puts what a saved chunk kept back where there is still air, known or not.
     *
     * @return the places, for {@link #takeOut}; null when the chunk kept nothing
     */
    public static IntSet putBack(CompoundTag chunk) {
        CompoundTag kept = kept(chunk);
        if (kept.isEmpty()) return null;
        IntSet back = new IntOpenHashSet();
        try {
            Map<Integer, Section> sections = new HashMap<>();
            ListTag saved = chunk.getList("sections", Tag.TAG_COMPOUND);
            for (int i = 0; i < saved.size(); i++) {
                CompoundTag s = saved.getCompound(i);
                if (!s.getCompound("block_states").getList("palette", Tag.TAG_COMPOUND).isEmpty()) sections.put((int) s.getByte("Y"), new Section(s));
            }
            Map<Tag, int[]> numbered = new java.util.IdentityHashMap<>(); // all of it is read before anything is changed
            for (Tag t : kept.getList(SECTIONS, Tag.TAG_COMPOUND)) {
                int[] cells = cells((CompoundTag) t);
                int states = ((CompoundTag) t).getList(STATES, Tag.TAG_COMPOUND).size();
                for (int number : cells) if (number > states) throw new IllegalStateException("state " + number + " of " + states);
                numbered.put(t, cells);
            }
            List<Section> changed = new ArrayList<>();
            CompoundTag rest = new CompoundTag();
            for (Tag t : kept.getList(SECTIONS, Tag.TAG_COMPOUND)) {
                CompoundTag from = (CompoundTag) t;
                Section to = sections.get((int) from.getByte("Y"));
                if (to == null) { // not in this form of the chunk
                    ListTag wait = rest.getList(SECTIONS, Tag.TAG_COMPOUND);
                    wait.add(from.copy());
                    rest.put(SECTIONS, wait);
                    continue;
                }
                List<CompoundTag> states = states(from);
                int[] cells = numbered.get(t), numbers = new int[states.size()];
                for (int i = 0; i < numbers.length; i++) {
                    numbers[i] = to.number(states.get(i));
                    OLD.add(states.get(i).getString("Name")); // kept means it was an old mod's
                }
                boolean[] air = new boolean[to.palette.size()];
                for (int i = 0; i < air.length; i++) air[i] = AIR.contains(to.palette.getCompound(i).getString("Name"));
                for (int cell = 0; cell < 4096; cell++) {
                    if (cells[cell] == 0 || !air[to.cells[cell]]) continue;
                    to.cells[cell] = numbers[cells[cell] - 1];
                    back.add(from.getByte("Y") << 12 | cell);
                }
                changed.add(to);
            }
            changed.forEach(Section::write);
            for (String key : OF_PLACES) {
                ListTag from = kept.getList(key, Tag.TAG_COMPOUND), to = chunk.getList(key, Tag.TAG_COMPOUND), wait = new ListTag();
                for (Tag t : from) {
                    int place = place((CompoundTag) t);
                    if (back.contains(place)) to.add(t.copy());
                    else if (!sections.containsKey(place >> 12)) wait.add(t.copy());
                }
                if (!to.isEmpty()) chunk.put(key, to);
                if (!wait.isEmpty()) rest.put(key, wait);
            }
            keep(chunk, rest);
        } catch (RuntimeException e) {
            LOG.error("The blocks of missing mods kept in chunk {}, {} could not be put back; they stay kept", chunk.getInt("xPos"), chunk.getInt("zPos"), e);
            return null;
        }
        return back;
    }

    /** Takes the blocks nothing registers out of a saved chunk, which keeps them; {@code back}: what {@link #putBack} answered. */
    public static void takeOut(CompoundTag chunk, IntSet back) {
        if (back != null || !OLD.isEmpty()) takeOut(chunk, back, AbsentBlocks::known);
    }

    static void takeOut(CompoundTag chunk, IntSet back, Predicate<CompoundTag> known) {
        if (back == null || back != null) return;
        try {
            CompoundTag kept = null;
            IntSet all = new IntOpenHashSet();
            List<Runnable> air = new ArrayList<>();
            ListTag saved = chunk.getList("sections", Tag.TAG_COMPOUND);
            for (int i = 0; i < saved.size(); i++) {
                ListTag palette = saved.getCompound(i).getCompound("block_states").getList("palette", Tag.TAG_COMPOUND);
                int[] numbers = null;
                List<CompoundTag> states = new ArrayList<>();
                for (int k = 0; k < palette.size(); k++) {
                    CompoundTag state = palette.getCompound(k);
                    if (known.test(state)) continue;
                    if (numbers == null) numbers = new int[palette.size()];
                    states.add(state);
                    numbers[k] = states.size();
                    int number = k;
                    air.add(() -> palette.set(number, NbtUtils.writeBlockState(Blocks.AIR.defaultBlockState())));
                }
                if (numbers == null) continue;
                int y = saved.getCompound(i).getByte("Y");
                int[] cells = new Section(saved.getCompound(i)).cells;
                for (int cell = 0; cell < 4096; cell++) {
                    cells[cell] = numbers[cells[cell]];
                    if (cells[cell] != 0) all.add(y << 12 | cell);
                }
                if (kept == null) kept = kept(chunk);
                add(kept, y, states, cells);
                for (CompoundTag state : states) {
                    if (TOLD.add(state.getString("Name"))) {
                        LOG.warn("Nothing registers the block {} now. Where it stands in the world is air until its mod is back; what is built there stays", state.getString("Name"));
                    }
                }
            }
            if (!all.isEmpty()) {
                for (String key : OF_PLACES) {
                    ListTag from = chunk.getList(key, Tag.TAG_COMPOUND), stays = new ListTag(), goes = kept.getList(key, Tag.TAG_COMPOUND);
                    int before = goes.size();
                    for (Tag t : from) (all.contains(place((CompoundTag) t)) ? goes : stays).add(t);
                    if (goes.size() == before) continue;
                    kept.put(key, goes);
                    chunk.put(key, stays);
                }
                keep(chunk, kept);
                if (back != null) back.removeAll(all);
            }
            air.forEach(Runnable::run);
            if (back != null && !back.isEmpty()) stands(chunk);
        } catch (RuntimeException e) {
            LOG.error("The blocks of missing mods in chunk {}, {} could not be kept", chunk.getInt("xPos"), chunk.getInt("zPos"), e);
        }
    }

    /** Blocks are back that the chunk was without: its heights and its light were those of the air. */
    private static void stands(CompoundTag chunk) {
        chunk.remove("Heightmaps");
        chunk.putBoolean("isLightOn", false);
        for (Tag section : chunk.getList("sections", Tag.TAG_COMPOUND)) {
            ((CompoundTag) section).remove("BlockLight");
            ((CompoundTag) section).remove("SkyLight");
        }
        chunk.putBoolean("shouldSave", true);
    }

    private static boolean known(CompoundTag state) {
        String name = state.getString("Name");
        if (name.isEmpty() || REGISTERED.contains(name)) return true;
        ResourceLocation id = ResourceLocation.tryParse(name);
        if (id == null) return true;
        if (BuiltInRegistries.BLOCK.containsKey(id)) {
            REGISTERED.add(name);
            return true;
        }
        return !OLD.contains(name) || BuiltInRegistries.BLOCK.containsKey(BuiltInRegistries.BLOCK.resolve(id)); // not ours to say, or a renamed one
    }
}
