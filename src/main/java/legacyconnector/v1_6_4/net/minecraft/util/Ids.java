package legacyconnector.v1_6_4.net.minecraft.util;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemBlock;
import org.kylebeep.legacyconnector.v1_7_10.bridge.ItemBridge;
import org.kylebeep.legacyconnector.v1_7_10.bridge.NumbersIdEra;

/**
 * The runtime id tables of 1.6.4 mods: one {@link IdRegistry} (filled with the vanilla ids on first use, then with what mods
 * construct) plus the typed arrays {@code Block.blocksList} / {@code Item.itemsList} the legacy code indexes. Mods write their
 * ids as constructor arguments; the facades of Block, Item, ItemStack and World (packages below
 * {@code legacyconnector.v1_6_4}) call in here.
 * <p>The arrays are mirrors kept in step with the registry at every claim. A mod that nulls an entry ({@code blocksList[id] = null}
 * to replace a vanilla block) frees the id for its own claim. Air is id 0 in the registry but {@code blocksList[0]} stays null, as in 1.6.4.
 * Objects that nobody claimed (blocks of 1.7.10 mods, modern blocks) get an id the first time one is asked for.
 */
public final class Ids {
    /**
     * One id space per legacy Minecraft version: 1.4.7, 1.5.2 and 1.6.4 mods each saw their own game, so a 1.4.7 mod's
     * {@code Item.itemsList} checks and configured ids must not meet another version's items (RedPower 1.4.7 next to Crafting Dead
     * 1.6.4 found its ids taken). The space used is the one of the mod whose lifecycle phase is running; outside a phase the caller
     * is found by class loader (only walked when more than one space exists). Modern ids stay unique: they come from the registries.
     */
    private static final class Space {
        IdRegistry registry;
        Block[] blocks;
        Item[] items;
        /** Block ids whose ItemBlock was not there yet when the block was claimed. */
        final List<Integer> pendingItemBlocks = new ArrayList<>();
        /** What the layer gave a number to, not a mod: blocks and items of the modern game and of other mods. */
        final java.util.Set<Object> chosen = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        /** Blocks and items whose number a mod took for its own, to what has it now. */
        final java.util.Map<Object, Object> displaced = new java.util.IdentityHashMap<>();
        /** The numbers {@link #chosen} had while no world was open. */
        java.util.Map<Object, Integer> start;
        /** What the open world says of them, null while there is none. */
        World world;
        /** The same claims while mods load, numbered as builds did before worlds kept their numbers ({@link Ids#earlier}). Done with the first world. */
        IdRegistry earlier;
        /** Numbers of what the game got after these mods' release and no mod asked for: the lists show nothing there, as that release's did. */
        java.util.BitSet later = new java.util.BitSet();
    }

    /** An open world's finished tables. */
    private record World(org.kylebeep.legacyconnector.core.numbers.WorldNumbers blocks, org.kylebeep.legacyconnector.core.numbers.WorldNumbers items) {}

    /** The worlds' tables by version, replaced as a whole. */
    private static volatile java.util.Map<String, World> worlds = java.util.Map.of();

    private static final java.util.Map<String, Space> SPACES = new java.util.LinkedHashMap<>();
    private static final java.util.Map<Object, String> LOADER_VERSION = new java.util.concurrent.ConcurrentHashMap<>();
    /** Mods hosted as another version's (1.2.5 ones run as 1.4.7 mods): their own version, keyed as {@link #LOADER_VERSION}. */
    private static final java.util.Map<Object, String> SOURCE_VERSION = new java.util.concurrent.ConcurrentHashMap<>();
    /** The Minecraft version each mod's jar is for, "1.3.2" too, keyed as {@link #LOADER_VERSION}. */
    private static final java.util.Map<Object, String> RELEASE = new java.util.concurrent.ConcurrentHashMap<>();
    /** The newest release among the mods that share a number space (1.2.5 mods share that of 1.4.7). */
    private static final java.util.Map<String, String> NEWEST = new java.util.concurrent.ConcurrentHashMap<>();
    private static volatile String phaseVersion;
    private static Space current;
    private static String currentVersion;

    private static IdRegistry registry;
    private static Block[] blocks;
    private static Item[] items;
    private static List<Integer> pendingItemBlocks = new ArrayList<>();

    /** A mod's lifecycle phase starts: its version's id space is the one in use. Returns the token for {@link #leave}. */
    public static String enter(String version, ClassLoader modLoader) {
        return enter(version, modLoader, null);
    }

    /** Like {@link #enter(String, ClassLoader)}; the mod's main class tells its module apart when several mods share one class loader. */
    public static String enter(String version, ClassLoader modLoader, Class<?> mainClass) {
        register(version, modLoader, mainClass);
        String previous = phaseVersion;
        phaseVersion = version;
        return previous;
    }

    /**
     * The version of a mod's classes. Before the main class is initialized: a mod that makes its biomes and blocks in its constructor is asked for it there.
     * A release of its own ({@link #markSource}) is marked before this: it decides what the lists of the number space show.
     */
    public static void register(String version, ClassLoader modLoader, Class<?> mainClass) {
        Object key = mainClass != null && mainClass.getModule().isNamed() ? mainClass.getModule() : modLoader;
        if (key != null && LOADER_VERSION.putIfAbsent(key, version) == null) joined(version, SOURCE_VERSION.getOrDefault(key, version));
    }

    /** A mod of {@code release} uses the number space of {@code version}: what its game had is in the lists. */
    private static synchronized void joined(String version, String release) {
        String newest = NEWEST.get(version);
        if (newest != null && lastOwn(newest, true) >= lastOwn(release, true)) return;
        NEWEST.put(version, release);
        Space s = SPACES.get(version);
        if (s == null) return;
        for (int id = s.later.nextSetBit(0); id >= 0; id = s.later.nextSetBit(id + 1)) if (id <= lastOwn(release, id < 256)) show(version, s, id);
    }

    /** Marks a mod hosted as another version's (a 1.2.5 mod, hosted as 1.4.7) with its own version, for {@link #sourceVersionOnStack}. */
    public static void markSource(String source, ClassLoader modLoader, Class<?> mainClass) {
        if (mainClass != null && mainClass.getModule().isNamed()) SOURCE_VERSION.putIfAbsent(mainClass.getModule(), source);
        else if (modLoader != null) SOURCE_VERSION.putIfAbsent(modLoader, source);
    }

    /**
     * {@link #modVersionOnStack}, but a mod hosted as another version's answers its own ("1.2.5" for a 1.2.5 mod): what a mod counted
     * when it read fields by position.
     */
    public static String sourceVersionOnStack() {
        return onStack(SOURCE_VERSION);
    }

    /** Notes the version a mod's jar is for, for {@link #releaseOnStack}. */
    public static void markRelease(String release, ClassLoader modLoader, Class<?> mainClass) {
        if (mainClass != null && mainClass.getModule().isNamed()) RELEASE.putIfAbsent(mainClass.getModule(), release);
        else if (modLoader != null) RELEASE.putIfAbsent(modLoader, release);
    }

    /** The version the jar of the mod whose code is on the stack is for ("1.3.2" where {@link #sourceVersionOnStack} says "1.4.7"), or null when none is. */
    public static String releaseOnStack() {
        return onStack(RELEASE);
    }

    private static String onStack(java.util.Map<Object, String> own) {
        if (LOADER_VERSION.isEmpty()) return null;
        return StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE).walk(frames -> frames
                .map(f -> {
                    Class<?> c = f.getDeclaringClass();
                    Object key = spaceKey(c);
                    if (key == null || !LOADER_VERSION.containsKey(key)) return null;
                    String source = own.get(key);
                    return source != null ? source : LOADER_VERSION.get(key);
                }).filter(java.util.Objects::nonNull).findFirst().orElse(null));
    }

    /** Whether every recipe of that release was a shaped or a shapeless one, with a result: 1.4 added dyed armour and copied maps, whose result is null. */
    public static boolean beforeSpecialRecipes(String source) {
        return source != null && source.matches("(b1\\..*|1\\.[0-3](\\..*)?)");
    }

    public static void leave(String previous) {
        phaseVersion = previous;
    }

    /** The legacy version ("1.6.4", "1.5.2", "1.4.7") of the mod whose code is on the stack, or null when none is registered. */
    public static String modVersionOnStack() {
        if (LOADER_VERSION.isEmpty()) return null;
        return StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE).walk(frames -> frames
                .map(f -> versionOfClass(f.getDeclaringClass())).filter(java.util.Objects::nonNull).findFirst().orElse(null));
    }

    /** Whether a class belongs to a mod with a numeric id space (1.6.4 and older; 1.7.10 mods have none). */
    public static boolean idEraClass(Class<?> cls) {
        return cls.getClassLoader() != null && LOADER_VERSION.containsKey(spaceKey(cls));
    }

    /** The legacy version ("1.6.4", "1.5.2", "1.4.7") of the mod a class belongs to, null for any other class. */
    public static String versionOf(Class<?> cls) {
        return cls.getClassLoader() == null ? null : versionOfClass(cls);
    }

    /** Whether a class belongs to a mod for 1.5.2 or older (those of 1.2.5 and 1.3.2 are hosted as 1.4.7). */
    public static boolean before16(Class<?> cls) {
        if (LOADER_VERSION.isEmpty()) return false;
        String version = versionOf(cls);
        return "1.5.2".equals(version) || "1.4.7".equals(version);
    }

    /** Whether a mod for 1.5.2 or older made this block or item, also when it is an object of the layer's own class ({@code new ItemSword(id, material)}). */
    public static boolean madeBefore16(Object content) {
        if (LOADER_VERSION.isEmpty()) return false;
        var mod = constructedBy(content);
        if (mod == null) mod = constructedIn(content);
        return mod == null ? before16(content.getClass()) : java.util.Set.of("1.5.2", "1.4.7", "1.3.2", "1.2.5").contains(mod.version);
    }

    /** Whether a mod for Minecraft 1.2.5 made this block or item (such a mod is hosted as 1.4.7). */
    public static boolean madeFor125(Object content) {
        if (SOURCE_VERSION.isEmpty()) return false;
        Object key = spaceKey(content.getClass());
        String own = key == null ? null : SOURCE_VERSION.get(key);
        if (own != null) return "1.2.5".equals(own);
        var mod = constructedBy(content);
        if (mod == null) mod = constructedIn(content);
        return mod != null && mod.metadata != null && mod.metadata.has("sourceVersion") && "1.2.5".equals(mod.metadata.get("sourceVersion").getAsString());
    }

    private static final java.util.Set<String> BEFORE_15 = java.util.Set.of("1.4.7", "1.3.2", "1.2.5", "1.1", "1.0");

    /** The version of the mod that made this block or item: its class's, for an object of the layer's own class ({@code new BlockFlower(id)}) that of the mod that constructed it; else null. */
    private static String madeFor(Object content) {
        if (LOADER_VERSION.isEmpty()) return null;
        String own = versionOf(content.getClass());
        if (own != null || !content.getClass().getName().startsWith("legacyconnector.")) return own;
        var mod = constructedBy(content);
        if (mod == null) mod = constructedIn(content);
        return mod == null ? null : mod.version;
    }

    /** Whether a mod for 1.6.4 or older made this block or item (see {@link #madeFor}). Takes a lock for objects of the layer's own classes: keep the answer. */
    public static boolean madeBefore17(Object content) {
        String version = madeFor(content);
        return version != null && (version.equals("1.6.4") || version.equals("1.5.2") || BEFORE_15.contains(version));
    }

    /** Whether a mod for 1.4.7 or older made this block or item. */
    public static boolean madeBefore15(Object content) {
        String version = madeFor(content);
        return version != null && BEFORE_15.contains(version);
    }

    /** The version of the mod a class belongs to, null for any other class (JDK frames have no class loader: the map takes no null key). */
    private static String versionOfClass(Class<?> cls) {
        Object key = spaceKey(cls);
        return key == null ? null : LOADER_VERSION.get(key);
    }

    /** The key a mod's classes are found by: their named module (one per translated jar), else the class loader. */
    private static Object spaceKey(Class<?> cls) {
        Module m = cls.getModule();
        if (m.isNamed() && LOADER_VERSION.containsKey(m)) return m;
        return cls.getClassLoader();
    }

    private static String versionOfCaller() {
        String v = phaseVersion;
        if (v != null) return v;
        if (SPACES.size() <= 1) return SPACES.isEmpty() ? "1.6.4" : SPACES.keySet().iterator().next();
        String found = StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE).walk(frames -> frames
                .map(f -> versionOfClass(f.getDeclaringClass())).filter(java.util.Objects::nonNull).findFirst().orElse(null));
        return found != null ? found : SPACES.keySet().iterator().next();
    }

    /** Runs {@code action} once in every id space (global passes such as registering what mods constructed but never registered). */
    public static synchronized void inEachSpace(Runnable action) {
        for (String v : new ArrayList<>(SPACES.keySet())) {
            String previous = enter(v, null);
            try {
                action.run();
            } finally {
                leave(previous);
            }
        }
    }

    /** The id space a mod of version {@code own} is in now, as {@link #versionOfCaller} finds it (the caller's version is known, so the stack is not walked); null: walk. */
    static String spaceFor(String own) {
        String v = phaseVersion;
        return own == null || v != null || SPACES.size() <= 1 ? versionOfCaller() : own;
    }

    /** The {@code blocksList} of an id space. */
    static synchronized Block[] blocksOf(String version) {
        return space(version).blocks;
    }

    /** What an id space has at the id, null for nothing or an id out of range; gives no ids. */
    static synchronized Block blockIn(String version, int id) {
        Block[] all = blocksOf(version);
        return id > 0 && id < all.length ? all[id] : null;
    }

    /** What the id space of the caller now has at a number whenever it is asked, null for nothing; gives no ids. */
    public static synchronized java.util.function.IntFunction<Block> blocksOfCaller() {
        reg();
        String version = versionOfCaller();
        return id -> blockIn(version, id);
    }

    /** A block's id in an id space, -1 for none; gives no ids. */
    static synchronized int claimedIn(String version, Block block) {
        return space(version).registry.blockId(block);
    }

    /** The ids blocks asked for and did not get, another block had them. */
    private static final java.util.Map<Block, Integer> REFUSED = new java.util.IdentityHashMap<>();

    /** The id the block asked for when it got another, else -1. */
    static synchronized int refusedId(Block block) {
        return REFUSED.getOrDefault(block, -1);
    }

    private Ids() {}

    private static IdRegistry reg() {
        return reg(null);
    }

    /** {@code own}: the version of the mod that asks, null when only the stack knows. */
    private static synchronized IdRegistry reg(String own) {
        String version = spaceFor(own);
        if (current != null && version.equals(currentVersion)) return registry;
        Space space = space(version);
        current = space;
        currentVersion = version;
        registry = space.registry;
        blocks = space.blocks;
        items = space.items;
        pendingItemBlocks = space.pendingItemBlocks;
        return registry;
    }

    private static Space space(String version) {
        Space space = SPACES.computeIfAbsent(version, v -> new Space());
        if (space.registry == null) {
            IdRegistry r = IdRegistry.vanilla(new ShimResolver());
            Block[] b = new Block[IdRegistry.Kind.BLOCK.size];
            Item[] it = new Item[IdRegistry.Kind.ITEM.size];
            for (int id = 1; id < b.length; id++) b[id] = (Block) r.block(id);
            for (int id = 0; id < it.length; id++) it[id] = (Item) r.item(id);
            space.blocks = b;
            space.items = it;
            space.registry = r;
            space.earlier = r.copy().logTo(message -> {});
            String newest = NEWEST.getOrDefault(version, version);
            for (int id = 123; id < 2256; id++) {
                if (id <= lastOwn(newest, id < 256) || !"minecraft".equals(r.ownerOf(id < 256 ? IdRegistry.Kind.BLOCK : IdRegistry.Kind.ITEM, id))) continue;
                space.later.set(id);
                it[id] = null;
                if (id < 256) b[id] = null;
            }
            // chunk generators that work on block ids (MapGenBase.recursiveGenerate with a byte[]) read the same tables
            legacyconnector.v1_7_10.net.minecraft.world.gen.MapGenBase.mcc$blockById = Ids::block;
            legacyconnector.v1_7_10.net.minecraft.world.gen.MapGenBase.mcc$idOfBlock = Ids::claimedBlockId;
        }
        return space;
    }

    /** Puts what came after the mods' release into the lists: a mod asked for its number and may look there for it. */
    private static void show(String version, Space s, int id) {
        if (!s.later.get(id)) return;
        s.later.clear(id);
        if (id < 256) {
            Block block = (Block) s.registry.block(id);
            s.blocks[id] = block;
            if (block != null) BlockTables.claimed(version, id, block, false);
        }
        s.items[id] = (Item) s.registry.item(id);
    }

    /** {@link #show} for the number a question was answered with. */
    private static int asked(int id) {
        if (id > 0) show(currentVersion, current, id);
        return id;
    }

    // ------------------------------------------------------------------ the open world's numbers

    /** The versions that have a number table of their own here. */
    public static synchronized java.util.Set<String> versions() {
        var out = new java.util.TreeSet<>(LOADER_VERSION.values());
        out.addAll(SPACES.keySet());
        return out;
    }

    /** What has a number, by number: the layer's own choices, or everything else. For the modern side, which names them. */
    public static synchronized java.util.Map<Integer, Object> numbered(String version, IdRegistry.Kind kind, boolean chosen) {
        Space s = space(version);
        java.util.Map<Integer, Object> out = new java.util.TreeMap<>();
        for (int id = 1; id < kind.size; id++) {
            if (!s.registry.isTaken(kind, id)) continue;
            Object o = s.registry.get(kind, id);
            if (o != null && s.chosen.contains(o)) {
                if (chosen) out.put(id, o);
            } else if (!chosen) {
                // the place of the item of a block the layer numbered goes with the block
                if (kind == IdRegistry.Kind.ITEM && id < IdRegistry.Kind.BLOCK.size && s.registry.block(id) != null && s.chosen.contains(s.registry.block(id))) continue;
                out.put(id, o == null ? "" : o); // a number of the old game without an object
            }
        }
        return out;
    }

    /**
     * The numbers a build from before worlds kept them gave while mods loaded: what no mod gave one took the highest free number the moment it was first
     * asked for, and a mod's own whose number was taken by then went elsewhere. {@code chosen}: the layer's own choices, or those of the mods' own that
     * stand elsewhere today. What was asked for later depended on the play, or on the order of a
     * mod's walk through the furnace list, which is another at every start.
     */
    public static synchronized java.util.Map<Object, Integer> earlier(String version, boolean chosen) {
        Space s = space(version);
        var out = new java.util.IdentityHashMap<Object, Integer>();
        if (s.earlier == null) return out;
        var start = started(version);
        for (IdRegistry.Kind kind : new IdRegistry.Kind[] {IdRegistry.Kind.BLOCK, IdRegistry.Kind.ITEM}) {
            for (int id = 1; id < kind.size; id++) {
                Object o = s.earlier.get(kind, id);
                if (o == null || o instanceof Block != (kind == IdRegistry.Kind.BLOCK)) continue;
                if (start.containsKey(o)) {
                    if (chosen) out.put(o, id);
                    continue;
                }
                if (chosen) {
                    // a block's own item stood elsewhere where another of its items had been asked for first
                    if (o instanceof ItemBlock ib && start.containsKey(ib.mcc$block()) && s.earlier.blockId(ib.mcc$block()) != id) out.put(o, id);
                    continue;
                }
                // the item of a block the layer numbered goes with the block; some of the old game's things have two places
                if (s.registry.idOf(kind, o) < 0 || s.registry.get(kind, id) == o || o instanceof ItemBlock ib && start.containsKey(ib.mcc$block())) continue;
                out.put(o, id);
            }
        }
        return out;
    }

    /** A claim the way builds made it before worlds kept their numbers; {@code instead}: what a mod cleared the place of. */
    private static void claimEarlier(IdRegistry.Kind kind, Object o, int requested, Object instead) {
        IdRegistry r = current.earlier;
        if (r == null || current.start != null || current.world != null || r.idOf(kind, o) >= 0) return;
        if (instead != null && r.idOf(kind, instead) >= 0) r.release(kind, r.idOf(kind, instead));
        if (kind == IdRegistry.Kind.BLOCK) r.claimBlock(o, requested, "");
        else r.claimItem(o, requested, "");
    }

    /** False when another item of the block has its place. */
    private static boolean claimEarlierBlocksItem(Object block, Item item) {
        IdRegistry r = current.earlier;
        if (r == null || current.start != null || current.world != null || block == null || r.blockId(block) <= 0) return true;
        return r.claimBlockItem(r.blockId(block), item);
    }

    /** What the layer chose before any world was open. */
    public static synchronized java.util.Map<Object, Integer> started(String version) {
        Space s = space(version);
        if (s.start != null) return new java.util.IdentityHashMap<>(s.start);
        var out = new java.util.IdentityHashMap<Object, Integer>();
        for (Object o : s.chosen) out.put(o, o instanceof Block ? s.registry.blockId(o) : s.registry.itemId(o));
        return out;
    }

    /**
     * Uses a world's numbers, or with null those from before one was open. Mods' own keep the numbers their constructors and configs say; what the layer
     * chose moves. The tables and lists are made anew and swapped at once: another thread sees the old or the new ones. {@code shown}: what stands in
     * the lists from the start, because a mod asked for it in this world or while it loaded; the rest joins when it is asked for.
     */
    public static synchronized void useWorld(String version, org.kylebeep.legacyconnector.core.numbers.WorldNumbers b,
            org.kylebeep.legacyconnector.core.numbers.WorldNumbers i, java.util.Map<Object, Integer> shown) {
        Space old = space(version), s = new Space();
        s.registry = old.registry.copy();
        s.blocks = old.blocks.clone();
        s.items = old.items.clone();
        s.pendingItemBlocks.addAll(old.pendingItemBlocks);
        s.displaced.putAll(old.displaced);
        s.start = started(version);
        s.earlier = old.earlier;
        s.later = (java.util.BitSet) old.later.clone();
        for (Object o : old.chosen) drop(s, o);
        s.world = b == null ? null : new World(b, i);
        if (b != null) {
            keep(s.registry, IdRegistry.Kind.BLOCK, b);
            keep(s.registry, IdRegistry.Kind.ITEM, i);
        }
        var numbers = new java.util.IdentityHashMap<Object, Integer>(b == null ? s.start : shown);
        SPACES.put(version, s);
        BlockTables.renumbered(version); // before the ids are given again: what stood at one of them was another block's
        var now = new java.util.HashMap<>(worlds);
        if (s.world == null) now.remove(version);
        else now.put(version, s.world);
        worlds = java.util.Map.copyOf(now);
        current = null; // the next question takes the new tables
        String previous = phaseVersion;
        phaseVersion = version;
        try {
            // blocks first: their items share the number
            numbers.forEach((o, n) -> {
                if (o instanceof Block block) choose(block, n);
            });
            numbers.forEach((o, n) -> {
                // a second item of a block (bark, of the block of the logs) has a number of its own, not the block's
                if (o instanceof Item item && !(item instanceof ItemBlock ib && ib.mcc$block() != null && reg().blockId(ib.mcc$block()) == n && claimBlocksItem(item, ib))) choose(item, n);
            });
        } finally {
            phaseVersion = previous;
        }
    }

    private static void keep(IdRegistry registry, IdRegistry.Kind kind, org.kylebeep.legacyconnector.core.numbers.WorldNumbers world) {
        var ids = new java.util.BitSet(kind.size);
        for (int n : world.saved().numbers().values()) if (n > 0 && n < kind.size) ids.set(n);
        registry.keep(kind, ids::get);
    }

    /** Takes a number the layer chose back. */
    private static void drop(Space s, Object o) {
        IdRegistry.Kind kind = o instanceof Block ? IdRegistry.Kind.BLOCK : IdRegistry.Kind.ITEM;
        int id = s.registry.idOf(kind, o);
        s.chosen.remove(o);
        if (id < 0 || !s.registry.release(kind, id)) return;
        s.items[id] = null;
        if (kind == IdRegistry.Kind.BLOCK) {
            s.blocks[id] = null;
            if (s == current) BlockTables.released(currentVersion, id);
            s.pendingItemBlocks.remove((Integer) id);
        }
    }

    /**
     * A mod's own number goes before one the layer chose: what has it moves. It got the number first only because another mod asked for it while this
     * one had not made its content yet.
     */
    private static Object[] makeRoom(int id) {
        if (id <= 0 || id >= items.length) return null;
        Object block = id < blocks.length ? registry.block(id) : null, o = block != null ? block : registry.item(id);
        if (newerThanTheMod(id)) {
            if (o != null) drop(current, o);
            else registry.vacate(id < 256 ? IdRegistry.Kind.BLOCK : IdRegistry.Kind.ITEM, id);
            current.later.clear(id);
            return o == null ? null : new Object[] {o};
        }
        if (o == null || !current.chosen.contains(o)) return null;
        drop(current, o);
        return new Object[] {o};
    }

    /** The last block and the last item number the game itself used in a release (records left out), for the releases whose table is not the whole one. */
    private static int lastOwn(String version, boolean block) {
        if (version.equals("1.5.2") || version.startsWith("1.5")) return block ? 158 : 408;
        if (version.startsWith("1.4")) return block ? 145 : 403;
        if (version.startsWith("1.3")) return block ? 136 : 388;
        if (version.startsWith("1.2")) return block ? 124 : 385;
        if (version.startsWith("1.1") || version.startsWith("1.0")) return block ? 122 : 383;
        return Integer.MAX_VALUE;
    }

    /**
     * Whether a number is taken only by something of the game that came after the release the asking mod was made for: 1.4.7 had no comparator at 150, and
     * BuildCraft 3.2 puts its oil there and stops the game when it gets another number. The tables start with everything 1.6.4 had.
     */
    private static boolean newerThanTheMod(int id) {
        boolean block = id < 256;
        if (id > 0 && current.later.get(id)) return true;
        if (id <= 122 || id >= 2256 || !"minecraft".equals(registry.ownerOf(block ? IdRegistry.Kind.BLOCK : IdRegistry.Kind.ITEM, id))) return false;
        String version = sourceVersionOnStack();
        if (version == null) version = phaseVersion;
        return version != null && id > lastOwn(version, block);
    }

    /**
     * The number space of the asking mod when the lists of the game's things (recipes, smelting, ore names) hold some its release did not have, else null.
     * A mod that walks one and asks each entry for its number would bring those into {@link #itemsList} while other mods still look for free places.
     */
    public static synchronized String lacking() {
        reg();
        return lastOwn(NEWEST.getOrDefault(currentVersion, currentVersion), true) == Integer.MAX_VALUE ? null : currentVersion;
    }

    /** The newest release among the mods of a number space: a list made for an older one still leaves out what this one had. */
    public static String newest(String space) {
        return NEWEST.getOrDefault(space, space);
    }

    /** Whether such lists leave those out: while mods load. In an open world every number is given away. */
    public static boolean leavesOut(String space) {
        return !worlds.containsKey(space);
    }

    /** Whether the game got the stack's item after the newest release among the mods of the number space ({@link #lacking}). */
    public static synchronized boolean lacks(String space, legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack) {
        Item item = stack == null ? null : stack.getItem();
        if (item == null) return false;
        IdRegistry r = space(space).registry;
        int id = r.itemId(item);
        boolean block = id < 256;
        return id > 122 && id < 2256 && id > lastOwn(NEWEST.getOrDefault(space, space), block)
                && "minecraft".equals(r.ownerOf(block ? IdRegistry.Kind.BLOCK : IdRegistry.Kind.ITEM, id));
    }

    /** What such a list leaves out for the asking mod now; null when nothing. */
    public static java.util.function.Predicate<legacyconnector.v1_7_10.net.minecraft.item.ItemStack> leftOut() {
        String space = lacking();
        return space == null || !leavesOut(space) ? null : stack -> lacks(space, stack);
    }

    private static void again(Object[] moved) {
        if (moved == null) return;
        if (moved[0] instanceof Block block) choose(block, -1);
        else choose((Item) moved[0], -1);
    }

    /** Gives {@code wanted} when it is free, else another number, to something no mod of this version gave one. */
    private static synchronized int choose(Block block, int wanted) {
        IdRegistry r = reg();
        int id = r.blockId(block);
        if (id < 0) id = displacedId(block); // a world saved by an earlier build has a number of its own for it
        if (id >= 0) return id;
        claimEarlier(IdRegistry.Kind.BLOCK, block, -1, null);
        id = claimBlockInternal(block, r.isFreeId(IdRegistry.Kind.BLOCK, wanted) ? wanted : -1);
        if (id >= 0) current.chosen.add(block);
        return id;
    }

    private static synchronized int choose(Item item, int wanted) {
        IdRegistry r = reg();
        int id = r.itemId(item);
        if (id < 0) id = displacedId(item);
        if (id >= 0) return id;
        claimEarlier(IdRegistry.Kind.ITEM, item, -1, null);
        // a world of an earlier build may give a block's number to another of its items; without one an item is never sent there (NumbersIdEra.first)
        if (current.world != null && wanted > 0 && wanted < blocks.length && r.block(wanted) != null && r.claimBlockItem(wanted, item)) {
            items[wanted] = item;
            current.chosen.add(item);
            return wanted;
        }
        id = claimItemInternal(item, r.isFreeId(IdRegistry.Kind.ITEM, wanted) ? wanted : -1);
        if (id >= 0) current.chosen.add(item);
        return id;
    }

    private static synchronized boolean claimBlocksItem(Item item, ItemBlock ib) {
        int blockId = reg().blockId(ib.mcc$block());
        if (blockId > 0 && another(ib)) {
            // builds from before the tables gave the block's number to whichever of its items was asked for first
            claimEarlierBlocksItem(ib.mcc$block(), item);
            return false;
        }
        if (blockId <= 0 || !registry.claimBlockItem(blockId, item)) return false;
        if (!claimEarlierBlocksItem(ib.mcc$block(), item)) claimEarlier(IdRegistry.Kind.ITEM, item, -1, null);
        items[blockId] = item;
        return true;
    }

    /**
     * Whether a block of the old game has another item of its own: bark is an item of the logs' block. A block only the modern game has goes with its one
     * item, whatever that is called (sweet berries).
     */
    private static boolean another(ItemBlock item) {
        var block = item.mcc$block().mcc$vanilla;
        return item.mcc$vanilla != null && block != null && block.legacyId() >= 0 && !item.mcc$vanilla.legacyName().equals(block.legacyName());
    }

    /** The item the open world has at this number, null for none (a block's own item goes with the block). */
    private static Object worldsItem(int id) {
        return current.world == null ? null : NumbersIdEra.at(current.world.items, id, false);
    }

    /** The number something without one gets: the open world's, else the one it has in every game ({@link NumbersIdEra#first}). */
    private static int wanted(Object o) {
        Integer n = ofWorld(o);
        return n != null ? n : NumbersIdEra.first(o);
    }

    /** The number the open world has for it, null for none (an item with its block's number has none of its own). */
    private static Integer ofWorld(Object o) {
        World world = worlds.get(versionOfCaller());
        String name = world == null ? null : NumbersIdEra.nameOf(o);
        return name == null ? null : (o instanceof Block ? world.blocks : world.items).saved().numbers().get(name);
    }

    /** What the open world gave the number to and no mod asked for yet: it joins the lists. Outside this class's lock, the bridges have their own. */
    private static Object ofWorld(int id, boolean block) {
        var all = worlds;
        if (all.isEmpty()) return null;
        World world = all.get(versionOfCaller());
        Object o = world == null ? null : NumbersIdEra.at(block ? world.blocks : world.items, id, block);
        if (o == null) return null;
        int now = o instanceof Block b ? choose(b, id) : choose((Item) o, id);
        return now == id ? o : null;
    }

    /** Test hook: forgets every table, so that the next question makes the game's own again. */
    static synchronized void forgetForTest() {
        BlockTables.forgetForTest();
        REFUSED.clear();
        SPACES.clear();
        NEWEST.clear();
        worlds = java.util.Map.of();
        phaseVersion = null;
        current = null;
        currentVersion = null;
        registry = null;
        blocks = null;
        items = null;
        pendingItemBlocks = new ArrayList<>();
    }

    /** Test hook: replaces the tables (a registry without the game). */
    static synchronized void useForTest(IdRegistry r, Block[] b, Item[] i) {
        Space sp = new Space();
        sp.registry = r;
        sp.blocks = b;
        sp.items = i;
        BlockTables.forgetForTest();
        REFUSED.clear();
        SPACES.clear();
        SPACES.put("1.6.4", sp);
        phaseVersion = null;
        current = sp;
        currentVersion = "1.6.4";
        registry = r;
        blocks = b;
        items = i;
        pendingItemBlocks = sp.pendingItemBlocks;
    }

    // ------------------------------------------------------------------ blocks

    /** {@code Block.blocksList}, the live mirror. */
    public static Block[] blocksList() {
        return blocksList(null);
    }

    /** For a mod of a known version: with mods of several old versions the plain form looks through the stack at every read, and mods read the list per id. */
    public static synchronized Block[] blocksList(String version) {
        reg(version);
        return blocks;
    }

    /** {@code Block.blocksList[id]}: null for air, an unused id or an id out of range. */
    public static Block block(int id) {
        synchronized (Ids.class) {
            reg();
            if (id <= 0 || id >= blocks.length) return null;
            if (current.later.get(id)) {
                if (current.world != null) asked(id);
                return (Block) registry.block(id);
            }
            if (blocks[id] != null || registry.isTaken(IdRegistry.Kind.BLOCK, id)) return blocks[id];
        }
        return (Block) ofWorld(id, true);
    }

    /**
     * The block a pre-1.7 mod means by an id it passes to a shim method: ids of this space (what {@code world.getBlockId} answers), not the host's
     * registry numbers of {@code Block.getBlockById}. Air for 0 and unused ids.
     */
    public static Block blockOrAir(int id) {
        Block b = block(id);
        return b != null ? b : legacyconnector.v1_7_10.net.minecraft.init.Blocks.air;
    }

    /**
     * {@code Block.blocksList[id]} looked up later, in the id space of the caller now. 1.6.4 world generators took block ids
     * ({@code new WorldGenFlowers(id)}) and read {@code blocksList[id]} only when generating: a mod may build its biome decorator
     * before it constructs the block. Never switches the global space (generation runs on worker threads).
     */
    public static java.util.function.Supplier<Block> lazyBlock(int id) {
        String version = versionOfCaller();
        return () -> {
            synchronized (Ids.class) {
                Space s = SPACES.get(version);
                if (s == null || s.blocks == null) return block(id);
                return id <= 0 || id >= s.blocks.length ? null : s.later.get(id) ? (Block) s.registry.block(id) : s.blocks[id];
            }
        };
    }

    /**
     * The number something had before a mod put its own there, else -1. {@code blockID} and {@code itemID} were fields the constructor set: a mod that
     * replaced the logs still compared the world's number with {@code Block.wood.blockID}. Asked when the tables no longer have the object.
     */
    private static int displacedId(Object o) {
        // a replacement can have been replaced in turn; never longer than the map, should two have taken each other's place
        for (int i = current.displaced.size(); i > 0 && o != null; i--) {
            o = current.displaced.get(o);
            int id = o == null ? -1 : registry.idOf(o instanceof Block ? IdRegistry.Kind.BLOCK : IdRegistry.Kind.ITEM, o);
            if (id >= 0) return id;
        }
        return -1;
    }

    /** Id of a block (0 for null and air); a block nobody claimed gets the next free one. */
    public static int blockId(Block block) {
        if (block == null) return 0;
        synchronized (Ids.class) {
            int id = reg().blockId(block);
            if (id < 0) id = displacedId(block);
            if (id >= 0) return asked(id);
        }
        return choose(block, wanted(block));
    }

    /** Id of a block that has one already, else -1 (never claims: for lookups on hot paths over every block). */
    public static synchronized int claimedBlockId(Block block) {
        if (block == null) return 0;
        return reg().blockId(block);
    }

    /**
     * Id of an item in the id space of the caller when it has one already (an ItemBlock has its block's), else -1; never claims.
     * What legacy NBT writes for an id-era mod ({@code new ItemStack(id, count, damage)} reads it back in the same space).
     */
    public static synchronized int claimedItemId(Item item) {
        if (item == null) return 0;
        IdRegistry r = reg();
        int id = r.itemId(item);
        if (id >= 0) return id;
        if (item instanceof ItemBlock ib && ib.mcc$block() != null) {
            int blockId = r.blockId(ib.mcc$block());
            if (blockId > 0 && blockId < items.length && items[blockId] == item) return blockId;
        }
        return -1;
    }

    /** The claim a Block constructor makes: {@code super(id, material)}. */
    public static synchronized void claimBlock(Block block, int requestedId) {
        reg();
        if (r().blockId(block) >= 0) return;
        noteConstructor(block);
        Object[] moved = makeRoom(requestedId);
        claimBlockInternal(block, requestedId);
        again(moved);
    }

    /** The mod whose loading phase constructed each block/item ({@code new Item(id)}, {@code new BlockQuarry(id)}): FML 1.4.7-1.6.4 gave an id to the active mod. */
    private static final java.util.Map<Object, org.kylebeep.legacyconnector.core.LegacyModRecord> CONSTRUCTED_BY = new java.util.IdentityHashMap<>();

    /**
     * Notes the mod whose phase is running when a block or item claims its id. A mod may build content from the shim's own classes
     * ({@code new Item(id).setItemName("paste")}: ExtrabiomesXL's cactus paste), whose class names no mod package, and several mods of one jar
     * share a package (every module's main class in the same package), so the class alone cannot say which mod made the object.
     */
    private static void noteConstructor(Object obj) {
        var active = org.kylebeep.legacyconnector.v1_7_10.LegacyModContainer1710.active();
        if (active != null && active.record() != null) {
            CONSTRUCTED_BY.put(obj, active.record());
        } else if (obj.getClass().getName().startsWith("legacyconnector.")) {
            // static fields of the mod's main class (public static Item claw = new Item(1244)): its class is initialised before the mod is active,
            // and an object of the shim's own class names no mod
            var running = org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge.runningMod();
            if (running != null) CONSTRUCTED_IN.put(obj, running);
        }
    }

    /** The mod whose static initialiser made an object of a shim class, see {@link #noteConstructor}. */
    private static final java.util.Map<Object, org.kylebeep.legacyconnector.core.LegacyModRecord> CONSTRUCTED_IN = new java.util.IdentityHashMap<>();

    /** The mod whose code made a shim-class block or item while no mod's phase ran, or null. */
    public static synchronized org.kylebeep.legacyconnector.core.LegacyModRecord constructedIn(Object obj) {
        return CONSTRUCTED_IN.get(obj);
    }

    /** The mod whose phase constructed a block/item (see {@link #noteConstructor}); null for objects made outside any mod's phase and vanilla content. */
    public static synchronized org.kylebeep.legacyconnector.core.LegacyModRecord constructedBy(Object obj) {
        return CONSTRUCTED_BY.get(obj);
    }

    private static IdRegistry r() {
        return registry;
    }

    private static int claimBlockInternal(Block block, int requested) {
        // a mod that cleared the entry (to replace a vanilla block or another mod's) frees its id; the block it then constructs there
        // takes the cleared block's place (BlockSwaps164)
        Object cleared = null;
        if (requested > 0 && requested < blocks.length && blocks[requested] == null) {
            Object held = registry.get(IdRegistry.Kind.BLOCK, requested);
            if (registry.release(IdRegistry.Kind.BLOCK, requested)) {
                items[requested] = null; // its ItemBlock leaves with it
                cleared = held;
            }
        }
        claimEarlier(IdRegistry.Kind.BLOCK, block, requested, cleared);
        String owner = ownerLabel(block);
        String holder = requested > 0 ? registry.holderOf(IdRegistry.Kind.BLOCK, requested) : null;
        int id = registry.claimBlock(block, requested, owner);
        if (holder != null && id >= 0 && id != requested) noteConflict("block", requested, id, block, owner, holder);
        if (id >= 0) {
            blocks[id] = block;
            if (id != requested && requested > 0) REFUSED.put(block, requested);
            BlockTables.claimed(currentVersion, id, block, cleared == null);
            pendingItemBlocks.add(id);
            if (id == requested && cleared instanceof Block original && original != block) {
                current.displaced.put(original, block);
                org.kylebeep.legacyconnector.v1_6_4.bridge.BlockSwaps164.replaced(original, block);
            }
        }
        return id;
    }

    /**
     * Brings the id table in step with {@code Block.blocksList} where a mod stored a block object into the mirror itself ({@code blocksList[id] =
     * block}, an array store the table never sees): the stored block takes the id, and the block that held it is replaced by it. Returns how many
     * entries moved. Entries a mod only cleared stay as they are (the next claim of that id replaces the block, see {@link #claimBlock}).
     */
    public static synchronized int reconcileBlocks() {
        reg();
        int moved = 0;
        for (int id = 1; id < blocks.length; id++) {
            Block stored = blocks[id];
            if (stored == null) continue;
            Object held = registry.get(IdRegistry.Kind.BLOCK, id);
            if (held == stored) continue;
            int had = registry.blockId(stored);
            if (had >= 0 && had != id) continue; // the same block at two ids (a mod's alias): the table keeps its own id
            if (newerThanTheMod(id)) { // nothing of the mod's game stood there: nothing is replaced
                again(makeRoom(id));
                blocks[id] = stored;
                held = null;
            }
            if (held != null) registry.release(IdRegistry.Kind.BLOCK, id);
            if (!registry.isFreeId(IdRegistry.Kind.BLOCK, id)) continue; // a reserved vanilla id without an object: nothing to take over
            claimEarlier(IdRegistry.Kind.BLOCK, stored, id, held);
            registry.claimBlock(stored, id, ownerLabel(stored));
            BlockTables.claimed(currentVersion, id, stored, held == null);
            pendingItemBlocks.add(id);
            if (held instanceof Block original && original != stored) {
                current.displaced.put(original, stored);
                org.kylebeep.legacyconnector.v1_6_4.bridge.BlockSwaps164.replaced(original, stored);
            }
            moved++;
        }
        return moved;
    }

    // ------------------------------------------------------------------ items

    /** {@code Item.itemsList}, the live mirror (ItemBlocks of blocks registered since the last call are filled in). */
    public static Item[] itemsList() {
        return itemsList(null);
    }

    /** As {@link #blocksList(String)}. */
    public static synchronized Item[] itemsList(String version) {
        reg(version);
        resolvePendingItemBlocks();
        return items;
    }

    public static Item item(int id) {
        Item own = ownItem(id);
        if (own != null) return own;
        if (id > 0 && id < IdRegistry.Kind.ITEM.size && !taken(id)) {
            // a block's item has the block's number
            Item later = (Item) ofWorld(id, false);
            if (later == null && id < IdRegistry.Kind.BLOCK.size && ofWorld(id, true) != null) later = ownItem(id);
            if (later != null) return later;
        }
        if (id < 4096) return null;
        // Saved stacks of two formats reach a numeric reader (Railcraft's new ItemStack(id, ...)): the id of this id space (found above) and
        // the host's bridge id that 0.5.2 and earlier wrote (mod items 4096 and up, modern-only items 20000 and up); an id nobody
        // claimed here is read as the bridge id, outside the lock (ItemBridge has its own)
        try {
            return ItemBridge.byId(id);
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    /** Asks again, whenever it is called, for the item of a number nobody has now: in the number space of the mod that asked first. */
    public static java.util.function.Supplier<Item> later(int id) {
        String version = versionOfCaller();
        return () -> {
            synchronized (Ids.class) {
                String previous = enter(version, null);
                try {
                    return ownItem(id);
                } finally {
                    leave(previous);
                }
            }
        };
    }

    private static synchronized boolean taken(int id) {
        return reg().isTaken(IdRegistry.Kind.ITEM, id);
    }

    private static synchronized Item ownItem(int id) {
        reg();
        if (id < 0 || id >= items.length) return null;
        if (current.later.get(id)) {
            if (current.world != null) asked(id);
            return (Item) registry.item(id);
        }
        if (items[id] == null && id < blocks.length && id > 0) resolvePendingItemBlocks();
        return items[id];
    }

    /** Id of an item (0 for null); an ItemBlock has its block's id, any other unclaimed item gets a free one. */
    public static int itemId(Item item) {
        if (item == null) return 0;
        synchronized (Ids.class) {
            int id = reg().itemId(item);
            if (id < 0) id = displacedId(item);
            // the item of a replaced block had the block's number
            if (id < 0 && item instanceof ItemBlock ib && ib.mcc$block() != null && registry.blockId(ib.mcc$block()) < 0) id = displacedId(ib.mcc$block());
            if (id >= 0) return asked(id);
        }
        Integer own = ofWorld(item);
        if (own == null && item instanceof ItemBlock ib && ib.mcc$block() != null) {
            int blockId = blockId(ib.mcc$block());
            if (blockId > 0 && claimBlocksItem(item, ib)) return blockId;
        }
        return choose(item, wanted(item));
    }

    /** The claim an Item constructor makes: {@code super(id)} puts the item at {@code 256 + id} (an ItemBlock at its block's id). */
    public static synchronized void claimItem(Item item, int constructorId) {
        IdRegistry r = reg();
        if (r.itemId(item) >= 0) return;
        noteConstructor(item);
        int requested = constructorId + 256;
        Object[] moved = makeRoom(requested);
        try {
            claimItemAt(item, requested, r);
        } finally {
            again(moved);
        }
    }

    private static void claimItemAt(Item item, int requested, IdRegistry r) {
        if (requested < blocks.length && r.isTaken(IdRegistry.Kind.BLOCK, requested) && item instanceof ItemBlock) {
            if (r.claimBlockItem(requested, item)) {
                claimEarlierBlocksItem(r.block(requested), item);
                items[requested] = item;
                return;
            }
        }
        claimItemInternal(item, requested);
    }

    private static int claimItemInternal(Item item, int requested) {
        Object cleared = null, before = null;
        if (requested > 0 && requested < items.length && items[requested] == null) {
            // a mod that cleared a vanilla item's entry and takes its id replaces that item (recipes follow, see VanillaReplacements); another
            // mod's item it replaces runs it from then on (ItemSwaps164), an ItemBlock included (a mod's own in place of the one its block got)
            boolean vanilla = "minecraft".equals(registry.ownerOf(IdRegistry.Kind.ITEM, requested));
            Object held = registry.get(IdRegistry.Kind.ITEM, requested);
            if (registry.release(IdRegistry.Kind.ITEM, requested)) {
                before = held;
                if (vanilla && requested >= 256 && held instanceof Item replaced) org.kylebeep.legacyconnector.v1_6_4.bridge.VanillaReplacements.note(replaced, item);
                else if (!vanilla) cleared = held;
            }
        }
        String owner = ownerLabel(item);
        if (cleared != null && item instanceof ItemBlock && requested < blocks.length && registry.isTaken(IdRegistry.Kind.BLOCK, requested)) {
            if (current.earlier != null && current.earlier.itemId(cleared) >= 0) current.earlier.release(IdRegistry.Kind.ITEM, current.earlier.itemId(cleared));
            claimEarlierBlocksItem(registry.block(requested), item);
        } else {
            claimEarlier(IdRegistry.Kind.ITEM, item, requested, cleared);
        }
        String holder = requested > 0 ? registry.holderOf(IdRegistry.Kind.ITEM, requested) : null;
        // an ItemBlock put in place of a mod's ItemBlock keeps its block's id (the id is the block's, not a free item id)
        int id = cleared != null && item instanceof ItemBlock && requested < blocks.length && registry.isTaken(IdRegistry.Kind.BLOCK, requested)
                && registry.claimBlockItem(requested, item) ? requested : registry.claimItem(item, requested, owner);
        if (holder != null && id >= 0 && id != requested) noteConflict("item", requested, id, item, owner, holder);
        if (id >= 0) items[id] = item;
        if (id >= 0 && id == requested && before != null && before != item) current.displaced.put(before, item);
        if (id >= 0 && id == requested && cleared instanceof Item original && original != item && original.mcc$vanilla == null) {
            org.kylebeep.legacyconnector.v1_6_4.bridge.ItemSwaps164.replaced(original, item);
        }
        return id;
    }

    /**
     * {@link #reconcileBlocks} for {@code Item.itemsList}: an item object a mod stored into the mirror itself ({@code itemsList[id] = item}) takes the id,
     * and a mod item that held it is replaced by it (ItemSwaps164). A vanilla item stays (its replacement is VanillaReplacements' case). Returns how many
     * entries moved.
     */
    public static synchronized int reconcileItems() {
        reg();
        resolvePendingItemBlocks();
        int moved = 0;
        for (int id = 1; id < items.length; id++) {
            Item stored = items[id];
            if (stored == null) continue;
            Object held = registry.get(IdRegistry.Kind.ITEM, id);
            if (held == stored) continue;
            boolean later = id >= 256 && newerThanTheMod(id);
            if (!later && "minecraft".equals(registry.ownerOf(IdRegistry.Kind.ITEM, id))) continue;
            int had = registry.itemId(stored);
            if (had >= 0 && had != id) continue; // the same item at two ids: the table keeps its own id
            if (later) {
                again(makeRoom(id));
                items[id] = stored;
                held = null;
            }
            if (held != null) registry.release(IdRegistry.Kind.ITEM, id);
            boolean ok = id < blocks.length && stored instanceof ItemBlock ? registry.claimBlockItem(id, stored)
                    : registry.isFreeId(IdRegistry.Kind.ITEM, id) && registry.claimItem(stored, id, ownerLabel(stored)) == id;
            if (!ok) continue;
            if (held != null && held != stored) current.displaced.put(held, stored);
            if (held instanceof Item original && original != stored && original.mcc$vanilla == null) {
                org.kylebeep.legacyconnector.v1_6_4.bridge.ItemSwaps164.replaced(original, stored);
            }
            moved++;
        }
        return moved;
    }

    /** ItemBlocks of blocks claimed since the last call: the bridge creates them when the block is registered, after the claim. */
    private static void resolvePendingItemBlocks() {
        if (pendingItemBlocks.isEmpty()) return;
        List<Integer> still = new ArrayList<>();
        for (int blockId : pendingItemBlocks) {
            if (items[blockId] != null && registry.get(IdRegistry.Kind.ITEM, blockId) != null) continue;
            Block b = blocks[blockId];
            Item ib = null;
            try {
                ib = b == null ? null : worldsItem(blockId) instanceof Item other ? other : ItemBridge.fromBlock(b);
            } catch (RuntimeException ignored) {
                // not registered yet
            }
            if (ib != null && registry.claimBlockItem(blockId, ib)) {
                items[blockId] = ib;
                claimEarlierBlocksItem(b, ib);
            } else if (ib == null) still.add(blockId);
        }
        pendingItemBlocks.clear();
        pendingItemBlocks.addAll(still);
    }

    private static String ownerLabel() {
        return "a 1.6.4 mod";
    }

    /** The mod that built {@code obj} ("mod xycraft"), for the id conflict messages. */
    private static String ownerLabel(Object obj) {
        try {
            String mod = obj == null ? null : org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge.modIdOf(obj.getClass());
            return mod != null ? "mod " + mod : ownerLabel();
        } catch (RuntimeException | LinkageError e) {
            return ownerLabel();
        }
    }

    /** Only a mod whose own config file lists ids can be told to change one there; the others (no such option) just have the id moved. */
    private static String configHint(String owner, String holder, String kind) {
        for (String who : new String[] {owner, holder}) {
            try {
                String mod = who.startsWith("mod ") ? who.substring(4) : who;
                java.nio.file.Path cfg = net.neoforged.fml.loading.FMLPaths.CONFIGDIR.get().resolve(mod + ".cfg");
                if (java.nio.file.Files.isRegularFile(cfg) && java.nio.file.Files.readString(cfg).toLowerCase(java.util.Locale.ROOT).contains(kind)) {
                    return "; if " + mod + " fails to load or misbehaves, its config file lists " + kind + " ids you can change";
                }
            } catch (Exception | LinkageError e) {
                // no config folder (unit tests), unreadable file
            }
        }
        return "";
    }

    /**
     * A numeric id that two legacy mods asked for (default ids of old mods collide; players fixed them in the configs). Forge threw
     * "Slot N is already occupied"; the layer moves the later one to a free id and says so in the log and the degraded report, naming both
     * mods. A mod that reads its own id again (a config key it wrote, a hard-coded {@code blocksList[220]}) may still fail: raise the id in that
     * mod's config file.
     */
    private static void noteConflict(String kind, int requested, int movedTo, Object obj, String owner, String holder) {
        String message = "numeric " + kind + " id " + requested + " is wanted by " + owner + " (" + obj + ") and already held by " + holder
                + ": the layer moved it to " + movedTo + " (nothing needs doing" + configHint(owner, holder, kind) + ")";
        try {
            org.kylebeep.legacyconnector.core.degraded.Degraded.note(org.kylebeep.legacyconnector.core.degraded.Degraded.Category.ID_CONFLICT,
                    owner.startsWith("mod ") ? owner.substring(4) : owner, kind + " " + requested, message);
        } catch (RuntimeException | LinkageError e) {
            // no runtime collector (unit tests)
        }
    }

    // ------------------------------------------------------------------ config ids

    /** Whether a block id is unused (Forge's {@code Configuration.getBlock} avoids taken ids). A mod that nulled the entry counts as free. */
    public static synchronized boolean blockIdFree(int id) {
        IdRegistry r = reg();
        if (id <= 0 || id >= blocks.length) return false;
        return blockIdUnused(id) || chosenHas(id) || newerThanTheMod(id);
    }

    /**
     * Whether nothing at all has a block id: what a search for another number may hand out. A number something newer or the layer's choice has is free for
     * the mod that names it, but it is in the lists until the mod's block is made, or gets there when another mod asks for it, and a mod that looks first
     * (Immibis Core: "Slot 404 already occupied") stops.
     */
    public static synchronized boolean blockIdUnused(int id) {
        IdRegistry r = reg();
        if (id <= 0 || id >= blocks.length) return false;
        return r.isFreeId(IdRegistry.Kind.BLOCK, id) || blocks[id] == null && r.get(IdRegistry.Kind.BLOCK, id) != null && !current.later.get(id);
    }

    /** {@link #blockIdUnused} for an item id. */
    public static synchronized boolean itemIdUnused(int id) {
        return id > 0 && id < items().length && registry.isFreeId(IdRegistry.Kind.ITEM, id);
    }

    private static Item[] items() {
        reg();
        return items;
    }

    public static synchronized boolean itemIdFree(int id) {
        IdRegistry r = reg();
        if (id <= 0 || id >= items.length) return false;
        return r.isFreeId(IdRegistry.Kind.ITEM, id) || chosenHas(id) || newerThanTheMod(id);
    }

    /** Whether only the layer's choice has the number: it moves when a mod wants it. */
    private static boolean chosenHas(int id) {
        Object block = id < blocks.length ? registry.block(id) : null, o = block != null ? block : registry.item(id);
        return o != null && current.chosen.contains(o);
    }

    public static int blockTableSize() {
        return IdRegistry.Kind.BLOCK.size;
    }

    public static int itemTableSize() {
        return IdRegistry.Kind.ITEM.size;
    }

    // ------------------------------------------------------------------ misc

    /** A vanilla block by 1.7.10 registry name, for the statics the shim's {@code Blocks} lacks; null if unknown. */
    public static Object vanillaBlock(String name) {
        try {
            return org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge.byName(name);
        } catch (RuntimeException e) {
            return null;
        }
    }

    public static Object vanillaItem(String name) {
        try {
            return ItemBridge.byName(name);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** The object when it is an instance of {@code type}, else null (a vanilla wrapper of another class than the 1.6.4 field type). */
    /**
     * Vanilla statics a mod assigned ({@code Block.ice = new ...}, {@code Item.bow = ...}): 1.4.7 to 1.6.4 mods replaced vanilla blocks and
     * items by clearing their id and assigning the static, and read the static afterwards. Keyed by the vanilla object the static stood for.
     */
    private static volatile java.util.Map<Object, Object> assignedStatics = java.util.Map.of();
    private static final Object NULL = new Object();

    /** The legacy view of a vanilla static: what a mod assigned to it, else the vanilla object. */
    public static <T> T vanillaStatic(Class<T> type, Object vanilla) {
        java.util.Map<Object, Object> assigned = assignedStatics;
        Object value = assigned.isEmpty() ? null : assigned.get(vanilla);
        if (value == NULL) return null;
        return as(type, value != null ? value : vanilla);
    }

    /** A mod assigned the vanilla static that stood for {@code vanilla}. */
    public static synchronized void assignStatic(Object vanilla, Object value) {
        if (vanilla == null) return;
        java.util.Map<Object, Object> next = new java.util.IdentityHashMap<>(assignedStatics);
        if (value == vanilla) next.remove(vanilla);
        else next.put(vanilla, value == null ? NULL : value);
        assignedStatics = java.util.Collections.unmodifiableMap(next);
    }

    public static <T> T as(Class<T> type, Object value) {
        return type.isInstance(value) ? type.cast(value) : null;
    }
}
