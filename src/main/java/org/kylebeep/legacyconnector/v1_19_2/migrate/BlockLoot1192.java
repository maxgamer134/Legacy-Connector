package org.kylebeep.legacyconnector.v1_19_2.migrate;

import java.util.Set;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.loot.BlockLootSubProvider;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.LootPoolEntryContainer;
import net.minecraft.world.level.storage.loot.functions.FunctionUserBuilder;
import net.minecraft.world.level.storage.loot.predicates.ConditionUserBuilder;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.providers.number.NumberProvider;

/**
 * The static loot table helpers of Minecraft 1.16.5's to 1.19.2's {@code BlockLoot} (forward stage C, mc-calls.tsv), which 1.19.3 turned into instance methods of
 * {@code BlockLootSubProvider}. Run-time code builds tables with them (a library writing the loot tables of a dynamic resource pack); data generation is
 * removed before this matters ({@code Datagen1201}, which lets these calls through). Each helper asks one sub-provider that generates nothing. The
 * enchantment conditions (silk touch, fortune) look their enchantments up in the registries of the loot load or the server that is running
 * ({@code BlockLoot1201.registries()}).
 */
public final class BlockLoot1192 {
    private BlockLoot1192() {}

    /** A sub-provider that only lends its helpers. */
    private static final class Helpers extends BlockLootSubProvider {
        Helpers(HolderLookup.Provider registries) {
            super(Set.of(), FeatureFlags.REGISTRY.allFlags(), registries);
        }

        @Override
        protected void generate() {}

        public LootTable.Builder bridge$createSingleItemTable(ItemLike item) {
            return createSingleItemTable(item);
        }
        public LootTable.Builder bridge$createSingleItemTable(ItemLike item, NumberProvider count) {
            return createSingleItemTable(item, count);
        }
        public LootTable.Builder bridge$createSelfDropDispatchTable(Block block, LootItemCondition.Builder condition, LootPoolEntryContainer.Builder<?> alternative) {
            return createSelfDropDispatchTable(block, condition, alternative);
        }
        public LootTable.Builder bridge$createSilkTouchDispatchTable(Block block, LootPoolEntryContainer.Builder<?> alternative) {
            return createSilkTouchDispatchTable(block, alternative);
        }
        public LootTable.Builder bridge$createShearsDispatchTable(Block block, LootPoolEntryContainer.Builder<?> alternative) {
            return createShearsDispatchTable(block, alternative);
        }
        public LootTable.Builder bridge$createSilkTouchOrShearsDispatchTable(Block block, LootPoolEntryContainer.Builder<?> alternative) {
            return createSilkTouchOrShearsDispatchTable(block, alternative);
        }
        public LootTable.Builder bridge$createSingleItemTableWithSilkTouch(Block block, ItemLike item) {
            return createSingleItemTableWithSilkTouch(block, item);
        }
        public LootTable.Builder bridge$createSingleItemTableWithSilkTouch(Block block, ItemLike item, NumberProvider count) {
            return createSingleItemTableWithSilkTouch(block, item, count);
        }
        public LootTable.Builder bridge$createSilkTouchOnlyTable(ItemLike item) {
            return createSilkTouchOnlyTable(item);
        }
        public LootTable.Builder bridge$createPotFlowerItemTable(ItemLike item) {
            return createPotFlowerItemTable(item);
        }
        public LootTable.Builder bridge$createSlabItemTable(Block block) {
            return createSlabItemTable(block);
        }
        public LootTable.Builder bridge$createNameableBlockEntityTable(Block block) {
            return createNameableBlockEntityTable(block);
        }
        public LootTable.Builder bridge$createOreDrop(Block block, Item item) {
            return createOreDrop(block, item);
        }
        public LootTable.Builder bridge$createShearsOnlyDrop(ItemLike item) {
            return createShearsOnlyDrop(item);
        }
        public LootTable.Builder bridge$createLeavesDrops(Block leaves, Block sapling, float... chances) {
            return createLeavesDrops(leaves, sapling, chances);
        }
        public LootTable.Builder bridge$createOakLeavesDrops(Block leaves, Block sapling, float... chances) {
            return createOakLeavesDrops(leaves, sapling, chances);
        }
        public LootTable.Builder bridge$createCropDrops(Block crop, Item grown, Item seed, LootItemCondition.Builder mature) {
            return createCropDrops(crop, grown, seed, mature);
        }
        public LootTable.Builder bridge$createDoorTable(Block door) {
            return createDoorTable(door);
        }
        public LootTable.Builder bridge$createDoublePlantShearsDrop(Block plant) {
            return createDoublePlantShearsDrop(plant);
        }
        public LootTable.Builder bridge$createCandleDrops(Block candle) {
            return createCandleDrops(candle);
        }
        public LootTable.Builder bridge$createCandleCakeDrops(Block cake) {
            return createCandleCakeDrops(cake);
        }
        public LootTable.Builder bridge$createSinglePropConditionTable(Block block, Property<?> property, Object value) {
            return singleProp(block, property, value);
        }
        @SuppressWarnings("unchecked")
        private <T extends Comparable<T> & StringRepresentable> LootTable.Builder singleProp(Block block, Property<?> property, Object value) {
            return createSinglePropConditionTable(block, (Property<T>) property, (T) value);
        }
        public LootTable.Builder bridge$createShulkerBoxDrop(Block block) {
            return createShulkerBoxDrop(block);
        }
        public LootTable.Builder bridge$createCopperOreDrops(Block block) {
            return createCopperOreDrops(block);
        }
        public LootTable.Builder bridge$createLapisOreDrops(Block block) {
            return createLapisOreDrops(block);
        }
        public LootTable.Builder bridge$createRedstoneOreDrops(Block block) {
            return createRedstoneOreDrops(block);
        }
        public LootTable.Builder bridge$createBannerDrop(Block block) {
            return createBannerDrop(block);
        }
        public LootTable.Builder bridge$createBeeNestDrop(Block block) {
            return createBeeNestDrop(block);
        }
        public LootTable.Builder bridge$createBeeHiveDrop(Block block) {
            return createBeeHiveDrop(block);
        }
        public LootTable.Builder bridge$createCaveVinesDrop(Block block) {
            return createCaveVinesDrop(block);
        }
        public LootTable.Builder bridge$createMushroomBlockDrop(Block block, ItemLike item) {
            return createMushroomBlockDrop(block, item);
        }
        public LootTable.Builder bridge$createGrassDrops(Block block) {
            return createGrassDrops(block);
        }
        public LootTable.Builder bridge$createStemDrops(Block block, Item item) {
            return createStemDrops(block, item);
        }
        public LootTable.Builder bridge$createAttachedStemDrops(Block block, Item item) {
            return createAttachedStemDrops(block, item);
        }
        public LootTable.Builder bridge$createMultifaceBlockDrops(Block block, LootItemCondition.Builder condition) {
            return createMultifaceBlockDrops(block, condition);
        }
        public LootTable.Builder bridge$createMangroveLeavesDrops(Block block) {
            return createMangroveLeavesDrops(block);
        }
        public LootTable.Builder bridge$createDoublePlantWithSeedDrops(Block block, Block sheared) {
            return createDoublePlantWithSeedDrops(block, sheared);
        }
        public LootTable.Builder bridge$createGlowLichenDrops(Block block) {
            return createMultifaceBlockDrops(block, HAS_SHEARS);
        }
        @SuppressWarnings({"unchecked", "rawtypes"})
        public FunctionUserBuilder bridge$applyExplosionDecay(ItemLike item, FunctionUserBuilder builder) {
            return (FunctionUserBuilder) applyExplosionDecay(item, builder);
        }
        @SuppressWarnings({"unchecked", "rawtypes"})
        public ConditionUserBuilder bridge$applyExplosionCondition(ItemLike item, ConditionUserBuilder builder) {
            return (ConditionUserBuilder) applyExplosionCondition(item, builder);
        }
    }

    private static final class One {
        static final Helpers HELPERS = new Helpers(org.kylebeep.legacyconnector.v1_20_1.migrate.BlockLoot1201.registries());
    }

    private static Helpers helpers() {
        return One.HELPERS;
    }

    public static LootTable.Builder createSingleItemTable(ItemLike item) {
        return helpers().bridge$createSingleItemTable(item);
    }

    public static LootTable.Builder createSingleItemTable(ItemLike item, NumberProvider count) {
        return helpers().bridge$createSingleItemTable(item, count);
    }

    public static LootTable.Builder createSelfDropDispatchTable(Block block, LootItemCondition.Builder condition, LootPoolEntryContainer.Builder<?> alternative) {
        return helpers().bridge$createSelfDropDispatchTable(block, condition, alternative);
    }

    public static LootTable.Builder createSilkTouchDispatchTable(Block block, LootPoolEntryContainer.Builder<?> alternative) {
        return helpers().bridge$createSilkTouchDispatchTable(block, alternative);
    }

    public static LootTable.Builder createShearsDispatchTable(Block block, LootPoolEntryContainer.Builder<?> alternative) {
        return helpers().bridge$createShearsDispatchTable(block, alternative);
    }

    public static LootTable.Builder createSilkTouchOrShearsDispatchTable(Block block, LootPoolEntryContainer.Builder<?> alternative) {
        return helpers().bridge$createSilkTouchOrShearsDispatchTable(block, alternative);
    }

    public static LootTable.Builder createSingleItemTableWithSilkTouch(Block block, ItemLike item) {
        return helpers().bridge$createSingleItemTableWithSilkTouch(block, item);
    }

    public static LootTable.Builder createSingleItemTableWithSilkTouch(Block block, ItemLike item, NumberProvider count) {
        return helpers().bridge$createSingleItemTableWithSilkTouch(block, item, count);
    }

    public static LootTable.Builder createSilkTouchOnlyTable(ItemLike item) {
        return helpers().bridge$createSilkTouchOnlyTable(item);
    }

    public static LootTable.Builder createPotFlowerItemTable(ItemLike item) {
        return helpers().bridge$createPotFlowerItemTable(item);
    }

    public static LootTable.Builder createSlabItemTable(Block block) {
        return helpers().bridge$createSlabItemTable(block);
    }

    public static LootTable.Builder createNameableBlockEntityTable(Block block) {
        return helpers().bridge$createNameableBlockEntityTable(block);
    }

    public static LootTable.Builder createOreDrop(Block block, Item item) {
        return helpers().bridge$createOreDrop(block, item);
    }

    public static LootTable.Builder createShearsOnlyDrop(ItemLike item) {
        return helpers().bridge$createShearsOnlyDrop(item);
    }

    public static LootTable.Builder createLeavesDrops(Block leaves, Block sapling, float... chances) {
        return helpers().bridge$createLeavesDrops(leaves, sapling, chances);
    }

    public static LootTable.Builder createOakLeavesDrops(Block leaves, Block sapling, float... chances) {
        return helpers().bridge$createOakLeavesDrops(leaves, sapling, chances);
    }

    public static LootTable.Builder createCropDrops(Block crop, Item grown, Item seed, LootItemCondition.Builder mature) {
        return helpers().bridge$createCropDrops(crop, grown, seed, mature);
    }

    public static LootTable.Builder createDoorTable(Block door) {
        return helpers().bridge$createDoorTable(door);
    }

    public static LootTable.Builder createDoublePlantShearsDrop(Block plant) {
        return helpers().bridge$createDoublePlantShearsDrop(plant);
    }

    public static LootTable.Builder createCandleDrops(Block candle) {
        return helpers().bridge$createCandleDrops(candle);
    }

    public static LootTable.Builder createCandleCakeDrops(Block cake) {
        return helpers().bridge$createCandleCakeDrops(cake);
    }

    /** For the one state value ({@code value} of {@code property}): the head of a bed, the lower half of a door. */
    @SuppressWarnings("rawtypes")
    public static LootTable.Builder createSinglePropConditionTable(Block block, Property property, Comparable value) {
        return helpers().bridge$createSinglePropConditionTable(block, property, value);
    }

    public static LootTable.Builder createShulkerBoxDrop(Block block) {
        return helpers().bridge$createShulkerBoxDrop(block);
    }

    public static LootTable.Builder createCopperOreDrops(Block block) {
        return helpers().bridge$createCopperOreDrops(block);
    }

    public static LootTable.Builder createLapisOreDrops(Block block) {
        return helpers().bridge$createLapisOreDrops(block);
    }

    public static LootTable.Builder createRedstoneOreDrops(Block block) {
        return helpers().bridge$createRedstoneOreDrops(block);
    }

    public static LootTable.Builder createBannerDrop(Block block) {
        return helpers().bridge$createBannerDrop(block);
    }

    public static LootTable.Builder createBeeNestDrop(Block block) {
        return helpers().bridge$createBeeNestDrop(block);
    }

    public static LootTable.Builder createBeeHiveDrop(Block block) {
        return helpers().bridge$createBeeHiveDrop(block);
    }

    public static LootTable.Builder createCaveVinesDrop(Block block) {
        return helpers().bridge$createCaveVinesDrop(block);
    }

    public static LootTable.Builder createMushroomBlockDrop(Block block, ItemLike item) {
        return helpers().bridge$createMushroomBlockDrop(block, item);
    }

    public static LootTable.Builder createGrassDrops(Block block) {
        return helpers().bridge$createGrassDrops(block);
    }

    public static LootTable.Builder createStemDrops(Block block, Item item) {
        return helpers().bridge$createStemDrops(block, item);
    }

    public static LootTable.Builder createAttachedStemDrops(Block block, Item item) {
        return helpers().bridge$createAttachedStemDrops(block, item);
    }

    public static LootTable.Builder createMultifaceBlockDrops(Block block, LootItemCondition.Builder condition) {
        return helpers().bridge$createMultifaceBlockDrops(block, condition);
    }

    public static LootTable.Builder createMangroveLeavesDrops(Block block) {
        return helpers().bridge$createMangroveLeavesDrops(block);
    }

    public static LootTable.Builder createDoublePlantWithSeedDrops(Block block, Block sheared) {
        return helpers().bridge$createDoublePlantWithSeedDrops(block, sheared);
    }

    /** To 1.18.2: the multiface drops with shears. */
    public static LootTable.Builder createGlowLichenDrops(Block block) {
        return helpers().bridge$createGlowLichenDrops(block);
    }

    public static LootTable.Builder noDrop() {
        return BlockLootSubProvider.noDrop();
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static FunctionUserBuilder applyExplosionDecay(ItemLike item, FunctionUserBuilder builder) {
        return helpers().bridge$applyExplosionDecay(item, builder);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static ConditionUserBuilder applyExplosionCondition(ItemLike item, ConditionUserBuilder builder) {
        return helpers().bridge$applyExplosionCondition(item, builder);
    }

}
