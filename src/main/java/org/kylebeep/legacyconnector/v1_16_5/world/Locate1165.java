package org.kylebeep.legacyconnector.v1_16_5.world;

import com.mojang.datafixers.util.Pair;
import java.lang.invoke.MethodHandle;
import java.lang.reflect.Modifier;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.Structure;
import org.kylebeep.legacyconnector.util.OwnMethods;
import org.kylebeep.legacyconnector.v1_17_1.world.structure.StructureFeature1171;
import org.kylebeep.legacyconnector.v1_17_1.world.structure.VanillaStructureFeature1171;
import org.slf4j.LoggerFactory;

/**
 * A 1.16 chunk generator's own structure search. 1.16's {@code /locate}, explorer maps and eyes of ender asked the generator
 * ({@code findNearestMapFeature(level, feature, pos, radius, skipKnown)}), so a generator with its own layout (its own stronghold rings, structures it
 * places itself) answered with that; 1.21.1 asks {@code findNearestMapStructure(level, structures, pos, radius, skipKnown)}. For a generator whose
 * class declares the 1.16 method, the structures asked for are grouped by their 1.16 feature (a mod structure's own type, or the vanilla constant
 * that stands for it), the method is asked once per feature, and the nearest answer wins. While the mod's method runs, a search it starts itself
 * (its super call, or the level's search) is the game's own, as 1.16's super method was.
 */
public final class Locate1165 {
    private static final ThreadLocal<Boolean> IN_OVERRIDE = ThreadLocal.withInitial(() -> false);
    private static final Set<Class<?>> FAILED = ConcurrentHashMap.newKeySet();
    private static final ClassValue<Optional<MethodHandle>> OWN = new ClassValue<>() {
        @Override
        protected Optional<MethodHandle> computeValue(Class<?> type) {
            return Optional.ofNullable(own(type, "findNearestMapFeature", 5, BlockPos.class));
        }
    };

    private Locate1165() {
    }

    /**
     * The generator's own answer, or null when the game's search runs: the generator declares no 1.16 search, a search of its own is running on this
     * thread, or no structure asked for has a 1.16 feature. A present but empty result: the generator found none.
     */
    public static Optional<Pair<BlockPos, Holder<Structure>>> findNearest(ChunkGenerator generator, ServerLevel level, HolderSet<Structure> structures,
            BlockPos pos, int radius, boolean skipKnown) {
        if (IN_OVERRIDE.get() || generator == null) return null;
        MethodHandle own = OWN.get(generator.getClass()).orElse(null);
        if (own == null) return null;
        Map<StructureFeature1171<?>, Holder<Structure>> features = new LinkedHashMap<>();
        for (Holder<Structure> structure : structures) {
            StructureFeature1171<?> feature = featureOf(structure);
            if (feature != null) features.putIfAbsent(feature, structure);
        }
        if (features.isEmpty()) return null;
        Pair<BlockPos, Holder<Structure>> nearest = null;
        IN_OVERRIDE.set(true);
        try {
            for (Map.Entry<StructureFeature1171<?>, Holder<Structure>> e : features.entrySet()) {
                BlockPos found = (BlockPos) OwnMethods.invoke(own, generator, level, e.getKey(), pos, radius, skipKnown);
                if (found != null && (nearest == null || found.distSqr(pos) < nearest.getFirst().distSqr(pos))) nearest = Pair.of(found, e.getValue());
            }
        } catch (RuntimeException | LinkageError e) {
            if (FAILED.add(generator.getClass()))
                LoggerFactory.getLogger("LegacyConnector/1.16.5").warn("Legacy Connector: {}.findNearestMapFeature failed; the game's structure search answers",
                        generator.getClass().getName(), e);
            return null;
        } finally {
            IN_OVERRIDE.set(false);
        }
        return Optional.ofNullable(nearest);
    }

    /** The 1.16 feature of a structure: a mod structure's own type, else the vanilla constant whose structures include it. */
    static StructureFeature1171<?> featureOf(Holder<Structure> structure) {
        if (structure.value().type() instanceof StructureFeature1171<?> own) return own;
        for (VanillaStructureFeature1171 vanilla : VANILLA_VIEWS.get()) {
            if (vanilla.matches(structure)) return vanilla;
        }
        return null;
    }

    /** The vanilla constants of {@code StructureFeature} ({@code STRONGHOLD}, {@code VILLAGE}, ...), the views of the game's structures. */
    private static final com.google.common.base.Supplier<java.util.List<VanillaStructureFeature1171>> VANILLA_VIEWS = com.google.common.base.Suppliers.memoize(() -> {
        java.util.List<VanillaStructureFeature1171> views = new java.util.ArrayList<>();
        for (java.lang.reflect.Field f : StructureFeature1171.class.getFields()) {
            if (!Modifier.isStatic(f.getModifiers())) continue;
            try {
                if (f.get(null) instanceof VanillaStructureFeature1171 vanilla && vanilla.isVanillaView()) views.add(vanilla);
            } catch (ReflectiveOperationException | RuntimeException ignored) {
                // not a constant of this kind
            }
        }
        return java.util.List.copyOf(views);
    });

    /** A method {@code name} with {@code params} parameters returning {@code result}, declared by a class below {@code ChunkGenerator}, or null. */
    static MethodHandle own(Class<?> type, String name, int params, Class<?> result) {
        for (Class<?> c = type; c != null && c != ChunkGenerator.class && c != Object.class; c = c.getSuperclass()) {
            MethodHandle m = OwnMethods.own(c, s -> s.name().equals(name) && s.count() == params && !s.isBridge() && s.returns(result));
            if (m != null) return m;
        }
        return null;
    }

    /**
     * 1.16's {@code generator.hasStronghold(chunk)} of a generator whose class declares it (its own stronghold layout), or null for the game's rings.
     */
    public static Boolean ownHasStronghold(ChunkGenerator generator, net.minecraft.world.level.ChunkPos chunk) {
        MethodHandle own = generator == null ? null : HAS_STRONGHOLD.get(generator.getClass()).orElse(null);
        if (own == null) return null;
        try {
            return (Boolean) OwnMethods.invoke(own, generator, chunk);
        } catch (RuntimeException | LinkageError e) {
            if (FAILED.add(generator.getClass()))
                LoggerFactory.getLogger("LegacyConnector/1.16.5").warn("Legacy Connector: {}.hasStronghold failed; the game's stronghold rings answer",
                        generator.getClass().getName(), e);
            return null;
        }
    }

    /**
     * Whether the game's strongholds start in a chunk, for a generator whose class declares 1.16's {@code hasStronghold}: its own answer when the
     * placement asked about is the game's stronghold set's, else null (the placement decides).
     */
    public static Boolean ownStrongholdStart(ChunkGenerator generator, net.minecraft.world.level.levelgen.structure.placement.StructurePlacement placement,
            int chunkX, int chunkZ) {
        if (generator == null || !(placement instanceof net.minecraft.world.level.levelgen.structure.placement.ConcentricRingsStructurePlacement)
                || HAS_STRONGHOLD.get(generator.getClass()).isEmpty() || !isGameStrongholds(placement)) return null;
        return ownHasStronghold(generator, new net.minecraft.world.level.ChunkPos(chunkX, chunkZ));
    }

    private static boolean isGameStrongholds(net.minecraft.world.level.levelgen.structure.placement.StructurePlacement placement) {
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server == null) return false;
        return server.registryAccess().lookup(net.minecraft.core.registries.Registries.STRUCTURE_SET)
                .flatMap(r -> r.getOptional(net.minecraft.world.level.levelgen.structure.BuiltinStructureSets.STRONGHOLDS))
                .map(set -> set.placement() == placement).orElse(false);
    }

    private static final ClassValue<Optional<MethodHandle>> HAS_STRONGHOLD = new ClassValue<>() {
        @Override
        protected Optional<MethodHandle> computeValue(Class<?> type) {
            MethodHandle m = own(type, "hasStronghold", 1, boolean.class);
            return Optional.ofNullable(m != null && m.type().parameterType(1) == net.minecraft.world.level.ChunkPos.class ? m : null);
        }
    };
}
