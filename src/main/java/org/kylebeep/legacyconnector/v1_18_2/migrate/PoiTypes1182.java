package org.kylebeep.legacyconnector.v1_18_2.migrate;

import com.google.common.collect.ImmutableSet;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.behavior.AcquirePoi;
import net.minecraft.world.entity.ai.behavior.BehaviorControl;
import net.minecraft.world.entity.ai.behavior.ValidateNearbyPoi;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiRecord;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 1.16-1.18 point of interest types used as objects (1.19 made them registry holders and dropped the type's predicate and the non-job
 * {@code UNEMPLOYED}/{@code NITWIT} types), for {@code forward/1.18.2/mc-calls.tsv} and {@code mc-fields.tsv} (blocks {@code r10-entity-ai}).
 * The predicates here accept a type and a holder of it alike, so a 1.18 predicate still works where 1.21.1 tests holders.
 */
public final class PoiTypes1182 {
    private PoiTypes1182() {
    }

    /**
     * {@code PoiType.UNEMPLOYED} / {@code NITWIT}: the job site of a profession without one. 1.19 has no such type; null is what a profession
     * with none answers ({@code LinkGaps1165.jobPoiType}) and what {@code Villagers1182.jobSite} reads as "no job site".
     */
    public static PoiType none() {
        return null;
    }

    /**
     * The types' registry of 1.16.5 and 1.18.2 answered {@code unemployed} for an entry it did not know (vanilla's {@code Registry.POINT_OF_INTEREST_TYPE} and
     * {@code GameData.init} of Forge 36 and 40; none since Forge 41). 1.21.1 has no such type, so the default entry is {@link #none()}: the id is the
     * old one, the entry null. Its number was 0, which is another type's here: -1 is answered, which reads back as null.
     */
    private static final net.minecraft.resources.ResourceLocation UNEMPLOYED = net.minecraft.resources.ResourceLocation.withDefaultNamespace("unemployed");

    private static final class Views {
        static final net.minecraft.core.DefaultedRegistry<?> VANILLA = org.kylebeep.legacyconnector.v1_20_1.migrate.RoundCompat.defaultedView(
                () -> BuiltInRegistries.POINT_OF_INTEREST_TYPE, net.minecraft.core.registries.Registries.POINT_OF_INTEREST_TYPE, UNEMPLOYED.getPath());
        static final legacyconnector.v1_20_1.net.minecraftforge.registries.IForgeRegistry<PoiType> FORGE =
                legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistryWrapper.withDefault(BuiltInRegistries.POINT_OF_INTEREST_TYPE, UNEMPLOYED);
    }

    /** {@code Registry.POINT_OF_INTEREST_TYPE}. */
    public static net.minecraft.core.DefaultedRegistry<?> registry() {
        return Views.VANILLA;
    }

    /** {@code ForgeRegistries.POI_TYPES}. */
    public static legacyconnector.v1_20_1.net.minecraftforge.registries.IForgeRegistry<PoiType> forgeRegistry() {
        return Views.FORGE;
    }

    /** The type a predicate argument names: a type, or a holder of one. */
    private static PoiType typeOf(Object value) {
        if (value instanceof PoiType type) return type;
        if (value instanceof Holder<?> holder && holder.value() instanceof PoiType type) return type;
        return null;
    }

    /** {@code type.getPredicate()}: this type (1.16-1.18 made each type's predicate "is this type"), as a type or a holder of it. */
    public static Predicate<Object> predicate(PoiType type) {
        return value -> type != null && typeOf(value) == type;
    }

    /** {@code PoiType.ALL}: every type. */
    public static Predicate<Object> all() {
        return value -> true;
    }

    /** {@code PoiType.ALL_JOBS}: the job site types of the registered professions, read when first asked and kept (1.16.5 and 1.18.2 memoized the set). */
    public static Predicate<Object> allJobs() {
        return ALL_JOBS;
    }

    private static final Predicate<Object> ALL_JOBS = new Predicate<>() {
        private Set<PoiType> jobs;

        @Override
        public boolean test(Object value) {
            if (jobs == null) {
                Set<PoiType> read = new java.util.HashSet<>();
                for (var profession : BuiltInRegistries.VILLAGER_PROFESSION) {
                    PoiType site = Villagers1182.jobPoiType(profession);
                    if (site != null) read.add(site);
                }
                jobs = read;
            }
            return jobs.contains(typeOf(value));
        }
    };

    /** {@code poiManager.getType(pos)}: the type at the place, not its holder. */
    public static Optional<PoiType> typeAt(PoiManager manager, BlockPos pos) {
        return manager.getType(pos).map(Holder::value);
    }

    /** {@code PoiType.ALL_STATES}: the block states of every registered type. */
    public static Set<BlockState> allStates() {
        ImmutableSet.Builder<BlockState> out = ImmutableSet.builder();
        for (PoiType type : BuiltInRegistries.POINT_OF_INTEREST_TYPE) out.addAll(type.matchingStates());
        return out.build();
    }

    /** {@code PoiType.forState(state)}: the type of the state, if any. */
    public static Optional<PoiType> forState(BlockState state) {
        return PoiTypes.forState(state).map(Holder::value);
    }

    /** {@code type.getBlockStates()}: its states; none for {@code UNEMPLOYED}/{@code NITWIT} (null here), whose 1.18 state sets were empty. */
    public static ImmutableSet<BlockState> blockStates(PoiType type) {
        return type == null ? ImmutableSet.of() : ImmutableSet.copyOf(type.matchingStates());
    }

    /** {@code poiManager.existsAtPosition(type, pos)}: 1.19 takes the type's registry key. */
    public static boolean existsAtPosition(PoiManager manager, PoiType type, BlockPos pos) {
        return type != null && BuiltInRegistries.POINT_OF_INTEREST_TYPE.getResourceKey(type).map(key -> manager.existsAtPosition(key, pos)).orElse(false);
    }

    /** {@code record.getPoiType()}: the type, not its holder. */
    public static PoiType recordType(PoiRecord record) {
        return record.getPoiType().value();
    }

    /** The holder test 1.19's brain tasks take for a 1.18 type (none for null). */
    private static Predicate<Holder<PoiType>> holders(PoiType type) {
        return holder -> type != null && holder.value() == type;
    }

    /** {@code new AcquirePoi(type, memory, onlyIfAdult, event)}. */
    public static BehaviorControl<PathfinderMob> acquirePoi(PoiType type, MemoryModuleType<GlobalPos> memory, boolean onlyIfAdult, Optional<Byte> event) {
        return AcquirePoi.create(holders(type), memory, onlyIfAdult, event);
    }

    /** {@code new AcquirePoi(type, absentMemory, memory, onlyIfAdult, event)}. */
    public static BehaviorControl<PathfinderMob> acquirePoi(PoiType type, MemoryModuleType<GlobalPos> absentMemory, MemoryModuleType<GlobalPos> memory,
            boolean onlyIfAdult, Optional<Byte> event) {
        return AcquirePoi.create(holders(type), absentMemory, memory, onlyIfAdult, event);
    }

    /** {@code new ValidateNearbyPoi(type, memory)}. */
    public static BehaviorControl<LivingEntity> validateNearbyPoi(PoiType type, MemoryModuleType<GlobalPos> memory) {
        return ValidateNearbyPoi.create(holders(type), memory);
    }

    // ---- PoiManager queries with a 1.18.2 type predicate --------------------------------------------------------------------------------------------
    // 1.18.2 tested PoiType objects; since 1.19 the queries hand the predicate a Holder<PoiType>. The descriptor (an erased Predicate) did not change, so
    // a mod's own lambda (`type -> type == MY_POI`, Blue Skies' trough search on every animal's tick) failed its cast inside the query.

    /** The mod's type predicate as a holder predicate: it is given the type (a layer predicate that already takes holders accepts a type too). */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Predicate<Holder<PoiType>> holderTest(Predicate typePredicate) {
        if (typePredicate == null) return null;
        return holder -> typePredicate.test(holder == null ? null : holder.value());
    }

    public static long getCountInRange(PoiManager m, Predicate p, BlockPos pos, int distance, PoiManager.Occupancy status) {
        return m.getCountInRange(holderTest(p), pos, distance, status);
    }

    public static java.util.stream.Stream<PoiRecord> getInSquare(PoiManager m, Predicate p, BlockPos pos, int distance, PoiManager.Occupancy status) {
        return m.getInSquare(holderTest(p), pos, distance, status);
    }

    public static java.util.stream.Stream<PoiRecord> getInRange(PoiManager m, Predicate p, BlockPos pos, int distance, PoiManager.Occupancy status) {
        return m.getInRange(holderTest(p), pos, distance, status);
    }

    public static java.util.stream.Stream<PoiRecord> getInChunk(PoiManager m, Predicate p, net.minecraft.world.level.ChunkPos chunk, PoiManager.Occupancy status) {
        return m.getInChunk(holderTest(p), chunk, status);
    }

    @SuppressWarnings("unchecked")
    public static java.util.stream.Stream<BlockPos> findAll(PoiManager m, Predicate p, Predicate posPredicate, BlockPos pos, int distance, PoiManager.Occupancy status) {
        return m.findAll(holderTest(p), posPredicate, pos, distance, status);
    }

    /** 1.18.2 {@code findAllClosestFirst}: the positions, nearest first; 1.19 answers them with their type ({@code findAllClosestFirstWithType}). */
    @SuppressWarnings("unchecked")
    public static java.util.stream.Stream<BlockPos> findAllClosestFirst(PoiManager m, Predicate p, Predicate posPredicate, BlockPos pos, int distance, PoiManager.Occupancy status) {
        java.util.stream.Stream<com.mojang.datafixers.util.Pair<Holder<PoiType>, BlockPos>> found = m.findAllClosestFirstWithType(holderTest(p), (Predicate<BlockPos>) posPredicate, pos, distance, status);
        return found.map(pair -> pair.getSecond());
    }

    @SuppressWarnings("unchecked")
    public static Optional<BlockPos> find(PoiManager m, Predicate p, Predicate posPredicate, BlockPos pos, int distance, PoiManager.Occupancy status) {
        return m.find(holderTest(p), posPredicate, pos, distance, status);
    }

    public static Optional<BlockPos> findClosest(PoiManager m, Predicate p, BlockPos pos, int distance, PoiManager.Occupancy status) {
        return m.findClosest(holderTest(p), pos, distance, status);
    }

    @SuppressWarnings("unchecked")
    public static Optional<BlockPos> findClosest(PoiManager m, Predicate p, Predicate posPredicate, BlockPos pos, int distance, PoiManager.Occupancy status) {
        return m.findClosest(holderTest(p), posPredicate, pos, distance, status);
    }

    public static boolean exists(PoiManager m, BlockPos pos, Predicate p) {
        return m.exists(pos, holderTest(p));
    }

    /**
     * Forge 36 to 40's {@code GameData.getBlockStatePointOfInterestTypeMap()} ({@code Map<BlockState, PoiType>}): since 1.19 the same map holds registry
     * holders, and a raw type a mod put there (Lootr maps its barrel states to the fisherman) crashed the next block change that read it
     * ({@code PoiTypes.forState}: ClassCastException). The live view in the old shape, as for reflective reads of {@code PoiType.TYPE_BY_STATE}.
     */
    public static java.util.Map<BlockState, Object> stateMap() {
        return org.kylebeep.legacyconnector.v1_20_1.migrate.PoiStates1201.VIEW;
    }

    @SuppressWarnings("unchecked")
    public static java.util.Optional<net.minecraft.core.BlockPos> take(PoiManager m, Predicate p, Predicate posPredicate, net.minecraft.core.BlockPos pos, int distance) {
        return m.take(holderTest(p), (type, at) -> posPredicate.test(at), pos, distance);
    }
}
