package org.kylebeep.legacyconnector.core.worldgen;

import com.mojang.serialization.Codec;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import org.slf4j.LoggerFactory;

/**
 * Feature listed in every generated legacy biome (vegetal decoration step): lets the legacy family apply the legacy
 * biome's surface blocks and run its own decorator for the chunk. A second one ({@code legacy_vanilla_biome}) is added to the vanilla biomes a mod put
 * its own biome in the place of; a feature of its own, since a chunk can hold both kinds.
 */
public class LegacyBiomeFeature extends Feature<NoneFeatureConfiguration> {
    public interface Hook {
        boolean decorate(FeaturePlaceContext<NoneFeatureConfiguration> ctx);
    }

    private static final List<Hook> HOOKS = new CopyOnWriteArrayList<>();
    private static final List<Hook> VANILLA_HOOKS = new CopyOnWriteArrayList<>();
    private static final ThreadLocal<Boolean> RUNNING = new ThreadLocal<>();
    private static final ThreadLocal<VanillaPass> VANILLA = new ThreadLocal<>();

    /** The decoration of a vanilla biome a mod replaced: {@code made} once the game's own part of it, which the modern biome makes, was asked for. */
    public static final class VanillaPass {
        public boolean made;
    }

    /** Parts of the names of vanilla plant features that stand for what the old biome decorator grows by itself. */
    private static final List<String> DECORATOR_PLANTS = List.of("tree", "grass", "bamboo", "vines", "flower", "mushroom", "sugar_cane", "pumpkin", "cactus",
            "dead_bush", "waterlily");

    /** Whether the legacy decorator makes what this vanilla feature stands for, so a mod's biome must not list it too. */
    public static boolean decoratorMakes(String feature) {
        return DECORATOR_PLANTS.stream().anyMatch(feature::contains);
    }

    private final boolean vanilla;

    public LegacyBiomeFeature(Codec<NoneFeatureConfiguration> codec) {
        this(codec, false);
    }

    public LegacyBiomeFeature(Codec<NoneFeatureConfiguration> codec, boolean vanilla) {
        super(codec);
        this.vanilla = vanilla;
    }

    /** The replaced vanilla biome's decoration this thread is in, or null. */
    public static VanillaPass vanillaPass() {
        return VANILLA.get();
    }

    /** Runs the decoration of a vanilla biome a mod replaced. */
    public static <T> T decoratingVanilla(java.util.function.Supplier<T> work) {
        VanillaPass before = VANILLA.get();
        VANILLA.set(new VanillaPass());
        try {
            return decorating(work);
        } finally {
            if (before == null) VANILLA.remove();
            else VANILLA.set(before);
        }
    }

    /** A hook of the vanilla biomes mods replaced. */
    public static void addVanillaHook(Hook hook) {
        VANILLA_HOOKS.add(hook);
    }

    /**
     * Whether this thread decorates a chunk for this feature. The biomes that list it also list the ores and springs of the vanilla biome they stand
     * for, so a legacy decorator that runs here must not make those a second time.
     */
    public static boolean running() {
        return RUNNING.get() != null;
    }

    /** Runs a decoration as this feature does. */
    public static <T> T decorating(java.util.function.Supplier<T> work) {
        Boolean before = RUNNING.get();
        RUNNING.set(Boolean.TRUE);
        try {
            return work.get();
        } finally {
            if (before == null) RUNNING.remove();
        }
    }

    public static void addHook(Hook hook) {
        HOOKS.add(hook);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
        if (RegionChunks.populatedBefore(ctx.level())) return false; // the old game's biome decorated it
        org.kylebeep.legacyconnector.core.ServerWork.enter(); // server work on a generation worker (see ServerWork)
        try {
            org.kylebeep.legacyconnector.core.SafeLog.repair(); // a thread whose log4j state broke (see SafeLog)
            boolean any = false;
            for (Hook h : vanilla ? VANILLA_HOOKS : HOOKS) {
                try {
                    any |= vanilla ? decoratingVanilla(() -> h.decorate(ctx)) : decorating(() -> h.decorate(ctx));
                } catch (RuntimeException | LinkageError e) {
                    GenerationFailures.report(LoggerFactory.getLogger("LegacyConnector/WorldGen"), "biome decoration", null, ctx.origin().toShortString(), e);
                }
            }
            return any;
        } finally {
            org.kylebeep.legacyconnector.core.ServerWork.exit();
        }
    }
}
