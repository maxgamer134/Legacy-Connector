package org.kylebeep.legacyconnector.v1_17_1.migrate;

import java.util.Random;
import javax.annotation.Nullable;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;

/**
 * Saplings of 1.15 to 1.17: a grower answers the configured feature itself, where 1.18 answers a holder and 1.20.1 a key. The mod's growers are marked with
 * {@link Grower} / {@link MegaGrower} (forward/1.17.1/mc-bridges.tsv) and {@code LegacyTreeGrower} asks them.
 */
public final class Trees1171 {
    private Trees1171() {}

    /** A mod's {@code AbstractTreeGrower}. */
    public interface Grower {
        ConfiguredFeature<?, ?> getConfiguredFeature(Random random, boolean hasFlowers);
    }

    /** A mod's {@code AbstractMegaTreeGrower}: the tree of four saplings. */
    public interface MegaGrower {
        ConfiguredFeature<?, ?> getConfiguredMegaFeature(Random random);
    }

    /** The feature as other mods see it when it grows: the registered one, else (most mods registered none) the object itself. Null: no tree. */
    @Nullable
    public static Holder<ConfiguredFeature<?, ?>> holder(ServerLevel level, @Nullable ConfiguredFeature<?, ?> feature) {
        return feature == null ? null : level.registryAccess().lookupOrThrow(Registries.CONFIGURED_FEATURE).wrapAsHolder(feature);
    }

    /** The feature of a key, or null. */
    @Nullable
    public static Holder<ConfiguredFeature<?, ?>> holder(ServerLevel level, @Nullable ResourceKey<ConfiguredFeature<?, ?>> key) {
        return key == null ? null : level.registryAccess().lookupOrThrow(Registries.CONFIGURED_FEATURE).get(key).orElse(null);
    }
}
