package org.kylebeep.legacyconnector.v1_20_1.migrate;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;

/**
 * {@code FeatureUtils.createKey(String)}, {@code PlacementUtils.createKey(String)} and {@code Pools.createKey(String)}: 1.20.1 parsed the name as an id,
 * so a mod passed {@code "mymod:ore/gem"}; 1.21.1 puts the whole name under the {@code minecraft} namespace, and a name with a namespace is no valid path
 * (mc-calls.tsv). These parse it as 1.20.1 did; a plain name stays in {@code minecraft}.
 */
public final class WorldgenKeys1201 {
    private WorldgenKeys1201() {}

    public static ResourceKey<ConfiguredFeature<?, ?>> configuredFeature(String name) {
        return ResourceKey.create(Registries.CONFIGURED_FEATURE, Identifier.parse(name));
    }

    public static ResourceKey<PlacedFeature> placedFeature(String name) {
        return ResourceKey.create(Registries.PLACED_FEATURE, Identifier.parse(name));
    }

    public static ResourceKey<StructureTemplatePool> templatePool(String name) {
        return ResourceKey.create(Registries.TEMPLATE_POOL, Identifier.parse(name));
    }
}
