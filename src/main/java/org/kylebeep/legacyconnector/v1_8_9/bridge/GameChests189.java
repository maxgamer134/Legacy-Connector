package org.kylebeep.legacyconnector.v1_8_9.bridge;

import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.util.WeightedRandomChestContent;
import legacyconnector.v1_12_2.net.minecraftforge.common.ChestGenHooks;

/** What 1.8.9's structures put into their chests, with the enchanted book Forge adds, in Forge's order (see {@code GameChests1710}). */
public final class GameChests189 {
    private GameChests189() {}

    /** The game's entries of the category, made anew; none for a category of a mod. */
    public static List<WeightedRandomChestContent> of(String category) {
        return switch (category) {
            case ChestGenHooks.MINESHAFT_CORRIDOR -> List.of(
                    of(Items.IRON_INGOT, 0, 1, 5, 10),
                    of(Items.GOLD_INGOT, 0, 1, 3, 5),
                    of(Items.REDSTONE, 0, 4, 9, 5),
                    of(Items.DYE, 4, 4, 9, 5),
                    of(Items.DIAMOND, 0, 1, 2, 3),
                    of(Items.COAL, 0, 3, 8, 10),
                    of(Items.BREAD, 0, 1, 3, 15),
                    of(Items.IRON_PICKAXE, 0, 1, 1, 1),
                    of(Blocks.RAIL, 0, 4, 8, 1),
                    of(Items.MELON_SEEDS, 0, 2, 4, 10),
                    of(Items.PUMPKIN_SEEDS, 0, 2, 4, 10),
                    of(Items.SADDLE, 0, 1, 1, 3),
                    of(Items.IRON_HORSE_ARMOR, 0, 1, 1, 1),
                    of(Items.ENCHANTED_BOOK, 0, 1, 1, 1));
            case ChestGenHooks.PYRAMID_DESERT_CHEST -> List.of(
                    of(Items.DIAMOND, 0, 1, 3, 3),
                    of(Items.IRON_INGOT, 0, 1, 5, 10),
                    of(Items.GOLD_INGOT, 0, 2, 7, 15),
                    of(Items.EMERALD, 0, 1, 3, 2),
                    of(Items.BONE, 0, 4, 6, 20),
                    of(Items.ROTTEN_FLESH, 0, 3, 7, 16),
                    of(Items.SADDLE, 0, 1, 1, 3),
                    of(Items.IRON_HORSE_ARMOR, 0, 1, 1, 1),
                    of(Items.GOLDEN_HORSE_ARMOR, 0, 1, 1, 1),
                    of(Items.DIAMOND_HORSE_ARMOR, 0, 1, 1, 1),
                    of(Items.ENCHANTED_BOOK, 0, 1, 1, 1));
            case ChestGenHooks.PYRAMID_JUNGLE_CHEST -> List.of(
                    of(Items.DIAMOND, 0, 1, 3, 3),
                    of(Items.IRON_INGOT, 0, 1, 5, 10),
                    of(Items.GOLD_INGOT, 0, 2, 7, 15),
                    of(Items.EMERALD, 0, 1, 3, 2),
                    of(Items.BONE, 0, 4, 6, 20),
                    of(Items.ROTTEN_FLESH, 0, 3, 7, 16),
                    of(Items.SADDLE, 0, 1, 1, 3),
                    of(Items.IRON_HORSE_ARMOR, 0, 1, 1, 1),
                    of(Items.GOLDEN_HORSE_ARMOR, 0, 1, 1, 1),
                    of(Items.DIAMOND_HORSE_ARMOR, 0, 1, 1, 1),
                    of(Items.ENCHANTED_BOOK, 0, 1, 1, 1));
            case ChestGenHooks.PYRAMID_JUNGLE_DISPENSER -> List.of(
                    of(Items.ARROW, 0, 2, 7, 30));
            case ChestGenHooks.STRONGHOLD_CORRIDOR -> List.of(
                    of(Items.ENDER_PEARL, 0, 1, 1, 10),
                    of(Items.DIAMOND, 0, 1, 3, 3),
                    of(Items.IRON_INGOT, 0, 1, 5, 10),
                    of(Items.GOLD_INGOT, 0, 1, 3, 5),
                    of(Items.REDSTONE, 0, 4, 9, 5),
                    of(Items.BREAD, 0, 1, 3, 15),
                    of(Items.APPLE, 0, 1, 3, 15),
                    of(Items.IRON_PICKAXE, 0, 1, 1, 5),
                    of(Items.IRON_SWORD, 0, 1, 1, 5),
                    of(Items.IRON_CHESTPLATE, 0, 1, 1, 5),
                    of(Items.IRON_HELMET, 0, 1, 1, 5),
                    of(Items.IRON_LEGGINGS, 0, 1, 1, 5),
                    of(Items.IRON_BOOTS, 0, 1, 1, 5),
                    of(Items.GOLDEN_APPLE, 0, 1, 1, 1),
                    of(Items.SADDLE, 0, 1, 1, 1),
                    of(Items.IRON_HORSE_ARMOR, 0, 1, 1, 1),
                    of(Items.GOLDEN_HORSE_ARMOR, 0, 1, 1, 1),
                    of(Items.DIAMOND_HORSE_ARMOR, 0, 1, 1, 1),
                    of(Items.ENCHANTED_BOOK, 0, 1, 1, 1));
            case ChestGenHooks.STRONGHOLD_LIBRARY -> List.of(
                    of(Items.BOOK, 0, 1, 3, 20),
                    of(Items.PAPER, 0, 2, 7, 20),
                    of(Items.MAP, 0, 1, 1, 1),
                    of(Items.COMPASS, 0, 1, 1, 1),
                    of(Items.ENCHANTED_BOOK, 0, 1, 5, 2));
            case ChestGenHooks.STRONGHOLD_CROSSING -> List.of(
                    of(Items.IRON_INGOT, 0, 1, 5, 10),
                    of(Items.GOLD_INGOT, 0, 1, 3, 5),
                    of(Items.REDSTONE, 0, 4, 9, 5),
                    of(Items.COAL, 0, 3, 8, 10),
                    of(Items.BREAD, 0, 1, 3, 15),
                    of(Items.APPLE, 0, 1, 3, 15),
                    of(Items.IRON_PICKAXE, 0, 1, 1, 1),
                    of(Items.ENCHANTED_BOOK, 0, 1, 1, 1));
            case ChestGenHooks.VILLAGE_BLACKSMITH -> List.of(
                    of(Items.DIAMOND, 0, 1, 3, 3),
                    of(Items.IRON_INGOT, 0, 1, 5, 10),
                    of(Items.GOLD_INGOT, 0, 1, 3, 5),
                    of(Items.BREAD, 0, 1, 3, 15),
                    of(Items.APPLE, 0, 1, 3, 15),
                    of(Items.IRON_PICKAXE, 0, 1, 1, 5),
                    of(Items.IRON_SWORD, 0, 1, 1, 5),
                    of(Items.IRON_CHESTPLATE, 0, 1, 1, 5),
                    of(Items.IRON_HELMET, 0, 1, 1, 5),
                    of(Items.IRON_LEGGINGS, 0, 1, 1, 5),
                    of(Items.IRON_BOOTS, 0, 1, 1, 5),
                    of(Blocks.OBSIDIAN, 0, 3, 7, 5),
                    of(Blocks.SAPLING, 0, 3, 7, 5),
                    of(Items.SADDLE, 0, 1, 1, 3),
                    of(Items.IRON_HORSE_ARMOR, 0, 1, 1, 1),
                    of(Items.GOLDEN_HORSE_ARMOR, 0, 1, 1, 1),
                    of(Items.DIAMOND_HORSE_ARMOR, 0, 1, 1, 1));
            case ChestGenHooks.BONUS_CHEST -> List.of(
                    of(Items.STICK, 0, 1, 3, 10),
                    of(Blocks.PLANKS, 0, 1, 3, 10),
                    of(Blocks.LOG, 0, 1, 3, 10),
                    of(Items.STONE_AXE, 0, 1, 1, 3),
                    of(Items.WOODEN_AXE, 0, 1, 1, 5),
                    of(Items.STONE_PICKAXE, 0, 1, 1, 3),
                    of(Items.WOODEN_PICKAXE, 0, 1, 1, 5),
                    of(Items.APPLE, 0, 2, 3, 5),
                    of(Items.BREAD, 0, 2, 3, 3),
                    of(Blocks.LOG2, 0, 1, 3, 10));
            case ChestGenHooks.DUNGEON_CHEST -> List.of(
                    of(Items.SADDLE, 0, 1, 1, 10),
                    of(Items.IRON_INGOT, 0, 1, 4, 10),
                    of(Items.BREAD, 0, 1, 1, 10),
                    of(Items.WHEAT, 0, 1, 4, 10),
                    of(Items.GUNPOWDER, 0, 1, 4, 10),
                    of(Items.STRING, 0, 1, 4, 10),
                    of(Items.BUCKET, 0, 1, 1, 10),
                    of(Items.GOLDEN_APPLE, 0, 1, 1, 1),
                    of(Items.REDSTONE, 0, 1, 4, 10),
                    of(Items.RECORD_13, 0, 1, 1, 4),
                    of(Items.RECORD_CAT, 0, 1, 1, 4),
                    of(Items.NAME_TAG, 0, 1, 1, 10),
                    of(Items.GOLDEN_HORSE_ARMOR, 0, 1, 1, 2),
                    of(Items.IRON_HORSE_ARMOR, 0, 1, 1, 5),
                    of(Items.DIAMOND_HORSE_ARMOR, 0, 1, 1, 1),
                    of(Items.ENCHANTED_BOOK, 0, 1, 1, 1));
            case ChestGenHooks.NETHER_FORTRESS -> List.of(
                    of(Items.DIAMOND, 0, 1, 3, 5),
                    of(Items.IRON_INGOT, 0, 1, 5, 5),
                    of(Items.GOLD_INGOT, 0, 1, 3, 15),
                    of(Items.GOLDEN_SWORD, 0, 1, 1, 5),
                    of(Items.GOLDEN_CHESTPLATE, 0, 1, 1, 5),
                    of(Items.FLINT_AND_STEEL, 0, 1, 1, 5),
                    of(Items.NETHER_WART, 0, 3, 7, 5),
                    of(Items.SADDLE, 0, 1, 1, 10),
                    of(Items.GOLDEN_HORSE_ARMOR, 0, 1, 1, 8),
                    of(Items.IRON_HORSE_ARMOR, 0, 1, 1, 5),
                    of(Items.DIAMOND_HORSE_ARMOR, 0, 1, 1, 3),
                    of(Blocks.OBSIDIAN, 0, 2, 4, 2));
            default -> List.of();
        };
    }

    private static WeightedRandomChestContent of(Item item, int meta, int min, int max, int weight) {
        return new WeightedRandomChestContent(item, meta, min, max, weight);
    }

    private static WeightedRandomChestContent of(Block block, int meta, int min, int max, int weight) {
        return of(Item.getItemFromBlock(block), meta, min, max, weight);
    }
}
