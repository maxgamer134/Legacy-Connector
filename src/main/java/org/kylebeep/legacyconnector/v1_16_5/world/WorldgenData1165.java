package org.kylebeep.legacyconnector.v1_16_5.world;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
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
            Identifier id = Identifier.withDefaultNamespace(f.toLowerCase(java.util.Locale.ROOT));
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
        Identifier id = Identifier.withDefaultNamespace("village/" + village + "/town_centers");
        return vanilla().lookupOrThrow(Registries.TEMPLATE_POOL).getOrThrow(ResourceKey.create(Registries.TEMPLATE_POOL, id)).value();
    }

    /** 1.16's {@code Pools.bootstrap()} (mods call it to load the vanilla pools first): the game's empty pool, which is what it returned. */
    public static StructureTemplatePool poolsBootstrap() {
        return vanilla().lookupOrThrow(Registries.TEMPLATE_POOL).getOrThrow(net.minecraft.data.worldgen.Pools.EMPTY).value();
    }

    /**
     * 1.16's {@code pool.templates = list}: 1.16 mods copy a pool's list, add their pieces and put the copy back; since 1.19 the pool keeps one final
     * list, so the copy's contents become its contents.
     */
    public static void setPoolTemplates(StructureTemplatePool pool, List<net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement> templates) {
        List<net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement> own = org.kylebeep.legacyconnector.v1_18_2.migrate.Misc1182.poolTemplates(pool);
        if (own == templates) return;
        List<net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement> copy = new java.util.ArrayList<>(templates);
        own.clear();
        own.addAll(copy);
    }

    private static volatile java.lang.reflect.Field rawTemplates;

    /**
     * 1.16's {@code pool.rawTemplates}, the pool's weighted element list, which 1.16 mods opened and added to (with an element in {@code templates} for
     * each weight). 1.21.1's is the codec's immutable list; the pool gets a mutable copy, kept, so what a mod adds is in the pool as on 1.16.
     */
    @SuppressWarnings("unchecked")
    public static List<com.mojang.datafixers.util.Pair<net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement, Integer>> poolRawTemplates(
            StructureTemplatePool pool) {
        try {
            java.lang.reflect.Field f = rawTemplates;
            if (f == null) {
                f = StructureTemplatePool.class.getDeclaredField("rawTemplates");
                f.setAccessible(true);
                rawTemplates = f;
            }
            synchronized (pool) {
                List<com.mojang.datafixers.util.Pair<net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement, Integer>> list =
                        (List<com.mojang.datafixers.util.Pair<net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement, Integer>>) f.get(pool);
                if (list instanceof java.util.ArrayList) return list;
                list = new java.util.ArrayList<>(list);
                f.set(pool, list);
                return list;
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("StructureTemplatePool.rawTemplates", e);
        }
    }

    /** {@code pool.rawTemplates = list}, by a mod that opened the final field: the list's contents become the pool's. */
    public static void setPoolRawTemplates(StructureTemplatePool pool,
            List<com.mojang.datafixers.util.Pair<net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement, Integer>> list) {
        var own = poolRawTemplates(pool);
        if (own == list) return;
        var copy = new java.util.ArrayList<>(list);
        own.clear();
        own.addAll(copy);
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

    /** 1.16's {@code TreeConfiguration.fromSapling} ({@link TreeGround1165}). */
    public static boolean fromSapling(TreeConfiguration config) {
        return TreeGround1165.fromSapling(config);
    }

    /** 1.16's {@code fromSapling = x}. */
    public static void setFromSapling(TreeConfiguration config, boolean value) {
        TreeGround1165.setFromSapling(config, value);
    }

    /** 1.16's {@code configuration.setFromSapling()}. */
    public static void setFromSapling(TreeConfiguration config) {
        TreeGround1165.setFromSapling(config, true);
    }

    /** 1.16's {@code maxWaterDepth} (1.18 moved it to a placement modifier): 0, the default, for a tree that does not know. */
    public static int maxWaterDepth(TreeConfiguration config) {
        TreeGround1165 ground = TreeGround1165.of(config);
        return ground == null ? 0 : ground.maxWaterDepth;
    }

    /** 1.16's {@code heightmap} (dropped in 1.17): the default {@code OCEAN_FLOOR} for a tree that does not know. */
    public static net.minecraft.world.level.levelgen.Heightmap.Types heightmap(TreeConfiguration config) {
        TreeGround1165 ground = TreeGround1165.of(config);
        return ground == null ? net.minecraft.world.level.levelgen.Heightmap.Types.OCEAN_FLOOR
                : ground.heightmap.orElse(net.minecraft.world.level.levelgen.Heightmap.Types.OCEAN_FLOOR);
    }

    /** 1.16's {@code BaseTreeFeatureConfig.withDecorators(list)}: the same tree with these decorators, and with its own rule for the ground. */
    public static TreeConfiguration withDecorators(TreeConfiguration config, List<TreeDecorator> decorators) {
        TreeGround1165 ground = TreeGround1165.of(config);
        if (ground != null && decorators.stream().noneMatch(TreeGround1165.class::isInstance)) {
            decorators = TreeGround1165.with(decorators, new TreeGround1165(ground));
        }
        var builder = new TreeConfiguration.TreeConfigurationBuilder(config.trunkProvider, config.trunkPlacer, config.foliageProvider, config.foliagePlacer,
                config.rootPlacer, config.minimumSize).dirt(config.belowTrunkProvider).decorators(decorators);
        if (config.ignoreVines) builder.ignoreVines();
        if (config.forceDirt) builder.forceDirt();
        return builder.build();
    }
}
