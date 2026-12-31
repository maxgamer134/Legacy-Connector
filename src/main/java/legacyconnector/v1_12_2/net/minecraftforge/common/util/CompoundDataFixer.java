package legacyconnector.v1_12_2.net.minecraftforge.common.util;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.util.datafix.DataFixer;
import legacyconnector.v1_12_2.net.minecraft.util.datafix.FixTypes;
import legacyconnector.v1_12_2.net.minecraft.util.datafix.IDataFixer;
import legacyconnector.v1_12_2.net.minecraft.util.datafix.IDataWalker;
import legacyconnector.v1_12_2.net.minecraft.util.datafix.IFixType;
import legacyconnector.v1_12_2.net.minecraft.util.datafix.IFixableData;
import legacyconnector.v1_12_2.net.minecraft.util.datafix.walkers.VanillaSaveWalkers;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Forge's data fixer: vanilla's fixes and walkers plus each mod's own fixes, run for data saved with an older version of that mod (the versions
 * are kept in the data's {@code ForgeDataVersion} tag). As in Forge the versions of the outer data also count for everything a walker reaches.
 *
 * <p>Unlike Forge's, a mod's fix or walker that throws does not fail the load: what it was given stays as it was. For a tile entity or entity that
 * is all it holds: none of that mod's fixes counts there, and {@link #HELD} says so, for Forge never wrote such data back under the new version.
 * {@link #process(IFixType, NBTTagCompound)} never changes the compound it is given; it hands that one back when there is nothing to do.
 */
public class CompoundDataFixer extends DataFixer {
    /** The game's: it has the game's walkers. The fixes of the game's own data are the layer's, which reads old worlds itself. */
    public static final CompoundDataFixer INSTANCE = mcc$withWalkers();
    public static final String VERSIONS = "ForgeDataVersion";
    /**
     * In a tile entity or entity that comes out of {@link #process}, by itself or in its chunk: the mods of whom a fix threw on it, with the version its
     * data still has for each. What an item, a player or a structure template carries is not marked: nobody would take the mark out there.
     */
    public static final String HELD = "legacyconnector:held_versions";
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/DataFix");
    private static final AtomicInteger FAILURES = new AtomicInteger();
    private final Map<String, ModFixs> modFixers = new LinkedHashMap<>();
    private final Set<String> said = ConcurrentHashMap.newKeySet();
    /** Whether any mod registered a fixer or a fix: without one nothing is stamped, copied or run. */
    private volatile boolean active;

    /** Whether the game's own fixes run too ({@code DataFixesManager.createFixer}). */
    private final boolean ofGame;

    /** A mod's own, over the fixer it is to extend: empty until something is registered with it. */
    public CompoundDataFixer(DataFixer vanilla) {
        this(false);
    }

    public CompoundDataFixer() {
        this(false);
    }

    private CompoundDataFixer(boolean ofGame) {
        this.ofGame = ofGame;
        this.active = ofGame;
    }

    /** One that knows where the game's saves hold items, entities and tile entities. */
    public static CompoundDataFixer mcc$withWalkers() {
        CompoundDataFixer fixer = new CompoundDataFixer(false);
        VanillaSaveWalkers.register(fixer);
        return fixer;
    }

    /** {@code DataFixesManager.createFixer}: a new one each time, with the game's walkers and its fixes up to 1.12.2. */
    public static CompoundDataFixer mcc$ofGame() {
        CompoundDataFixer fixer = new CompoundDataFixer(true);
        VanillaSaveWalkers.register(fixer);
        return fixer;
    }

    private static void validate(String modid) {
        if (!modid.equals(modid.toLowerCase(java.util.Locale.ENGLISH))) throw new IllegalArgumentException("Mod ID is not lower case: " + modid);
        if (modid.length() > 64) throw new IllegalArgumentException("Mod ID is to long: " + modid);
    }

    /** Forge's rules: a lower-case id of at most 64 characters, once per fixer; the game itself is there from the start. */
    public synchronized ModFixs init(String modid, int version) {
        validate(modid);
        if (modid.equals("minecraft") || modFixers.containsKey(modid)) {
            throw new IllegalStateException("Attempted to initalize DataFixer for " + modid + " twice");
        }
        ModFixs fixs = new ModFixs(modid, version);
        modFixers.put(modid, fixs);
        active = true;
        return fixs;
    }

    @Override
    public synchronized void registerFix(IFixType type, IFixableData fixable) {
        super.registerFix(type, fixable);
        active = true;
    }

    public boolean mcc$active() {
        return active;
    }

    private synchronized ModFixs[] mods() {
        return modFixers.values().toArray(new ModFixs[0]);
    }

    /** Whether data with {@code holder}'s versions is behind some mod. */
    public boolean mcc$outdated(NBTTagCompound holder) {
        Map<String, Integer> versions = versions(holder);
        for (ModFixs mod : mods()) {
            if (versions.getOrDefault(mod.mod, -1) < mod.version) return true;
        }
        return false;
    }

    private static Map<String, Integer> versions(NBTTagCompound compound) {
        Map<String, Integer> versions = new LinkedHashMap<>();
        if (compound.hasKey(VERSIONS, 10)) {
            // read from the modern tag: asking the view for the child would cache a view in the caller's compound
            net.minecraft.nbt.CompoundTag forge = compound.mcc$modern().getCompound(VERSIONS);
            for (String mod : forge.getAllKeys()) versions.put(mod, forge.getInt(mod));
        }
        return versions;
    }

    @Override
    public NBTTagCompound process(IFixType type, NBTTagCompound compound) {
        if (!active) return compound;
        Map<String, Integer> versions = versions(compound);
        int vanilla = versions.getOrDefault("minecraft", compound.hasKey("DataVersion", 99) ? compound.getInteger("DataVersion") : -1);
        boolean marked = type == FixTypes.CHUNK || type == FixTypes.BLOCK_ENTITY || type == FixTypes.ENTITY;
        return run(type, compound, vanilla, versions, null, marked, false);
    }

    /** Only {@link #process(IFixType, NBTTagCompound)} knows the versions of the data; the game's options are the one kind without mods' fixes. */
    @Override
    public NBTTagCompound process(IFixType type, NBTTagCompound compound, int versionIn) {
        if (type != FixTypes.OPTIONS) throw new IllegalStateException("Do not call recursive process directly on DataFixer!");
        if (ofGame && versionIn < VERSION) compound = ofGame(type, compound, versionIn);
        for (IFixableData fix : fixesOf(type)) if (fix.getFixVersion() > versionIn) compound = fix.fixTagCompound(compound);
        return compound;
    }

    /** What the game's own data converter calls that kind of data; null for a mod's. */
    private static com.mojang.datafixers.DSL.TypeReference reference(IFixType type) {
        if (!(type instanceof FixTypes known)) return null;
        return switch (known) {
            case LEVEL -> net.minecraft.util.datafix.fixes.References.LEVEL;
            case PLAYER -> net.minecraft.util.datafix.fixes.References.PLAYER;
            case CHUNK -> net.minecraft.util.datafix.fixes.References.CHUNK;
            case BLOCK_ENTITY -> net.minecraft.util.datafix.fixes.References.BLOCK_ENTITY;
            case ENTITY -> net.minecraft.util.datafix.fixes.References.ENTITY;
            case ITEM_INSTANCE -> net.minecraft.util.datafix.fixes.References.ITEM_STACK;
            case OPTIONS -> net.minecraft.util.datafix.fixes.References.OPTIONS;
            case STRUCTURE -> net.minecraft.util.datafix.fixes.References.STRUCTURE;
        };
    }

    /** The game's own converter from {@code from} to 1.12.2, on a copy; it goes down into what the data holds by itself. */
    private static NBTTagCompound ofGame(IFixType type, NBTTagCompound compound, int from) {
        var reference = reference(type);
        if (reference == null) return compound;
        try {
            var data = new com.mojang.serialization.Dynamic<net.minecraft.nbt.Tag>(net.minecraft.nbt.NbtOps.INSTANCE, compound.copy().mcc$modern());
            var fixed = net.minecraft.util.datafix.DataFixers.getDataFixer().update(reference, data, from, VERSION).getValue();
            return fixed instanceof net.minecraft.nbt.CompoundTag tag ? new NBTTagCompound(tag) : compound;
        } catch (RuntimeException | LinkageError | StackOverflowError | AssertionError e) {
            failed("a data fix of the game", type, e);
            return compound;
        }
    }

    /** Whether the game's converter knows what such data holds: not a mod's tile entity, entity or item. */
    private static boolean seenByGame(IFixType type, NBTTagCompound compound) {
        String id = compound.getString("id");
        return reference(type) != null && (id.startsWith("minecraft:") || id.indexOf(':') < 0 && id.indexOf('.') < 0);
    }

    /**
     * {@code held}: the mods whose fixes threw somewhere in the tile entity or entity that is being fixed, null outside of one. It is fixed anew without
     * those, from what it was, so that no fix of theirs has run on a part of it and runs there again when they are tried the next time.
     */
    private NBTTagCompound run(IFixType type, NBTTagCompound compound, int vanilla, Map<String, Integer> versions, Map<String, Integer> held, boolean marked,
            boolean gameDone) {
        if (held != null || type != FixTypes.BLOCK_ENTITY && type != FixTypes.ENTITY) return pass(type, compound, vanilla, versions, held, marked, gameDone);
        Map<String, Integer> threw = new LinkedHashMap<>();
        while (true) {
            int before = threw.size();
            NBTTagCompound fixed = pass(type, compound, vanilla, versions, threw, marked, gameDone);
            if (threw.size() > before) continue;
            if (threw.isEmpty() || !marked) return fixed;
            if (fixed == compound) fixed = compound.copy();
            net.minecraft.nbt.CompoundTag kept = new net.minecraft.nbt.CompoundTag();
            threw.forEach(kept::putInt);
            mark(fixed.mcc$modern(), kept);
            return fixed;
        }
    }

    /** Whoever rides it is fixed with it, and becomes an entity of its own again when it is read. */
    private static void mark(net.minecraft.nbt.CompoundTag data, net.minecraft.nbt.CompoundTag kept) {
        data.put(HELD, kept.copy());
        net.minecraft.nbt.ListTag riders = data.getList("Passengers", net.minecraft.nbt.Tag.TAG_COMPOUND);
        for (int i = 0; i < riders.size(); i++) mark(riders.getCompound(i), kept);
        if (data.contains("Riding", net.minecraft.nbt.Tag.TAG_COMPOUND)) mark(data.getCompound("Riding"), kept);
    }

    /** Forge's order: vanilla first, then the mods; each that is behind runs its fixes and then the type's walkers. */
    private NBTTagCompound pass(IFixType type, NBTTagCompound compound, int vanilla, Map<String, Integer> versions, Map<String, Integer> held, boolean marked,
            boolean gameDone) {
        boolean insideDone = seenByGame(type, compound);
        IDataFixer nested = new IDataFixer() {
            @Override
            public NBTTagCompound process(IFixType t, NBTTagCompound c, int versionIn) {
                return run(t, c, vanilla, versions, held, marked, insideDone);
            }
        };
        if (vanilla < VERSION) {
            if (ofGame && !gameDone) compound = ofGame(type, compound, vanilla);
            compound = fix(compound, fixesOf(type), vanilla, "minecraft", type, null);
            compound = walk(nested, type, compound, vanilla);
        }
        for (ModFixs mod : mods()) {
            int saved = versions.getOrDefault(mod.mod, -1);
            if (saved >= mod.version || held != null && held.containsKey(mod.mod)) continue;
            compound = fix(compound, mod.getFixes(type), saved, mod.mod, type, held);
            compound = walk(nested, type, compound, vanilla);
        }
        return compound;
    }

    /** One mod's fixes newer than {@code saved}, on a copy: when one of them throws, none of them counts, as each expects the one before it. */
    private static NBTTagCompound fix(NBTTagCompound data, List<IFixableData> fixes, int saved, String mod, IFixType type, Map<String, Integer> held) {
        if (fixes.isEmpty()) return data;
        try {
            NBTTagCompound work = null;
            for (IFixableData fix : fixes) {
                if (fix.getFixVersion() <= saved) continue;
                work = Objects.requireNonNull(fix.fixTagCompound(work != null ? work : data.copy()), "the fix returned null");
            }
            return work != null ? work : data;
        } catch (RuntimeException | LinkageError | StackOverflowError | AssertionError e) {
            failed("a data fix of " + mod, type, e);
            if (held != null) held.put(mod, saved);
            return data;
        }
    }

    private NBTTagCompound walk(IDataFixer nested, IFixType type, NBTTagCompound compound, int vanilla) {
        List<IDataWalker> walkers = walkersOf(type);
        if (walkers.isEmpty()) return compound;
        try {
            NBTTagCompound work = compound.copy();
            for (IDataWalker walker : walkers) work = Objects.requireNonNull(walker.process(nested, work, vanilla), "the walker returned null");
            return work;
        } catch (RuntimeException | LinkageError | StackOverflowError | AssertionError e) {
            // one of them threw and may have left the copy half changed: again, each on a copy of its own, so that the others still reach their data
            for (IDataWalker walker : walkers) {
                try {
                    compound = Objects.requireNonNull(walker.process(nested, compound.copy(), vanilla), "the walker returned null");
                } catch (RuntimeException | LinkageError | StackOverflowError | AssertionError one) {
                    failed("the data walker " + walker.getClass().getName(), type, one);
                }
            }
            return compound;
        }
    }

    private static void failed(String what, IFixType type, Throwable e) {
        int n = FAILURES.incrementAndGet();
        if (n <= 20) LOG.error("{} failed on {} data; that data is left as it was{}", what, type, n == 20 ? " (further failures are counted only)" : "", e);
        else if (n % 1000 == 0) LOG.error("{} data fix failures so far", n);
    }

    /**
     * For data whose versions are not known and may well be current: only the fixes that give it another {@code id} are taken, mod by mod. No
     * walkers run, so what it contains is left alone (running a fix a second time is not safe for every fix).
     */
    public NBTTagCompound mcc$renamed(IFixType type, NBTTagCompound compound) {
        for (ModFixs mod : mods()) {
            NBTTagCompound out = fix(compound, mod.getFixes(type), -1, mod.mod, type, null);
            if (out != compound && !out.getString("id").equals(compound.getString("id"))) compound = out;
        }
        return compound;
    }

    /**
     * Data saved without versions was met and is read as it is. Says so once for each mod with fixes that could have applied to it.
     *
     * @return the mods it said it for now
     */
    public List<String> mcc$skippedUnstamped() {
        List<String> now = new ArrayList<>();
        for (ModFixs mod : mods()) {
            if (said.contains(mod.mod)) continue;
            List<FixTypes> kinds = new ArrayList<>();
            for (FixTypes type : new FixTypes[] {FixTypes.BLOCK_ENTITY, FixTypes.ENTITY, FixTypes.ITEM_INSTANCE, FixTypes.STRUCTURE}) {
                if (!mod.getFixes(type).isEmpty()) kinds.add(type);
            }
            if (kinds.isEmpty() || !said.add(mod.mod)) continue;
            now.add(mod.mod);
            LOG.warn("{} has data fixes ({}). Hosted tile entities, entities and saved structure templates of this world without recorded data versions "
                    + "are read as they are and not run through them; only a tile entity under an id that is no longer registered can still be renamed",
                    mod.mod, kinds);
        }
        return now;
    }

    @Override
    public synchronized void registerVanillaWalker(IFixType type, IDataWalker walker) {
        super.registerVanillaWalker(type, walker);
    }

    /** Writes the current data versions of every mod into a compound that is about to be saved. */
    public synchronized void writeVersionData(NBTTagCompound compound) {
        NBTTagCompound forge = new NBTTagCompound();
        // Forge registered the game itself as a mod of its fixer, so it is in the compound too
        forge.setInteger("minecraft", VERSION);
        for (ModFixs mod : modFixers.values()) forge.setInteger(mod.mod, mod.version);
        compound.setTag(VERSIONS, forge);
    }
}
