package org.kylebeep.legacyconnector.v1_16_5.world;

import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.random.WeightedRandomList;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Forward stage A1, the generation steps of 1.16 chunk generators. A 1.16 mod's generator ({@code extends ChunkGenerator} or
 * {@code NoiseChunkGenerator}) overrides the steps in their 1.16 shapes, which 1.21.1's {@code ChunkStatusTasks} never calls. The loader gives each
 * such class the 1.21.1-shaped method, which runs the mod's (rows in forward/1.16.5/mc-bridges.tsv), so the mod's generator runs inside 1.21.1's
 * pipeline as it ran inside 1.16's:
 * <ul>
 *   <li>{@code buildSurfaceAndBedrock(region, chunk)} is {@code buildSurface(region, structures, randomState, chunk)};</li>
 *   <li>{@code fillFromNoise(level, structures, chunk)} is {@code fillFromNoise(blender, randomState, structures, chunk)}: the level is the one the
 *       structure manager was made for ({@code forWorldGenRegion}: the generation region, as 1.16 passed), the answer the chunk, filled
 *       ({@link #fillFromNoise});</li>
 *   <li>{@code applyCarvers(seed, biomes, chunk, step)} is {@code applyCarvers(region, seed, randomState, biomes, structures, chunk, step)}: 1.21.1
 *       still carves per step (air, then liquid). The region, random state and structures are kept for the step's thread while the mod's method
 *       runs, so its {@code super.applyCarvers(...)} reaches vanilla's carvers with them ({@link #applyCarvers});</li>
 *   <li>{@code applyBiomeDecoration(region, structures)}: 1.21.1 passes the region as a {@code WorldGenLevel} and the chunk ({@link #region});</li>
 *   <li>{@code createStructures(registries, structures, chunk, templates, seed)}: the seed is the structure state's level seed ({@link #seed});</li>
 *   <li>{@code createBiomes(biomeRegistry, chunk)}: the biome registry of the structure manager's level, the answer the chunk
 *       ({@link #createBiomes});</li>
 *   <li>{@code getBaseHeight(x, z, type)}, {@code getSpawnHeight()}: 1.21.1's take the level height and random state, which a 1.16 generator never
 *       read;</li>
 *   <li>{@code getBaseColumn(x, z)}: a 1.16 {@code NoiseColumn} is 1.21.1's (made at y 0, forward/1.16.5/mc-calls.tsv); any other block getter is
 *       read over the level's height ({@link #baseColumn});</li>
 *   <li>{@code getMobsAt(biome, ...)}: the holder's biome, the list as a weighted list ({@link #biome}, {@link #spawners}).</li>
 * </ul>
 * {@code getSeaLevel}, {@code getGenDepth}, {@code spawnOriginalMobs} and {@code createReferences} kept their shapes. 1.21.1 added two abstract
 * methods a 1.16 generator never wrote (forward/1.16.5/mc-defaults.tsv): {@code getMinY} answers 0 (1.16 worlds start at y 0),
 * {@code addDebugScreenInfo} adds nothing (1.16's F3 screen showed nothing from the generator). 1.16's base generator also answered
 * {@code spawnOriginalMobs} (nothing), {@code getGenDepth} (256) and {@code getSeaLevel} (63), which 1.18 made abstract: the same table gives a
 * generator that inherited them 1.16's answers. {@code codec()} answered a {@code Codec} until
 * 1.20.5 (stage D's row). Calls of these 1.16 methods that reach Minecraft's own implementation ({@code super.fillFromNoise(...)}) are rows in
 * forward/1.16.5/mc-calls.tsv ({@link Generators1165}). A mod step that throws is logged once per class and leaves the chunk as it is: a generator
 * must never throw.
 */
public final class GeneratorBridge1165 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/1.16.5");
    private static final Set<String> FAILED = ConcurrentHashMap.newKeySet();

    private GeneratorBridge1165() {}

    /** The 1.16 {@code fillFromNoise} a generator class declares (the class implements this; the loader adds it). */
    public interface Fill {
        void fillFromNoise(LevelAccessor level, StructureManager structures, ChunkAccess chunk);
    }

    /** The 1.16 {@code getBaseColumn}. */
    public interface Column {
        BlockGetter getBaseColumn(int x, int z);
    }

    /** The 1.16 {@code applyCarvers}. */
    public interface Carvers {
        void applyCarvers(long seed, net.minecraft.world.level.biome.BiomeManager biomes, ChunkAccess chunk,
                legacyconnector.v1_21_1.net.minecraft.world.level.levelgen.Carving step);
    }

    /** The 1.16 {@code createBiomes}. */
    public interface Biomes {
        void createBiomes(Registry<Biome> biomes, ChunkAccess chunk);
    }

    /** The level a structure manager was made for: the generation region for {@code forWorldGenRegion}'s, as 1.16 passed it. */
    static LevelAccessor levelOf(StructureManager structures) {
        return structures == null ? null : ((org.kylebeep.legacyconnector.mixin.StructureManagerLevelAccess) structures).legacyconnector$level();
    }

    private static void failed(Object generator, String step, Throwable t) {
        String key = generator.getClass().getName() + "." + step;
        if (FAILED.add(key)) LOG.error("The 1.16 chunk generator {} failed in {}; the chunk keeps what it has", generator.getClass().getName(), step, t);
    }

    /** {@code fillFromNoise(blender, randomState, structures, chunk)} of a 1.16 generator: its {@code fillFromNoise(level, structures, chunk)}. */
    public static CompletableFuture<ChunkAccess> fillFromNoise(Object generator, Blender blender, RandomState random, StructureManager structures,
            ChunkAccess chunk) {
        try {
            ((Fill) generator).fillFromNoise(levelOf(structures), structures, chunk);
        } catch (RuntimeException | LinkageError e) {
            failed(generator, "fillFromNoise", e);
        }
        return CompletableFuture.completedFuture(chunk);
    }

    /** {@code createBiomes(randomState, blender, structures, chunk)} of a 1.16 generator: its {@code createBiomes(biomeRegistry, chunk)}. */
    public static CompletableFuture<ChunkAccess> createBiomes(Object generator, RandomState random, Blender blender, StructureManager structures,
            ChunkAccess chunk) {
        try {
            Registry<Biome> biomes = structures == null ? net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer().registryAccess().lookupOrThrow(Registries.BIOME)
                    : structures.registryAccess().lookupOrThrow(Registries.BIOME);
            ((Biomes) generator).createBiomes(biomes, chunk);
        } catch (RuntimeException | LinkageError e) {
            failed(generator, "createBiomes", e);
        }
        return CompletableFuture.completedFuture(chunk);
    }

    /** {@code getBaseColumn(x, z, height, randomState)} of a 1.16 generator: its {@code getBaseColumn(x, z)} as a column. */
    public static NoiseColumn baseColumn(Object generator, int x, int z, LevelHeightAccessor height, RandomState random) {
        BlockGetter getter;
        try {
            getter = ((Column) generator).getBaseColumn(x, z);
        } catch (RuntimeException | LinkageError e) {
            failed(generator, "getBaseColumn", e);
            getter = null;
        }
        return column(getter, x, z, height);
    }

    /** A 1.16 block getter of one column as 1.21.1's column. */
    static NoiseColumn column(Object getter, int x, int z, LevelHeightAccessor height) {
        if (getter instanceof NoiseColumn column) return column;   // 1.16 new NoiseColumn(states) is 1.21.1's
        if (getter instanceof Generators1165.ColumnGetter wrapped) return wrapped.column();
        int minY = height == null ? 0 : height.getMinY();
        int size = height == null ? 256 : height.getHeight();
        BlockState[] states = new BlockState[size];
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int i = 0; i < size; i++) {
            BlockState s = null;
            if (getter instanceof BlockGetter g) {
                try {
                    s = g.getBlockState(pos.set(x, minY + i, z));
                } catch (RuntimeException e) {
                    s = null;
                }
            }
            states[i] = s == null ? Blocks.AIR.defaultBlockState() : s;
        }
        return new NoiseColumn(minY, states);
    }

    /** The generation region 1.21.1 passes to {@code applyBiomeDecoration} as a {@code WorldGenLevel} (1.16 typed it as the region). */
    public static WorldGenRegion region(WorldGenLevel level) {
        return level instanceof WorldGenRegion region ? region : null;
    }

    /** The world seed 1.16 passed to {@code createStructures}. */
    public static long seed(ChunkGeneratorStructureState state) {
        return state == null ? 0L : state.getLevelSeed();
    }

    /** The biome of a holder (1.16 {@code getMobsAt} took the biome). */
    public static Biome biome(Holder<Biome> holder) {
        return holder == null ? null : holder.value();
    }

    /** 1.16's spawn list as 1.18's weighted list. */
    public static WeightedRandomList<MobSpawnSettings.SpawnerData> spawners(List<MobSpawnSettings.SpawnerData> list) {
        return list == null ? WeightedRandomList.create() : WeightedRandomList.create(list);
    }

    /** The 1.21.1 arguments of the 1.16 carver step running on this thread, for its super call (1.16's took no region). */
    private record CarverStep(WorldGenRegion region, RandomState random, StructureManager structures) {}

    private static final ThreadLocal<CarverStep> CARVING = new ThreadLocal<>();

    /** {@code applyCarvers(region, seed, randomState, biomes, structures, chunk, step)} of a 1.16 generator: its {@code applyCarvers(seed, biomes, chunk, step)}. */
    public static void applyCarvers(Object generator, WorldGenRegion region, long seed, RandomState random, net.minecraft.world.level.biome.BiomeManager biomes,
            StructureManager structures, ChunkAccess chunk, legacyconnector.v1_21_1.net.minecraft.world.level.levelgen.Carving step) {
        CarverStep was = CARVING.get();
        CARVING.set(new CarverStep(region, random, structures));
        try {
            ((Carvers) generator).applyCarvers(seed, biomes, chunk, step);
        } catch (RuntimeException | LinkageError e) {
            failed(generator, "applyCarvers", e);
        } finally {
            if (was == null) CARVING.remove(); else CARVING.set(was);
        }
    }

    // --- calls of the 1.16 steps that reach Minecraft's own implementation (super calls, calls on another generator): rows in forward/1.16.5/mc-calls.tsv

    private static RandomState randomState(net.minecraft.world.level.chunk.ChunkGenerator generator) {
        return org.kylebeep.legacyconnector.v1_18_2.world.structure.Generators1182.randomState(generator);
    }

    // The 1.21.1 shapes of the steps, for super calls (superStep)
    /** Built on first use: a Minecraft class loaded by this helper's own initialiser could not be mixed into any more (HelperStaticInitTest). */
    private static final class Steps {
        static final java.lang.invoke.MethodType BUILD_SURFACE = java.lang.invoke.MethodType.methodType(void.class, WorldGenRegion.class,
                StructureManager.class, RandomState.class, ChunkAccess.class);
        static final java.lang.invoke.MethodType FILL_FROM_NOISE = java.lang.invoke.MethodType.methodType(CompletableFuture.class, Blender.class,
                RandomState.class, StructureManager.class, ChunkAccess.class);
        static final java.lang.invoke.MethodType APPLY_CARVERS = java.lang.invoke.MethodType.methodType(void.class, WorldGenRegion.class, long.class,
                RandomState.class, net.minecraft.world.level.biome.BiomeManager.class, StructureManager.class, ChunkAccess.class,
                legacyconnector.v1_21_1.net.minecraft.world.level.levelgen.Carving.class);
        static final java.lang.invoke.MethodType APPLY_BIOME_DECORATION = java.lang.invoke.MethodType.methodType(void.class, WorldGenLevel.class,
                ChunkAccess.class, StructureManager.class);
        static final java.lang.invoke.MethodType CREATE_BIOMES = java.lang.invoke.MethodType.methodType(CompletableFuture.class, RandomState.class,
                Blender.class, StructureManager.class, ChunkAccess.class);
        static final java.lang.invoke.MethodType CREATE_STRUCTURES = java.lang.invoke.MethodType.methodType(void.class,
                net.minecraft.core.RegistryAccess.class, ChunkGeneratorStructureState.class, StructureManager.class, ChunkAccess.class,
                net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager.class);
    }

    /** Per generator class and step: the implementation a 1.16 super call of the step reaches. */
    private static final java.util.Map<String, java.lang.invoke.MethodHandle> ABOVE = new ConcurrentHashMap<>();

    /**
     * A 1.16 {@code super.step(...)} in a mod's generator. The loader gave each mod class that declares the 1.16 step the 1.21.1-shaped method, which
     * runs the mod's 1.16 one; a virtual call of the 1.21.1 step from the super call would come back to the mod's override (on 1.16 it reached
     * Minecraft's). The step runs as the class above the highest mod class declaring it has it ({@code NoiseChunkGenerator}'s for a noise generator),
     * as a super call would; with no mod class declaring it, as a plain call.
     */
    private static Object superStep(net.minecraft.world.level.chunk.ChunkGenerator generator, String name, java.lang.invoke.MethodType type, Object... args) {
        java.lang.invoke.MethodHandle h = ABOVE.computeIfAbsent(generator.getClass().getName() + "." + name + type.toMethodDescriptorString(),
                k -> above(generator.getClass(), name, type));
        Object[] all = new Object[args.length + 1];
        all[0] = generator;
        System.arraycopy(args, 0, all, 1, args.length);
        try {
            return h.invokeWithArguments(all);
        } catch (RuntimeException | Error e) {
            throw e;
        } catch (Throwable t) {
            throw new IllegalStateException(t);
        }
    }

    private static java.lang.invoke.MethodHandle above(Class<?> generatorClass, String name, java.lang.invoke.MethodType type) {
        Class<?> top = topmost(generatorClass, name, type);
        try {
            if (top == null) {
                return java.lang.invoke.MethodHandles.publicLookup().findVirtual(net.minecraft.world.level.chunk.ChunkGenerator.class, name, type);
            }
            java.lang.invoke.MethodHandles.Lookup lookup = java.lang.invoke.MethodHandles.privateLookupIn(top, java.lang.invoke.MethodHandles.lookup());
            return lookup.findSpecial(top.getSuperclass(), name, type, top);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Legacy Connector: no " + name + " above the 1.16 generator class " + generatorClass.getName(), e);
        }
    }

    /** Minecraft's and NeoForge's own classes end the walk: the mod's classes are below them. */
    private static boolean host(Class<?> c) {
        String n = c.getName();
        return n.startsWith("net.minecraft.") || n.startsWith("net.neoforged.") || n.startsWith("java.");
    }

    /** 1.16 {@code generator.buildSurfaceAndBedrock(region, chunk)}. */
    public static void buildSurfaceAndBedrock(net.minecraft.world.level.chunk.ChunkGenerator generator, WorldGenRegion region, ChunkAccess chunk) {
        generator.buildSurface(region, region.getLevel().structureManager().forWorldGenRegion(region), randomState(generator), chunk);
    }

    /** 1.16 {@code super.buildSurfaceAndBedrock(region, chunk)} ({@link #superStep}). */
    public static void superBuildSurfaceAndBedrock(net.minecraft.world.level.chunk.ChunkGenerator generator, WorldGenRegion region, ChunkAccess chunk) {
        superStep(generator, "buildSurface", Steps.BUILD_SURFACE, region, region.getLevel().structureManager().forWorldGenRegion(region), randomState(generator), chunk);
    }

    /** 1.16 {@code generator.fillFromNoise(level, structures, chunk)}: the chunk filled when it returns, as 1.16's. */
    public static void fillFromNoise(net.minecraft.world.level.chunk.ChunkGenerator generator, LevelAccessor level, StructureManager structures, ChunkAccess chunk) {
        Blender blender = level instanceof WorldGenRegion region ? Blender.of(region) : Blender.empty();
        generator.fillFromNoise(blender, randomState(generator), structures, chunk).join();
    }

    /** 1.16 {@code super.fillFromNoise(level, structures, chunk)} ({@link #superStep}): the chunk filled when it returns. */
    public static void superFillFromNoise(net.minecraft.world.level.chunk.ChunkGenerator generator, LevelAccessor level, StructureManager structures, ChunkAccess chunk) {
        Blender blender = level instanceof WorldGenRegion region ? Blender.of(region) : Blender.empty();
        ((CompletableFuture<?>) superStep(generator, "fillFromNoise", Steps.FILL_FROM_NOISE, blender, randomState(generator), structures, chunk)).join();
    }

    /** 1.17 {@code super.fillFromNoise(executor, structures, chunk)} ({@link #superStep}). */
    @SuppressWarnings("unchecked")
    public static CompletableFuture<ChunkAccess> superFill(net.minecraft.world.level.chunk.ChunkGenerator generator, java.util.concurrent.Executor executor,
            StructureManager structures, ChunkAccess chunk) {
        return (CompletableFuture<ChunkAccess>) superStep(generator, "fillFromNoise", Steps.FILL_FROM_NOISE, Blender.empty(), randomState(generator),
                structures, chunk);
    }

    /** 1.16 {@code generator.applyCarvers(seed, biomes, chunk, step)}: with the region of the carver step that runs it (none outside a step: nothing). */
    public static void applyCarvers(net.minecraft.world.level.chunk.ChunkGenerator generator, long seed, net.minecraft.world.level.biome.BiomeManager biomes,
            ChunkAccess chunk, legacyconnector.v1_21_1.net.minecraft.world.level.levelgen.Carving step) {
        CarverStep c = CARVING.get();
        if (c == null) {
            if (FAILED.add("carvers-outside-step")) LOG.warn("A 1.16 mod carves a chunk outside the carver step; 1.21.1's carvers need the generation region, so nothing is carved");
            return;
        }
        generator.applyCarvers(c.region(), seed, c.random() == null ? randomState(generator) : c.random(), biomes, c.structures(), chunk, step);
    }

    /** 1.16 {@code super.applyCarvers(seed, biomes, chunk, step)} ({@link #superStep}). */
    public static void superApplyCarvers(net.minecraft.world.level.chunk.ChunkGenerator generator, long seed, net.minecraft.world.level.biome.BiomeManager biomes,
            ChunkAccess chunk, legacyconnector.v1_21_1.net.minecraft.world.level.levelgen.Carving step) {
        CarverStep c = CARVING.get();
        if (c == null) {
            if (FAILED.add("carvers-outside-step")) LOG.warn("A 1.16 mod carves a chunk outside the carver step; 1.21.1's carvers need the generation region, so nothing is carved");
            return;
        }
        RandomState random = c.random() == null ? randomState(generator) : c.random();
        // directly above the mod's generator is 1.21.1's abstract method; 1.16's had the carving in it
        if (!carversAbove(generator.getClass())) carvers(generator, c.region(), seed, random, biomes, c.structures(), chunk, step);
        else superStep(generator, "applyCarvers", Steps.APPLY_CARVERS, c.region(), seed, random, biomes, c.structures(), chunk, step);
    }

    /** Whether a class between the topmost one of the mod that carves (see {@link #above}) and ChunkGenerator has a carving step. */
    static boolean carversAbove(Class<?> generatorClass) {
        Class<?> top = topmost(generatorClass, "applyCarvers", Steps.APPLY_CARVERS);
        for (Class<?> c = top == null ? generatorClass : top.getSuperclass(); c != null && c != net.minecraft.world.level.chunk.ChunkGenerator.class; c = c.getSuperclass()) {
            for (var m : org.kylebeep.legacyconnector.util.OwnMethods.of(c)) {
                if (m.name().equals("applyCarvers") && m.desc().equals(Steps.APPLY_CARVERS.toMethodDescriptorString())) return !m.isAbstract();
            }
        }
        return false;
    }

    private static Class<?> topmost(Class<?> generatorClass, String name, java.lang.invoke.MethodType type) {
        Class<?> top = null;
        for (Class<?> c = generatorClass; c != null && !host(c); c = c.getSuperclass()) {
            if (org.kylebeep.legacyconnector.util.OwnMethods.resolved(c, name, type) != null) top = c;
        }
        return top;
    }

    /** 1.16 {@code generator.applyBiomeDecoration(region, structures)}: the region's centre chunk, as 1.16 decorated. */
    public static void applyBiomeDecoration(net.minecraft.world.level.chunk.ChunkGenerator generator, WorldGenRegion region, StructureManager structures) {
        net.minecraft.world.level.ChunkPos centre = region.getCenter();
        generator.applyBiomeDecoration(region, region.getChunk(centre.x, centre.z), structures);
    }

    /** 1.16 {@code super.applyBiomeDecoration(region, structures)} ({@link #superStep}). */
    public static void superApplyBiomeDecoration(net.minecraft.world.level.chunk.ChunkGenerator generator, WorldGenRegion region, StructureManager structures) {
        net.minecraft.world.level.ChunkPos centre = region.getCenter();
        superStep(generator, "applyBiomeDecoration", Steps.APPLY_BIOME_DECORATION, region, region.getChunk(centre.x, centre.z), structures);
    }

    /** 1.16 {@code generator.createBiomes(biomeRegistry, chunk)}. */
    public static void createBiomes(net.minecraft.world.level.chunk.ChunkGenerator generator, Registry<Biome> biomes, ChunkAccess chunk) {
        generator.createBiomes(randomState(generator), Blender.empty(), null, chunk).join();
    }

    /** 1.16 {@code super.createBiomes(biomeRegistry, chunk)} ({@link #superStep}). */
    public static void superCreateBiomes(net.minecraft.world.level.chunk.ChunkGenerator generator, Registry<Biome> biomes, ChunkAccess chunk) {
        ((CompletableFuture<?>) superStep(generator, "createBiomes", Steps.CREATE_BIOMES, randomState(generator), Blender.empty(), null, chunk)).join();
    }

    /** 1.16 {@code generator.createStructures(registries, structures, chunk, templates, seed)}: the level's structure state (it holds the seed). */
    public static void createStructures(net.minecraft.world.level.chunk.ChunkGenerator generator, net.minecraft.core.RegistryAccess registries,
            StructureManager structures, ChunkAccess chunk, net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager templates, long seed) {
        LevelAccessor level = levelOf(structures);
        net.minecraft.server.level.ServerLevel server = level instanceof net.minecraft.server.level.ServerLevel s ? s
                : level instanceof WorldGenRegion r ? r.getLevel() : null;
        if (server == null) return;
        generator.createStructures(registries, server.getChunkSource().getGeneratorState(), structures, chunk, templates);
    }

    /** 1.16 {@code super.createStructures(registries, structures, chunk, templates, seed)} ({@link #superStep}). */
    public static void superCreateStructures(net.minecraft.world.level.chunk.ChunkGenerator generator, net.minecraft.core.RegistryAccess registries,
            StructureManager structures, ChunkAccess chunk, net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager templates, long seed) {
        LevelAccessor level = levelOf(structures);
        net.minecraft.server.level.ServerLevel server = level instanceof net.minecraft.server.level.ServerLevel s ? s
                : level instanceof WorldGenRegion r ? r.getLevel() : null;
        if (server == null) return;
        superStep(generator, "createStructures", Steps.CREATE_STRUCTURES, registries, server.getChunkSource().getGeneratorState(), structures, chunk, templates);
    }

    /**
     * {@code applyCarvers} of a 1.16 generator that never wrote one: 1.16's base generator had a concrete carving step, 1.21.1's is abstract. As 1.16's:
     * for each chunk within 8, the carvers the biome at its corner lists for the step, each seeded with {@code setLargeFeatureSeed(seed + index, x, z)},
     * carve where they start. 1.21.1's carvers take a noise generator's context; this one is a stand-in over the generator's own height and sea
     * level ({@link #carvingGenerator}), with no aquifer (a carved cell becomes air, below a carver's lava level lava, as 1.16 carved) and 1.16's surface
     * repair: dirt a cave opens under the surface takes the biome's 1.16 top material ({@link CarvingContext1165}). A dimension whose biomes list no
     * carver carves nothing, as in 1.16.
     */
    public static void defaultCarvers(Object generator, WorldGenRegion region, long seed, RandomState random, net.minecraft.world.level.biome.BiomeManager biomes,
            StructureManager structures, ChunkAccess chunk, legacyconnector.v1_21_1.net.minecraft.world.level.levelgen.Carving step) {
        if (generator instanceof org.kylebeep.legacyconnector.v1_15_2.world.LegacyChunkGenerator1152 g) g.carve(region, random, biomes, structures, chunk, step);
        else carvers(generator, region, seed, random, biomes, structures, chunk, step);
    }

    /** The carving itself (a 1.15 generator's own step comes first, then its super call here). */
    public static void carvers(Object generator, WorldGenRegion region, long seed, RandomState random, net.minecraft.world.level.biome.BiomeManager biomes,
            StructureManager structures, ChunkAccess chunk, legacyconnector.v1_21_1.net.minecraft.world.level.levelgen.Carving step) {
        carve(generator, region::getChunk, region.registryAccess(), seed, random, biomes, chunk, step);
    }

    /** The chunks around the carved one (a generation region's). */
    @FunctionalInterface
    interface Chunks {
        ChunkAccess get(int x, int z);
    }

    /** {@link #defaultCarvers}, with the region's chunks and registries passed in. */
    static void carve(Object generator, Chunks chunks, net.minecraft.core.RegistryAccess registries, long seed, RandomState random,
            net.minecraft.world.level.biome.BiomeManager biomes, ChunkAccess chunk, legacyconnector.v1_21_1.net.minecraft.world.level.levelgen.Carving step) {
        if (!(generator instanceof net.minecraft.world.level.chunk.ChunkGenerator g) || !(chunk instanceof net.minecraft.world.level.chunk.ProtoChunk proto)) return;
        try {
            net.minecraft.world.level.biome.BiomeSource source = g.getBiomeSource();
            net.minecraft.world.level.biome.BiomeManager biomeManager = biomes.withDifferentSource((x, y, z) -> source.getNoiseBiome(x, y, z, random.sampler()));
            net.minecraft.world.level.levelgen.WorldgenRandom rand = new net.minecraft.world.level.levelgen.WorldgenRandom(
                    new net.minecraft.world.level.levelgen.LegacyRandomSource(0L));
            net.minecraft.world.level.ChunkPos pos = chunk.getPos();
            CarvingContext1165 context = null;
            net.minecraft.world.level.levelgen.Aquifer aquifer = null;
            net.minecraft.world.level.chunk.CarvingMask mask = null;
            for (int dx = -8; dx <= 8; dx++) {
                for (int dz = -8; dz <= 8; dz++) {
                    net.minecraft.world.level.ChunkPos at = new net.minecraft.world.level.ChunkPos(pos.x + dx, pos.z + dz);
                    ChunkAccess other = chunks.get(at.x, at.z);
                    net.minecraft.world.level.biome.BiomeGenerationSettings settings = other.carverBiome(() -> g.getBiomeGenerationSettings(
                            source.getNoiseBiome(net.minecraft.core.QuartPos.fromBlock(at.getMinBlockX()), 0,
                                    net.minecraft.core.QuartPos.fromBlock(at.getMinBlockZ()), random.sampler())));
                    int index = 0;
                    for (net.minecraft.core.Holder<net.minecraft.world.level.levelgen.carver.ConfiguredWorldCarver<?>> carver : settings.getCarvers(step)) {
                        rand.setLargeFeatureSeed(seed + index, at.x, at.z);
                        if (carver.value().isStartChunk(rand)) {
                            if (context == null) {
                                context = new CarvingContext1165(carvingGenerator(g, chunk), registries, chunk.getHeightAccessorForGeneration(), random);
                                aquifer = net.minecraft.world.level.levelgen.Aquifer.createDisabled((x, y, z) -> CarvedAir.CARVED_AIR);
                                mask = proto.getOrCreateCarvingMask(step);
                            }
                            carver.value().carve(context, chunk, biomeManager::getBiome, rand, aquifer, at, mask);
                        }
                        index++;
                    }
                }
            }
        } catch (RuntimeException | LinkageError e) {
            failed(generator, "applyCarvers", e);
        }
    }

    /** Built on first use: a Minecraft class loaded by this helper's own initialiser could not be mixed into any more (HelperStaticInitTest). */
    private static final class CarvedAir {
        /** No fluid at any height: a carved cell becomes air (lava comes from the carver's own lava level). */
        static final net.minecraft.world.level.levelgen.Aquifer.FluidStatus CARVED_AIR = new net.minecraft.world.level.levelgen.Aquifer.FluidStatus(
                Integer.MIN_VALUE, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
    }

    /** The stand-in noise generator each 1.16 generator carves with (its biome source, height and sea level), made once per generator. */
    private static final java.util.Map<Object, net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator> CARVING_GENERATORS = new com.google.common.collect.MapMaker().weakKeys().makeMap();

    /**
     * A noise generator for 1.21.1's carving context: the generator's biome source and sea level, and its height (1.16's 0 to 256 unless it says
     * otherwise) within the level's. Its router is the empty one; the carvers only read the heights, the context's registries and the biomes.
     */
    static net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator carvingGenerator(net.minecraft.world.level.chunk.ChunkGenerator g,
            net.minecraft.world.level.LevelHeightAccessor level) {
        return CARVING_GENERATORS.computeIfAbsent(g, k -> {
            int minY = Math.max(level.getMinY(), Math.floorDiv(g.getMinY(), 16) * 16);
            int top = Math.min((level.getMaxY() + 1), minY + Math.max(16, g.getGenDepth()));
            int height = Math.max(16, Math.floorDiv(top - minY, 16) * 16);
            net.minecraft.world.level.levelgen.NoiseGeneratorSettings dummy = net.minecraft.world.level.levelgen.NoiseGeneratorSettings.dummy();
            net.minecraft.world.level.levelgen.NoiseGeneratorSettings settings = new net.minecraft.world.level.levelgen.NoiseGeneratorSettings(
                    net.minecraft.world.level.levelgen.NoiseSettings.create(minY, height, 1, 2), dummy.defaultBlock(), dummy.defaultFluid(),
                    dummy.noiseRouter(), dummy.surfaceRule(), java.util.List.of(), g.getSeaLevel(), true, false, false, false);
            return new net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator(g.getBiomeSource(), net.minecraft.core.Holder.direct(settings));
        });
    }

    /**
     * The carving context of a 1.16 generator. 1.16's carvers put the biome's top material (its surface builder's) on dirt that a cave opened below
     * the surface; 1.21.1 asks the noise generator's surface rules for it, which a 1.16 generator does not have.
     */
    static final class CarvingContext1165 extends net.minecraft.world.level.levelgen.carver.CarvingContext {
        CarvingContext1165(net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator generator, net.minecraft.core.RegistryAccess registries,
                net.minecraft.world.level.LevelHeightAccessor level, RandomState random) {
            super(generator, registries, level, null, random, generator.generatorSettings().value().surfaceRule());
        }

        @Override
        public java.util.Optional<net.minecraft.world.level.block.state.BlockState> topMaterial(
                java.util.function.Function<net.minecraft.core.BlockPos, net.minecraft.core.Holder<Biome>> biomes, ChunkAccess chunk,
                net.minecraft.core.BlockPos pos, boolean hasFluid) {
            org.kylebeep.legacyconnector.v1_16_5.migrate.ConfiguredSurfaceBuilder1165 surface = BiomeTerrain1165.surfaceOf(biomes.apply(pos).value());
            org.kylebeep.legacyconnector.v1_16_5.migrate.SurfaceBuilderConfiguration1165 config = surface == null ? null : surface.config();
            return config == null ? java.util.Optional.empty() : java.util.Optional.ofNullable(config.getTopMaterial());
        }
    }

    /** {@code getMinY()} of a 1.16 generator: 1.16 worlds started at y 0. */
    public static int getMinY(Object generator) {
        return 0;
    }

    /** {@code spawnOriginalMobs(region)} of a 1.16 generator that never wrote one: 1.16's base generator spawned nothing. */
    public static void spawnOriginalMobs(Object generator, WorldGenRegion region) {
        if (generator instanceof org.kylebeep.legacyconnector.v1_15_2.world.LegacyChunkGenerator1152 g) g.baseSpawnOriginalMobs(region);
    }

    /** {@code getGenDepth()} of a 1.16 generator that never wrote one: 1.16's base generator answered 256. */
    public static int getGenDepth(Object generator) {
        return generator instanceof org.kylebeep.legacyconnector.v1_15_2.world.LegacyChunkGenerator1152 g ? g.baseGenDepth() : 256;
    }

    /** {@code getSeaLevel()} of a 1.16 generator that never wrote one: 1.16's base generator answered 63. */
    public static int getSeaLevel(Object generator) {
        return generator instanceof org.kylebeep.legacyconnector.v1_15_2.world.LegacyChunkGenerator1152 g ? g.baseSeaLevel() : 63;
    }

    /** {@code addDebugScreenInfo(lines, randomState, pos)} of a 1.16 generator: nothing (1.16 showed nothing from the generator). */
    public static void addDebugScreenInfo(Object generator, List<String> lines, RandomState random, BlockPos pos) {
    }
}
