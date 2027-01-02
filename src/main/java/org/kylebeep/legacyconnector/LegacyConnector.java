package org.kylebeep.legacyconnector;

import org.kylebeep.legacyconnector.core.flags.Flags;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.kylebeep.legacyconnector.core.LegacyLifecycle;
import org.kylebeep.legacyconnector.core.LegacyMods;
import org.kylebeep.legacyconnector.core.data.CompatComponents;
import org.kylebeep.legacyconnector.core.network.LegacyNetwork;
import org.kylebeep.legacyconnector.core.pack.CoreData;
import org.kylebeep.legacyconnector.core.pack.GeneratedPack;
import org.kylebeep.legacyconnector.core.worldgen.LegacyWorldGenFeature;
import org.kylebeep.legacyconnector.v1_7_10.Assets1710;
import org.kylebeep.legacyconnector.v1_7_10.Data1710;
import org.kylebeep.legacyconnector.v1_7_10.Platform1710;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CreativeTabBridge;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EventBridge1710;
import org.kylebeep.legacyconnector.v1_7_10.bridge.FuelBridge;

/**
 * Runtime half of MC Compatibility. Legacy mods themselves are discovered, translated and handed to FML by the
 * loader service (see the {@code :loader} project); this mod provides the legacy APIs they now link against and
 * drives their lifecycle.
 */
@Mod(LegacyConnector.MOD_ID)
public final class LegacyConnector {
    private static final org.slf4j.Logger LOGGER = org.slf4j.LoggerFactory.getLogger("LegacyConnector/Test");
    public static final String MOD_ID = "legacyconnector";

    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MOD_ID);
    static {
        ITEMS.registerItem("original_item", org.kylebeep.legacyconnector.core.original.MissingModItem::new,
                new net.minecraft.world.item.Item.Properties().stacksTo(1));
    }

    private static final DeferredRegister<Feature<?>> FEATURES = DeferredRegister.create(Registries.FEATURE, MOD_ID);
    private static final DeferredRegister<net.minecraft.world.entity.EntityType<?>> BETA_ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, MOD_ID);
    public static final DeferredHolder<net.minecraft.world.entity.EntityType<?>, net.minecraft.world.entity.EntityType<org.kylebeep.legacyconnector.vb1_7_3.LegacyB173VanillaArrow>> BETA_VANILLA_ARROW =
            BETA_ENTITIES.register("vanilla_arrow_b1_7_3", () -> net.minecraft.world.entity.EntityType.Builder
                    .<org.kylebeep.legacyconnector.vb1_7_3.LegacyB173VanillaArrow>of(org.kylebeep.legacyconnector.vb1_7_3.LegacyB173VanillaArrow::new, net.minecraft.world.entity.MobCategory.MISC)
                    .sized(0.5F,0.5F).clientTrackingRange(8).updateInterval(1).build("legacyconnector:vanilla_arrow_b1_7_3"));
    public static final DeferredHolder<net.minecraft.world.entity.EntityType<?>, net.minecraft.world.entity.EntityType<org.kylebeep.legacyconnector.vb1_7_3.LegacyB173Arrow>> BETA_ARROW =
            BETA_ENTITIES.register("arrow_b1_7_3", () -> net.minecraft.world.entity.EntityType.Builder
                    .<org.kylebeep.legacyconnector.vb1_7_3.LegacyB173Arrow>of(org.kylebeep.legacyconnector.vb1_7_3.LegacyB173Arrow::new, net.minecraft.world.entity.MobCategory.MISC)
                    .sized(0.5F,0.5F).clientTrackingRange(8).updateInterval(1).build("legacyconnector:arrow_b1_7_3"));
    public static final DeferredHolder<net.minecraft.world.entity.EntityType<?>, net.minecraft.world.entity.EntityType<org.kylebeep.legacyconnector.vb1_7_3.LegacyB173Arrow>> BETA_THROWN =
            BETA_ENTITIES.register("thrown_b1_7_3", () -> net.minecraft.world.entity.EntityType.Builder
                    .<org.kylebeep.legacyconnector.vb1_7_3.LegacyB173Arrow>of(org.kylebeep.legacyconnector.vb1_7_3.LegacyB173Arrow::new, net.minecraft.world.entity.MobCategory.MISC)
                    .sized(0.25F,0.25F).clientTrackingRange(8).updateInterval(1).build("legacyconnector:thrown_b1_7_3"));
    public static final DeferredHolder<net.minecraft.world.entity.EntityType<?>, net.minecraft.world.entity.EntityType<org.kylebeep.legacyconnector.vb1_7_3.LegacyB173Entity>> BETA_ENTITY =
            BETA_ENTITIES.register("entity_b1_7_3", () -> net.minecraft.world.entity.EntityType.Builder
                    .<org.kylebeep.legacyconnector.vb1_7_3.LegacyB173Entity>of(org.kylebeep.legacyconnector.vb1_7_3.LegacyB173Entity::new, net.minecraft.world.entity.MobCategory.MISC)
                    .sized(.25F,.25F).clientTrackingRange(8).updateInterval(1).build("legacyconnector:entity_b1_7_3"));
    public static final DeferredHolder<net.minecraft.world.entity.EntityType<?>, net.minecraft.world.entity.EntityType<org.kylebeep.legacyconnector.vb1_7_3.LegacyB173Lightning>> BETA_LIGHTNING =
            BETA_ENTITIES.register("lightning_b1_7_3", () -> net.minecraft.world.entity.EntityType.Builder
                    .<org.kylebeep.legacyconnector.vb1_7_3.LegacyB173Lightning>of(org.kylebeep.legacyconnector.vb1_7_3.LegacyB173Lightning::new, net.minecraft.world.entity.MobCategory.MISC)
                    .sized(0F,0F).clientTrackingRange(64).updateInterval(1).build("legacyconnector:lightning_b1_7_3"));
    public static final DeferredHolder<net.minecraft.world.entity.EntityType<?>, net.minecraft.world.entity.EntityType<org.kylebeep.legacyconnector.vb1_7_3.LegacyB173ItemEntity>> BETA_ITEM_ENTITY =
            BETA_ENTITIES.register("item_entity_b1_7_3", () -> net.minecraft.world.entity.EntityType.Builder
                    .<org.kylebeep.legacyconnector.vb1_7_3.LegacyB173ItemEntity>of(org.kylebeep.legacyconnector.vb1_7_3.LegacyB173ItemEntity::new, net.minecraft.world.entity.MobCategory.MISC)
                    .sized(.25F,.25F).clientTrackingRange(8).updateInterval(1).build("legacyconnector:item_entity_b1_7_3"));
    public static final DeferredHolder<Feature<?>, LegacyWorldGenFeature> LEGACY_WORLDGEN =
            FEATURES.register("legacy_worldgen", () -> new LegacyWorldGenFeature(NoneFeatureConfiguration.CODEC));
    static {
        FEATURES.register("legacy_biome", () -> new org.kylebeep.legacyconnector.core.worldgen.LegacyBiomeFeature(NoneFeatureConfiguration.CODEC));
        FEATURES.register("legacy_vanilla_biome", () -> new org.kylebeep.legacyconnector.core.worldgen.LegacyBiomeFeature(NoneFeatureConfiguration.CODEC, true));
        FEATURES.register("legacy_flower", () -> new org.kylebeep.legacyconnector.core.worldgen.LegacyFlowerFeature());
        // one per legacy world generator (configured features generated by core.worldgen.LegacyGenerators)
        FEATURES.register("legacy_generator", org.kylebeep.legacyconnector.core.worldgen.LegacyGeneratorFeature::new);
        FEATURES.register("legacy_generator_deep", org.kylebeep.legacyconnector.core.worldgen.LegacyGeneratorDeepFeature::new);
        // 1.7.10 deep layer: one placed feature per legacy IWorldGenerator (DeepLayer1710)
        FEATURES.register("legacy_worldgen_deep", org.kylebeep.legacyconnector.v1_7_10.bridge.LegacyDeepWorldGenFeature::new);
    }

    private static final DeferredRegister<com.mojang.serialization.MapCodec<? extends net.minecraft.world.level.chunk.ChunkGenerator>> CHUNK_GENERATORS =
            DeferredRegister.create(Registries.CHUNK_GENERATOR, MOD_ID);
    private static final DeferredRegister<com.mojang.serialization.MapCodec<? extends net.minecraft.world.level.biome.BiomeSource>> BIOME_SOURCES =
            DeferredRegister.create(Registries.BIOME_SOURCE, MOD_ID);
    // legacyconnector:distinct, a pass-through placement step keeping placed features written the same apart (DistinctPlacement)
    private static final DeferredRegister<net.minecraft.world.level.levelgen.placement.PlacementModifierType<?>> PLACEMENT_MODIFIERS =
            DeferredRegister.create(Registries.PLACEMENT_MODIFIER_TYPE, MOD_ID);

    static {
        PLACEMENT_MODIFIERS.register("distinct", () -> {
            net.minecraft.world.level.levelgen.placement.PlacementModifierType<org.kylebeep.legacyconnector.core.worldgen.DistinctPlacement> t =
                    () -> org.kylebeep.legacyconnector.core.worldgen.DistinctPlacement.CODEC;
            org.kylebeep.legacyconnector.core.worldgen.DistinctPlacement.type = t;
            return t;
        });
    }

    /** {@code legacyconnector:terrain_1165}: the biome depth and scale of 1.16 noise settings the loader approximated (Terrain1165). */
    // 1.16 surface builders of mods, run as a surface rule (LegacySurfaceRule1165)
    private static final DeferredRegister<com.mojang.serialization.MapCodec<? extends net.minecraft.world.level.levelgen.SurfaceRules.RuleSource>> MATERIAL_RULES =
            DeferredRegister.create(net.minecraft.core.registries.Registries.MATERIAL_RULE, MOD_ID);
    private static final DeferredRegister<com.mojang.serialization.MapCodec<? extends net.minecraft.world.level.levelgen.DensityFunction>> DENSITY_FUNCTION_TYPES =
            DeferredRegister.create(Registries.DENSITY_FUNCTION_TYPE, MOD_ID);

    // 1.16's BlockStateProviderType.FOREST_FLOWER_PROVIDER, a unit of vanilla's flower forest provider (ForestFlowerProvider1165)
    private static final DeferredRegister<net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProviderType<?>> BLOCK_STATE_PROVIDER_TYPES =
            DeferredRegister.create(Registries.BLOCK_STATE_PROVIDER_TYPE, MOD_ID);

    static {
        DENSITY_FUNCTION_TYPES.register("terrain_1165", () -> org.kylebeep.legacyconnector.v1_16_5.world.Terrain1165.CODEC);
        /** {@code legacyconnector:random_density_1165}: 1.16's random density offset of noise settings the loader approximated (RandomDensity1165). */
        // (terrain_1165 and random_density_1165: no longer written; worlds saved with settings that hold them still load)
        DENSITY_FUNCTION_TYPES.register("random_density_1165", () -> org.kylebeep.legacyconnector.v1_16_5.world.RandomDensity1165.CODEC);
        /** {@code legacyconnector:noise_terrain_1165} and {@code climate_noise_1165}: a 1.16 dimension's terrain and climate noises. */
        DENSITY_FUNCTION_TYPES.register("noise_terrain_1165", () -> org.kylebeep.legacyconnector.v1_16_5.world.TerrainFunction1165.CODEC);
        DENSITY_FUNCTION_TYPES.register("climate_noise_1165", () -> org.kylebeep.legacyconnector.v1_16_5.world.ClimateNoise1165.CODEC);
        BLOCK_STATE_PROVIDER_TYPES.register("forest_flower_provider_1165", () -> org.kylebeep.legacyconnector.v1_16_5.world.ForestFlowerProvider1165.TYPE);
        BLOCK_STATE_PROVIDER_TYPES.register("plain_flower_provider_1165", () -> org.kylebeep.legacyconnector.v1_16_5.world.PlainFlowers1165.TYPE);
        MATERIAL_RULES.register("surface_builder_1165", () -> org.kylebeep.legacyconnector.v1_16_5.world.LegacySurfaceRule1165.CODEC);
        // Mod dimensions (see org.kylebeep.legacyconnector.v1_7_10.dimension): ids "legacyconnector:legacy".
        CHUNK_GENERATORS.register("legacy", () -> org.kylebeep.legacyconnector.v1_7_10.dimension.LegacyChunkGenerator.CODEC);
        CHUNK_GENERATORS.register("legacy_end", () -> org.kylebeep.legacyconnector.v1_7_10.dimension.LegacyEndChunkGenerator.CODEC);
        CHUNK_GENERATORS.register("legacy_1122", () -> org.kylebeep.legacyconnector.v1_12_2.dimension.LegacyChunkGenerator1122.CODEC);
        CHUNK_GENERATORS.register("legacy_b173", () -> org.kylebeep.legacyconnector.vb1_7_3.dimension.ChunkGeneratorB173.CODEC);
        BIOME_SOURCES.register("legacy", () -> org.kylebeep.legacyconnector.v1_7_10.dimension.LegacyBiomeSource.CODEC);
        CHUNK_GENERATORS.register("legacy_1122_switch", () -> org.kylebeep.legacyconnector.v1_12_2.dimension.SwitchGenerator1122.CODEC);
        BIOME_SOURCES.register("legacy_1122_switch", () -> org.kylebeep.legacyconnector.v1_12_2.dimension.SwitchBiomeSource1122.CODEC);
        BIOME_SOURCES.register("legacy_1122", () -> org.kylebeep.legacyconnector.v1_12_2.dimension.LegacyBiomeSource1122.CODEC);
        BIOME_SOURCES.register("legacy_b173", () -> org.kylebeep.legacyconnector.vb1_7_3.dimension.BiomeSourceB173.CODEC);
        // World presets of legacy mod world types: the overworld multi-noise source with the world type's legacy biome layers.
        BIOME_SOURCES.register("overworld_1165", () -> org.kylebeep.legacyconnector.v1_16_5.world.OverworldBiomeSource1165.CODEC);
        // Forge 36 world types as world presets: the type's generator, built with the world's seed (WorldTypeGenerator1165).
        CHUNK_GENERATORS.register("forge_world_type_1165", () -> org.kylebeep.legacyconnector.v1_16_5.world.WorldTypeGenerator1165.CODEC);
        BIOME_SOURCES.register("forge_world_type_1165", () -> org.kylebeep.legacyconnector.v1_16_5.world.WorldTypeGenerator1165.SOURCE_CODEC);
        // Forge 40 world types as world presets: the type's generator, built with the world's seed (WorldPresetGenerator1182).
        CHUNK_GENERATORS.register("forge_world_preset_1182", () -> org.kylebeep.legacyconnector.v1_18_2.world.WorldPresetGenerator1182.CODEC);
        BIOME_SOURCES.register("forge_world_preset_1182", () -> org.kylebeep.legacyconnector.v1_18_2.world.WorldPresetGenerator1182.SOURCE_CODEC);
        // dimensions legacy mods made in code, written as data: the generator made again per world seed (CodeDimensions)
        CHUNK_GENERATORS.register("code_dimension", () -> org.kylebeep.legacyconnector.core.worldgen.CodeDimensionGenerator.CODEC);
        BIOME_SOURCES.register("code_dimension", () -> org.kylebeep.legacyconnector.core.worldgen.CodeDimensionGenerator.SOURCE_CODEC);
        // 1.16 multi-noise sources of a mod's own biome points (1.16's sampling, see the class).
        BIOME_SOURCES.register("multi_noise_1165", () -> org.kylebeep.legacyconnector.v1_16_5.world.MultiNoiseBiomeSource1165.CODEC);
        // 1.16's end biome source, when a mod's mixin of it places biomes (see the class).
        BIOME_SOURCES.register("the_end_1165", () -> org.kylebeep.legacyconnector.v1_16_5.world.EndBiomeSource1165.CODEC);
        BIOME_SOURCES.register("legacy_layers", () -> org.kylebeep.legacyconnector.v1_7_10.bridge.LegacyLayeredBiomeSource.CODEC);
    }

    private static final DeferredRegister<net.minecraft.world.level.levelgen.structure.StructureType<?>> STRUCTURE_TYPES =
            DeferredRegister.create(Registries.STRUCTURE_TYPE, MOD_ID);
    private static final DeferredRegister<net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType> STRUCTURE_PIECES =
            DeferredRegister.create(Registries.STRUCTURE_PIECE, MOD_ID);
    private static final DeferredRegister<net.minecraft.world.level.levelgen.structure.placement.StructurePlacementType<?>> STRUCTURE_PLACEMENTS =
            DeferredRegister.create(Registries.STRUCTURE_PLACEMENT, MOD_ID);

    static {
        // What legacy world generators build in place, recorded as locatable structures (core.worldgen.LegacyGeneratorStructures).
        // Registered always, so recorded starts load even with structures.locatable=false.
        STRUCTURE_TYPES.register("legacy_generator_structure", () -> {
            net.minecraft.world.level.levelgen.structure.StructureType<org.kylebeep.legacyconnector.core.worldgen.LegacyGeneratorStructure> t =
                    () -> org.kylebeep.legacyconnector.core.worldgen.LegacyGeneratorStructure.CODEC;
            org.kylebeep.legacyconnector.core.worldgen.LegacyGeneratorStructure.TYPE = t;
            return t;
        });
        STRUCTURE_PLACEMENTS.register("recorded", () -> {
            net.minecraft.world.level.levelgen.structure.placement.StructurePlacementType<org.kylebeep.legacyconnector.core.worldgen.RecordedPlacement> t =
                    () -> org.kylebeep.legacyconnector.core.worldgen.RecordedPlacement.CODEC;
            org.kylebeep.legacyconnector.core.worldgen.RecordedPlacement.TYPE = t;
            return t;
        });
        STRUCTURE_PIECES.register("legacy_marker", () -> {
            net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType.ContextlessType t =
                    org.kylebeep.legacyconnector.core.worldgen.LegacyMarkerPiece::new;
            org.kylebeep.legacyconnector.core.worldgen.LegacyMarkerPiece.TYPE = t;
            return t;
        });
    }

    private static final DeferredRegister<net.minecraft.advancements.CriterionTrigger<?>> TRIGGERS = DeferredRegister.create(Registries.TRIGGER_TYPE, MOD_ID);

    /** Item predicates of types mods registered with Forge's ItemPredicate.register, in the data of legacy jars (v1_20_1.migrate.LegacyItemSubPredicate). */
    private static final DeferredRegister<net.minecraft.advancements.critereon.ItemSubPredicate.Type<?>> ITEM_SUB_PREDICATES =
            DeferredRegister.create(Registries.ITEM_SUB_PREDICATE_TYPE, MOD_ID);

    static {
        ITEM_SUB_PREDICATES.register(org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyItemSubPredicate.NAME,
                () -> org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyItemSubPredicate.TYPE);
        ITEM_SUB_PREDICATES.register(org.kylebeep.legacyconnector.v1_20_1.migrate.OldTagPredicate1201.NAME,
                () -> org.kylebeep.legacyconnector.v1_20_1.migrate.OldTagPredicate1201.TYPE);
    }

    /** {@code copy_nbt} and {@code set_nbt} in the loot of legacy jars (v1_20_1.migrate.OldTagLoot1201). */
    private static final DeferredRegister<net.minecraft.world.level.storage.loot.functions.LootItemFunctionType<?>> LOOT_FUNCTIONS =
            DeferredRegister.create(Registries.LOOT_FUNCTION_TYPE, MOD_ID);

    static {
        LOOT_FUNCTIONS.register("copy_nbt", () -> org.kylebeep.legacyconnector.v1_20_1.migrate.OldTagLoot1201.Types.COPY);
        LOOT_FUNCTIONS.register("set_nbt", () -> org.kylebeep.legacyconnector.v1_20_1.migrate.OldTagLoot1201.Types.SET);
        // the explorer maps of 1.13 to 1.17 loot, whose destination is a structure's name
        LOOT_FUNCTIONS.register("exploration_map_1171", () -> org.kylebeep.legacyconnector.v1_17_1.migrate.ExplorationMap1171.Types.MAP);
    }

    static {
        // The criteria of 1.12.2 advancements that use a trigger a mod registered itself (v1_12_2.advancement.LegacyTrigger1122).
        TRIGGERS.register("legacy", () -> org.kylebeep.legacyconnector.v1_12_2.advancement.LegacyTrigger1122.INSTANCE);
    }

    private static final DeferredRegister<net.minecraft.world.inventory.MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, MOD_ID);
    public static final DeferredHolder<net.minecraft.world.inventory.MenuType<?>, net.minecraft.world.inventory.MenuType<org.kylebeep.legacyconnector.v1_7_10.gui.LegacyMenu>> LEGACY_MENU_1_7_10 =
            MENUS.register("legacy_1_7_10", () -> net.neoforged.neoforge.common.extensions.IMenuTypeExtension.create(
                    org.kylebeep.legacyconnector.v1_7_10.bridge.GuiBridge::clientMenu));
    public static final DeferredHolder<net.minecraft.world.inventory.MenuType<?>, net.minecraft.world.inventory.MenuType<org.kylebeep.legacyconnector.v1_12_2.gui.LegacyMenu1122>> LEGACY_MENU_1_12_2 =
            MENUS.register("legacy_1_12_2", () -> net.neoforged.neoforge.common.extensions.IMenuTypeExtension.create(
                    org.kylebeep.legacyconnector.v1_12_2.bridge.GuiBridge1122::clientMenu));
    public static final DeferredHolder<net.minecraft.world.inventory.MenuType<?>, net.minecraft.world.inventory.MenuType<org.kylebeep.legacyconnector.vb1_7_3.LegacyB173Menu>> LEGACY_MENU_B1_7_3 =
            MENUS.register("legacy_b1_7_3", () -> net.neoforged.neoforge.common.extensions.IMenuTypeExtension.create(
                    org.kylebeep.legacyconnector.vb1_7_3.LegacyB173Menu::client));

    /** Containers of 1.13.2 mods, which had no menu types (v1_13_2.migrate.Menus1132). */
    public static final DeferredHolder<net.minecraft.world.inventory.MenuType<?>, net.minecraft.world.inventory.MenuType<net.minecraft.world.inventory.AbstractContainerMenu>> LEGACY_MENU_1_13_2 =
            MENUS.register("legacy_1_13_2", () -> net.neoforged.neoforge.common.extensions.IMenuTypeExtension.create(
                    org.kylebeep.legacyconnector.v1_13_2.migrate.Menus1132::clientMenu));

    public LegacyConnector(IEventBus modBus, ModContainer container) {
        // legacy ModLauncher services (1.20.1 service jars): on a client they ran before the options were read (ClientLegacyServicesMixin)
        org.kylebeep.legacyconnector.v1_20_1.LegacyServices1201.runEarly();
        // hosts for the entities of Beta mods: there with a Beta mod only, like the hosts of 1.7.10 and 1.12.2 (LegacyHosts, Hosts1122)
        if (!org.kylebeep.legacyconnector.core.LegacyMods.presentIdsOnDisk("b1.7.3").isEmpty()) BETA_ENTITIES.register(modBus);
        // what the mixin plugin found during class transforms (it must not load the report classes there)
        org.kylebeep.legacyconnector.mixinplugin.LegacyMixinPlugin.recordDroppedInjections();
        modBus.addListener(net.neoforged.fml.event.lifecycle.FMLLoadCompleteEvent.class,
                e -> org.kylebeep.legacyconnector.mixinplugin.LegacyMixinPlugin.recordDroppedInjections());
        modBus.addListener(net.neoforged.fml.event.lifecycle.FMLLoadCompleteEvent.class,
                e -> org.kylebeep.legacyconnector.compat.swiftboot.SwiftBootCompat.keepCheckingFailedStarts(net.neoforged.fml.loading.FMLPaths.GAMEDIR.get(),
                        () -> !org.kylebeep.legacyconnector.core.LegacyLifecycle.failureSummary().isEmpty()
                                || org.kylebeep.legacyconnector.core.problems.LegacyProblems.anyFailure()));
        // the types converted 1.20.1 data names: a copied kubejs folder has such data without any old mod
        modBus.addListener(org.kylebeep.legacyconnector.v1_20_1.ForgeIds1201::onRegisterTypes);
        if (org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime.needed()) {
            org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime.init(modBus);
            // translated 1.20.1 jars are plain NeoForge mods or Connector's: the problems collector knows them by id
            for (String id : org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime.contentModIds()) org.kylebeep.legacyconnector.core.problems.LegacyProblems.markLegacyNamespace(id);
        }
        org.slf4j.LoggerFactory.getLogger("LegacyConnector").info("Legacy Connector {} (runtime) loaded",
                container.getModInfo().getVersion());
        String switches = org.kylebeep.legacyconnector.core.flags.Flags.nonDefaultSummary();
        if (!switches.isEmpty()) org.slf4j.LoggerFactory.getLogger("LegacyConnector").info("Legacy Connector switches set to a non-default value: {}", switches);
        org.kylebeep.legacyconnector.core.DirectMemoryGuard.start();
        org.kylebeep.legacyconnector.core.LegacyLogFilter.install();
        org.kylebeep.legacyconnector.core.EntityCensus.register();
        org.kylebeep.legacyconnector.v1_7_10.bridge.BreakingTool.register(); // LegacyItems.breakingTool for every block break
        org.kylebeep.legacyconnector.core.ExitWatchdog.install();
        org.kylebeep.legacyconnector.core.worldgen.GenerationStallLog.register();
        org.kylebeep.legacyconnector.core.worldgen.LateVeins.reader("1.12.2", legacyconnector.v1_12_2.net.minecraft.world.gen.feature.WorldGenMinable::mcc$late);
        org.kylebeep.legacyconnector.core.worldgen.LateVeins.reader("1.7.10", legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenMinable::mcc$late);
        org.kylebeep.legacyconnector.core.worldgen.LateVeins.register();
        org.kylebeep.legacyconnector.core.degraded.LedgerStage.register(modBus, net.neoforged.neoforge.common.NeoForge.EVENT_BUS, net.neoforged.fml.loading.FMLEnvironment.dist);
        org.kylebeep.legacyconnector.core.problems.LegacyProblems.register(modBus);
        org.kylebeep.legacyconnector.core.degraded.GapEvents.register(net.neoforged.fml.loading.FMLEnvironment.dist);
        org.kylebeep.legacyconnector.core.LegacyCrashInfo.register();
        org.kylebeep.legacyconnector.core.SneakUse.register();
        org.kylebeep.legacyconnector.core.scripts.LegacyScripts.register(); // legacy pack scripts as data pack recipes and tags
        {
            java.util.Set<String> forge1201 = new java.util.HashSet<>(java.util.Arrays.asList(Flags.FORGE1201_MODS.get("").split(",")));
            forge1201.remove("");
            org.kylebeep.legacyconnector.core.Quarantine.install(forge1201);
            if (!forge1201.isEmpty()) org.kylebeep.legacyconnector.v1_20_1.migrate.FailureAttribution1201.install(modBus);
            // the template-less smithing recipe of 1.19.2 and older under its old id, for recipes made at run time (scripts, world data packs); keyed by
            // the config switch, not the mod set: a synced registry entry must be the same on a client and a server whose mod sets differ (client-only mods)
            if (!"false".equalsIgnoreCase(org.kylebeep.legacyconnector.core.LegacyConfig.currentValue("experimental.forge1201", "true").trim())) {
                org.kylebeep.legacyconnector.v1_19_2.migrate.LegacySmithingSerializer1192.register(modBus);
                // 1.16/1.17 ParticleTypes.BARRIER (1.18 draws barriers as a block marker): a synced particle type, so keyed by the switch too
                org.kylebeep.legacyconnector.v1_17_1.world.BarrierParticle1171.register(modBus);
                if (FMLEnvironment.dist.isClient()) org.kylebeep.legacyconnector.v1_17_1.client.BarrierParticle1171Client.register(modBus);
                // forge:step_height_addition of 1.18.2 to 1.20.1, a synced attribute
                org.kylebeep.legacyconnector.v1_20_1.migrate.StepHeightAddition1201.register(modBus);
                // ParticleTypes.ENTITY_EFFECT of 1.20.1 and older: the speeds are the colour (1.21.1's takes a colour option)
                org.kylebeep.legacyconnector.v1_20_1.migrate.EffectParticles1201.register(modBus);
                if (FMLEnvironment.dist.isClient()) org.kylebeep.legacyconnector.v1_20_1.client.EffectParticles1201Client.register(modBus);
            }
        }
        org.kylebeep.legacyconnector.core.SilentFailureChecks.register();
        org.kylebeep.legacyconnector.core.SelfTestWatchdogGuard.register();
        org.kylebeep.legacyconnector.core.SelfTestStalls.register();
        LegacyMods.registerPlatform(new Platform1710());
        LegacyMods.registerPlatform(new org.kylebeep.legacyconnector.v1_12_2.Platform1122());
        org.kylebeep.legacyconnector.core.WorldNotes.lane("1.7.10", new org.kylebeep.legacyconnector.v1_7_10.bridge.WorldNotes1710());
        org.kylebeep.legacyconnector.core.WorldNotes.lane("1.12.2", new org.kylebeep.legacyconnector.v1_12_2.bridge.WorldNotes1122());
        org.kylebeep.legacyconnector.core.WorldNotes.lane(org.kylebeep.legacyconnector.core.WorldNotes.NUMBERED,
                new org.kylebeep.legacyconnector.v1_15_2.migrate.DimensionNumbers1152());
        LegacyMods.registerPlatform(new org.kylebeep.legacyconnector.vb1_7_3.PlatformB173());
        org.kylebeep.legacyconnector.vb1_7_3.GameHookNetworkB173.install();
        org.kylebeep.legacyconnector.v1_12_2.bridge.ChunkCapabilities1122.register(modBus);
        org.kylebeep.legacyconnector.core.worldgen.PopulationOrder.register(modBus);
        org.kylebeep.legacyconnector.vb1_7_3.PlayerApiLifecycleB173.install(modBus);
        org.kylebeep.legacyconnector.vb1_7_3.PlayerInventoryNetworkB173.install();

        CompatComponents.REGISTER.register(modBus);
        org.kylebeep.legacyconnector.v1_12_2.bridge.AddedParticle1122.REGISTER.register(modBus);
        org.kylebeep.legacyconnector.core.data.CompatEnchantments.REGISTER.register(modBus);
        org.kylebeep.legacyconnector.vb1_7_3.SpawnOverrideModifierB173.REGISTER.register(modBus);
        org.kylebeep.legacyconnector.core.worldgen.LegacySpawnListModifier.init();
        org.kylebeep.legacyconnector.core.worldgen.LegacyClimateModifier.REGISTER.register(modBus);
        org.kylebeep.legacyconnector.vb1_7_3.BetaMetadataIngredient.REGISTER.register(modBus);
        org.kylebeep.legacyconnector.vb1_7_3.CustomRecipeB173.REGISTER.register(modBus);
        org.kylebeep.legacyconnector.v1_20_1.migrate.PredicateIngredient1201.REGISTER.register(modBus);
        org.kylebeep.legacyconnector.core.recipe.OversizedCraftingRecipe.REGISTER.register(modBus);
        org.kylebeep.legacyconnector.core.recipe.StrictShapedRecipe.REGISTER.register(modBus);
        org.kylebeep.legacyconnector.core.recipe.CampfireNothingRecipe.REGISTER.register(modBus);
        org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyCraftingRecipe.REGISTER.register(modBus);
        org.kylebeep.legacyconnector.v1_12_2.adapter.LegacyRecipes1122.register(modBus);
        org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyShapedCraftingRecipe.SERIALIZER.getId(); // class init registers the serializer
        org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodChestLoot.SERIALIZER.getId(); // class init adds the serializer to the register
        org.kylebeep.legacyconnector.v1_7_10.bridge.LegacyFishingLoot.REGISTER.register(modBus);
        org.kylebeep.legacyconnector.core.emulation.LegacyEmulationLoot.REGISTER.register(modBus);
        // legacy scripts (MineTweaker / CraftTweaker through KubeJS): recipes with remainders, script ingredients, loot, item properties,
        // entity drops and tooltips
        org.kylebeep.legacyconnector.core.scripts.ScriptCraftingRecipe.register(modBus);
        modBus.addListener(org.kylebeep.legacyconnector.core.scripts.ScriptItemProperties::onModifyDefaultComponents);
        NeoForge.EVENT_BUS.addListener(org.kylebeep.legacyconnector.core.scripts.ScriptEntityDrops::onLivingDrops);
        modBus.addListener(org.kylebeep.legacyconnector.v1_12_2.adapter.CauldronWash1122::onCommonSetup);
        modBus.addListener(org.kylebeep.legacyconnector.v1_7_10.adapter.CauldronWash1710::onCommonSetup);
        modBus.addListener(org.kylebeep.legacyconnector.core.LavaOnOldWater::onCommonSetup);
        modBus.addListener(org.kylebeep.legacyconnector.v1_16_5.migrate.CauldronWash1165::onCommonSetup);
        NeoForge.EVENT_BUS.addListener(org.kylebeep.legacyconnector.core.scripts.ScriptTooltips::onDatapackSync);
        // every legacy version: one recipe the network codec cannot write disconnected every joining player (was registered by the 1.7.10 platform only)
        org.kylebeep.legacyconnector.core.RecipeSyncGuard.register();
        if (FMLEnvironment.dist.isClient()) org.kylebeep.legacyconnector.core.client.ScriptTooltipsClient.register();
        org.kylebeep.legacyconnector.compat.architectury.FabricChatEvents.register(FMLEnvironment.dist.isClient()); // Architectury of Fabric 1.16.5 and 1.18.2
        org.kylebeep.legacyconnector.compat.architectury.FabricCommandEvents.register(); // its command event, every Fabric version
        org.kylebeep.legacyconnector.compat.fabric.ReachAttributes.register(); // the reach-entity-attributes library of Fabric mods
        if (FMLEnvironment.dist.isClient()) { // GeckoLib 3 armour of Fabric 1.16.5 mods
            modBus.addListener((net.neoforged.fml.event.lifecycle.FMLClientSetupEvent event) ->
                    event.enqueueWork(() -> org.kylebeep.legacyconnector.compat.fabric.GeckoArmor.register()));
        }
        modBus.addListener(org.kylebeep.legacyconnector.core.emulation.LegacyEmulation::onBuildTab);
        // messages NeoForge (1.20.1) mods send to legacy mods, delivered at NeoForge's IMC phase
        modBus.addListener(org.kylebeep.legacyconnector.core.crossversion.CrossImc::deliverModern);
        org.kylebeep.legacyconnector.core.emulation.LegacyEmulation.init();
        FEATURES.register(modBus);
        org.kylebeep.legacyconnector.v1_17_1.world.Features1171.register(modBus);
        org.kylebeep.legacyconnector.v1_18_2.migrate.CatTypes1182.register(modBus);
        // dimension types and dimensions 1.18.2 mods add in code, written as data (a mod's mixins of the 1.18.2 methods run there)
        org.kylebeep.legacyconnector.v1_18_2.world.ModDimensions1182.install();
        org.kylebeep.legacyconnector.v1_16_5.world.TwinOres1165.register(modBus);
        org.kylebeep.legacyconnector.v1_17_1.world.structure.Structures1171.install();   // 1.17 structure sets from code (forward stage A2)   // 1.17 decorated features and patches (forward stage A2)
        org.kylebeep.legacyconnector.v1_17_1.world.structure.Structures1171.registerTypes(modBus);   // the feature grid placement (1.16 features that pick their own chunk)
        CHUNK_GENERATORS.register(modBus);
        BIOME_SOURCES.register(modBus);
        org.kylebeep.legacyconnector.core.SizeAttributes.register(modBus);
        PLACEMENT_MODIFIERS.register(modBus);
        DENSITY_FUNCTION_TYPES.register(modBus);
        BLOCK_STATE_PROVIDER_TYPES.register(modBus);
        MATERIAL_RULES.register(modBus);
        STRUCTURE_TYPES.register(modBus);
        STRUCTURE_PIECES.register(modBus);
        STRUCTURE_PLACEMENTS.register(modBus);
        TRIGGERS.register(modBus);
        ITEM_SUB_PREDICATES.register(modBus);
        LOOT_FUNCTIONS.register(modBus);
        modBus.addListener(org.kylebeep.legacyconnector.core.worldgen.BiomePlacement::onCommonSetup);
        modBus.addListener(org.kylebeep.legacyconnector.v1_19_2.migrate.DataRegistries1192::onNewRegistry);
        modBus.addListener(org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHosts::onAttributeCreation);
        // before other listeners (pack scripts setting stack sizes): these two bring the defaults up to what the legacy items say
        modBus.addListener(net.neoforged.bus.api.EventPriority.HIGH, org.kylebeep.legacyconnector.v1_7_10.bridge.ItemBridge::onModifyDefaultComponents);
        modBus.addListener(net.neoforged.bus.api.EventPriority.HIGH, org.kylebeep.legacyconnector.v1_12_2.bridge.ItemBridge1122::onModifyDefaultComponents);
        modBus.addListener(org.kylebeep.legacyconnector.v1_12_2.entity.Hosts1122::onAttributeCreation);
        modBus.addListener(org.kylebeep.legacyconnector.v1_15_2.migrate.Attributes1152::onAttributeCreation);
        modBus.addListener(net.neoforged.bus.api.EventPriority.LOWEST, org.kylebeep.legacyconnector.v1_15_2.migrate.OwnAttributes1152::onRegister);
        modBus.addListener(org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHosts::onSpawnPlacements);
        modBus.addListener(org.kylebeep.legacyconnector.v1_12_2.entity.Hosts1122::onSpawnPlacements);
        MENUS.register(modBus);
        ITEMS.register(modBus);
        modBus.addListener((net.neoforged.neoforge.registries.RegisterEvent e) -> {
            if (e.getRegistryKey().equals(Registries.MENU)) {
                org.kylebeep.legacyconnector.v1_7_10.bridge.GuiBridge.setMenuType(LEGACY_MENU_1_7_10.get());
                org.kylebeep.legacyconnector.v1_12_2.bridge.GuiBridge1122.setMenuType(LEGACY_MENU_1_12_2.get());
                org.kylebeep.legacyconnector.vb1_7_3.MenusB173.setMenuType(LEGACY_MENU_B1_7_3.get());
                org.kylebeep.legacyconnector.v1_13_2.migrate.Menus1132.setMenuType(LEGACY_MENU_1_13_2.get());
            }
        });
        modBus.addListener(LegacyConnector::registerCapabilities);
        // legacy chunk loader tickets (ForgeChunkManager, all versions) are forced chunks of NeoForge's own manager
        modBus.addListener(org.kylebeep.legacyconnector.core.LegacyChunkLoading::register);
        org.kylebeep.legacyconnector.core.LegacyChunkLoading.init();
        org.kylebeep.legacyconnector.core.SavedChunks.init();
        org.kylebeep.legacyconnector.core.worldgen.LateBiomes.register(); // biomes a mod makes while its world loads
        // Optional: Create's contraption movement checks follow the legacy piston rules (also used by Create Aeronautics).
        org.kylebeep.legacyconnector.core.NativeMods.startOptional("create", () -> org.kylebeep.legacyconnector.compat.create.CreateCompat.init());
        // Optional: the chunks of Sable / Create Aeronautics ships join the legacy lists of loaded chunks and tile entities.
        org.kylebeep.legacyconnector.core.NativeMods.startOptional("sable", () -> org.kylebeep.legacyconnector.compat.sable.SableCompat.init());
        org.kylebeep.legacyconnector.core.NativeMods.startOptional("biolith", () -> org.kylebeep.legacyconnector.compat.biolith.BiolithEnd.init());
        org.kylebeep.legacyconnector.core.NativeMods.startOptional(org.kylebeep.legacyconnector.compat.generatoraccelerator.AcceleratorHooks.MOD_ID,
                org.kylebeep.legacyconnector.compat.generatoraccelerator.AcceleratorHooks::start);
        if (FMLEnvironment.dist.isClient()) org.kylebeep.legacyconnector.core.client.StitchedAtlases.register(modBus);
        if (FMLEnvironment.dist.isClient()) org.kylebeep.legacyconnector.core.client.FrameStart.register();
        if (FMLEnvironment.dist.isClient()) org.kylebeep.legacyconnector.core.client.FrameStallLog.register();
        else org.kylebeep.legacyconnector.core.problems.StuckThreads.watchServerStart();
        if (FMLEnvironment.dist.isClient()) org.kylebeep.legacyconnector.v1_7_10.client.DrawStats.install();
        if (FMLEnvironment.dist.isClient()) org.kylebeep.legacyconnector.core.client.LateProjectileRemoval.register();
        if (FMLEnvironment.dist.isClient()) modBus.addListener(org.kylebeep.legacyconnector.core.client.ComposedSheets::register);
        if (FMLEnvironment.dist.isClient()) org.kylebeep.legacyconnector.core.client.LeftClientLevels.register();
        if (FMLEnvironment.dist.isClient()) org.kylebeep.legacyconnector.v1_7_10.client.Client1710.register(modBus);
        if (FMLEnvironment.dist.isClient()) org.kylebeep.legacyconnector.v1_12_2.client.Client1122.register(modBus);
        if (FMLEnvironment.dist.isClient()) org.kylebeep.legacyconnector.vb1_7_3.client.ClientB173.register(modBus);
        if (FMLEnvironment.dist.isClient()) {
            org.kylebeep.legacyconnector.client.FaintCutout.register(modBus);
            org.kylebeep.legacyconnector.client.FaintParticles.register(modBus);
        }
        if (FMLEnvironment.dist.isClient()) org.kylebeep.legacyconnector.client.LegacyConnectorClient.register(container);
        if (FMLEnvironment.dist.isClient()) org.kylebeep.legacyconnector.core.pack.PictureLibrary.keepInMemory();
        if (FMLEnvironment.dist.isClient()) org.kylebeep.legacyconnector.core.pack.ModernizedTextures.register();
        // the old GUI icon sheet (textures/gui/icons.png, split into sprites in 1.20.2) that legacy mods still bind
        if (FMLEnvironment.dist.isClient()) {
            org.kylebeep.legacyconnector.core.client.ModGuiSheets.register();
            org.kylebeep.legacyconnector.core.client.LegacyGuiIcons.register();
            org.kylebeep.legacyconnector.core.client.LegacySplitSheets.register();
            org.kylebeep.legacyconnector.core.client.LegacySoundFileNames.register();
            org.kylebeep.legacyconnector.core.client.ForgeOwnTextures.register();
        }
        // LOWEST: legacy loading runs after every modern mod registered its own entries for that registry.
        modBus.addListener(EventPriority.LOWEST, LegacyLifecycle::onRegister);
        modBus.addListener(LegacyLifecycle::onCommonSetup);
        modBus.addListener(LegacyLifecycle::onLoadComplete);
        modBus.addListener(LegacyLifecycle::onInterModEnqueue);
        modBus.addListener(GeneratedPack::onAddPackFinders);
        modBus.addListener(org.kylebeep.legacyconnector.core.pack.GameResourcesFolderPack::onAddPackFinders);
        modBus.addListener(org.kylebeep.legacyconnector.v1_7_10.LegacyModPacks::onAddPackFinders);
        modBus.addListener(LegacyNetwork::onRegisterPayloads);
        modBus.addListener(org.kylebeep.legacyconnector.core.numbers.NumbersSync::onRegisterPayloads);
        modBus.addListener(org.kylebeep.legacyconnector.core.numbers.NumbersSync::onConfigurationTasks);
        modBus.addListener(org.kylebeep.legacyconnector.compat.backport.BackportHandshake::onRegisterPayloads);
        modBus.addListener(org.kylebeep.legacyconnector.compat.backport.BackportHandshake::onConfigurationTasks);
        org.kylebeep.legacyconnector.core.network.LightRecheck.install();
        // per-mod work that hooks the game itself (compat/mods)
        org.kylebeep.legacyconnector.compat.mods.ModHooks.install();
        org.kylebeep.legacyconnector.vb1_7_3.PlayerMotionB173.init();
        org.kylebeep.legacyconnector.vb1_7_3.BetaRidingB173.init();
        org.kylebeep.legacyconnector.vb1_7_3.AudioB173.init();
        org.kylebeep.legacyconnector.vb1_7_3.DimensionsB173.install();
        org.kylebeep.legacyconnector.vb1_7_3.BetaDeferredGenData.install();
        org.kylebeep.legacyconnector.vb1_7_3.KeyBindingsB173.install();
        org.kylebeep.legacyconnector.vb1_7_3.ReachB173.install();
        org.kylebeep.legacyconnector.vb1_7_3.CombatTargetsB173.install();
        modBus.addListener(CreativeTabBridge::onBuildContents);
        modBus.addListener(org.kylebeep.legacyconnector.v1_12_2.bridge.CreativeTabBridge1122::onBuildContents);
        modBus.addListener(org.kylebeep.legacyconnector.v1_7_10.entity.LegacySpawnEggs::addToTab);

        GeneratedPack.addContributor(new CoreData());
        GeneratedPack.addContributor(org.kylebeep.legacyconnector.core.worldgen.DungeonMobWeights::contribute);
        GeneratedPack.addContributor(new org.kylebeep.legacyconnector.vb1_7_3.AudioB173());
        GeneratedPack.addContributor(new Data1710());
        GeneratedPack.addContributor(new org.kylebeep.legacyconnector.v1_12_2.Data1122());
        GeneratedPack.addContributor(new org.kylebeep.legacyconnector.v1_12_2.Assets1122());
        GeneratedPack.addContributor(new Assets1710());
        org.kylebeep.legacyconnector.v1_6_4.bridge.EntitySheets147.install();
        GeneratedPack.addContributor(new org.kylebeep.legacyconnector.vb1_7_3.AssetsB173());
        GeneratedPack.addContributor(new org.kylebeep.legacyconnector.vb1_7_3.MobTexturesB173());
        GeneratedPack.addContributor((type,out)->{if(type==net.minecraft.server.packs.PackType.SERVER_DATA){org.kylebeep.legacyconnector.vb1_7_3.SpawnRulesB173.contribute(out);org.kylebeep.legacyconnector.vb1_7_3.AdvancementsB173.contribute(out);org.kylebeep.legacyconnector.vb1_7_3.RecordsB173.contribute(out);org.kylebeep.legacyconnector.vb1_7_3.DimensionsB173.contribute(out);}});
        GeneratedPack.addRecipeContributor((type, out) -> {
            if (type != net.minecraft.server.packs.PackType.SERVER_DATA) return;
            org.kylebeep.legacyconnector.compat.Compat1710.beforeRecipes();
            org.kylebeep.legacyconnector.v1_7_10.bridge.RecipeBridge.generate(out);
        });
        // not in the bottom recipe pack: these override vanilla recipes
        GeneratedPack.addContributor((type, out) -> {
            if (type == net.minecraft.server.packs.PackType.SERVER_DATA) org.kylebeep.legacyconnector.v1_6_4.bridge.VanillaReplacements.generate(out);
        });
        // also above the game's packs: crafting recipes legacy mods removed from CraftingManager's list leave the game
        GeneratedPack.addContributor((type, out) -> {
            if (type != net.minecraft.server.packs.PackType.SERVER_DATA) return;
            // Forge 1.7.10's ore recipes: vanilla recipes also take legacy mods' dyeRed, stickWood, ... items (before the removals, which win)
            org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaOreRecipes1710.generate(out);
            org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaOreRecipes1710.generate1122(out);
            // recipes 1.12.2 mods took out of the registry, or put in the place of the game's
            org.kylebeep.legacyconnector.v1_12_2.bridge.GameRecipes1122.generate(out);
            org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaRecipes1710.generateRemovals(out);
            org.kylebeep.legacyconnector.vb1_7_3.RecipesB173.generateRemovals(out);
            org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaSmeltingRemovals.generate(out);
        });
        org.kylebeep.legacyconnector.compat.Compat1710.register();
        GeneratedPack.addRecipeContributor(org.kylebeep.legacyconnector.v1_7_10.bridge.Achievements1710::contribute);
        GeneratedPack.addRecipeContributor(org.kylebeep.legacyconnector.v1_11_2.bridge.Achievements1112::contribute);
        // library bridges under compat/ (generated pack parts, capabilities, client hooks)
        org.kylebeep.legacyconnector.compat.LibraryCompat.init(modBus);
        org.kylebeep.legacyconnector.v1_7_10.bridge.Achievements1710.register();
        org.kylebeep.legacyconnector.core.worldgen.LegacyStructureIndex.register();
        org.kylebeep.legacyconnector.core.worldgen.KnownStarts.register();
        GeneratedPack.addRecipeContributor((type, out) -> {
            if (type == net.minecraft.server.packs.PackType.SERVER_DATA) org.kylebeep.legacyconnector.v1_12_2.bridge.RecipeBridge1122.generate(out);
        });
        org.kylebeep.legacyconnector.core.pack.LegacyRecipeSync.watch(org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaRecipes1710::changedSinceGenerate);
        org.kylebeep.legacyconnector.core.pack.LegacyRecipeSync.watch(org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaSmeltingRemovals::changedSinceGenerate);
        org.kylebeep.legacyconnector.core.pack.LegacyRecipeSync.watch(org.kylebeep.legacyconnector.v1_7_10.bridge.RecipeBridge::changedSinceGenerate);
        org.kylebeep.legacyconnector.core.pack.LegacyRecipeSync.watch(org.kylebeep.legacyconnector.v1_12_2.bridge.RecipeBridge1122::changedSinceGenerate);
        org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaSmeltingRemovals.add(org.kylebeep.legacyconnector.vb1_7_3.RecipesB173::removedSmelting);
        org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaSmeltingRemovals.add(() -> legacyconnector.v1_12_2.net.minecraft.item.crafting.FurnaceRecipes.instance().mcc$removedVanillaInputs());
        org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaSmeltingRemovals.addChanged(org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaSmeltingRemovals::changed1122);
        org.kylebeep.legacyconnector.core.pack.LegacyRecipeSync.watch(org.kylebeep.legacyconnector.vb1_7_3.RecipesB173::changedSinceGenerate);
        GeneratedPack.addRecipeContributor((type, out) -> {
            if (type == net.minecraft.server.packs.PackType.SERVER_DATA) org.kylebeep.legacyconnector.vb1_7_3.RecipesB173.generate(out);
        });
        // last of the recipe contributors (opt-in, oreDictionary.sameThings): the same thing from different mods shares a tag, and the legacy recipes above take any of it
        org.kylebeep.legacyconnector.v1_7_10.bridge.SameThings1710.register();
        org.kylebeep.legacyconnector.v1_12_2.bridge.SameThings1122.register();
        GeneratedPack.addRecipeContributor(org.kylebeep.legacyconnector.core.recipe.SameThings::contribute);

        IEventBus game = NeoForge.EVENT_BUS;
        // a legacy item swapped after its default components were built: stacks made before answer its current modifiers (ItemBridge.adoptModItem)
        game.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, org.kylebeep.legacyconnector.v1_7_10.bridge.ItemBridge::onAttributeModifiers);
        // translated 1.20.1 mods read enchantments in their tags-updated handlers: the registries of that reload are the ones to read from (before the server exists)
        game.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, (net.neoforged.neoforge.event.TagsUpdatedEvent e) -> {
            org.kylebeep.legacyconnector.v1_7_10.bridge.OresGivingWay1710.forget();
            org.kylebeep.legacyconnector.v1_20_1.migrate.MigrateContext.remember(e.getRegistryAccess());
            org.kylebeep.legacyconnector.v1_20_1.migrate.MiddleCompat.invalidateAll();
        });
        org.kylebeep.legacyconnector.core.LevelReleases.register(game);
        org.kylebeep.legacyconnector.core.FallingStart.register(game);
        org.kylebeep.legacyconnector.core.WorldStateReset.register(game);
        org.kylebeep.legacyconnector.core.save.SaveVersion.check();
        org.kylebeep.legacyconnector.core.LevelUnloads.register(game);
        org.kylebeep.legacyconnector.core.DimensionWeather.register(game);
        org.kylebeep.legacyconnector.core.SeenEffects.register(game);
        org.kylebeep.legacyconnector.core.pack.LegacyRecipeSync.register(game);
        org.kylebeep.legacyconnector.core.recipe.SameGridRecipes.register(game);
        EventBridge1710.register(game);
        org.kylebeep.legacyconnector.v1_7_10.bridge.ForgeEvents1710.register(game);
        org.kylebeep.legacyconnector.v1_7_10.bridge.DimensionPhysics1710.register(game);
        org.kylebeep.legacyconnector.v1_12_2.bridge.DimensionPhysics1122.register(game);
        org.kylebeep.legacyconnector.v1_7_10.compat.chromaticraft.ChromaDimensionBarriers.register(game);
        org.kylebeep.legacyconnector.core.ForeignData.register(game);
        org.kylebeep.legacyconnector.v1_7_10.entity.ViewData1710.register();
        org.kylebeep.legacyconnector.v1_12_2.entity.Entities1122.register(game);
        org.kylebeep.legacyconnector.core.MaterialLava.register(game);
        org.kylebeep.legacyconnector.vb1_7_3.SelfTestB173.register(game);
        org.kylebeep.legacyconnector.vb1_7_3.MobsB173.registerEvents(modBus,game);
        org.kylebeep.legacyconnector.vb1_7_3.AnimalsB173.registerEvents(modBus);
        org.kylebeep.legacyconnector.vb1_7_3.SpawnSchedulerB173.register(game);
        org.kylebeep.legacyconnector.vb1_7_3.BlockHeightmapsB173.register(game);
        // issue 113: nothing of the previous world's component encodings (failed ones included) is carried into the next world of the same session
        game.addListener((net.neoforged.neoforge.event.server.ServerAboutToStartEvent e) -> org.kylebeep.legacyconnector.core.StackHolders.clearEncoderCache());
        // legacy commands and 1.12.2 permission nodes as NeoForge permission nodes (core/permission)
        org.kylebeep.legacyconnector.core.permission.NativePermissions.listen();
        // a second version of a mod came to the world (core/UnitWorlds), or a modern mod took the name of an old one's saved data: before any level reads its files
        game.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, (net.neoforged.neoforge.event.server.ServerAboutToStartEvent e) -> {
            org.kylebeep.legacyconnector.core.UnitWorlds.onServerStarting();
            if (!org.kylebeep.legacyconnector.core.LegacyMods.isEmpty()) org.kylebeep.legacyconnector.core.SavedDataFiles.adoptShared(e.getServer().getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT));
        });
        game.addListener((net.neoforged.neoforge.event.server.ServerStoppedEvent e) -> org.kylebeep.legacyconnector.core.UnitWorlds.onServerStopped());
        // players an old mod took off a chunk's watchers watch it again when they come back (core/TakenOffWatchers)
        game.addListener((net.neoforged.neoforge.event.tick.ServerTickEvent.Post e) -> org.kylebeep.legacyconnector.core.TakenOffWatchers.lookAround());
        // renamed legacy biomes (core/NameMappings): their old ids resolve in the server's biome registry before any level reads a chunk
        game.addListener((net.neoforged.neoforge.event.server.ServerAboutToStartEvent e) -> org.kylebeep.legacyconnector.core.NameMappings.addAliases(
                org.kylebeep.legacyconnector.core.NameMappings.Kind.BIOME, e.getServer().registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.BIOME)));
        // the same for biomes and enchantments a mod renamed itself (core/MissingContent)
        game.addListener((net.neoforged.neoforge.event.server.ServerAboutToStartEvent e) -> org.kylebeep.legacyconnector.core.MissingContent.onServerStarting(e.getServer().registryAccess()));
        // what old mods keep in level.dat (core/WorldNotes): after their own handlers of this event and before the first level is made, as in Forge
        game.addListener(net.neoforged.bus.api.EventPriority.LOWEST, (net.neoforged.neoforge.event.server.ServerAboutToStartEvent e) -> org.kylebeep.legacyconnector.core.WorldNotes.onServerStarting());
        game.addListener(org.kylebeep.legacyconnector.core.numbers.NumbersSync::onLevelLoad);
        // the maps of old mods and the game's have one counter and one store (core/StoredMaps): before anybody asks for a map
        game.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, (net.neoforged.neoforge.event.level.LevelEvent.Load e) -> {
            if (e.getLevel() instanceof net.minecraft.server.level.ServerLevel level && level.dimension() == net.minecraft.world.level.Level.OVERWORLD)
                org.kylebeep.legacyconnector.core.StoredMaps.prepare(level.getDataStorage());
        });
        // last, so that the dimensions mods register while the server starts are known
        game.addListener(net.neoforged.bus.api.EventPriority.LOWEST, (net.neoforged.neoforge.event.server.ServerStartedEvent e) ->
                org.kylebeep.legacyconnector.core.StoredMaps.copies(e.getServer().overworld().getDataStorage()));
        // subtypes renamed since an earlier start keep their former ids as aliases (core/LearnedNames), before any level reads a stack
        game.addListener((net.neoforged.neoforge.event.server.ServerAboutToStartEvent e) -> org.kylebeep.legacyconnector.core.NameMappings.aliasRenamedSubtypes());
        // the names legacy content resolved to (core/NameMappings), for the player to look up instead of guessing numbers
        // structures old mods build in code get their structure files, also those of dimensions nobody went to
        game.addListener((net.neoforged.neoforge.event.server.ServerStartedEvent e) -> org.kylebeep.legacyconnector.core.worldgen.StructurePreviews.start(e.getServer()));
        game.addListener((net.neoforged.neoforge.event.server.ServerStartedEvent e) -> {
            try {
                for (int id : legacyconnector.v1_7_10.net.minecraftforge.common.DimensionManager.mcc$modDimensions().keySet())
                    org.kylebeep.legacyconnector.v1_7_10.dimension.LegacyDimensions.id(id);
            } catch (Throwable t) {
                LOGGER.debug("legacy dimension names not decided", t);
            }
            try {
                // subtypes whose names need the client's languages or a loaded world (core/LearnedNames)
                org.kylebeep.legacyconnector.v1_7_10.bridge.ItemBridge.learnSubtypeNames();
            } catch (Throwable t) {
                LOGGER.debug("subtype names not learned", t);
            }
            org.kylebeep.legacyconnector.core.NameMappings.writeResolved(
                    net.neoforged.fml.loading.FMLPaths.CONFIGDIR.get().resolve("legacyconnector").resolve("names.txt"));
        });
        game.addListener((net.neoforged.neoforge.event.server.ServerStoppedEvent e) -> org.kylebeep.legacyconnector.core.StackHolders.clearEncoderCache());
        game.addListener((net.neoforged.neoforge.event.server.ServerStoppedEvent e) -> org.kylebeep.legacyconnector.core.MissingContent.onServerStopped());
        game.addListener((net.neoforged.neoforge.event.server.ServerAboutToStartEvent e) -> org.kylebeep.legacyconnector.core.original.OriginalIds
                .onServerStarting(org.kylebeep.legacyconnector.core.WorldQuestion.takeBackup()));
        game.addListener((net.neoforged.neoforge.event.server.ServerStoppedEvent e) -> org.kylebeep.legacyconnector.core.original.OriginalIds.onServerStopped());
        game.addListener((net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent e) -> {
            if (e.getEntity() instanceof net.minecraft.server.level.ServerPlayer p) {
                boolean curios = net.neoforged.fml.ModList.get().isLoaded("curios");
                var original = org.kylebeep.legacyconnector.core.original.OriginalIds.current();
                if (original != null && original.lostVariants()) {
                    p.sendSystemMessage(net.minecraft.network.chat.Component.translatableWithFallback("legacyconnector.original.lost_variants",
                            org.kylebeep.legacyconnector.core.original.OriginalIds.LOST_VARIANTS).withStyle(net.minecraft.ChatFormatting.GOLD));
                }
                org.kylebeep.legacyconnector.core.original.OriginalSlots.onLogin(p,
                        (slot, stack) -> curios && org.kylebeep.legacyconnector.compat.curios.CuriosBaubles.wear(p, slot, stack));
            }
        });
        game.addListener((net.neoforged.neoforge.event.server.ServerStoppedEvent e) -> org.kylebeep.legacyconnector.core.numbers.SavedNumbers.onServerStopped());
        org.kylebeep.legacyconnector.core.UsedUpHand.register(game);
        game.addListener((net.neoforged.neoforge.event.tick.ServerTickEvent.Post e) -> {
            var server = e.getServer();
            // numbers a mod asked for since the file was written: a chunk may be saved with one long before the game saves the file
            if (server.getTickCount() % 100 == 0 && org.kylebeep.legacyconnector.core.numbers.SavedNumbers.unwritten())
                org.kylebeep.legacyconnector.core.RuntimeLevels.storage(server).saveDataTag(server.registryAccess(), server.getWorldData(), server.getPlayerList().getSingleplayerData());
        });
        game.addListener((net.neoforged.neoforge.registries.IdMappingEvent e) -> org.kylebeep.legacyconnector.core.numbers.SavedNumbers.onPlacesChanged());
        if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) org.kylebeep.legacyconnector.client.NumbersClient.register(game);
        game.addListener((net.neoforged.neoforge.event.server.ServerStoppedEvent e) -> {
            if (!e.getServer().isDedicatedServer()) return;
            // Legacy mods start non-daemon thread pools (IC2 and others) they never stop, which keep a stopped dedicated server's JVM alive.
            Thread exit = new Thread(() -> {
                try {
                    Thread.sleep(10_000);
                } catch (InterruptedException ex) {
                    return;
                }
                StringBuilder names = new StringBuilder();
                for (Thread t : Thread.getAllStackTraces().keySet()) {
                    if (t.isAlive() && !t.isDaemon() && t != Thread.currentThread() && !t.getName().equals("main")) names.append(' ').append(t.getName());
                }
                LOGGER.info("The server has stopped and saved; exiting now. Threads that would have kept the JVM alive:{}", names);
                System.exit(0);
            }, "legacyconnector-exit");
            exit.setDaemon(true);
            exit.start();
        });
        org.kylebeep.legacyconnector.core.ConfigPacketSizes.register(game);
        org.kylebeep.legacyconnector.core.MixinSelfCheckHook.register(game);
        org.kylebeep.legacyconnector.core.DevConsoles.register(game);
        org.kylebeep.legacyconnector.core.TickProfile.register(game);
        org.kylebeep.legacyconnector.core.ServerLagLog.register(game);
        org.kylebeep.legacyconnector.core.ServerLoadLog.register(game);
        org.kylebeep.legacyconnector.core.DimensionTour.register(game);
        org.kylebeep.legacyconnector.core.drive.Drive.register(game);
        int stopTicks = Flags.AUTOSTOP_TICKS.getInt(0);
        if (stopTicks > 0) {
            int[] ticks = {0};
            if (Flags.AUTOSTOP_SPRINT.on()) {
                // the self tests are done once the world is unfrozen: the ticks left only run the world (census, tick errors) and need no wall time
                org.kylebeep.legacyconnector.v1_7_10.entity.SelfTestClock.whenReleased(server -> {
                    int left = stopTicks - ticks[0];
                    if (left > 0 && server.tickRateManager().requestGameToSprint(left + 20)) LOGGER.info("Test autostop: sprinting the {} ticks left", left);
                });
                // a later test that freezes the world again gets its ticks at the normal pace
                org.kylebeep.legacyconnector.v1_7_10.entity.SelfTestClock.whenFrozen(server -> server.tickRateManager().stopSprinting());
            }
            game.addListener((net.neoforged.neoforge.event.tick.ServerTickEvent.Post e) -> {
                // the driver of a test run may keep the server running past its time
                if (++ticks[0] < stopTicks || org.kylebeep.legacyconnector.core.drive.Drive.holdsStop()) return;
                ticks[0] = Integer.MIN_VALUE; // once
                org.kylebeep.legacyconnector.v1_6_4.bridge.SelfTest164.report();
                LOGGER.info("Test autostop after {} ticks: saving and stopping", stopTicks);
                long chunks = 0;
                for (var level : e.getServer().getAllLevels()) chunks += level.getChunkSource().getLoadedChunksCount();
                Runtime rt = Runtime.getRuntime();
                LOGGER.info("Before the stop: {} chunks loaded, heap {} MB used of {} MB", chunks, (rt.totalMemory() - rt.freeMemory()) >> 20, rt.maxMemory() >> 20);
                long start = System.nanoTime();
                Thread watch = new Thread(() -> {
                    try {
                        Thread.sleep(120_000);
                    } catch (InterruptedException ex) {
                        return;
                    }
                    LOGGER.error("Server still saving 120 s after the stop request");
                    Thread.getAllStackTraces().forEach((t, st) -> {
                        StringBuilder sb = new StringBuilder(t.getName());
                        for (StackTraceElement f : st) sb.append("\n\tat ").append(f);
                        LOGGER.error("{}", sb);
                    });
                }, "autostop-watchdog");
                watch.setDaemon(true);
                watch.start();
                e.getServer().halt(false);
                LOGGER.info("Stop requested in {} ms", (System.nanoTime() - start) / 1_000_000);
            });
        }
        org.kylebeep.legacyconnector.v1_7_10.bridge.ChestLootBridge1710.register(game);
        org.kylebeep.legacyconnector.v1_8_9.bridge.ChestLoot189.register(game);
        game.addListener(FuelBridge::onBurnTime);
        if (FMLEnvironment.dist.isClient()) EventBridge1710.registerClient(game);
    }

    /** Hoppers, comparators-by-capability and modern item pipes can use legacy tile entity inventories. */
    private static void registerCapabilities(net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent event) {
        // public addon API: addons' rules are asked first, then the 1.12.2 built-ins (see api/LegacyCapabilities)
        org.kylebeep.legacyconnector.api.internal.CapabilityRules.apply(event);
        org.kylebeep.legacyconnector.v1_7_10.bridge.EnergyBridge.registerCapabilities(event);
        org.kylebeep.legacyconnector.v1_7_10.bridge.ForeignEnergy1710.registerItems(event);
        org.kylebeep.legacyconnector.v1_7_10.bridge.FluidBridge.registerCapabilities(event);
        org.kylebeep.legacyconnector.v1_12_2.bridge.ItemCapabilities1122.register(event);
        // after the legacy item capabilities: a mod's own bucket with a legacy fluid capability answers through it
        org.kylebeep.legacyconnector.v1_12_2.bridge.FluidBridge1122.registerCapabilities(event);
        org.kylebeep.legacyconnector.v1_12_2.bridge.EnergyBridge1122.registerItems(event);
        var type = org.kylebeep.legacyconnector.v1_7_10.bridge.TileEntityBridge.type();
        if (type == null) return;
        event.registerBlockEntity(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK, type, (be, side) ->
                org.kylebeep.legacyconnector.api.internal.BuiltinAdapters.inventory1710(be.legacy(), side, be));
    }
}
