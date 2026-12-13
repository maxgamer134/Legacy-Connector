package org.kylepitcock.legacyconnector.v1_12_2.bridge;

import java.util.Locale;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.BlockBush;
import legacyconnector.v1_12_2.net.minecraft.block.BlockLeaves;
import legacyconnector.v1_12_2.net.minecraft.block.BlockLog;
import legacyconnector.v1_12_2.net.minecraft.block.BlockSapling;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemBlock;
import legacyconnector.v1_12_2.net.minecraft.item.ItemFood;
import legacyconnector.v1_12_2.net.minecraft.item.ItemSeeds;
import legacyconnector.v1_12_2.net.minecraftforge.common.IPlantable;
import org.kylepitcock.legacyconnector.core.recipe.SameThings;
import org.kylepitcock.legacyconnector.core.recipe.SameThings.Kind;
import org.kylepitcock.legacyconnector.v1_12_2.adapter.Legacy1122BlockItem;
import org.kylepitcock.legacyconnector.v1_12_2.adapter.Legacy1122Item;

/** {@link SameThings}: the kind of a 1.12.2 item (one modern item per legacy item and metadata), from its legacy classes. */
public final class SameThings1122 {
    private SameThings1122() {}

    public static void register() {
        SameThings.addClassifier(SameThings1122::kindOf);
    }

    static Kind kindOf(net.minecraft.world.item.ItemStack stack) {
        Item item;
        int meta;
        if (stack.getItem() instanceof Legacy1122Item a) {
            item = a.legacy();
            meta = a.meta();
        } else if (stack.getItem() instanceof Legacy1122BlockItem a) {
            item = a.legacy();
            meta = a.meta();
        } else {
            return null;
        }
        if (item == null || item.isDamageable() || item.getItemStackLimit() <= 1) return Kind.NONE;
        if (item instanceof ItemBlock ib) {
            Block b = ib.getBlock();
            if (b == null) return Kind.NONE;
            var state = b.getStateFromMeta(meta);
            if (b.hasTileEntity(state)) return Kind.NONE;
            if (b instanceof BlockSapling) return Kind.SAPLING;
            if (b instanceof BlockLeaves) return Kind.LEAVES;
            if (b instanceof BlockLog) return Kind.LOG;
            if (b instanceof BlockBush) return Kind.PLANT;
            if (b.getMaterial(state) == Material.WOOD && String.valueOf(b.getUnlocalizedName()).toLowerCase(Locale.ROOT).contains("plank")) return Kind.PLANKS;
            return Kind.NONE;
        }
        if (item instanceof ItemFood) return Kind.FOOD;
        if (item instanceof ItemSeeds || item instanceof IPlantable) return Kind.SEED;
        return Kind.NONE;
    }
}
