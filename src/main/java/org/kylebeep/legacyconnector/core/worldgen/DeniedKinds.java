package org.kylebeep.legacyconnector.core.worldgen;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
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
 *
 * <p>The ore events go the same way ({@link #denied}). A question that comes with a feature brings the events that stood before it in the old game
 * ({@link Source#before}, {@link EventOrder}): mods count and prepare on {@code Pre} and were asked for an ore before the chunk's population began.
 */
public final class DeniedKinds {
    public enum Kind {
        DUNGEON, ICE, LAVA_LAKE, SPRING_WATER, SPRING_LAVA, SAND, CLAY, GRAVEL, TREE, BIG_SHROOM, FLOWERS, GRASS, DEAD_BUSH, LILYPAD, SHROOM, REED,
        PUMPKIN, CACTUS, ROCK, ICE_SPIKES, DESERT_WELL, FOSSIL, NETHER_LAVA, FIRE, GLOWSTONE, NETHER_MAGMA, NETHER_LAVA2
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

        /** Sends what the version sent before this question and has not been sent for the chunk; it may ask the question too, where its place is. */
        default void before(WorldGenLevel level, int chunkX, int chunkZ, Object event, EventOrder order) {}

        /** The version, for what is saved with a chunk. */
        default String id() {
            return getClass().getName();
        }
    }

    /** The answers for the chunk a thread is decorating. */
    static final class Answers {
        /** The world, not the region the chunk is generated in: a chunk whose population waits keeps its answers, and a region holds all the chunks around. */
        private final Object world;
        final int chunkX, chunkZ;
        /** Per source, the events that went out and whether they were denied. */
        private final Map<Source, EventOrder> orders = new java.util.IdentityHashMap<>();
        /** Whether the population events follow for this chunk, so that those before a question may go out with it. */
        private final boolean followed;
        /** The kinds that were asked for. */
        final Set<Kind> kinds = java.util.EnumSet.noneOf(Kind.class);

        Answers(WorldGenLevel level, int chunkX, int chunkZ, boolean followed) {
            this.world = world(level);
            this.followed = followed;
            this.chunkX = chunkX;
            this.chunkZ = chunkZ;
        }

        boolean of(WorldGenLevel other, int x, int z) {
            return x == chunkX && z == chunkZ && world(other) == world;
        }

        EventOrder order(Source source) {
            return orders.computeIfAbsent(source, s -> new EventOrder());
        }

        /** What went out, by version and event. */
        List<String> sent() {
            List<String> out = new java.util.ArrayList<>();
            orders.forEach((source, order) -> order.names().forEach(name -> out.add(source.id() + "/" + name)));
            return out;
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

    public static void removeSource(Source source) {
        SOURCES.remove(source);
    }

    private static boolean wanted() {
        for (Source s : SOURCES) if (s.listens()) return true;
        return false;
    }

    /** Runs a chunk's biome decoration; the answers given during it end with it. */
    public static void decorating(WorldGenLevel level, int chunkX, int chunkZ, Runnable decoration) {
        if (!wanted()) {
            decoration.run();
            return;
        }
        Answers outer = CURRENT.get(); // a legacy generator may populate another chunk from within this one
        CURRENT.set(new Answers(level, chunkX, chunkZ, followed(level)));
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
        answered(level, chunkX, chunkZ, answers, asked, List.of(), population);
    }

    /** The same with the names of all that went out ({@link Answers#sent}). */
    static void answered(WorldGenLevel level, int chunkX, int chunkZ, Answers answers, Set<Kind> asked, List<String> sent, Runnable population) {
        if (answers == null && !(asked.isEmpty() && sent.isEmpty()) && wanted()) {
            answers = new Answers(level, chunkX, chunkZ, true);
            for (Source s : SOURCES) {
                for (String name : sent) if (name.startsWith(s.id() + "/")) answers.order(s).restore(name.substring(s.id().length() + 1));
            }
            for (Kind kind : asked) {
                for (Source s : SOURCES) {
                    Object event = s.listens() ? s.event(level, chunkX, chunkZ, kind) : null;
                    if (event != null) answers.order(s).answer(event, false);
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

    /**
     * Whether the chunk's population events follow its features: not in a dimension whose generator sends them itself, not in land the old game populated,
     * not where the features are placed without the mods' generators, and not in a superflat world without a decorator.
     */
    private static boolean followed(WorldGenLevel level) {
        if (level.getLevel() == null || LegacyWorldGenFeature.legacyGeneratorsOff() || RegionChunks.populatedBefore(level)) return false;
        return !(level.getLevel().getChunkSource().getGenerator() instanceof LegacyPopulation) && !FlatWorldGenerators.undecorated(level);
    }


    /** Whether a placed feature may run: false when it is of one of the kinds and a legacy mod denied that kind for this chunk. */
    public static boolean allow(PlacedFeature feature, WorldGenLevel level, BlockPos origin) {
        if (!wanted() || !org.kylebeep.legacyconnector.core.LegacyConfig.deniedKinds()) return true;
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
    static Kind kindOf(ResourceLocation feature) {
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
            case "spring_open", "spring_delta" -> Kind.NETHER_LAVA;
            case "patch_fire", "patch_soul_fire" -> Kind.FIRE;
            case "glowstone", "glowstone_extra" -> Kind.GLOWSTONE;
            case "ore_magma" -> Kind.NETHER_MAGMA;
            case "spring_closed", "spring_closed_double" -> Kind.NETHER_LAVA2;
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
        // the generator of a mod's own Nether sends these events itself
        if (!answers.followed && level.getLevel() != null && level.getLevel().dimension() == Level.NETHER) return true;
        boolean allowed = true;
        for (Source s : SOURCES) {
            if (!s.listens()) continue;
            try {
                Object event = s.event(level, chunkX, chunkZ, kind);
                if (event == null) continue;
                answers.kinds.add(kind);
                allowed &= !denied(s, answers, level, chunkX, chunkZ, event);
            } catch (RuntimeException | LinkageError e) { // not denied
                GenerationFailures.report(org.slf4j.LoggerFactory.getLogger("LegacyConnector/WorldGen"), "populate event " + kind, null,
                        "chunk " + chunkX + "," + chunkZ, e);
            }
        }
        return allowed;
    }

    private static boolean denied(Source s, Answers answers, WorldGenLevel level, int chunkX, int chunkZ, Object event) {
        EventOrder order = answers.order(s);
        Boolean denied = order.denied(event);
        if (denied != null) return denied;
        if (answers.followed) {
            try {
                s.before(level, chunkX, chunkZ, event, order);
            } catch (RuntimeException | LinkageError e) { // the question still goes out
                GenerationFailures.report(org.slf4j.LoggerFactory.getLogger("LegacyConnector/WorldGen"), "events before " + event, null,
                        "chunk " + chunkX + "," + chunkZ, e);
            }
            denied = order.denied(event);
            if (denied != null) return denied;
        }
        order.answer(event, false); // a handler that fails or comes back here has not denied
        denied = s.denies(level, chunkX, chunkZ, event);
        order.answer(event, denied);
        return denied;
    }

    /** Whether a mod denied a question of one version, which is asked once per chunk; null outside a chunk's decoration. A handler that fails has not denied. */
    public static Boolean denied(Source source, WorldGenLevel level, int chunkX, int chunkZ, Object event) {
        Answers answers = CURRENT.get();
        if (answers == null || !answers.of(level, chunkX, chunkZ)) return null;
        try {
            return denied(source, answers, level, chunkX, chunkZ, event);
        } catch (RuntimeException | LinkageError e) {
            GenerationFailures.report(org.slf4j.LoggerFactory.getLogger("LegacyConnector/WorldGen"), "ore event " + event, null, "chunk " + chunkX + "," + chunkZ, e);
            return false;
        }
    }

    /** What the source has sent for the chunk, to go on from; a new one when this thread holds nothing for it. */
    public static EventOrder order(Source source, WorldGenLevel level, int chunkX, int chunkZ) {
        Answers answers = CURRENT.get();
        return answers == null || !answers.of(level, chunkX, chunkZ) ? new EventOrder() : answers.order(source);
    }

    /** Whether the source's event already went out for the chunk this thread decorates: the population events leave it out then. */
    public static boolean asked(Source source, WorldGenLevel level, int chunkX, int chunkZ, Object event) {
        if (!wanted()) return false;
        Answers answers = CURRENT.get();
        if (answers == null || !answers.of(level, chunkX, chunkZ)) return false;
        return answers.order(source).sent(event);
    }

    /** Whether this thread holds answers (tests). */
    static boolean holdsAnswers() {
        return CURRENT.get() != null;
    }
}
