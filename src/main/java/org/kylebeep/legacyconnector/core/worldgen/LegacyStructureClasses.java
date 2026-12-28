package org.kylebeep.legacyconnector.core.worldgen;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.WorldGenLevel;
import org.kylebeep.legacyconnector.core.LegacyModRecord;
import org.kylebeep.legacyconnector.core.LegacyMods;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The structures inside legacy world generators. One generator ({@code IWorldGenerator}) usually builds several kinds of structure, each
 * by a class of its own: a {@code WorldGenerator} subclass (Thaumcraft's mounds and eldritch rings) or a {@code StructureComponent} the
 * generator places itself (Witchery's shacks, covens and wicker men). Every such class of a legacy mod is a modern structure of its own,
 * {@code <mod>:<class>} ({@link LegacyGeneratorStructure} with generator {@code class:<name>}), so {@code /locate structure} tells
 * them apart and {@code /place structure} can build one:
 *
 * <p>The pieces of one building, nested in one class as the game's own are ({@code StructureXStrongholdPieces$Corridor}), are one structure named after
 * it ({@code x_stronghold}); when the mod's MapGenStructure of that name is a structure already, they are that one. Pieces a MapGenStructure builds
 * with are one structure under the name it gives itself ({@link MapStructureNames}).
 *
 * <ul>
 *   <li>The classes come from the mods' own jars (FML's scan data: each class and the class it extends), followed up to the first legacy
 *       API class; a family ({@link Family}) says which API classes are structure bases (abstract classes and the base classes of
 *       trees, plants, ores and village houses are not). The ids exist before the generated data pack is built.</li>
 *   <li>A generator run that builds a structure ({@link LegacyGeneratorStructures}) is recorded under the outermost such class on the
 *       stack when it made its first block (one stack walk per run that builds), else under the generator's own id as before.</li>
 *   <li>{@code /place structure} ({@link LegacyPlace}) builds the class where the command stands, through the family.</li>
 * </ul>
 */
public final class LegacyStructureClasses {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Structures");
    private static final StackWalker STACK = StackWalker.getInstance();

    /** What a legacy API class a mod class extends makes of it. */
    public enum Kind {
        /** A world generator ({@code WorldGenerator}): built by {@code generate} at a position. */
        GENERATOR,
        /** A structure component the mod places itself: laid out by one of its constructors and built by {@code addComponentParts}. */
        COMPONENT
    }

    /** A legacy family (1.7.10 and the versions forwarded to it). */
    public interface Family {
        /** Whether the mod is of this family. */
        boolean owns(LegacyModRecord mod);

        /** The kind of a legacy API class (internal name) a mod class extends, or null: no structure base. */
        Kind kind(String apiClass);

        /** Builds the class at {@code pos} in a live level; false when it built nothing or could not be laid out. */
        boolean place(WorldGenLevel level, Class<?> type, Kind kind, BlockPos pos, long seed);

        /** The ground of the biomes of a mod, which its structures may ask for. */
        default List<StructurePreviews.Ground> grounds(String namespace) {
            return List.of();
        }
    }

    private static final List<Family> FAMILIES = new CopyOnWriteArrayList<>();
    /** Class name to structure id (read by every generator run that builds). */
    private static volatile Map<String, Identifier> BY_CLASS = Map.of();
    private static final Map<String, Kind> KINDS = new java.util.concurrent.ConcurrentHashMap<>();
    private static final Map<String, Family> FAMILY_OF = new java.util.concurrent.ConcurrentHashMap<>();
    private static boolean scanned;
    private static final Map<String, Identifier> FOUND = new TreeMap<>();
    /** The classes that are structures by themselves, or the class holding a building's pieces, to the id written for it. */
    private static final Map<String, Identifier> WRITTEN = new TreeMap<>();
    /** The class holding a building's pieces to those pieces, the one it starts with first. */
    private static final Map<String, List<String>> PIECES = new java.util.concurrent.ConcurrentHashMap<>();

    private LegacyStructureClasses() {}

    public static void addFamily(Family family) {
        if (!FAMILIES.contains(family)) FAMILIES.add(family);
    }

    /** The structure id of a structure class, or null. */
    static Identifier idOf(String className) {
        return BY_CLASS.get(className);
    }

    /** The structure id of a class: its own, or that of the structure class it is built on (an anonymous variant of one). Null: no structure. */
    static Identifier idOf(Class<?> type) {
        Map<String, Identifier> m = BY_CLASS;
        if (m.isEmpty()) return null;
        for (Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass()) {
            Identifier id = m.get(c.getName());
            if (id != null) return id;
        }
        return null;
    }

    /** For tests: the structure classes as if found in the mods' jars. */
    static void known(Map<String, Identifier> byClass) {
        BY_CLASS = Map.copyOf(byClass);
    }

    /** The structure class the current generator run is building (outermost on the stack), or null. */
    static Identifier attribute() {
        Map<String, Identifier> m = BY_CLASS;
        if (m.isEmpty()) return null;
        try {
            return STACK.walk(frames -> {
                Identifier[] outermost = {null};
                frames.forEach(f -> {
                    Identifier id = m.get(f.getClassName());
                    if (id != null) outermost[0] = id;
                });
                return outermost[0];
            });
        } catch (RuntimeException e) {
            return null;
        }
    }

    /**
     * Writes a structure, set and biome tag per legacy structure class (from {@link LegacyGeneratorStructures#contribute}, after the
     * generators' own ids). {@code write} writes one id for a generator string; {@code taken} says whether an id is used already.
     */
    static synchronized void contribute(java.util.function.Predicate<Identifier> taken, java.util.function.BiConsumer<Identifier, String> write) {
        if (!scanned) {
            scanned = true;
            try {
                scan(taken);
            } catch (RuntimeException | LinkageError e) {
                LOG.warn("Listing the structure classes of legacy mods failed: {}", e.toString());
            }
            Map<String, Identifier> byClass = new HashMap<>();
            FOUND.forEach(byClass::put);
            BY_CLASS = Map.copyOf(byClass);
            if (!FOUND.isEmpty()) {
                List<String> ids = new ArrayList<>();
                for (Identifier id : WRITTEN.values()) ids.add(id.toString());
                java.util.Collections.sort(ids);
                LOG.info("{} legacy structure class(es) are structures of their own (locatable where their generators build them, placeable with /place): {}",
                        ids.size(), String.join(", ", ids));
            }
        }
        WRITTEN.forEach((cls, id) -> write.accept(id, LegacyGeneratorStructure.CLASS_PREFIX + cls));
    }

    private static void scan(java.util.function.Predicate<Identifier> taken) {
        if (FAMILIES.isEmpty()) return;
        // every legacy jar's classes and their super classes (mods extend each other's classes), and the namespace of each jar's mod
        Map<String, String> parents = new HashMap<>();
        Map<String, String> namespaceOf = new HashMap<>();
        Map<String, String> ownIdOf = new HashMap<>(); // differs for the older of two versions of one mod, whose content has a namespace of its own
        Map<String, Family> familyOf = new HashMap<>();
        Map<String, net.neoforged.neoforgespi.locating.IModFile> fileOf = new HashMap<>();
        java.util.Set<Object> seenFiles = new java.util.HashSet<>();
        for (LegacyModRecord mod : LegacyMods.all()) {
            Family family = null;
            for (Family f : FAMILIES) if (f.owns(mod)) family = f;
            if (family == null || mod.container == null) continue;
            var file = mod.container.getModInfo().getOwningFile().getFile();
            if (!seenFiles.add(file)) continue;
            String ownId = namespace(mod.contentId), ns = namespace(mod.modernId);
            for (var data : file.getScanResult().getClasses()) {
                String name = data.clazz().getInternalName();
                if (name.startsWith("legacyconnector/") || name.startsWith("org/kylebeep/") || name.startsWith("net/minecraft/")) continue;
                if (data.parent() != null) parents.put(name, data.parent().getInternalName());
                namespaceOf.put(name, ns);
                ownIdOf.put(name, ownId);
                familyOf.put(name, family);
                fileOf.put(name, file);
            }
        }
        List<String> names = new ArrayList<>(namespaceOf.keySet());
        java.util.Collections.sort(names);
        ClassLoader loader = Thread.currentThread().getContextClassLoader();
        Map<String, MapStructureNames.Building> named = Map.of();
        try {
            named = MapStructureNames.read(parents, n -> fileOf.containsKey(n) ? bytes(fileOf.get(n), n) : null);
        } catch (RuntimeException e) {
            LOG.warn("Reading the names of legacy map structures failed, their classes name them: {}", e.toString());
        }
        StructureCode code = new StructureCode(n -> fileOf.containsKey(n) ? bytes(fileOf.get(n), n) : null, parents);
        for (String name : names) {
            // the first class up the chain that is no mod class: the legacy API class the structure is built on
            String up = parents.get(name);
            for (int guard = 0; up != null && namespaceOf.containsKey(up) && guard < 32; guard++) up = parents.get(up);
            if (up == null || !up.startsWith("legacyconnector/")) continue;
            Family family = familyOf.get(name);
            Kind kind = family.kind(up);
            if (kind == null) continue;
            String binary = name.replace('/', '.');
            // a local or anonymous class is a piece of something else; an abstract one is no structure
            if (binary.matches(".*\\$\\d.*")) continue;
            // a world generator is a structure when it builds like one: plants, ores and small trees are world generators too
            if (kind == Kind.GENERATOR && !code.buildsStructure(name)) continue;
            try {
                Class<?> c = Class.forName(binary, false, loader);
                if (java.lang.reflect.Modifier.isAbstract(c.getModifiers()) || c.isInterface()) continue;
            } catch (ClassNotFoundException | LinkageError | RuntimeException e) {
                continue;
            }
            Identifier id = newId(namespaceOf.get(name), ownIdOf.get(name), binary, named.get(name), taken);
            if (id == null) continue;
            FOUND.put(binary, id);
            KINDS.put(binary, kind);
            FAMILY_OF.put(binary, family);
        }
    }

    private static byte[] bytes(net.neoforged.neoforgespi.locating.IModFile file, String name) {
        try {
            java.nio.file.Path p = file.findResource(name + ".class");
            return java.nio.file.Files.isRegularFile(p) ? java.nio.file.Files.readAllBytes(p) : null;
        } catch (Exception e) {
            return null;
        }
    }

    private static String namespace(String modId) {
        if (modId == null) return "legacyconnector";
        String ns = modId.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9_.-]", "_");
        return ns.isEmpty() || ns.equals("minecraft") ? "legacyconnector" : ns;
    }

    /** The class that holds the pieces of one building with this one among them, or null. */
    static String building(String binary) {
        int nested = binary.indexOf('$');
        return nested > 0 && binary.substring(0, nested).matches(".*(Pieces|Components|Parts)") ? binary.substring(0, nested) : null;
    }

    /** {@code ComponentWitchHut} -> {@code witch_hut}; {@code WorldGenMound} -> {@code mound}; the mod's own name in front or behind that is dropped too. */
    static String name(String ns, String binary) {
        String name = formerName(ns, binary);
        for (String before = ""; !name.equals(before); ) {
            before = name;
            name = withoutKind(name);
            if (name.startsWith(ns + "_")) name = name.substring(ns.length() + 1);
        }
        return name;
    }

    private static String withoutKind(String name) {
        return name.replaceAll("^(component|world_gen|worldgen|gen|structure)_", "").replaceAll("_(component|world_gen|worldgen|gen|generator)$", "");
    }

    /** The name builds up to 0.6.2 gave ({@code LOTRWorldGenAngmarTower} of the mod lotr -> {@code world_gen_angmar_tower}). */
    static String formerName(String ns, String binary) {
        String name = withoutKind(LegacyStructureNames.snake(binary.substring(binary.lastIndexOf('.') + 1)));
        if (name.startsWith(ns + "_")) name = name.substring(ns.length() + 1);
        return name.isEmpty() ? "structure" : name;
    }

    private static Identifier newId(String ns, String ownId, String binary, MapStructureNames.Building named,
            java.util.function.Predicate<Identifier> taken) {
        String old = formerName(ownId, binary), now = name(ownId, binary);
        String building = named != null ? named.generator().replace('/', '.') : building(binary);
        java.util.function.Predicate<Identifier> used = id -> taken.test(id) || WRITTEN.containsValue(id);
        if (building == null) {
            Identifier id = LegacyStructureNames.id(ns, now, old, used);
            if (id != null) {
                WRITTEN.put(binary, id);
                if (!now.equals(old) && !used.test(id.withPath(old))) LegacyStructureNames.formerly(ns, old, id);
            }
            return id;
        }
        List<String> pieces = PIECES.computeIfAbsent(building, b -> new java.util.concurrent.CopyOnWriteArrayList<>());
        Identifier id = pieces.isEmpty() ? null : FOUND.get(pieces.get(0));
        if (id == null) {
            String name = named != null ? LegacyStructureNames.own(ownId, named.name()) : name(ownId, building).replaceAll("_(pieces|components|parts)$", "");
            id = started(ns, name);
            if (id != null) LegacyStructureNames.renamed(ns, old, id);
            else if ((id = LegacyStructureNames.id(ns, name, old, used)) != null) WRITTEN.put(building, id);
            if (id == null) return null;
        } else {
            LegacyStructureNames.renamed(ns, old, id);
        }
        pieces.add(binary.endsWith("Start") || named != null && named.first() && !pieces.isEmpty() && !pieces.get(0).endsWith("Start") ? 0 : pieces.size(), binary);
        return id;
    }

    /** The structure the game starts for the mod's MapGenStructure of that name, or null. */
    private static Identifier started(String ns, String name) {
        for (LegacyStructureSource s : LegacyStructureRegistry.sources()) {
            if (s.id().getNamespace().equals(ns) && LegacyStructureNames.plain(s.id()).replace("_", "").equals(name.replace("_", ""))) return s.id();
        }
        return null;
    }

    /** The structures that can be built by themselves: id to the class {@link #place} builds. */
    static synchronized Map<Identifier, String> placeable() {
        Map<Identifier, String> out = new TreeMap<>();
        WRITTEN.forEach((cls, id) -> out.put(id, cls));
        return out;
    }

    static List<StructurePreviews.Ground> grounds(String namespace) {
        List<StructurePreviews.Ground> out = new ArrayList<>();
        for (Family f : FAMILIES) out.addAll(f.grounds(namespace));
        return out;
    }

    /** Builds a structure class where {@code /place structure} stands (from {@link LegacyPlacedPiece}). */
    static void place(WorldGenLevel level, String className, BlockPos pos, long seed) {
        place(level, className, pos, seed, new boolean[1]);
    }

    /** {@code failed[0]} becomes true when the mod's code threw. */
    static void place(WorldGenLevel level, String className, BlockPos pos, long seed, boolean[] failed) {
        List<String> pieces = PIECES.get(className);
        if (pieces == null) {
            build(level, className, pos, seed, failed);
            return;
        }
        for (String piece : pieces) if (build(level, piece, pos, seed, failed)) return;
    }

    private static boolean build(WorldGenLevel level, String className, BlockPos pos, long seed, boolean[] failed) {
        Family family = FAMILY_OF.get(className);
        Kind kind = KINDS.get(className);
        if (family == null || kind == null) return false;
        Supplier<String> what = () -> className + " at " + pos.toShortString();
        try {
            Class<?> c = Class.forName(className, true, Thread.currentThread().getContextClassLoader());
            boolean[] built = {false};
            // under the mod's lock: its generators may be running on generation workers meanwhile
            org.kylebeep.legacyconnector.core.LegacyModLocks.serverSide(org.kylebeep.legacyconnector.core.LegacyModLocks.of(c),
                    () -> built[0] = family.place(level, c, kind, pos, seed));
            if (!built[0] && !RegionChunks.inPreview()) LOG.info("/place: legacy structure {} built nothing (it may refuse the ground there, as in its own generation)", what.get());
            return built[0];
        } catch (ClassNotFoundException | RuntimeException | LinkageError e) {
            failed[0] = true;
            if (RegionChunks.inPreview()) LOG.debug("Preview of legacy structure {} failed: {}", what.get(), e.toString());
            else LOG.warn("/place: legacy structure {} failed: {}", what.get(), e.toString());
            return false;
        }
    }

    /** Whether a class is a structure class (has an id). */
    public static boolean known(String className) {
        return BY_CLASS.containsKey(className);
    }
}
