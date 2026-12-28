package org.kylebeep.legacyconnector.core.worldgen;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.levelgen.feature.AbstractHugeMushroomFeature;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.feature.TreeFeature;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;

/**
 * Forge's {@code PopulateChunkEvent.Populate} and {@code DecorateBiomeEvent.Decorate} stop the modern features of their kind when a legacy mod denies
 * them: monster rooms, lava lakes, the top layer freeze, and the biome decorator's trees, flowers, grass, springs, disks and so on. Mods answer per
 * chunk and dimension (by season, by chance, by biome) and many build their own version in the handler before they deny, so nothing can be decided
 * before the world exists: an event goes out once per chunk, when the first feature of its kind is about to be placed, or, when no feature asked, with
 * the other population events ({@link #asked}). The answers belong to one chunk's decoration on the thread that runs it and are gone when it ends,
 * however it ends. While no legacy mod listens nothing is kept and nothing is asked. Switch: {@code worldgen.deniedKinds}.
 */
public final class DeniedKinds {
    public enum Kind {
        DUNGEON, ICE, LAVA_LAKE, SPRING_WATER, SPRING_LAVA, SAND, CLAY, GRAVEL, TREE, BIG_SHROOM, FLOWERS, GRASS, DEAD_BUSH, LILYPAD, SHROOM, REED,
        PUMPKIN, CACTUS, ROCK, ICE_SPIKES, DESERT_WELL, FOSSIL
    }

    /** One hosted version's events. */
    public interface Source {
        /** Whether a legacy mod listens for any of them. */
        boolean listens();

        /**
         * The version's event of a kind, which is asked once per chunk (two kinds may share one); null when the version has none, no mod listens
         * for it, or the chunk's own legacy decorator asks for it itself.
         */
        Object event(WorldGenLevel level, int chunkX, int chunkZ, Kind kind);

        /** Posts the event for a chunk; whether a mod denied it. A failure is the caller's to handle. */
        boolean denies(WorldGenLevel level, int chunkX, int chunkZ, Object event);
    }

    /** The answers for the chunk a thread is decorating. */
    static final class Answers {
        /** The world, not the region the chunk is generated in: a chunk whose population waits keeps its answers, and a region holds all the chunks around. */
        private final Object world;
        final int chunkX, chunkZ;
        /** Per source, the events that went out and whether they were denied. */
        final Map<Source, Map<Object, Boolean>> asked = new java.util.IdentityHashMap<>();
        /** The kinds that were asked for. */
        final Set<Kind> kinds = java.util.EnumSet.noneOf(Kind.class);

        Answers(WorldGenLevel level, int chunkX, int chunkZ) {
            this.world = world(level);
            this.chunkX = chunkX;
            this.chunkZ = chunkZ;
        }

        boolean of(WorldGenLevel other, int x, int z) {
            return x == chunkX && z == chunkZ && world(other) == world;
        }

        private static Object world(WorldGenLevel level) {
            Object full = level.getLevel();
            return full == null ? level : full;
        }
    }

    private static final List<Source> SOURCES = new CopyOnWriteArrayList<>();
    private static final ThreadLocal<Answers> CURRENT = new ThreadLocal<>();
    private static final Map<PlacedFeature, Optional<Kind>> KINDS = new ConcurrentHashMap<>();

    static {
        // keyed by the placed features of one world's data packs
        org.kylebeep.legacyconnector.core.WorldStateReset.onServerStopped(KINDS::clear);
    }

    private DeniedKinds() {}

    public static void addSource(Source source) {
        SOURCES.add(source);
    }

    static void removeSource(Source source) {
        SOURCES.remove(source);
    }

    private static boolean wanted() {
        for (Source s : SOURCES) if (s.listens()) return org.kylebeep.legacyconnector.core.LegacyConfig.deniedKinds();
        return false;
    }

    /** Runs a chunk's biome decoration; the answers given during it end with it. */
    public static void decorating(WorldGenLevel level, int chunkX, int chunkZ, Runnable decoration) {
        if (!wanted() || !asksIn(level)) {
            decoration.run();
            return;
        }
        Answers outer = CURRENT.get(); // a legacy generator may populate another chunk from within this one
        CURRENT.set(new Answers(level, chunkX, chunkZ));
        try {
            decoration.run();
        } finally {
            if (outer == null) CURRENT.remove(); else CURRENT.set(outer);
        }
    }

    /** The answers of the decoration this thread runs, for a population of the chunk that comes later ({@link #answered}); null when there are none. */
    static Answers answers(WorldGenLevel level, int chunkX, int chunkZ) {
        Answers a = CURRENT.get();
        return a != null && a.of(level, chunkX, chunkZ) ? a : null;
    }

    /**
     * Runs a chunk's population after its decoration ended, with the answers given during it. {@code answers} is null when the game was closed in between:
     * the events of the kinds in {@code asked} went out all the same and do not go out again.
     */
    static void answered(WorldGenLevel level, int chunkX, int chunkZ, Answers answers, Set<Kind> asked, Runnable population) {
        if (answers == null && !asked.isEmpty() && wanted()) {
            answers = new Answers(level, chunkX, chunkZ);
            for (Kind kind : asked) {
                for (Source s : SOURCES) {
                    Object event = s.listens() ? s.event(level, chunkX, chunkZ, kind) : null;
                    if (event != null) answers.asked.computeIfAbsent(s, k -> new java.util.HashMap<>()).put(event, false);
                }
            }
        }
        Answers outer = CURRENT.get();
        if (answers == null) CURRENT.remove(); else CURRENT.set(answers);
        try {
            population.run();
        } finally {
            if (outer == null) CURRENT.remove(); else CURRENT.set(outer);
        }
    }

    /** The Nether's and the End's generators posted neither kind. */
    private static boolean asksIn(WorldGenLevel level) {
        Level full = level.getLevel();
        return full == null || full.dimension() != Level.NETHER && full.dimension() != Level.END;
    }

    /** Whether a placed feature may run: false when it is of one of the kinds and a legacy mod denied that kind for this chunk. */
    public static boolean allow(PlacedFeature feature, WorldGenLevel level, BlockPos origin) {
        if (!wanted()) return true;
        var kind = KINDS.computeIfAbsent(feature, f -> Optional.ofNullable(grownBy(f)).or(() -> level.registryAccess().registry(Registries.PLACED_FEATURE)
                .flatMap(r -> r.getResourceKey(f)).flatMap(k -> Optional.ofNullable(kindOf(k.location())))));
        return kind.isEmpty() || allow(kind.get(), level, origin.getX() >> 4, origin.getZ() >> 4);
    }

    /**
     * Trees and huge mushrooms are told by what the feature builds, itself or through the features it nests (random selectors), so every biome's count,
     * another mod's too: {@code TREE} when a tree is among them (a dark forest mixes both, as 1.12's tree step did), else {@code BIG_SHROOM}.
     */
    static Kind grownBy(PlacedFeature feature) {
        boolean mushroom = false;
        for (var configured : (Iterable<ConfiguredFeature<?, ?>>) feature.getFeatures()::iterator) {
            if (configured.feature() instanceof TreeFeature) return Kind.TREE;
            mushroom |= configured.feature() instanceof AbstractHugeMushroomFeature;
        }
        return mushroom ? Kind.BIG_SHROOM : null;
    }

    /** The other kinds, by the name of the game's placed feature: the same patch or vein feature serves many of them. */
    static Kind kindOf(Identifier feature) {
        if (!feature.getNamespace().equals("minecraft")) return null;
        String path = feature.getPath();
        Kind kind = switch (path) {
            case "monster_room", "monster_room_deep" -> Kind.DUNGEON;
            case "freeze_top_layer" -> Kind.ICE;
            case "lake_lava_underground", "lake_lava_surface" -> Kind.LAVA_LAKE;
            case "spring_water" -> Kind.SPRING_WATER;
            case "spring_lava", "spring_lava_frozen" -> Kind.SPRING_LAVA;
            case "disk_sand" -> Kind.SAND;
            case "disk_clay" -> Kind.CLAY;
            case "disk_gravel" -> Kind.GRAVEL;
            case "forest_flowers" -> Kind.FLOWERS;
            case "patch_large_fern", "patch_taiga_grass" -> Kind.GRASS;
            case "patch_waterlily" -> Kind.LILYPAD;
            case "patch_pumpkin" -> Kind.PUMPKIN;
            case "forest_rock" -> Kind.ROCK;
            case "ice_spike", "ice_patch" -> Kind.ICE_SPIKES;
            case "desert_well" -> Kind.DESERT_WELL;
            case "fossil_upper", "fossil_lower" -> Kind.FOSSIL;
            default -> null;
        };
        if (kind != null) return kind;
        if (path.startsWith("flower_")) return Kind.FLOWERS;
        if (path.startsWith("patch_grass_") || path.startsWith("patch_tall_grass")) return Kind.GRASS;
        if (path.startsWith("patch_dead_bush")) return Kind.DEAD_BUSH;
        if (path.startsWith("patch_sugar_cane")) return Kind.REED;
        if (path.startsWith("patch_cactus")) return Kind.CACTUS;
        if (path.startsWith("brown_mushroom_") || path.startsWith("red_mushroom_")) return Kind.SHROOM;
        return null;
    }

    static boolean allow(Kind kind, WorldGenLevel level, int chunkX, int chunkZ) {
        Answers answers = CURRENT.get();
        if (answers == null || !answers.of(level, chunkX, chunkZ)) return true; // a feature placed outside a chunk's decoration
        boolean allowed = true;
        for (Source s : SOURCES) {
            if (!s.listens()) continue;
            try {
                Object event = s.event(level, chunkX, chunkZ, kind);
                if (event == null) continue;
                answers.kinds.add(kind);
                Map<Object, Boolean> asked = answers.asked.computeIfAbsent(s, k -> new java.util.HashMap<>());
                Boolean denied = asked.get(event);
                if (denied == null) {
                    asked.put(event, false); // a handler that fails or comes back here has not denied
                    asked.put(event, denied = s.denies(level, chunkX, chunkZ, event));
                }
                allowed &= !denied;
            } catch (RuntimeException | LinkageError e) { // not denied
                GenerationFailures.report(org.slf4j.LoggerFactory.getLogger("LegacyConnector/WorldGen"), "populate event " + kind, null,
                        "chunk " + chunkX + "," + chunkZ, e);
            }
        }
        return allowed;
    }

    /** Whether the source's event already went out for the chunk this thread decorates: the population events leave it out then. */
    public static boolean asked(Source source, WorldGenLevel level, int chunkX, int chunkZ, Object event) {
        if (!wanted()) return false;
        Answers answers = CURRENT.get();
        if (answers == null || !answers.of(level, chunkX, chunkZ)) return false;
        Map<Object, Boolean> events = answers.asked.get(source);
        return events != null && events.containsKey(event);
    }

    /** Whether this thread holds answers (tests). */
    static boolean holdsAnswers() {
        return CURRENT.get() != null;
    }
}
