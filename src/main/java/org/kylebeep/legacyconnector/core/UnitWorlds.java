package org.kylebeep.legacyconnector.core;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Worlds in which a namespace changed hands. Of two hosted versions of one mod the newer one has the mod's namespace and the older one its unit id
 * ({@code bloodmagic_l1122}); a mod that is there once has the mod's namespace, whatever its version. So when the second copy is added to a world,
 * {@code bloodmagic:altar} in what was saved before is the older copy's altar, and in what is saved from now on the newer one's. A name only one copy has
 * gets an alias ({@link MissingContent}); one that both have can only be told by when it was saved. A world of a build that gave both copies the plain
 * namespace has the newer copy's things under the names both have ({@link #MIXED}): there only a name the newer copy does not have is the older one's.
 *
 * <p>The world gets a file, {@code data/legacyconnector_units.dat}, with the owner of each such namespace in every era; a new era begins when an owner
 * changes. A chunk is saved with the number of its era ({@link #STAMP}; none: era 0, before there was a file) and its names are changed when it is read
 * ({@link #chunk}). Players, statistics, advancements and dimension folders are few: they are changed when the era begins, before a level is made
 * ({@link #change}): the eras are written down first, the files that change are copied to a dated folder of the world ({@link #BACKUPS}), and only then are
 * they written, each beside itself and moved over. The file says how far that came, so a start that ended half way is continued by the next one, also
 * when the mods changed again in between. Without the copies no file is touched: players then get their names as they are read, like chunks.
 * A world without such a mod has no file, and nothing is added to it.</p>
 *
 * <p>Single names change hands too, when two things of a mod are called the same and another build or folder gave the name to the other one
 * ({@link TradedNames}). They are kept with the eras, as what they stood for, and changed in the same way: {@code item mod:invar} beside the namespaces.</p>
 */
public final class UnitWorlds {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/UnitWorlds");
    public static final String FILE = "legacyconnector_units.dat";
    /** In a saved chunk: the era it was saved in. */
    static final String STAMP = "legacyconnector_era";
    /** An owner that is no mod of the legacy versions with names in {@link MissingContent}: the 1.20.1 family or a mod of the game's own version. */
    static final String OTHER = "other";
    /** Before the version of an older copy that had plain names of the namespace at the same time: {@code other+1.12.2}. */
    static final String MIXED = OTHER + "+";
    /** Folder of the world: a folder per change with the files as they were. */
    static final String BACKUPS = "legacyconnector_backups";
    private static final Pattern UNIT = Pattern.compile("(.+)_l\\d+");

    /** What kind of thing a name stands for. */
    enum What { BLOCK, ITEM, ENTITY, EFFECT, BLOCK_ENTITY, BIOME, ENCHANTMENT, POTION, FLUID, STAT, ADVANCEMENT }

    /** What there is now. */
    interface Entries {
        boolean has(What what, String name);

        /** Whether a name finds something, itself or by an alias; true when nobody can say. */
        default boolean taken(What what, String name) {
            return has(what, name);
        }
    }

    /**
     * Names of the namespaces that changed hands: {@code units} namespace to unit id, {@code only} the same where just the names nobody has now are the
     * older copy's. {@code names}: single names that were another thing's ({@link TradedNames#today}).
     */
    record Rule(Map<String, String> units, Map<String, String> only, Map<String, String> names, Entries entries) {
        /** What the thing is called now, or the name itself. */
        String of(What what, String name) {
            String moved = TradedNames.of(names, what, name);
            if (!moved.equals(name)) return moved;
            moved = anyway(name);
            if (!moved.equals(name)) return entries.has(what, moved) ? moved : name;
            moved = to(only, name);
            return moved.equals(name) || !entries.has(what, moved) || entries.taken(what, name) ? name : moved;
        }

        /** The same for a name nobody can be asked about (a dimension: Dimensions1122 finds those of {@code only}). */
        String anyway(String name) {
            return to(units, name);
        }

        String advancement(String name) {
            String moved = anyway(name);
            return moved.equals(name) ? of(What.ADVANCEMENT, name) : moved;
        }

        private static String to(Map<String, String> units, String name) {
            int colon = name.indexOf(':');
            String unit = colon <= 0 ? null : units.get(name.substring(0, colon));
            return unit == null ? name : unit + name.substring(colon);
        }
    }

    /**
     * In {@code level.dat}: what the world's file says, for a file that is damaged, lost or could not be written, and for a while whose the names of its player
     * are, until the server has changed them. The game writes {@code level.dat} before the server starts, with the names of the content there is now ({@link #ownerIn}).
     */
    static final String NOTE = "legacyconnector_units";

    /**
     * What the open world knows; null without a namespace that has or had two copies. {@code owners}: whose the namespaces were when the player in
     * {@code level.dat} was saved, {@code level} what changes in it; both null once that is done. {@code writes}: false when the file is damaged and there is no
     * copy of it, then it is left as it is.
     */
    record State(Path file, List<Map<String, String>> eras, List<Rule> rules, int done, int folders, Map<String, String> owners, Rule level, boolean writes) {
        int era() {
            return eras.size() - 1;
        }

        Path world() {
            return file.getParent().getParent();
        }

        /** The players' files and the dimension folders have the names of these eras, the player in {@code level.dat} those of today. */
        State at(int done, int folders) {
            return new State(file, eras, rules, done, folders, null, null, writes);
        }
    }

    /** What is done to the world's files (the tests stop it half way). */
    static class Disk {
        /** The whole file or none of it: a crash leaves the old one. */
        void write(Path file, byte[] content) throws IOException {
            Path part = file.resolveSibling(file.getFileName() + ".part");
            put(part, content);
            Files.move(part, file, StandardCopyOption.REPLACE_EXISTING);
        }

        void copy(Path from, Path to) throws IOException {
            Files.createDirectories(to.getParent());
            put(to, Files.readAllBytes(from));
        }

        /** Within one folder of the world: a new name, no copy, so it is done or it is not. */
        void move(Path from, Path to) throws IOException {
            Files.move(from, to);
        }

        private static void put(Path file, byte[] content) throws IOException {
            try (var out = java.nio.channels.FileChannel.open(file, java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.TRUNCATE_EXISTING,
                    java.nio.file.StandardOpenOption.WRITE)) {
                var bytes = java.nio.ByteBuffer.wrap(content);
                while (bytes.hasRemaining()) out.write(bytes);
                out.force(true); // on the disk before anything relies on it
            }
        }
    }

    static Disk disk = new Disk();
    private static volatile State state;
    /** The world's file does not say yet what is known: written with {@code level.dat}. */
    private static volatile boolean unwritten;
    /** Of a world whose eras nobody knows any more: {@link #NOTE} as it was read, for the next save. Null otherwise. */
    private static volatile CompoundTag lost;
    private static volatile Path lostWorld;
    /**
     * The {@link #STAMP} of what is saved in such a world: later than every era. It has the names of today; without a number it would count as of era 0 when the
     * file is there again, and names of the newer copy would become the older one's.
     */
    static final int UNTOLD = 1_000_000;

    private UnitWorlds() {}

    // ------------------------------------------------------------------ who has a namespace

    /** The namespaces with an older copy beside the newer one now: namespace to version to unit id. */
    static Map<String, Map<String, String>> units() {
        Map<String, Map<String, String>> out = new HashMap<>();
        for (LegacyModRecord mod : LegacyMods.all()) {
            Matcher m = UNIT.matcher(mod.modernId);
            if (m.matches() && !ownerNow(m.group(1)).isEmpty()) out.computeIfAbsent(m.group(1), k -> new HashMap<>()).put(mod.version, mod.modernId);
        }
        return out;
    }

    /**
     * The unit ids of mods that have their own namespace now: unit id to namespace. When the newer copy leaves a world, the older one gets the plain names back;
     * most old names have an alias ({@link MissingContent}), not those of things the layer makes for a mod (spawn eggs, buckets). A unit id is nobody else's name.
     */
    private static Map<String, String> back() {
        Map<String, String> out = new HashMap<>();
        for (LegacyModRecord mod : LegacyMods.all()) if (!UNIT.matcher(mod.modernId).matches()) out.put(unit(mod.modernId, mod.version), mod.modernId);
        for (LegacyModRecord mod : LegacyMods.all()) out.remove(mod.modernId);
        return out;
    }

    static String unit(String namespace, String version) {
        return namespace + "_l" + version.replaceAll("[^a-z0-9]", "");
    }

    /** The version whose mod has the namespace now, {@link #OTHER}, or the empty string when nobody has. */
    private static String ownerNow(String namespace) {
        for (LegacyModRecord mod : LegacyMods.all()) if (mod.modernId.equals(namespace)) return mod.version;
        var mods = net.neoforged.fml.ModList.get();
        return mods != null && mods.isLoaded(namespace) ? OTHER : "";
    }

    /**
     * Whose the namespace was when {@code level.dat} was written: {@link MissingContent} saved the names of the legacy versions' content there and
     * {@code MissingMappings1201} the 1.20.1 family's. Where both have some (a build that registered both copies under one name) it is {@link #MIXED}.
     */
    static String ownerIn(CompoundTag root, String namespace) {
        String start = namespace + ":";
        CompoundTag registries = root.getCompound("fml").getCompound("Registries");
        boolean other = false;
        for (String registry : registries.getAllKeys()) other |= names(registries.getCompound(registry).getList("ids", Tag.TAG_COMPOUND), start);
        CompoundTag versions = root.getCompound(MissingContent.KEY).getCompound("names");
        String owner = "";
        List<String> oldestFirst = new ArrayList<>(versions.getAllKeys());
        oldestFirst.sort(java.util.Comparator.comparing(v -> v.startsWith("b") ? Runtime.Version.parse("1") : Runtime.Version.parse(v))); // as numbers: 1.7.10 is before 1.12.2
        for (String version : oldestFirst) {
            CompoundTag kinds = versions.getCompound(version);
            for (MissingContent.Kind kind : MissingContent.Kind.values()) if (names(kinds.getList(kind.key, Tag.TAG_COMPOUND), start)) owner = version; // the newest one
        }
        return !other ? owner : owner.isEmpty() ? OTHER : MIXED + owner;
    }

    /**
     * The {@code fml} part of {@code level.dat} (what {@code MissingMappings1201} asks the 1.20.1 mods about), without the names that were an older copy's in a
     * {@link #MIXED} world. The newer copy never had them, and it may answer for every missing name of its namespace: Forge's {@code getValue} of a name that
     * does not exist is air, so a mod that maps a name by a rule turned the older copy's things into air.
     */
    public static CompoundTag newerNames(CompoundTag root) {
        CompoundTag fml = root.getCompound("fml");
        if (!fml.contains("Registries", Tag.TAG_COMPOUND)) return fml;
        try {
            Map<String, String> mixed = new HashMap<>();
            units().forEach((namespace, units) -> {
                String owner = ownerIn(root, namespace);
                String unit = owner.startsWith(MIXED) ? units.get(owner.substring(MIXED.length())) : null;
                if (unit != null) mixed.put(namespace, unit);
            });
            return newerNames(root, mixed);
        } catch (RuntimeException | LinkageError e) {
            LOG.error("Cannot tell which names of this world were an older version's of a mod", e);
            return fml;
        }
    }

    /** {@code mixed}: namespace to the older copy's unit id. */
    static CompoundTag newerNames(CompoundTag root, Map<String, String> mixed) {
        Map<ResourceLocation, Set<String>> older = new HashMap<>();
        CompoundTag versions = root.getCompound(MissingContent.KEY).getCompound("names");
        for (String version : versions.getAllKeys()) {
            for (MissingContent.Kind kind : MissingContent.Kind.values()) {
                ListTag list = versions.getCompound(version).getList(kind.key, Tag.TAG_COMPOUND);
                for (int i = 0; i < list.size(); i++) older.computeIfAbsent(kind.registry().key().location(), k -> new HashSet<>()).add(list.getCompound(i).getString("K"));
            }
        }
        CompoundTag fml = root.getCompound("fml");
        if (older.isEmpty() && mixed.isEmpty()) return fml;
        fml = fml.copy();
        CompoundTag registries = fml.getCompound("Registries");
        for (String name : registries.getAllKeys()) {
            ResourceLocation key = ResourceLocation.tryParse(name);
            Registry<?> registry = key == null ? null : BuiltInRegistries.REGISTRY.get(key);
            if (registry == null) continue;
            Set<String> listed = older.getOrDefault(key, Set.of());
            // what the layer itself made for the older copy (spawn eggs, buckets, fluids) is on no list
            registries.getCompound(name).getList("ids", Tag.TAG_COMPOUND).removeIf(t -> {
                ResourceLocation id = ResourceLocation.tryParse(((CompoundTag) t).getString("K"));
                if (id == null || registry.containsKey(id)) return false;
                String unit = mixed.get(id.getNamespace());
                return listed.contains(id.toString()) || unit != null && registry.containsKey(ResourceLocation.fromNamespaceAndPath(unit, id.getPath()));
            });
        }
        return fml;
    }

    private static boolean names(ListTag list, String start) {
        for (int i = 0; i < list.size(); i++) if (list.getCompound(i).getString("K").startsWith(start)) return true;
        return false;
    }

    // ------------------------------------------------------------------ the world's file

    /** {@code level.dat} was read ({@code world}: the world's folder). */
    public static void onLevelRead(CompoundTag root, Path world) {
        onServerStopped();
        try {
            Map<String, Map<String, String>> units = units();
            CompoundTag today = MissingContent.today();
            TradedNames.tellUnlisted(root, today);
            Map<String, String> traded = TradedNames.find(root.getCompound(MissingContent.KEY), today);
            if (units.isEmpty() && traded.isEmpty() && !Files.exists(world.resolve("data").resolve(FILE)) && !note(root, world).contains("Eras")) return;
            state = open(world, note(root, world), units, back(), entries(), namespace -> owner(root, namespace), UnitWorlds::ownerNow,
                    new Traded(traded, today, root.getCompound(NOTE).getList("Eras", Tag.TAG_COMPOUND).size()));
            if (!traded.isEmpty()) {
                Map<String, String> now = TradedNames.today(traded, today);
                LOG.info("{} name(s) of this world are something else's today. What was saved under them gets its name of today when it is read: {}", now.size(),
                        TradedNames.sample(now.entrySet().stream().map(e -> e.getKey() + " -> " + e.getValue()).sorted().toList()));
            }
            unwritten = true;
        } catch (IOException | RuntimeException | LinkageError e) {
            LOG.error("Cannot tell which of a mod's two versions the names in this world belong to; names both have are read as the newer version's. A backup of data/{} from before "
                    + "tells it again", FILE, e);
            if (Files.exists(world.resolve("data").resolve(FILE))) lose(root, world);
        }
    }

    static void lose(CompoundTag root, Path world) {
        lost = root.getCompound(NOTE).copy();
        lostWorld = world;
    }

    /** {@link #NOTE} of this world; a copy of it under another name goes without. */
    private static CompoundTag note(CompoundTag root, Path world) {
        CompoundTag note = root.getCompound(NOTE);
        return note.getString("World").equals(folder(world)) ? note : new CompoundTag();
    }

    private static String folder(Path world) {
        return String.valueOf(world.toAbsolutePath().normalize().getFileName());
    }

    /** {@code level.dat} is written: the file first, so that never only {@code level.dat} says that the namespaces have new owners. */
    public static void onLevelWrite(CompoundTag root) {
        State now = state;
        if (now == null) {
            CompoundTag kept = lost;
            if (kept != null && !kept.isEmpty()) root.put(NOTE, kept.copy());
            return;
        }
        if (unwritten) unwritten = !write(now, false);
        CompoundTag note = saved(now); // always: a damaged file is read from here
        if (now.owners != null) note.put("Level", tag(now.owners));
        note.putString("World", folder(now.world()));
        root.put(NOTE, note);
    }

    /**
     * The names {@link TradedNames#find} found in a {@code level.dat}, the lists of this start, and how many eras the world had when that file was written: fewer
     * than {@link #FILE} says after a stop between the two, or after a save by a build that knows no eras.
     */
    record Traded(Map<String, String> names, CompoundTag today, int known) {
        static final Traded NONE = new Traded(Map.of(), new CompoundTag(), 0);
    }

    /**
     * {@code note}: {@link #NOTE}. {@code before} and {@code now} as in {@link #eras}. {@code traded}: the single names.
     */
    static State open(Path world, CompoundTag note, Map<String, Map<String, String>> units, Map<String, String> back, Entries entries, java.util.function.UnaryOperator<String> before,
            java.util.function.UnaryOperator<String> now, Traded traded) throws IOException {
        Path file = world.resolve("data").resolve(FILE);
        CompoundTag saved = new CompoundTag();
        boolean writes = true;
        if (Files.exists(file)) {
            try {
                saved = NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap());
                if (saved.getList("Eras", Tag.TAG_COMPOUND).isEmpty()) throw new IOException("It names no owners");
            } catch (IOException | RuntimeException e) {
                writes = SavedDataFiles.keepCopy(file);
                if (note.getList("Eras", Tag.TAG_COMPOUND).isEmpty()) throw e;
                LOG.error("{} cannot be read; what level.dat says about it is used", FILE, e);
                saved = new CompoundTag();
            }
        }
        if (progress(note) > progress(saved)) saved = note;
        List<Map<String, String>> eras = eras(saved, units.keySet(), before, now, traded.names, traded.known);
        List<Rule> rules = new ArrayList<>();
        for (Map<String, String> era : eras) rules.add(rule(era, units, back, TradedNames.today(era, traded.today), entries));
        Map<String, String> level = new HashMap<>();
        for (String namespace : units.keySet()) level.put(namespace, before.apply(namespace));
        int done = saved.getInt("Done");
        // level.dat knows no eras although the file does: a build without them saved the world last, and its players' files have no number. One of ours that
        // needed a change has the number, so beginning at the first era again is right for both
        if (!traded.names.isEmpty() && traded.known == 0 && saved.contains("Eras")) done = 0;
        // without the traded names: the player has them already (level), and a second time two names that changed places would change back
        return new State(file, eras, rules, done, saved.contains("Folders") ? saved.getInt("Folders") : done, level, rule(level, units, back, Map.of(), entries), writes);
    }

    /** Which of two notes about one world is the later one. */
    private static long progress(CompoundTag saved) {
        return saved.getList("Eras", Tag.TAG_COMPOUND).size() * 1_000_000L + saved.getInt("Done") + saved.getInt("Folders");
    }

    /**
     * The eras of a world with the one that is open now: {@code before} and {@code now} name the owner of a namespace in the world as it was and today.
     * {@code traded}: the single names of {@code level.dat} that are something else's today; {@code known}: how many eras that file knew.
     */
    static List<Map<String, String>> eras(CompoundTag saved, Set<String> units, java.util.function.UnaryOperator<String> before, java.util.function.UnaryOperator<String> now,
            Map<String, String> traded, int known) {
        List<Map<String, String>> eras = new ArrayList<>();
        ListTag list = saved.getList("Eras", Tag.TAG_COMPOUND);
        Set<String> tracked = new TreeSet<>(units);
        for (int i = 0; i < list.size(); i++) {
            Map<String, String> era = new TreeMap<>();
            for (String namespace : list.getCompound(i).getAllKeys()) era.put(namespace, list.getCompound(i).getString(namespace));
            tracked.addAll(owners(era).keySet());
            eras.add(era);
        }
        if (eras.isEmpty()) eras.add(new TreeMap<>());
        Map<String, String> today = new TreeMap<>();
        for (String namespace : tracked) {
            today.put(namespace, now.apply(namespace));
            if (eras.stream().allMatch(e -> e.containsKey(namespace))) continue;
            String owner = before.apply(namespace);
            eras.forEach(e -> e.putIfAbsent(namespace, owner));
        }
        // the eras that level.dat speaks for: a name that had another meaning still earlier is in the older ones already
        boolean behind = known < list.size();
        int last = behind ? Math.max(1, known) : eras.size();
        for (int i = 0; i < last; i++) for (var name : traded.entrySet()) eras.get(i).putIfAbsent(name.getKey(), name.getValue());
        if (list.isEmpty() || !today.equals(owners(eras.get(eras.size() - 1))) || !behind && !traded.isEmpty()) eras.add(today);
        return eras;
    }

    /** Only the namespaces of an era. */
    private static Map<String, String> owners(Map<String, String> era) {
        Map<String, String> out = new TreeMap<>(era);
        out.keySet().removeIf(TradedNames::isName);
        return out;
    }

    /** {@link #ownerIn}, or what {@link #NOTE} says: the server that was to change the player did not get that far. */
    static String owner(CompoundTag root, String namespace) {
        CompoundTag level = root.getCompound(NOTE).getCompound("Level");
        return level.contains(namespace, Tag.TAG_STRING) ? level.getString(namespace) : ownerIn(root, namespace);
    }

    private static CompoundTag tag(Map<String, String> era) {
        CompoundTag out = new CompoundTag();
        era.forEach(out::putString);
        return out;
    }

    /** Whose the names of the player in {@code level.dat} are. */
    private static Map<String, String> erasOf(CompoundTag root, Map<String, Map<String, String>> units) {
        Map<String, String> era = new HashMap<>();
        for (String namespace : units.keySet()) era.put(namespace, owner(root, namespace));
        return era;
    }

    /** What changes in something saved in {@code era}; null for nothing. {@code back}: {@link #back()}, {@code names}: {@link Rule#names}. */
    static Rule rule(Map<String, String> era, Map<String, Map<String, String>> units, Map<String, String> back, Map<String, String> names, Entries entries) {
        Map<String, String> moved = new HashMap<>(back), only = new HashMap<>();
        era.forEach((namespace, owner) -> {
            boolean mixed = owner.startsWith(MIXED);
            String unit = units.getOrDefault(namespace, Map.of()).get(mixed ? owner.substring(MIXED.length()) : owner);
            if (unit != null) (mixed ? only : moved).put(namespace, unit);
        });
        return moved.isEmpty() && only.isEmpty() && names.isEmpty() ? null : new Rule(moved, only, names, entries);
    }

    /** The entries of the game now. The registries that come with a world are asked while a server has them. */
    private static Entries entries() {
        Map<String, Map<String, String>> units = units();
        return new Entries() {
            @Override
            public boolean has(What what, String name) {
                ResourceLocation id = ResourceLocation.tryParse(name);
                if (id == null) return false;
                if (what == What.ADVANCEMENT) return advancement(id);
                Registry<?> registry = registry(what);
                return registry != null && registry.containsKey(id);
            }

            @Override
            public boolean taken(What what, String name) {
                ResourceLocation id = ResourceLocation.tryParse(name);
                if (id == null) return true;
                if (what == What.ADVANCEMENT) return advancement(id);
                Registry<?> registry = registry(what);
                if (registry == null) return true;
                ResourceLocation found = registry.resolve(id);
                return registry.containsKey(found) && !PlainNames.leads(id, found, units);
            }
        };
    }

    private static boolean advancement(ResourceLocation id) {
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        return server != null && server.getAdvancements().get(id) != null;
    }

    /** Null for one that comes with a world, without a server. */
    private static Registry<?> registry(What what) {
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        return switch (what) {
            case BLOCK -> BuiltInRegistries.BLOCK;
            case ITEM -> BuiltInRegistries.ITEM;
            case ENTITY -> BuiltInRegistries.ENTITY_TYPE;
            case EFFECT -> BuiltInRegistries.MOB_EFFECT;
            case BLOCK_ENTITY -> BuiltInRegistries.BLOCK_ENTITY_TYPE;
            case POTION -> BuiltInRegistries.POTION;
            case FLUID -> BuiltInRegistries.FLUID;
            case STAT -> BuiltInRegistries.CUSTOM_STAT;
            case BIOME -> server == null ? null : server.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.BIOME);
            case ENCHANTMENT -> server == null ? null : server.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT);
            case ADVANCEMENT -> null;
        };
    }

    /** Before the first level is made: what is changed at once, and the file. */
    public static void onServerStarting() {
        State now = state;
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (now == null) {
            if (lost != null) lostStarts(server == null ? lostWorld : server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT));
            return;
        }
        // the single player: read before there were enchantments (level)
        if (server != null && !folder(server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT)).equals(folder(now.world()))) {
            state = null; // a world was read and not opened, and this one is new
            unwritten = false;
            return;
        }
        CompoundTag single = server == null ? null : server.getWorldData().getLoadedPlayerTag();
        if (single != null && now.level != null) player(single, now.level);
        state = change(now, units(), single != null);
    }

    static void lostStarts(Path world) {
        if (!folder(world).equals(folder(lostWorld))) {
            lost = null; // as above: another world
            return;
        }
        CompoundTag kept = lost.copy();
        kept.remove("Level"); // the player had its names changed when it was read, and is saved with them from now on
        lost = kept;
    }

    /**
     * Gives the players' files and the dimension folders the names of today, from the era they were left in. {@code single}: {@code level.dat} has a player,
     * whose names change with the next save of the world. What could not be done is left for the next start; {@link State#done} says so.
     */
    static State change(State now, Map<String, Map<String, String>> units, boolean single) {
        unwritten = !write(now, true); // first: whatever happens from here on, the next start knows what was begun
        if (now.done >= now.era() && now.folders >= now.era()) return now.at(now.done, now.folders);
        int done = now.done, folders = now.folders;
        try {
            // a new name needs no space, and without it the newer mod would go on in the older one's dimensions: also when the file could not be written
            while (folders < now.era() && dimensions(now.world(), now.eras.get(folders), now.eras.get(folders + 1), units)) folders++;
            if (done < now.era() && !unwritten && players(now, single && now.level != null)) done = now.era();
        } catch (RuntimeException e) {
            LOG.error("The players' files of this world could not all be changed", e);
        }
        State after = now.at(done, folders);
        if (!unwritten) unwritten = !write(after, true);
        return after;
    }

    private static CompoundTag saved(State now) {
        CompoundTag out = new CompoundTag();
        ListTag eras = new ListTag();
        for (Map<String, String> era : now.eras) eras.add(tag(era));
        out.put("Eras", eras);
        out.putInt("Done", now.done);
        out.putInt("Folders", now.folders);
        return out;
    }

    private static boolean write(State now, boolean tell) {
        if (!now.writes) return false;
        try {
            Files.createDirectories(now.file.getParent());
            disk.write(now.file, bytes(saved(now)));
            return true;
        } catch (IOException e) {
            if (tell) LOG.error("Cannot write {}, so the files of this world's players are left as they are ({}). Free some space on the disk and start the world again", now.file, e.toString());
            return false;
        }
    }

    public static void onServerStopped() {
        state = null;
        unwritten = false;
        lost = null;
        lostWorld = null;
    }

    private static byte[] bytes(CompoundTag tag) throws IOException {
        var out = new java.io.ByteArrayOutputStream();
        NbtIo.writeCompressed(tag, out);
        return out.toByteArray();
    }

    // ------------------------------------------------------------------ chunks

    /** A chunk, or the entities of one, is about to be written. */
    public static void stamp(CompoundTag chunk) {
        int era = eraNow();
        if (era >= 0 && chunk != null) chunk.putInt(STAMP, era);
    }

    /** The number for what is saved now; below 0: none. */
    private static int eraNow() {
        State now = state;
        return now != null ? now.era() : lost != null ? UNTOLD : -1;
    }

    /** The same for a chunk C2ME writes without a tag: {@code writer} is its {@code NbtWriter}, inside the chunk's compound. */
    public static void stampRaw(Object writer) {
        int era = eraNow();
        if (era >= 0) stampRaw(writer, era);
    }

    private static volatile boolean rawFailed;

    static void stampRaw(Object writer, int era) {
        try {
            Object name = writer.getClass().getMethod("getAsciiStringBytes", String.class).invoke(null, STAMP);
            writer.getClass().getMethod("putInt", byte[].class, int.class).invoke(writer, name, era);
        } catch (ReflectiveOperationException e) {
            if (rawFailed) return;
            rawFailed = true;
            LOG.error("Chunks C2ME saves cannot be marked: names both versions of a mod have may change hands. Turn ioSystem.gcFreeChunkSerializer off in config/c2me.toml", e);
        }
    }

    /** Whether a chunk of this world may have names of another era. */
    public static boolean changes() {
        return state != null;
    }

    /** {@link #chunk(CompoundTag)} for a chunk the game does not have to upgrade; another one is left for later. */
    public static CompoundTag chunkOfThisVersion(CompoundTag chunk) {
        return chunk.getInt("DataVersion") == net.minecraft.SharedConstants.getCurrentVersion().getDataVersion().getVersion() ? chunk(chunk) : chunk;
    }

    /** A chunk, or the entities of one, was read. Asked twice about one, it changes nothing the second time. */
    public static CompoundTag chunk(CompoundTag chunk) {
        State now = state;
        if (now == null || chunk == null) return chunk;
        return chunk(chunk, now);
    }

    static CompoundTag chunk(CompoundTag chunk, State now) {
        int era = Math.max(0, chunk.getInt(STAMP));
        if (era == now.era()) return chunk; // saved with the names of today
        Rule rule = era < now.rules.size() ? now.rules.get(era) : null;
        if (rule != null) {
            try {
                chunk(chunk, rule);
                chunk.putInt(STAMP, now.era());
            } catch (RuntimeException e) {
                LOG.error("The names in a chunk could not be changed", e);
            }
        }
        return chunk;
    }

    static void chunk(CompoundTag chunk, Rule rule) {
        ListTag sections = chunk.getList("sections", Tag.TAG_COMPOUND);
        for (int i = 0; i < sections.size(); i++) {
            ListTag palette = sections.getCompound(i).getCompound("block_states").getList("palette", Tag.TAG_COMPOUND);
            for (int j = 0; j < palette.size(); j++) rename(palette.getCompound(j), "Name", What.BLOCK, rule);
            ListTag biomes = sections.getCompound(i).getCompound("biomes").getList("palette", Tag.TAG_STRING);
            for (int j = 0; j < biomes.size(); j++) biomes.set(j, StringTag.valueOf(rule.of(What.BIOME, biomes.getString(j))));
        }
        ticks(chunk.getList("block_ticks", Tag.TAG_COMPOUND), What.BLOCK, rule);
        ticks(chunk.getList("fluid_ticks", Tag.TAG_COMPOUND), What.FLUID, rule);
        for (String key : List.of("block_entities", "entities", "Entities", "neoforge:attachments")) if (chunk.get(key) != null) walk(key, chunk.get(key), rule);
    }

    private static void ticks(ListTag ticks, What what, Rule rule) {
        for (int i = 0; i < ticks.size(); i++) rename(ticks.getCompound(i), "i", what, rule);
    }

    private static void rename(CompoundTag tag, String key, What what, Rule rule) {
        if (!tag.contains(key, Tag.TAG_STRING)) return;
        String name = tag.getString(key), now = rule.of(what, name);
        if (!now.equals(name)) tag.putString(key, now);
    }

    /**
     * The names of the game's own save format, known by the shape of what they are in. The old mods' data (a hosted tile's {@code legacy}, a stack's
     * {@code custom_data}) keeps its names: they are the mods' own, which did not change.
     */
    static void walk(String key, Tag tag, Rule rule) {
        if (tag instanceof ListTag list) {
            for (Tag t : list) walk(key, t, rule);
            return;
        }
        if (!(tag instanceof CompoundTag c)) return;
        if (c.contains("id", Tag.TAG_STRING)) {
            What what = switch (key) {
                case "entities", "Entities", "Passengers", "Entity", "entity", "entity_data", "minecraft:entity_data", "minecraft:bucket_entity_data" -> What.ENTITY;
                case "block_entities", "block_entity_data", "minecraft:block_entity_data" -> What.BLOCK_ENTITY;
                default -> c.contains("count", Tag.TAG_ANY_NUMERIC) || c.contains("components", Tag.TAG_COMPOUND) ? What.ITEM
                        : c.contains("amplifier") || c.contains("duration") ? What.EFFECT : null;
            };
            if (what != null) rename(c, "id", what, rule);
        }
        if (c.contains("Name", Tag.TAG_STRING) && key.toLowerCase(java.util.Locale.ROOT).endsWith("state")) rename(c, "Name", What.BLOCK, rule);
        if (key.equals("minecraft:potion_contents")) rename(c, "potion", What.POTION, rule);
        if ((key.equals("minecraft:enchantments") || key.equals("minecraft:stored_enchantments")) && c.contains("levels", Tag.TAG_COMPOUND)) {
            CompoundTag levels = c.getCompound("levels");
            for (String name : List.copyOf(levels.getAllKeys())) {
                String now = rule.of(What.ENCHANTMENT, name);
                if (now.equals(name)) continue;
                levels.put(now, levels.get(name));
                levels.remove(name);
            }
        }
        for (String name : c.getAllKeys()) if (!name.equals("legacy") && !name.equals("custom_data") && !name.equals("minecraft:custom_data")) walk(name, c.get(name), rule);
    }

    // ------------------------------------------------------------------ players

    /** The single player in {@code level.dat} ({@code level}: that file's content), as long as the file is from before the second copy came. */
    public static CompoundTag level(CompoundTag root) {
        try {
            CompoundTag data = root.getCompound("Data");
            if (!data.contains("Player", Tag.TAG_COMPOUND)) return root;
            Map<String, Map<String, String>> units = units();
            Map<String, String> back = back();
            CompoundTag today = MissingContent.today();
            Map<String, String> traded = TradedNames.today(TradedNames.find(root.getCompound(MissingContent.KEY), today), today);
            if (units.isEmpty() && back.isEmpty() && traded.isEmpty()) return root;
            Rule rule = rule(erasOf(root, units), units, back, traded, entries());
            if (rule != null) player(data.getCompound("Player"), rule);
        } catch (RuntimeException | LinkageError e) {
            LOG.error("The names in level.dat's player could not be changed", e);
        }
        return root;
    }

    static void player(CompoundTag player, Rule rule) {
        for (String key : List.of("Dimension", "SpawnDimension")) if (player.contains(key, Tag.TAG_STRING)) player.putString(key, rule.anyway(player.getString(key)));
        CompoundTag death = player.getCompound("LastDeathLocation");
        if (death.contains("dimension", Tag.TAG_STRING)) death.putString("dimension", rule.anyway(death.getString("dimension")));
        walk("", player, rule);
    }

    /** A player's file is about to be written. */
    public static CompoundTag playerSaved(CompoundTag player) {
        stamp(player);
        return player;
    }

    /** A player's file was read: one the start could not change ({@link #change}) gets its names now. */
    public static CompoundTag playerRead(CompoundTag player) {
        State now = state;
        if (now != null) {
            try {
                player(player, now);
            } catch (RuntimeException e) {
                LOG.error("The names in a player's file could not be changed", e);
            }
        }
        return player;
    }

    /** True when the names were of another era. A file without a number has those of the last era all files were changed to. */
    static boolean player(CompoundTag player, State now) {
        int era = player.contains(STAMP) ? player.getInt(STAMP) : now.done;
        Rule rule = era >= 0 && era < now.era() ? now.rules.get(era) : null;
        if (rule == null) return false;
        CompoundTag before = player.copy();
        player(player, rule);
        if (player.equals(before)) return false;
        player.putInt(STAMP, now.era());
        return true;
    }

    /** Whether every file has the names of today. */
    private static boolean players(State now, boolean level) {
        Path world = now.world();
        List<Path> all = new ArrayList<>(files(world.resolve("playerdata"), ".dat"));
        all.addAll(files(world.resolve("playerdata"), ".dat_old")); // the game takes it when the other is damaged
        all.addAll(files(world.resolve("stats"), ".json"));
        all.addAll(files(world.resolve("advancements"), ".json"));
        List<Path> files = new ArrayList<>();
        for (Path file : all) {
            try {
                if (changed(file, now) != null) files.add(file);
            } catch (IOException | RuntimeException e) {
                LOG.error("The names in {} could not be changed: it cannot be read", file, e);
            }
        }
        List<Path> kept = new ArrayList<>(files);
        // the game wrote level.dat already: before the server is made, the one before it is level.dat_old
        for (String name : List.of("level.dat", "level.dat_old")) if (level && Files.exists(world.resolve(name))) kept.add(world.resolve(name));
        if (kept.isEmpty()) return true;
        Path backup;
        try {
            backup = backup(world, kept, java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss")));
        } catch (IOException e) {
            LOG.error("Names of old mods' things in this world changed, but {} file(s) of its players could not be copied first, so they are left as they are ({}). "
                    + "Free some space on the disk and start the world again", kept.size(), e.toString());
            return false;
        }
        int left = 0;
        for (Path file : files) {
            try {
                byte[] content = changed(file, now);
                if (content != null) disk.write(file, content);
            } catch (IOException | RuntimeException e) {
                left++;
                LOG.error("The names in {} could not be changed", file, e);
            }
        }
        LOG.info("Names of old mods' things in this world changed; {} file(s) of its players got the names their things have now (as they were: {}), chunks follow when they are read",
                files.size() - left, backup);
        return left == 0;
    }

    /** Copies of the world's {@code files} in a folder named {@code name}, which is there only when all of them are. */
    static Path backup(Path world, List<Path> files, String name) throws IOException {
        Path folder = world.resolve(BACKUPS).resolve(name);
        for (int n = 2; Files.exists(folder); n++) folder = world.resolve(BACKUPS).resolve(name + "_" + n);
        Path part = folder.resolveSibling(folder.getFileName() + ".part");
        List<Path> copies = new ArrayList<>();
        try {
            for (Path file : files) {
                Path copy = part.resolve(world.relativize(file).toString());
                copies.add(copy);
                disk.copy(file, copy);
            }
            disk.move(part, folder);
            return folder;
        } catch (IOException e) {
            for (Path copy : copies) discard(copy);
            for (Path copy : copies) discard(copy.getParent());
            discard(part);
            throw e;
        }
    }

    private static void discard(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException e) {
            LOG.debug("{} stays", path, e);
        }
    }

    private static List<Path> files(Path folder, String end) {
        if (!Files.isDirectory(folder)) return List.of();
        try (var files = Files.list(folder)) {
            return files.filter(f -> f.getFileName().toString().endsWith(end)).toList();
        } catch (IOException e) {
            LOG.error("Cannot list {}", folder, e);
            return List.of();
        }
    }

    /** The file with the names of today; null when it has them. */
    private static byte[] changed(Path file, State now) throws IOException {
        if (!file.toString().endsWith(".json")) {
            CompoundTag player = NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap());
            return player(player, now) ? bytes(player) : null;
        }
        Rule rule = now.rules.get(now.done);
        JsonElement json = rule == null ? null : JsonParser.parseString(Files.readString(file));
        if (json == null || !json.isJsonObject()) return null;
        String before = json.toString();
        if (file.getParent().getFileName().toString().equals("stats")) stats(json.getAsJsonObject(), rule);
        else rekey(json.getAsJsonObject(), rule::advancement);
        return json.toString().equals(before) ? null : json.toString().getBytes(StandardCharsets.UTF_8);
    }

    static void stats(JsonObject json, Rule rule) {
        if (!json.has("stats") || !json.get("stats").isJsonObject()) return;
        for (var kind : json.getAsJsonObject("stats").entrySet()) {
            if (!kind.getValue().isJsonObject()) continue;
            What what = switch (kind.getKey()) {
                case "minecraft:mined" -> What.BLOCK;
                case "minecraft:killed", "minecraft:killed_by" -> What.ENTITY;
                case "minecraft:custom" -> What.STAT;
                default -> What.ITEM;
            };
            rekey(kind.getValue().getAsJsonObject(), name -> rule.of(what, name));
        }
    }

    private static void rekey(JsonObject json, java.util.function.UnaryOperator<String> names) {
        Map<String, JsonElement> moved = new java.util.LinkedHashMap<>();
        for (String name : List.copyOf(json.keySet())) {
            String now = names.apply(name);
            if (!now.equals(name)) moved.put(now, json.remove(name)); // all are taken out first: two may change places
        }
        moved.forEach(json::add);
    }

    // ------------------------------------------------------------------ dimensions

    /** The folder {@code dimensions/<namespace>} goes with its owner, when no other is in the way. False when one could not be moved. */
    private static boolean dimensions(Path world, Map<String, String> before, Map<String, String> now, Map<String, Map<String, String>> units) {
        Path dimensions = world.resolve("dimensions");
        if (!Files.isDirectory(dimensions)) return true;
        boolean all = true;
        for (String namespace : owners(now).keySet()) {
            String was = before.getOrDefault(namespace, ""), is = now.get(namespace);
            String unit = units.getOrDefault(namespace, Map.of()).get(was);
            if (unit != null) all &= move(dimensions.resolve(namespace), dimensions.resolve(unit)); // it got a unit id
            else if (!is.isEmpty() && !is.equals(OTHER) && !is.equals(was)) { // the other copy is gone, it has the mod's namespace again
                all &= move(dimensions.resolve(unit(namespace, is)), dimensions.resolve(namespace));
            }
        }
        return all;
    }

    private static boolean move(Path from, Path to) {
        if (!Files.isDirectory(from)) return true;
        if (Files.exists(to)) {
            LOG.warn("{} is not used: {} is there already", from, to);
            return true;
        }
        try {
            disk.move(from, to);
            LOG.info("The dimensions in {} are in {} now", from, to.getFileName());
            return true;
        } catch (IOException e) {
            LOG.error("Cannot move {} to {}; the next start tries again", from, to, e);
            return false;
        }
    }
}
