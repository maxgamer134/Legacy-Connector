package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.Set;
import net.minecraft.client.color.block.BlockColors;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.FoliageColor;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.StemBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The game's own tints as they were up to 1.20.1: the colour alone. 1.21.1 gives the constants (leaves without a level, lily pad, stems) and the item tints
 * (leather, potions, spawn eggs, firework stars) an alpha of FF. What had one before keeps it: grass from the colour map, a map's marks, "no tint" (-1).
 */
public final class ClientVanillaTints1201 {
    private ClientVanillaTints1201() {}

    private static final int RGB = 0xFFFFFF;

    public static int evergreen() {
        return FoliageColor.getEvergreenColor() & RGB;
    }

    public static int birch() {
        return FoliageColor.getBirchColor() & RGB;
    }

    public static int foliage() {
        return FoliageColor.getDefaultColor() & RGB;
    }

    public static int mangrove() {
        return FoliageColor.getMangroveColor() & RGB;
    }

    /** {@code BlockColors.getColor(state, level, pos, tint)}. */
    public static int blockColor(BlockColors colors, BlockState state, BlockAndTintGetter level, BlockPos pos, int tint) {
        return block(state, colors.getColor(state, level, pos, tint));
    }

    /** {@code BlockColors.getColor(state, level, pos)}: the tint asked without a level, or the map colour, which has no alpha in either version. */
    public static int blockColor(BlockColors colors, BlockState state, Level level, BlockPos pos) {
        return block(state, colors.getColor(state, level, pos));
    }

    private static boolean opaque(int color) {
        return color >>> 24 == 0xFF && color != -1;
    }

    static int block(BlockState state, int color) {
        return opaque(color) && (constant(color) || state.getBlock() instanceof StemBlock) ? color & RGB : color;
    }

    /** The values of 1.21.1's {@code BlockColors} and {@code FoliageColor}: spruce, birch, other leaves, mangrove, lily pad in the world and as an item, grown stem. */
    private static boolean constant(int color) {
        return switch (color) {
            case 0xFF619961, 0xFF80A755, 0xFF48B518, 0xFF92C648, 0xFF208030, 0xFF71C35C, 0xFFE0C71C -> true;
            default -> false;
        };
    }

    /** What a handler that is not an old mod's answered for an item. */
    static int item(ItemStack stack, int color) {
        return opaque(color) && (constant(color) || Coloured.ITEMS.contains(stack.getItem()) || stack.getItem() instanceof SpawnEggItem) ? color & RGB : color;
    }

    /** Apart: the items are asked for only once one of their colours is. */
    private static final class Coloured {
        static final Set<Item> ITEMS = Set.of(Items.LEATHER_HELMET, Items.LEATHER_CHESTPLATE, Items.LEATHER_LEGGINGS, Items.LEATHER_BOOTS, Items.LEATHER_HORSE_ARMOR,
                Items.FIREWORK_STAR, Items.POTION, Items.SPLASH_POTION, Items.LINGERING_POTION, Items.TIPPED_ARROW);
    }
}
