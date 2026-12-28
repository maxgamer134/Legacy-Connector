package org.kylebeep.legacyconnector.v1_12_2.adapter;

import legacyconnector.v1_12_2.net.minecraft.item.Item;
import org.kylebeep.legacyconnector.core.CodeNames;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.v1_12_2.bridge.TwinOres1122;

/** The item of a mod ore's deepslate variant: legacy code sees the ore's own item and metadata; placing it places the variant. */
public class TwinOreItem1122 extends Legacy1122BlockItem {
    public TwinOreItem1122(Item legacy, int meta, Block block, Properties properties) {
        super(legacy, meta, block, properties);
    }

    @Override
    public Component getName(ItemStack stack) {
        return CodeNames.deepslate(super.getName(stack));
    }

    /** The key other mods read says the deepslate form too, not the plain ore's name. */
    @Override
    public Component mcc$codeName(ItemStack stack) {
        return getName(stack);
    }

    /** A mod's ItemBlock with placement code of its own places the ore itself, which is then turned into the variant (same metadata). */
    @Override
    public InteractionResult useOn(UseOnContext context) {
        var level = context.getLevel();
        BlockPos pos = new BlockPlaceContext(context).getClickedPos();
        BlockState before = level.getBlockState(pos);
        InteractionResult result = super.useOn(context);
        BlockState placed = level.getBlockState(pos);
        if (!level.isClientSide() && placed != before) {
            BlockState variant = variant(placed);
            if (variant != placed) level.setBlock(pos, variant, 2 | 16);
        }
        return result;
    }

    /** The deepslate form of this item's stone ore; any other state as it is. */
    BlockState variant(BlockState placed) {
        if (!(placed.getBlock() instanceof Legacy1122Block ore) || !(getBlock() instanceof Legacy1122Block own) || ore.legacy() != own.legacy()) return placed;
        return TwinOres1122.inDeepslate(placed);
    }

    @Override
    protected BlockState getPlacementState(BlockPlaceContext context) {
        int blockMeta = legacy().getMetadata(meta()) & 15;
        BlockState state = org.kylebeep.legacyconnector.v1_12_2.bridge.SubtypeBlocks1122.canonical(getBlock().defaultBlockState().setValue(Legacy1122Block.META, blockMeta));
        return canPlace(context, state) ? state : null;
    }
}
