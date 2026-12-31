package org.kylebeep.legacyconnector.v1_7_10.bridge;

import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.util.WeightedRandomChestContent;
import legacyconnector.v1_7_10.net.minecraftforge.common.ChestGenHooks;

/**
 * What 1.7.10's structures put into their chests, with the enchanted book Forge adds, in Forge's order: the start of each {@link ChestGenHooks} list. A mod
 * that draws from such a list (a trader's goods, a machine that finds treasure) gets these; the chests of the world are filled by the modern loot tables.
 */
public final class GameChests1710 {
    private GameChests1710() {}

    /** The game's entries of the category, made anew; none for a category of a mod. */
    public static WeightedRandomChestContent[] of(String category) {
        return switch (category) {
            case ChestGenHooks.MINESHAFT_CORRIDOR -> new WeightedRandomChestContent[] {
                    of(Items.iron_ingot, 0, 1, 5, 10),
                    of(Items.gold_ingot, 0, 1, 3, 5),
                    of(Items.redstone, 0, 4, 9, 5),
                    of(Items.dye, 4, 4, 9, 5),
                    of(Items.diamond, 0, 1, 2, 3),
                    of(Items.coal, 0, 3, 8, 10),
                    of(Items.bread, 0, 1, 3, 15),
                    of(Items.iron_pickaxe, 0, 1, 1, 1),
                    of(Blocks.rail, 0, 4, 8, 1),
                    of(Items.melon_seeds, 0, 2, 4, 10),
                    of(Items.pumpkin_seeds, 0, 2, 4, 10),
                    of(Items.saddle, 0, 1, 1, 3),
                    of(Items.iron_horse_armor, 0, 1, 1, 1),
                    of(Items.enchanted_book, 0, 1, 1, 1)};
            case ChestGenHooks.PYRAMID_DESERT_CHEST -> new WeightedRandomChestContent[] {
                    of(Items.diamond, 0, 1, 3, 3),
                    of(Items.iron_ingot, 0, 1, 5, 10),
                    of(Items.gold_ingot, 0, 2, 7, 15),
                    of(Items.emerald, 0, 1, 3, 2),
                    of(Items.bone, 0, 4, 6, 20),
                    of(Items.rotten_flesh, 0, 3, 7, 16),
                    of(Items.saddle, 0, 1, 1, 3),
                    of(Items.iron_horse_armor, 0, 1, 1, 1),
                    of(Items.golden_horse_armor, 0, 1, 1, 1),
                    of(Items.diamond_horse_armor, 0, 1, 1, 1),
                    of(Items.enchanted_book, 0, 1, 1, 1)};
            case ChestGenHooks.PYRAMID_JUNGLE_CHEST -> new WeightedRandomChestContent[] {
                    of(Items.diamond, 0, 1, 3, 3),
                    of(Items.iron_ingot, 0, 1, 5, 10),
                    of(Items.gold_ingot, 0, 2, 7, 15),
                    of(Items.emerald, 0, 1, 3, 2),
                    of(Items.bone, 0, 4, 6, 20),
                    of(Items.rotten_flesh, 0, 3, 7, 16),
                    of(Items.saddle, 0, 1, 1, 3),
                    of(Items.iron_horse_armor, 0, 1, 1, 1),
                    of(Items.golden_horse_armor, 0, 1, 1, 1),
                    of(Items.diamond_horse_armor, 0, 1, 1, 1),
                    of(Items.enchanted_book, 0, 1, 1, 1)};
            case ChestGenHooks.PYRAMID_JUNGLE_DISPENSER -> new WeightedRandomChestContent[] {
                    of(Items.arrow, 0, 2, 7, 30)};
            case ChestGenHooks.STRONGHOLD_CORRIDOR -> new WeightedRandomChestContent[] {
                    of(Items.ender_pearl, 0, 1, 1, 10),
                    of(Items.diamond, 0, 1, 3, 3),
                    of(Items.iron_ingot, 0, 1, 5, 10),
                    of(Items.gold_ingot, 0, 1, 3, 5),
                    of(Items.redstone, 0, 4, 9, 5),
                    of(Items.bread, 0, 1, 3, 15),
                    of(Items.apple, 0, 1, 3, 15),
                    of(Items.iron_pickaxe, 0, 1, 1, 5),
                    of(Items.iron_sword, 0, 1, 1, 5),
                    of(Items.iron_chestplate, 0, 1, 1, 5),
                    of(Items.iron_helmet, 0, 1, 1, 5),
                    of(Items.iron_leggings, 0, 1, 1, 5),
                    of(Items.iron_boots, 0, 1, 1, 5),
                    of(Items.golden_apple, 0, 1, 1, 1),
                    of(Items.saddle, 0, 1, 1, 1),
                    of(Items.iron_horse_armor, 0, 1, 1, 1),
                    of(Items.golden_horse_armor, 0, 1, 1, 1),
                    of(Items.diamond_horse_armor, 0, 1, 1, 1),
                    of(Items.enchanted_book, 0, 1, 1, 1)};
            case ChestGenHooks.STRONGHOLD_LIBRARY -> new WeightedRandomChestContent[] {
                    of(Items.book, 0, 1, 3, 20),
                    of(Items.paper, 0, 2, 7, 20),
                    of(Items.map, 0, 1, 1, 1),
                    of(Items.compass, 0, 1, 1, 1),
                    of(Items.enchanted_book, 0, 1, 5, 2)};
            case ChestGenHooks.STRONGHOLD_CROSSING -> new WeightedRandomChestContent[] {
                    of(Items.iron_ingot, 0, 1, 5, 10),
                    of(Items.gold_ingot, 0, 1, 3, 5),
                    of(Items.redstone, 0, 4, 9, 5),
                    of(Items.coal, 0, 3, 8, 10),
                    of(Items.bread, 0, 1, 3, 15),
                    of(Items.apple, 0, 1, 3, 15),
                    of(Items.iron_pickaxe, 0, 1, 1, 1),
                    of(Items.enchanted_book, 0, 1, 1, 1)};
            case ChestGenHooks.VILLAGE_BLACKSMITH -> new WeightedRandomChestContent[] {
                    of(Items.diamond, 0, 1, 3, 3),
                    of(Items.iron_ingot, 0, 1, 5, 10),
                    of(Items.gold_ingot, 0, 1, 3, 5),
                    of(Items.bread, 0, 1, 3, 15),
                    of(Items.apple, 0, 1, 3, 15),
                    of(Items.iron_pickaxe, 0, 1, 1, 5),
                    of(Items.iron_sword, 0, 1, 1, 5),
                    of(Items.iron_chestplate, 0, 1, 1, 5),
                    of(Items.iron_helmet, 0, 1, 1, 5),
                    of(Items.iron_leggings, 0, 1, 1, 5),
                    of(Items.iron_boots, 0, 1, 1, 5),
                    of(Blocks.obsidian, 0, 3, 7, 5),
                    of(Blocks.sapling, 0, 3, 7, 5),
                    of(Items.saddle, 0, 1, 1, 3),
                    of(Items.iron_horse_armor, 0, 1, 1, 1),
                    of(Items.golden_horse_armor, 0, 1, 1, 1),
                    of(Items.diamond_horse_armor, 0, 1, 1, 1)};
            case ChestGenHooks.BONUS_CHEST -> new WeightedRandomChestContent[] {
                    of(Items.stick, 0, 1, 3, 10),
                    of(Blocks.planks, 0, 1, 3, 10),
                    of(Blocks.log, 0, 1, 3, 10),
                    of(Items.stone_axe, 0, 1, 1, 3),
                    of(Items.wooden_axe, 0, 1, 1, 5),
                    of(Items.stone_pickaxe, 0, 1, 1, 3),
                    of(Items.wooden_pickaxe, 0, 1, 1, 5),
                    of(Items.apple, 0, 2, 3, 5),
                    of(Items.bread, 0, 2, 3, 3),
                    of(Blocks.log2, 0, 1, 3, 10)};
            case ChestGenHooks.DUNGEON_CHEST -> new WeightedRandomChestContent[] {
                    of(Items.saddle, 0, 1, 1, 10),
                    of(Items.iron_ingot, 0, 1, 4, 10),
                    of(Items.bread, 0, 1, 1, 10),
                    of(Items.wheat, 0, 1, 4, 10),
                    of(Items.gunpowder, 0, 1, 4, 10),
                    of(Items.string, 0, 1, 4, 10),
                    of(Items.bucket, 0, 1, 1, 10),
                    of(Items.golden_apple, 0, 1, 1, 1),
                    of(Items.redstone, 0, 1, 4, 10),
                    of(Items.record_13, 0, 1, 1, 10),
                    of(Items.record_cat, 0, 1, 1, 10),
                    of(Items.name_tag, 0, 1, 1, 10),
                    of(Items.golden_horse_armor, 0, 1, 1, 2),
                    of(Items.iron_horse_armor, 0, 1, 1, 5),
                    of(Items.diamond_horse_armor, 0, 1, 1, 1),
                    of(Items.enchanted_book, 0, 1, 1, 1)};
            default -> new WeightedRandomChestContent[0];
        };
    }

    private static WeightedRandomChestContent of(Item item, int meta, int min, int max, int weight) {
        return new WeightedRandomChestContent(item, meta, min, max, weight);
    }

    private static WeightedRandomChestContent of(Block block, int meta, int min, int max, int weight) {
        return of(Item.getItemFromBlock(block), meta, min, max, weight);
    }
}
