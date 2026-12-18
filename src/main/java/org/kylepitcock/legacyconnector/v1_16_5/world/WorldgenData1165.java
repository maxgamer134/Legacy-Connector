package org.kylepitcock.legacyconnector.v1_16_5.world;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.levelgen.feature.configurations.TreeConfiguration;
import net.minecraft.world.level.levelgen.feature.treedecorators.TreeDecorator;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorList;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 1.16's world generation data classes as values (stage A1 rows, "world generation data round 3"): {@code ProcessorLists.X} and the village pools'
 * {@code START} were registered objects in 1.16 and are keys of data-driven registries in 1.21.1; the game's own entries are read from its built-in
 * registry set. Also the tree configuration members 1.17/1.18 dropped.
 */
public final class WorldgenData1165 {
    private WorldgenData1165() {}

    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/1.16.5");
    private static volatile HolderLookup.Provider vanilla;
    private static final Map<String, StructureProcessorList> PROCESSORS = new ConcurrentHashMap<>();

    static HolderLookup.Provider vanilla() {
        HolderLookup.Provider v = vanilla;
        if (v == null) {
            synchronized (WorldgenData1165.class) {
                if (vanilla == null) vanilla = VanillaRegistries.createLookup();
                v = vanilla;
            }
        }
        return v;
    }

    /** 1.16's {@code ProcessorLists.X} by field name: the game's processor list of that name ({@code EMPTY}: an empty list, 1.21 has no entry). */
    public static StructureProcessorList processorList(String field) {
        return PROCESSORS.computeIfAbsent(field, f -> {
            if (f.equals("EMPTY")) return new StructureProcessorList(List.of());
            ResourceLocation id = ResourceLocation.withDefaultNamespace(f.toLowerCase(java.util.Locale.ROOT));
            try {
                return vanilla().lookupOrThrow(Registries.PROCESSOR_LIST).getOrThrow(ResourceKey.create(Registries.PROCESSOR_LIST, id)).value();
            } catch (RuntimeException e) {
                LOG.warn("1.16 ProcessorLists.{} has no 1.21.1 processor list {}; an empty list stands in", f, id);
                return new StructureProcessorList(List.of());
            }
        });
    }

    /** 1.16's {@code <Village>Pools.START} by owner: the game's start pool of that village. */
    public static StructureTemplatePool villageStart(String village) {
        ResourceLocation id = ResourceLocation.withDefaultNamespace("village/" + village + "/town_centers");
        return vanilla().lookupOrThrow(Registries.TEMPLATE_POOL).getOrThrow(ResourceKey.create(Registries.TEMPLATE_POOL, id)).value();
    }

    public static StructureTemplatePool plainsStart() {
        return villageStart("plains");
    }

    public static StructureTemplatePool desertStart() {
        return villageStart("desert");
    }

    public static StructureTemplatePool savannaStart() {
        return villageStart("savanna");
    }

    public static StructureTemplatePool snowyStart() {
        return villageStart("snowy");
    }

    public static StructureTemplatePool taigaStart() {
        return villageStart("taiga");
    }

    /**
     * 1.16's {@code <Village>Pools.bootstrap()}: registered the village's pools on first use (mods called it before adding pieces to them). 1.21.1's
     * pools are data, loaded with the world; nothing to do.
     */
    public static void villageBootstrap() {
    }

    // ---- tree configurations ---------------------------------------------------------------------------------------------------------------------

    /** Forge 36's {@code BaseTreeFeatureConfig.fromSapling}: 1.21.1's tree configuration does not know; false (as for world generation). */
    public static boolean fromSapling(TreeConfiguration config) {
        return false;
    }

    /** Forge 36's {@code setSapling()}/{@code fromSapling = x}: nothing to keep. */
    public static void setFromSapling(TreeConfiguration config, boolean value) {
    }

    /** 1.16's {@code maxWaterDepth} (1.18 moved it to a placement modifier): 0, the default. */
    public static int maxWaterDepth(TreeConfiguration config) {
        return 0;
    }

    /** 1.16's {@code heightmap} (dropped in 1.17): the default {@code OCEAN_FLOOR}. */
    public static net.minecraft.world.level.levelgen.Heightmap.Types heightmap(TreeConfiguration config) {
        return net.minecraft.world.level.levelgen.Heightmap.Types.OCEAN_FLOOR;
    }

    /** 1.16's {@code BaseTreeFeatureConfig.withDecorators(list)}: the same tree with these decorators. */
    public static TreeConfiguration withDecorators(TreeConfiguration config, List<TreeDecorator> decorators) {
        var builder = new TreeConfiguration.TreeConfigurationBuilder(config.trunkProvider, config.trunkPlacer, config.foliageProvider, config.foliagePlacer,
                config.rootPlacer, config.minimumSize).dirt(config.dirtProvider).decorators(decorators);
        if (config.ignoreVines) builder.ignoreVines();
        if (config.forceDirt) builder.forceDirt();
        return builder.build();
    }
}
