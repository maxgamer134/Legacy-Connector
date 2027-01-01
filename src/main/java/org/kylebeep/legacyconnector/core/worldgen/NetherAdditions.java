package org.kylebeep.legacyconnector.core.worldgen;

import com.mojang.serialization.Codec;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.HolderSet;
import net.minecraft.core.Registry;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.GenerationChunkHolder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.RandomSource;
import net.minecraft.util.random.WeightedRandomList;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.FixedBiomeSource;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.biome.MobSpawnSettings.SpawnerData;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.RandomSupport;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.XoroshiroRandomSource;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.placement.ConcentricRingsStructurePlacement;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * What the land of a mod that replaced the Nether gets on top: the things of the modern Nether that no Nether of the mod's time had, so that ancient debris,
 * bastions and what modern mods add are there too.
 *
 * <p>The measure is the game's plain Nether biome as it is in this world, with every biome modifier applied. Left out of it is what the old games' Nether was made
 * of ({@link #OLD}): the mod's generator decides about that itself. The world generators of old mods run with the mod's population and are left out too, those of
 * mods of another version as well ({@link LegacyGenerators#ofOtherVersions}): they build over four chunks and remember what they did, so they run once, in the whole region. The
 * other modern Nether biomes, with what belongs to them alone, have no place beside the mod's biomes. Of the structures the fortress is left out; the
 * start is chosen as in the game first, so bastions stand as far apart as there.
 *
 * <p>The mod's land stays block for block what it is without all this. A chunk gets its additions once its own features step and the four old populations that
 * build in it are over ({@link #step}), so no old code finds them; they have random numbers of their own; and they are written into that one chunk only
 * ({@link AdditionRegion}). What a chunk beside it puts across the border is worked out again for each side.
 */
public final class NetherAdditions {
    /** A generator of a replaced Nether; null: nothing is added. */
    public interface Host {
        NetherAdditions mcc$netherAdditions();
    }

    /**
     * The placed features of the game that are made of what the Nether had in 1.7.10 already: lava springs, fire, glowstone, mushrooms, quartz, and the gravel and
     * soul sand that the old generators lay with their surface.
     */
    private static final Set<String> OLD = Set.of("spring_open", "spring_closed", "spring_closed_double", "spring_delta", "spring_lava", "patch_fire", "glowstone",
            "glowstone_extra", "brown_mushroom_nether", "red_mushroom_nether", "brown_mushroom_normal", "red_mushroom_normal", "ore_quartz_nether", "ore_quartz_deltas",
            "ore_gravel_nether", "ore_soul_sand");
    /** Magma came with 1.10, and the generators of 1.12.2 make it. */
    private static final String MAGMA = "ore_magma";

    /** A feature and its place in its step, which its random numbers come from. */
    record Numbered(int index, PlacedFeature feature) {}

    /** Set at a chunk whose own features step is over while an old population that builds in it is still to come: the structures that reach into it. */
    static final class Waiting {
        static final Codec<Waiting> CODEC = CompoundTag.CODEC.listOf().xmap(tags -> new Waiting(null, tags), w -> w.saved);
        /** Null after a restart, {@link #saved} tells then. */
        private final List<StructureStart> starts;
        private final List<CompoundTag> saved;

        Waiting(List<StructureStart> starts, List<CompoundTag> saved) {
            this.starts = starts;
            this.saved = List.copyOf(saved);
        }

        private List<StructureStart> starts(ServerLevel level) {
            if (starts != null) return starts;
            List<StructureStart> out = new ArrayList<>();
            for (CompoundTag tag : saved) {
                StructureStart start = StructureStart.loadStaticStart(StructurePieceSerializationContext.fromLevel(level), tag, level.getSeed());
                if (start != null && start.isValid()) out.add(start);
            }
            return out;
        }
    }

    static Supplier<AttachmentType<Waiting>> type;

    static void register(DeferredRegister<AttachmentType<?>> types) {
        type = types.register("nether_additions", NetherAdditions::newType);
    }

    static AttachmentType<Waiting> newType() {
        return AttachmentType.builder(() -> new Waiting(List.of(), List.of())).serialize(Waiting.CODEC).build();
    }

    /** Counters for diagnostics: chunks that got their additions in their own step, and those another chunk's step gave them. */
    public static final AtomicLong OWN = new AtomicLong(), LATER = new AtomicLong();

    private final Holder<Biome> nether;
    private final boolean magma;
    private volatile List<List<Numbered>> features;

    NetherAdditions(Holder<Biome> nether, boolean magma) {
        this.nether = nether;
        this.magma = magma;
    }

    /**
     * @param magma whether the mod's version had magma blocks, and endermen in the Nether: 1.12.2; null, and nothing is added, when the setting is off or a
     *              data pack took the game's Nether biome away
     */
    public static NetherAdditions of(Registry<Biome> biomes, boolean magma) {
        if (!org.kylebeep.legacyconnector.core.LegacyConfig.replacedNetherAdditions()) return null;
        return biomes.getHolder(Biomes.NETHER_WASTES).map(h -> new NetherAdditions(h, magma)).orElse(null);
    }

    /** The biome that all land of this Nether counts as for the modern features and structures. */
    public Holder<Biome> biome() {
        return nether;
    }

    public BiomeGenerationSettings settings() {
        return nether.value().getGenerationSettings();
    }

    // ------------------------------------------------------------------ what is added

    /** Whether the old generators leave this feature to the game. */
    static boolean adds(Holder<PlacedFeature> feature, boolean magma) {
        ResourceLocation id = feature.unwrapKey().map(k -> k.location()).orElse(null);
        if (id != null && id.getNamespace().equals("minecraft") && (OLD.contains(id.getPath()) || magma && id.getPath().equals(MAGMA))) return false;
        // the layer's own features run the world generators of old mods, which the population did
        ResourceLocation kind = BuiltInRegistries.FEATURE.getKey(feature.value().feature().value().feature());
        return kind == null || !kind.getNamespace().equals("legacyconnector");
    }

    static List<List<Numbered>> select(List<HolderSet<PlacedFeature>> steps, boolean magma) {
        List<List<Numbered>> out = new ArrayList<>();
        for (HolderSet<PlacedFeature> step : steps) {
            List<Numbered> kept = new ArrayList<>();
            Set<PlacedFeature> seen = Collections.newSetFromMap(new IdentityHashMap<>()); // two modifiers may add the same one
            for (int i = 0; i < step.size(); i++) if (adds(step.get(i), magma) && seen.add(step.get(i).value())) kept.add(new Numbered(i, step.get(i).value()));
            out.add(kept);
        }
        return out;
    }

    private List<List<Numbered>> features() {
        List<List<Numbered>> f = features;
        if (f == null) features = f = select(settings().features(), magma);
        return f;
    }

    /** The mobs both old games' own Nether biome lists; 1.12.2's lists endermen too. The mod's lists decide about them. */
    private static final Set<EntityType<?>> OLD_MOBS = Set.of(EntityType.GHAST, EntityType.ZOMBIFIED_PIGLIN, EntityType.MAGMA_CUBE);

    /**
     * The mobs that modern mods added to the game's Nether biome, and the game's own that the Nether of the mod's version did not have (piglins, striders; for
     * 1.7.10 endermen), as the biome has them now. Those of old mods are in the lists of the mod's biomes, as they put them there.
     */
    public List<SpawnerData> mobs(MobCategory category) {
        var info = nether.value().modifiableBiomeInfo();
        Set<EntityType<?>> own = new HashSet<>();
        for (SpawnerData data : info.getOriginalBiomeInfo().mobSpawnSettings().getMobs(category).unwrap()) own.add(data.type);
        List<SpawnerData> out = new ArrayList<>();
        for (SpawnerData data : info.get().mobSpawnSettings().getMobs(category).unwrap()) {
            ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(data.type);
            if (own.contains(data.type)) {
                if (!OLD_MOBS.contains(data.type) && !(magma && data.type == EntityType.ENDERMAN)) out.add(data);
            } else if (!id.getNamespace().equals("minecraft") && !org.kylebeep.legacyconnector.core.LegacyMods.shimHostedId(id.getNamespace())) out.add(data);
        }
        return out;
    }

    /** The game's own way to put a new chunk's creatures there; a test looks at what it is given. */
    @FunctionalInterface
    interface Placing {
        void creatures(ServerLevelAccessor level, Holder<Biome> biome, ChunkPos chunk, RandomSource random);
    }

    static volatile Placing placing = NaturalSpawner::spawnMobsForChunkGeneration;

    /**
     * The creatures a new chunk starts with, which the game's generator of the Nether places in the same step: the same chance, groups, rules and random
     * numbers, with only those of the biome's creatures that the Nether of the mod's version did not have ({@link #mobs}).
     */
    public void newChunksCreatures(WorldGenRegion region) {
        List<SpawnerData> creatures = mobs(MobCategory.CREATURE);
        if (creatures.isEmpty()) return;
        ChunkPos at = region.getCenter();
        WorldgenRandom random = new WorldgenRandom(new LegacyRandomSource(RandomSupport.generateUniqueSeed()));
        random.setDecorationSeed(region.getSeed(), at.getMinBlockX(), at.getMinBlockZ());
        placing.creatures(region, withCreatures(nether, creatures), at, random);
    }

    /**
     * The biome as an old generator's own call for a new chunk's animals ({@code performWorldGenSpawning}) knows it: in such a Nether the game's Nether biome is
     * without the creatures that {@link #newChunksCreatures} places, or they would come twice.
     */
    public static Holder<Biome> asOldCallsKnowIt(ServerLevelAccessor level, Holder<Biome> biome) {
        if (!(level.getLevel().getChunkSource().getGenerator() instanceof Host host)) return biome;
        NetherAdditions additions = host.mcc$netherAdditions();
        if (additions == null || biome.value() != additions.nether.value()) return biome;
        Set<EntityType<?>> placed = new HashSet<>();
        for (SpawnerData data : additions.mobs(MobCategory.CREATURE)) placed.add(data.type);
        if (placed.isEmpty()) return biome;
        var kept = biome.value().getMobSettings().getMobs(MobCategory.CREATURE).unwrap().stream().filter(data -> !placed.contains(data.type)).toList();
        // the game's own question about this list goes by the biome's name, which the copy has not
        return withCreatures(biome, org.kylebeep.legacyconnector.vb1_7_3.BetaEcologyB173.population(biome, WeightedRandomList.create(kept)).unwrap());
    }

    private static Holder<Biome> withCreatures(Holder<Biome> like, List<SpawnerData> creatures) {
        return withCreatures(like, creatures, like.value().getMobSettings().getCreatureProbability());
    }

    /** The biome with these creatures only, for the spawner of a new chunk. */
    public static Holder<Biome> withCreatures(Holder<Biome> like, List<SpawnerData> creatures, float probability) {
        Biome biome = like.value();
        var mobs = new MobSpawnSettings.Builder().creatureGenerationProbability(probability);
        for (SpawnerData data : creatures) mobs.addSpawn(MobCategory.CREATURE, data);
        return Holder.direct(new Biome(biome.getModifiedClimateSettings(), biome.getModifiedSpecialEffects(), BiomeGenerationSettings.EMPTY, mobs.build()));
    }

    // ------------------------------------------------------------------ structures

    private static boolean fortress(Structure structure) {
        return structure.type() == StructureType.FORTRESS;
    }

    /** The structure sets of the game's Nether biome. One that has nothing but a fortress is left out; in a shared one the fortress keeps its share of the places. */
    public ChunkGeneratorStructureState structures(HolderLookup<StructureSet> sets, RandomState random, long seed) {
        return ChunkGeneratorStructureState.createForFlat(random, seed, new FixedBiomeSource(nether), sets.listElements()
                .filter(set -> !(set.value().placement() instanceof ConcentricRingsStructurePlacement))
                .filter(set -> !set.value().structures().stream().allMatch(e -> fortress(e.structure().value())))
                .map(set -> (Holder<StructureSet>) set));
    }

    /** The mod's generator builds the fortresses: one the game chose here leaves its place empty. */
    public static void withoutFortress(ChunkAccess chunk) {
        if (chunk.getAllStarts().keySet().stream().noneMatch(NetherAdditions::fortress)) return;
        Map<Structure, StructureStart> kept = new HashMap<>(chunk.getAllStarts());
        kept.keySet().removeIf(NetherAdditions::fortress);
        chunk.setAllStarts(kept);
    }

    /** The structures the game itself can find here. It would load chunk after chunk for a fortress that it never lays out. */
    public static HolderSet<Structure> locatable(HolderSet<Structure> asked) {
        return asked.stream().noneMatch(h -> fortress(h.value())) ? asked : HolderSet.direct(asked.stream().filter(h -> !fortress(h.value())).toList());
    }

    // ------------------------------------------------------------------ when

    /** The chunks that may get their additions now: the one whose features step this is, and those the populations just made build in. */
    static Set<ChunkPos> touched(ChunkPos own, List<ChunkPos> populated) {
        Set<ChunkPos> out = new LinkedHashSet<>();
        out.add(own);
        for (ChunkPos p : populated) for (int i = 0; i < 4; i++) out.add(new ChunkPos(p.x + (i & 1), p.z + (i >> 1)));
        return out;
    }

    /** Whether the four populations that build in the chunk are over: its own, and those of the chunks in -x, -z and both. */
    static boolean ready(ChunkPos at, LatePopulation.Test populated) {
        for (int i = 0; i < 4; i++) if (!populated.at(at.x - (i & 1), at.z - (i >> 1))) return false;
        return true;
    }

    /** What {@link #step} does with a chunk whose time has come. */
    @FunctionalInterface
    interface Place {
        void run(ChunkAccess chunk, List<StructureStart> starts);
    }

    /**
     * The end of the features step of {@code own}, in which the chunks {@code populated} were populated. No chunk is lit before the features steps of the chunks
     * beside it are over, so each one gets its additions before.
     */
    public void step(WorldGenRegion region, ChunkGenerator generator, StructureManager structures, ChunkAccess own, List<ChunkPos> populated) {
        step(region, own, populated, PopulationOrder::populated, () -> starts(structures, own), (chunk, starts) -> place(region, generator, chunk, starts));
    }

    static void step(WorldGenRegion region, ChunkAccess own, List<ChunkPos> populated, Predicate<ChunkAccess> over, Supplier<List<StructureStart>> reaching, Place place) {
        for (ChunkPos at : touched(own.getPos(), populated)) {
            boolean ownStep = at.equals(own.getPos());
            ChunkAccess chunk = ownStep ? own : present(region, at.x, at.z);
            if (chunk == null || !ownStep && !chunk.hasData(type)) continue; // its own step is still to come, or it has everything
            if (!ready(at, (x, z) -> over.test(x == own.getPos().x && z == own.getPos().z ? own : present(region, x, z)))) {
                if (ownStep) own.setData(type, waiting(region.getLevel(), reaching.get()));
                continue;
            }
            List<StructureStart> starts = ownStep ? reaching.get() : chunk.getData(type).starts(region.getLevel());
            if (!ownStep) chunk.removeData(type);
            (ownStep ? OWN : LATER).incrementAndGet();
            place.run(chunk, starts);
            chunk.setUnsaved(true);
        }
    }

    private static Waiting waiting(ServerLevel level, List<StructureStart> starts) {
        List<CompoundTag> saved = new ArrayList<>();
        for (StructureStart start : starts) saved.add(start.createTag(StructurePieceSerializationContext.fromLevel(level), start.getChunkPos()));
        return new Waiting(starts, saved);
    }

    private static ChunkAccess present(WorldGenRegion region, int x, int z) {
        if (region.getCenter().getChessboardDistance(x, z) >= region.generatingStep.directDependencies().size()) return null;
        GenerationChunkHolder holder = region.cache.get(x, z);
        return holder == null ? null : holder.getChunkIfPresentUnchecked(ChunkStatus.EMPTY);
    }

    /** The structures that reach into the chunk whose features step this is. A fortress of the game's land beside it ends at the border. */
    private static List<StructureStart> starts(StructureManager structures, ChunkAccess chunk) {
        if (!structures.shouldGenerateStructures()) return List.of();
        List<StructureStart> out = new ArrayList<>();
        for (Structure structure : chunk.getAllReferences().keySet()) {
            if (!fortress(structure)) out.addAll(structures.startsForStructure(SectionPos.bottomOf(chunk), structure));
        }
        return out;
    }

    // ------------------------------------------------------------------ placing

    /** As the game's own features step for the chunk, but all of it inside the chunk: what the chunks around it put across the border is made here for this side. */
    private void place(WorldGenRegion held, ChunkGenerator generator, ChunkAccess chunk, List<StructureStart> starts) {
        ServerLevel level = held.getLevel();
        AdditionRegion region = new AdditionRegion(held, chunk, nether);
        StructureManager structures = level.structureManager().forWorldGenRegion(region);
        WorldgenRandom random = new WorldgenRandom(new XoroshiroRandomSource(0L));
        ChunkPos at = chunk.getPos();
        int bottom = level.getMinBuildHeight();
        List<BlockPos> origins = new ArrayList<>(9);
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) origins.add(new BlockPos((at.x + dx) << 4, bottom, (at.z + dz) << 4));
        BoundingBox box = new BoundingBox(at.getMinBlockX(), bottom + 1, at.getMinBlockZ(), at.getMaxBlockX(), level.getMaxBuildHeight() - 1, at.getMaxBlockZ());
        Registry<Structure> registry = starts.isEmpty() ? null : level.registryAccess().registryOrThrow(Registries.STRUCTURE);
        List<List<Numbered>> features = features();
        for (int step = 0; step < Math.max(features.size(), GenerationStep.Decoration.values().length); step++) {
            if (registry != null) {
                int index = 0;
                for (Structure structure : registry) { // numbered within the step, as the game does
                    if (structure.step().ordinal() != step) continue;
                    for (StructureStart start : starts) {
                        if (start.getStructure() != structure) continue;
                        region.next(() -> "structure " + registry.getKey(start.getStructure()));
                        random.setFeatureSeed(random.setDecorationSeed(level.getSeed(), at.getMinBlockX(), at.getMinBlockZ()), index, step);
                        start.placeInChunk(region, structures, generator, random, box, at);
                    }
                    index++;
                }
            }
            if (step >= features.size() || features.get(step).isEmpty()) continue;
            for (BlockPos origin : origins) {
                long seed = random.setDecorationSeed(level.getSeed(), origin.getX(), origin.getZ());
                for (Numbered f : features.get(step)) {
                    region.next(f.feature::toString);
                    random.setFeatureSeed(seed, f.index, step);
                    f.feature.placeWithBiomeCheck(region, generator, random, origin);
                }
            }
        }
        region.next(null);
    }
}
