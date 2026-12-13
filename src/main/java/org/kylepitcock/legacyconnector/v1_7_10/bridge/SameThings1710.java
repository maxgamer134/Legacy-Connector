package org.kylepitcock.legacyconnector.v1_7_10.bridge;

import java.util.Locale;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.BlockBush;
import legacyconnector.v1_7_10.net.minecraft.block.BlockLeavesBase;
import legacyconnector.v1_7_10.net.minecraft.block.BlockLog;
import legacyconnector.v1_7_10.net.minecraft.block.BlockSapling;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemBlock;
import legacyconnector.v1_7_10.net.minecraft.item.ItemFood;
import legacyconnector.v1_7_10.net.minecraft.item.ItemSeeds;
import legacyconnector.v1_7_10.net.minecraftforge.common.IPlantable;
import org.kylepitcock.legacyconnector.core.recipe.SameThings;
import org.kylepitcock.legacyconnector.core.recipe.SameThings.Kind;
import org.kylepitcock.legacyconnector.v1_7_10.adapter.LegacyBlockItemAdapter;
import org.kylepitcock.legacyconnector.v1_7_10.adapter.LegacyItemAdapter;

/** {@link SameThings}: the kind of a 1.7.10 (and 1.6.4 to 1.2.5) item, from its legacy classes. */
public final class SameThings1710 {
    private SameThings1710() {}

    public static void register() {
        SameThings.addClassifier(SameThings1710::kindOf);
    }

    static Kind kindOf(net.minecraft.world.item.ItemStack stack) {
        Object legacy;
        if (stack.getItem() instanceof LegacyItemAdapter a) legacy = a.legacyItem();
        else if (stack.getItem() instanceof LegacyBlockItemAdapter a) legacy = a.legacyItem();
        else return null;
        if (!(legacy instanceof Item item)) return Kind.NONE;
        var view = legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(stack);
        int meta = view == null ? 0 : view.getItemDamage();
        if (item.isDamageable() || item.getItemStackLimit() <= 1) return Kind.NONE;
        if (sharesItem(item, meta, stack.getItem())) return Kind.NONE;
        if (item instanceof ItemBlock ib) {
            Block b = ib.mcc$block();
            if (b == null || b.hasTileEntity(meta)) return Kind.NONE;
            if (b instanceof BlockSapling) return Kind.SAPLING;
            if (b instanceof BlockLeavesBase) return Kind.LEAVES;
            if (b instanceof BlockLog) return Kind.LOG;
            if (b instanceof BlockBush) return Kind.PLANT;
            if (b.getMaterial() == Material.wood && view != null
                    && String.valueOf(item.getUnlocalizedName(view)).toLowerCase(Locale.ROOT).contains("plank")) return Kind.PLANKS;
            return Kind.NONE;
        }
        if (item instanceof ItemFood) return Kind.FOOD;
        if (item instanceof ItemSeeds || item instanceof IPlantable) return Kind.SEED;
        return Kind.NONE;
    }

    /**
     * Whether other metadata values of the legacy item live in the same modern item (subtypes that were not given items of their own carry
     * their metadata as a component): a tag holds whole items, so such an item would bring its other subtypes (other species) into the group.
     */
    private static boolean sharesItem(Item item, int meta, net.minecraft.world.item.Item modern) {
        if (!item.getHasSubtypes()) return false;
        for (int m = 0; m < 16; m++) {
            if (m == meta) continue;
            try {
                if (new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(item, 1, m).mcc$modern().getItem() == modern) return true;
            } catch (RuntimeException | LinkageError e) {
                return true;
            }
        }
        return false;
    }
}
