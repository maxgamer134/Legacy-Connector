package org.kylebeep.legacyconnector.v1_15_2.migrate;

import legacyconnector.v1_20_1.net.minecraftforge.common.util.LazyOptional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.Hopper;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.transfer.item.VanillaInventoryCodeHooks;
import org.apache.commons.lang3.tuple.ImmutablePair;
import org.apache.commons.lang3.tuple.Pair;
import org.kylebeep.legacyconnector.v1_20_1.migrate.HopperShapes1201;

/** Forge 28's and 31's {@code VanillaInventoryCodeHooks} as a mod's own hopper calls it: a hopper knew its level, and the item handler of a place was public. */
public final class HopperHooks1152 {
    private HopperHooks1152() {}

    /** {@code extractHook(hopper)}: one item from the item handler above; null when there is none. */
    public static Boolean extractHook(Hopper hopper) {
        return VanillaInventoryCodeHooks.extractHook(HopperShapes1201.level(hopper), hopper);
    }

    /** {@code getItemHandler(level, x, y, z, side)}: the item handler of the block entity there, with that block entity. */
    public static LazyOptional<Pair<IItemHandler, Object>> getItemHandler(Level level, double x, double y, double z, Direction side) {
        BlockPos pos = BlockPos.containing(x, y, z);
        BlockEntity tile = level.getBlockState(pos).hasBlockEntity() ? level.getBlockEntity(pos) : null;
        IItemHandler handler = tile == null ? null : level.getCapability(Capabilities.ItemHandler.BLOCK, pos, tile.getBlockState(), tile, side);
        return handler == null ? LazyOptional.empty() : LazyOptional.of(() -> ImmutablePair.of(handler, tile));
    }
}
